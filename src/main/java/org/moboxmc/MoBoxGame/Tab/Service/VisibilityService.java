package org.moboxmc.MoBoxGame.Tab.Service;

import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本次在线期间的玩家 Tab 显示开关。
 */
public final class VisibilityService {
    private final Map<UUID,Boolean> overrides;
    private volatile boolean defaultEnabled;

    public VisibilityService(boolean defaultEnabled) {
        this.defaultEnabled = defaultEnabled;
        this.overrides = new ConcurrentHashMap<UUID,Boolean>();
    }

    public boolean isVisible(Player player) {
        Boolean override = overrides.get(player.getUniqueId());
        return override == null ? defaultEnabled : override.booleanValue();
    }

    public boolean toggle(Player player) {
        boolean visible = !isVisible(player);
        setVisible(player,visible);
        return visible;
    }

    public void setVisible(Player player,boolean visible) {
        overrides.put(player.getUniqueId(),Boolean.valueOf(visible));
    }

    public void remove(Player player) {
        if (player != null) {
            overrides.remove(player.getUniqueId());
        }
    }

    public void setDefaultEnabled(boolean defaultEnabled) {
        this.defaultEnabled = defaultEnabled;
    }

    public void clear() {
        overrides.clear();
    }
}