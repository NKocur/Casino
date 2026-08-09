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

final class CoinTossMachineListener implements Listener {
    private final CasinoPlugin plugin;private final CasinoLedger ledger;private final CasinoItems items;
    private final CoinTossMenu menu;private final CoinTossRig rig;
    CoinTossMachineListener(CasinoPlugin plugin,CasinoLedger ledger,CasinoItems items,CoinTossMenu menu,CoinTossRig rig){this.plugin=plugin;this.ledger=ledger;this.items=items;this.menu=menu;this.rig=rig;}

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void interact(PlayerInteractEvent event){
        if(event.getHand()!=EquipmentSlot.HAND||event.getClickedBlock()==null)return;
        Player player=event.getPlayer();ItemStack held=player.getInventory().getItemInMainHand();
        if(items.isCoinTossMachine(held)){event.setCancelled(true);place(player,event.getClickedBlock(),event.getBlockFace(),held);return;}
        try{CasinoLedger.CoinTossMachine machine=machine(event.getClickedBlock());if(machine==null)return;event.setCancelled(true);
            if(!player.hasPermission("casino.use")){player.sendMessage(CasinoPlugin.color("&cYou cannot use Coin Toss machines."));return;}
            Block origin=origin(player.getWorld(),machine);rig.ensure(origin,machine.yaw());menu.open(player,origin,machine.yaw());
        }catch(SQLException exception){plugin.report(player,"The Coin Toss machine could not be opened.",exception);}
    }

    @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void broken(BlockBreakEvent event){
        try{CasinoLedger.CoinTossMachine machine=machine(event.getBlock());if(machine==null)return;event.setCancelled(true);
            if(!event.getPlayer().hasPermission("casino.place")){event.getPlayer().sendMessage(CasinoPlugin.color("&cYou cannot remove Coin Toss machines."));return;}
            remove(event.getBlock().getWorld(),machine,true);event.getPlayer().sendMessage(CasinoPlugin.color("&aCorsair Coin Toss removed and dropped."));
        }catch(SQLException exception){plugin.report(event.getPlayer(),"The Coin Toss machine could not be removed.",exception);}
    }
    @EventHandler(ignoreCancelled=true)public void explode(EntityExplodeEvent event){event.blockList().removeIf(this::isMachineUnchecked);}
    @EventHandler(ignoreCancelled=true)public void explode(BlockExplodeEvent event){event.blockList().removeIf(this::isMachineUnchecked);}

    boolean removeTarget(Player player,boolean reportMissing){Block block=player.getTargetBlockExact(8,FluidCollisionMode.NEVER);try{
        CasinoLedger.CoinTossMachine machine=block==null?null:machine(block);if(machine==null){if(reportMissing)player.sendMessage(CasinoPlugin.color("&cLook directly at a Coin Toss machine within 8 blocks."));return false;}
        remove(block.getWorld(),machine,true);player.sendMessage(CasinoPlugin.color("&aCorsair Coin Toss removed and dropped."));return true;
    }catch(SQLException exception){plugin.report(player,"The Coin Toss machine could not be removed.",exception);return false;}}

    private void place(Player player,Block clicked,BlockFace face,ItemStack held){
        if(!player.hasPermission("casino.place")){player.sendMessage(CasinoPlugin.color("&cYou cannot place Coin Toss machines."));return;}
        if(face!=BlockFace.UP){player.sendMessage(CasinoPlugin.color("&cPlace the Coin Toss machine on top of a solid block."));return;}
        Block bottom=clicked.getRelative(BlockFace.UP),top=bottom.getRelative(BlockFace.UP);
        if(!clicked.getType().isSolid()||!bottom.isEmpty()||!top.isEmpty()){player.sendMessage(CasinoPlugin.color("&cThe machine needs a solid floor and two empty blocks of height."));return;}
        try{bottom.setType(Material.BARRIER,false);top.setType(Material.BARRIER,false);float yaw=Math.round(player.getYaw()/90f)*90f+180f;
            ledger.addCoinTossMachine(bottom.getWorld().getUID(),bottom.getX(),bottom.getY(),bottom.getZ(),yaw);rig.spawn(bottom,yaw);
            if(player.getGameMode()!=GameMode.CREATIVE)held.subtract(1);player.sendMessage(CasinoPlugin.color("&aBlackwake Corsair Coin Toss placed."));
        }catch(SQLException|RuntimeException exception){bottom.setType(Material.AIR,false);top.setType(Material.AIR,false);try{CasinoLedger.CoinTossMachine stored=ledger.findCoinTossMachine(bottom.getWorld().getUID(),bottom.getX(),bottom.getY(),bottom.getZ());if(stored!=null)ledger.removeCoinTossMachine(stored);}catch(SQLException cleanup){exception.addSuppressed(cleanup);}plugin.report(player,"The Coin Toss machine could not be placed.",exception);}
    }

    private void remove(World world,CasinoLedger.CoinTossMachine machine,boolean drop)throws SQLException{Block origin=origin(world,machine);rig.remove(origin);for(CasinoLedger.TableCell cell:ledger.removeCoinTossMachine(machine)){Block block=world.getBlockAt(cell.x(),cell.y(),cell.z());if(block.getType()==Material.BARRIER)block.setType(Material.AIR,false);}if(drop)world.dropItemNaturally(origin.getLocation().add(.5,.5,.5),items.coinTossMachine());}
    private CasinoLedger.CoinTossMachine machine(Block block)throws SQLException{return block.getType()==Material.BARRIER?ledger.findCoinTossMachine(block.getWorld().getUID(),block.getX(),block.getY(),block.getZ()):null;}
    private boolean isMachineUnchecked(Block block){try{return machine(block)!=null;}catch(SQLException exception){return true;}}
    private static Block origin(World world,CasinoLedger.CoinTossMachine machine){return world.getBlockAt(machine.x(),machine.y(),machine.z());}
}
