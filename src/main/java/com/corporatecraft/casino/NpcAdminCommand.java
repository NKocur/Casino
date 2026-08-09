package com.corporatecraft.casino;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

final class NpcAdminCommand {
    private final CasinoPlugin plugin; private final NpcEngine engine; private final NpcEditorMenu editor;
    NpcAdminCommand(CasinoPlugin plugin, NpcEngine engine, NpcEditorMenu editor) { this.plugin=plugin;this.engine=engine;this.editor=editor; }

    boolean handle(CommandSender sender, String[] args) {
        if (!sender.hasPermission("casino.npc.admin")) return denied(sender);
        String action = args.length < 2 ? "help" : args[1].toLowerCase(Locale.ROOT);
        try {
            switch (action) {
                case "create" -> create(sender, args);
                case "wand" -> editor.giveWand(player(sender));
                case "edit" -> editor.open(player(sender), target(player(sender)));
                case "list" -> list(sender);
                case "inspect", "info" -> inspect(sender, target(player(sender)));
                case "remove", "delete" -> remove(sender);
                case "movehome" -> moveHome(sender);
                case "preview" -> { Player player=player(sender);engine.preview(player,target(player)); }
                case "repair" -> { NpcDefinition npc=target(player(sender));engine.repair(npc);sender.sendMessage(CasinoPlugin.color("&aNPC entities rebuilt.")); }
                case "enable" -> toggle(sender, true);
                case "disable" -> toggle(sender, false);
                case "packs" -> packs(sender, args);
                case "skins" -> skins(sender, args);
                default -> help(sender);
            }
        } catch (IllegalArgumentException | IllegalStateException exception) { sender.sendMessage(CasinoPlugin.color("&c" + exception.getMessage())); }
        catch (SQLException exception) {
            if (sender instanceof Player player) plugin.report(player, "The NPC operation failed.", exception);
            else plugin.getLogger().log(java.util.logging.Level.SEVERE, "NPC command failed", exception);
        }
        return true;
    }

    List<String> tabComplete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("casino.npc.admin")) return List.of();
        if (args.length == 2) return matching(List.of("create","wand","edit","list","inspect","remove","movehome","preview","repair","enable","disable","packs","skins"),args[1]);
        if (args.length == 3 && args[1].equalsIgnoreCase("create")) return matching(engine.packs().archetypes().stream().map(NpcArchetype::id).toList(),args[2]);
        if (args.length == 3 && args[1].equalsIgnoreCase("packs")) return matching(List.of("reload","list"),args[2]);
        if (args.length == 3 && args[1].equalsIgnoreCase("skins")) return matching(List.of("reload","list"),args[2]);
        return List.of();
    }

    private void create(CommandSender sender, String[] args) throws SQLException {
        Player player = player(sender);
        if (args.length > 3) throw new IllegalArgumentException("Use /casino npc create [archetype].");
        NpcArchetype archetype;
        if (args.length == 2) {
            archetype = new NpcArchetype("custom", "New NPC", "default", NpcMovement.STATIONARY,
                    8, 1.0, 8, "dialogue", List.of(), List.of(), List.of());
        } else {
            archetype = engine.packs().archetype(args[2]);
            if (archetype == null) throw new IllegalArgumentException("Unknown or ambiguous archetype. Use /casino npc packs list.");
        }
        NpcDefinition npc = engine.create(archetype, player.getLocation());
        player.sendMessage(CasinoPlugin.color("&aCreated " + npc.displayName() + ".")); editor.open(player, npc);
    }

    private void list(CommandSender sender) {
        List<NpcDefinition> npcs=engine.all();sender.sendMessage(CasinoPlugin.color("&6Managed NPCs (&f"+npcs.size()+"&6):"));
        for(NpcDefinition npc:npcs)sender.sendMessage(CasinoPlugin.color("&f"+npc.displayName()+" &7"+npc.id().toString().substring(0,8)
                +" &8["+npc.worldName()+"; "+npc.movement()+"; "+(npc.enabled()?"enabled":"disabled")+"]"));
    }

    private void inspect(CommandSender sender,NpcDefinition npc){sender.sendMessage(CasinoPlugin.color("&6"+npc.displayName()
            +"\n&7ID: &f"+npc.id()+"\n&7Archetype: &f"+npc.archetypeId()+"\n&7Skin: &f"+npc.skinId()+"\n&7Behavior: &f"+npc.behavior()
            +"\n&7Movement: &f"+npc.movement()+" &7Radius: &f"+npc.wanderRadius()+" &7Speed: &f"+npc.speed()
            +"\n&7Phrases: &f"+npc.greetings().size()+" greeting, "+npc.interactions().size()+" interaction, "+npc.idlePhrases().size()+" idle"));}

    private void remove(CommandSender sender)throws SQLException{Player player=player(sender);NpcDefinition npc=target(player);engine.delete(npc.id());sender.sendMessage(CasinoPlugin.color("&aDeleted "+npc.displayName()+"."));}
    private void moveHome(CommandSender sender)throws SQLException{Player player=player(sender);NpcDefinition npc=target(player);engine.update(npc.withHome(player.getLocation()));sender.sendMessage(CasinoPlugin.color("&aNPC home moved to your location."));}
    private void toggle(CommandSender sender,boolean value)throws SQLException{NpcDefinition npc=target(player(sender));engine.update(npc.withEnabled(value));sender.sendMessage(CasinoPlugin.color(value?"&aNPC enabled.":"&eNPC disabled."));}

    private void packs(CommandSender sender,String[] args){
        if(args.length>2&&args[2].equalsIgnoreCase("reload")){int count=engine.packs().reload();sender.sendMessage(CasinoPlugin.color("&aReloaded "+count+" NPC archetypes."));return;}
        sender.sendMessage(CasinoPlugin.color("&6NPC archetypes:"));for(NpcArchetype archetype:engine.packs().archetypes())sender.sendMessage(CasinoPlugin.color("&f"+archetype.id()+" &7- "+archetype.displayName()));
    }

    private void skins(CommandSender sender,String[] args){
        if(args.length>2&&args[2].equalsIgnoreCase("reload")){engine.packs().reload();sender.sendMessage(CasinoPlugin.color("&aReloaded "+engine.packs().skins().size()+" NPC skins."));return;}
        sender.sendMessage(CasinoPlugin.color("&6NPC skins:"));for(NpcSkin skin:engine.packs().skins())sender.sendMessage(CasinoPlugin.color("&f"+skin.id()));
    }

    private NpcDefinition target(Player player){Entity entity=player.getTargetEntity(8);NpcDefinition npc=entity==null?null:engine.definition(entity);if(npc==null)throw new IllegalArgumentException("Look directly at a managed NPC within 8 blocks.");return npc;}
    private static Player player(CommandSender sender){if(sender instanceof Player player)return player;throw new IllegalArgumentException("This NPC command requires an in-game player.");}
    private static void help(CommandSender sender){sender.sendMessage(CasinoPlugin.color("&6NPC administration"
            +"\n&f/casino npc create [archetype] &7- Place and edit an NPC"
            +"\n&f/casino npc wand &7- Get the right-click editor wand"
            +"\n&f/casino npc edit &7- Edit the targeted NPC (or sneak-right-click it)"
            +"\n&f/casino npc list|inspect|preview|movehome"
            +"\n&f/casino npc enable|disable|repair|remove"
            +"\n&f/casino npc packs list|reload"
            +"\n&f/casino npc skins list|reload"));}
    private static List<String> matching(List<String> values,String prefix){String lower=prefix.toLowerCase(Locale.ROOT);return values.stream().filter(value->value.toLowerCase(Locale.ROOT).startsWith(lower)).toList();}
    private static boolean denied(CommandSender sender){sender.sendMessage(CasinoPlugin.color("&cYou do not have permission."));return true;}
}
