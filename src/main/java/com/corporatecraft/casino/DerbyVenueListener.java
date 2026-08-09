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
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.joml.Vector3f;

final class DerbyVenueListener implements Listener {
    private final CasinoPlugin plugin;private final CasinoLedger ledger;private final CasinoItems items;
    private final DerbyMenu menu;private final DerbyRig rig;
    DerbyVenueListener(CasinoPlugin plugin,CasinoLedger ledger,CasinoItems items,DerbyMenu menu,DerbyRig rig){this.plugin=plugin;this.ledger=ledger;this.items=items;this.menu=menu;this.rig=rig;}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)public void onInteract(PlayerInteractEvent event){
        if(event.getHand()!=EquipmentSlot.HAND||event.getClickedBlock()==null)return;Player player=event.getPlayer();ItemStack held=player.getInventory().getItemInMainHand();
        if(items.isDerby(held)){event.setCancelled(true);place(player,event.getClickedBlock(),event.getBlockFace(),held);return;}
        try{CasinoLedger.DerbyVenue venue=venue(event.getClickedBlock());if(venue==null)return;event.setCancelled(true);open(player,venue);}catch(SQLException exception){plugin.report(player,"The Wall Derby could not be opened.",exception);}
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)public void onEntityInteract(PlayerInteractEntityEvent event){
        if(event.getHand()!=EquipmentSlot.HAND)return;Block center=rig.controllerOf(event.getRightClicked());if(center==null)return;event.setCancelled(true);
        try{CasinoLedger.DerbyVenue venue=venue(center);if(venue!=null)open(event.getPlayer(),venue);}catch(SQLException exception){plugin.report(event.getPlayer(),"The Wall Derby could not be opened.",exception);}
    }
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)public void onBreak(BlockBreakEvent event){try{CasinoLedger.DerbyVenue venue=venue(event.getBlock());if(venue==null)return;event.setCancelled(true);if(!event.getPlayer().hasPermission("casino.place")){event.getPlayer().sendMessage(CasinoPlugin.color("&cYou cannot remove Derby venues."));return;}remove(event.getBlock().getWorld(),venue,true);}catch(SQLException exception){plugin.report(event.getPlayer(),"The Wall Derby could not be removed.",exception);}}
    @EventHandler(ignoreCancelled=true)public void onExplosion(EntityExplodeEvent event){event.blockList().removeIf(this::isVenueUnchecked);}
    @EventHandler(ignoreCancelled=true)public void onExplosion(BlockExplodeEvent event){event.blockList().removeIf(this::isVenueUnchecked);}
    boolean removeTarget(Player player,boolean reportMissing){Block block=player.getTargetBlockExact(24,FluidCollisionMode.NEVER);try{CasinoLedger.DerbyVenue venue=block==null?null:venue(block);if(venue==null){if(reportMissing)player.sendMessage(CasinoPlugin.color("&cLook at a casino game controller block."));return false;}remove(block.getWorld(),venue,true);player.sendMessage(CasinoPlugin.color("&aBlackwake Wall Derby removed and dropped."));return true;}catch(SQLException exception){plugin.report(player,"The Wall Derby could not be removed.",exception);return false;}}
    private void open(Player player,CasinoLedger.DerbyVenue venue){if(!player.hasPermission("casino.use")){player.sendMessage(CasinoPlugin.color("&cYou cannot use the Wall Derby."));return;}Block center=origin(player.getWorld(),venue);rig.ensure(center,venue.yaw());menu.open(player);}
    private void place(Player player,Block clicked,BlockFace face,ItemStack held){
        if(!player.hasPermission("casino.place")){player.sendMessage(CasinoPlugin.color("&cYou cannot place Derby venues."));return;}
        if(face.getModY()!=0){player.sendMessage(CasinoPlugin.color("&cPlace the Derby against a vertical wall."));return;}
        Block center=clicked.getRelative(face);float yaw=Math.round(player.getYaw()/90f)*90f+180f;Vector3f right=new Vector3f(1,0,0).rotateY((float)Math.toRadians(180-yaw));
        for(int x=0;x<17;x++)for(int y=0;y<7;y++){Block front=center.getRelative(Math.round(right.x*(x-8)),y,Math.round(right.z*(x-8)));if(!front.isEmpty()){player.sendMessage(CasinoPlugin.color("&cThe Derby needs a clear 17x7 area; the placed controller is the bottom center."));return;}if(!front.getRelative(face.getOppositeFace()).getType().isSolid()){player.sendMessage(CasinoPlugin.color("&cThe entire 17x7 Derby needs solid wall support."));return;}}
        try{center.setType(Material.BARRIER,false);ledger.addDerbyVenue(center.getWorld().getUID(),center.getX(),center.getY(),center.getZ(),yaw);rig.spawn(center,yaw);if(player.getGameMode()!=GameMode.CREATIVE)held.subtract(1);player.sendMessage(CasinoPlugin.color("&aBlackwake Wall Derby placed. The controller is the bottom-center barrier."));}
        catch(SQLException|RuntimeException exception){center.setType(Material.AIR,false);try{CasinoLedger.DerbyVenue stored=ledger.findDerbyVenue(center.getWorld().getUID(),center.getX(),center.getY(),center.getZ());if(stored!=null)ledger.removeDerbyVenue(stored);}catch(SQLException cleanup){exception.addSuppressed(cleanup);}plugin.report(player,"The Wall Derby could not be placed.",exception);}
    }
    private void remove(World world,CasinoLedger.DerbyVenue venue,boolean drop)throws SQLException{Block center=origin(world,venue);rig.remove(center);ledger.removeDerbyVenue(venue);if(center.getType()==Material.BARRIER)center.setType(Material.AIR,false);if(drop)world.dropItemNaturally(center.getLocation().add(.5,.5,.5),items.derby());}
    private CasinoLedger.DerbyVenue venue(Block block)throws SQLException{return block.getType()==Material.BARRIER?ledger.findDerbyVenue(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ()):null;}
    private boolean isVenueUnchecked(Block block){try{return venue(block)!=null;}catch(SQLException exception){return true;}}
    private static Block origin(World world,CasinoLedger.DerbyVenue venue){return world.getBlockAt(venue.x(),venue.y(),venue.z());}
}
