package com.corporatecraft.casino;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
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

/** Paper display-entity runtime for the five-bone Blocksmith Skulljack rig. */
final class SlotMachineRig {
    private static final float CLIP_LENGTH = 30.0f;
    private static final int RIG_VERSION = 5;
    private final CasinoPlugin plugin;
    private final NamespacedKey displayKey;
    private final NamespacedKey boneKey;
    private final NamespacedKey versionKey;
    private final NamespacedKey tierKey;
    private final Map<String, BukkitTask> animations = new java.util.HashMap<>();

    SlotMachineRig(CasinoPlugin plugin) {
        this.plugin = plugin;
        displayKey = new NamespacedKey(plugin, "machine_display");
        boneKey = new NamespacedKey(plugin, "machine_bone");
        versionKey = new NamespacedKey(plugin, "machine_rig_version");
        tierKey = new NamespacedKey(plugin, "machine_rig_tier");
    }

    void spawn(Block block, float yaw) {
        spawn(block, yaw, SlotMachineTier.SKULLJACK);
    }

    void spawn(Block block, float yaw, SlotMachineTier tier) {
        remove(block);
        String locationKey = key(block);
        for (Bone bone : Bone.values()) {
            // The resource-pack build centers each bone model on its authored
            // pivot. Put the entity origin at that world-space pivot so the
            // renderer and culling bounds agree with the visible geometry.
            ItemDisplay display = block.getWorld().spawn(boneLocation(block, bone, yaw), ItemDisplay.class);
            display.setItemStack(modelItem(tier.boneModel(bone.asset)));
            display.setPersistent(true);
            display.setBillboard(Display.Billboard.FIXED);
            display.setRotation(yaw, 0);
            display.setInterpolationDuration(1);
            display.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, locationKey);
            display.getPersistentDataContainer().set(boneKey, PersistentDataType.STRING, bone.name());
            display.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
            display.getPersistentDataContainer().set(tierKey, PersistentDataType.STRING, tier.name());
            apply(display, bone, 0, tier);
        }
    }

    void ensure(Block block) {
        ensure(block, SlotMachineTier.SKULLJACK, oldYaw(block));
    }

    void ensure(Block block, SlotMachineTier tier, float yaw) {
        Map<Bone, ItemDisplay> displays = displays(block);
        if (displays.size() != Bone.values().length || !displays.values().stream().allMatch(display ->
                Integer.valueOf(RIG_VERSION).equals(display.getPersistentDataContainer()
                        .get(versionKey, PersistentDataType.INTEGER))
                        && matchesTier(display, tier))) {
            spawn(block, yaw, tier);
            return;
        }

        // The ledger yaw is authoritative. Display entities can occasionally
        // reload with a stale rotation or billboard mode, which previously
        // passed the structural check above and left the whole rig reversed.
        // Reconcile both rotation and bone pivot because the pivot locations
        // are also derived from the machine's facing.
        for (Map.Entry<Bone, ItemDisplay> entry : displays.entrySet()) {
            ItemDisplay display = entry.getValue();
            Location expected = boneLocation(block, entry.getKey(), yaw);
            if (!samePosition(display.getLocation(), expected)) display.teleport(expected);
            display.setBillboard(Display.Billboard.FIXED);
            if (!sameYaw(display.getYaw(), yaw) || Math.abs(display.getPitch()) > 0.01f)
                display.setRotation(yaw, 0);
        }
    }

    void animate(Block block, int durationTicks) {
        animate(block, SlotMachineTier.SKULLJACK, oldYaw(block), durationTicks);
    }

    void animate(Block block, SlotMachineTier tier, float yaw, int durationTicks) {
        animate(block, tier, yaw, durationTicks,
                List.of(SlotGame.Symbol.SKULL, SlotGame.Symbol.DOUBLOON, SlotGame.Symbol.PARROT));
    }

    void animate(Block block, SlotMachineTier tier, float yaw, int durationTicks,
                 List<SlotGame.Symbol> finalReels) {
        if (finalReels == null || finalReels.size() != 3) throw new IllegalArgumentException("three final reels required");
        ensure(block, tier, yaw);
        String machineKey = key(block);
        BukkitTask previous = animations.remove(machineKey);
        if (previous != null) previous.cancel();
        Map<Bone, ItemDisplay> displays = displays(block);
        int duration = Math.max(30, durationTicks);
        BukkitTask task = new BukkitRunnable() {
            int elapsed;
            @Override public void run() {
                float clipTick = Math.min(CLIP_LENGTH, (elapsed * CLIP_LENGTH) / duration);
                for (Map.Entry<Bone, ItemDisplay> entry : displays.entrySet()) {
                    if (entry.getValue().isValid()) apply(entry.getValue(), entry.getKey(), angle(entry.getKey(), clipTick), tier);
                }
                if (elapsed++ < duration) return;
                for (Map.Entry<Bone, ItemDisplay> entry : displays.entrySet()) {
                    if (entry.getValue().isValid()) apply(entry.getValue(), entry.getKey(), 0, tier);
                }
                setFinalReels(displays, tier, finalReels);
                animations.remove(machineKey);
                cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
        animations.put(machineKey, task);
    }

    private static void setFinalReels(Map<Bone, ItemDisplay> displays, SlotMachineTier tier,
                                      List<SlotGame.Symbol> finalReels) {
        Bone[] reelBones = {Bone.REEL_1, Bone.REEL_2, Bone.REEL_3};
        for (int index = 0; index < reelBones.length; index++) {
            ItemDisplay display = displays.get(reelBones[index]);
            if (display != null && display.isValid())
                display.setItemStack(modelItem(tier.boneModel(symbolAsset(finalReels.get(index)))));
        }
    }

    private static String symbolAsset(SlotGame.Symbol symbol) {
        return switch (symbol) {
            case SKULL -> "skull_reel";
            case DOUBLOON -> "doubloon_reel";
            case PARROT -> "parrot_reel";
        };
    }

    void remove(Block block) {
        String locationKey = key(block);
        BukkitTask animation = animations.remove(locationKey);
        if (animation != null) animation.cancel();
        for (Entity entity : block.getWorld().getNearbyEntities(block.getLocation().add(0.5, 0.75, 0.5), 2, 2, 2)) {
            if (entity instanceof ItemDisplay
                    && locationKey.equals(entity.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) {
                entity.remove();
            }
        }
    }

    private Map<Bone, ItemDisplay> displays(Block block) {
        String locationKey = key(block);
        Map<Bone, ItemDisplay> result = new EnumMap<>(Bone.class);
        for (Entity entity : block.getWorld().getNearbyEntities(block.getLocation().add(0.5, 0.75, 0.5), 2, 2, 2)) {
            if (!(entity instanceof ItemDisplay display)
                    || !locationKey.equals(display.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) continue;
            String encoded = display.getPersistentDataContainer().get(boneKey, PersistentDataType.STRING);
            if (encoded == null) continue;
            try { result.put(Bone.valueOf(encoded), display); }
            catch (IllegalArgumentException ignored) { }
        }
        return result;
    }

    private float oldYaw(Block block) {
        String locationKey = key(block);
        for (Entity entity : block.getWorld().getNearbyEntities(block.getLocation().add(0.5, 0.75, 0.5), 2, 2, 2)) {
            if (entity instanceof ItemDisplay
                    && locationKey.equals(entity.getPersistentDataContainer().get(displayKey, PersistentDataType.STRING))) {
                return entity.getYaw();
            }
        }
        return 0;
    }

    private boolean matchesTier(ItemDisplay display, SlotMachineTier expected) {
        String stored = display.getPersistentDataContainer().get(tierKey, PersistentDataType.STRING);
        return expected.name().equals(stored) || (stored == null && expected == SlotMachineTier.SKULLJACK);
    }

    private static void apply(ItemDisplay display, Bone bone, float degrees, SlotMachineTier tier) {
        Quaternionf rotation = bone == Bone.LEVER
                ? new Quaternionf().rotationXYZ(0, 0, (float) Math.toRadians(degrees))
                : bone == Bone.CABINET ? new Quaternionf()
                : new Quaternionf().rotationXYZ((float) Math.toRadians(degrees), 0, 0);
        Vector3f translation = tier == SlotMachineTier.DREAD_ADMIRAL && bone == Bone.CABINET
                ? new Vector3f(0, 4.0f / 16.0f, 0)
                : new Vector3f();
        display.setTransformation(new Transformation(
                translation, rotation, new Vector3f(1, 1, 1), new Quaternionf()));
    }

    private static float angle(Bone bone, float tick) {
        return switch (bone) {
            case CABINET -> 0;
            case LEVER -> interpolate(tick, new float[]{0, 4, 9, 30}, new float[]{0, -45, 0, 0});
            case REEL_1 -> interpolate(tick, new float[]{0, 7, 14, 21, 28, 30}, new float[]{0, 90, 180, 270, 360, 360});
            case REEL_2 -> interpolate(tick, new float[]{0, 8, 16, 24, 30}, new float[]{0, 90, 180, 270, 360});
            case REEL_3 -> interpolate(tick, new float[]{0, 10, 20, 25, 30}, new float[]{0, 90, 180, 270, 360});
        };
    }

    private static float interpolate(float tick, float[] ticks, float[] values) {
        for (int index = 1; index < ticks.length; index++) {
            if (tick <= ticks[index]) {
                float progress = (tick - ticks[index - 1]) / (ticks[index] - ticks[index - 1]);
                return values[index - 1] + (values[index] - values[index - 1]) * progress;
            }
        }
        return values[values.length - 1];
    }

    private static ItemStack modelItem(String itemModel) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(itemModel));
        item.setItemMeta(meta);
        return item;
    }

    private static Location boneLocation(Block block, Bone bone, float yaw) {
        Location modelAnchor = block.getLocation().add(0.5, 0.5, 0.5);
        // ItemDisplay yaw uses the entity-facing basis (+Z at yaw 0), while
        // Java model front is -Z. Match the cabinet's rendered parent basis
        // by including that 180-degree conversion for child pivot offsets.
        Vector3f parentRotatedPivot = bone.relativePivot()
                .rotateY((float) Math.toRadians(180.0f - yaw));
        return modelAnchor.add(parentRotatedPivot.x, parentRotatedPivot.y, parentRotatedPivot.z);
    }

    private static boolean samePosition(Location actual, Location expected) {
        return actual.getWorld() == expected.getWorld() && actual.distanceSquared(expected) < 0.000001;
    }

    static boolean sameYaw(float actual, float expected) {
        float difference = (actual - expected) % 360.0f;
        if (difference > 180.0f) difference -= 360.0f;
        if (difference < -180.0f) difference += 360.0f;
        return Math.abs(difference) < 0.01f;
    }

    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private enum Bone {
        CABINET("cabinet", 8, 0, 8),
        REEL_1("skull_reel", 4.9f, 14.1f, 2.1f),
        REEL_2("doubloon_reel", 8, 14.1f, 2.1f),
        REEL_3("parrot_reel", 11.1f, 14.1f, 2.1f),
        LEVER("pull_lever", 15.5f, 12.5f, 8.5f);

        private final String asset;
        private final float pivotX, pivotY, pivotZ;
        Bone(String asset, float pivotX, float pivotY, float pivotZ) {
            this.asset = asset; this.pivotX = pivotX; this.pivotY = pivotY; this.pivotZ = pivotZ;
        }
        Vector3f relativePivot() {
            return new Vector3f((pivotX - 8) / 16.0f, (pivotY - 8) / 16.0f, (pivotZ - 8) / 16.0f);
        }
    }
}
