package org.moboxmc.MoBoxGame.Tab.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;

import java.text.DecimalFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 插件运行期只读配置快照。
 */
public final class TabSettings {
    public static final int CURRENT_CONFIG_VERSION = 1;

    private final int configVersion;
    private final boolean defaultEnabled;
    private final int updateIntervalTicks;
    private final int maxHeaderLines;
    private final int maxFooterLines;
    private final String blankLine;
    private final List<String> headerLines;
    private final List<String> footerLines;
    private final boolean playerNameEnabled;
    private final String playerNameFormat;
    private final int playerNameMaxVisibleLength;
    private final SortSettings sortSettings;
    private final FormatSettings formatSettings;
    private final PlaceholderDefaults defaults;
    private final IntegrationSettings pointsSettings;
    private final IntegrationSettings levelSettings;
    private final IntegrationSettings vipSettings;
    private final boolean placeholderApiEnabled;
    private final boolean luckPermsEnabled;
    private final OnlineCountSettings onlineCountSettings;

    private TabSettings(int configVersion,boolean defaultEnabled,int updateIntervalTicks,
                        int maxHeaderLines,int maxFooterLines,String blankLine,
                        List<String> headerLines,List<String> footerLines,
                        boolean playerNameEnabled,String playerNameFormat,int playerNameMaxVisibleLength,
                        SortSettings sortSettings,FormatSettings formatSettings,PlaceholderDefaults defaults,
                        IntegrationSettings pointsSettings,IntegrationSettings levelSettings,
                        IntegrationSettings vipSettings,boolean placeholderApiEnabled,boolean luckPermsEnabled,
                        OnlineCountSettings onlineCountSettings) {
        this.configVersion = configVersion;
        this.defaultEnabled = defaultEnabled;
        this.updateIntervalTicks = updateIntervalTicks;
        this.maxHeaderLines = maxHeaderLines;
        this.maxFooterLines = maxFooterLines;
        this.blankLine = blankLine;
        this.headerLines = immutableCopy(headerLines);
        this.footerLines = immutableCopy(footerLines);
        this.playerNameEnabled = playerNameEnabled;
        this.playerNameFormat = playerNameFormat;
        this.playerNameMaxVisibleLength = playerNameMaxVisibleLength;
        this.sortSettings = sortSettings;
        this.formatSettings = formatSettings;
        this.defaults = defaults;
        this.pointsSettings = pointsSettings;
        this.levelSettings = levelSettings;
        this.vipSettings = vipSettings;
        this.placeholderApiEnabled = placeholderApiEnabled;
        this.luckPermsEnabled = luckPermsEnabled;
        this.onlineCountSettings = onlineCountSettings;
    }

    public static TabSettings load(Config config) {
        int configVersion = config.getInt("config-version",-1);
        if (configVersion != CURRENT_CONFIG_VERSION) {
            throw new IllegalArgumentException("配置版本不匹配：当前支持 " + CURRENT_CONFIG_VERSION
                    + "，配置文件为 " + configVersion);
        }
        int updateIntervalTicks = config.getInt("tab.update-interval-ticks",20);
        if (updateIntervalTicks < 1 || updateIntervalTicks > 1200) {
            throw new IllegalArgumentException("tab.update-interval-ticks 必须在 1-1200 之间");
        }
        int maxHeaderLines = checkedLineLimit(config.getInt("tab.max-header-lines",3),
                "tab.max-header-lines");
        int maxFooterLines = checkedLineLimit(config.getInt("tab.max-footer-lines",3),
                "tab.max-footer-lines");
        String blankLine = config.getString("tab.blank-line"," ");
        List<String> headerLines = readLines(config,"tab.header-lines",defaultHeaders(),maxHeaderLines);
        List<String> footerLines = readLines(config,"tab.footer-lines",defaultFooters(),maxFooterLines);
        int nameMaxLength = config.getInt("player-list.max-visible-length",40);
        if (nameMaxLength < 1 || nameMaxLength > 64) {
            throw new IllegalArgumentException("player-list.max-visible-length 必须在 1-64 之间");
        }

        return new TabSettings(
                configVersion,
                config.getBoolean("tab.default-enabled",true),
                updateIntervalTicks,
                maxHeaderLines,
                maxFooterLines,
                blankLine,
                headerLines,
                footerLines,
                config.getBoolean("player-list.enabled",true),
                config.getString("player-list.name-format",
                        "{title_colored}&7[&aLv.{level}&7] &f{player} &a{ping}ms"),
                nameMaxLength,
                SortSettings.load(config),
                FormatSettings.load(config),
                PlaceholderDefaults.load(config),
                IntegrationSettings.load(config,"integrations.points",true,15),
                IntegrationSettings.load(config,"integrations.level",true,30),
                IntegrationSettings.load(config,"integrations.vip",true,15),
                config.getBoolean("integrations.placeholder-api.enabled",true),
                config.getBoolean("integrations.luckperms.enabled",true),
                OnlineCountSettings.load(config)
        );
    }

    private static int checkedLineLimit(int value,String path) {
        if (value < 1 || value > 3) {
            throw new IllegalArgumentException(path + " 必须在 1-3 之间");
        }
        return value;
    }

    private static List<String> readLines(Config config,String path,List<String> fallback,int limit) {
        List<String> configured = config.getStringList(path);
        List<String> source = configured == null || configured.isEmpty() ? fallback : configured;
        List<String> result = new ArrayList<String>();
        for (String line : source) {
            if (result.size() >= limit) {
                break;
            }
            result.add(line == null ? "" : line);
        }
        return result;
    }

    private static List<String> defaultHeaders() {
        List<String> lines = new ArrayList<String>();
        lines.add("&b&lMoBoxGame &7| &b墨盒次元");
        return lines;
    }

    private static List<String> defaultFooters() {
        List<String> lines = new ArrayList<String>();
        lines.add("&7当前服务器：&f{server}");
        lines.add("&7大厅在线：&a{lobby_online} &8| &7全服在线：&a{global_online}");
        lines.add("&7欢迎来到 &b墨盒次元");
        return lines;
    }

    private static List<String> immutableCopy(List<String> source) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<String>(source));
    }

    private static String string(Config config,String path,String fallback) {
        String value = config.getString(path,fallback);
        return value == null ? fallback : value;
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public boolean isDefaultEnabled() {
        return defaultEnabled;
    }

    public int getUpdateIntervalTicks() {
        return updateIntervalTicks;
    }

    public int getMaxHeaderLines() {
        return maxHeaderLines;
    }

    public int getMaxFooterLines() {
        return maxFooterLines;
    }

    public String getBlankLine() {
        return blankLine;
    }

    public List<String> getHeaderLines() {
        return headerLines;
    }

    public List<String> getFooterLines() {
        return footerLines;
    }

    public boolean isPlayerNameEnabled() {
        return playerNameEnabled;
    }

    public String getPlayerNameFormat() {
        return playerNameFormat;
    }

    public int getPlayerNameMaxVisibleLength() {
        return playerNameMaxVisibleLength;
    }

    public SortSettings getSortSettings() {
        return sortSettings;
    }

    public FormatSettings getFormatSettings() {
        return formatSettings;
    }

    public PlaceholderDefaults getDefaults() {
        return defaults;
    }

    public IntegrationSettings getPointsSettings() {
        return pointsSettings;
    }

    public IntegrationSettings getLevelSettings() {
        return levelSettings;
    }

    public IntegrationSettings getVipSettings() {
        return vipSettings;
    }

    public boolean isPlaceholderApiEnabled() {
        return placeholderApiEnabled;
    }

    public boolean isLuckPermsEnabled() {
        return luckPermsEnabled;
    }

    public OnlineCountSettings getOnlineCountSettings() {
        return onlineCountSettings;
    }

    /**
     * 玩家列表排序配置。
     */
    public static final class SortSettings {
        private final SortMode mode;
        private final int defaultWeight;
        private final Map<String,Integer> permissionWeights;
        private final Map<Integer,Integer> vipLevelWeights;

        private SortSettings(SortMode mode,int defaultWeight,Map<String,Integer> permissionWeights,
                             Map<Integer,Integer> vipLevelWeights) {
            this.mode = mode;
            this.defaultWeight = defaultWeight;
            this.permissionWeights = permissionWeights;
            this.vipLevelWeights = vipLevelWeights;
        }

        private static SortSettings load(Config config) {
            String rawMode = config.getString("sort.mode","vip");
            SortMode mode = SortMode.parse(rawMode);
            int defaultWeight = config.getInt("sort.default-weight",0);
            Map<String,Integer> weights = new LinkedHashMap<String,Integer>();
            Map<String,Object> values = config.getSection("sort.permission-weights").asMap();
            for (Map.Entry<String,Object> entry : values.entrySet()) {
                Integer weight = asInteger(entry.getValue());
                if (weight != null) {
                    weights.put(entry.getKey(),weight);
                }
            }
            Map<Integer,Integer> vipWeights = new LinkedHashMap<Integer,Integer>();
            Map<String,Object> vipValues = config.getSection("sort.vip-level-weights").asMap();
            if (vipValues.isEmpty()) {
                putDefaultVipWeights(vipWeights);
            } else {
                for (Map.Entry<String,Object> entry : vipValues.entrySet()) {
                    Integer level = asInteger(entry.getKey());
                    Integer weight = asInteger(entry.getValue());
                    if (level == null || level.intValue() < 1 || level.intValue() > 6) {
                        throw new IllegalArgumentException("sort.vip-level-weights 只允许 1-6 级");
                    }
                    if (weight == null || weight.intValue() < 0) {
                        throw new IllegalArgumentException(
                                "sort.vip-level-weights." + level + " 必须是非负整数");
                    }
                    vipWeights.put(level,weight);
                }
            }
            return new SortSettings(mode,defaultWeight,
                    Collections.unmodifiableMap(new LinkedHashMap<String,Integer>(weights)),
                    Collections.unmodifiableMap(new LinkedHashMap<Integer,Integer>(vipWeights)));
        }

        private static void putDefaultVipWeights(Map<Integer,Integer> weights) {
            weights.put(Integer.valueOf(1),Integer.valueOf(100));
            weights.put(Integer.valueOf(2),Integer.valueOf(200));
            weights.put(Integer.valueOf(3),Integer.valueOf(300));
            weights.put(Integer.valueOf(4),Integer.valueOf(400));
            weights.put(Integer.valueOf(5),Integer.valueOf(500));
            weights.put(Integer.valueOf(6),Integer.valueOf(600));
        }

        private static Integer asInteger(Object value) {
            if (value instanceof Number) {
                return Integer.valueOf(((Number) value).intValue());
            }
            if (value != null) {
                try {
                    return Integer.valueOf(String.valueOf(value).trim());
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
            return null;
        }

        public SortMode getMode() {
            return mode;
        }

        public int getDefaultWeight() {
            return defaultWeight;
        }

        public Map<String,Integer> getPermissionWeights() {
            return permissionWeights;
        }

        public Map<Integer,Integer> getVipLevelWeights() {
            return vipLevelWeights;
        }
    }
    /**
     * 排序模式。
     */
    public enum SortMode {
        PLAYER_NAME("player-name"),
        PERMISSION("permission"),
        VIP("vip"),
        NONE("none");

        private final String configValue;

        SortMode(String configValue) {
            this.configValue = configValue;
        }

        public String getConfigValue() {
            return configValue;
        }

        public static SortMode parse(String value) {
            String normalized = value == null ? "vip" : value.trim().toLowerCase(Locale.ROOT);
            for (SortMode mode : values()) {
                if (mode.configValue.equals(normalized)) {
                    return mode;
                }
            }
            throw new IllegalArgumentException("sort.mode 只允许 player-name、permission、vip 或 none");
        }
    }

    /**
     * 时间与数字格式。
     */
    public static final class FormatSettings {
        private final ZoneId zoneId;
        private final DateTimeFormatter timeFormatter;
        private final DateTimeFormatter dateFormatter;
        private final DateTimeFormatter vipExpiryFormatter;
        private final String pointsPattern;
        private final String tpsPattern;

        private FormatSettings(ZoneId zoneId,DateTimeFormatter timeFormatter,
                               DateTimeFormatter dateFormatter,DateTimeFormatter vipExpiryFormatter,
                               String pointsPattern,String tpsPattern) {
            this.zoneId = zoneId;
            this.timeFormatter = timeFormatter;
            this.dateFormatter = dateFormatter;
            this.vipExpiryFormatter = vipExpiryFormatter;
            this.pointsPattern = pointsPattern;
            this.tpsPattern = tpsPattern;
        }

        private static FormatSettings load(Config config) {
            String zone = string(config,"format.time-zone","Asia/Shanghai");
            ZoneId zoneId;
            try {
                zoneId = ZoneId.of(zone);
            } catch (Exception e) {
                throw new IllegalArgumentException("format.time-zone 不是有效时区：" + zone,e);
            }
            String time = string(config,"format.time","HH:mm:ss");
            String date = string(config,"format.date","yyyy-MM-dd");
            String expiry = string(config,"format.vip-expiry","yyyy-MM-dd HH:mm");
            String points = string(config,"format.points","#,##0");
            String tps = string(config,"format.tps","0.0");
            try {
                DateTimeFormatter.ofPattern(time,Locale.ROOT);
                DateTimeFormatter.ofPattern(date,Locale.ROOT);
                DateTimeFormatter.ofPattern(expiry,Locale.ROOT);
                new DecimalFormat(points);
                new DecimalFormat(tps);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("format 中存在无效的时间或数字格式",e);
            }
            return new FormatSettings(
                    zoneId,
                    DateTimeFormatter.ofPattern(time,Locale.ROOT),
                    DateTimeFormatter.ofPattern(date,Locale.ROOT),
                    DateTimeFormatter.ofPattern(expiry,Locale.ROOT),
                    points,
                    tps
            );
        }

        public ZoneId getZoneId() {
            return zoneId;
        }

        public DateTimeFormatter getTimeFormatter() {
            return timeFormatter;
        }

        public DateTimeFormatter getDateFormatter() {
            return dateFormatter;
        }

        public DateTimeFormatter getVipExpiryFormatter() {
            return vipExpiryFormatter;
        }

        public String getPointsPattern() {
            return pointsPattern;
        }

        public String getTpsPattern() {
            return tpsPattern;
        }
    }

    /**
     * 占位符默认值。
     */
    public static final class PlaceholderDefaults {
        private final Map<String,String> values;

        private PlaceholderDefaults(Map<String,String> values) {
            this.values = Collections.unmodifiableMap(new LinkedHashMap<String,String>(values));
        }

        private static PlaceholderDefaults load(Config config) {
            Map<String,String> values = new LinkedHashMap<String,String>();
            put(values,config,"player","未知玩家");
            put(values,config,"display_name","未知玩家");
            put(values,config,"online","0");
            put(values,config,"lobby_online","0");
            put(values,config,"global_online","0");
            put(values,config,"max_players","0");
            put(values,config,"server","未知服务器");
            put(values,config,"ping","-");
            put(values,config,"time","--:--:--");
            put(values,config,"date","----/--/--");
            put(values,config,"points","-");
            put(values,config,"level","-");
            put(values,config,"vip","普通玩家");
            put(values,config,"vip_expiry","-");
            put(values,config,"tps","-");
            put(values,config,"lp_prefix","");
            put(values,config,"lp_suffix","");
            put(values,config,"lp_group","");
            put(values,config,"role","");
            put(values,config,"role_colored","");
            put(values,config,"role_id","");
            put(values,config,"title","");
            put(values,config,"title_colored","");
            put(values,config,"title_id","");
            put(values,config,"title_source","");
            put(values,config,"title_priority","-");
            put(values,config,"unknown","?");
            return new PlaceholderDefaults(values);
        }

        private static void put(Map<String,String> values,Config config,String key,String fallback) {
            values.put(key,string(config,"defaults." + key,fallback));
        }

        public String get(String key) {
            String value = values.get(key);
            return value == null ? values.get("unknown") : value;
        }

        public String getUnknown() {
            return get("unknown");
        }

        public Map<String,String> asMap() {
            return values;
        }
    }

    /**
     * BungeeCord 在线人数查询配置。
     */
    public static final class OnlineCountSettings {
        private final boolean enabled;
        private final int refreshIntervalSeconds;
        private final List<String> lobbyServers;

        private OnlineCountSettings(boolean enabled,int refreshIntervalSeconds,List<String> lobbyServers) {
            this.enabled = enabled;
            this.refreshIntervalSeconds = refreshIntervalSeconds;
            this.lobbyServers = immutableCopy(lobbyServers);
        }

        private static OnlineCountSettings load(Config config) {
            int seconds = config.getInt("placeholders.online-counts.refresh-interval-seconds",5);
            if (seconds < 1 || seconds > 300) {
                throw new IllegalArgumentException(
                        "placeholders.online-counts.refresh-interval-seconds 必须在 1-300 之间");
            }
            List<String> servers = new ArrayList<String>();
            for (String raw : config.getStringList("placeholders.online-counts.lobby-servers")) {
                if (raw == null || raw.trim().isEmpty()) {
                    continue;
                }
                String server = raw.trim();
                boolean exists = false;
                for (String current : servers) {
                    if (current.equalsIgnoreCase(server)) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    servers.add(server);
                }
            }
            return new OnlineCountSettings(
                    config.getBoolean("placeholders.online-counts.enabled",true),
                    seconds,
                    servers
            );
        }

        public boolean isEnabled() {
            return enabled;
        }

        public int getRefreshIntervalSeconds() {
            return refreshIntervalSeconds;
        }

        public long getRefreshIntervalMillis() {
            return refreshIntervalSeconds * 1000L;
        }

        public List<String> getLobbyServers() {
            return lobbyServers;
        }
    }
    /**
     * 可选服务刷新配置。
     */
    public static final class IntegrationSettings {
        private final boolean enabled;
        private final long refreshIntervalMillis;

        private IntegrationSettings(boolean enabled,long refreshIntervalMillis) {
            this.enabled = enabled;
            this.refreshIntervalMillis = refreshIntervalMillis;
        }

        private static IntegrationSettings load(Config config,String path,boolean defaultEnabled,
                                                int defaultSeconds) {
            int seconds = config.getInt(path + ".refresh-interval-seconds",defaultSeconds);
            if (seconds < 1 || seconds > 3600) {
                throw new IllegalArgumentException(path + ".refresh-interval-seconds 必须在 1-3600 之间");
            }
            return new IntegrationSettings(config.getBoolean(path + ".enabled",defaultEnabled),
                    seconds * 1000L);
        }

        public boolean isEnabled() {
            return enabled;
        }

        public long getRefreshIntervalMillis() {
            return refreshIntervalMillis;
        }
    }
}