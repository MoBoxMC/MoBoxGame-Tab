package org.moboxmc.MoBoxGame.Tab.Integration;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * LuckPerms 可选适配器。
 *
 * 通过 LuckPerms 插件自身 ClassLoader 获取 API 类，不把 LuckPerms 变成编译依赖。
 */
public final class LuckPermsHook {
    private final Object userManager;
    private final Method getUserMethod;
    private final Method getCachedDataMethod;
    private final Method getMetaDataMethod;
    private final Method getPrefixMethod;
    private final Method getSuffixMethod;
    private final Method getPrimaryGroupMethod;

    private LuckPermsHook(Object userManager,Method getUserMethod,Method getCachedDataMethod,
                          Method getMetaDataMethod,Method getPrefixMethod,Method getSuffixMethod,
                          Method getPrimaryGroupMethod) {
        this.userManager = userManager;
        this.getUserMethod = getUserMethod;
        this.getCachedDataMethod = getCachedDataMethod;
        this.getMetaDataMethod = getMetaDataMethod;
        this.getPrefixMethod = getPrefixMethod;
        this.getSuffixMethod = getSuffixMethod;
        this.getPrimaryGroupMethod = getPrimaryGroupMethod;
    }

    public static LuckPermsHook create(Plugin luckPermsPlugin) {
        if (luckPermsPlugin == null) {
            return null;
        }
        try {
            ClassLoader loader = luckPermsPlugin.getClass().getClassLoader();
            Class<?> providerClass = Class.forName("net.luckperms.api.LuckPermsProvider",true,loader);
            Object luckPerms = providerClass.getMethod("get").invoke(null);
            Object userManager = luckPerms.getClass().getMethod("getUserManager").invoke(luckPerms);
            Class<?> userManagerClass = userManager.getClass();
            Method getUser = userManagerClass.getMethod("getUser",UUID.class);
            Class<?> userClass = getUser.getReturnType();
            Method getCachedData = userClass.getMethod("getCachedData");
            Class<?> cachedDataClass = getCachedData.getReturnType();
            Method getMetaData = cachedDataClass.getMethod("getMetaData");
            Class<?> metaDataClass = getMetaData.getReturnType();
            Method getPrefix = findStringMethod(metaDataClass,"getPrefix");
            Method getSuffix = findStringMethod(metaDataClass,"getSuffix");
            Method getPrimaryGroup = findStringMethod(userClass,"getPrimaryGroup");
            return new LuckPermsHook(userManager,getUser,getCachedData,getMetaData,
                    getPrefix,getSuffix,getPrimaryGroup);
        } catch (Exception ignored) {
            return null;
        }
    }

    public UserValues read(Player player) {
        try {
            Object user = getUserMethod.invoke(userManager,player.getUniqueId());
            if (user == null) {
                return null;
            }
            Object cachedData = getCachedDataMethod.invoke(user);
            Object metaData = getMetaDataMethod.invoke(cachedData);
            String prefix = getPrefixMethod == null ? "" : stringValue(getPrefixMethod.invoke(metaData));
            String suffix = getSuffixMethod == null ? "" : stringValue(getSuffixMethod.invoke(metaData));
            String group = getPrimaryGroupMethod == null ? "" : stringValue(getPrimaryGroupMethod.invoke(user));
            return new UserValues(prefix,suffix,group);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Method findStringMethod(Class<?> type,String name) {
        try {
            Method method = type.getMethod(name);
            Class<?> returnType = method.getReturnType();
            if (returnType == String.class || returnType == Object.class) {
                return method;
            }
        } catch (NoSuchMethodException ignored) {
            //缺少字段时保持空字符串
        }
        return null;
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * LuckPerms 展示数据。
     */
    public static final class UserValues {
        private final String prefix;
        private final String suffix;
        private final String group;

        private UserValues(String prefix,String suffix,String group) {
            this.prefix = prefix;
            this.suffix = suffix;
            this.group = group;
        }

        public String getPrefix() {
            return prefix;
        }

        public String getSuffix() {
            return suffix;
        }

        public String getGroup() {
            return group;
        }
    }
}