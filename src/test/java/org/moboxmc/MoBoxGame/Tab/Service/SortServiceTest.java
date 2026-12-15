package org.moboxmc.MoBoxGame.Tab.Service;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Integration.VipApiHook;

import java.net.URL;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 排序、VIP 合成权重与托管 Team 规则测试。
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

    @Test
    public void sortRanksUsesWeightThenNameThenUuid() {
        UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
        List<SortService.RankedPlayer> sorted = SortService.sortRanks(Arrays.asList(
                new SortService.RankedPlayer("Alex",second,100),
                new SortService.RankedPlayer("Admin",first,900),
                new SortService.RankedPlayer("Alex",first,100)
        ));

        assertEquals("Admin",sorted.get(0).getName());
        assertEquals(first,sorted.get(1).getPlayerId());
        assertEquals(second,sorted.get(2).getPlayerId());
    }

    @Test
    public void buildPlacementsSkipsProtectedEntriesAndKeepsIndexOrder() {
        Set<String> protectedEntries = new HashSet<String>();
        protectedEntries.add("Bob");
        List<SortService.TeamPlacement> placements = SortService.buildPlacements(
                Arrays.asList("Alice","Bob","Cara","Alice"),protectedEntries,
                SortService.TEAM_PREFIX);

        assertEquals(2,placements.size());
        assertEquals("Alice",placements.get(0).getPlayerName());
        assertEquals("tbtab000000000",placements.get(0).getTeamName());
        assertEquals("Cara",placements.get(1).getPlayerName());
        assertEquals("tbtab000000002",placements.get(1).getTeamName());
    }

    @Test
    public void managedTeamPatternRecognizesCurrentAndLegacyFormats() {
        assertTrue(SortService.isManagedTeamName("tbtab000000000"));
        assertTrue(SortService.isManagedTeamName("tbaadcd000000000"));
        assertTrue(SortService.isManagedTeamName("tbabcdef01234567"));
        assertTrue(SortService.isManagedTeamName("tb00000000000000"));
        assertTrue(SortService.teamName(SortService.TEAM_PREFIX,123).length() <= 16);
    }

    @Test
    public void managedTeamPatternDoesNotTouchSidebarOrThirdPartyTeams() {
        assertFalse(SortService.isManagedTeamName("mbsl000000000000"));
        assertFalse(SortService.isManagedTeamName("mbslabcd12345678"));
        assertFalse(SortService.isManagedTeamName("sidebar000000000"));
        assertFalse(SortService.isManagedTeamName("tbtab00000000"));
        assertFalse(SortService.isManagedTeamName("tbtab00000000x"));
        assertFalse(SortService.isManagedTeamName("tbaadcd00000000"));
        assertFalse(SortService.isManagedTeamName("tbaadcd0000000000"));
        assertFalse(SortService.isManagedTeamName("tbaadcg000000000"));
        assertFalse(SortService.isManagedTeamName("tbaadcd00000000a"));
        assertFalse(SortService.isManagedTeamName(null));
    }
    private TabSettings settings() throws Exception {
        URL url = getClass().getClassLoader().getResource("moboxgame/tab/config.yml");
        assertNotNull("缺少主配置资源",url);
        return TabSettings.load(new YamlConfig(Paths.get(url.toURI())));
    }
}