package org.moboxmc.MoBoxGame.Tab.Network;

import org.bukkit.plugin.Plugin;
import org.junit.Test;
import org.moboxmc.MoBoxGame.Lib.Config.YamlConfig;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.nio.file.Paths;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

/**
 * BungeeCord PlayerCount 响应与缓存测试。
 */
public class BungeeOnlineServiceTest {
    @Test
    public void parsesPlayerCountResponse() throws Exception {
        BungeeOnlineService.BungeeCountResponse response = BungeeOnlineService.parsePlayerCountResponse(
                response("PlayerCount","ALL",42));

        assertNotNull(response);
        assertEquals("ALL",response.getTarget());
        assertEquals(42,response.getCount());
    }

    @Test
    public void cachesGlobalResponseWithFallback() throws Exception {
        TabSettings settings = TabSettings.load(new YamlConfig(resourcePath(
                "moboxgame/tab/config.yml")));
        BungeeOnlineService service = new BungeeOnlineService(dummy(Plugin.class),
                dummy(LibLogger.class),settings.getOnlineCountSettings());

        assertEquals(7,service.getGlobalOnline(7));
        service.onPluginMessageReceived("BungeeCord",null,response("PlayerCount","ALL",42));
        assertEquals(42,service.getGlobalOnline(7));
    }

    @Test
    public void ignoresUnknownSubchannel() throws Exception {
        assertNull(BungeeOnlineService.parsePlayerCountResponse(
                response("PlayerList","ALL",42)));
    }

    @Test
    public void ignoresMalformedResponse() {
        assertNull(BungeeOnlineService.parsePlayerCountResponse(new byte[]{1,2,3}));
        assertNull(BungeeOnlineService.parsePlayerCountResponse(null));
    }

    private byte[] response(String subchannel,String target,int count) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        DataOutputStream output = new DataOutputStream(buffer);
        output.writeUTF(subchannel);
        output.writeUTF(target);
        output.writeInt(count);
        output.flush();
        return buffer.toByteArray();
    }

    private <T> T dummy(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},
                new java.lang.reflect.InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy,java.lang.reflect.Method method,Object[] args) {
                        return null;
                    }
                }));
    }

    private java.nio.file.Path resourcePath(String resource) throws Exception {
        URL url = getClass().getClassLoader().getResource(resource);
        assertNotNull("缺少资源：" + resource,url);
        return Paths.get(url.toURI());
    }
}