package org.moboxmc.MoBoxGame.Tab.Service;

import org.bukkit.entity.Player;
import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Tab.API.TabPlaceholderProvider;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Util.LegacyText;

import java.net.URL;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * 占位符优先级与回退测试。
 */
public class PlaceholderServiceTest {
    private static final String GAME_NAME_FORMAT =
            "{title_colored}&7[&aLv.{level}&7] &f{player} {role_colored} &a{ping}ms";

    @Test
    public void unavailableTitleFallsBackToEmptyString() throws Exception {
        TabSettings settings = TabSettings.load(config());
        String result = PlaceholderService.replaceUnknown("A{title_colored}B",settings.getDefaults());

        assertEquals("AB",result);
    }

    @Test
    public void missingIdentityProviderUsesEmptyDefaults() throws Exception {
        TabSettings settings = TabSettings.load(config());
        String template = "{role}|{role_colored}|{role_id}|{unknown}";
        String result = PlaceholderService.resolveProviderValues(template,null,
                Collections.<TabPlaceholderProvider>emptyList(),null);
        result = PlaceholderService.replaceUnknown(result,settings.getDefaults());

        assertEquals("|||?",result);
    }

    @Test
    public void providerValuesOverrideIdentityDefaults() throws Exception {
        TabSettings settings = TabSettings.load(config());
        Map<String,String> roleValues = new LinkedHashMap<String,String>();
        roleValues.put("role","等待");
        roleValues.put("role_colored","&e[等待]");
        roleValues.put("role_id","waiting");
        List<TabPlaceholderProvider> providers = Arrays.asList(provider(roleValues));

        String result = renderGameName(settings,providers);

        assertEquals("\u00A7a[\u73A9\u5BB6] \u00A77[\u00A7aLv.12\u00A77] \u00A7fAlex \u00A7e[\u7B49\u5F85] \u00A7a35ms",
                result);
    }

    @Test
    public void missingIdentityProviderStillRendersGameNameWithoutLiterals() throws Exception {
        TabSettings settings = TabSettings.load(config());
        String result = renderGameName(settings,
                Collections.<TabPlaceholderProvider>emptyList());

        assertEquals("\u00A7a[\u73A9\u5BB6] \u00A77[\u00A7aLv.12\u00A77] \u00A7fAlex  \u00A7a35ms",
                result);
    }

    @Test
    public void providerMissFallsThroughToUnknownDefault() throws Exception {
        TabSettings settings = TabSettings.load(config());
        Map<String,String> roleValues = new LinkedHashMap<String,String>();
        roleValues.put("role","等待");
        String result = PlaceholderService.resolveProviderValues("A{missing_value}B",null,
                Arrays.asList(provider(roleValues)),null);
        result = PlaceholderService.replaceUnknown(result,settings.getDefaults());

        assertEquals("A?B",result);
    }

    @Test
    public void unknownPlaceholderStillUsesUnknownFallback() throws Exception {
        TabSettings settings = TabSettings.load(config());
        String result = PlaceholderService.replaceUnknown("A{missing_value}B",settings.getDefaults());

        assertEquals("A?B",result);
    }

    private String renderGameName(TabSettings settings,List<TabPlaceholderProvider> providers) {
        Map<String,String> builtIns = new LinkedHashMap<String,String>();
        builtIns.put("title_colored","&a[\u73A9\u5BB6] ");
        builtIns.put("level","12");
        builtIns.put("player","Alex");
        builtIns.put("ping","35");
        String result = PlaceholderService.applyValues(GAME_NAME_FORMAT,builtIns);
        result = PlaceholderService.resolveProviderValues(result,null,providers,null);
        result = PlaceholderService.replaceUnknown(result,settings.getDefaults());
        return LegacyText.translate(result);
    }

    private TabPlaceholderProvider provider(final Map<String,String> values) {
        return new TabPlaceholderProvider() {
            @Override
            public String getApiVersion() {
                return TabPlaceholderProvider.API_VERSION;
            }

            @Override
            public String resolve(Player player,String key) {
                return values.get(key);
            }
        };
    }

    private YamlConfig config() throws Exception {
        URL url = getClass().getClassLoader().getResource("moboxgame/tab/config.yml");
        assertNotNull("缺少主配置资源",url);
        return new YamlConfig(Paths.get(url.toURI()));
    }
}