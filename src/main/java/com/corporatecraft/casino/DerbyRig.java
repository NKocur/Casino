package com.corporatecraft.casino;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.random.RandomGenerator;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Display-entity assembler and race animator for the 17x7 wall board. */
final class DerbyRig {
    private static final int RIG_VERSION = 8;
    private static final int EXPECTED_DISPLAYS = 78;
    private static final int EXPECTED_INTERACTIONS = 17;
    private final CasinoPlugin plugin;
    private final NamespacedKey displayKey, partKey, versionKey;
    private final Map<String, BukkitTask> races = new HashMap<>();

    DerbyRig(CasinoPlugin plugin) {
        this.plugin = plugin;
        displayKey = new NamespacedKey(plugin, "derby_display");
        partKey = new NamespacedKey(plugin, "derby_part");
        versionKey = new NamespacedKey(plugin, "derby_rig_version");
    }

    void spawn(Block center, float yaw) {
        remove(center);
        String venue = key(center);
        for (int row = 0; row < 7; row++) {
            String panel = row == 6 ? "wall_derby_marquee_panel"
                    : row == 0 ? "wall_derby_control_panel" : "wall_derby_lane_panel";
            for (int column = 0; column < 8; column++)
                spawnPart(center, yaw, venue, panel, column * 2, row, "panel:" + row + ":" + column);
            spawnPart(center, yaw, venue, "wall_derby_lane_end_panel", 16, row, "end:" + row);
        }
        for (int row = 1; row <= 5; row++) {
            spawnPart(center, yaw, venue, "wall_derby_start_marker", 0, row, "start:" + row);
            spawnPart(center, yaw, venue, "wall_derby_finish_marker", 16, row, "finish:" + row);
        }
        for (int column = 0; column < EXPECTED_INTERACTIONS; column++)
            spawnControlHitbox(center, yaw, venue, column);
        int lane = 0;
        for (DerbyGame.Horse horse : DerbyGame.Horse.values()) {
            int row = 5 - lane++;
            spawnHorse(center, yaw, venue, horse, row);
        }
    }

    void ensure(Block center, float yaw) {
        String venue = key(center);
        long validDisplays = nearby(center).stream().filter(entity -> entity instanceof ItemDisplay display
                && venue.equals(display.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))
                && Integer.valueOf(RIG_VERSION).equals(display.getPersistentDataContainer()
                .get(versionKey, PersistentDataType.INTEGER))).count();
        long validInteractions = nearby(center).stream().filter(entity -> entity instanceof Interaction interaction
                && venue.equals(interaction.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))
                && Integer.valueOf(RIG_VERSION).equals(interaction.getPersistentDataContainer()
                .get(versionKey, PersistentDataType.INTEGER))).count();
        if (validDisplays != EXPECTED_DISPLAYS || validInteractions != EXPECTED_INTERACTIONS) spawn(center, yaw);
    }

    void race(Block center, float yaw, DerbyGame.Horse winner, int durationTicks, RandomGenerator random) {
        ensure(center, yaw);
        String venue = key(center);
        BukkitTask previous = races.remove(venue); if (previous != null) previous.cancel();
        Map<DerbyGame.Horse, Double> finishes = new EnumMap<>(DerbyGame.Horse.class);
        for (DerbyGame.Horse horse : DerbyGame.Horse.values())
            finishes.put(horse, horse == winner ? 14.0 : 11.25 + random.nextDouble() * 2.35);
        int duration = Math.max(100, durationTicks);
        BukkitTask task = new BukkitRunnable() {
            int elapsed;
            @Override public void run() {
                double t = Math.min(1.0, elapsed / (double) duration);
                for (DerbyGame.Horse horse : DerbyGame.Horse.values()) {
                    double finish = finishes.get(horse);
                    double surge = Math.sin((elapsed + horse.ordinal() * 7) * .19) * .12 * (1.0 - t);
                    applyHorse(center, yaw, horse, Math.max(0, finish * smooth(t) + surge), elapsed % 12);
                }
                if (elapsed++ < duration) return;
                races.remove(venue); cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
        races.put(venue, task);
    }

    void reset(Block center, float yaw) {
        BukkitTask task = races.remove(key(center)); if (task != null) task.cancel();
        for (DerbyGame.Horse horse : DerbyGame.Horse.values()) applyHorse(center, yaw, horse, 0, -1);
    }

    void remove(Block center) {
        BukkitTask task = races.remove(key(center)); if (task != null) task.cancel();
        String venue = key(center);
        nearby(center).stream().filter(entity -> venue.equals(entity.getPersistentDataContainer()
                .get(displayKey, PersistentDataType.STRING))).forEach(Entity::remove);
    }

    private void applyHorse(Block center, float yaw, DerbyGame.Horse horse, double progress, int tick) {
        int row = 5 - horse.ordinal();
        for (Entity entity : nearby(center)) {
            if (!(entity instanceof ItemDisplay display)) continue;
            String part = display.getPersistentDataContainer().get(partKey, PersistentDataType.STRING);
            if (!("horse:" + horse.name()).equals(part)) continue;
            display.teleport(boardLocation(center, yaw, 1 + progress, row, 0));
            display.setItemStack(modelItem("blocksmith:" + horse.asset() + "/"
                    + (tick < 0 ? "idle" : String.format(java.util.Locale.ROOT, "frame_%02d", tick % 12))));
        }
    }

    private void spawnPart(Block center, float yaw, String venue, String asset,
                           double x, double y, String part) {
        ItemDisplay display = center.getWorld().spawn(boardLocation(center, yaw, x, y, 0), ItemDisplay.class);
        configure(display, yaw, venue, part, "blocksmith:" + asset);
    }

    private void spawnControlHitbox(Block center, float yaw, String venue, int column) {
        Location location = boardLocation(center, yaw, column, 0, -.15).subtract(0, .5, 0);
        Interaction interaction = center.getWorld().spawn(location, Interaction.class);
        interaction.setInteractionWidth(1.0f);
        interaction.setInteractionHeight(1.0f);
        interaction.setResponsive(true);
        interaction.setPersistent(true);
        interaction.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, venue);
        interaction.getPersistentDataContainer().set(partKey, PersistentDataType.STRING, "control:" + column);
        interaction.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
    }

    Block controllerOf(Entity entity) {
        if (!(entity instanceof Interaction)) return null;
        String part = entity.getPersistentDataContainer().get(partKey, PersistentDataType.STRING);
        String venue = entity.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING);
        if (part == null || !part.startsWith("control:") || venue == null) return null;
        String[] coordinates = venue.split(":", -1);
        if (coordinates.length != 4) return null;
        try {
            java.util.UUID worldId = java.util.UUID.fromString(coordinates[0]);
            if (!entity.getWorld().getUID().equals(worldId)) return null;
            return entity.getWorld().getBlockAt(Integer.parseInt(coordinates[1]),
                    Integer.parseInt(coordinates[2]), Integer.parseInt(coordinates[3]));
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private void spawnHorse(Block center, float yaw, String venue, DerbyGame.Horse horse, int row) {
        ItemDisplay display = center.getWorld().spawn(boardLocation(center, yaw, 1, row, 0), ItemDisplay.class);
        configure(display, yaw, venue, "horse:" + horse.name(),
                "blocksmith:" + horse.asset() + "/idle");
        // The baked contact sheets face +X, while this installed wall basis
        // travels visually right-to-left. Use a proper rotation—not negative
        // scale, which reverses face winding and causes view-dependent culling.
        // No translation is needed in the installed wall-facing basis.
        display.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf().rotationY((float) Math.PI),
                new Vector3f(1, 1, 1), new Quaternionf()));
    }

    private void configure(ItemDisplay display, float yaw, String venue, String part, String model) {
        display.setItemStack(modelItem(model)); display.setPersistent(true); display.setRotation(yaw, 0);
        display.setInterpolationDuration(1); display.setTeleportDuration(1);
        display.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, venue);
        display.getPersistentDataContainer().set(partKey, PersistentDataType.STRING, part);
        display.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
    }

    private static Location boardLocation(Block center, float yaw, double x, double y, double z) {
        Vector3f right = right(yaw);
        Location base = center.getLocation().add(.5, .5, .5)
                .subtract(right.x * 8, 0, right.z * 8);
        Vector3f depth = new Vector3f(0, 0, (float) z).rotateY((float) Math.toRadians(180 - yaw));
        return base.add(right.x * x + depth.x, y, right.z * x + depth.z);
    }

    private java.util.Collection<Entity> nearby(Block center) {
        return center.getWorld().getNearbyEntities(center.getLocation().add(.5, 3.5, .5), 12, 5, 12);
    }

    private static Vector3f right(float yaw) {
        return new Vector3f(1, 0, 0).rotateY((float) Math.toRadians(180 - yaw));
    }
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    private static ItemStack modelItem(String model) {
        ItemStack item = new ItemStack(Material.PAPER); ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model)); item.setItemMeta(meta); return item;
    }
    private static String key(Block block) { return block.getWorld().getUID()+":"+block.getX()+":"+block.getY()+":"+block.getZ(); }

}
