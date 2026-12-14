package org.moboxmc.MoBoxGame.Tab.Service;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.moboxmc.MoBoxGame.Lib.API.LibApi;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.API.TabPlaceholderProvider;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Integration.IntegrationManager;
import org.moboxmc.MoBoxGame.Tab.Integration.LuckPermsHook;
import org.moboxmc.MoBoxGame.Tab.Integration.VipApiHook;
import org.moboxmc.MoBoxGame.Tab.Network.BungeeOnlineService;
import org.moboxmc.MoBoxGame.Tab.Util.LegacyText;
import org.moboxmc.MoBoxGame.Tab.Util.PingResolver;
import org.moboxmc.MoBoxGame.Tab.Util.TpsResolver;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 内置占位符、外部 provider 与 PlaceholderAPI 解析。
 */
public final class PlaceholderService {
    private static final Pattern BRACE_PLACEHOLDER =
            Pattern.compile("\\{([A-Za-z0-9_.-]{1,64})\\}");

    private final LibApi lib;
    private final LibLogger logger;
    private final IntegrationManager integrations;
    private final BungeeOnlineService onlineCounts;
    private final PingResolver pingResolver;
    private final TpsResolver tpsResolver;
    private final Set<String> providerWarningCache;
    private volatile TabSettings settings;
    private volatile List<TabPlaceholderProvider> providers;

    public PlaceholderService(LibApi lib,LibLogger logger,IntegrationManager integrations,
                              BungeeOnlineService onlineCounts,TabSettings settings) {
        if (lib == null) {
            throw new IllegalArgumentException("LibApi 不能为空");
        }
        if (logger == null) {
            throw new IllegalArgumentException("日志接口不能为空");
        }
        if (integrations == null) {
            throw new IllegalArgumentException("IntegrationManager 不能为空");
        }
        if (onlineCounts == null) {
            throw new IllegalArgumentException("BungeeOnlineService 不能为空");
        }
        this.lib = lib;
        this.logger = logger;
        this.integrations = integrations;
        this.onlineCounts = onlineCounts;
        this.settings = settings;
        this.pingResolver = new PingResolver();
        this.tpsResolver = new TpsResolver();
        this.providerWarningCache = Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
        this.providers = Collections.emptyList();
        refreshProviders();
    }

    public void reload(TabSettings newSettings) {
        this.settings = newSettings;
        providerWarningCache.clear();
        refreshProviders();
    }

    public void refreshProviders() {
        List<TabPlaceholderProvider> discovered = new ArrayList<TabPlaceholderProvider>();
        Collection<RegisteredServiceProvider<TabPlaceholderProvider>> registrations =
                Bukkit.getServicesManager().getRegistrations(TabPlaceholderProvider.class);
        for (RegisteredServiceProvider<TabPlaceholderProvider> registration : registrations) {
            TabPlaceholderProvider provider = registration.getProvider();
            if (provider == null) {
                continue;
            }
            String version;
            try {
                version = provider.getApiVersion();
            } catch (Exception e) {
                warnProvider(provider,"读取 API 版本失败：" + e.getMessage());
                continue;
            }
            if (!TabPlaceholderProvider.API_VERSION.equals(version)) {
                warnProvider(provider,"API 版本不匹配：" + version);
                continue;
            }
            discovered.add(provider);
        }
        this.providers = Collections.unmodifiableList(discovered);
    }

    public Map<String,String> buildValues(Player player,long now) {
        TabSettings current = settings;
        TabSettings.PlaceholderDefaults defaults = current.getDefaults();
        Map<String,String> values = new LinkedHashMap<String,String>();
        values.put("player",safe(player == null ? null : player.getName(),defaults.get("player")));
        values.put("display_name",safe(player == null ? null : player.getDisplayName(),
                defaults.get("display_name")));
        values.put("server",safe(lib.getServerId(),defaults.get("server")));
        int currentOnline = Bukkit.getOnlinePlayers().size();
        values.put("online",String.valueOf(currentOnline));
        values.put("lobby_online",String.valueOf(onlineCounts.getLobbyOnline(currentOnline)));
        values.put("global_online",String.valueOf(onlineCounts.getGlobalOnline(currentOnline)));
        values.put("max_players",String.valueOf(Bukkit.getMaxPlayers()));
        values.put("ping",player == null ? defaults.get("ping")
                : pingResolver.resolve(player,defaults.get("ping")));

        ZonedDateTime dateTime = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now),
                current.getFormatSettings().getZoneId());
        values.put("time",dateTime.format(current.getFormatSettings().getTimeFormatter()));
        values.put("date",dateTime.format(current.getFormatSettings().getDateFormatter()));

        String points = player == null ? null : integrations.getPoints(player.getUniqueId());
        values.put("points",safe(points,defaults.get("points")));

        Integer level = player == null ? null : integrations.getLevel(player.getUniqueId());
        values.put("level",level == null ? defaults.get("level") : String.valueOf(level));

        VipApiHook.VipValue vip = player == null ? null : integrations.getVip(player.getUniqueId());
        if (vip != null && vip.isActive()) {
            values.put("vip",safe(vip.getLabel(),defaults.get("vip")));
            values.put("vip_expiry",current.getFormatSettings().getVipExpiryFormatter()
                    .format(ZonedDateTime.ofInstant(Instant.ofEpochMilli(vip.getExpiresAt()),
                            current.getFormatSettings().getZoneId())));
        } else {
            values.put("vip",defaults.get("vip"));
            values.put("vip_expiry",defaults.get("vip_expiry"));
        }

        double tps = tpsResolver.resolve();
        values.put("tps",tps < 0.0D ? defaults.get("tps")
                : formatDecimal(current.getFormatSettings().getTpsPattern(),tps));

        LuckPermsHook.UserValues luckPerms = player == null ? null : integrations.getLuckPerms(player);
        if (luckPerms == null) {
            values.put("lp_prefix",defaults.get("lp_prefix"));
            values.put("lp_suffix",defaults.get("lp_suffix"));
            values.put("lp_group",defaults.get("lp_group"));
        } else {
            values.put("lp_prefix",safe(luckPerms.getPrefix(),defaults.get("lp_prefix")));
            values.put("lp_suffix",safe(luckPerms.getSuffix(),defaults.get("lp_suffix")));
            values.put("lp_group",safe(luckPerms.getGroup(),defaults.get("lp_group")));
        }
        return values;
    }

    public String render(String template,Player player,long now) {
        if (template == null || template.isEmpty()) {
            return "";
        }
        TabSettings current = settings;
        Map<String,String> values = buildValues(player,now);
        String result = applyValues(template,values);
        result = resolveExternal(result,player);
        if (current.isPlaceholderApiEnabled()) {
            result = integrations.resolvePlaceholderApi(player,result);
        }
        result = replaceUnknown(result,current.getDefaults());
        return LegacyText.translate(result);
    }

    public String formatPoints(long value) {
        return formatDecimal(settings.getFormatSettings().getPointsPattern(),value);
    }

    public int getProviderCount() {
        return providers.size();
    }

    static String applyValues(String text,Map<String,String> values) {
        String result = text;
        for (Map.Entry<String,String> entry : values.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}",entry.getValue());
        }
        return result;
    }

    private String resolveExternal(String text,Player player) {
        return resolveProviderValues(text,player,providers,this);
    }

    static String resolveProviderValues(String text,Player player,
                                           List<TabPlaceholderProvider> currentProviders,
                                           PlaceholderService owner) {
        if (currentProviders == null || currentProviders.isEmpty() || text.indexOf('{') < 0) {
            return text;
        }
        Matcher matcher = BRACE_PLACEHOLDER.matcher(text);
        StringBuffer buffer = new StringBuffer(text.length());
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            String resolved = null;
            for (TabPlaceholderProvider provider : currentProviders) {
                try {
                    String value = provider.resolve(player,key);
                    if (value != null) {
                        resolved = value;
                        break;
                    }
                } catch (Exception e) {
                    if (owner != null) {
                        owner.warnProvider(provider,"解析 {" + key + "} 失败：" + e.getMessage());
                    }
                }
            }
            if (resolved == null) {
                matcher.appendReplacement(buffer,Matcher.quoteReplacement(matcher.group()));
            } else {
                matcher.appendReplacement(buffer,Matcher.quoteReplacement(resolved));
            }
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }
    static String replaceUnknown(String text,TabSettings.PlaceholderDefaults defaults) {
        Matcher matcher = BRACE_PLACEHOLDER.matcher(text);
        StringBuffer buffer = new StringBuffer(text.length());
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            matcher.appendReplacement(buffer,Matcher.quoteReplacement(defaults.get(key)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private String formatDecimal(String pattern,double value) {
        DecimalFormat format = new DecimalFormat(pattern,DecimalFormatSymbols.getInstance(Locale.ROOT));
        return format.format(value);
    }

    private String safe(String value,String fallback) {
        return value == null || value.isEmpty() ? fallback : value;
    }

    private void warnProvider(TabPlaceholderProvider provider,String message) {
        String name = provider.getClass().getName();
        if (providerWarningCache.add(name)) {
            logger.warn("Tab 占位符扩展 " + name + "：" + message);
        }
    }
}