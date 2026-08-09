package com.corporatecraft.casino;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

final class CityBoundaryListener implements Listener {
    private final CityRegistry cities;
    private final Map<UUID, String> current = new HashMap<>();

    CityBoundaryListener(CityRegistry cities) { this.cities = cities; }

    @EventHandler public void onJoin(PlayerJoinEvent event) { update(event.getPlayer(), true); }
    @EventHandler public void onQuit(PlayerQuitEvent event) { current.remove(event.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null || (event.getFrom().getWorld() == event.getTo().getWorld()
                && (event.getFrom().getBlockX() >> 4) == (event.getTo().getBlockX() >> 4)
                && (event.getFrom().getBlockZ() >> 4) == (event.getTo().getBlockZ() >> 4))) return;
        update(event.getPlayer(), false);
    }

    void refresh(Player player) { update(player, true); }

    private void update(Player player, boolean initialize) {
        CityDefinition city = cities.at(player.getLocation());
        String next = city == null ? null : city.id();
        String previous = current.put(player.getUniqueId(), next == null ? "" : next);
        if (initialize && previous == null) {
            if (city != null) enter(player, city);
            return;
        }
        if (previous != null && previous.isEmpty()) previous = null;
        if (java.util.Objects.equals(previous, next)) return;
        if (city != null) enter(player, city);
        else {
            CityDefinition departed = previous == null ? null : cities.get(previous);
            player.sendTitle(CasinoPlugin.color("&7Leaving " + (departed == null ? "the city" : departed.displayName())),
                    CasinoPlugin.color("&8Wilderness"), 10, 35, 10);
        }
    }

    private static void enter(Player player, CityDefinition city) {
        player.sendTitle(CasinoPlugin.color("&6" + city.displayName()),
                CasinoPlugin.color("&7Protected City"), 10, 45, 10);
    }
}
