package com.corporatecraft.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

final class CityAdminCommand {
    private static final long CONFIRM_MILLIS = 60_000L;
    private final CasinoPlugin plugin;
    private final CityRegistry cities;
    private final CityBoundaryListener boundaries;
    private final int maxRadius;
    private final Map<UUID, PendingChange> pending = new HashMap<>();

    CityAdminCommand(CasinoPlugin plugin, CityRegistry cities, CityBoundaryListener boundaries) {
        this.plugin = plugin; this.cities = cities; this.boundaries = boundaries;
        this.maxRadius = Math.max(1, Math.min(CityDefinition.HARD_MAX_RADIUS,
                plugin.getConfig().getInt("city-max-chunk-radius", 512)));
    }

    boolean handle(CommandSender sender, String[] args) {
        if (!sender.hasPermission("casino.city.admin")) return denied(sender);
        String action = args.length < 2 ? "help" : args[1].toLowerCase(Locale.ROOT);
        try {
            switch (action) {
                case "create" -> create(sender, args);
                case "confirm" -> confirm(sender);
                case "list" -> list(sender);
                case "inspect" -> inspect(sender, args);
                case "here" -> here(sender);
                case "preview" -> preview(sender, args);
                case "resize" -> resize(sender, args);
                case "recenter" -> recenter(sender, args);
                case "setname" -> setName(sender, args);
                case "setspawn" -> setSpawn(sender, args);
                case "teleport", "tp" -> teleport(sender, args);
                case "enable" -> enable(sender, args, true);
                case "disable" -> enable(sender, args, false);
                case "delete" -> delete(sender, args);
                case "flag" -> flag(sender, args);
                case "reload" -> { cities.load(); sender.sendMessage(color("&aCities reloaded from cities.yml.")); }
                default -> help(sender);
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            sender.sendMessage(color("&c" + exception.getMessage()));
        }
        return true;
    }

    List<String> tabComplete(CommandSender sender, String[] args) {
        if (!sender.hasPermission("casino.city.admin")) return List.of();
        if (args.length == 2) return matching(List.of("create", "confirm", "list", "inspect", "here", "preview",
                "resize", "recenter", "setname", "setspawn", "teleport", "enable", "disable", "delete", "flag", "reload"), args[1]);
        if (args.length == 3 && !args[1].equalsIgnoreCase("create"))
            return matching(cities.all().stream().map(CityDefinition::id).toList(), args[2]);
        if (args.length == 4 && args[1].equalsIgnoreCase("flag"))
            return matching(Arrays.stream(CityFlag.values()).map(CityFlag::key).toList(), args[3]);
        if (args.length == 5 && args[1].equalsIgnoreCase("flag")) return matching(List.of("allow", "deny", "inherit"), args[4]);
        return List.of();
    }

    private void create(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 4) throw new IllegalArgumentException("Use /casino city create <id> <chunk-radius>.");
        String id = validId(args[2]);
        if (cities.get(id) != null) throw new IllegalArgumentException("A city named " + id + " already exists.");
        int radius = radius(args[3]);
        CityDefinition candidate = new CityDefinition(id, CityRegistry.pretty(id), player.getWorld().getUID(),
                player.getWorld().getName(), player.getChunk().getX(), player.getChunk().getZ(), radius,
                true, null, Map.of());
        stage(player, candidate, false, "Create " + candidate.displayName());
    }

    private void resize(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 4) throw new IllegalArgumentException("Use /casino city resize <id> <chunk-radius>.");
        CityDefinition city = required(args[2]);
        stage(player, city.withRadius(radius(args[3])), false, "Resize " + city.displayName());
    }

    private void recenter(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city recenter <id>.");
        CityDefinition city = required(args[2]);
        if (!city.worldId().equals(player.getWorld().getUID()))
            throw new IllegalArgumentException("Stand in " + city.worldName() + " to recenter this city.");
        stage(player, city.withCenter(player.getChunk().getX(), player.getChunk().getZ()), false,
                "Recenter " + city.displayName());
    }

    private void delete(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city delete <id>.");
        CityDefinition city = required(args[2]);
        pending.put(player.getUniqueId(), new PendingChange(city, true, System.currentTimeMillis() + CONFIRM_MILLIS));
        player.sendMessage(color("&cDelete " + city.displayName() + "? &f/casino city confirm &7within 60 seconds."));
    }

    private void stage(Player player, CityDefinition candidate, boolean deletion, String description) {
        CityDefinition collision = cities.overlap(candidate, candidate.id());
        if (collision != null) throw new IllegalArgumentException("That boundary overlaps " + collision.displayName() + ".");
        pending.put(player.getUniqueId(), new PendingChange(candidate, deletion, System.currentTimeMillis() + CONFIRM_MILLIS));
        showPreview(player, candidate);
        player.sendMessage(color("&e" + description + " as a &f" + candidate.widthChunks() + "x" + candidate.widthChunks()
                + " chunk &eregion (&f" + (candidate.widthChunks() * 16) + "x" + (candidate.widthChunks() * 16)
                + " blocks&e). Use &f/casino city confirm &ewithin 60 seconds."));
    }

    private void confirm(CommandSender sender) {
        Player player = player(sender);
        PendingChange change = pending.remove(player.getUniqueId());
        if (change == null || change.expiresAt() < System.currentTimeMillis())
            throw new IllegalArgumentException("You do not have a pending city change.");
        if (change.deletion()) {
            if (cities.remove(change.city().id()) == null) throw new IllegalArgumentException("That city no longer exists.");
            player.sendMessage(color("&aDeleted " + change.city().displayName() + "."));
        } else {
            cities.put(change.city());
            player.sendMessage(color("&aSaved " + change.city().displayName() + "."));
        }
        for (Player online : plugin.getServer().getOnlinePlayers()) boundaries.refresh(online);
    }

    private void setName(CommandSender sender, String[] args) {
        if (args.length < 4) throw new IllegalArgumentException("Use /casino city setname <id> <display name>.");
        CityDefinition city = required(args[2]);
        String name = String.join(" ", Arrays.copyOfRange(args, 3, args.length)).trim();
        if (name.length() > 48) throw new IllegalArgumentException("Display names may be at most 48 characters.");
        cities.put(city.withDisplayName(name)); sender.sendMessage(color("&aCity renamed to &f" + name + "&a."));
    }

    private void setSpawn(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city setspawn <id>.");
        CityDefinition city = required(args[2]);
        if (!city.worldId().equals(player.getWorld().getUID())
                || player.getChunk().getX() < city.minChunkX() || player.getChunk().getX() > city.maxChunkX()
                || player.getChunk().getZ() < city.minChunkZ() || player.getChunk().getZ() > city.maxChunkZ())
            throw new IllegalArgumentException("The city spawn must be inside its boundary.");
        Location location = player.getLocation();
        cities.put(city.withSpawn(new CitySpawn(location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch())));
        sender.sendMessage(color("&aSpawn set for " + city.displayName() + "."));
    }

    private void teleport(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city teleport <id>.");
        CityDefinition city = required(args[2]);
        Location spawn = cities.spawn(city);
        if (spawn == null) throw new IllegalArgumentException("The world for that city is not loaded.");
        player.teleport(spawn); sender.sendMessage(color("&aTeleported to " + city.displayName() + "."));
    }

    private void enable(CommandSender sender, String[] args, boolean enabled) {
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city " + (enabled ? "enable" : "disable") + " <id>.");
        CityDefinition city = required(args[2]); cities.put(city.withEnabled(enabled));
        sender.sendMessage(color((enabled ? "&aEnabled " : "&eDisabled ") + city.displayName() + "."));
        for (Player online : plugin.getServer().getOnlinePlayers()) boundaries.refresh(online);
    }

    private void flag(CommandSender sender, String[] args) {
        if (args.length != 5) throw new IllegalArgumentException("Use /casino city flag <id> <flag> <allow|deny|inherit>.");
        CityDefinition city = required(args[2]);
        CityFlag flag = CityFlag.parse(args[3]).orElseThrow(() -> new IllegalArgumentException("Unknown city flag."));
        if (args[4].equalsIgnoreCase("inherit")) {
            cities.put(city.inheritFlag(flag));
            sender.sendMessage(color("&a" + city.displayName() + ": &f" + flag.key() + " &7= &eINHERIT"));
            return;
        }
        boolean allow=args[4].equalsIgnoreCase("allow");
        if(!allow&&!args[4].equalsIgnoreCase("deny"))throw new IllegalArgumentException("Flag value must be allow, deny, or inherit.");
        cities.put(city.withFlag(flag,allow));sender.sendMessage(color("&a"+city.displayName()+": &f"+flag.key()+" &7= "+(allow?"&aALLOW":"&cDENY")));
    }

    private void list(CommandSender sender) {
        List<CityDefinition> all = cities.all();
        if (all.isEmpty()) { sender.sendMessage(color("&7No cities are defined.")); return; }
        sender.sendMessage(color("&6Cities (&f" + all.size() + "&6):"));
        for (CityDefinition city : all) sender.sendMessage(color("&f" + city.id() + " &7- " + city.displayName()
                + " &8[" + city.worldName() + " " + city.widthChunks() + "x" + city.widthChunks()
                + (city.enabled() ? ", enabled" : ", disabled") + "]"));
    }

    private void inspect(CommandSender sender, String[] args) {
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city inspect <id>.");
        CityDefinition city = required(args[2]);
        sender.sendMessage(color("&6" + city.displayName() + " &7(&f" + city.id() + "&7)"
                + "\n&7World: &f" + city.worldName() + " &7Center chunk: &f" + city.centerChunkX() + ", " + city.centerChunkZ()
                + "\n&7Radius: &f" + city.chunkRadius() + " &7Size: &f" + city.widthChunks() + "x" + city.widthChunks() + " chunks"
                + "\n&7Blocks: &fX " + city.minBlockX() + ".." + city.maxBlockX() + ", Z " + city.minBlockZ() + ".." + city.maxBlockZ()
                + "\n&7Enabled: " + (city.enabled() ? "&aYes" : "&cNo") + " &7Spawn: " + (city.spawn() == null ? "&cNot set" : "&aSet")));
        for (CityFlag flag : CityFlag.values()) sender.sendMessage(color("&7" + flag.key() + ": "
                + (!city.configures(flag) ? "&eINHERIT" : city.allows(flag) ? "&aALLOW" : "&cDENY")));
    }

    private void here(CommandSender sender) {
        Player player = player(sender); CityDefinition city = cities.at(player.getLocation());
        sender.sendMessage(color(city == null ? "&7You are not inside a city."
                : "&aYou are inside &f" + city.displayName() + " &7(&f" + city.id() + "&7)."));
    }

    private void preview(CommandSender sender, String[] args) {
        Player player = player(sender);
        if (args.length != 3) throw new IllegalArgumentException("Use /casino city preview <id>.");
        CityDefinition city = required(args[2]); showPreview(player, city);
        sender.sendMessage(color("&aShowing the boundary of " + city.displayName() + " for 30 seconds."));
    }

    private void showPreview(Player player, CityDefinition city) {
        World world = plugin.getServer().getWorld(city.worldId());
        if (world == null || world != player.getWorld()) {
            player.sendMessage(color("&eBoundary preview is only visible while standing in " + city.worldName() + ".")); return;
        }
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 180, 30), 1.1f);
        new BukkitRunnable() {
            int seconds;
            @Override public void run() {
                if (!player.isOnline() || player.getWorld() != world || seconds++ >= 30) { cancel(); return; }
                int y = Math.max(world.getMinHeight() + 1, Math.min(world.getMaxHeight() - 3, player.getLocation().getBlockY()));
                int minX = city.minBlockX(), maxX = city.maxBlockX() + 1;
                int minZ = city.minBlockZ(), maxZ = city.maxBlockZ() + 1;
                int step = Math.max(8, (Math.max(maxX - minX, maxZ - minZ) + 31) / 32);
                for (int x = minX; x <= maxX; x += step) { particle(player, x, y, minZ, dust); particle(player, x, y, maxZ, dust); }
                for (int z = minZ; z <= maxZ; z += step) { particle(player, minX, y, z, dust); particle(player, maxX, y, z, dust); }
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    private static void particle(Player player, double x, double y, double z, Particle.DustOptions dust) {
        player.spawnParticle(Particle.DUST, x, y + 0.15, z, 1, 0, 0, 0, 0, dust);
        player.spawnParticle(Particle.DUST, x, y + 2.15, z, 1, 0, 0, 0, 0, dust);
    }

    private CityDefinition required(String id) {
        CityDefinition city = cities.get(id);
        if (city == null) throw new IllegalArgumentException("Unknown city: " + id + ".");
        return city;
    }

    private static String validId(String raw) {
        String id = CityRegistry.normalizeId(raw);
        if (!id.matches("[a-z0-9][a-z0-9_-]{0,31}"))
            throw new IllegalArgumentException("City IDs use 1-32 letters, numbers, _ or -.");
        return id;
    }

    private int radius(String raw) {
        try {
            int radius = Integer.parseInt(raw);
            if (radius < 0 || radius > maxRadius) throw new NumberFormatException();
            return radius;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Chunk radius must be from 0 to " + maxRadius + ".");
        }
    }

    private static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("This city command requires an in-game player.");
    }

    private void help(CommandSender sender) {
        sender.sendMessage(color("&6City administration"
                + "\n&f/casino city create <id> <radius> &7- Preview a chunk-square city"
                + "\n&f/casino city confirm &7- Confirm a pending create, resize, recenter, or delete"
                + "\n&f/casino city list|here|inspect <id>|preview <id>"
                + "\n&f/casino city resize <id> <radius>|recenter <id>"
                + "\n&f/casino city setname <id> <name>|setspawn <id>|teleport <id>"
                + "\n&f/casino city enable <id>|disable <id>|delete <id>"
                + "\n&f/casino city flag <id> <flag> <allow|deny|inherit>"
                + "\n&7Maximum radius: " + maxRadius + " chunks (configured by city-max-chunk-radius)."));
    }

    private static List<String> matching(List<String> values, String prefix) {
        String lower = prefix.toLowerCase(Locale.ROOT);
        return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(lower)).toList();
    }

    private static String color(String message) { return CasinoPlugin.color(message); }
    private static boolean denied(CommandSender sender) { sender.sendMessage(color("&cYou do not have permission.")); return true; }
    private record PendingChange(CityDefinition city, boolean deletion, long expiresAt) { }
}
