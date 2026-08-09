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

/** Display-entity runtime for the pivot-local three-bone Corsair Coin Toss export. */
final class CoinTossRig {
    private static final int RIG_VERSION = 1;
    private static final int CLIP_TICKS = 26;
    private final CasinoPlugin plugin;
    private final NamespacedKey displayKey;
    private final NamespacedKey boneKey;
    private final NamespacedKey versionKey;
    private final Map<String, BukkitTask> animations = new java.util.HashMap<>();

    CoinTossRig(CasinoPlugin plugin) {
        this.plugin = plugin;
        displayKey = new NamespacedKey(plugin, "coin_toss_display");
        boneKey = new NamespacedKey(plugin, "coin_toss_bone");
        versionKey = new NamespacedKey(plugin, "coin_toss_rig_version");
    }

    void spawn(Block origin, float yaw) {
        remove(origin);
        String machineKey = key(origin);
        for (Bone bone : Bone.values()) {
            ItemDisplay display = origin.getWorld().spawn(boneLocation(origin, bone, yaw), ItemDisplay.class);
            display.setItemStack(modelItem(bone.itemModel));
            display.setPersistent(true);
            display.setRotation(yaw, 0);
            display.setInterpolationDuration(1);
            display.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, machineKey);
            display.getPersistentDataContainer().set(boneKey, PersistentDataType.STRING, bone.name());
            display.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
            apply(display, bone, 0, 0);
        }
    }

    void ensure(Block origin, float yaw) {
        Map<Bone, ItemDisplay> displays = displays(origin);
        if (displays.size() == Bone.values().length && displays.values().stream().allMatch(display ->
                Integer.valueOf(RIG_VERSION).equals(display.getPersistentDataContainer()
                        .get(versionKey, PersistentDataType.INTEGER)))) return;
        spawn(origin, yaw);
    }

    void animate(Block origin, float yaw, CoinTossGame.Side result) {
        ensure(origin, yaw);
        String machineKey = key(origin);
        BukkitTask previous = animations.remove(machineKey);
        if (previous != null) previous.cancel();
        Map<Bone, ItemDisplay> displays = displays(origin);
        BukkitTask task = new BukkitRunnable() {
            int tick;
            @Override public void run() {
                float clipTick = Math.min(CLIP_TICKS, tick);
                for (Map.Entry<Bone, ItemDisplay> entry : displays.entrySet()) {
                    if (!entry.getValue().isValid()) continue;
                    apply(entry.getValue(), entry.getKey(), angle(entry.getKey(), clipTick, result),
                            height(entry.getKey(), clipTick));
                }
                if (tick++ < CLIP_TICKS) return;
                animations.remove(machineKey);
                cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
        animations.put(machineKey, task);
    }

    void remove(Block origin) {
        String machineKey = key(origin);
        BukkitTask task = animations.remove(machineKey);
        if (task != null) task.cancel();
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(.5, 1, .5), 2, 2.5, 2)) {
            if (entity instanceof ItemDisplay && machineKey.equals(entity.getPersistentDataContainer()
                    .get(displayKey, PersistentDataType.STRING))) entity.remove();
        }
    }

    private Map<Bone, ItemDisplay> displays(Block origin) {
        String machineKey = key(origin);
        Map<Bone, ItemDisplay> result = new EnumMap<>(Bone.class);
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(.5, 1, .5), 2, 2.5, 2)) {
            if (!(entity instanceof ItemDisplay display) || !machineKey.equals(display.getPersistentDataContainer()
                    .get(displayKey, PersistentDataType.STRING))) continue;
            String encoded = display.getPersistentDataContainer().get(boneKey, PersistentDataType.STRING);
            try { if (encoded != null) result.put(Bone.valueOf(encoded), display); }
            catch (IllegalArgumentException ignored) { }
        }
        return result;
    }

    private static void apply(ItemDisplay display, Bone bone, float rotationDegrees, float heightPixels) {
        Quaternionf rotation = switch (bone) {
            case CABINET -> new Quaternionf();
            case LEVER -> new Quaternionf().rotationXYZ(0, 0, (float) Math.toRadians(rotationDegrees));
            case COIN -> new Quaternionf().rotationXYZ((float) Math.toRadians(rotationDegrees), 0, 0);
        };
        float cabinetCorrection = bone == Bone.CABINET ? 4f / 16f : 0;
        display.setTransformation(new Transformation(new Vector3f(0, cabinetCorrection + heightPixels / 16f, 0), rotation,
                new Vector3f(1, 1, 1), new Quaternionf()));
    }

    private static float angle(Bone bone, float tick, CoinTossGame.Side result) {
        if (bone == Bone.CABINET) return 0;
        if (bone == Bone.LEVER)
            return interpolate(tick, new float[]{0, 3, 7, 26}, new float[]{0, -45, 0, 0});
        return result == CoinTossGame.Side.HEADS
                ? interpolate(tick, new float[]{0, 4, 9, 14, 19, 26}, new float[]{0, 0, 180, 360, 540, 720})
                : interpolate(tick, new float[]{0, 4, 9, 14, 19, 26}, new float[]{0, 0, 180, 360, 630, 900});
    }

    private static float height(Bone bone, float tick) {
        return bone == Bone.COIN
                ? interpolate(tick, new float[]{0, 4, 9, 14, 19, 26}, new float[]{0, 0, 3, 5, 3, 0}) : 0;
    }

    private static float interpolate(float tick, float[] ticks, float[] values) {
        for (int index = 1; index < ticks.length; index++) if (tick <= ticks[index]) {
            float progress = (tick - ticks[index - 1]) / (ticks[index] - ticks[index - 1]);
            return values[index - 1] + (values[index] - values[index - 1]) * progress;
        }
        return values[values.length - 1];
    }

    private static Location boneLocation(Block origin, Bone bone, float yaw) {
        Vector3f rotated = bone.relativePivot().rotateY((float) Math.toRadians(180 - yaw));
        return origin.getLocation().add(.5 + rotated.x, .5 + rotated.y, .5 + rotated.z);
    }

    private static ItemStack modelItem(String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta(); meta.setItemModel(NamespacedKey.fromString(model)); item.setItemMeta(meta);
        return item;
    }

    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private enum Bone {
        CABINET("blocksmith:blackwake_corsair_coin_toss/bone/coin_toss_cabinet", 8, 0, 8),
        COIN("blocksmith:blackwake_corsair_coin_toss/bone/two-sided_toss_coin", 8, 16.6f, 2.85f),
        LEVER("blocksmith:blackwake_corsair_coin_toss/bone/place_bet_lever", 15, 14, 8.3f);
        private final String itemModel; private final float x, y, z;
        Bone(String itemModel, float x, float y, float z) { this.itemModel=itemModel;this.x=x;this.y=y;this.z=z; }
        Vector3f relativePivot() { return new Vector3f((x-8)/16f, (y-8)/16f, (z-8)/16f); }
    }
}
