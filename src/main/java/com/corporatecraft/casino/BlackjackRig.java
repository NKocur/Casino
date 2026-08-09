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

/** Paper runtime for the five pivot-local Blackwake blackjack bones. */
final class BlackjackRig {
    private static final int RIG_VERSION = 5;
    private final CasinoPlugin plugin;
    private final NamespacedKey displayKey, boneKey, versionKey, extraKey;
    private final Map<String, BukkitTask> animations = new java.util.HashMap<>();

    BlackjackRig(CasinoPlugin plugin) {
        this.plugin = plugin;
        displayKey = new NamespacedKey(plugin, "blackjack_display");
        boneKey = new NamespacedKey(plugin, "blackjack_bone");
        versionKey = new NamespacedKey(plugin, "blackjack_rig_version");
        extraKey = new NamespacedKey(plugin, "blackjack_extra_card");
    }

    void spawn(Block origin, float yaw) {
        remove(origin);
        for (Bone bone : Bone.values()) {
            ItemDisplay display = origin.getWorld().spawn(boneLocation(origin, bone, yaw), ItemDisplay.class);
            display.setItemStack(modelItem(bone.model)); display.setPersistent(true); display.setRotation(yaw, 0);
            display.setInterpolationDuration(1); display.setTeleportDuration(1);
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

    void deal(Block origin, float yaw, BlackjackGame.Round round) {
        ensure(origin, yaw);
        clearExtras(origin);
        String key = key(origin); BukkitTask old = animations.remove(key); if (old != null) old.cancel();
        Map<Bone, ItemDisplay> found = displays(origin);
        show(found.get(Bone.PLAYER_ACE), Bone.PLAYER_ACE, round.playerCards().get(0));
        show(found.get(Bone.PLAYER_KING), Bone.PLAYER_KING, round.playerCards().get(1));
        show(found.get(Bone.DEALER_UP), Bone.DEALER_UP, round.dealerCards().get(0));
        showBack(found.get(Bone.DEALER_HOLE));
        BukkitTask task = new BukkitRunnable() {
            int tick;
            @Override public void run() {
                for (Map.Entry<Bone, ItemDisplay> entry : found.entrySet()) {
                    if (entry.getKey()!=Bone.TABLE&&entry.getValue().isValid())
                        move(entry.getValue(),origin,entry.getKey(),yaw,position(entry.getKey(),tick));
                }
                if (tick++ < 20) return;
                for(Map.Entry<Bone,ItemDisplay> entry:found.entrySet())if(entry.getKey()!=Bone.TABLE&&entry.getValue().isValid())
                    move(entry.getValue(),origin,entry.getKey(),yaw,new Vector3f());
                animations.remove(key); cancel();
            }
        }.runTaskTimer(plugin, 0, 1);
        animations.put(key, task);
    }

    void revealHole(Block origin, BlackjackGame.Card card) {
        ItemDisplay display=displays(origin).get(Bone.DEALER_HOLE);
        if(display!=null&&display.isValid())show(display,Bone.DEALER_HOLE,card);
    }

    void addDrawnCards(Block origin,float yaw,BlackjackGame.Round round,int previousPlayerCards,int previousDealerCards){
        for(int index=previousPlayerCards;index<round.playerCards().size();index++)
            spawnExtra(origin,yaw,round.playerCards().get(index),true,index);
        for(int index=previousDealerCards;index<round.dealerCards().size();index++)
            spawnExtra(origin,yaw,round.dealerCards().get(index),false,index);
    }

    void remove(Block origin) {
        String key = key(origin); BukkitTask task = animations.remove(key); if (task != null) task.cancel();
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(1, .75, .5), 3, 2, 3)) {
            if (entity instanceof ItemDisplay && key.equals(entity.getPersistentDataContainer()
                    .get(displayKey, PersistentDataType.STRING))) entity.remove();
        }
    }

    private Map<Bone, ItemDisplay> displays(Block origin) {
        Map<Bone, ItemDisplay> result = new EnumMap<>(Bone.class); String key = key(origin);
        for (Entity entity : origin.getWorld().getNearbyEntities(origin.getLocation().add(1, .75, .5), 3, 2, 3)) {
            if (!(entity instanceof ItemDisplay display) || !key.equals(display.getPersistentDataContainer()
                    .get(displayKey, PersistentDataType.STRING))) continue;
            String bone = display.getPersistentDataContainer().get(boneKey, PersistentDataType.STRING);
            try { if (bone != null) result.put(Bone.valueOf(bone), display); } catch (IllegalArgumentException ignored) { }
        }
        return result;
    }

    private void spawnExtra(Block origin,float yaw,BlackjackGame.Card card,boolean playerCard,int index){
        String boneAsset=playerCard?"player_king":"dealer_hole_card";
        String model="blocksmith:blackwake_blackjack_table/cards/"+boneAsset+"/"
                +BlackjackCardModels.id(card).substring("blocksmith:".length());
        Point target=handPoint(playerCard,index);Point shoe=new Point(5,14.15f,12);
        ItemDisplay display=origin.getWorld().spawn(modelLocation(origin,shoe,yaw),ItemDisplay.class);
        display.setItemStack(modelItem(model));display.setPersistent(true);display.setRotation(yaw,0);
        display.setInterpolationDuration(1);display.setTeleportDuration(1);
        display.getPersistentDataContainer().set(displayKey,PersistentDataType.STRING,key(origin));
        display.getPersistentDataContainer().set(extraKey,PersistentDataType.BYTE,(byte)1);
        new BukkitRunnable(){int tick;
            @Override public void run(){
                if(!display.isValid()){cancel();return;}
                float progress=Math.min(1,tick/4f);Point current=shoe.lerp(target,progress);
                Location location=modelLocation(origin,current,yaw);location.setYaw(yaw);location.setPitch(0);
                display.teleport(location);apply(display);if(tick++>=4)cancel();
            }
        }.runTaskTimer(plugin,0,1);
    }

    private void clearExtras(Block origin){
        String tableKey=key(origin);
        for(Entity entity:origin.getWorld().getNearbyEntities(origin.getLocation().add(1,.75,.5),3,2,3))
            if(entity instanceof ItemDisplay&&tableKey.equals(entity.getPersistentDataContainer()
                    .get(displayKey,PersistentDataType.STRING))&&entity.getPersistentDataContainer()
                    .has(extraKey,PersistentDataType.BYTE))entity.remove();
    }

    private static Point handPoint(boolean playerCard,int index){
        int fan=Math.min(index,7);
        // Each card slab is 0.15 model pixels thick. Lift every additional
        // card by 0.20 pixels so overlapping faces form a real stacked fan
        // instead of occupying nearly the same plane and z-fighting.
        float layer=Math.max(0,index-1)*.20f;
        if(playerCard){
            float x=index==0?9.5f:12.5f+1.5f*Math.min(index-1,6);
            return new Point(x,13.35f+layer,8+.7f*fan);
        }
        float x=index==0?20.5f:22+1.5f*Math.min(index,5);
        return new Point(x,13.35f+layer,9-.7f*fan);
    }

    private static Location modelLocation(Block origin,Point point,float yaw){
        Location anchor=origin.getLocation().add(.5,.5,.5);
        Vector3f offset=new Vector3f((point.x-8)/16,(point.y-8)/16,(point.z-8)/16)
                .rotateY((float)Math.toRadians(180-yaw));
        return anchor.add(offset.x,offset.y,offset.z);
    }

    private static Vector3f position(Bone bone, float tick) {
        return switch (bone) {
            case TABLE -> new Vector3f();
            case PLAYER_ACE -> slide(tick, 0, 4, -4.5f, .8f, 4);
            case DEALER_UP -> slide(tick, 4, 8, -15.5f, .8f, 3);
            case PLAYER_KING -> slide(tick, 8, 12, -7.5f, .8f, 3);
            case DEALER_HOLE -> slide(tick, 12, 16, -18.5f, .8f, 4);
        };
    }

    private static Vector3f slide(float tick, float start, float end, float x, float y, float z) {
        float remaining = tick <= start ? 1 : tick >= end ? 0 : 1 - (tick - start) / (end - start);
        return new Vector3f(x * remaining / 16, y * remaining / 16, z * remaining / 16);
    }

    private static void apply(ItemDisplay display) {
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1), new Quaternionf()));
    }
    private static void move(ItemDisplay display,Block origin,Bone bone,float yaw,Vector3f localPosition){
        // Animation positions are authored in the table parent's model space.
        // Convert them to a world offset with the same 180-yaw basis used for
        // bone pivots, then move the entity origin itself to that world point.
        Vector3f worldOffset=new Vector3f(localPosition).rotateY((float)Math.toRadians(180-yaw));
        Location target=boneLocation(origin,bone,yaw).add(worldOffset.x,worldOffset.y,worldOffset.z);
        target.setYaw(yaw);target.setPitch(0);
        display.teleport(target);
        apply(display);
    }
    private static Location boneLocation(Block origin, Bone bone, float yaw) {
        Location anchor = origin.getLocation().add(.5, .5, .5);
        Vector3f pivot = bone.relativePivot().rotateY((float) Math.toRadians(180 - yaw));
        return anchor.add(pivot.x, pivot.y, pivot.z);
    }
    private static ItemStack modelItem(String model) {
        ItemStack item = new ItemStack(Material.PAPER); ItemMeta meta = item.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model)); item.setItemMeta(meta); return item;
    }
    private static void show(ItemDisplay display,Bone bone,BlackjackGame.Card card){
        if(display!=null&&display.isValid())display.setItemStack(modelItem("blocksmith:blackwake_blackjack_table/cards/"
                +bone.assetName+"/"+BlackjackCardModels.id(card).substring("blocksmith:".length())));
    }
    private static void showBack(ItemDisplay display){
        if(display!=null&&display.isValid())display.setItemStack(modelItem(
                "blocksmith:blackwake_blackjack_table/cards/dealer_hole_card/blackwake_card_back"));
    }
    private static String key(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
    }

    private enum Bone {
        TABLE("blocksmith:blackwake_blackjack_table/bone/blackjack_table", 16, 0, 8),
        PLAYER_ACE("blocksmith:blackwake_blackjack_table/bone/player_ace", 9.5f, 13.35f, 8),
        PLAYER_KING("blocksmith:blackwake_blackjack_table/bone/player_king", 12.5f, 13.35f, 9),
        DEALER_UP("blocksmith:blackwake_blackjack_table/bone/dealer_face-up_card", 20.5f, 13.35f, 9),
        DEALER_HOLE("blocksmith:blackwake_blackjack_table/bone/dealer_hole_card", 23.5f, 13.35f, 8);
        private final String model; private final String assetName; private final float x,y,z;
        Bone(String model, float x, float y, float z) {
            this.model=model;this.assetName=model.substring(model.lastIndexOf('/')+1);this.x=x;this.y=y;this.z=z;
        }
        Vector3f relativePivot() { return new Vector3f((x-8)/16, (y-8)/16, (z-8)/16); }
    }

    private record Point(float x,float y,float z){
        Point lerp(Point other,float progress){return new Point(x+(other.x-x)*progress,y+(other.y-y)*progress,z+(other.z-z)*progress);}
    }
}
