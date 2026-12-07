package org.moboxmc.MoBoxGame.Tab.Integration;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * MoBoxGame-Points 可选 API 适配器。
 */
public final class PointsApiHook {
    private final Object api;
    private final Method getBalanceMethod;
    private final Method formatPointsMethod;

    private PointsApiHook(Object api,Method getBalanceMethod,Method formatPointsMethod) {
        this.api = api;
        this.getBalanceMethod = getBalanceMethod;
        this.formatPointsMethod = formatPointsMethod;
    }

    public static PointsApiHook create(Object api) {
        if (api == null) {
            return null;
        }
        try {
            Method balance = api.getClass().getMethod("getBalance",UUID.class);
            Method format = findMethod(api.getClass(),"formatPoints",long.class);
            return new PointsApiHook(api,balance,format);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    public long read(UUID playerId) throws Exception {
        try {
            Object value = getBalanceMethod.invoke(api,playerId);
            if (value instanceof Number) {
                return ((Number) value).longValue();
            }
            return 0L;
        } catch (InvocationTargetException e) {
            throw causeOf(e);
        }
    }

    public String format(long points) {
        if (formatPointsMethod == null) {
            return null;
        }
        try {
            Object value = formatPointsMethod.invoke(api,points);
            return value == null ? null : String.valueOf(value);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Method findMethod(Class<?> type,String name,Class<?>... parameterTypes) {
        try {
            return type.getMethod(name,parameterTypes);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static Exception causeOf(InvocationTargetException exception) {
        Throwable cause = exception.getCause() == null ? exception : exception.getCause();
        if (cause instanceof Exception) {
            return (Exception) cause;
        }
        return new IllegalStateException(cause);
    }
}