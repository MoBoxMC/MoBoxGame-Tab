package org.moboxmc.MoBoxGame.Tab.Config;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 主配置解析测试。
 */
public class TabSettingsTest {
    @Test
    public void defaultConfigLoadsFinalLayout() throws Exception {
        TabSettings settings = TabSettings.load(config("moboxgame/tab/config.yml"));

        assertEquals(1,settings.getConfigVersion());
        assertTrue(settings.isDefaultEnabled());
        assertEquals(20,settings.getUpdateIntervalTicks());
        assertEquals(1,settings.getHeaderLines().size());
        assertEquals(3,settings.getFooterLines().size());
        assertEquals(TabSettings.SortMode.VIP,settings.getSortSettings().getMode());
        assertEquals(1000,settings.getSortSettings().getPermissionWeights().get(
                "moboxgame.tab.sort.owner").intValue());
        assertEquals(900,settings.getSortSettings().getPermissionWeights().get(
                "moboxgame.tab.sort.admin").intValue());
        assertEquals(600,settings.getSortSettings().getVipLevelWeights().get(
                Integer.valueOf(6)).intValue());
        assertEquals(100,settings.getSortSettings().getVipLevelWeights().get(
                Integer.valueOf(1)).intValue());
        assertTrue(settings.isPlayerNameEnabled());
        assertEquals("{title_colored}&7[&aLv.{level}&7] &f{player} &a{ping}ms",
                settings.getPlayerNameFormat());
        assertEquals(40,settings.getPlayerNameMaxVisibleLength());
        assertTrue(settings.getOnlineCountSettings().isEnabled());
        assertEquals(5,settings.getOnlineCountSettings().getRefreshIntervalSeconds());
        assertTrue(settings.getOnlineCountSettings().getLobbyServers().isEmpty());
        assertTrue(settings.isPlaceholderApiEnabled());
        assertTrue(settings.isLuckPermsEnabled());
    }

    @Test
    public void allRequiredPlaceholdersHaveDefaults() throws Exception {
        TabSettings settings = TabSettings.load(config("moboxgame/tab/config.yml"));
        TabSettings.PlaceholderDefaults defaults = settings.getDefaults();

        assertNotNull(defaults.get("player"));
        assertNotNull(defaults.get("display_name"));
        assertNotNull(defaults.get("online"));
        assertEquals("0",defaults.get("lobby_online"));
        assertEquals("0",defaults.get("global_online"));
        assertNotNull(defaults.get("max_players"));
        assertNotNull(defaults.get("server"));
        assertNotNull(defaults.get("ping"));
        assertNotNull(defaults.get("time"));
        assertNotNull(defaults.get("date"));
        assertNotNull(defaults.get("points"));
        assertNotNull(defaults.get("level"));
        assertNotNull(defaults.get("vip"));
        assertNotNull(defaults.get("vip_expiry"));
        assertNotNull(defaults.get("tps"));
        assertEquals("",defaults.get("role"));
        assertEquals("",defaults.get("role_colored"));
        assertEquals("",defaults.get("role_id"));
        assertEquals("",defaults.get("title_colored"));
        assertEquals("?",defaults.getUnknown());
    }

    @Test(expected = IllegalArgumentException.class)
    public void futureConfigVersionIsRejected() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("config-version: 1",
                "config-version: 2");
        TabSettings.load(tempConfig(source));
    }

    @Test
    public void lobbyServersAreParsedAndDeduplicated() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("    lobby-servers: []",
                "    lobby-servers:\n      - \"lobby-01\"\n      - \"LOBBY-01\"\n      - \"lobby-02\"");
        TabSettings settings = TabSettings.load(tempConfig(source));

        assertEquals(2,settings.getOnlineCountSettings().getLobbyServers().size());
        assertEquals("lobby-01",settings.getOnlineCountSettings().getLobbyServers().get(0));
        assertEquals("lobby-02",settings.getOnlineCountSettings().getLobbyServers().get(1));
    }
    @Test(expected = IllegalArgumentException.class)
    public void invalidSortModeIsRejected() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("mode: vip",
                "mode: unsupported");
        TabSettings.load(tempConfig(source));
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidVipLevelWeightIsRejected() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("    6: 600","    7: 600");
        TabSettings.load(tempConfig(source));
    }
    @Test(expected = IllegalArgumentException.class)
    public void moreThanThreeHeaderLinesIsRejected() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("max-header-lines: 3",
                "max-header-lines: 4");
        TabSettings.load(tempConfig(source));
    }

    @Test
    public void configuredLinesAreCappedByLimit() throws Exception {
        String source = read("moboxgame/tab/config.yml")
                .replace("max-header-lines: 3","max-header-lines: 1")
                .replace("max-footer-lines: 3","max-footer-lines: 1");
        TabSettings settings = TabSettings.load(tempConfig(source));

        assertEquals(1,settings.getHeaderLines().size());
        assertEquals(1,settings.getFooterLines().size());
        assertEquals("&b&lMoBoxGame &7| &b墨盒次元",settings.getHeaderLines().get(0));
        assertEquals("&7当前服务器：&f{server}",settings.getFooterLines().get(0));
    }

    private YamlConfig config(String resource) throws Exception {
        return new YamlConfig(resourcePath(resource));
    }

    private String read(String resource) throws Exception {
        return new String(Files.readAllBytes(resourcePath(resource)),StandardCharsets.UTF_8);
    }

    private YamlConfig tempConfig(String source) throws Exception {
        Path file = Files.createTempFile("moboxgame-tab-settings-",".yml");
        Files.write(file,source.getBytes(StandardCharsets.UTF_8));
        return new YamlConfig(file);
    }

    private Path resourcePath(String resource) throws Exception {
        URL url = getClass().getClassLoader().getResource(resource);
        assertNotNull("缺少资源：" + resource,url);
        return Paths.get(url.toURI());
    }
}