package com.corporatecraft.casino;

import java.sql.SQLException;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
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
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.joml.Vector3f;

final class CasinoWarTableListener implements Listener {
    private final CasinoPlugin plugin;
    private final CasinoLedger ledger;
    private final CasinoItems items;
    private final CasinoWarMenu menu;
    private final CasinoWarRig rig;

    CasinoWarTableListener(CasinoPlugin plugin, CasinoLedger ledger, CasinoItems items,
                           CasinoWarMenu menu, CasinoWarRig rig) {
        this.plugin = plugin;
        this.ledger = ledger;
        this.items = items;
        this.menu = menu;
        this.rig = rig;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) return;
        Player player = event.getPlayer();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (items.isWarTable(held)) {
            event.setCancelled(true);
            place(player, event.getClickedBlock(), event.getBlockFace(), held);
            return;
        }
        try {
            CasinoLedger.WarTable table = table(event.getClickedBlock());
            if (table == null) return;
            event.setCancelled(true);
            if (!player.hasPermission("casino.use")) {
                player.sendMessage(CasinoPlugin.color("&cYou cannot use Casino War tables."));
                return;
            }
            Block origin = origin(event.getClickedBlock().getWorld(), table);
            rig.ensure(origin, table.yaw());
            menu.open(player, origin, table.yaw());
        } catch (SQLException exception) {
            plugin.report(player, "The Casino War table could not be opened.", exception);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        try {
            CasinoLedger.WarTable table = table(event.getBlock());
            if (table == null) return;
            event.setCancelled(true);
            if (!event.getPlayer().hasPermission("casino.place")) {
                event.getPlayer().sendMessage(CasinoPlugin.color("&cYou cannot break Casino War tables."));
                return;
            }
            remove(event.getBlock().getWorld(), table, true);
        } catch (SQLException exception) {
            plugin.report(event.getPlayer(), "The Casino War table could not be removed.", exception);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent event) { event.blockList().removeIf(this::isTableUnchecked); }

    @EventHandler(ignoreCancelled = true)
    public void onExplosion(BlockExplodeEvent event) { event.blockList().removeIf(this::isTableUnchecked); }

    boolean removeTarget(Player player, boolean reportMissing) {
        Block block = player.getTargetBlockExact(8, FluidCollisionMode.NEVER);
        try {
            CasinoLedger.WarTable table = block == null ? null : table(block);
            if (table == null) {
                if (reportMissing) player.sendMessage(CasinoPlugin.color("&cLook directly at a casino game within 8 blocks."));
                return false;
            }
            remove(block.getWorld(), table, true);
            player.sendMessage(CasinoPlugin.color("&aCasino War table removed and dropped."));
            return true;
        } catch (SQLException exception) {
            plugin.report(player, "The Casino War table could not be removed.", exception);
            return false;
        }
    }

    private void place(Player player, Block clicked, BlockFace face, ItemStack held) {
        if (!player.hasPermission("casino.place")) {
            player.sendMessage(CasinoPlugin.color("&cYou cannot place Casino War tables."));
            return;
        }
        if (face == BlockFace.DOWN) {
            player.sendMessage(CasinoPlugin.color("&cPlace the table on a supported floor."));
            return;
        }
        Block first = clicked.getRelative(face);
        float yaw = Math.round(player.getYaw() / 90f) * 90f + 180f;
        Vector3f offset = new Vector3f(1, 0, 0).rotateY((float) Math.toRadians(180 - yaw));
        Block second = first.getRelative(Math.round(offset.x), 0, Math.round(offset.z));
        if (!first.isEmpty() || !second.isEmpty()) {
            player.sendMessage(CasinoPlugin.color("&cThe Casino War table needs two empty blocks side by side."));
            return;
        }
        if (!first.getRelative(BlockFace.DOWN).getType().isSolid()
                || !second.getRelative(BlockFace.DOWN).getType().isSolid()) {
            player.sendMessage(CasinoPlugin.color("&cBoth halves need solid floor support."));
            return;
        }
        try {
            first.setType(Material.BARRIER, false);
            second.setType(Material.BARRIER, false);
            ledger.addWarTable(first.getWorld().getUID(), first.getX(), first.getY(), first.getZ(),
                    second.getX(), second.getY(), second.getZ(), yaw);
            rig.spawn(first, yaw);
            if (player.getGameMode() != GameMode.CREATIVE) held.subtract(1);
            player.sendMessage(CasinoPlugin.color("&aBlackwake Casino War Table placed."));
        } catch (SQLException | RuntimeException exception) {
            first.setType(Material.AIR, false);
            second.setType(Material.AIR, false);
            try {
                CasinoLedger.WarTable stored = ledger.findWarTable(
                        first.getWorld().getUID(), first.getX(), first.getY(), first.getZ());
                if (stored != null) ledger.removeWarTable(stored);
            } catch (SQLException cleanup) {
                exception.addSuppressed(cleanup);
            }
            plugin.report(player, "The Casino War table could not be placed.", exception);
        }
    }

    private void remove(World world, CasinoLedger.WarTable table, boolean drop) throws SQLException {
        Block origin = origin(world, table);
        rig.remove(origin);
        for (CasinoLedger.TableCell cell : ledger.removeWarTable(table)) {
            Block block = world.getBlockAt(cell.x(), cell.y(), cell.z());
            if (block.getType() == Material.BARRIER) block.setType(Material.AIR, false);
        }
        if (drop) world.dropItemNaturally(origin.getLocation().add(.5, .5, .5), items.warTable());
    }

    private CasinoLedger.WarTable table(Block block) throws SQLException {
        if (block.getType() != Material.BARRIER) return null;
        return ledger.findWarTable(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    private boolean isTableUnchecked(Block block) {
        try { return table(block) != null; }
        catch (SQLException exception) { return true; }
    }

    private static Block origin(World world, CasinoLedger.WarTable table) {
        return world.getBlockAt(table.x(), table.y(), table.z());
    }
}
