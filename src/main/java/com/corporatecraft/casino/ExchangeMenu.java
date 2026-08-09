package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

final class ExchangeMenu implements Listener {
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 16};
    private static final int[] AMOUNTS = {1, 8, 16, 32, 64, -1};
    private final CasinoPlugin plugin;
    private final CasinoItems items;
    private final VaultEconomyGateway economy;
    private final BigDecimal valuePerCoin;
    private final String currency;

    ExchangeMenu(CasinoPlugin plugin, CasinoItems items, VaultEconomyGateway economy) {
        this.plugin = plugin; this.items = items; this.economy = economy;
        currency = plugin.getConfig().getString("currency-symbol", "$");
        valuePerCoin = positive(plugin.getConfig().getString("doubloon-exchange-value", "50"));
    }

    void open(Player player) {
        Holder holder = new Holder(player.getUniqueId());
        holder.inventory = plugin.getServer().createInventory(holder, 27,
                CasinoPlugin.color("&6Blackwake Exchange"));
        redraw(holder, player);
        player.openInventory(holder.inventory);
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Holder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || !holder.player.equals(player.getUniqueId())) return;
        int slot = event.getRawSlot();
        for (int index = 0; index < SLOTS.length; index++) {
            if (slot == SLOTS[index]) { exchange(player, holder, AMOUNTS[index]); return; }
        }
    }

    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Holder) event.setCancelled(true);
    }

    private void exchange(Player player, Holder holder, int requested) {
        int available = items.countCoins(player.getInventory());
        int amount = requested < 0 ? available : Math.min(requested, available);
        if (amount <= 0) {
            player.sendMessage(CasinoPlugin.color("&cYou do not have enough Blackwake doubloons."));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1, .6f);
            return;
        }
        int removed = items.takeCoins(player.getInventory(), amount);
        if (removed != amount) {
            items.returnCoins(player, removed);
            player.sendMessage(CasinoPlugin.color("&cYour doubloons changed before the exchange could finish."));
            redraw(holder, player); return;
        }
        BigDecimal cash = ExchangeMath.cashValue(amount, valuePerCoin);
        try {
            VaultEconomyGateway.Result result = economy.deposit(player, cash.doubleValue());
            if (!result.successful()) {
                items.returnCoins(player, amount);
                player.sendMessage(CasinoPlugin.color("&cExchange rejected: " + safeError(result.error())));
                redraw(holder, player); return;
            }
            player.sendMessage(CasinoPlugin.color("&aExchanged &e" + amount + " doubloons &afor &e" + money(cash) + "&a."));
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_YES, 1, 1);
            redraw(holder, player);
        } catch (ReflectiveOperationException exception) {
            items.returnCoins(player, amount);
            plugin.report(player, "The doubloon exchange failed; your coins were returned.", exception);
            redraw(holder, player);
        }
    }

    private void redraw(Holder holder, Player player) {
        Inventory inventory = holder.inventory; inventory.clear();
        int available = items.countCoins(player.getInventory());
        inventory.setItem(4, item(Material.GOLD_INGOT, "&6Blackwake Exchange Clerk",
                "&7Trade genuine casino doubloons for account money.",
                "&7Rate: &f" + money(valuePerCoin) + " &7per doubloon.",
                "&7You carry: &e" + available + " doubloons"));
        for (int index = 0; index < SLOTS.length; index++) {
            int amount = AMOUNTS[index] < 0 ? available : AMOUNTS[index];
            boolean enabled = amount > 0 && available >= amount;
            inventory.setItem(SLOTS[index], item(enabled ? Material.GOLD_NUGGET : Material.GRAY_DYE,
                    enabled ? "&aExchange " + amount : "&7Exchange " + (AMOUNTS[index] < 0 ? "all" : amount),
                    enabled ? "&7Receive: &f" + money(ExchangeMath.cashValue(amount, valuePerCoin))
                            : "&cNot enough doubloons"));
        }
    }

    private String money(BigDecimal amount) { return currency + amount.setScale(2, RoundingMode.HALF_UP); }
    private static BigDecimal positive(String value) {
        try { BigDecimal parsed = new BigDecimal(value); if (parsed.signum() > 0) return parsed; }
        catch (NumberFormatException ignored) { }
        return new BigDecimal("50");
    }
    private static String safeError(String error) { return error == null || error.isBlank() ? "economy transaction failed" : error; }
    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(CasinoPlugin.color(name));
        meta.setLore(java.util.Arrays.stream(lore).map(CasinoPlugin::color).toList());
        item.setItemMeta(meta); return item;
    }

    private static final class Holder implements InventoryHolder {
        private final UUID player; private Inventory inventory;
        private Holder(UUID player) { this.player = player; }
        @Override public Inventory getInventory() { return inventory; }
    }
}
