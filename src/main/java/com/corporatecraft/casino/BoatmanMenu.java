package com.corporatecraft.casino;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Native pirate conversation dialogs and fare transactions for the Boatman network. */
final class BoatmanMenu implements Listener {
    static final BigDecimal FARE=new BigDecimal("100");
    private static final String[] GREETINGS={
            "Ahoy there, matey! The tide be fair and me boat be ready.",
            "Need passage across the black waters, do ye?",
            "Step lively, sailor. I know every safe channel between these shores.",
            "Arrr, another soul lookin' to cheat the long road.",
            "Fair winds today, matey. Where shall I take ye?"
    };
    private final CasinoPlugin plugin;private final CasinoLedger ledger;private final VaultEconomyGateway economy;
    private final String currencySymbol;private final Set<UUID> traveling=new java.util.HashSet<>();

    BoatmanMenu(CasinoPlugin plugin,CasinoLedger ledger,VaultEconomyGateway economy){this.plugin=plugin;this.ledger=ledger;this.economy=economy;currencySymbol=plugin.getConfig().getString("currency-symbol","$");}

    void open(Player player,CasinoLedger.Boatman source){
        try{
            List<CasinoLedger.Boatman> destinations=ledger.boatmen().stream().filter(b->!b.id().equals(source.id())).toList();
            player.showDialog(destinations.isEmpty()?noRoutes(source):destinations.size()==1
                    ?confirmation(source,destinations.getFirst()):destinationList(source,destinations));
            player.playSound(player.getLocation(),Sound.ENTITY_VILLAGER_AMBIENT,.65f,.8f);
        }catch(SQLException exception){plugin.report(player,"The Boatman could not find his routes.",exception);}
    }

    private Dialog noRoutes(CasinoLedger.Boatman source){
        return Dialog.create(factory->factory.empty().base(base(source,
                greeting()+"\n\nBut blast it—there be no other marked docks on me chart yet.")).type(DialogType.notice(
                ActionButton.builder(Component.text("I'll return later",NamedTextColor.GRAY)).build())));
    }

    private Dialog confirmation(CasinoLedger.Boatman source,CasinoLedger.Boatman destination){
        ActionButton sail=travelButton(source,destination,Component.text("Aye, set sail!",NamedTextColor.GREEN));
        ActionButton stay=ActionButton.builder(Component.text("Nay, I'll keep me feet dry",NamedTextColor.RED))
                .tooltip(Component.text("Decline the voyage",NamedTextColor.GRAY)).build();
        String speech=greeting()+"\n\nFor "+money(FARE)+", I'll take ye to "+destination.name()+
                " and see ye safely ashore. What say ye?";
        return Dialog.create(factory->factory.empty().base(base(source,speech))
                .type(DialogType.confirmation(sail,stay)));
    }

    private Dialog destinationList(CasinoLedger.Boatman source,List<CasinoLedger.Boatman> destinations){
        List<ActionButton> actions=new ArrayList<>();
        for(CasinoLedger.Boatman destination:destinations)actions.add(travelButton(source,destination,
                Component.text("Sail to "+destination.name()+" — "+money(FARE),NamedTextColor.GREEN)));
        ActionButton stay=ActionButton.builder(Component.text("Nay, not today",NamedTextColor.RED)).build();
        return Dialog.create(factory->factory.empty().base(base(source,
                greeting()+"\n\nName yer destination. Passage be "+money(FARE)+" to any marked dock."))
                .type(DialogType.multiAction(actions).columns(Math.min(2,Math.max(1,actions.size())))
                        .exitAction(stay).build()));
    }

    private ActionButton travelButton(CasinoLedger.Boatman source,CasinoLedger.Boatman destination,Component label){
        return ActionButton.builder(label).tooltip(Component.text("Pay "+money(FARE)+" and travel to "+destination.name(),NamedTextColor.GOLD))
                .action(DialogAction.customClick((response,audience)->{
                    if(audience instanceof Player player)plugin.getServer().getScheduler().runTask(plugin,
                            ()->travel(player,source.id(),destination.id()));
                },ClickCallback.Options.builder().uses(1).build())).build();
    }

    private DialogBase base(CasinoLedger.Boatman source,String speech){
        return DialogBase.builder(Component.text(source.name(),NamedTextColor.GOLD))
                .externalTitle(Component.text("Speak with "+source.name(),NamedTextColor.GOLD))
                .canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(DialogBody.plainMessage(Component.text(speech,NamedTextColor.YELLOW),380)))
                .build();
    }

    private static String greeting(){return GREETINGS[ThreadLocalRandom.current().nextInt(GREETINGS.length)];}

    private void travel(Player player,UUID sourceId,UUID destinationId){if(!traveling.add(player.getUniqueId()))return;boolean charged=false;try{
        CasinoLedger.Boatman source=ledger.findBoatman(sourceId),destination=ledger.findBoatman(destinationId);if(source==null||destination==null){player.sendMessage(CasinoPlugin.color("&cThat route is no longer available."));return;}
        World world=plugin.getServer().getWorld(destination.world());if(world==null){player.sendMessage(CasinoPlugin.color("&c"+destination.name()+" is currently unavailable."));return;}
        Location arrival=new Location(world,destination.arrivalX(),destination.arrivalY(),destination.arrivalZ(),destination.arrivalYaw(),0);if(!safe(arrival)){player.sendMessage(CasinoPlugin.color("&cThe landing at "+destination.name()+" is obstructed. Ask an administrator to move that Boatman."));return;}
        VaultEconomyGateway.Result payment=economy.withdraw(player,FARE.doubleValue());if(!payment.successful()){player.sendMessage(CasinoPlugin.color("&cThe Boatman requires "+money(FARE)+": "+safeError(payment.error())));return;}charged=true;
        player.closeInventory();player.leaveVehicle();player.playSound(player.getLocation(),Sound.ENTITY_BOAT_PADDLE_WATER,1,.8f);
        if(!player.teleport(arrival,PlayerTeleportEvent.TeleportCause.PLUGIN))throw new IllegalStateException("teleport was cancelled");
        charged=false;player.playSound(arrival,Sound.ENTITY_BOAT_PADDLE_WATER,1,1.1f);player.sendTitle(CasinoPlugin.color("&6"+destination.name()),CasinoPlugin.color("&7The Boatman delivers you safely ashore."),10,50,10);
        try{ledger.recordBoatmanTrip(player.getUniqueId(),source.id(),destination.id(),FARE);}catch(SQLException logFailure){plugin.getLogger().warning("Could not record Boatman trip: "+logFailure.getMessage());}
    }catch(SQLException|ReflectiveOperationException|RuntimeException exception){if(charged)try{economy.deposit(player,FARE.doubleValue());}catch(ReflectiveOperationException refund){exception.addSuppressed(refund);}plugin.report(player,"The Boatman could not complete the voyage; any charged fare was refunded.",exception);}finally{traveling.remove(player.getUniqueId());}}

    private static boolean safe(Location location){return location.getBlock().isPassable()&&location.clone().add(0,1,0).getBlock().isPassable()&&location.clone().add(0,-1,0).getBlock().getType().isSolid();}
    private String money(BigDecimal amount){return currencySymbol+amount.setScale(2,java.math.RoundingMode.HALF_UP);}private static String safeError(String value){return value==null||value.isBlank()?"insufficient funds":value;}
}
