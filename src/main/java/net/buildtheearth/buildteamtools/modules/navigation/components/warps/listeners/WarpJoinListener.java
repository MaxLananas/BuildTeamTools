package net.buildtheearth.buildteamtools.modules.navigation.components.warps.listeners;

import com.alpsbte.alpslib.utils.ChatHelper;
import net.buildtheearth.buildteamtools.BuildTeamTools;
import net.buildtheearth.buildteamtools.modules.navigation.NavigationModule;
import org.bukkit.Bukkit;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.WarpsComponent;
import net.buildtheearth.buildteamtools.modules.navigation.components.warps.WarpTour;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;

public class WarpJoinListener implements Listener {

    @EventHandler
    public void onJoin(@NotNull PlayerJoinEvent event) {
        ChatHelper.logDebug("Player joined. Processing warp queue for them. Event fired.");
        NavigationModule.getInstance().getWarpsComponent().processQueueForPlayer(event.getPlayer());
        event.getPlayer().retrieveCookie(WarpsComponent.WARP_COOKIE_KEY).thenAccept(cookie -> {
            if (cookie == null || cookie.length == 0) return;
            Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () -> {
                if (!event.getPlayer().isOnline()) return;
                event.getPlayer().storeCookie(WarpsComponent.WARP_COOKIE_KEY, new byte[0]);
                NavigationModule.getInstance().getWarpsComponent().processCookie(event.getPlayer(), cookie);
            });
        });
        event.getPlayer().retrieveCookie(WarpTour.COOKIE_KEY).thenAccept(cookie -> {
            if (cookie == null || cookie.length == 0) return;
            Bukkit.getScheduler().runTask(BuildTeamTools.getInstance(), () -> {
                if (event.getPlayer().isOnline()) {
                    NavigationModule.getInstance().getWarpsComponent().getWarpTour().restore(event.getPlayer(), cookie);
                }
            });
        });
    }

    @EventHandler
    public void onQuit(@NotNull PlayerQuitEvent event) {
        NavigationModule.getInstance().getWarpsComponent().getWarpTour().forget(event.getPlayer());
    }
}
