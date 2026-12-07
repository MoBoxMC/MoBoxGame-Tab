package org.moboxmc.MoBoxGame.Tab;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;
import org.moboxmc.MoBoxGame.Lib.API.LibApi;
import org.moboxmc.MoBoxGame.Lib.Message.MessageService;
import org.moboxmc.MoBoxGame.Lib.Message.YamlMessageService;
import org.moboxmc.MoBoxGame.Tab.Command.TabCommand;
import org.moboxmc.MoBoxGame.Tab.Config.TabConfigService;
import org.moboxmc.MoBoxGame.Tab.Config.TabSettings;
import org.moboxmc.MoBoxGame.Tab.Listener.PlayerConnectionListener;
import org.moboxmc.MoBoxGame.Tab.Service.TabService;

import java.util.Map;
import java.util.logging.Level;

/**
 * MoBoxGame-Tab Spigot 插件入口。
 */
public final class MoBoxGameTab extends JavaPlugin {
    private static final String CONFIG_RESOURCE = "moboxgame/tab/config.yml";
    private static final String MESSAGES_RESOURCE = "moboxgame/tab/messages.yml";

    private TabConfigService configService;
    private LibApi lib;
    private TabService tabService;
    private volatile MessageService messages;

    @Override
    public void onEnable() {
        try {
            configService = new TabConfigService(getDataFolder().toPath(),
                    CONFIG_RESOURCE,MESSAGES_RESOURCE);
            lib = getServer().getServicesManager().load(LibApi.class);
            if (lib == null || !lib.isStarted()) {
                throw new IllegalStateException("MoBoxGame-Lib 共享插件未提供已启动的 LibApi");
            }
            TabSettings settings = TabSettings.load(configService.getConfig());
            messages = new YamlMessageService(configService.getMessages());
            tabService = new TabService(this,lib,settings);
            tabService.start();
            registerCommand();
            getServer().getPluginManager().registerEvents(new PlayerConnectionListener(this),this);
            lib.getPlatform().getLogger().info("MoBoxGame-Tab 已启用，server-id=" + lib.getServerId()
                    + "，刷新周期=" + settings.getUpdateIntervalTicks() + " tick"
                    + "，标题行=" + settings.getHeaderLines().size()
                    + "，底部行=" + settings.getFooterLines().size());
        } catch (Exception e) {
            getLogger().log(Level.SEVERE,"MoBoxGame-Tab 初始化失败",e);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (tabService != null) {
            tabService.shutdown();
            tabService = null;
        }
        configService = null;
        lib = null;
        messages = null;
    }

    /**
     * 由 /tab reload 触发的完整热重载。
     */
    public void reloadPlugin() {
        if (configService == null) {
            throw new IllegalStateException("配置服务尚未初始化");
        }
        configService.reload();
        TabSettings newSettings = TabSettings.load(configService.getConfig());
        MessageService newMessages = new YamlMessageService(configService.getMessages());
        TabService service = tabService;
        if (service == null) {
            throw new IllegalStateException("Tab 服务尚未初始化");
        }
        service.reload(newSettings);
        messages = newMessages;
    }

    private void registerCommand() {
        PluginCommand command = getCommand("tab");
        if (command == null) {
            throw new IllegalStateException("plugin.yml 缺少命令：tab");
        }
        TabCommand executor = new TabCommand(this);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    public String message(String key) {
        MessageService current = messages;
        return current == null ? key : current.getWithPrefix(key);
    }

    public String message(String key,Map<String,?> placeholders) {
        MessageService current = messages;
        return current == null ? key : current.prefix() + current.get(key,placeholders);
    }

    /**
     * 返回已翻译颜色、但不带统一前缀的消息。
     */
    public String rawMessage(String key) {
        MessageService current = messages;
        return current == null ? key : current.get(key);
    }

    public MessageService getMessages() {
        return messages;
    }

    public LibApi getLib() {
        return lib;
    }

    public TabService getTabService() {
        return tabService;
    }
}