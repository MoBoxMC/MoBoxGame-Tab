package org.moboxmc.MoBoxGame.Tab.Command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.moboxmc.MoBoxGame.Tab.MoBoxGameTab;
import org.moboxmc.MoBoxGame.Tab.Service.TabService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /tab 与 /tablist 命令。
 */
public final class TabCommand implements CommandExecutor,TabCompleter {
    private static final String PERMISSION_USE = "moboxgame.tab.use";
    private static final String PERMISSION_ADMIN = "moboxgame.tab.admin";
    private static final String PERMISSION_RELOAD = "moboxgame.tab.admin.reload";
    private static final String PERMISSION_STATUS = "moboxgame.tab.admin.status";
    private static final String PERMISSION_TOGGLE = "moboxgame.tab.admin.toggle";

    private final MoBoxGameTab plugin;

    public TabCommand(MoBoxGameTab plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            sendHelp(sender,label);
            return true;
        }
        String subCommand = args[0].toLowerCase(Locale.ROOT);
        if ("toggle".equals(subCommand)) {
            handleToggle(sender,args);
            return true;
        }
        if ("reload".equals(subCommand)) {
            handleReload(sender);
            return true;
        }
        if ("status".equals(subCommand)) {
            handleStatus(sender);
            return true;
        }
        sender.sendMessage(plugin.message("general.unknown-command",
                Collections.singletonMap("command",label)));
        return true;
    }

    private void handleToggle(CommandSender sender,String[] args) {
        if (args.length > 2) {
            sender.sendMessage(plugin.message("general.unknown-command",
                    Collections.singletonMap("command","tab")));
            return;
        }
        if (args.length == 1) {
            if (!(sender instanceof Player)) {
                sender.sendMessage(plugin.message("general.player-only"));
                return;
            }
            if (!sender.hasPermission(PERMISSION_USE) && !sender.hasPermission(PERMISSION_ADMIN)) {
                sender.sendMessage(plugin.message("general.no-permission"));
                return;
            }
            Player player = (Player) sender;
            TabService service = plugin.getTabService();
            if (service == null) {
                sender.sendMessage(plugin.message("general.internal-error"));
                return;
            }
            boolean visible = service.toggle(player);
            sender.sendMessage(plugin.message(visible ? "command.toggle-on" : "command.toggle-off"));
            return;
        }
        if (!canToggleOther(sender)) {
            sender.sendMessage(plugin.message("general.no-permission"));
            return;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(plugin.message("general.player-not-found",
                    Collections.singletonMap("player",args[1])));
            return;
        }
        TabService service = plugin.getTabService();
        if (service == null) {
            sender.sendMessage(plugin.message("general.internal-error"));
            return;
        }
        boolean visible = !service.getVisibilityService().isVisible(target);
        service.setVisible(target,visible);
        Map<String,String> placeholders = Collections.singletonMap("player",target.getName());
        sender.sendMessage(plugin.message(visible ? "command.toggle-other-on"
                : "command.toggle-other-off",placeholders));
    }

    private void handleReload(CommandSender sender) {
        if (!canReload(sender)) {
            sender.sendMessage(plugin.message("general.no-permission"));
            return;
        }
        try {
            plugin.reloadPlugin();
            sender.sendMessage(plugin.message("admin.reload-success"));
        } catch (Exception e) {
            plugin.getLib().getPlatform().getLogger().error("Tab 配置重载失败",e);
            sender.sendMessage(plugin.message("admin.reload-failed"));
        }
    }

    private void handleStatus(CommandSender sender) {
        if (!canViewStatus(sender)) {
            sender.sendMessage(plugin.message("general.no-permission"));
            return;
        }
        TabService service = plugin.getTabService();
        if (service == null) {
            sender.sendMessage(plugin.message("general.internal-error"));
            return;
        }
        Map<String,String> placeholders = service.createStatusPlaceholders();
        List<String> lines = plugin.getMessages() == null
                ? Collections.<String>emptyList() : plugin.getMessages().getList("admin.status");
        for (String line : lines) {
            sender.sendMessage(replace(line,placeholders));
        }
    }

    private void sendHelp(CommandSender sender,String label) {
        sender.sendMessage(plugin.rawMessage("command.help-header"));
        if (sender instanceof Player && (sender.hasPermission(PERMISSION_USE)
                || sender.hasPermission(PERMISSION_ADMIN))) {
            sender.sendMessage(plugin.rawMessage("command.help-toggle-self"));
        }
        if (canToggleOther(sender)) {
            sender.sendMessage(plugin.rawMessage("command.help-toggle-admin"));
        }
        if (canReload(sender)) {
            sender.sendMessage(plugin.rawMessage("command.help-admin-reload"));
        }
        if (canViewStatus(sender)) {
            sender.sendMessage(plugin.rawMessage("command.help-admin-status"));
        }
        if ("tab".equalsIgnoreCase(label)) {
            return;
        }
    }

    private boolean canReload(CommandSender sender) {
        return sender.hasPermission(PERMISSION_ADMIN) || sender.hasPermission(PERMISSION_RELOAD);
    }

    private boolean canViewStatus(CommandSender sender) {
        return sender.hasPermission(PERMISSION_ADMIN) || sender.hasPermission(PERMISSION_STATUS);
    }

    private boolean canToggleOther(CommandSender sender) {
        return sender.hasPermission(PERMISSION_ADMIN) || sender.hasPermission(PERMISSION_TOGGLE);
    }

    private String replace(String template,Map<String,String> placeholders) {
        String result = template == null ? "" : template;
        for (Map.Entry<String,String> entry : placeholders.entrySet()) {
            result = result.replace("{" + entry.getKey() + "}",entry.getValue());
        }
        return result;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            List<String> options = new ArrayList<String>();
            options.add("help");
            if (sender instanceof Player && (sender.hasPermission(PERMISSION_USE)
                    || sender.hasPermission(PERMISSION_ADMIN))) {
                options.add("toggle");
            }
            if (canToggleOther(sender)) {
                options.add("toggle");
            }
            if (canReload(sender)) {
                options.add("reload");
            }
            if (canViewStatus(sender)) {
                options.add("status");
            }
            return filter(options,prefix);
        }
        if (args.length == 2 && "toggle".equalsIgnoreCase(args[0]) && canToggleOther(sender)) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> names = new ArrayList<String>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    names.add(player.getName());
                }
            }
            return names;
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> source,String prefix) {
        List<String> result = new ArrayList<String>();
        for (String option : source) {
            if (option.startsWith(prefix) && !result.contains(option)) {
                result.add(option);
            }
        }
        return result;
    }
}