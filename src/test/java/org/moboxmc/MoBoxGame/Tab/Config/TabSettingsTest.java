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
    public void defaultConfigLoadsThreeLineLayout() throws Exception {
        TabSettings settings = TabSettings.load(config("moboxgame/tab/config.yml"));

        assertEquals(1,settings.getConfigVersion());
        assertTrue(settings.isDefaultEnabled());
        assertEquals(20,settings.getUpdateIntervalTicks());
        assertEquals(2,settings.getHeaderLines().size());
        assertEquals(1,settings.getFooterLines().size());
        assertEquals(TabSettings.SortMode.PERMISSION,settings.getSortSettings().getMode());
        assertEquals(1000,settings.getSortSettings().getPermissionWeights().get(
                "moboxgame.tab.sort.owner").intValue());
        assertTrue(settings.isPlayerNameEnabled());
        assertEquals("{title_colored}&7[&aLv.{level}&7] &f{player}",
                settings.getPlayerNameFormat());
        assertEquals(48,settings.getPlayerNameMaxVisibleLength());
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
        assertEquals("",defaults.get("title_colored"));
        assertEquals("?",defaults.getUnknown());
    }

    @Test(expected = IllegalArgumentException.class)
    public void futureConfigVersionIsRejected() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("config-version: 1",
                "config-version: 2");
        TabSettings.load(tempConfig(source));
    }

    @Test(expected = IllegalArgumentException.class)
    public void invalidSortModeIsRejected() throws Exception {
        String source = read("moboxgame/tab/config.yml").replace("mode: permission",
                "mode: unsupported");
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
                .replace("    - \"&7在线 &f{online}&7/&f{max_players} &8| &7TPS &f{tps}\"","")
                .replace("    - \"&8{date} &7{time} &8| &7延迟 &f{ping}ms\"","    - \"&8{date} &7{time}\"");
        TabSettings settings = TabSettings.load(tempConfig(source));

        assertEquals(1,settings.getHeaderLines().size());
        assertEquals(1,settings.getFooterLines().size());
        assertFalse(settings.getHeaderLines().get(0).isEmpty());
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