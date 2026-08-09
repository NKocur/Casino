package com.corporatecraft.casino;

import java.sql.SQLException;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

final class SlotMachineListener implements Listener {
    private final CasinoPlugin plugin; private final CasinoLedger ledger; private final CasinoItems items;
    private final CasinoMenu menu; private final PayoutService payouts; private final SlotMachineRig rig;

    SlotMachineListener(CasinoPlugin plugin, CasinoLedger ledger, CasinoItems items, CasinoMenu menu,
                        PayoutService payouts, SlotMachineRig rig) {
        this.plugin = plugin; this.ledger = ledger; this.items = items; this.menu = menu; this.payouts = payouts;
        this.rig = rig;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) return;
        Player player = event.getPlayer(); Block clicked = event.getClickedBlock();
        ItemStack held = player.getInventory().getItemInMainHand();
        var heldTier = items.machineTier(held);
        if (heldTier.isPresent()) {
            event.setCancelled(true); place(player, clicked, event.getBlockFace(), held, heldTier.orElseThrow()); return;
        }
        try {
            CasinoLedger.Machine machine = machine(clicked); if (machine == null) return;
            event.setCancelled(true);
            if (!player.hasPermission("casino.use")) player.sendMessage(CasinoPlugin.color("&cYou cannot use slot machines."));
            else {
                rig.ensure(clicked, machine.tier(), machine.yaw());
                menu.open(player, clicked, machine.tier(), machine.yaw());
            }
        } catch (SQLException exception) { plugin.report(player, "The slot machine could not be opened.", exception); }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        try {
            CasinoLedger.Machine machine = machine(event.getBlock()); if (machine == null) return;
            event.setCancelled(true);
            if (!event.getPlayer().hasPermission("casino.place")) {
                event.getPlayer().sendMessage(CasinoPlugin.color("&cYou cannot break slot machines.")); return;
            }
            remove(event.getBlock(), machine, true);
        } catch (SQLException exception) { plugin.report(event.getPlayer(), "The slot machine could not be removed.", exception); }
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) { payouts.deliverPending(event.getPlayer()); }
    @EventHandler(ignoreCancelled = true) public void onExplosion(EntityExplodeEvent event) { event.blockList().removeIf(this::isMachineUnchecked); }
    @EventHandler(ignoreCancelled = true) public void onExplosion(BlockExplodeEvent event) { event.blockList().removeIf(this::isMachineUnchecked); }

    boolean removeTarget(Player player, boolean reportMissing) {
        Block block = player.getTargetBlockExact(8, FluidCollisionMode.NEVER);
        try {
            CasinoLedger.Machine machine = block == null ? null : machine(block);
            if (machine == null) {
                if (reportMissing) player.sendMessage(CasinoPlugin.color(
                        "&cLook directly at a Skulljack or roulette table within 8 blocks."));
                return false;
            }
            remove(block, machine, true); player.sendMessage(CasinoPlugin.color("&a" + machine.tier().displayName()
                    + " removed and dropped.")); return true;
        } catch (SQLException exception) { plugin.report(player, "The slot machine could not be removed.", exception); return false; }
    }

    private void place(Player player, Block clicked, BlockFace face, ItemStack held, SlotMachineTier tier) {
        if (!player.hasPermission("casino.place")) { player.sendMessage(CasinoPlugin.color("&cYou cannot place slot machines.")); return; }
        Block target = clicked.getRelative(face);
        if (!target.isEmpty() || !target.getRelative(BlockFace.UP).isEmpty() || face == BlockFace.DOWN) {
            player.sendMessage(CasinoPlugin.color("&cThe machine needs two empty blocks of height.")); return;
        }
        try {
            target.setType(Material.BARRIER, false);
            float yaw = Math.round(player.getYaw() / 90.0f) * 90.0f + 180.0f;
            ledger.addMachine(target.getWorld().getUID(), target.getX(), target.getY(), target.getZ(), tier, yaw);
            rig.spawn(target, yaw, tier);
            if (player.getGameMode() != GameMode.CREATIVE) held.subtract(1);
            player.sendMessage(CasinoPlugin.color("&a" + tier.displayName() + " placed."));
        } catch (SQLException | RuntimeException exception) {
            target.setType(Material.AIR, false);
            try { ledger.removeMachine(target.getWorld().getUID(), target.getX(), target.getY(), target.getZ()); }
            catch (SQLException cleanupFailure) { exception.addSuppressed(cleanupFailure); }
            plugin.report(player, "The slot machine could not be placed.", exception);
        }
    }

    private void remove(Block block, CasinoLedger.Machine machine, boolean drop) throws SQLException {
        rig.remove(block);
        ledger.removeMachine(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        block.setType(Material.AIR, false);
        if (drop) block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5),
                items.machine(machine.tier()));
    }

    private CasinoLedger.Machine machine(Block block) throws SQLException {
        return block.getType() == Material.BARRIER
                ? ledger.findMachine(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ()) : null;
    }
    private boolean isMachineUnchecked(Block block) { try { return machine(block) != null; } catch (SQLException exception) { return true; } }
}
