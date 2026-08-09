package com.corporatecraft.casino;

import java.util.Collection;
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

/** Static full-body Boatman display with a two-block interaction hitbox. */
final class BoatmanRig {
    private static final int RIG_VERSION=1;
    private final NamespacedKey boatmanKey,partKey,versionKey;
    BoatmanRig(CasinoPlugin plugin){boatmanKey=new NamespacedKey(plugin,"boatman_display");partKey=new NamespacedKey(plugin,"boatman_part");versionKey=new NamespacedKey(plugin,"boatman_rig_version");}

    void spawn(Block origin,float yaw){remove(origin);String key=key(origin);Location center=origin.getLocation().add(.5,.5,.5);
        ItemDisplay display=origin.getWorld().spawn(center,ItemDisplay.class);display.setItemStack(modelItem());display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);display.setRotation(yaw,0);configure(display,key,"model");
        Interaction interaction=origin.getWorld().spawn(origin.getLocation().add(.5,0,.5),Interaction.class);interaction.setInteractionWidth(.95f);interaction.setInteractionHeight(2f);interaction.setResponsive(true);configure(interaction,key,"interaction");}
    void ensure(Block origin,float yaw){String key=key(origin);long displays=nearby(origin).stream().filter(e->e instanceof ItemDisplay&&valid(e,key,"model")).count();long interactions=nearby(origin).stream().filter(e->e instanceof Interaction&&valid(e,key,"interaction")).count();if(displays!=1||interactions!=1)spawn(origin,yaw);}
    void remove(Block origin){String key=key(origin);nearby(origin).stream().filter(e->key.equals(e.getPersistentDataContainer().get(boatmanKey,PersistentDataType.STRING))).forEach(Entity::remove);}
    boolean isBoatmanEntity(Entity entity){return entity!=null&&entity.getPersistentDataContainer().has(boatmanKey,PersistentDataType.STRING);}
    Block controllerOf(Entity entity){if(!isBoatmanEntity(entity))return null;String encoded=entity.getPersistentDataContainer().get(boatmanKey,PersistentDataType.STRING);String[] f=encoded==null?new String[0]:encoded.split(":",-1);if(f.length!=4)return null;try{java.util.UUID world=java.util.UUID.fromString(f[0]);if(!entity.getWorld().getUID().equals(world))return null;return entity.getWorld().getBlockAt(Integer.parseInt(f[1]),Integer.parseInt(f[2]),Integer.parseInt(f[3]));}catch(IllegalArgumentException e){return null;}}
    private void configure(Entity entity,String key,String part){entity.setPersistent(true);entity.getPersistentDataContainer().set(boatmanKey,PersistentDataType.STRING,key);entity.getPersistentDataContainer().set(partKey,PersistentDataType.STRING,part);entity.getPersistentDataContainer().set(versionKey,PersistentDataType.INTEGER,RIG_VERSION);}
    private boolean valid(Entity entity,String key,String part){return key.equals(entity.getPersistentDataContainer().get(boatmanKey,PersistentDataType.STRING))&&part.equals(entity.getPersistentDataContainer().get(partKey,PersistentDataType.STRING))&&Integer.valueOf(RIG_VERSION).equals(entity.getPersistentDataContainer().get(versionKey,PersistentDataType.INTEGER));}
    private Collection<Entity> nearby(Block origin){return origin.getWorld().getNearbyEntities(origin.getLocation().add(.5,1,.5),2,2,2);}
    private static ItemStack modelItem(){ItemStack item=new ItemStack(Material.PAPER);ItemMeta meta=item.getItemMeta();meta.setItemModel(NamespacedKey.fromString("blocksmith:blackwake_boatman"));item.setItemMeta(meta);return item;}
    private static String key(Block block){return block.getWorld().getUID()+":"+block.getX()+":"+block.getY()+":"+block.getZ();}
}
