package com.corporatecraft.casino;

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

/** Static full-body clerk display plus a two-block-tall interaction hitbox. */
final class ExchangeClerkRig {
    private static final int RIG_VERSION = 1;
    private final NamespacedKey clerkKey, partKey, versionKey;

    ExchangeClerkRig(CasinoPlugin plugin) {
        clerkKey = new NamespacedKey(plugin, "exchange_clerk_display");
        partKey = new NamespacedKey(plugin, "exchange_clerk_part");
        versionKey = new NamespacedKey(plugin, "exchange_clerk_rig_version");
    }

    void spawn(Block origin, float yaw) {
        remove(origin);
        String clerk = key(origin);
        Location center = origin.getLocation().add(.5, .5, .5);
        ItemDisplay display = origin.getWorld().spawn(center, ItemDisplay.class);
        display.setItemStack(modelItem());
        display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        display.setRotation(yaw, 0);
        configure(display, clerk, "model");

        Interaction interaction = origin.getWorld().spawn(origin.getLocation().add(.5, 0, .5), Interaction.class);
        interaction.setInteractionWidth(.95f);
        interaction.setInteractionHeight(2.0f);
        interaction.setResponsive(true);
        configure(interaction, clerk, "interaction");
    }

    void ensure(Block origin, float yaw) {
        String clerk = key(origin);
        long displays = nearby(origin).stream().filter(entity -> entity instanceof ItemDisplay
                && valid(entity, clerk, "model")).count();
        long interactions = nearby(origin).stream().filter(entity -> entity instanceof Interaction
                && valid(entity, clerk, "interaction")).count();
        if (displays != 1 || interactions != 1) spawn(origin, yaw);
    }

    void remove(Block origin) {
        String clerk = key(origin);
        nearby(origin).stream().filter(entity -> clerk.equals(entity.getPersistentDataContainer()
                .get(clerkKey, PersistentDataType.STRING))).forEach(Entity::remove);
    }

    boolean isClerkEntity(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(clerkKey, PersistentDataType.STRING);
    }

    Block controllerOf(Entity entity) {
        if (!isClerkEntity(entity)) return null;
        String encoded = entity.getPersistentDataContainer().get(clerkKey, PersistentDataType.STRING);
        String[] fields = encoded == null ? new String[0] : encoded.split(":", -1);
        if (fields.length != 4) return null;
        try {
            java.util.UUID world = java.util.UUID.fromString(fields[0]);
            if (!entity.getWorld().getUID().equals(world)) return null;
            return entity.getWorld().getBlockAt(Integer.parseInt(fields[1]),
                    Integer.parseInt(fields[2]), Integer.parseInt(fields[3]));
        } catch (IllegalArgumentException exception) { return null; }
    }

    private void configure(Entity entity, String clerk, String part) {
        entity.setPersistent(true);
        entity.getPersistentDataContainer().set(clerkKey, PersistentDataType.STRING, clerk);
        entity.getPersistentDataContainer().set(partKey, PersistentDataType.STRING, part);
        entity.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, RIG_VERSION);
    }

    private boolean valid(Entity entity, String clerk, String part) {
        return clerk.equals(entity.getPersistentDataContainer().get(clerkKey, PersistentDataType.STRING))
                && part.equals(entity.getPersistentDataContainer().get(partKey, PersistentDataType.STRING))
                && Integer.valueOf(RIG_VERSION).equals(entity.getPersistentDataContainer()
                .get(versionKey, PersistentDataType.INTEGER));
    }

    private java.util.Collection<Entity> nearby(Block origin) {
        return origin.getWorld().getNearbyEntities(origin.getLocation().add(.5, 1, .5), 2, 2, 2);
    }

    private static ItemStack modelItem() {
        ItemStack item = new ItemStack(Material.PAPER); ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_exchange_clerk"));
        item.setItemMeta(meta); return item;
    }

    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }
}
