package org.moboxmc.MoBoxGame.Tab.Integration;

import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

/**
 * 通过 Bukkit ServicesManager 查找可选插件 API。
 *
 * 不直接引用其他插件类，避免可选插件缺失时触发类加载失败。
 */
public final class ServiceApiLookup {
    private static final String POINTS_API = "org.moboxmc.MoBoxGame.Points.API.PointsApi";
    private static final String LEVEL_API = "org.moboxmc.MoBoxGame.Level.API.MoBoxGameLevelApi";
    private static final String VIP_API = "org.moboxmc.MoBoxGame.VIP.API.VipApi";

    private ServiceApiLookup() {
    }

    public static Object findPointsApi() {
        return findExact(POINTS_API);
    }

    public static Object findLevelApi() {
        return findExact(LEVEL_API);
    }

    public static Object findVipApi() {
        return findExact(VIP_API);
    }

    private static Object findExact(String className) {
        for (Class<?> serviceClass : Bukkit.getServicesManager().getKnownServices()) {
            if (!className.equals(serviceClass.getName())) {
                continue;
            }
            RegisteredServiceProvider<?> registration =
                    Bukkit.getServicesManager().getRegistration(serviceClass);
            return registration == null ? null : registration.getProvider();
        }
        return null;
    }
}