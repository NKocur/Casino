package com.corporatecraft.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.MapMeta;
import org.bukkit.map.MapRenderer;
import org.bukkit.map.MapView;
import org.bukkit.persistence.PersistentDataType;

final class CityAtlasService implements Listener {
    private static final int ATLAS_VERSION = 1;
    private final CasinoPlugin plugin;
    private final CityRegistry cities;
    private final ProtectionZoneRegistry zones;
    private final NamespacedKey atlasKey;

    CityAtlasService(CasinoPlugin plugin, CityRegistry cities, ProtectionZoneRegistry zones) {
        this.plugin = plugin; this.cities = cities; this.zones = zones;
        this.atlasKey = new NamespacedKey(plugin, "world_atlas");
    }

    boolean handle(CommandSender sender, String[] args) {
        String action = args.length < 2 ? "get" : args[1].toLowerCase(Locale.ROOT);
        if (action.equals("get")) {
            if (!(sender instanceof Player player)) return playerOnly(sender);
            if (!player.hasPermission("casino.atlas")) return denied(sender);
            give(player); sender.sendMessage(CasinoPlugin.color("&aYou receive a World Atlas.")); return true;
        }
        if (action.equals("give")) {
            if (!sender.hasPermission("casino.city.admin")) return denied(sender);
            Player target = args.length > 2 ? plugin.getServer().getPlayer(args[2])
                    : sender instanceof Player player ? player : null;
            if (target == null) { sender.sendMessage(CasinoPlugin.color("&cChoose an online player.")); return true; }
            give(target); sender.sendMessage(CasinoPlugin.color("&aGave a World Atlas to " + target.getName() + "."));
            return true;
        }
        if (action.equals("refresh")) {
            if (!sender.hasPermission("casino.city.admin")) return denied(sender);
            for (Player player : plugin.getServer().getOnlinePlayers()) restoreInventory(player);
            restoreLoadedFrames();
            sender.sendMessage(CasinoPlugin.color("&aRestored all loaded World Atlas renderers.")); return true;
        }
        sender.sendMessage(CasinoPlugin.color("&f/casino atlas &7- Receive a World Atlas"
                + "\n&f/casino atlas give [player] &7- Give an atlas"
                + "\n&f/casino atlas refresh &7- Restore loaded atlas renderers"));
        return true;
    }

    List<String> tabComplete(CommandSender sender, String[] args) {
        if (args.length == 2) {
            List<String> options = new ArrayList<>(List.of("get"));
            if (sender.hasPermission("casino.city.admin")) options.addAll(List.of("give", "refresh"));
            return matching(options, args[1]);
        }
        if (args.length == 3 && args[1].equalsIgnoreCase("give"))
            return matching(plugin.getServer().getOnlinePlayers().stream().map(Player::getName).toList(), args[2]);
        return List.of();
    }

    void restoreLoadedFrames() {
        for (World world : plugin.getServer().getWorlds())
            for (ItemFrame frame : world.getEntitiesByClass(ItemFrame.class)) restore(frame.getItem());
    }

    private void give(Player player) {
        ItemStack atlas = create(player.getWorld());
        player.getInventory().addItem(atlas).values().forEach(leftover ->
                player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    private ItemStack create(World world) {
        MapView view = plugin.getServer().createMap(world);
        configure(view);
        ItemStack item = new ItemStack(Material.FILLED_MAP);
        MapMeta meta = (MapMeta) item.getItemMeta();
        meta.setDisplayName(CasinoPlugin.color("&6World Atlas"));
        meta.setLore(List.of(CasinoPlugin.color("&7A living chart of protected cities."),
                CasinoPlugin.color("&7Your arrow updates while you view the map.")));
        meta.setColor(Color.fromRGB(111, 70, 35));
        meta.setMapView(view);
        meta.getPersistentDataContainer().set(atlasKey, PersistentDataType.INTEGER, ATLAS_VERSION);
        item.setItemMeta(meta); return item;
    }

    private boolean isAtlas(ItemStack item) {
        if (item == null || item.getType() != Material.FILLED_MAP || !(item.getItemMeta() instanceof MapMeta meta)) return false;
        return meta.getPersistentDataContainer().has(atlasKey, PersistentDataType.INTEGER);
    }

    private void restore(ItemStack item) {
        if (!isAtlas(item)) return;
        MapMeta meta = (MapMeta) item.getItemMeta();
        if (meta.hasMapView() && meta.getMapView() != null) configure(meta.getMapView());
    }

    private void configure(MapView view) {
        if (view.getRenderers().stream().anyMatch(AtlasRenderer.class::isInstance)) return;
        for (MapRenderer renderer : List.copyOf(view.getRenderers())) view.removeRenderer(renderer);
        view.setTrackingPosition(false); view.setUnlimitedTracking(true); view.setLocked(true);
        view.addRenderer(new AtlasRenderer(cities, zones));
    }

    private void restoreInventory(Player player) {
        for (ItemStack item : player.getInventory().getContents()) restore(item);
    }

    @EventHandler public void onJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> restoreInventory(event.getPlayer()));
    }

    @EventHandler public void onHeld(PlayerItemHeldEvent event) {
        restore(event.getPlayer().getInventory().getItem(event.getNewSlot()));
    }

    @EventHandler public void onSwap(PlayerSwapHandItemsEvent event) {
        restore(event.getMainHandItem()); restore(event.getOffHandItem());
    }

    @EventHandler public void onInteract(PlayerInteractEvent event) { restore(event.getItem()); }

    @EventHandler public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) restoreInventory(player);
    }

    @EventHandler public void onInteractFrame(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof ItemFrame frame)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> restore(frame.getItem()));
    }

    @EventHandler public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) if (entity instanceof ItemFrame frame) restore(frame.getItem());
    }

    private static List<String> matching(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }
    private static boolean denied(CommandSender sender) { sender.sendMessage(CasinoPlugin.color("&cYou do not have permission.")); return true; }
    private static boolean playerOnly(CommandSender sender) { sender.sendMessage(CasinoPlugin.color("&cThis command requires an in-game player.")); return true; }
}
