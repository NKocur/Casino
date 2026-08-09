package com.corporatecraft.casino;

import com.corporatecraft.api.CorporateCraftApi;
import java.io.File;
import java.sql.SQLException;
import java.util.Objects;
import java.util.logging.Level;
import org.bukkit.ChatColor;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class CasinoPlugin extends JavaPlugin {
    private CasinoLedger ledger;
    private DerbyController derby;
    private NpcStore npcStore;
    private NpcEngine npcEngine;

    @Override public void onEnable() {
        saveDefaultConfig();
        // Gold Doubloons are a single casino-wide denomination, including the
        // Exchange Clerk and every game that converts currency value to items.
        getConfig().set("physical-coin-value", SlotGame.DOUBLOON_VALUE.doubleValue());
        getConfig().set("doubloon-exchange-value", SlotGame.DOUBLOON_VALUE.doubleValue());
        saveConfig();
        try {
            CorporateCraftApi api = corporateCraftApi();
            if (!CorporateCraftApi.API_VERSION.equals(api.apiVersion())) {
                throw new IllegalStateException("Unsupported CorporateCraft API " + api.apiVersion());
            }
            VaultEconomyGateway economy = VaultEconomyGateway.discover(getServer());
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) throw new IllegalStateException("Could not create plugin data folder");
            ledger = new CasinoLedger("jdbc:sqlite:" + new File(getDataFolder(), "casino.db").getAbsolutePath());
            npcStore = new NpcStore("jdbc:sqlite:" + new File(getDataFolder(), "npcs.db").getAbsolutePath());
            CasinoItems items = new CasinoItems(this);
            CityRegistry cities = new CityRegistry(this);
            ProtectionZoneRegistry zones = new ProtectionZoneRegistry(this);
            CityPermissionService cityPermissions = new CityPermissionService();
            CityBoundaryListener cityBoundaries = new CityBoundaryListener(cities);
            ProtectionPolicy protectionPolicy = new ProtectionPolicy(cities, zones, cityPermissions);
            CityProtectionListener cityProtection = new CityProtectionListener(protectionPolicy, items);
            CityAtlasService atlas = new CityAtlasService(this, cities, zones);
            NpcPackRegistry npcPacks = new NpcPackRegistry(this);
            npcEngine = new NpcEngine(this, npcStore, npcPacks);
            NpcEditorMenu npcEditor = new NpcEditorMenu(this, npcEngine);
            NpcAdminCommand npcAdmin = new NpcAdminCommand(this, npcEngine, npcEditor);
            PayoutService payouts = new PayoutService(this, ledger, items);
            SlotMachineRig rig = new SlotMachineRig(this);
            CasinoMenu menu = new CasinoMenu(this, ledger, items, economy, payouts, rig);
            SlotMachineListener machines = new SlotMachineListener(this, ledger, items, menu, payouts, rig);
            RouletteRig rouletteRig = new RouletteRig(this);
            RouletteMenu rouletteMenu = new RouletteMenu(this, ledger, economy, payouts, rouletteRig);
            RouletteTableListener rouletteTables = new RouletteTableListener(
                    this, ledger, items, rouletteMenu, rouletteRig);
            BlackjackRig blackjackRig = new BlackjackRig(this);
            BlackjackMenu blackjackMenu = new BlackjackMenu(this, ledger, economy, payouts, blackjackRig);
            BlackjackTableListener blackjackTables = new BlackjackTableListener(
                    this, ledger, items, blackjackMenu, blackjackRig);
            CasinoWarRig warRig = new CasinoWarRig(this);
            CasinoWarMenu warMenu = new CasinoWarMenu(this, ledger, economy, payouts, warRig);
            CasinoWarTableListener warTables = new CasinoWarTableListener(this, ledger, items, warMenu, warRig);
            CoinTossRig coinTossRig = new CoinTossRig(this);
            CoinTossMenu coinTossMenu = new CoinTossMenu(this, ledger, economy, payouts, coinTossRig);
            CoinTossMachineListener coinTossMachines = new CoinTossMachineListener(
                    this, ledger, items, coinTossMenu, coinTossRig);
            ExchangeMenu exchangeMenu = new ExchangeMenu(this, items, economy);
            ExchangeClerkRig exchangeRig = new ExchangeClerkRig(this);
            ExchangeClerkListener exchangeClerks = new ExchangeClerkListener(
                    this, ledger, items, exchangeMenu, exchangeRig);
            BoatmanRig boatmanRig = new BoatmanRig(this);
            BoatmanMenu boatmanMenu = new BoatmanMenu(this, ledger, economy);
            BoatmanListener boatmen = new BoatmanListener(this, ledger, items, boatmanMenu, boatmanRig);
            DerbyRig derbyRig = new DerbyRig(this);
            derby = new DerbyController(this, ledger, economy, payouts, derbyRig);
            DerbyMenu derbyMenu = new DerbyMenu(this, derby, economy);
            DerbyVenueListener derbyVenues = new DerbyVenueListener(this, ledger, items, derbyMenu, derbyRig);
            getServer().getPluginManager().registerEvents(menu, this);
            getServer().getPluginManager().registerEvents(payouts, this);
            getServer().getPluginManager().registerEvents(machines, this);
            getServer().getPluginManager().registerEvents(rouletteMenu, this);
            getServer().getPluginManager().registerEvents(rouletteTables, this);
            getServer().getPluginManager().registerEvents(blackjackMenu, this);
            getServer().getPluginManager().registerEvents(blackjackTables, this);
            getServer().getPluginManager().registerEvents(warMenu, this);
            getServer().getPluginManager().registerEvents(warTables, this);
            getServer().getPluginManager().registerEvents(coinTossMenu, this);
            getServer().getPluginManager().registerEvents(coinTossMachines, this);
            getServer().getPluginManager().registerEvents(exchangeMenu, this);
            getServer().getPluginManager().registerEvents(exchangeClerks, this);
            getServer().getPluginManager().registerEvents(boatmanMenu, this);
            getServer().getPluginManager().registerEvents(boatmen, this);
            getServer().getPluginManager().registerEvents(derbyMenu, this);
            getServer().getPluginManager().registerEvents(derbyVenues, this);
            getServer().getPluginManager().registerEvents(cityProtection, this);
            getServer().getPluginManager().registerEvents(cityBoundaries, this);
            getServer().getPluginManager().registerEvents(atlas, this);
            getServer().getPluginManager().registerEvents(npcEngine, this);
            getServer().getPluginManager().registerEvents(npcEditor, this);
            CityAdminCommand cityAdmin = new CityAdminCommand(this, cities, cityBoundaries);
            ProtectionZoneAdminCommand zoneAdmin = new ProtectionZoneAdminCommand(this, zones);
            CasinoCommand executor = new CasinoCommand(this, items, menu, machines, rouletteMenu, rouletteTables,
                    blackjackMenu, blackjackTables, warMenu, warTables, coinTossMenu, coinTossMachines,
                    exchangeMenu, exchangeClerks, boatmanMenu, boatmen,
                    derby, derbyMenu, derbyVenues, cityAdmin, zoneAdmin, atlas, npcAdmin);
            PluginCommand command = Objects.requireNonNull(getCommand("casino"), "plugin.yml must define /casino");
            command.setExecutor(executor); command.setTabCompleter(executor);
            exchangeClerks.restore(); boatmen.restore(); atlas.restoreLoadedFrames(); npcEngine.start(); derby.start();
            getLogger().info("Lucky Bones, Skulljack, Dread Admiral, Roulette, Blackjack, Casino War, Corsair Coin Toss, Blackwake Exchange, Boatman travel, Wall Derby, protected cities and zones, the World Atlas, and managed NPCs enabled with CorporateCraft API "
                    + api.apiVersion() + ".");
        } catch (ReflectiveOperationException | SQLException | RuntimeException exception) {
            getLogger().log(Level.SEVERE, "Blackwake Casino requires CorporateCraft, Vault, and an economy provider: "
                    + exception.getMessage(), exception);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override public void onDisable() {
        if (derby != null) { derby.shutdown(); derby = null; }
        if (npcEngine != null) { npcEngine.shutdown(); npcEngine = null; }
        if (npcStore != null) { try { npcStore.close(); } catch (SQLException exception) { getLogger().log(Level.WARNING, "Could not close NPC database.", exception); } npcStore = null; }
        if (ledger == null) return;
        try { ledger.close(); } catch (SQLException exception) { getLogger().log(Level.WARNING, "Could not close casino database.", exception); }
        ledger = null;
    }

    void report(Player player, String message, Exception exception) {
        player.sendMessage(color("&c" + message));
        getLogger().log(Level.SEVERE, message + " Player=" + player.getUniqueId(), exception);
    }

    static String color(String text) { return ChatColor.translateAlternateColorCodes('&', text); }

    private CorporateCraftApi corporateCraftApi() {
        RegisteredServiceProvider<CorporateCraftApi> registration = getServer().getServicesManager().getRegistration(CorporateCraftApi.class);
        if (registration == null || registration.getProvider() == null) throw new IllegalStateException("CorporateCraft API is unavailable");
        return registration.getProvider();
    }
}
