package com.corporatecraft.casino;

import java.sql.SQLException;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;

final class ExchangeClerkListener implements Listener {
    private final CasinoPlugin plugin; private final CasinoLedger ledger; private final CasinoItems items;
    private final ExchangeMenu menu; private final ExchangeClerkRig rig;

    ExchangeClerkListener(CasinoPlugin plugin, CasinoLedger ledger, CasinoItems items,
                          ExchangeMenu menu, ExchangeClerkRig rig) {
        this.plugin=plugin;this.ledger=ledger;this.items=items;this.menu=menu;this.rig=rig;
    }

    void restore() throws SQLException {
        for (CasinoLedger.ExchangeClerk clerk : ledger.exchangeClerks()) {
            World world = plugin.getServer().getWorld(clerk.world());
            if (world != null) ensure(world, clerk);
        }
    }

    @EventHandler public void onWorldLoad(WorldLoadEvent event) {
        try { for (CasinoLedger.ExchangeClerk clerk : ledger.exchangeClerks(event.getWorld().getUID())) ensure(event.getWorld(), clerk); }
        catch (SQLException exception) { plugin.getLogger().severe("Could not restore Exchange Clerks in " + event.getWorld().getName() + ": " + exception.getMessage()); }
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void onInteract(PlayerInteractEvent event) {
        if(event.getHand()!=EquipmentSlot.HAND||event.getClickedBlock()==null)return;
        Player player=event.getPlayer();ItemStack held=player.getInventory().getItemInMainHand();
        if(items.isExchangeClerk(held)){event.setCancelled(true);place(player,event.getClickedBlock(),event.getBlockFace(),held);return;}
        try{CasinoLedger.ExchangeClerk clerk=clerk(event.getClickedBlock());if(clerk==null)return;event.setCancelled(true);open(player,event.getClickedBlock().getWorld(),clerk);}
        catch(SQLException exception){plugin.report(player,"The Exchange Clerk could not be opened.",exception);}
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void onEntityInteract(PlayerInteractEntityEvent event) {
        if(event.getHand()!=EquipmentSlot.HAND)return;Block origin=rig.controllerOf(event.getRightClicked());if(origin==null)return;event.setCancelled(true);
        try{CasinoLedger.ExchangeClerk clerk=clerk(origin);if(clerk!=null)open(event.getPlayer(),origin.getWorld(),clerk);}
        catch(SQLException exception){plugin.report(event.getPlayer(),"The Exchange Clerk could not be opened.",exception);}
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void onBreak(BlockBreakEvent event) {
        try{CasinoLedger.ExchangeClerk clerk=clerk(event.getBlock());if(clerk==null)return;event.setCancelled(true);
            if(!event.getPlayer().hasPermission("casino.place")){event.getPlayer().sendMessage(CasinoPlugin.color("&cYou cannot remove Exchange Clerks."));return;}
            remove(event.getBlock().getWorld(),clerk,true);
        }catch(SQLException exception){plugin.report(event.getPlayer(),"The Exchange Clerk could not be removed.",exception);}
    }

    @EventHandler(ignoreCancelled=true) public void onExplosion(EntityExplodeEvent event){event.blockList().removeIf(this::isClerkUnchecked);}
    @EventHandler(ignoreCancelled=true) public void onExplosion(BlockExplodeEvent event){event.blockList().removeIf(this::isClerkUnchecked);}

    boolean removeTarget(Player player,boolean reportMissing) {
        Entity target=null;RayTraceResult hit=player.getWorld().rayTraceEntities(player.getEyeLocation(),
                player.getEyeLocation().getDirection(),8,.15,rig::isClerkEntity);if(hit!=null)target=hit.getHitEntity();
        Block block=target==null?player.getTargetBlockExact(8,FluidCollisionMode.NEVER):rig.controllerOf(target);
        try{CasinoLedger.ExchangeClerk clerk=block==null?null:clerk(block);if(clerk==null){if(reportMissing)player.sendMessage(CasinoPlugin.color("&cLook directly at a casino game or Exchange Clerk within 8 blocks."));return false;}
            remove(block.getWorld(),clerk,true);player.sendMessage(CasinoPlugin.color("&aBlackwake Exchange Clerk removed and dropped."));return true;
        }catch(SQLException exception){plugin.report(player,"The Exchange Clerk could not be removed.",exception);return false;}
    }

    private void place(Player player,Block clicked,BlockFace face,ItemStack held) {
        if(!player.hasPermission("casino.place")){player.sendMessage(CasinoPlugin.color("&cYou cannot place Exchange Clerks."));return;}
        if(face==BlockFace.DOWN){player.sendMessage(CasinoPlugin.color("&cPlace the clerk on a supported floor."));return;}
        Block origin=clicked.getRelative(face);Block above=origin.getRelative(BlockFace.UP);
        if(!origin.isEmpty()||!above.isEmpty()){player.sendMessage(CasinoPlugin.color("&cThe clerk needs two empty blocks of height."));return;}
        if(!origin.getRelative(BlockFace.DOWN).getType().isSolid()){player.sendMessage(CasinoPlugin.color("&cThe clerk needs solid floor support."));return;}
        float yaw=Math.round(player.getYaw()/90f)*90f+180f;
        try{origin.setType(Material.BARRIER,false);ledger.addExchangeClerk(origin.getWorld().getUID(),origin.getX(),origin.getY(),origin.getZ(),yaw);rig.spawn(origin,yaw);
            if(player.getGameMode()!=GameMode.CREATIVE)held.subtract(1);player.sendMessage(CasinoPlugin.color("&aBlackwake Exchange Clerk placed."));}
        catch(SQLException|RuntimeException exception){origin.setType(Material.AIR,false);try{CasinoLedger.ExchangeClerk stored=ledger.findExchangeClerk(origin.getWorld().getUID(),origin.getX(),origin.getY(),origin.getZ());if(stored!=null)ledger.removeExchangeClerk(stored);}catch(SQLException cleanup){exception.addSuppressed(cleanup);}plugin.report(player,"The Exchange Clerk could not be placed.",exception);}
    }

    private void open(Player player,World world,CasinoLedger.ExchangeClerk clerk) {
        if(!player.hasPermission("casino.use")){player.sendMessage(CasinoPlugin.color("&cYou cannot use the Blackwake Exchange."));return;}
        Block origin=origin(world,clerk);rig.ensure(origin,clerk.yaw());menu.open(player);
    }
    private void ensure(World world,CasinoLedger.ExchangeClerk clerk){Block origin=origin(world,clerk);if(origin.getType()==Material.BARRIER)rig.ensure(origin,clerk.yaw());}
    private void remove(World world,CasinoLedger.ExchangeClerk clerk,boolean drop)throws SQLException{Block origin=origin(world,clerk);rig.remove(origin);ledger.removeExchangeClerk(clerk);if(origin.getType()==Material.BARRIER)origin.setType(Material.AIR,false);if(drop)world.dropItemNaturally(origin.getLocation().add(.5,.5,.5),items.exchangeClerk());}
    private CasinoLedger.ExchangeClerk clerk(Block block)throws SQLException{return block.getType()==Material.BARRIER?ledger.findExchangeClerk(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ()):null;}
    private boolean isClerkUnchecked(Block block){try{return clerk(block)!=null;}catch(SQLException exception){return true;}}
    private static Block origin(World world,CasinoLedger.ExchangeClerk clerk){return world.getBlockAt(clerk.x(),clerk.y(),clerk.z());}
}
