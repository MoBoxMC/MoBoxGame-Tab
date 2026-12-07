package org.moboxmc.MoBoxGame.Tab.Util;

import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 兼容 Spigot 1.8.8 的延迟读取。
 */
public final class PingResolver {
    private volatile Method getHandleMethod;
    private volatile Field pingField;
    private volatile Method spigotMethod;
    private volatile Method getPingMethod;
    private volatile boolean initialized;

    public String resolve(Player player,String fallback) {
        if (player == null) {
            return fallback;
        }
        initialize(player);
        Integer value = readFromNms(player);
        if (value == null) {
            value = readFromSpigot(player);
        }
        return value == null || value < 0 ? fallback : String.valueOf(value);
    }

    private Integer readFromNms(Player player) {
        Method handleMethod = getHandleMethod;
        Field field = pingField;
        if (handleMethod == null || field == null) {
            return null;
        }
        try {
            Object handle = handleMethod.invoke(player);
            Object value = field.get(handle);
            return value instanceof Number ? ((Number) value).intValue() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private Integer readFromSpigot(Player player) {
        Method spigot = spigotMethod;
        Method ping = getPingMethod;
        if (spigot == null || ping == null) {
            return null;
        }
        try {
            Object target = spigot.invoke(player);
            Object value = ping.invoke(target);
            return value instanceof Number ? ((Number) value).intValue() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void initialize(Player player) {
        if (initialized) {
            return;
        }
        synchronized (this) {
            if (initialized) {
                return;
            }
            try {
                Method handle = player.getClass().getMethod("getHandle");
                getHandleMethod = handle;
                pingField = findField(handle.getReturnType(),"ping");
            } catch (Exception ignored) {
                getHandleMethod = null;
                pingField = null;
            }
            try {
                Method spigot = player.getClass().getMethod("spigot");
                spigotMethod = spigot;
                getPingMethod = spigot.getReturnType().getMethod("getPing");
            } catch (Exception ignored) {
                spigotMethod = null;
                getPingMethod = null;
            }
            initialized = true;
        }
    }

    private Field findField(Class<?> type,String name) {
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}