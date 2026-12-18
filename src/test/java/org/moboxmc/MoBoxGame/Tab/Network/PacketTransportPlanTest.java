package org.moboxmc.MoBoxGame.Tab.Network;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 跨版本数据包通道探测与降级计划测试。
 */
public class PacketTransportPlanTest {
    @Test
    public void detectsPaper263AndLegacySpigot188() {
        assertEquals(PacketTransportPlan.ServerFlavor.PAPER_MODERN,
                PacketTransportPlan.detectFlavor("git-Paper-277 (MC: 26.3)",
                        "net.minecraft.server.level.ServerPlayer"));
        assertEquals(PacketTransportPlan.ServerFlavor.PAPER_MODERN,
                PacketTransportPlan.detectFlavor("Paper 26.3-277-1f0289c (MC: 26.3)",
                        "net.minecraft.server.level.ServerPlayer"));
        assertEquals(PacketTransportPlan.ServerFlavor.PAPER_LEGACY,
                PacketTransportPlan.detectFlavor("git-Paper-445 (MC: 1.8.8)",
                        "net.minecraft.server.v1_8_R3.EntityPlayer"));
        assertEquals(PacketTransportPlan.ServerFlavor.SPIGOT_LEGACY,
                PacketTransportPlan.detectFlavor("git-Spigot-d43b9b3 (MC: 1.8.8)",
                        "net.minecraft.server.v1_8_R3.EntityPlayer"));
        assertEquals(PacketTransportPlan.ServerFlavor.MODERN_UNKNOWN,
                PacketTransportPlan.detectFlavor("unknown",
                        "net.minecraft.server.level.ServerPlayer"));
        assertEquals(PacketTransportPlan.ServerFlavor.UNKNOWN,
                PacketTransportPlan.detectFlavor("git-Paper-277 (MC: 26.3)",
                        "custom.PlayerProxy"));
    }

    @Test
    public void prefersPaperHeaderApiAndModernNmsPlayerInfo() {
        PacketTransportPlan plan = PacketTransportPlan.select(
                PacketTransportPlan.ServerFlavor.PAPER_MODERN,
                true,true,true,true,true,true);

        assertEquals(PacketTransportPlan.HeaderPath.PAPER_API,plan.getHeaderPath());
        assertEquals(PacketTransportPlan.PlayerInfoPath.MODERN_NMS,plan.getPlayerInfoPath());
        assertTrue(plan.isFullySupported());
        assertTrue(plan.describe().contains("setPlayerListHeaderFooter"));
        assertTrue(plan.describe().contains("ClientboundPlayerInfoUpdatePacket"));
    }

    @Test
    public void fallsBackToModernNmsHeaderWhenPaperApiMissing() {
        PacketTransportPlan plan = PacketTransportPlan.select(
                PacketTransportPlan.ServerFlavor.PAPER_MODERN,
                false,true,true,true,false,false);

        assertEquals(PacketTransportPlan.HeaderPath.MODERN_NMS,plan.getHeaderPath());
        assertEquals(PacketTransportPlan.PlayerInfoPath.MODERN_NMS,plan.getPlayerInfoPath());
        assertTrue(plan.isFullySupported());
        assertTrue(plan.describe().contains("ClientboundTabListPacket"));
    }

    @Test
    public void fallsBackToPaperPlayerInfoApiWhenModernNmsMissing() {
        PacketTransportPlan plan = PacketTransportPlan.select(
                PacketTransportPlan.ServerFlavor.PAPER_MODERN,
                true,false,false,false,true,false);

        assertEquals(PacketTransportPlan.HeaderPath.PAPER_API,plan.getHeaderPath());
        assertEquals(PacketTransportPlan.PlayerInfoPath.PAPER_API,plan.getPlayerInfoPath());
        assertTrue(plan.isFullySupported());
        assertTrue(plan.describe().contains("listPlayer/unlistPlayer"));
    }

    @Test
    public void selectsLegacyNmsForSpigot188() {
        PacketTransportPlan plan = PacketTransportPlan.select(
                PacketTransportPlan.ServerFlavor.SPIGOT_LEGACY,
                false,false,true,false,false,true);

        assertEquals(PacketTransportPlan.HeaderPath.LEGACY_1_8,plan.getHeaderPath());
        assertEquals(PacketTransportPlan.PlayerInfoPath.LEGACY_1_8,plan.getPlayerInfoPath());
        assertTrue(plan.isFullySupported());
    }

    @Test
    public void degradesSafelyWhenNoChannelAvailable() {
        PacketTransportPlan plan = PacketTransportPlan.select(
                PacketTransportPlan.ServerFlavor.UNKNOWN,
                false,false,false,false,false,false);

        assertEquals(PacketTransportPlan.HeaderPath.NONE,plan.getHeaderPath());
        assertEquals(PacketTransportPlan.PlayerInfoPath.NONE,plan.getPlayerInfoPath());
        assertFalse(plan.isFullySupported());
        assertTrue(plan.describe().contains("不可用"));
    }

    @Test
    public void keepsSupportedHeaderWhenPlayerInfoHasNoChannel() {
        PacketTransportPlan plan = PacketTransportPlan.select(
                PacketTransportPlan.ServerFlavor.PAPER_MODERN,
                true,false,false,false,false,false);

        assertEquals(PacketTransportPlan.HeaderPath.PAPER_API,plan.getHeaderPath());
        assertEquals(PacketTransportPlan.PlayerInfoPath.NONE,plan.getPlayerInfoPath());
        assertFalse(plan.isFullySupported());
    }

    @Test
    public void packetSenderDescribesWaitingStateBeforeFirstPlayer() {
        PacketSender sender = new PacketSender(new StubLogger());
        assertTrue(sender.getTransportDescription().contains("等待在线玩家"));
    }

    private static final class StubLogger implements org.moboxmc.MoBoxGame.Lib.Platform.LibLogger {
        @Override
        public void info(String message) {
        }

        @Override
        public void warn(String message) {
        }

        @Override
        public void error(String message) {
        }

        @Override
        public void error(String message,Throwable throwable) {
        }

        @Override
        public void debug(String message) {
        }

        @Override
        public boolean isDebug() {
            return false;
        }

        @Override
        public void setDebug(boolean debug) {
        }
    }
}