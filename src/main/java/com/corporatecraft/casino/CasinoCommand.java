package com.corporatecraft.casino;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class CasinoCommand implements CommandExecutor, TabCompleter {
    private final CasinoPlugin plugin; private final CasinoItems items; private final CasinoMenu menu;
    private final SlotMachineListener machines;
    private final RouletteMenu rouletteMenu; private final RouletteTableListener rouletteTables;
    private final BlackjackMenu blackjackMenu; private final BlackjackTableListener blackjackTables;
    private final CasinoWarMenu warMenu; private final CasinoWarTableListener warTables;
    private final CoinTossMenu coinTossMenu; private final CoinTossMachineListener coinTossMachines;
    private final ExchangeMenu exchangeMenu; private final ExchangeClerkListener exchangeClerks;
    private final BoatmanMenu boatmanMenu; private final BoatmanListener boatmen;
    private final DerbyController derby; private final DerbyMenu derbyMenu; private final DerbyVenueListener derbyVenues;
    private final CityAdminCommand cityAdmin;
    private final ProtectionZoneAdminCommand zoneAdmin;
    private final CityAtlasService atlas;
    private final NpcAdminCommand npcAdmin;

    CasinoCommand(CasinoPlugin plugin, CasinoItems items, CasinoMenu menu, SlotMachineListener machines,
                  RouletteMenu rouletteMenu, RouletteTableListener rouletteTables,
                  BlackjackMenu blackjackMenu, BlackjackTableListener blackjackTables,
                  CasinoWarMenu warMenu, CasinoWarTableListener warTables,
                  CoinTossMenu coinTossMenu, CoinTossMachineListener coinTossMachines,
                  ExchangeMenu exchangeMenu, ExchangeClerkListener exchangeClerks,
                  BoatmanMenu boatmanMenu, BoatmanListener boatmen,
                  DerbyController derby, DerbyMenu derbyMenu, DerbyVenueListener derbyVenues,
                  CityAdminCommand cityAdmin, ProtectionZoneAdminCommand zoneAdmin, CityAtlasService atlas, NpcAdminCommand npcAdmin) {
        this.plugin = plugin; this.items = items; this.menu = menu; this.machines = machines;
        this.rouletteMenu = rouletteMenu; this.rouletteTables = rouletteTables;
        this.blackjackMenu = blackjackMenu; this.blackjackTables = blackjackTables;
        this.warMenu = warMenu; this.warTables = warTables;
        this.coinTossMenu = coinTossMenu; this.coinTossMachines = coinTossMachines;
        this.exchangeMenu = exchangeMenu; this.exchangeClerks = exchangeClerks;
        this.boatmanMenu = boatmanMenu; this.boatmen = boatmen;
        this.derby = derby; this.derbyMenu = derbyMenu; this.derbyVenues = derbyVenues;
        this.cityAdmin = cityAdmin;
        this.zoneAdmin = zoneAdmin;
        this.atlas = atlas;
        this.npcAdmin = npcAdmin;
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String action = args.length == 0 ? "help" : args[0].toLowerCase(java.util.Locale.ROOT);
        switch (action) {
            case "open" -> {
                if (!(sender instanceof Player player)) return playerOnly(sender);
                if (!sender.hasPermission("casino.admin")) return denied(sender);
                if (args.length > 1 && args[1].equalsIgnoreCase("roulette")) rouletteMenu.open(player);
                else if (args.length > 1 && args[1].equalsIgnoreCase("blackjack")) blackjackMenu.open(player);
                else if (args.length > 1 && isWar(args[1])) warMenu.open(player);
                else if (args.length > 1 && isCoinToss(args[1])) coinTossMenu.open(player);
                else if (args.length > 1 && isExchange(args[1])) exchangeMenu.open(player);
                else if (args.length > 1 && isDerby(args[1])) derbyMenu.open(player);
                else if (args.length > 1 && SlotMachineTier.parse(args[1]).isPresent())
                    menu.open(player, SlotMachineTier.parse(args[1]).orElseThrow());
                else menu.open(player);
            }
            case "remove" -> {
                if (!(sender instanceof Player player)) return playerOnly(sender);
                if (!sender.hasPermission("casino.admin")) return denied(sender);
                if (!boatmen.removeTarget(player, false) && !exchangeClerks.removeTarget(player, false) && !coinTossMachines.removeTarget(player, false)
                        && !machines.removeTarget(player, false)
                        && !rouletteTables.removeTarget(player, false) && !blackjackTables.removeTarget(player, false)
                        && !warTables.removeTarget(player, false))
                    derbyVenues.removeTarget(player, true);
            }
            case "give" -> give(sender, args);
            case "boatman" -> {
                if (!(sender instanceof Player player)) return playerOnly(sender);
                if (!sender.hasPermission("casino.admin")) return denied(sender);
                if (args.length > 2 && args[1].equalsIgnoreCase("name"))
                    boatmen.nameTarget(player, String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)));
                else sender.sendMessage(CasinoPlugin.color("&f/casino boatman name <destination name> &7- Rename the targeted Boatman"));
            }
            case "derby" -> {
                if (!sender.hasPermission("casino.admin")) return denied(sender);
                if (args.length > 1 && args[1].equalsIgnoreCase("start")) {
                    sender.sendMessage(CasinoPlugin.color(derby.startEarly()
                            ? "&aThe Wall Derby is starting now."
                            : "&cA Wall Derby race is already underway."));
                } else {
                    sender.sendMessage(CasinoPlugin.color("&6Wall Derby: &f" + derby.phase()
                            + " &7(" + derby.secondsRemaining() + " seconds remaining)"
                            + "\n&f/casino derby start &7- Start the current race immediately"));
                }
            }
            case "city" -> cityAdmin.handle(sender, args);
            case "zone", "protection" -> zoneAdmin.handle(sender, args);
            case "atlas" -> atlas.handle(sender, args);
            case "npc" -> npcAdmin.handle(sender, args);
            default -> sender.sendMessage(CasinoPlugin.color("&6Blackwake Casino commands"
                    + "\n&f/casino give lucky-bones [player] &7- Give the low-stakes slot"
                    + "\n&f/casino give skulljack [player] &7- Give the standard-stakes slot"
                    + "\n&f/casino give dread-admiral [player] &7- Give the high-stakes slot"
                    + "\n&f/casino give roulette [player] &7- Give a roulette table"
                    + "\n&f/casino give blackjack [player] &7- Give a blackjack table"
                    + "\n&f/casino give war [player] &7- Give a Casino War table"
                    + "\n&f/casino give coin-toss [player] &7- Give a Corsair Coin Toss machine"
                    + "\n&f/casino give boatman [player] &7- Give a Boatman destination NPC"
                    + "\n&f/casino give exchange [player] &7- Give a Blackwake Exchange Clerk"
                    + "\n&f/casino give derby [player] &7- Give a 17x7 Wall Derby controller"
                    + "\n&f/casino give coin [player] [amount] &7- Give doubloons"
                    + "\n&f/casino remove &7- Remove the targeted machine"
                    + "\n&f/casino boatman name <name> &7- Rename the targeted destination"
                    + "\n&f/casino derby start &7- Start the scheduled Derby immediately"
                    + "\n&f/casino city &7- Administer protected chunk-based cities"
                    + "\n&f/casino zone &7- Administer broad protection zones"
                    + "\n&f/casino atlas &7- Receive a live map of the cities"
                    + "\n&f/casino npc &7- Administer managed townsfolk"
                    + "\n&f/casino open [lucky-bones|skulljack|dread-admiral|roulette|blackjack|war|coin-toss|exchange|derby] &7- Open remotely for testing"));
        }
        return true;
    }

    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission("casino.admin")) { denied(sender); return; }
        if (args.length < 2 || (SlotMachineTier.parse(args[1]).isEmpty() && !args[1].equalsIgnoreCase("roulette")
                && !args[1].equalsIgnoreCase("blackjack")
                && !isWar(args[1])
                && !isCoinToss(args[1])
                && !isBoatman(args[1])
                && !isExchange(args[1])
                && !isDerby(args[1])
                && !args[1].equalsIgnoreCase("coin"))) {
            sender.sendMessage(CasinoPlugin.color("&cUse /casino give <lucky-bones|skulljack|dread-admiral|roulette|blackjack|war|coin-toss|boatman|exchange|derby|coin> [player] [amount]")); return;
        }
        Player target = args.length > 2 ? plugin.getServer().getPlayer(args[2]) : sender instanceof Player player ? player : null;
        if (target == null) { sender.sendMessage(CasinoPlugin.color("&cChoose an online player.")); return; }
        var slotTier = SlotMachineTier.parse(args[1]);
        if (slotTier.isPresent()) {
            SlotMachineTier tier = slotTier.orElseThrow();
            giveItem(target, items.machine(tier));
            sender.sendMessage(CasinoPlugin.color("&aGave " + tier.displayName() + " to " + target.getName() + "."));
            return;
        }
        if (args[1].equalsIgnoreCase("roulette")) {
            giveItem(target, items.roulette());
            sender.sendMessage(CasinoPlugin.color("&aGave an Emerald Fortune Roulette table to " + target.getName() + "."));
            return;
        }
        if (args[1].equalsIgnoreCase("blackjack")) {
            giveItem(target, items.blackjack());
            sender.sendMessage(CasinoPlugin.color("&aGave a Blackwake Blackjack table to " + target.getName() + "."));
            return;
        }
        if (isWar(args[1])) {
            giveItem(target, items.warTable());
            sender.sendMessage(CasinoPlugin.color("&aGave a Blackwake Casino War table to " + target.getName() + "."));
            return;
        }
        if (isCoinToss(args[1])) {
            giveItem(target, items.coinTossMachine());
            sender.sendMessage(CasinoPlugin.color("&aGave a Blackwake Corsair Coin Toss to " + target.getName() + "."));
            return;
        }
        if (isBoatman(args[1])) {
            giveItem(target, items.boatman());
            sender.sendMessage(CasinoPlugin.color("&aGave a Blackwake Boatman to " + target.getName() + "."));
            return;
        }
        if (isDerby(args[1])) {
            giveItem(target, items.derby());
            sender.sendMessage(CasinoPlugin.color("&aGave a Blackwake Wall Derby controller to " + target.getName() + "."));
            return;
        }
        if (isExchange(args[1])) {
            giveItem(target, items.exchangeClerk());
            sender.sendMessage(CasinoPlugin.color("&aGave a Blackwake Exchange Clerk to " + target.getName() + "."));
            return;
        }
        int amount = 1;
        if (args.length > 3) {
            try { amount = Math.max(1, Math.min(100000, Integer.parseInt(args[3]))); }
            catch (NumberFormatException exception) { sender.sendMessage(CasinoPlugin.color("&cAmount must be a whole number.")); return; }
        }
        int remaining = amount;
        while (remaining > 0) { int stack = Math.min(64, remaining); giveItem(target, items.coin(stack)); remaining -= stack; }
        sender.sendMessage(CasinoPlugin.color("&aGave " + amount + " doubloons to " + target.getName() + "."));
    }

    private static void giveItem(Player player, ItemStack item) {
        player.getInventory().addItem(item).values().forEach(leftover ->
                player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> values = new ArrayList<>(List.of("help", "atlas"));
            if (sender.hasPermission("casino.admin")) values.addAll(List.of("give", "remove", "open", "derby", "boatman"));
            if (sender.hasPermission("casino.city.admin")) values.add("city");
            if (sender.hasPermission("casino.zone.admin")) values.add("zone");
            if (sender.hasPermission("casino.npc.admin")) values.add("npc");
            return matching(values, args[0]);
        }
        if (args[0].equalsIgnoreCase("city")) return cityAdmin.tabComplete(sender, args);
        if (args[0].equalsIgnoreCase("zone") || args[0].equalsIgnoreCase("protection")) return zoneAdmin.tabComplete(sender, args);
        if (args[0].equalsIgnoreCase("atlas")) return atlas.tabComplete(sender, args);
        if (args[0].equalsIgnoreCase("npc")) return npcAdmin.tabComplete(sender, args);
        if (args.length == 2 && args[0].equalsIgnoreCase("give"))
            return matching(List.of("lucky-bones", "skulljack", "dread-admiral", "roulette", "blackjack", "war", "coin-toss", "boatman", "exchange", "derby", "coin"), args[1]);
        if (args.length == 2 && args[0].equalsIgnoreCase("open"))
            return matching(List.of("lucky-bones", "skulljack", "dread-admiral", "roulette", "blackjack", "war", "coin-toss", "exchange", "derby"), args[1]);
        if (args.length == 2 && args[0].equalsIgnoreCase("derby"))
            return matching(List.of("start", "status"), args[1]);
        if (args.length == 2 && args[0].equalsIgnoreCase("boatman")) return matching(List.of("name"),args[1]);
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) return matching(
                plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList(), args[2]);
        return List.of();
    }

    private static List<String> matching(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(java.util.Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(java.util.Locale.ROOT).startsWith(lower)).toList();
    }
    private static boolean isWar(String value) {
        return value.equalsIgnoreCase("war") || value.equalsIgnoreCase("casino-war")
                || value.equalsIgnoreCase("casinowar");
    }
    private static boolean isDerby(String value) {
        return value.equalsIgnoreCase("derby") || value.equalsIgnoreCase("wall-derby")
                || value.equalsIgnoreCase("wallderby");
    }
    private static boolean isCoinToss(String value) {
        return value.equalsIgnoreCase("coin-toss") || value.equalsIgnoreCase("cointoss")
                || value.equalsIgnoreCase("coinflip") || value.equalsIgnoreCase("coin-flip");
    }
    private static boolean isBoatman(String value) {
        return value.equalsIgnoreCase("boatman")||value.equalsIgnoreCase("boat")
                ||value.equalsIgnoreCase("ferryman");
    }
    private static boolean isExchange(String value) {
        return value.equalsIgnoreCase("exchange") || value.equalsIgnoreCase("clerk")
                || value.equalsIgnoreCase("exchange-clerk");
    }
    private static boolean denied(CommandSender sender) { sender.sendMessage(CasinoPlugin.color("&cYou do not have permission.")); return true; }
    private static boolean playerOnly(CommandSender sender) { sender.sendMessage(CasinoPlugin.color("&cThis command requires an in-game player.")); return true; }
}
