package com.corporatecraft.casino;

import java.sql.SQLException;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;

final class PayoutService implements Listener {
    private final CasinoPlugin plugin;
    private final CasinoLedger ledger;
    private final CasinoItems items;

    PayoutService(CasinoPlugin plugin, CasinoLedger ledger, CasinoItems items) {
        this.plugin = plugin; this.ledger = ledger; this.items = items;
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> deliverPending(event.getPlayer()));
    }

    void deliverPending(Player player) {
        try {
            int remaining = ledger.takePending(player.getUniqueId());
            int total = remaining;
            while (remaining > 0) {
                int stackSize = Math.min(64, remaining);
                ItemStack stack = items.coin(stackSize);
                player.getInventory().addItem(stack).values()
                        .forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
                remaining -= stackSize;
            }
            if (total > 0) player.sendMessage(CasinoPlugin.color("&6The casino dispensed &e" + total + " gold doubloons&6!"));
        } catch (SQLException exception) {
            plugin.report(player, "Your doubloon payout is still pending and could not be delivered.", exception);
        }
    }
}
