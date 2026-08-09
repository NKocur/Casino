package com.corporatecraft.casino;

import java.sql.SQLException;
import java.util.UUID;
import org.bukkit.ChatColor;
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

final class BoatmanListener implements Listener {
    private final CasinoPlugin plugin;private final CasinoLedger ledger;private final CasinoItems items;private final BoatmanMenu menu;private final BoatmanRig rig;
    BoatmanListener(CasinoPlugin plugin,CasinoLedger ledger,CasinoItems items,BoatmanMenu menu,BoatmanRig rig){this.plugin=plugin;this.ledger=ledger;this.items=items;this.menu=menu;this.rig=rig;}
    void restore()throws SQLException{for(CasinoLedger.Boatman b:ledger.boatmen()){World world=plugin.getServer().getWorld(b.world());if(world!=null)ensure(world,b);}}
    @EventHandler public void worldLoad(WorldLoadEvent event){try{for(CasinoLedger.Boatman b:ledger.boatmen(event.getWorld().getUID()))ensure(event.getWorld(),b);}catch(SQLException e){plugin.getLogger().severe("Could not restore Boatmen: "+e.getMessage());}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)public void interact(PlayerInteractEvent event){if(event.getHand()!=EquipmentSlot.HAND||event.getClickedBlock()==null)return;Player player=event.getPlayer();ItemStack held=player.getInventory().getItemInMainHand();if(items.isBoatman(held)){event.setCancelled(true);place(player,event.getClickedBlock(),event.getBlockFace(),held);return;}try{CasinoLedger.Boatman b=boatman(event.getClickedBlock());if(b==null)return;event.setCancelled(true);open(player,event.getClickedBlock().getWorld(),b);}catch(SQLException e){plugin.report(player,"The Boatman could not be approached.",e);}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)public void entityInteract(PlayerInteractEntityEvent event){if(event.getHand()!=EquipmentSlot.HAND)return;Block origin=rig.controllerOf(event.getRightClicked());if(origin==null)return;event.setCancelled(true);try{CasinoLedger.Boatman b=boatman(origin);if(b!=null)open(event.getPlayer(),origin.getWorld(),b);}catch(SQLException e){plugin.report(event.getPlayer(),"The Boatman could not be approached.",e);}}
    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true)public void broken(BlockBreakEvent event){try{CasinoLedger.Boatman b=boatman(event.getBlock());if(b==null)return;event.setCancelled(true);if(!event.getPlayer().hasPermission("casino.place")){event.getPlayer().sendMessage(CasinoPlugin.color("&cYou cannot remove Boatmen."));return;}remove(event.getBlock().getWorld(),b,true);}catch(SQLException e){plugin.report(event.getPlayer(),"The Boatman could not be removed.",e);}}
    @EventHandler(ignoreCancelled=true)public void explode(EntityExplodeEvent e){e.blockList().removeIf(this::unchecked);}@EventHandler(ignoreCancelled=true)public void explode(BlockExplodeEvent e){e.blockList().removeIf(this::unchecked);}
    boolean removeTarget(Player player,boolean report){Block block=target(player);try{CasinoLedger.Boatman b=block==null?null:boatman(block);if(b==null){if(report)player.sendMessage(CasinoPlugin.color("&cLook directly at a Boatman within 8 blocks."));return false;}remove(block.getWorld(),b,true);player.sendMessage(CasinoPlugin.color("&a"+b.name()+" removed and dropped."));return true;}catch(SQLException e){plugin.report(player,"The Boatman could not be removed.",e);return false;}}
    boolean nameTarget(Player player,String name){String clean=ChatColor.stripColor(name).trim();if(clean.isBlank()||clean.length()>32){player.sendMessage(CasinoPlugin.color("&cBoatman names must be 1-32 characters."));return false;}Block block=target(player);try{CasinoLedger.Boatman b=block==null?null:boatman(block);if(b==null){player.sendMessage(CasinoPlugin.color("&cLook directly at a Boatman within 8 blocks."));return false;}ledger.renameBoatman(b.id(),clean);player.sendMessage(CasinoPlugin.color("&aBoatman destination renamed to &f"+clean+"&a."));return true;}catch(SQLException e){plugin.report(player,"The Boatman could not be renamed.",e);return false;}}
    private void place(Player player,Block clicked,BlockFace face,ItemStack held){if(!player.hasPermission("casino.place")){player.sendMessage(CasinoPlugin.color("&cYou cannot place Boatmen."));return;}if(face==BlockFace.DOWN){player.sendMessage(CasinoPlugin.color("&cPlace the Boatman on a supported floor."));return;}Block origin=clicked.getRelative(face);if(!origin.isEmpty()||!origin.getRelative(BlockFace.UP).isEmpty()||!origin.getRelative(BlockFace.DOWN).getType().isSolid()){player.sendMessage(CasinoPlugin.color("&cThe Boatman needs solid floor support and two empty blocks."));return;}float yaw=Math.round(player.getYaw()/90f)*90f+180f;org.bukkit.Location arrival=player.getLocation().clone();try{String name="Dock "+(ledger.boatmen().size()+1);origin.setType(Material.BARRIER,false);ledger.addBoatman(UUID.randomUUID(),name,origin.getWorld().getUID(),origin.getX(),origin.getY(),origin.getZ(),yaw,arrival.getX(),arrival.getY(),arrival.getZ(),arrival.getYaw());rig.spawn(origin,yaw);if(player.getGameMode()!=GameMode.CREATIVE)held.subtract(1);player.sendMessage(CasinoPlugin.color("&a"+name+" placed. Use &f/casino boatman name <name>&a while looking at him."));}catch(SQLException|RuntimeException e){origin.setType(Material.AIR,false);try{CasinoLedger.Boatman stored=ledger.findBoatman(origin.getWorld().getUID(),origin.getX(),origin.getY(),origin.getZ());if(stored!=null)ledger.removeBoatman(stored.id());}catch(SQLException cleanup){e.addSuppressed(cleanup);}plugin.report(player,"The Boatman could not be placed.",e);}}
    private void open(Player player,World world,CasinoLedger.Boatman b){if(!player.hasPermission("casino.use")){player.sendMessage(CasinoPlugin.color("&cYou cannot use Boatman travel."));return;}Block origin=origin(world,b);rig.ensure(origin,b.yaw());menu.open(player,b);}
    private void ensure(World world,CasinoLedger.Boatman b){Block origin=origin(world,b);if(origin.getType()==Material.BARRIER)rig.ensure(origin,b.yaw());}
    private void remove(World world,CasinoLedger.Boatman b,boolean drop)throws SQLException{Block origin=origin(world,b);rig.remove(origin);ledger.removeBoatman(b.id());if(origin.getType()==Material.BARRIER)origin.setType(Material.AIR,false);if(drop)world.dropItemNaturally(origin.getLocation().add(.5,.5,.5),items.boatman());}
    private Block target(Player player){Entity target=null;RayTraceResult hit=player.getWorld().rayTraceEntities(player.getEyeLocation(),player.getEyeLocation().getDirection(),8,.15,rig::isBoatmanEntity);if(hit!=null)target=hit.getHitEntity();return target==null?player.getTargetBlockExact(8,FluidCollisionMode.NEVER):rig.controllerOf(target);}
    private CasinoLedger.Boatman boatman(Block block)throws SQLException{return block.getType()==Material.BARRIER?ledger.findBoatman(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ()):null;}private boolean unchecked(Block b){try{return boatman(b)!=null;}catch(SQLException e){return true;}}private static Block origin(World world,CasinoLedger.Boatman b){return world.getBlockAt(b.x(),b.y(),b.z());}
}
