package org.moboxmc.MoBoxGame.Tab.Integration;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * MoBoxGame-Level 可选 API 适配器。
 *
 * getAccount 会访问 MySQL，只能在异步线程调用。
 */
public final class LevelApiHook {
    private final Object api;
    private final Method getAccountMethod;
    private final Method getPointsMethod;
    private final Method getLevelMethod;

    private LevelApiHook(Object api,Method getAccountMethod,Method getPointsMethod,Method getLevelMethod) {
        this.api = api;
        this.getAccountMethod = getAccountMethod;
        this.getPointsMethod = getPointsMethod;
        this.getLevelMethod = getLevelMethod;
    }

    public static LevelApiHook create(Object api) {
        if (api == null) {
            return null;
        }
        try {
            Method getAccount = api.getClass().getMethod("getAccount",UUID.class);
            Method points = getAccount.getReturnType().getMethod("getPoints");
            Method level = getAccount.getReturnType().getMethod("getLevel");
            return new LevelApiHook(api,getAccount,points,level);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    public LevelValue read(UUID playerId) throws Exception {
        try {
            Object account = getAccountMethod.invoke(api,playerId);
            if (account == null) {
                return null;
            }
            Object pointsValue = getPointsMethod.invoke(account);
            Object levelValue = getLevelMethod.invoke(account);
            long points = pointsValue instanceof Number ? ((Number) pointsValue).longValue() : 0L;
            int level = levelValue instanceof Number ? ((Number) levelValue).intValue() : 0;
            return new LevelValue(points,level);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new IllegalStateException(cause);
        }
    }

    /**
     * 等级与积分只读快照。
     */
    public static final class LevelValue {
        private final long points;
        private final int level;

        private LevelValue(long points,int level) {
            this.points = points;
            this.level = level;
        }

        public long getPoints() {
            return points;
        }

        public int getLevel() {
            return level;
        }
    }
}