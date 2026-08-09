package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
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

final class CoinTossMenu implements Listener {
    private static final int ANIMATION_TICKS=26;
    private final CasinoPlugin plugin;private final CasinoLedger ledger;private final VaultEconomyGateway economy;
    private final PayoutService payouts;private final CoinTossRig rig;private final CoinTossGame game=new CoinTossGame();
    private final SecureRandom random=new SecureRandom();private final String currencySymbol;
    private final Map<UUID,Holder> sessions=new HashMap<>();private final Set<String> activeMachines=new HashSet<>();

    CoinTossMenu(CasinoPlugin plugin,CasinoLedger ledger,VaultEconomyGateway economy,PayoutService payouts,CoinTossRig rig){
        this.plugin=plugin;this.ledger=ledger;this.economy=economy;this.payouts=payouts;this.rig=rig;
        currencySymbol=plugin.getConfig().getString("currency-symbol","$");
    }
    void open(Player player){open(player,null,0);}
    void open(Player player,Block origin,float yaw){Holder active=sessions.get(player.getUniqueId());if(active!=null){player.openInventory(active.inventory);return;}Holder holder=new Holder(player.getUniqueId(),origin,yaw);holder.inventory=plugin.getServer().createInventory(holder,27,CasinoPlugin.color("&6Corsair Coin Toss"));redraw(holder,player);player.openInventory(holder.inventory);}

    @EventHandler public void click(InventoryClickEvent event){
        if(!(event.getInventory().getHolder(false)instanceof Holder holder))return;event.setCancelled(true);
        if(!(event.getWhoClicked()instanceof Player player)||!holder.player.equals(player.getUniqueId())||holder.tossing)return;
        int slot=event.getRawSlot();
        if(slot==11){holder.selection=CoinTossGame.Side.HEADS;holder.outcome=null;redraw(holder,player);}
        else if(slot==15){holder.selection=CoinTossGame.Side.TAILS;holder.outcome=null;redraw(holder,player);}
        else if(slot==18){holder.wagerIndex=Math.max(0,holder.wagerIndex-1);holder.outcome=null;redraw(holder,player);}
        else if(slot==26){holder.wagerIndex=Math.min(CoinTossGame.WAGERS.size()-1,holder.wagerIndex+1);holder.outcome=null;redraw(holder,player);}
        else if(slot==22)toss(player,holder);
    }
    @EventHandler public void drag(InventoryDragEvent event){if(event.getInventory().getHolder(false)instanceof Holder)event.setCancelled(true);}

    private void toss(Player player,Holder holder){
        String machine=holder.origin==null?null:key(holder.origin);if(machine!=null&&!activeMachines.add(machine)){player.sendMessage(CasinoPlugin.color("&cThat Coin Toss machine is active."));return;}
        BigDecimal wager=holder.wager();boolean charged=false;
        try{
            if(BigDecimal.valueOf(economy.balance(player)).compareTo(wager)<0){release(holder,machine);player.sendMessage(CasinoPlugin.color("&cYou need "+money(wager)+"."));return;}
            VaultEconomyGateway.Result payment=economy.withdraw(player,wager.doubleValue());if(!payment.successful()){release(holder,machine);player.sendMessage(CasinoPlugin.color("&cBet rejected: "+safe(payment.error())));return;}
            charged=true;CoinTossGame.Outcome outcome=game.toss(holder.selection,wager,random);ledger.recordCoinToss(player.getUniqueId(),wager,outcome);
            charged=false;holder.tossing=true;holder.outcome=outcome;sessions.put(holder.player,holder);
            if(holder.origin!=null)rig.animate(holder.origin,holder.yaw,outcome.result());
            redraw(holder,player);animateMenu(player,holder);player.playSound(player.getLocation(),Sound.BLOCK_LEVER_CLICK,1,.9f);
            plugin.getServer().getScheduler().runTaskLater(plugin,()->finish(player,holder,machine),ANIMATION_TICKS+1L);
        }catch(SQLException|ReflectiveOperationException|RuntimeException exception){if(charged)try{economy.deposit(player,wager.doubleValue());}catch(ReflectiveOperationException refund){exception.addSuppressed(refund);}release(holder,machine);plugin.report(player,"The coin toss could not start safely.",exception);}
    }

    private void animateMenu(Player player,Holder holder){
        int[] border={0,1,2,3,5,6,7,8,9,10,12,14,16,17,19,20,21,23,24,25};
        new BukkitRunnable(){int frame;@Override public void run(){if(!holder.tossing){cancel();return;}boolean heads=frame%2==0;Material glass=heads?Material.RED_STAINED_GLASS_PANE:Material.LIME_STAINED_GLASS_PANE;for(int slot:border)holder.inventory.setItem(slot,item(glass," "));holder.inventory.setItem(13,item(Material.GOLD_NUGGET,heads?"&cHEADS — CRIMSON SKULL":"&aTAILS — EMERALD CROWN","&eFlipping...","&7Your call: "+holder.selection));if(player.isOnline())player.playSound(player.getLocation(),Sound.BLOCK_NOTE_BLOCK_HAT,.45f,.7f+frame*.045f);if(frame++>=12)cancel();}}.runTaskTimer(plugin,0L,2L);
    }

    private void finish(Player player,Holder holder,String machine){holder.tossing=false;redraw(holder,player);release(holder,machine);if(!player.isOnline())return;player.playSound(player.getLocation(),holder.outcome.won()?Sound.ENTITY_PLAYER_LEVELUP:Sound.BLOCK_NOTE_BLOCK_BASS,1,holder.outcome.won()?1:.6f);if(holder.outcome.coinCount()>0)payouts.deliverPending(player);}

    private void redraw(Holder holder,Player player){
        Inventory inventory=holder.inventory;inventory.clear();BigDecimal wager=holder.wager();int winCoins=CoinTossGame.payoutCoins(wager);
        inventory.setItem(4,item(Material.GOLD_NUGGET,"&6Blackwake Corsair Coin Toss","&7A true 50/50 toss.","&7Wager: "+money(wager),"&7Correct call pays "+winCoins+" Doubloons.","&7RTP: 96.15%"));
        inventory.setItem(11,item(holder.selection==CoinTossGame.Side.HEADS?Material.LIME_DYE:Material.RED_DYE,(holder.selection==CoinTossGame.Side.HEADS?"&aSelected: ":"&7")+"HEADS","&7The crimson skull face"));
        inventory.setItem(15,item(holder.selection==CoinTossGame.Side.TAILS?Material.LIME_DYE:Material.EMERALD,(holder.selection==CoinTossGame.Side.TAILS?"&aSelected: ":"&7")+"TAILS","&7The emerald crown face"));
        inventory.setItem(18,item(holder.wagerIndex==0?Material.GRAY_DYE:Material.ARROW,holder.wagerIndex==0?"&7Lowest wager":"&eLower wager","&7Current: "+money(wager)));
        inventory.setItem(26,item(holder.wagerIndex==CoinTossGame.WAGERS.size()-1?Material.GRAY_DYE:Material.ARROW,holder.wagerIndex==CoinTossGame.WAGERS.size()-1?"&7Highest wager":"&eHigher wager","&7Current: "+money(wager)));
        if(holder.tossing){inventory.setItem(13,item(Material.GOLD_NUGGET,"&eThe coin rises..."));inventory.setItem(22,item(Material.CLOCK,"&eCoin in the air...","&7Called: "+holder.selection,"&7Wager: "+money(wager)));}
        else if(holder.outcome!=null){inventory.setItem(13,item(Material.GOLD_NUGGET,holder.outcome.result()==CoinTossGame.Side.HEADS?"&cLanded: HEADS":"&aLanded: TAILS"));inventory.setItem(22,item(holder.outcome.won()?Material.GOLD_BLOCK:Material.COAL,holder.outcome.won()?"&6WIN — "+holder.outcome.coinCount()+" Doubloons":"&8LOSS","&7Called: "+holder.selection,"&7Landed: "+holder.outcome.result()));}
        else{String wallet;try{wallet=money(BigDecimal.valueOf(economy.balance(player)));}catch(ReflectiveOperationException exception){wallet="unavailable";}inventory.setItem(13,item(Material.GOLD_NUGGET,"&6Winning payout: "+winCoins+" Doubloons","&7Gross value: "+money(SlotGame.DOUBLOON_VALUE.multiply(BigDecimal.valueOf(winCoins)))));inventory.setItem(22,item(Material.LEVER,"&aTOSS THE COIN","&7Call: "+holder.selection,"&7Cost: "+money(wager),"&7Wallet: "+wallet));}
    }

    private void release(Holder holder,String machine){sessions.remove(holder.player,holder);if(machine!=null)activeMachines.remove(machine);}private String money(BigDecimal value){return currencySymbol+value.setScale(2,java.math.RoundingMode.HALF_UP);}private static String safe(String value){return value==null||value.isBlank()?"economy transaction failed":value;}private static String key(Block block){return block.getWorld().getUID()+":"+block.getX()+":"+block.getY()+":"+block.getZ();}private static ItemStack item(Material material,String name,String...lore){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(CasinoPlugin.color(name));meta.setLore(java.util.Arrays.stream(lore).map(CasinoPlugin::color).toList());item.setItemMeta(meta);return item;}
    private static final class Holder implements InventoryHolder{private final UUID player;private final Block origin;private final float yaw;private Inventory inventory;private CoinTossGame.Side selection=CoinTossGame.Side.HEADS;private CoinTossGame.Outcome outcome;private boolean tossing;private int wagerIndex;private Holder(UUID player,Block origin,float yaw){this.player=player;this.origin=origin;this.yaw=yaw;}@Override public Inventory getInventory(){return inventory;}private BigDecimal wager(){return CoinTossGame.WAGERS.get(wagerIndex);}}
}
