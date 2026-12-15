package org.moboxmc.MoBoxGame.Tab.Integration;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.UUID;

/**
 * MoBoxGame-VIP 可选 API 适配器。
 */
public final class VipApiHook {
    private final Object api;
    private final Method getStatusMethod;
    private final Method getLevelMethod;
    private final Method getExpiresAtMethod;
    private final Method getDefinitionMethod;
    private final Method getDisplayNameMethod;

    private VipApiHook(Object api,Method getStatusMethod,Method getLevelMethod,Method getExpiresAtMethod,
                       Method getDefinitionMethod,Method getDisplayNameMethod) {
        this.api = api;
        this.getStatusMethod = getStatusMethod;
        this.getLevelMethod = getLevelMethod;
        this.getExpiresAtMethod = getExpiresAtMethod;
        this.getDefinitionMethod = getDefinitionMethod;
        this.getDisplayNameMethod = getDisplayNameMethod;
    }

    public static VipApiHook create(Object api) {
        if (api == null) {
            return null;
        }
        try {
            Method getStatus = api.getClass().getMethod("getStatus",UUID.class);
            Method level = getStatus.getReturnType().getMethod("getLevel");
            Method expires = getStatus.getReturnType().getMethod("getExpiresAt");
            Method definition = null;
            Method displayName = null;
            try {
                definition = api.getClass().getMethod("getLevel",int.class);
                displayName = definition.getReturnType().getMethod("getDisplayName");
            } catch (NoSuchMethodException ignored) {
                //缺少等级定义方法时使用 VIP + 等级数字
            }
            return new VipApiHook(api,getStatus,level,expires,definition,displayName);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    public VipValue read(UUID playerId) throws Exception {
        try {
            Object status = getStatusMethod.invoke(api,playerId);
            if (status == null) {
                return new VipValue(false,"",0,0L);
            }
            Object levelValue = getLevelMethod.invoke(status);
            Object expiresValue = getExpiresAtMethod.invoke(status);
            int level = levelValue instanceof Number ? ((Number) levelValue).intValue() : 0;
            long expiresAt = expiresValue instanceof Number ? ((Number) expiresValue).longValue() : 0L;
            boolean active = level > 0 && expiresAt > System.currentTimeMillis();
            return new VipValue(active,active ? readLabel(level) : "",level,expiresAt);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw new IllegalStateException(cause);
        }
    }

    private String readLabel(int level) {
        if (getDefinitionMethod == null || getDisplayNameMethod == null) {
            return "VIP " + level;
        }
        try {
            Object definition = getDefinitionMethod.invoke(api,level);
            if (definition == null) {
                return "VIP " + level;
            }
            Object value = getDisplayNameMethod.invoke(definition);
            return value == null || String.valueOf(value).trim().isEmpty()
                    ? "VIP " + level : String.valueOf(value);
        } catch (Exception ignored) {
            return "VIP " + level;
        }
    }

    /**
     * VIP 状态只读快照。
     */
    public static final class VipValue {
        private final boolean active;
        private final String label;
        private final int level;
        private final long expiresAt;

        public VipValue(boolean active,String label,int level,long expiresAt) {
            this.active = active;
            this.label = label;
            this.level = level;
            this.expiresAt = expiresAt;
        }

        public boolean isActive() {
            return isActive(System.currentTimeMillis());
        }

        public boolean isActive(long now) {
            return active && level > 0 && expiresAt > now;
        }

        public String getLabel() {
            return label;
        }

        public int getLevel() {
            return level;
        }

        public long getExpiresAt() {
            return expiresAt;
        }
    }
}