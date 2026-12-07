package org.moboxmc.MoBoxGame.Tab.Util;

import org.bukkit.Bukkit;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 从 1.8.8 服务端 recentTps 字段读取最近一分钟 TPS。
 */
public final class TpsResolver {
    private volatile boolean initialized;
    private volatile long lastReadAt;
    private volatile double lastValue = -1.0D;
    private volatile Method getServerMethod;
    private volatile Field recentTpsField;

    public double resolve() {
        long now = System.currentTimeMillis();
        if (lastReadAt > 0L && now - lastReadAt < 500L) {
            return lastValue;
        }
        initialize();
        Method method = getServerMethod;
        Field field = recentTpsField;
        if (method == null || field == null) {
            lastReadAt = now;
            lastValue = -1.0D;
            return lastValue;
        }
        try {
            Object server = method.invoke(Bukkit.getServer());
            Object value = field.get(server);
            if (!(value instanceof double[])) {
                lastReadAt = now;
                lastValue = -1.0D;
                return lastValue;
            }
            double[] values = (double[]) value;
            lastReadAt = now;
            lastValue = values.length == 0 ? -1.0D : values[0];
            return lastValue;
        } catch (Exception ignored) {
            lastReadAt = now;
            lastValue = -1.0D;
            return lastValue;
        }
    }

    private void initialize() {
        if (initialized) {
            return;
        }
        synchronized (this) {
            if (initialized) {
                return;
            }
            try {
                Method method = Bukkit.getServer().getClass().getMethod("getServer");
                Object handle = method.invoke(Bukkit.getServer());
                Field field = findField(handle.getClass(),"recentTps");
                if (field != null) {
                    getServerMethod = method;
                    recentTpsField = field;
                }
            } catch (Exception ignored) {
                getServerMethod = null;
                recentTpsField = null;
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