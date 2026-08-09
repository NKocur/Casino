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

/** Runtime for the pivot-local Blackwake Casino War table and its two authored deal clips. */
final class CasinoWarRig {
    private static final int RIG_VERSION = 1;
    private final CasinoPlugin plugin;
    private final NamespacedKey displayKey;
    private final NamespacedKey boneKey;
    private final NamespacedKey versionKey;
    private final Map<String, BukkitTask> animations = new java.util.HashMap<>();

    CasinoWarRig(CasinoPlugin plugin) {
        this.plugin = plugin;
        displayKey = new NamespacedKey(plugin, "war_display");
        boneKey = new NamespacedKey(plugin, "war_bone");
        versionKey = new NamespacedKey(plugin, "war_rig_version");
    }

    void spawn(Block origin, float yaw) {
        remove(origin);
        for (Bone bone : Bone.values()) {
            ItemDisplay display = origin.getWorld().spawn(boneLocation(origin, bone, yaw), ItemDisplay.class);
            display.setItemStack(bone.tieBreak ? new ItemStack(Material.AIR) : modelItem(bone.model));
            display.setPersistent(true);
            display.setRotation(yaw, 0);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(1);
            display.getPersistentDataContainer().set(displayKey, PersistentDataType.STRING, key(origin));
            display.getPersistentDataContainer().set(boneKey, PersistentDataType.STRING, bone.name());
            display.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
            apply(display);
        }
    }

    void ensure(Block origin, float yaw) {
        Map<Bone, ItemDisplay> found = displays(origin);
        if (found.size() == Bone.values().length && found.values().stream().allMatch(display ->
                Integer.valueOf(RIG_VERSION).equals(display.getPersistentDataContainer()
                        .get(versionKey, PersistentDataType.INTEGER)))) return;
        spawn(origin, yaw);
    }

    void dealOpening(Block origin, float yaw, CasinoWarGame.Round round) {
        ensure(origin, yaw);
        Map<Bone, ItemDisplay> found = displays(origin);
        hide(found.get(Bone.PLAYER_WAR));
        hide(found.get(Bone.DEALER_WAR));
        show(found.get(Bone.PLAYER_OPENING), Bone.PLAYER_OPENING, round.playerOpening());
        show(found.get(Bone.DEALER_OPENING), Bone.DEALER_OPENING, round.dealerOpening());
        animate(origin, yaw, found, 12, Map.of(
                Bone.PLAYER_OPENING, new Motion(0, 5, -3.3f, .8f, 4.1f),
                Bone.DEALER_OPENING, new Motion(5, 10, -18.7f, .8f, 4.1f)));
    }

    void dealWar(Block origin, float yaw, CasinoWarGame.Round round) {
        Map<Bone, ItemDisplay> found = displays(origin);
        show(found.get(Bone.PLAYER_WAR), Bone.PLAYER_WAR, round.playerWar());
        show(found.get(Bone.DEALER_WAR), Bone.DEALER_WAR, round.dealerWar());
        animate(origin, yaw, found, 16, Map.of(
                Bone.PLAYER_WAR, new Motion(0, 7, -6.4f, .8f, 1.9f),
                Bone.DEALER_WAR, new Motion(7, 14, -15.6f, .8f, 1.9f)));
    }

    void remove(Block origin) {
        BukkitTask task = animations.remove(key(origin));
        if (task != null) task.cancel();
        String tableKey = key(origin);
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(1, .75, .5), 3, 2, 3)) {
            if (entity instanceof ItemDisplay && tableKey.equals(entity.getPersistentDataContainer()
                    .get(displayKey, PersistentDataType.STRING))) entity.remove();
        }
    }

    private void animate(Block origin, float yaw, Map<Bone, ItemDisplay> found, int length,
                         Map<Bone, Motion> motions) {
        String tableKey = key(origin);
        BukkitTask previous = animations.remove(tableKey);
        if (previous != null) previous.cancel();
        BukkitTask task = new BukkitRunnable() {
            int tick;
            @Override public void run() {
                for (Map.Entry<Bone, Motion> entry : motions.entrySet()) {
                    ItemDisplay display = found.get(entry.getKey());
                    if (display != null && display.isValid()) {
                        move(display, origin, entry.getKey(), yaw, entry.getValue().position(tick));
                    }
                }
                if (tick++ < length) return;
                for (Bone bone : motions.keySet()) {
                    ItemDisplay display = found.get(bone);
                    if (display != null && display.isValid()) move(display, origin, bone, yaw, new Vector3f());
                }
                animations.remove(tableKey);
                cancel();
            }
        }.runTaskTimer(plugin, 0, 1);
        animations.put(tableKey, task);
    }

    private Map<Bone, ItemDisplay> displays(Block origin) {
        Map<Bone, ItemDisplay> result = new EnumMap<>(Bone.class);
        String tableKey = key(origin);
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(1, .75, .5), 3, 2, 3)) {
            if (!(entity instanceof ItemDisplay display) || !tableKey.equals(display.getPersistentDataContainer()
                    .get(displayKey, PersistentDataType.STRING))) continue;
            String stored = display.getPersistentDataContainer().get(boneKey, PersistentDataType.STRING);
            try { if (stored != null) result.put(Bone.valueOf(stored), display); }
            catch (IllegalArgumentException ignored) { }
        }
        return result;
    }

    private static void show(ItemDisplay display, Bone bone, BlackjackGame.Card card) {
        if (display == null || !display.isValid()) return;
        String cardAsset = BlackjackCardModels.id(card).substring("blocksmith:".length());
        display.setItemStack(modelItem("blocksmith:blackwake_casino_war_table/cards/"
                + bone.assetName + "/" + cardAsset));
    }

    private static void hide(ItemDisplay display) {
        if (display != null && display.isValid()) display.setItemStack(new ItemStack(Material.AIR));
    }

    private static void move(ItemDisplay display, Block origin, Bone bone, float yaw, Vector3f localPosition) {
        Vector3f worldOffset = new Vector3f(localPosition).rotateY((float) Math.toRadians(180 - yaw));
        Location target = boneLocation(origin, bone, yaw).add(worldOffset.x, worldOffset.y, worldOffset.z);
        target.setYaw(yaw);
        target.setPitch(0);
        display.teleport(target);
        apply(display);
    }

    private static Location boneLocation(Block origin, Bone bone, float yaw) {
        Location anchor = origin.getLocation().add(.5, .5, .5);
        Vector3f pivot = bone.relativePivot().rotateY((float) Math.toRadians(180 - yaw));
        return anchor.add(pivot.x, pivot.y, pivot.z);
    }

    private static void apply(ItemDisplay display) {
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(1), new Quaternionf()));
    }

    private static ItemStack modelItem(String model) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model));
        item.setItemMeta(meta);
        return item;
    }

    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private enum Bone {
        TABLE("blocksmith:blackwake_casino_war_table/bone/casino_war_table", 16, 0, 8, false),
        PLAYER_OPENING("blocksmith:blackwake_casino_war_table/bone/player_battle_card", 8.3f, 13.35f, 7.9f, false),
        DEALER_OPENING("blocksmith:blackwake_casino_war_table/bone/dealer_battle_card", 23.7f, 13.35f, 7.9f, false),
        PLAYER_WAR("blocksmith:blackwake_casino_war_table/bone/player_war_card", 11.4f, 13.35f, 10.1f, true),
        DEALER_WAR("blocksmith:blackwake_casino_war_table/bone/dealer_war_card", 20.6f, 13.35f, 10.1f, true);

        private final String model;
        private final String assetName;
        private final float x, y, z;
        private final boolean tieBreak;

        Bone(String model, float x, float y, float z, boolean tieBreak) {
            this.model = model;
            this.assetName = model.substring(model.lastIndexOf('/') + 1);
            this.x = x;
            this.y = y;
            this.z = z;
            this.tieBreak = tieBreak;
        }

        Vector3f relativePivot() { return new Vector3f((x - 8) / 16, (y - 8) / 16, (z - 8) / 16); }
    }

    private record Motion(float start, float end, float x, float y, float z) {
        Vector3f position(float tick) {
            float remaining = tick <= start ? 1 : tick >= end ? 0 : 1 - (tick - start) / (end - start);
            return new Vector3f(x * remaining / 16, y * remaining / 16, z * remaining / 16);
        }
    }
}
