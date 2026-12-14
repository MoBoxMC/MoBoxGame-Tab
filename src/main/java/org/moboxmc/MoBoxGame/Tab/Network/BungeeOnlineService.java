package org.moboxmc.MoBoxGame.Tab.Network;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通过 BungeeCord PlayerCount 插件消息缓存大厅与全服在线人数。
 *
 * 请求只发送插件消息，不等待响应；缓存过期时回退当前服务器在线人数。
 */
public final class BungeeOnlineService implements PluginMessageListener {
    private static final String CHANNEL = "BungeeCord";
    private static final String PLAYER_COUNT = "PlayerCount";
    private static final String ALL = "ALL";

    private final Plugin plugin;
    private final LibLogger logger;
    private final Map<String,Integer> lobbyCounts;
    private final Set<String> pendingLobbyCounts;
    private final Set<String> warningCache;
    private volatile TabSettings.OnlineCountSettings settings;
    private volatile boolean registered;
    private volatile long lastRequestAt;
    private volatile long globalUpdatedAt;
    private volatile long lobbyUpdatedAt;
    private volatile int globalCount = -1;
    private volatile int lobbyCount = -1;

    public BungeeOnlineService(Plugin plugin,LibLogger logger,
                               TabSettings.OnlineCountSettings settings) {
        if (plugin == null) {
            throw new IllegalArgumentException("插件不能为空");
        }
        if (logger == null) {
            throw new IllegalArgumentException("日志接口不能为空");
        }
        this.plugin = plugin;
        this.logger = logger;
        this.settings = settings;
        this.lobbyCounts = new ConcurrentHashMap<String,Integer>();
        this.pendingLobbyCounts = Collections.newSetFromMap(
                new ConcurrentHashMap<String,Boolean>());
        this.warningCache = Collections.newSetFromMap(
                new ConcurrentHashMap<String,Boolean>());
    }

    public void start() {
        if (registered) {
            return;
        }
        Bukkit.getMessenger().registerOutgoingPluginChannel(plugin,CHANNEL);
        Bukkit.getMessenger().registerIncomingPluginChannel(plugin,CHANNEL,this);
        registered = true;
    }

    public void reload(TabSettings.OnlineCountSettings newSettings) {
        this.settings = newSettings;
        this.lastRequestAt = 0L;
        clearCache();
    }

    public void tick(Collection<? extends Player> onlinePlayers) {
        TabSettings.OnlineCountSettings current = settings;
        if (!current.isEnabled() || onlinePlayers == null || onlinePlayers.isEmpty()) {
            return;
        }
        if (!Bukkit.isPrimaryThread()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (lastRequestAt > 0L
                && now - lastRequestAt < current.getRefreshIntervalMillis()) {
            return;
        }
        Player carrier = firstOnline(onlinePlayers);
        if (carrier == null) {
            return;
        }
        this.lastRequestAt = now;
        sendRequest(carrier,ALL);

        List<String> lobbyServers = current.getLobbyServers();
        if (lobbyServers.isEmpty()) {
            return;
        }
        pendingLobbyCounts.clear();
        lobbyCounts.clear();
        lobbyCount = -1;
        for (String server : lobbyServers) {
            String key = key(server);
            pendingLobbyCounts.add(key);
            sendRequest(carrier,server);
        }
    }

    public int getGlobalOnline(int currentOnline) {
        return isFresh(globalUpdatedAt) && globalCount >= 0 ? globalCount : currentOnline;
    }

    public int getLobbyOnline(int currentOnline) {
        if (!settings.isEnabled() || settings.getLobbyServers().isEmpty()) {
            return currentOnline;
        }
        return isFresh(lobbyUpdatedAt) && lobbyCount >= 0 ? lobbyCount : currentOnline;
    }

    public void shutdown() {
        if (!registered) {
            return;
        }
        Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin,CHANNEL,this);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(plugin,CHANNEL);
        registered = false;
        clearCache();
    }

    @Override
    public void onPluginMessageReceived(String channel,Player player,byte[] data) {
        if (!CHANNEL.equals(channel)) {
            return;
        }
        BungeeCountResponse response = parsePlayerCountResponse(data);
        if (response == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (ALL.equalsIgnoreCase(response.getTarget())) {
            globalCount = response.getCount();
            globalUpdatedAt = now;
            return;
        }
        String responseKey = key(response.getTarget());
        if (!pendingLobbyCounts.remove(responseKey)) {
            return;
        }
        lobbyCounts.put(responseKey,Integer.valueOf(response.getCount()));
        if (!pendingLobbyCounts.isEmpty()) {
            return;
        }
        int sum = 0;
        for (String server : settings.getLobbyServers()) {
            Integer value = lobbyCounts.get(key(server));
            if (value == null) {
                return;
            }
            sum += value.intValue();
        }
        lobbyCount = sum;
        lobbyUpdatedAt = now;
    }

    static BungeeCountResponse parsePlayerCountResponse(byte[] data) {
        if (data == null || data.length == 0) {
            return null;
        }
        DataInputStream input = null;
        try {
            input = new DataInputStream(new ByteArrayInputStream(data));
            String subchannel = input.readUTF();
            if (!PLAYER_COUNT.equals(subchannel)) {
                return null;
            }
            String target = input.readUTF();
            int count = input.readInt();
            return new BungeeCountResponse(target,count);
        } catch (IOException ignored) {
            return null;
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (IOException ignored) {
                    //关闭失败不影响缓存
                }
            }
        }
    }

    private boolean sendRequest(Player carrier,String target) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = null;
        try {
            output = new DataOutputStream(buffer);
            output.writeUTF(PLAYER_COUNT);
            output.writeUTF(target);
            output.flush();
            carrier.sendPluginMessage(plugin,CHANNEL,buffer.toByteArray());
            return true;
        } catch (Exception e) {
            if (warningCache.add("send:" + target)) {
                logger.warn("BungeeCord 在线人数请求失败：" + target + " / " + e.getMessage());
            }
            return false;
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (IOException ignored) {
                    //内存流关闭失败无需处理
                }
            }
        }
    }

    private Player firstOnline(Collection<? extends Player> onlinePlayers) {
        for (Player player : onlinePlayers) {
            if (player != null && player.isOnline()) {
                return player;
            }
        }
        return null;
    }

    private boolean isFresh(long updatedAt) {
        if (!settings.isEnabled() || updatedAt <= 0L) {
            return false;
        }
        long staleAfter = Math.max(15000L,settings.getRefreshIntervalMillis() * 3L);
        return System.currentTimeMillis() - updatedAt <= staleAfter;
    }

    private String key(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private void clearCache() {
        globalCount = -1;
        lobbyCount = -1;
        globalUpdatedAt = 0L;
        lobbyUpdatedAt = 0L;
        lobbyCounts.clear();
        pendingLobbyCounts.clear();
    }

    /**
     * BungeeCord PlayerCount 响应。
     */
    static final class BungeeCountResponse {
        private final String target;
        private final int count;

        private BungeeCountResponse(String target,int count) {
            this.target = target;
            this.count = count;
        }

        public String getTarget() {
            return target;
        }

        public int getCount() {
            return count;
        }
    }
}