package com.corporatecraft.casino;

import java.util.EnumMap;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Paper display-entity runtime for the pivot-local Emerald Fortune rig. */
final class RouletteRig {
    private static final float CLIP_LENGTH = 40.0f;
    private static final int RIG_VERSION = 1;
    private final CasinoPlugin plugin;
    private final NamespacedKey displayKey;
    private final NamespacedKey boneKey;
    private final NamespacedKey versionKey;
    private final Map<String, BukkitTask> animations = new java.util.HashMap<>();

    RouletteRig(CasinoPlugin plugin) {
        this.plugin = plugin;
        displayKey = new NamespacedKey(plugin, "roulette_display");
        boneKey = new NamespacedKey(plugin, "roulette_bone");
        versionKey = new NamespacedKey(plugin, "roulette_rig_version");
    }

    void spawn(Block origin, float yaw) {
        remove(origin);
        String tableKey = key(origin);
        for (Bone bone : Bone.values()) {
            ItemDisplay display = origin.getWorld().spawn(boneLocation(origin, bone, yaw), ItemDisplay.class);
            display.setItemStack(modelItem(bone.itemModel));
            display.setPersistent(true);
            display.setRotation(yaw, 0);
            display.setInterpolationDuration(1);
            display.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, tableKey);
            display.getPersistentDataContainer().set(boneKey, PersistentDataType.STRING, bone.name());
            display.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
            apply(display, 0);
        }
    }

    void ensure(Block origin, float yaw) {
        Map<Bone, ItemDisplay> displays = displays(origin);
        if (displays.size() == Bone.values().length && displays.values().stream().allMatch(display ->
                Integer.valueOf(RIG_VERSION).equals(display.getPersistentDataContainer()
                        .get(versionKey, PersistentDataType.INTEGER)))) return;
        spawn(origin, yaw);
    }

    void animate(Block origin, float yaw, int durationTicks) {
        ensure(origin, yaw);
        String tableKey = key(origin);
        BukkitTask previous = animations.remove(tableKey);
        if (previous != null) previous.cancel();
        Map<Bone, ItemDisplay> displays = displays(origin);
        int duration = Math.max(40, durationTicks);
        BukkitTask task = new BukkitRunnable() {
            int elapsed;
            @Override public void run() {
                float clipTick = elapsed >= duration ? 0 : (elapsed % 40);
                ItemDisplay wheel = displays.get(Bone.WHEEL);
                ItemDisplay ball = displays.get(Bone.BALL);
                if (wheel != null && wheel.isValid()) apply(wheel, clipTick * 9.0f);
                if (ball != null && ball.isValid()) apply(ball, clipTick * -18.0f);
                if (elapsed++ < duration) return;
                displays.values().stream().filter(Entity::isValid).forEach(display -> apply(display, 0));
                animations.remove(tableKey);
                cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
        animations.put(tableKey, task);
    }

    void remove(Block origin) {
        String tableKey = key(origin);
        BukkitTask animation = animations.remove(tableKey);
        if (animation != null) animation.cancel();
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(1, 0.75, 0.5), 3, 2, 3)) {
            if (entity instanceof ItemDisplay
                    && tableKey.equals(entity.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) {
                entity.remove();
            }
        }
    }

    private Map<Bone, ItemDisplay> displays(Block origin) {
        String tableKey = key(origin);
        Map<Bone, ItemDisplay> result = new EnumMap<>(Bone.class);
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(1, 0.75, 0.5), 3, 2, 3)) {
            if (!(entity instanceof ItemDisplay display)
                    || !tableKey.equals(display.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) continue;
            String encoded = display.getPersistentDataContainer().get(boneKey, PersistentDataType.STRING);
            if (encoded == null) continue;
            try { result.put(Bone.valueOf(encoded), display); }
            catch (IllegalArgumentException ignored) { }
        }
        return result;
    }

    private static void apply(ItemDisplay display, float yDegrees) {
        display.setTransformation(new Transformation(new Vector3f(),
                new Quaternionf().rotationY((float) Math.toRadians(yDegrees)),
                new Vector3f(1, 1, 1), new Quaternionf()));
    }

    private static Location boneLocation(Block origin, Bone bone, float yaw) {
        Location modelAnchor = origin.getLocation().add(0.5, 0.5, 0.5);
        Vector3f pivot = bone.relativePivot().rotateY((float) Math.toRadians(180.0f - yaw));
        return modelAnchor.add(pivot.x, pivot.y, pivot.z);
    }

    private static ItemStack modelItem(String itemModel) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(itemModel));
        item.setItemMeta(meta);
        return item;
    }

    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private enum Bone {
        TABLE("blocksmith:emerald_fortune_roulette/bone/roulette_table", 16, 0, 8),
        WHEEL("blocksmith:emerald_fortune_roulette/bone/roulette_wheel", 8, 14.2f, 8),
        BALL("blocksmith:emerald_fortune_roulette/bone/roulette_ball_orbit", 8, 14.2f, 8);

        private final String itemModel;
        private final float x, y, z;
        Bone(String itemModel, float x, float y, float z) {
            this.itemModel = itemModel; this.x = x; this.y = y; this.z = z;
        }
        Vector3f relativePivot() {
            return new Vector3f((x - 8) / 16.0f, (y - 8) / 16.0f, (z - 8) / 16.0f);
        }
    }
}
