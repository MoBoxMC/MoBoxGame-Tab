package org.moboxmc.MoBoxGame.Tab;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.Config;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Tab.Config.TabConfigService;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * 内置资源与插件描述文件测试。
 */
public class ResourceConfigTest {
    @Test
    public void pluginDescriptorIsUsable() throws Exception {
        YamlConfig plugin = new YamlConfig(resourcePath("plugin.yml"));

        assertEquals("MoBoxGame-Tab",plugin.getString("name",""));
        assertEquals("org.moboxmc.MoBoxGame.Tab.MoBoxGameTab",plugin.getString("main",""));
        assertTrue(plugin.getStringList("depend").contains("MoBoxGame-Lib"));
        assertTrue(plugin.getStringList("softdepend").contains("MoBoxGame-Points"));
        assertTrue(plugin.getStringList("softdepend").contains("MoBoxGame-Level"));
        assertTrue(plugin.getStringList("softdepend").contains("MoBoxGame-VIP"));
        assertTrue(plugin.getStringList("softdepend").contains("LuckPerms"));
        assertTrue(plugin.getStringList("softdepend").contains("PlaceholderAPI"));
        assertTrue(plugin.getStringList("commands.tab.aliases").contains("tablist"));
        assertTrue(plugin.getSection("permissions").asMap().containsKey("moboxgame.tab.use"));
        assertTrue(plugin.getSection("permissions").asMap().containsKey("moboxgame.tab.admin.reload"));
        assertTrue(plugin.getSection("permissions").asMap().containsKey("moboxgame.tab.admin.status"));
        assertTrue(plugin.getSection("permissions").asMap().containsKey("moboxgame.tab.admin.toggle"));
    }

    @Test
    public void defaultConfigHasNoHardcodedServerIdentity() throws Exception {
        YamlConfig config = new YamlConfig(resourcePath("moboxgame/tab/config.yml"));

        assertEquals(1,config.getInt("config-version",-1));
        assertFalse(config.contains("server-id"));
        assertEquals("{title_colored}&7[&aLv.{level}&7] &f{player} &8| &7{ping}ms &8| &7在线 {online}",
                config.getString("player-list.name-format",""));
        assertEquals(40,config.getInt("player-list.max-visible-length",-1));
        assertEquals("",config.getString("defaults.title_colored","not-empty"));
        assertEquals("&b&lMoBoxGame",config.getStringList("tab.header-lines").get(0));
        assertEquals("&7欢迎来到 MoBoxGame",config.getStringList("tab.footer-lines").get(0));
        String defaultTabText = String.join(" ",config.getStringList("tab.header-lines"))
                + " " + String.join(" ",config.getStringList("tab.footer-lines"));
        assertFalse(defaultTabText.contains("{server}"));
        assertFalse(defaultTabText.contains("{online}"));
        assertFalse(defaultTabText.contains("{max_players}"));
        assertFalse(defaultTabText.contains("{tps}"));
        assertFalse(defaultTabText.contains("{points}"));
        assertFalse(defaultTabText.contains("{vip}"));
        assertFalse(defaultTabText.contains("{date}"));
        assertFalse(defaultTabText.contains("{time}"));
        assertFalse(defaultTabText.contains("{ping}"));
        assertTrue(config.getString("defaults.tps","").length() > 0);
        assertFalse(config.contains("password"));
        assertFalse(config.contains("token"));
    }

    @Test
    public void defaultConfigAndMessagesAreReleased() throws Exception {
        Path dataDirectory = Files.createTempDirectory("moboxgame-tab-config-");
        try {
            TabConfigService service = new TabConfigService(dataDirectory,
                    "moboxgame/tab/config.yml","moboxgame/tab/messages.yml");
            Config config = service.getConfig();
            Config messages = service.getMessages();

            assertEquals(1,config.getInt("config-version",-1));
            assertTrue(config.contains("tab.header-lines"));
            assertTrue(config.contains("sort.permission-weights"));
            assertTrue(config.contains("integrations.points"));
            assertEquals("&b[MoBoxGame] &r",messages.getString("prefix",""));
            assertTrue(messages.contains("command.toggle-on"));
            assertTrue(messages.contains("admin.status"));
        } finally {
            deleteIfExists(dataDirectory.resolve("config.yml"));
            deleteIfExists(dataDirectory.resolve("messages.yml"));
            deleteIfExists(dataDirectory);
        }
    }

    private Path resourcePath(String resource) throws Exception {
        URL url = getClass().getClassLoader().getResource(resource);
        assertNotNull("缺少资源：" + resource,url);
        return Paths.get(url.toURI());
    }

    private void deleteIfExists(Path path) throws Exception {
        if (path != null) {
            Files.deleteIfExists(path);
        }
    }
}