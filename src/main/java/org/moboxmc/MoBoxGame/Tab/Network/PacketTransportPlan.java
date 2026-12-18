package org.moboxmc.MoBoxGame.Tab.Network;

import java.util.Locale;

/**
 * Tab 数据包传输路径的版本探测与降级计划。
 *
 * 只使用标准 Java 类型，不访问 Bukkit 或 NMS，便于单元测试验证。
 */
final class PacketTransportPlan {
    enum ServerFlavor {
        PAPER_MODERN("Paper 现代服务端"),
        PAPER_LEGACY("Paper 旧版服务端"),
        SPIGOT_MODERN("Spigot 现代服务端"),
        SPIGOT_LEGACY("Spigot 旧版服务端"),
        MODERN_UNKNOWN("现代服务端"),
        LEGACY_UNKNOWN("旧版服务端"),
        UNKNOWN("未知服务端");

        private final String description;

        ServerFlavor(String description) {
            this.description = description;
        }

        String getDescription() {
            return description;
        }
    }

    enum HeaderPath {
        PAPER_API("Paper setPlayerListHeaderFooter API"),
        MODERN_NMS("26.3 NMS ClientboundTabListPacket"),
        LEGACY_1_8("1.8.8 NMS PacketPlayOutPlayerListHeaderFooter"),
        NONE("不可用");

        private final String description;

        HeaderPath(String description) {
            this.description = description;
        }

        String getDescription() {
            return description;
        }
    }

    enum PlayerInfoPath {
        MODERN_NMS("26.3 NMS ClientboundPlayerInfoUpdatePacket"),
        PAPER_API("Paper listPlayer/unlistPlayer API"),
        LEGACY_1_8("1.8.8 NMS PacketPlayOutPlayerInfo"),
        NONE("不可用");

        private final String description;

        PlayerInfoPath(String description) {
            this.description = description;
        }

        String getDescription() {
            return description;
        }
    }

    private final ServerFlavor flavor;
    private final HeaderPath headerPath;
    private final PlayerInfoPath playerInfoPath;

    private PacketTransportPlan(ServerFlavor flavor,HeaderPath headerPath,PlayerInfoPath playerInfoPath) {
        this.flavor = flavor;
        this.headerPath = headerPath;
        this.playerInfoPath = playerInfoPath;
    }

    static ServerFlavor detectFlavor(String serverVersion,String handleClassName) {
        String version = serverVersion == null ? "" : serverVersion.toLowerCase(Locale.ROOT);
        boolean paper = version.indexOf("paper") >= 0;
        boolean spigot = version.indexOf("spigot") >= 0 || version.indexOf("craftbukkit") >= 0;
        if (isModernHandle(handleClassName)) {
            if (paper) {
                return ServerFlavor.PAPER_MODERN;
            }
            if (spigot) {
                return ServerFlavor.SPIGOT_MODERN;
            }
            return ServerFlavor.MODERN_UNKNOWN;
        }
        if (isLegacyHandle(handleClassName)) {
            if (paper) {
                return ServerFlavor.PAPER_LEGACY;
            }
            if (spigot) {
                return ServerFlavor.SPIGOT_LEGACY;
            }
            return ServerFlavor.LEGACY_UNKNOWN;
        }
        return ServerFlavor.UNKNOWN;
    }

    static boolean isModernHandle(String className) {
        if (className == null) {
            return false;
        }
        return "net.minecraft.server.level.ServerPlayer".equals(className)
                || className.endsWith(".ServerPlayer");
    }

    static boolean isLegacyHandle(String className) {
        if (className == null) {
            return false;
        }
        return className.startsWith("net.minecraft.server.v1_")
                && className.endsWith(".EntityPlayer");
    }

    static PacketTransportPlan select(ServerFlavor flavor,
                                      boolean paperHeaderApi,
                                      boolean modernNmsHeader,
                                      boolean legacyNmsHeader,
                                      boolean modernNmsPlayerInfo,
                                      boolean paperPlayerInfoApi,
                                      boolean legacyNmsPlayerInfo) {
        HeaderPath header = paperHeaderApi ? HeaderPath.PAPER_API
                : modernNmsHeader ? HeaderPath.MODERN_NMS
                : legacyNmsHeader ? HeaderPath.LEGACY_1_8 : HeaderPath.NONE;
        PlayerInfoPath playerInfo = modernNmsPlayerInfo ? PlayerInfoPath.MODERN_NMS
                : paperPlayerInfoApi ? PlayerInfoPath.PAPER_API
                : legacyNmsPlayerInfo ? PlayerInfoPath.LEGACY_1_8 : PlayerInfoPath.NONE;
        return new PacketTransportPlan(flavor == null ? ServerFlavor.UNKNOWN : flavor,header,playerInfo);
    }

    ServerFlavor getFlavor() {
        return flavor;
    }

    HeaderPath getHeaderPath() {
        return headerPath;
    }

    PlayerInfoPath getPlayerInfoPath() {
        return playerInfoPath;
    }

    boolean isFullySupported() {
        return headerPath != HeaderPath.NONE && playerInfoPath != PlayerInfoPath.NONE;
    }

    String describe() {
        return flavor.getDescription()
                + "，页眉页脚=" + headerPath.getDescription()
                + "，玩家信息=" + playerInfoPath.getDescription();
    }
}