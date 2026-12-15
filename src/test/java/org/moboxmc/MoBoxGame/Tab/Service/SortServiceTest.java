package org.moboxmc.MoBoxGame.Tab.Service;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Integration.VipApiHook;

import java.net.URL;
import java.nio.file.Paths;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * VIP 合成排序逻辑测试。
 */
public class SortServiceTest {
    @Test
    public void vipLevelsIncreaseCompositeWeight() throws Exception {
        TabSettings.SortSettings settings = settings().getSortSettings();
        int previous = 0;
        for (int level = 1; level <= 6; level++) {
            int weight = SortService.compositeWeight(settings,0,level);
            assertEquals(level * 100,weight);
            assertTrue(weight > previous);
            previous = weight;
        }
    }

    @Test
    public void adminAndOwnerOutrankOrdinaryVipSix() throws Exception {
        TabSettings.SortSettings settings = settings().getSortSettings();
        int vipSix = SortService.compositeWeight(settings,0,6);
        int admin = SortService.compositeWeight(settings,900,0);
        int owner = SortService.compositeWeight(settings,1000,0);

        assertTrue(admin > vipSix);
        assertTrue(owner > admin);
    }

    @Test
    public void expiredOrMissingVipFallsBackToPermissionWeight() throws Exception {
        TabSettings.SortSettings settings = settings().getSortSettings();
        long now = 1000L;
        VipApiHook.VipValue active = new VipApiHook.VipValue(true,"VIP 6",6,now + 1000L);
        VipApiHook.VipValue expired = new VipApiHook.VipValue(true,"VIP 6",6,now - 1L);

        assertEquals(6,SortService.effectiveVipLevel(active,now));
        assertEquals(0,SortService.effectiveVipLevel(expired,now));
        assertEquals(0,SortService.effectiveVipLevel(null,now));
        assertEquals(900,SortService.compositeWeight(settings,900,
                SortService.effectiveVipLevel(expired,now)));
    }

    @Test
    public void sameNameUsesStableUuidOrder() {
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        int forward = SortService.compareRank("Alex",first,100,"Alex",second,100);
        int reverse = SortService.compareRank("Alex",second,100,"Alex",first,100);

        assertNotEquals(0,forward);
        assertEquals(-forward,reverse);
    }

    private TabSettings settings() throws Exception {
        URL url = getClass().getClassLoader().getResource("moboxgame/tab/config.yml");
        assertNotNull("缺少主配置资源",url);
        return TabSettings.load(new YamlConfig(Paths.get(url.toURI())));
    }
}