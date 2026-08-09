package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

final class CasinoMenu implements Listener {
    private static final int[] SYMBOL_SLOTS = {10, 12, 14};
    private static final int[] WAGER_SLOTS = {28, 29, 30, 31};
    private static final int[] REEL_SLOTS = {20, 22, 24};
    private final CasinoPlugin plugin;
    private final CasinoLedger ledger;
    private final CasinoItems items;
    private final VaultEconomyGateway economy;
    private final PayoutService payouts;
    private final SlotMachineRig rig;
    private final SlotGame game;
    private final SecureRandom random = new SecureRandom();
    private final Map<SlotMachineTier, List<BigDecimal>> wagerBands;
    private final String currencySymbol;
    private final int animationTicks;
    private final Set<UUID> activeSpins = new HashSet<>();
    private final Map<UUID, MenuHolder> sessions = new HashMap<>();

    CasinoMenu(CasinoPlugin plugin, CasinoLedger ledger, CasinoItems items, VaultEconomyGateway economy,
               PayoutService payouts, SlotMachineRig rig) {
        this.plugin = plugin; this.ledger = ledger; this.items = items; this.economy = economy; this.payouts = payouts;
        this.rig = rig;
        currencySymbol = plugin.getConfig().getString("currency-symbol", "$");
        wagerBands = configuredWagerBands();
        animationTicks = Math.max(20, plugin.getConfig().getInt("animation-ticks", 60));
        game = new SlotGame();
    }

    void open(Player player) {
        open(player, null, SlotMachineTier.SKULLJACK, 0);
    }

    void open(Player player, SlotMachineTier tier) {
        open(player, null, tier, 0);
    }

    void open(Player player, Block machine, SlotMachineTier tier, float yaw) {
        MenuHolder existing = sessions.get(player.getUniqueId());
        if (existing != null) {
            player.openInventory(existing.inventory);
            player.sendMessage(CasinoPlugin.color("&eReopened your spinning reels."));
            return;
        }
        List<BigDecimal> wagers = wagerBands.get(tier);
        MenuHolder holder = new MenuHolder(player.getUniqueId(), SlotGame.Symbol.DOUBLOON,
                wagers.getFirst(), machine, tier, yaw, wagers);
        Inventory inventory = plugin.getServer().createInventory(holder, 45,
                CasinoPlugin.color("&4" + tier.displayName()));
        holder.inventory = inventory;
        redraw(holder, player);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !holder.playerId.equals(player.getUniqueId()) || holder.spinning) return;
        int slot = event.getRawSlot();
        for (int index = 0; index < SYMBOL_SLOTS.length; index++) {
            if (slot == SYMBOL_SLOTS[index]) {
                holder.selection = SlotGame.Symbol.values()[index]; redraw(holder, player); return;
            }
        }
        for (int index = 0; index < WAGER_SLOTS.length && index < holder.wagers.size(); index++) {
            if (slot == WAGER_SLOTS[index]) {
                holder.wager = holder.wagers.get(index); redraw(holder, player); return;
            }
        }
        if (slot == 40) startSpin(player, holder);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof MenuHolder) event.setCancelled(true);
    }

    private void startSpin(Player player, MenuHolder holder) {
        if (!activeSpins.add(player.getUniqueId())) return;
        boolean wagerWithdrawn = false; boolean settled = false;
        try {
            if (BigDecimal.valueOf(economy.balance(player)).compareTo(holder.wager) < 0) {
                release(holder); player.sendMessage(CasinoPlugin.color("&cBet rejected: insufficient funds")); return;
            }
            VaultEconomyGateway.Result charge = economy.withdraw(player, holder.wager.doubleValue());
            if (!charge.successful()) {
                release(holder); player.sendMessage(CasinoPlugin.color("&cBet rejected: " + safeError(charge.error()))); return;
            }
            wagerWithdrawn = true;
            SlotGame.Outcome outcome = game.spin(holder.tier, holder.selection, holder.wager, random);
            ledger.recordSpin(player.getUniqueId(), holder.tier, holder.selection, holder.wager, outcome);
            if (outcome.cashPayout().signum() > 0) {
                VaultEconomyGateway.Result refund = economy.deposit(player, outcome.cashPayout().doubleValue());
                if (!refund.successful()) throw new IllegalStateException("Push refund failed: " + safeError(refund.error()));
            }
            settled = true;
            holder.spinning = true;
            sessions.put(player.getUniqueId(), holder);
            if (holder.machine != null) rig.animate(holder.machine, holder.tier, holder.yaw, animationTicks, outcome.reels());
            holder.inventory.setItem(40, item(Material.LEVER, "&eReels spinning...", "&7Bet accepted: " + money(holder.wager)));
            animate(player, holder, outcome);
        } catch (SQLException | ReflectiveOperationException | RuntimeException exception) {
            if (wagerWithdrawn && !settled) {
                try {
                    VaultEconomyGateway.Result refund = economy.deposit(player, holder.wager.doubleValue());
                    if (!refund.successful()) exception.addSuppressed(new IllegalStateException(safeError(refund.error())));
                } catch (ReflectiveOperationException refundFailure) { exception.addSuppressed(refundFailure); }
            }
            release(holder);
            plugin.report(player, "The bet could not be started safely.", exception);
        }
    }

    private void animate(Player player, MenuHolder holder, SlotGame.Outcome outcome) {
        int frames = Math.max(10, animationTicks / 2);
        new BukkitRunnable() {
            int frame;
            @Override public void run() {
                try {
                    frame++;
                    for (int reel = 0; reel < 3; reel++) {
                        int stopAt = frames - (2 - reel) * 5;
                        SlotGame.Symbol shown = frame >= stopAt ? outcome.reels().get(reel)
                                : SlotGame.Symbol.values()[random.nextInt(SlotGame.Symbol.values().length)];
                        holder.inventory.setItem(REEL_SLOTS[reel], reelItem(shown));
                    }
                    if (player.isOnline()) player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.5f, 0.8f + frame * 0.02f);
                    if (frame < frames) return;
                    cancel();
                    holder.spinning = false;
                    finish(player, holder, outcome);
                    release(holder);
                } catch (RuntimeException exception) {
                    cancel(); holder.spinning = false; release(holder);
                    plugin.report(player, "The slot animation stopped unexpectedly; any winnings remain pending.", exception);
                }
            }
        }.runTaskTimer(plugin, 0L, 2L);
    }

    private void finish(Player player, MenuHolder holder, SlotGame.Outcome outcome) {
        String title = switch (outcome.resultType()) {
            case JACKPOT -> "&6&lJACKPOT"; case WIN -> "&a&lWIN";
            case PUSH -> "&e&lPUSH"; case LOSS -> "&c&lLOSS";
        };
        Material material = switch (outcome.resultType()) {
            case JACKPOT -> Material.GOLD_BLOCK; case WIN -> Material.EMERALD_BLOCK;
            case PUSH -> Material.GOLD_INGOT; case LOSS -> Material.COAL;
        };
        String payout = outcome.cashPayout().signum() > 0
                ? "Cash returned: " + money(outcome.cashPayout())
                : outcome.coinCount() > 0
                    ? "Payout: " + outcome.coinCount() + " doubloons (" + money(outcome.payoutValue()) + " value)"
                    : "Payout: " + money(BigDecimal.ZERO);
        holder.inventory.setItem(40, item(material, title,
                "&7Selected: &f" + display(holder.selection), "&7Wager: &f" + money(holder.wager),
                "&7Reels: &f" + reelSummary(outcome.reels()), "&7" + payout));
        if (player.isOnline()) {
            player.sendMessage(CasinoPlugin.color("&6" + holder.tier.displayName() + " &8| &fSelected "
                    + display(holder.selection) + " &8| &fReels " + reelSummary(outcome.reels())
                    + " &8| " + title + " &8| &f" + payout));
            switch (outcome.resultType()) {
                case JACKPOT -> {
                    player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                    player.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 1.0f);
                    player.spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0),
                            50, .6, .8, .6, .1);
                    player.sendTitle(CasinoPlugin.color("&6&lJACKPOT!"),
                            CasinoPlugin.color("&e" + payout), 5, 45, 10);
                }
                case WIN -> player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.1f);
                case PUSH -> player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
                case LOSS -> player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, .6f);
            }
            if (outcome.coinCount() > 0) payouts.deliverPending(player);
        }
    }

    private void release(MenuHolder holder) {
        sessions.remove(holder.playerId, holder);
        activeSpins.remove(holder.playerId);
    }

    private void redraw(MenuHolder holder, Player player) {
        Inventory inventory = holder.inventory;
        inventory.clear();
        inventory.setItem(4, item(Material.COMPASS, "&6" + holder.tier.displayName(),
                "&7" + holder.tier.tierLabel(),
                "&7Choose the symbol you think will land.",
                "&7Bet: &f" + money(holder.wager),
                "&7Jackpot: &e" + jackpotCoins(holder.tier) + " doubloons &7(1 in 27)",
                machineRule(holder.tier),
                holder.tier == SlotMachineTier.DREAD_ADMIRAL ? "&7One of each returns &e40 doubloons&7."
                        : "&7Push triple for this bet: &e" + display(SlotGame.pushSymbol(holder.selection))));
        for (int index = 0; index < SlotGame.Symbol.values().length; index++) {
            SlotGame.Symbol symbol = SlotGame.Symbol.values()[index];
            inventory.setItem(SYMBOL_SLOTS[index], item(symbolMaterial(symbol),
                    (holder.selection == symbol ? "&a✔ " : "&f") + display(symbol) + " bet",
                    holder.selection == symbol ? "&aSelected" : "&7Click to select"));
        }
        for (int index = 0; index < holder.wagers.size() && index < WAGER_SLOTS.length; index++) {
            BigDecimal wager = holder.wagers.get(index);
            inventory.setItem(WAGER_SLOTS[index], item(Material.GOLD_INGOT,
                    (holder.wager.compareTo(wager) == 0 ? "&a✔ " : "&e") + money(wager),
                    holder.wager.compareTo(wager) == 0 ? "&aSelected wager" : "&7Click to select"));
        }
        for (int slot : REEL_SLOTS) inventory.setItem(slot, item(Material.GRAY_DYE, "&7?"));
        String wallet;
        try { wallet = money(BigDecimal.valueOf(economy.balance(player))); }
        catch (ReflectiveOperationException exception) { wallet = "unavailable"; }
        inventory.setItem(40, item(Material.LEVER, "&cSPIN",
                "&7Bet: &f" + display(holder.selection), "&7Cost: &f" + money(holder.wager), "&7Wallet: &f" + wallet));
    }

    private Map<SlotMachineTier, List<BigDecimal>> configuredWagerBands() {
        Map<SlotMachineTier, List<BigDecimal>> bands = new EnumMap<>(SlotMachineTier.class);
        for (SlotMachineTier tier : SlotMachineTier.values()) bands.put(tier, tier.defaultWagers());
        return Map.copyOf(bands);
    }

    private String money(BigDecimal amount) { return currencySymbol + amount.setScale(2, java.math.RoundingMode.HALF_UP); }
    private static String safeError(String error) { return error == null || error.isBlank() ? "insufficient funds" : error; }
    private static String display(SlotGame.Symbol symbol) { return switch (symbol) { case SKULL -> "Skull"; case DOUBLOON -> "Doubloon"; case PARROT -> "Parrot"; }; }
    private static Material symbolMaterial(SlotGame.Symbol symbol) { return switch (symbol) { case SKULL -> Material.SKELETON_SKULL; case DOUBLOON -> Material.GOLD_NUGGET; case PARROT -> Material.FEATHER; }; }
    private static int jackpotCoins(SlotMachineTier tier) { return switch(tier){case LUCKY_BONES->1;case SKULLJACK->8;case DREAD_ADMIRAL->64;}; }
    private static String machineRule(SlotMachineTier tier) { return switch(tier){
        case LUCKY_BONES -> "&7Triple your selection wins; its Push triple refunds.";
        case SKULLJACK -> "&7Selected matches and matching pairs win.";
        case DREAD_ADMIRAL -> "&7Every result pays 20-64 doubloons.";
    }; }
    private static String reelSummary(List<SlotGame.Symbol> reels) {
        return reels.stream().map(CasinoMenu::display).collect(java.util.stream.Collectors.joining(" / "));
    }
    private ItemStack reelItem(SlotGame.Symbol symbol) {
        return symbol == SlotGame.Symbol.DOUBLOON ? items.coin(1) : item(symbolMaterial(symbol), "&f" + display(symbol));
    }

    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(CasinoPlugin.color(name));
        meta.setLore(java.util.Arrays.stream(lore).map(CasinoPlugin::color).toList());
        item.setItemMeta(meta); return item;
    }

    private static final class MenuHolder implements InventoryHolder {
        private final UUID playerId; private SlotGame.Symbol selection; private BigDecimal wager;
        private final Block machine; private final SlotMachineTier tier; private final float yaw;
        private final List<BigDecimal> wagers; private Inventory inventory; private boolean spinning;
        private MenuHolder(UUID playerId, SlotGame.Symbol selection, BigDecimal wager, Block machine,
                           SlotMachineTier tier, float yaw, List<BigDecimal> wagers) {
            this.playerId = playerId; this.selection = selection; this.wager = wager; this.machine = machine;
            this.tier = tier; this.yaw = yaw; this.wagers = wagers;
        }
        @Override public Inventory getInventory() { return inventory; }
    }
}
