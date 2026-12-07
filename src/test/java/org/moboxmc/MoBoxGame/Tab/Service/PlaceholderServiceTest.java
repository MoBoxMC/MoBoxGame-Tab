package org.moboxmc.MoBoxGame.Tab.Service;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;

import java.net.URL;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * 未解析占位符回退测试。
 */
public class PlaceholderServiceTest {
    @Test
    public void unavailableTitleFallsBackToEmptyString() throws Exception {
        TabSettings settings = TabSettings.load(config());
        String result = PlaceholderService.replaceUnknown("A{title_colored}B",settings.getDefaults());

        assertEquals("AB",result);
    }

    @Test
    public void unknownPlaceholderStillUsesUnknownFallback() throws Exception {
        TabSettings settings = TabSettings.load(config());
        String result = PlaceholderService.replaceUnknown("A{missing_value}B",settings.getDefaults());

        assertEquals("A?B",result);
    }

    private YamlConfig config() throws Exception {
        URL url = getClass().getClassLoader().getResource("moboxgame/tab/config.yml");
        assertNotNull("缺少主配置资源",url);
        return new YamlConfig(Paths.get(url.toURI()));
    }
}