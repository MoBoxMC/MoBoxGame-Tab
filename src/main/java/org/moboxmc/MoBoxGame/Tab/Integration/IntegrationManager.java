package org.moboxmc.MoBoxGame.Tab.Integration;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.MoBoxGameTab;

import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 可选插件接入与异步缓存管理。
 *
 * Points、Level、VIP 的状态读取不会在 Spigot 主线程访问 MySQL；
 * PlaceholderAPI 与 LuckPerms 只读取各自插件的内存数据。
 */
public final class IntegrationManager {
    private static final String POINTS_PLUGIN = "MoBoxGame-Points";
    private static final String LEVEL_PLUGIN = "MoBoxGame-Level";
    private static final String VIP_PLUGIN = "MoBoxGame-VIP";
    private static final String PAPI_PLUGIN = "PlaceholderAPI";
    private static final String LUCKPERMS_PLUGIN = "LuckPerms";

    private final MoBoxGameTab plugin;
    private final LibLogger logger;
    private final Map<UUID,PointsCache> pointsCache;
    private final Map<UUID,LevelCache> levelCache;
    private final Map<UUID,VipCache> vipCache;
    private final Set<UUID> pointsLoading;
    private final Set<UUID> levelLoading;
    private final Set<UUID> vipLoading;

    private volatile TabSettings settings;
    private volatile PointsApiHook pointsHook;
    private volatile LevelApiHook levelHook;
    private volatile VipApiHook vipHook;
    private volatile PlaceholderApiHook placeholderApiHook;
    private volatile LuckPermsHook luckPermsHook;
    private volatile IntegrationStatus pointsStatus;
    private volatile IntegrationStatus levelStatus;
    private volatile IntegrationStatus vipStatus;
    private volatile IntegrationStatus placeholderApiStatus;
    private volatile IntegrationStatus luckPermsStatus;
    private volatile boolean shuttingDown;

    public IntegrationManager(MoBoxGameTab plugin,LibLogger logger,TabSettings settings) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件不能为空");
        }
        if (logger == null) {
            throw new IllegalArgumentException("日志接口不能为空");
        }
        this.plugin = plugin;
        this.logger = logger;
        this.pointsCache = new ConcurrentHashMap<UUID,PointsCache>();
        this.levelCache = new ConcurrentHashMap<UUID,LevelCache>();
        this.vipCache = new ConcurrentHashMap<UUID,VipCache>();
        this.pointsLoading = Collections.newSetFromMap(new ConcurrentHashMap<UUID,Boolean>());
        this.levelLoading = Collections.newSetFromMap(new ConcurrentHashMap<UUID,Boolean>());
        this.vipLoading = Collections.newSetFromMap(new ConcurrentHashMap<UUID,Boolean>());
        reload(settings);
    }

    public void reload(TabSettings newSettings) {
        this.settings = newSettings;
        this.shuttingDown = false;
        pointsCache.clear();
        levelCache.clear();
        vipCache.clear();
        pointsLoading.clear();
        levelLoading.clear();
        vipLoading.clear();
        discoverPoints();
        discoverLevel();
        discoverVip();
        discoverPlaceholderApi();
        discoverLuckPerms();
    }

    private void discoverPoints() {
        TabSettings.IntegrationSettings config = settings.getPointsSettings();
        if (!config.isEnabled()) {
            pointsHook = null;
            pointsStatus = IntegrationStatus.DISABLED;
            return;
        }
        if (!isPluginPresent(POINTS_PLUGIN)) {
            pointsHook = null;
            pointsStatus = IntegrationStatus.MISSING;
            return;
        }
        PointsApiHook hook = PointsApiHook.create(ServiceApiLookup.findPointsApi());
        pointsHook = hook;
        pointsStatus = hook == null ? IntegrationStatus.UNAVAILABLE : IntegrationStatus.CONNECTED;
    }

    private void discoverLevel() {
        TabSettings.IntegrationSettings config = settings.getLevelSettings();
        if (!config.isEnabled()) {
            levelHook = null;
            levelStatus = IntegrationStatus.DISABLED;
            return;
        }
        if (!isPluginPresent(LEVEL_PLUGIN)) {
            levelHook = null;
            levelStatus = IntegrationStatus.MISSING;
            return;
        }
        LevelApiHook hook = LevelApiHook.create(ServiceApiLookup.findLevelApi());
        levelHook = hook;
        levelStatus = hook == null ? IntegrationStatus.UNAVAILABLE : IntegrationStatus.CONNECTED;
    }

    private void discoverVip() {
        TabSettings.IntegrationSettings config = settings.getVipSettings();
        if (!config.isEnabled()) {
            vipHook = null;
            vipStatus = IntegrationStatus.DISABLED;
            return;
        }
        if (!isPluginPresent(VIP_PLUGIN)) {
            vipHook = null;
            vipStatus = IntegrationStatus.MISSING;
            return;
        }
        VipApiHook hook = VipApiHook.create(ServiceApiLookup.findVipApi());
        vipHook = hook;
        vipStatus = hook == null ? IntegrationStatus.UNAVAILABLE : IntegrationStatus.CONNECTED;
    }

    private void discoverPlaceholderApi() {
        if (!settings.isPlaceholderApiEnabled()) {
            placeholderApiHook = null;
            placeholderApiStatus = IntegrationStatus.DISABLED;
            return;
        }
        Plugin papi = Bukkit.getPluginManager().getPlugin(PAPI_PLUGIN);
        if (papi == null) {
            placeholderApiHook = null;
            placeholderApiStatus = IntegrationStatus.MISSING;
            return;
        }
        PlaceholderApiHook hook = PlaceholderApiHook.create(papi);
        placeholderApiHook = hook;
        placeholderApiStatus = hook == null ? IntegrationStatus.UNAVAILABLE : IntegrationStatus.CONNECTED;
    }

    private void discoverLuckPerms() {
        if (!settings.isLuckPermsEnabled()) {
            luckPermsHook = null;
            luckPermsStatus = IntegrationStatus.DISABLED;
            return;
        }
        Plugin luckPerms = Bukkit.getPluginManager().getPlugin(LUCKPERMS_PLUGIN);
        if (luckPerms == null) {
            luckPermsHook = null;
            luckPermsStatus = IntegrationStatus.MISSING;
            return;
        }
        LuckPermsHook hook = LuckPermsHook.create(luckPerms);
        luckPermsHook = hook;
        luckPermsStatus = hook == null ? IntegrationStatus.UNAVAILABLE : IntegrationStatus.CONNECTED;
    }

    public void refreshPlayers(Collection<? extends Player> players) {
        if (players == null || players.isEmpty()) {
            return;
        }
        for (Player player : players) {
            requestPoints(player);
            requestLevel(player);
            requestVip(player);
        }
    }

    private void requestPoints(final Player player) {
        final PointsApiHook hook = pointsHook;
        if (hook == null || !settings.getPointsSettings().isEnabled()) {
            return;
        }
        final UUID playerId = player.getUniqueId();
        if (!shouldRefresh(pointsCache.get(playerId),settings.getPointsSettings().getRefreshIntervalMillis())) {
            return;
        }
        if (!pointsLoading.add(playerId)) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin,new Runnable() {
            @Override
            public void run() {
                try {
                    long value = hook.read(playerId);
                    String formatted = hook.format(value);
                    if (!shuttingDown) {
                        pointsCache.put(playerId,new PointsCache(value,formatted,false));
                    }
                } catch (Exception e) {
                    if (!shuttingDown) {
                        PointsCache previous = pointsCache.get(playerId);
                        pointsCache.put(playerId,new PointsCache(previous == null ? null : previous.value,
                                previous == null ? null : previous.formatted,true));
                        logger.warn("异步读取 Points 失败：" + playerId + " / " + e.getMessage());
                    }
                } finally {
                    pointsLoading.remove(playerId);
                }
            }
        });
    }

    private void requestLevel(final Player player) {
        final LevelApiHook hook = levelHook;
        if (hook == null || !settings.getLevelSettings().isEnabled()) {
            return;
        }
        final UUID playerId = player.getUniqueId();
        if (!shouldRefresh(levelCache.get(playerId),settings.getLevelSettings().getRefreshIntervalMillis())) {
            return;
        }
        if (!levelLoading.add(playerId)) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin,new Runnable() {
            @Override
            public void run() {
                try {
                    LevelApiHook.LevelValue value = hook.read(playerId);
                    if (!shuttingDown) {
                        levelCache.put(playerId,new LevelCache(value,false));
                    }
                } catch (Exception e) {
                    if (!shuttingDown) {
                        LevelCache previous = levelCache.get(playerId);
                        levelCache.put(playerId,new LevelCache(previous == null ? null : previous.value,true));
                        logger.warn("异步读取 Level 失败：" + playerId + " / " + e.getMessage());
                    }
                } finally {
                    levelLoading.remove(playerId);
                }
            }
        });
    }

    private void requestVip(final Player player) {
        final VipApiHook hook = vipHook;
        if (hook == null || !settings.getVipSettings().isEnabled()) {
            return;
        }
        final UUID playerId = player.getUniqueId();
        if (!shouldRefresh(vipCache.get(playerId),settings.getVipSettings().getRefreshIntervalMillis())) {
            return;
        }
        if (!vipLoading.add(playerId)) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin,new Runnable() {
            @Override
            public void run() {
                try {
                    VipApiHook.VipValue value = hook.read(playerId);
                    if (!shuttingDown) {
                        vipCache.put(playerId,new VipCache(value,false));
                    }
                } catch (Exception e) {
                    if (!shuttingDown) {
                        VipCache previous = vipCache.get(playerId);
                        vipCache.put(playerId,new VipCache(previous == null ? null : previous.value,true));
                        logger.warn("异步读取 VIP 失败：" + playerId + " / " + e.getMessage());
                    }
                } finally {
                    vipLoading.remove(playerId);
                }
            }
        });
    }

    private boolean shouldRefresh(Object cache,long intervalMillis) {
        long loadedAt = 0L;
        if (cache instanceof PointsCache) {
            loadedAt = ((PointsCache) cache).loadedAt;
        } else if (cache instanceof LevelCache) {
            loadedAt = ((LevelCache) cache).loadedAt;
        } else if (cache instanceof VipCache) {
            loadedAt = ((VipCache) cache).loadedAt;
        }
        return loadedAt <= 0L || loadedAt + intervalMillis <= System.currentTimeMillis();
    }

    public String getPoints(UUID playerId) {
        PointsCache cache = pointsCache.get(playerId);
        if (cache == null || cache.value == null) {
            return null;
        }
        return cache.formatted == null ? String.valueOf(cache.value) : cache.formatted;
    }

    public Integer getLevel(UUID playerId) {
        LevelCache cache = levelCache.get(playerId);
        return cache == null || cache.value == null ? null : Integer.valueOf(cache.value.getLevel());
    }

    public VipApiHook.VipValue getVip(UUID playerId) {
        VipCache cache = vipCache.get(playerId);
        return cache == null ? null : cache.value;
    }

    public LuckPermsHook.UserValues getLuckPerms(Player player) {
        LuckPermsHook hook = luckPermsHook;
        return hook == null ? null : hook.read(player);
    }

    public String resolvePlaceholderApi(Player player,String text) {
        PlaceholderApiHook hook = placeholderApiHook;
        return hook == null ? text : hook.resolve(player,text);
    }

    public void clearPlayer(UUID playerId) {
        if (playerId == null) {
            return;
        }
        pointsCache.remove(playerId);
        levelCache.remove(playerId);
        vipCache.remove(playerId);
        pointsLoading.remove(playerId);
        levelLoading.remove(playerId);
        vipLoading.remove(playerId);
    }

    public IntegrationStatus getPointsStatus() {
        return pointsStatus;
    }

    public IntegrationStatus getLevelStatus() {
        return levelStatus;
    }

    public IntegrationStatus getVipStatus() {
        return vipStatus;
    }

    public IntegrationStatus getPlaceholderApiStatus() {
        return placeholderApiStatus;
    }

    public IntegrationStatus getLuckPermsStatus() {
        return luckPermsStatus;
    }

    public boolean isPlaceholderApiEnabled() {
        return settings.isPlaceholderApiEnabled();
    }

    public void shutdown() {
        shuttingDown = true;
        pointsCache.clear();
        levelCache.clear();
        vipCache.clear();
        pointsLoading.clear();
        levelLoading.clear();
        vipLoading.clear();
    }

    private boolean isPluginPresent(String pluginName) {
        return Bukkit.getPluginManager().getPlugin(pluginName) != null;
    }

    /**
     * 可选服务状态。
     */
    public enum IntegrationStatus {
        CONNECTED("connected"),
        MISSING("missing"),
        UNAVAILABLE("unavailable"),
        DISABLED("disabled");

        private final String messageKey;

        IntegrationStatus(String messageKey) {
            this.messageKey = messageKey;
        }

        public String getMessageKey() {
            return messageKey;
        }
    }

    private static final class PointsCache {
        private final Long value;
        private final String formatted;
        private final long loadedAt;

        private PointsCache(Long value,String formatted,boolean failed) {
            this.value = value;
            this.formatted = formatted;
            this.loadedAt = System.currentTimeMillis();
        }
    }

    private static final class LevelCache {
        private final LevelApiHook.LevelValue value;
        private final long loadedAt;

        private LevelCache(LevelApiHook.LevelValue value,boolean failed) {
            this.value = value;
            this.loadedAt = System.currentTimeMillis();
        }
    }

    private static final class VipCache {
        private final VipApiHook.VipValue value;
        private final long loadedAt;

        private VipCache(VipApiHook.VipValue value,boolean failed) {
            this.value = value;
            this.loadedAt = System.currentTimeMillis();
        }
    }
}