package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

final class DerbyMenu implements Listener {
    private static final int[] HORSE_SLOTS={10,11,12,13,14};
    private static final int[] WAGER_SLOTS={19,20,21,22};
    private final CasinoPlugin plugin;private final DerbyController controller;private final VaultEconomyGateway economy;
    private final List<BigDecimal>wagers;private final String currency;
    DerbyMenu(CasinoPlugin plugin,DerbyController controller,VaultEconomyGateway economy){
        this.plugin=plugin;this.controller=controller;this.economy=economy;currency=plugin.getConfig().getString("currency-symbol","$");
        wagers=new ArrayList<>();for(Object value:plugin.getConfig().getList("derby-wager-amounts",List.of(10,50,100,500)))
            try{BigDecimal amount=new BigDecimal(String.valueOf(value));if(amount.signum()>0)wagers.add(amount);}catch(NumberFormatException ignored){}
        if(wagers.isEmpty())wagers.add(BigDecimal.TEN);
    }
    void open(Player player){
        Holder holder=new Holder(player.getUniqueId(),DerbyGame.Horse.CRIMSON_CORSAIR,wagers.getFirst());
        holder.inventory=plugin.getServer().createInventory(holder,27,CasinoPlugin.color("&6Blackwake Wall Derby"));
        redraw(holder,player);player.openInventory(holder.inventory);
    }
    @EventHandler public void onClick(InventoryClickEvent event){
        if(!(event.getInventory().getHolder(false)instanceof Holder holder))return;event.setCancelled(true);
        if(!(event.getWhoClicked()instanceof Player player)||!holder.player.equals(player.getUniqueId()))return;
        int slot=event.getRawSlot();
        for(int i=0;i<HORSE_SLOTS.length;i++)if(slot==HORSE_SLOTS[i]){holder.horse=DerbyGame.Horse.values()[i];redraw(holder,player);return;}
        for(int i=0;i<WAGER_SLOTS.length&&i<wagers.size();i++)if(slot==WAGER_SLOTS[i]){holder.wager=wagers.get(i);redraw(holder,player);return;}
        if(slot==16){String error=controller.placeBet(player,holder.horse,holder.wager);if(error!=null)player.sendMessage(CasinoPlugin.color("&c"+error));else player.sendMessage(CasinoPlugin.color("&aBet accepted: &f"+holder.horse.displayName()+" &7for &f"+money(holder.wager)));redraw(holder,player);}
    }
    @EventHandler public void onDrag(InventoryDragEvent event){if(event.getInventory().getHolder(false)instanceof Holder)event.setCancelled(true);}
    private void redraw(Holder holder,Player player){
        Inventory inv=holder.inventory;inv.clear();DerbyGame.Horse[]horses=DerbyGame.Horse.values();
        Material[]materials={Material.RED_DYE,Material.GOLD_INGOT,Material.PRISMARINE_SHARD,Material.BONE,Material.EMERALD};
        for(int i=0;i<horses.length;i++){boolean selected=holder.horse==horses[i];inv.setItem(HORSE_SLOTS[i],item(materials[i],(selected?"&aSelected: ":"&f")+horses[i].displayName(),selected?"&aYour current pick":"&7Click to select this horse"));}
        for(int i=0;i<WAGER_SLOTS.length&&i<wagers.size();i++){BigDecimal wager=wagers.get(i);boolean selected=holder.wager.compareTo(wager)==0;inv.setItem(WAGER_SLOTS[i],item(Material.GOLD_NUGGET,(selected?"&aSelected: ":"&e")+money(wager),selected?"&aSelected wager":"&7Click to select"));}
        DerbyController.Bet placed=controller.bet(player.getUniqueId());String wallet;
        try{wallet=money(BigDecimal.valueOf(economy.balance(player)));}catch(ReflectiveOperationException exception){wallet="unavailable";}
        String phase=switch(controller.phase()){case BETTING->"Betting open";case LOCKED->"Betting locked";case RACING->"Race underway";};
        inv.setItem(4,item(Material.CLOCK,"&6Next Wall Derby","&7Status: &f"+phase,"&7Time: &f"+controller.secondsRemaining()+" seconds","&7Winner pays 5x in physical doubloons."));
        if(placed!=null)inv.setItem(16,item(Material.LIME_CONCRETE,"&aBET PLACED","&7Horse: &f"+placed.horse().displayName(),"&7Wager: &f"+money(placed.wager())));
        else inv.setItem(16,item(controller.phase()==DerbyController.Phase.BETTING?Material.LEVER:Material.BARRIER,controller.phase()==DerbyController.Phase.BETTING?"&aPLACE BET":"&cBETTING CLOSED","&7Horse: &f"+holder.horse.displayName(),"&7Cost: &f"+money(holder.wager),"&7Wallet: &f"+wallet));
    }
    private String money(BigDecimal amount){return currency+amount.stripTrailingZeros().toPlainString();}
    private static ItemStack item(Material material,String name,String...lore){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(CasinoPlugin.color(name));meta.setLore(java.util.Arrays.stream(lore).map(CasinoPlugin::color).toList());item.setItemMeta(meta);return item;}
    private static final class Holder implements InventoryHolder{private final UUID player;private DerbyGame.Horse horse;private BigDecimal wager;private Inventory inventory;Holder(UUID player,DerbyGame.Horse horse,BigDecimal wager){this.player=player;this.horse=horse;this.wager=wager;}@Override public Inventory getInventory(){return inventory;}}
}
