package org.moboxmc.MoBoxGame.Tab.Listener;

import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.moboxmc.MoBoxGame.Tab.MoBoxGameTab;
import org.moboxmc.MoBoxGame.Tab.Service.TabService;

/**
 * 玩家加入与离开监听。
 */
public final class PlayerConnectionListener implements Listener {
    private final MoBoxGameTab plugin;

    public PlayerConnectionListener(MoBoxGameTab plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(final PlayerJoinEvent event) {
        final TabService service = plugin.getTabService();
        if (service == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin,new Runnable() {
            @Override
            public void run() {
                if (event.getPlayer().isOnline() && plugin.getTabService() != null) {
                    plugin.getTabService().handleJoin(event.getPlayer());
                }
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        TabService service = plugin.getTabService();
        if (service != null) {
            service.handleQuit(event.getPlayer());
        }
    }
}