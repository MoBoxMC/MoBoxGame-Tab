package org.moboxmc.MoBoxGame.Tab.Service;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.moboxmc.MoBoxGame.Lib.API.LibApi;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Integration.IntegrationManager;
import org.moboxmc.MoBoxGame.Tab.MoBoxGameTab;
import org.moboxmc.MoBoxGame.Tab.Network.BungeeOnlineService;
import org.moboxmc.MoBoxGame.Tab.Network.PacketSender;
import org.moboxmc.MoBoxGame.Tab.Util.LegacyText;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tab 刷新、玩家名称、排序与个人显示开关的核心服务。
 */
public final class TabService {
    private final MoBoxGameTab plugin;
    private final LibApi lib;
    private final LibLogger logger;
    private final IntegrationManager integrations;
    private final BungeeOnlineService onlineCounts;
    private final PlaceholderService placeholders;
    private final SortService sortService;
    private final VisibilityService visibilityService;
    private final PacketSender packetSender;
    private final Map<UUID,String> lastPlayerListNames;
    private volatile TabSettings settings;
    private volatile BukkitTask refreshTask;
    private volatile boolean shuttingDown;

    public TabService(MoBoxGameTab plugin,LibApi lib,TabSettings settings) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件不能为空");
        }
        if (lib == null) {
            throw new IllegalArgumentException("LibApi 不能为空");
        }
        this.plugin = plugin;
        this.lib = lib;
        this.logger = lib.getPlatform().getLogger();
        this.settings = settings;
        this.integrations = new IntegrationManager(plugin,logger,settings);
        this.onlineCounts = new BungeeOnlineService(plugin,logger,settings.getOnlineCountSettings());
        this.placeholders = new PlaceholderService(lib,logger,integrations,onlineCounts,settings);
        this.sortService = new SortService(logger,settings,integrations);
        this.visibilityService = new VisibilityService(settings.isDefaultEnabled());
        this.packetSender = new PacketSender(logger);
        this.lastPlayerListNames = new LinkedHashMap<UUID,String>();
    }

    public void start() {
        shuttingDown = false;
        onlineCounts.start();
        restartTask();
        refreshNow();
    }

    public void reload(TabSettings newSettings) {
        this.settings = newSettings;
        integrations.reload(newSettings);
        onlineCounts.reload(newSettings.getOnlineCountSettings());
        placeholders.reload(newSettings);
        sortService.reload(newSettings);
        visibilityService.setDefaultEnabled(newSettings.isDefaultEnabled());
        restartTask();
        refreshNow();
    }

    private void restartTask() {
        BukkitTask current = refreshTask;
        if (current != null) {
            current.cancel();
        }
        final TabSettings currentSettings = settings;
        this.refreshTask = Bukkit.getScheduler().runTaskTimer(plugin,new Runnable() {
            @Override
            public void run() {
                refreshNow();
            }
        },1L,currentSettings.getUpdateIntervalTicks());
    }

    public void refreshNow() {
        if (shuttingDown) {
            return;
        }
        if (!Bukkit.isPrimaryThread()) {
            Bukkit.getScheduler().runTask(plugin,new Runnable() {
                @Override
                public void run() {
                    refreshNow();
                }
            });
            return;
        }
        TabSettings current = settings;
        List<Player> online = onlinePlayers();
        integrations.refreshPlayers(online);
        onlineCounts.tick(online);
        placeholders.refreshProviders();
        if (current.isPlayerNameEnabled()) {
            updatePlayerListNames(online);
        } else {
            restorePlayerListNames();
        }
        sortService.apply(online);
        long now = System.currentTimeMillis();
        for (Player viewer : online) {
            if (!visibilityService.isVisible(viewer)) {
                packetSender.sendHeaderFooter(viewer,"","");
                packetSender.removePlayerInfo(viewer,online);
                continue;
            }
            String header = renderLines(current.getHeaderLines(),viewer,now);
            String footer = renderLines(current.getFooterLines(),viewer,now);
            packetSender.sendHeaderFooter(viewer,header,footer);
        }
    }

    public boolean toggle(Player player) {
        boolean visible = visibilityService.toggle(player);
        applyVisibility(player,visible);
        return visible;
    }

    public void setVisible(Player player,boolean visible) {
        visibilityService.setVisible(player,visible);
        applyVisibility(player,visible);
    }

    private void applyVisibility(Player player,boolean visible) {
        List<Player> online = onlinePlayers();
        if (visible) {
            packetSender.addPlayerInfo(player,online);
            sortService.apply(online);
            refreshNow();
        } else {
            packetSender.sendHeaderFooter(player,"","");
            packetSender.removePlayerInfo(player,online);
        }
    }

    public void handleJoin(Player player) {
        visibilityService.remove(player);
        integrations.refreshPlayers(Collections.singletonList(player));
        refreshNow();
    }

    public void handleQuit(Player player) {
        visibilityService.remove(player);
        integrations.clearPlayer(player.getUniqueId());
        sortService.remove(player);
        lastPlayerListNames.remove(player.getUniqueId());
    }

    public void shutdown() {
        shuttingDown = true;
        BukkitTask current = refreshTask;
        if (current != null) {
            current.cancel();
            refreshTask = null;
        }
        List<Player> online = onlinePlayers();
        restorePlayerListNames();
        sortService.clearAll();
        for (Player player : online) {
            packetSender.sendHeaderFooter(player,"","");
        }
        onlineCounts.shutdown();
        integrations.shutdown();
        visibilityService.clear();
        lastPlayerListNames.clear();
    }

    public Map<String,String> createStatusPlaceholders() {
        TabSettings current = settings;
        List<Player> online = onlinePlayers();
        int visible = 0;
        for (Player player : online) {
            if (visibilityService.isVisible(player)) {
                visible++;
            }
        }
        Map<String,String> values = new LinkedHashMap<String,String>();
        values.put("server",lib.getServerId());
        values.put("interval",String.valueOf(current.getUpdateIntervalTicks()));
        values.put("enabled",String.valueOf(visible));
        values.put("online",String.valueOf(online.size()));
        values.put("header_lines",String.valueOf(current.getHeaderLines().size()));
        values.put("footer_lines",String.valueOf(current.getFooterLines().size()));
        values.put("sort",sortService.getModeName());
        values.put("name_enabled",current.isPlayerNameEnabled() ? "是" : "否");
        values.put("points",integrationMessage(integrations.getPointsStatus()));
        values.put("level",integrationMessage(integrations.getLevelStatus()));
        values.put("vip",integrationMessage(integrations.getVipStatus()));
        values.put("luckperms",integrationMessage(integrations.getLuckPermsStatus()));
        values.put("papi",integrationMessage(integrations.getPlaceholderApiStatus()));
        return values;
    }

    public TabSettings getSettings() {
        return settings;
    }

    public IntegrationManager getIntegrations() {
        return integrations;
    }

    public VisibilityService getVisibilityService() {
        return visibilityService;
    }

    public SortService getSortService() {
        return sortService;
    }

    private void updatePlayerListNames(List<Player> online) {
        long now = System.currentTimeMillis();
        TabSettings current = settings;
        for (Player target : online) {
            String template = current.getPlayerNameFormat();
            String rendered = placeholders.render(template,target,now);
            if (LegacyText.isBlank(rendered)) {
                rendered = target.getName();
            }
            rendered = LegacyText.trimVisible(rendered,current.getPlayerNameMaxVisibleLength());
            String previous = lastPlayerListNames.get(target.getUniqueId());
            if (rendered.equals(previous)) {
                continue;
            }
            try {
                target.setPlayerListName(rendered);
                lastPlayerListNames.put(target.getUniqueId(),rendered);
            } catch (Exception e) {
                logger.warn("设置玩家列表名称失败：" + target.getName() + " / " + e.getMessage());
            }
        }
    }

    private void restorePlayerListNames() {
        if (lastPlayerListNames.isEmpty()) {
            return;
        }
        for (Player player : onlinePlayers()) {
            if (!lastPlayerListNames.containsKey(player.getUniqueId())) {
                continue;
            }
            try {
                player.setPlayerListName(null);
            } catch (Exception ignored) {
                //玩家离开时无需再次恢复名称
            }
        }
        lastPlayerListNames.clear();
    }

    private String renderLines(List<String> lines,Player viewer,long now) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (String line : lines) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            String rendered = placeholders.render(line,viewer,now);
            if (rendered.isEmpty()) {
                rendered = placeholders.render(settings.getBlankLine(),viewer,now);
            }
            builder.append(rendered);
        }
        return builder.toString();
    }

    private List<Player> onlinePlayers() {
        Collection<? extends Player> online = Bukkit.getOnlinePlayers();
        if (online == null || online.isEmpty()) {
            return Collections.emptyList();
        }
        return new ArrayList<Player>(online);
    }

    private String integrationMessage(IntegrationManager.IntegrationStatus status) {
        return plugin.rawMessage("integration." + status.getMessageKey());
    }
}