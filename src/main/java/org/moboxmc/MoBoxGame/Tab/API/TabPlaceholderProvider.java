package org.moboxmc.MoBoxGame.Tab.API;

import org.bukkit.entity.Player;

/**
 * MoBoxGame-Tab 外部占位符扩展接口。
 *
 * <p>插件通过 Bukkit ServicesManager 注册本接口。Tab 插件会在内置占位符之后、
 * 未知占位符回退之前调用 resolve。返回值 null 表示该 provider 不认识此键。</p>
 */
public interface TabPlaceholderProvider {
    String API_VERSION = "1.0";

    String getApiVersion();

    /**
     * 解析占位符。
     *
     * @param player 目标玩家，不一定是当前查看 Tab 的玩家
     * @param key 不含花括号的小写占位符键，例如 points_rank
     * @return 解析结果；不认识此键时返回 null
     */
    String resolve(Player player,String key);
}