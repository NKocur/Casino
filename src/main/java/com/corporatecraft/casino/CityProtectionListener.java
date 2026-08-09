package com.corporatecraft.casino;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.projectiles.ProjectileSource;

final class CityProtectionListener implements Listener {
    private final ProtectionPolicy protection;
    private final CasinoItems items;
    private final Map<UUID, Long> notices = new HashMap<>();

    CityProtectionListener(ProtectionPolicy protection, CasinoItems items) {
        this.protection = protection; this.items = items;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (denyBuild(event.getPlayer(), event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (denyBuild(event.getPlayer(), event.getBlockPlaced())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (denyBuild(event.getPlayer(), event.getBlockClicked().getRelative(event.getBlockFace()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (denyBuild(event.getPlayer(), event.getBlockClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Block clicked = event.getClickedBlock();
        if (clicked == null) return;
        Player player = event.getPlayer();
        if (event.getAction() == Action.PHYSICAL && clicked.getType() == Material.FARMLAND) {
            if (denyBuild(player, clicked)) event.setCancelled(true);
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        // Casino furnishings place barriers directly from an interaction rather
        // than firing BlockPlaceEvent, so guard their destination here too.
        if (isCasinoPlaceable(player.getInventory().getItemInMainHand())
                && denyBuild(player, clicked.getRelative(event.getBlockFace()))) {
            event.setCancelled(true); return;
        }

        ProtectionContext area = protection.at(clicked.getLocation());
        if (area.empty()) return;
        if (clicked.getState() instanceof InventoryHolder && !protection.canOpenContainers(player, area)) {
            event.setCancelled(true); notice(player, area, "Containers are protected in");
        } else if (clicked.getType().isInteractable() && !area.allows(CityFlag.PUBLIC_INTERACTIONS)
                && !protection.canBuild(player, area)) {
            event.setCancelled(true); notice(player, area, "Public interactions are disabled in");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        Object holder = event.getInventory().getHolder();
        org.bukkit.Location location = holder instanceof org.bukkit.block.BlockState state ? state.getLocation()
                : holder instanceof Entity entity ? entity.getLocation() : null;
        ProtectionContext area = protection.at(location);
        if (!area.empty() && !protection.canOpenContainers(player, area)) {
            event.setCancelled(true); notice(player, area, "Containers are protected in");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> denied(block, CityFlag.EXPLOSIONS));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplosion(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> denied(block, CityFlag.EXPLOSIONS));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) { if (denied(event.getBlock(), CityFlag.FIRE_SPREAD)) event.setCancelled(true); }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (event.getSource().getType() == Material.FIRE && denied(event.getBlock(), CityFlag.FIRE_SPREAD)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        ProtectionContext area = protection.at(event.getBlock().getLocation());
        if (area.empty() || area.allows(CityFlag.FIRE_SPREAD)) return;
        if (event.getPlayer() == null || !protection.canBuild(event.getPlayer(), area)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFluid(BlockFromToEvent event) {
        ProtectionContext destination = protection.at(event.getToBlock().getLocation());
        ProtectionContext source = protection.at(event.getBlock().getLocation());
        if (!ProtectionContext.same(source, destination) && !destination.empty() && !destination.allows(CityFlag.BUILDING)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block block : event.getBlocks()) if (crossesBoundary(block, block.getRelative(event.getDirection()))) {
            event.setCancelled(true); return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block block : event.getBlocks()) if (crossesBoundary(block, block.getRelative(event.getDirection()))) {
            event.setCancelled(true); return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof Mob && denied(event.getBlock(), CityFlag.MOB_GRIEFING)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHostileSpawn(CreatureSpawnEvent event) {
        if (!(event.getEntity() instanceof Enemy)) return;
        if (event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.COMMAND
                || event.getSpawnReason() == CreatureSpawnEvent.SpawnReason.CUSTOM) return;
        if (denied(event.getLocation().getBlock(), CityFlag.HOSTILE_MOB_SPAWNING)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        Player attacker = responsiblePlayer(event.getDamager());
        if (event.getEntity() instanceof Player victim) {
            ProtectionContext victimArea = protection.at(victim.getLocation());
            ProtectionContext attackerArea = attacker == null ? null : protection.at(attacker.getLocation());
            boolean protectedPvp = !victimArea.empty() && !victimArea.allows(CityFlag.PVP)
                    || attackerArea != null && !attackerArea.empty() && !attackerArea.allows(CityFlag.PVP);
            if (attacker != null && protectedPvp && !protection.bypass(attacker)) event.setCancelled(true);
            return;
        }
        if (event.getEntity() instanceof ArmorStand || event.getEntity() instanceof Hanging) {
            if (attacker != null) {
                if (denyBuild(attacker, event.getEntity().getLocation().getBlock())) event.setCancelled(true);
            } else if (denied(event.getEntity().getLocation().getBlock(), CityFlag.MOB_GRIEFING)) event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (denyBuild(event.getPlayer(), event.getRightClicked().getLocation().getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDecorationInteract(PlayerInteractEntityEvent event) {
        if ((event.getRightClicked() instanceof Hanging || event.getRightClicked() instanceof ArmorStand)
                && denyBuild(event.getPlayer(), event.getRightClicked().getLocation().getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnvironmentalDecorationDamage(EntityDamageEvent event) {
        if (event instanceof EntityDamageByEntityEvent) return;
        if ((event.getEntity() instanceof Hanging || event.getEntity() instanceof ArmorStand)
                && denied(event.getEntity().getLocation().getBlock(), CityFlag.BUILDING)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent event) {
        Player player = responsiblePlayer(event.getRemover());
        if (player == null) {
            if (denied(event.getEntity().getLocation().getBlock(), CityFlag.MOB_GRIEFING)) event.setCancelled(true);
        } else if (denyBuild(player, event.getEntity().getLocation().getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnvironmentalHangingBreak(HangingBreakEvent event) {
        if (event instanceof HangingBreakByEntityEvent) return;
        if (denied(event.getEntity().getLocation().getBlock(), CityFlag.BUILDING)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent event) {
        if (event.getPlayer() != null && denyBuild(event.getPlayer(), event.getEntity().getLocation().getBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent event) {
        Player player = event.getPlayer();
        if (player == null) {
            if (denied(event.getEntity().getLocation().getBlock(), CityFlag.BUILDING)) event.setCancelled(true);
        } else if (denyBuild(player, event.getEntity().getLocation().getBlock())) event.setCancelled(true);
    }

    private boolean denyBuild(Player player, Block block) {
        ProtectionContext area = protection.at(block.getLocation());
        if (protection.canBuild(player, area)) return false;
        notice(player, area, "Building is protected in"); return true;
    }

    private boolean denied(Block block, CityFlag flag) {
        ProtectionContext area = protection.at(block.getLocation());
        return !area.empty() && !area.allows(flag);
    }

    private boolean crossesBoundary(Block from, Block to) {
        ProtectionContext first = protection.at(from.getLocation()), second = protection.at(to.getLocation());
        return !ProtectionContext.same(first, second) && (!first.empty() || !second.empty());
    }

    private static Player responsiblePlayer(Entity entity) {
        if (entity instanceof Player player) return player;
        if (entity instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) return player;
        }
        return null;
    }

    private boolean isCasinoPlaceable(org.bukkit.inventory.ItemStack item) {
        return items.isMachine(item) || items.isRoulette(item) || items.isBlackjack(item)
                || items.isWarTable(item) || items.isCoinTossMachine(item) || items.isBoatman(item)
                || items.isExchangeClerk(item) || items.isDerby(item);
    }

    private void notice(Player player, ProtectionContext area, String action) {
        long now = System.currentTimeMillis();
        if (now - notices.getOrDefault(player.getUniqueId(), 0L) < 1500L) return;
        notices.put(player.getUniqueId(), now);
        player.sendMessage(CasinoPlugin.color("&c" + action + " &f" + area.displayName() + "&c."));
    }
}
