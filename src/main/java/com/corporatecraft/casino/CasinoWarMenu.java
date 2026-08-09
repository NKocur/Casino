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
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

final class CasinoWarMenu implements Listener{
    private final CasinoPlugin plugin;private final CasinoLedger ledger;private final VaultEconomyGateway economy;private final PayoutService payouts;private final CasinoWarRig rig;private final CasinoWarGame game=new CasinoWarGame();private final SecureRandom random=new SecureRandom();private final String currencySymbol;private final Map<UUID,Holder> sessions=new HashMap<>();private final Set<String> activeTables=new HashSet<>();
    CasinoWarMenu(CasinoPlugin plugin,CasinoLedger ledger,VaultEconomyGateway economy,PayoutService payouts,CasinoWarRig rig){this.plugin=plugin;this.ledger=ledger;this.economy=economy;this.payouts=payouts;this.rig=rig;currencySymbol=plugin.getConfig().getString("currency-symbol","$");}
    void open(Player p){open(p,null,0);}void open(Player p,Block origin,float yaw){Holder old=sessions.get(p.getUniqueId());if(old!=null){p.openInventory(old.inventory);return;}recover(p);Holder h=new Holder(p.getUniqueId(),origin,yaw);h.inventory=plugin.getServer().createInventory(h,54,CasinoPlugin.color("&4Blackwake Casino War"));redraw(h,p);p.openInventory(h.inventory);}
    @EventHandler public void click(InventoryClickEvent e){if(!(e.getInventory().getHolder(false)instanceof Holder h))return;e.setCancelled(true);if(!(e.getWhoClicked()instanceof Player p)||!h.playerId.equals(p.getUniqueId())||h.dealing)return;if(e.getRawSlot()==52)deal(p,h);}
    @EventHandler public void drag(InventoryDragEvent e){if(e.getInventory().getHolder(false)instanceof Holder)e.setCancelled(true);}@EventHandler public void join(PlayerJoinEvent e){recover(e.getPlayer());}
    private void deal(Player p,Holder h){String table=h.origin==null?null:key(h.origin);if(table!=null&&!activeTables.add(table)){p.sendMessage(CasinoPlugin.color("&cThat table is active."));return;}boolean charged=false;try{if(BigDecimal.valueOf(economy.balance(p)).compareTo(CasinoWarGame.WAGER)<0){release(h);p.sendMessage(CasinoPlugin.color("&cYou need "+money(CasinoWarGame.WAGER)+"."));return;}VaultEconomyGateway.Result charge=economy.withdraw(p,CasinoWarGame.WAGER.doubleValue());if(!charge.successful()){release(h);p.sendMessage(CasinoPlugin.color("&cBet rejected: "+safe(charge.error())));return;}charged=true;CasinoWarGame.Round dealt=game.deal(random);h.roundId=ledger.startWarRound(p.getUniqueId(),CasinoWarGame.WAGER,BigDecimal.ZERO);h.round=dealt;charged=false;h.dealing=true;sessions.put(h.playerId,h);if(h.origin!=null)rig.dealOpening(h.origin,h.yaw,h.round);redraw(h,p);plugin.getServer().getScheduler().runTaskLater(plugin,()->settle(p,h),12);}catch(SQLException|ReflectiveOperationException|RuntimeException ex){if(charged)try{economy.deposit(p,CasinoWarGame.WAGER.doubleValue());}catch(ReflectiveOperationException x){ex.addSuppressed(x);}release(h);plugin.report(p,"Casino War could not start safely.",ex);}}
    private void settle(Player p,Holder h){if(h.round==null)return;try{CasinoWarGame.Settlement s=game.settle(h.round,CasinoWarGame.WAGER,BigDecimal.ZERO);ledger.resolveWarRound(h.roundId,h.round,CasinoWarGame.WAGER,BigDecimal.ZERO,BigDecimal.ZERO,s);h.dealing=false;redraw(h,p);release(h);if(p.isOnline()){p.playSound(p.getLocation(),h.round.result()==CasinoWarGame.Result.PLAYER_WIN?Sound.ENTITY_PLAYER_LEVELUP:h.round.result()==CasinoWarGame.Result.SURRENDER?Sound.ENTITY_EXPERIENCE_ORB_PICKUP:Sound.BLOCK_NOTE_BLOCK_BASS,1,1);if(s.coinCount()>0)payouts.deliverPending(p);}}catch(SQLException|RuntimeException ex){release(h);plugin.report(p,"Casino War could not settle; the wager remains recoverable.",ex);}}
    private void redraw(Holder h,Player p){Inventory i=h.inventory;i.clear();i.setItem(4,item(Material.WRITABLE_BOOK,"&6Blackwake Casino War","&7Six-deck shoe; Ace high.","&7Higher card: 4 Doubloons","&7Tie: 1 Doubloon","&7Dealer higher: no payout","&7House edge: 3.70%"));if(h.round!=null){i.setItem(20,card(h.round.playerOpening(),"&aYour card"));i.setItem(24,card(h.round.dealerOpening(),"&cDealer card"));if(!h.dealing){CasinoWarGame.Settlement s=game.settle(h.round,CasinoWarGame.WAGER,BigDecimal.ZERO);i.setItem(40,item(s.coinCount()>1?Material.EMERALD_BLOCK:s.coinCount()==1?Material.GOLD_INGOT:Material.COAL,result(h.round.result()),"&7Payout: "+s.coinCount()+" Doubloons"));}}String wallet;try{wallet=money(BigDecimal.valueOf(economy.balance(p)));}catch(ReflectiveOperationException e){wallet="unavailable";}i.setItem(52,item(h.dealing?Material.CLOCK:Material.EMERALD_BLOCK,h.dealing?"&eDealing...":"&aDEAL","&7Cost: "+money(CasinoWarGame.WAGER),"&7Wallet: "+wallet));}
    private void recover(Player p){if(sessions.containsKey(p.getUniqueId()))return;try{BigDecimal refund=ledger.abandonedWarWager(p.getUniqueId());if(refund.signum()==0)return;VaultEconomyGateway.Result r=economy.deposit(p,refund.doubleValue());if(r.successful()){ledger.markWarRefunded(p.getUniqueId());p.sendMessage(CasinoPlugin.color("&aRefunded "+money(refund)+" from interrupted War."));}}catch(SQLException|ReflectiveOperationException e){plugin.report(p,"A War refund remains pending.",e);}}
    private void release(Holder h){sessions.remove(h.playerId,h);if(h.origin!=null)activeTables.remove(key(h.origin));}private String money(BigDecimal a){return currencySymbol+a.setScale(2,java.math.RoundingMode.HALF_UP);}private static String safe(String s){return s==null||s.isBlank()?"economy transaction failed":s;}private static String result(CasinoWarGame.Result r){return switch(r){case PLAYER_WIN->"&aYOU WIN";case SURRENDER->"&eTIE - HALF RETURN";default->"&cDEALER WINS";};}private static String key(Block b){return b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ();}
    private static ItemStack card(BlackjackGame.Card c,String title){boolean red=c.suit()==BlackjackGame.Suit.HEARTS||c.suit()==BlackjackGame.Suit.DIAMONDS;ItemStack i=item(Material.PAPER,title,(red?"&c":"&f")+c.rank()+" of "+c.suit());ItemMeta m=i.getItemMeta();m.setItemModel(NamespacedKey.fromString(BlackjackCardModels.id(c)));i.setItemMeta(m);return i;}private static ItemStack item(Material m,String n,String...l){ItemStack i=new ItemStack(m);ItemMeta meta=i.getItemMeta();meta.setDisplayName(CasinoPlugin.color(n));meta.setLore(java.util.Arrays.stream(l).map(CasinoPlugin::color).toList());i.setItemMeta(meta);return i;}
    private static final class Holder implements InventoryHolder{private final UUID playerId;private final Block origin;private final float yaw;private Inventory inventory;private CasinoWarGame.Round round;private UUID roundId;private boolean dealing;private Holder(UUID id,Block o,float y){playerId=id;origin=o;yaw=y;}public Inventory getInventory(){return inventory;}}
}
