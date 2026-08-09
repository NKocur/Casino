package com.corporatecraft.casino;

import java.util.List;
import java.util.Optional;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

final class CasinoItems {
    private final NamespacedKey machineKey;
    private final NamespacedKey machineTierKey;
    private final NamespacedKey rouletteKey;
    private final NamespacedKey blackjackKey;
    private final NamespacedKey warTableKey;
    private final NamespacedKey derbyKey;
    private final NamespacedKey coinKey;
    private final NamespacedKey exchangeKey;
    private final NamespacedKey coinTossKey;
    private final NamespacedKey boatmanKey;

    CasinoItems(CasinoPlugin plugin) {
        machineKey = new NamespacedKey(plugin, "skulljack_machine");
        machineTierKey = new NamespacedKey(plugin, "slot_machine_tier");
        rouletteKey = new NamespacedKey(plugin, "emerald_fortune_roulette");
        blackjackKey = new NamespacedKey(plugin, "blackwake_blackjack_table");
        warTableKey = new NamespacedKey(plugin, "blackwake_casino_war_table");
        derbyKey = new NamespacedKey(plugin, "blackwake_wall_derby");
        coinKey = new NamespacedKey(plugin, "gold_doubloon");
        exchangeKey = new NamespacedKey(plugin, "blackwake_exchange_clerk");
        coinTossKey = new NamespacedKey(plugin, "blackwake_corsair_coin_toss");
        boatmanKey = new NamespacedKey(plugin, "blackwake_boatman");
    }

    ItemStack blackjack() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Blackjack Table"));
        meta.setLore(List.of(color("&7Place on two supported blocks."), color("&7Right-click to play twenty-one.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_blackjack_table"));
        meta.getPersistentDataContainer().set(blackjackKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    ItemStack warTable() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Casino War Table"));
        meta.setLore(List.of(color("&7Place on two supported blocks."),
                color("&7Right-click to play high-card Casino War.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_casino_war_table"));
        meta.getPersistentDataContainer().set(warTableKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    ItemStack roulette() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&aEmerald Fortune Roulette"));
        meta.setLore(List.of(color("&7Place on two supported blocks."), color("&7Right-click to wager.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:emerald_fortune_roulette"));
        meta.getPersistentDataContainer().set(rouletteKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    ItemStack derby() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Wall Derby"));
        meta.setLore(List.of(color("&7Place at the bottom center of a clear 17x7 wall."),
                color("&7Players bet here on scheduled races.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:wall_derby_control_panel"));
        meta.getPersistentDataContainer().set(derbyKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta); return item;
    }

    ItemStack coinTossMachine() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Corsair Coin Toss"));
        meta.setLore(List.of(color("&7Place on a solid floor with two blocks of clearance."),
                color("&7Call heads or tails for a physical Doubloon payout.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_corsair_coin_toss"));
        meta.getPersistentDataContainer().set(coinTossKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta); return item;
    }

    ItemStack boatman() {
        ItemStack item=new ItemStack(Material.PAPER);ItemMeta meta=item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Boatman"));
        meta.setLore(List.of(color("&7Place on a supported dock with two blocks of clearance."),
                color("&7His arrival point is recorded where you stand."),color("&7Fare: $100 per voyage.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_boatman"));
        meta.getPersistentDataContainer().set(boatmanKey,PersistentDataType.BYTE,(byte)1);item.setItemMeta(meta);return item;
    }

    ItemStack machine() {
        return machine(SlotMachineTier.SKULLJACK);
    }

    ItemStack machine(SlotMachineTier tier) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6" + tier.displayName()));
        meta.setLore(List.of(color("&7" + tier.tierLabel() + " slot machine."),
                color("&7Place with two blocks of clearance."), color("&7Right-click to wager.")));
        meta.setItemModel(NamespacedKey.fromString(tier.itemModel()));
        meta.getPersistentDataContainer().set(machineKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(machineTierKey, PersistentDataType.STRING, tier.name());
        item.setItemMeta(meta);
        return item;
    }

    ItemStack coin(int amount) {
        ItemStack item = new ItemStack(Material.GOLD_NUGGET, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Gold Doubloon"));
        meta.setLore(List.of(color("&7Casino prize coin")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_gold_doubloon"));
        meta.getPersistentDataContainer().set(coinKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    ItemStack exchangeClerk() {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(color("&6Blackwake Exchange Clerk"));
        meta.setLore(List.of(color("&7Place on a supported block with two blocks of clearance."),
                color("&7Players right-click the clerk to cash out doubloons.")));
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_exchange_clerk"));
        meta.getPersistentDataContainer().set(exchangeKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta); return item;
    }

    boolean isMachine(ItemStack item) {
        return machineTier(item).isPresent();
    }

    Optional<SlotMachineTier> machineTier(ItemStack item) {
        if (item == null || item.getType() != Material.PAPER || !item.hasItemMeta()) return Optional.empty();
        var data = item.getItemMeta().getPersistentDataContainer();
        String stored = data.get(machineTierKey, PersistentDataType.STRING);
        if (stored != null) {
            try { return Optional.of(SlotMachineTier.valueOf(stored)); }
            catch (IllegalArgumentException ignored) { return Optional.empty(); }
        }
        return data.has(machineKey, PersistentDataType.BYTE)
                ? Optional.of(SlotMachineTier.SKULLJACK) : Optional.empty();
    }

    boolean isRoulette(ItemStack item) {
        return item != null && item.getType() == Material.PAPER && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(rouletteKey, PersistentDataType.BYTE);
    }

    boolean isBlackjack(ItemStack item) {
        return item != null && item.getType() == Material.PAPER && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(blackjackKey, PersistentDataType.BYTE);
    }

    boolean isWarTable(ItemStack item) {
        return item != null && item.getType() == Material.PAPER && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(warTableKey, PersistentDataType.BYTE);
    }

    boolean isDerby(ItemStack item) {
        return item != null && item.getType() == Material.PAPER && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(derbyKey, PersistentDataType.BYTE);
    }

    boolean isExchangeClerk(ItemStack item) {
        return item != null && item.getType() == Material.PAPER && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(exchangeKey, PersistentDataType.BYTE);
    }

    boolean isCoinTossMachine(ItemStack item) {
        return item != null && item.getType() == Material.PAPER && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(coinTossKey, PersistentDataType.BYTE);
    }

    boolean isBoatman(ItemStack item) {
        return item!=null&&item.getType()==Material.PAPER&&item.hasItemMeta()
                &&item.getItemMeta().getPersistentDataContainer().has(boatmanKey,PersistentDataType.BYTE);
    }

    boolean isCoin(ItemStack item) {
        return item != null && item.getType() == Material.GOLD_NUGGET && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(coinKey, PersistentDataType.BYTE);
    }

    int countCoins(PlayerInventory inventory) {
        int total = 0;
        for (ItemStack item : inventory.getStorageContents()) if (isCoin(item)) total += item.getAmount();
        if (isCoin(inventory.getItemInOffHand())) total += inventory.getItemInOffHand().getAmount();
        return total;
    }

    int takeCoins(PlayerInventory inventory, int requested) {
        int remaining = Math.max(0, requested);
        for (int slot = 0; slot < inventory.getStorageContents().length && remaining > 0; slot++) {
            ItemStack item = inventory.getItem(slot); if (!isCoin(item)) continue;
            int taken = Math.min(item.getAmount(), remaining); remaining -= taken;
            if (taken == item.getAmount()) inventory.setItem(slot, null); else item.setAmount(item.getAmount() - taken);
        }
        if (remaining > 0 && isCoin(inventory.getItemInOffHand())) {
            ItemStack item = inventory.getItemInOffHand(); int taken = Math.min(item.getAmount(), remaining); remaining -= taken;
            if (taken == item.getAmount()) inventory.setItemInOffHand(null); else item.setAmount(item.getAmount() - taken);
        }
        return requested - remaining;
    }

    void returnCoins(org.bukkit.entity.Player player, int amount) {
        int remaining = Math.max(0, amount);
        while (remaining > 0) {
            int stack = Math.min(64, remaining);
            player.getInventory().addItem(coin(stack)).values().forEach(leftover ->
                    player.getWorld().dropItemNaturally(player.getLocation(), leftover));
            remaining -= stack;
        }
    }

    private static String color(String text) { return ChatColor.translateAlternateColorCodes('&', text); }
}
