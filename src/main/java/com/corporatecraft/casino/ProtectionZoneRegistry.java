package com.corporatecraft.casino;

import java.io.File;
import java.io.IOException;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

final class ProtectionZoneRegistry {
    private final File file;
    private final Map<String,ProtectionZoneDefinition> zones=new LinkedHashMap<>();
    ProtectionZoneRegistry(CasinoPlugin plugin){file=new File(plugin.getDataFolder(),"zones.yml");load();}

    synchronized void load(){
        zones.clear(); YamlConfiguration yaml=new YamlConfiguration();
        try{
            if(file.exists())yaml.load(file); ConfigurationSection root=yaml.getConfigurationSection("zones");
            if(root!=null)for(String raw:root.getKeys(false)){
                ConfigurationSection section=root.getConfigurationSection(raw);if(section==null)continue;
                String id=CityRegistry.normalizeId(raw);EnumMap<CityFlag,Boolean> flags=new EnumMap<>(CityFlag.class);
                for(CityFlag flag:CityFlag.values()){
                    Object value=section.get("flags."+flag.key());
                    flags.put(flag,value instanceof Boolean bool?bool:value instanceof String text?text.equalsIgnoreCase("allow"):flag.allowedByDefault());
                }
                ProtectionZoneDefinition zone=new ProtectionZoneDefinition(id,section.getString("display-name",CityRegistry.pretty(id)),
                        UUID.fromString(section.getString("world-uuid","")),section.getString("world","world"),
                        section.getInt("center-chunk-x"),section.getInt("center-chunk-z"),section.getInt("chunk-radius"),
                        section.getBoolean("enabled",true),flags);
                ProtectionZoneDefinition collision=overlap(zone,id);if(collision!=null)throw new IllegalStateException("Zone "+id+" overlaps "+collision.id());zones.put(id,zone);
            }
            if(!file.exists())save();
        }catch(IOException|InvalidConfigurationException|IllegalArgumentException exception){throw new IllegalStateException("Could not load "+file.getName()+": "+exception.getMessage(),exception);}
    }
    synchronized ProtectionZoneDefinition get(String id){return zones.get(CityRegistry.normalizeId(id));}
    synchronized List<ProtectionZoneDefinition> all(){return zones.values().stream().sorted(Comparator.comparing(ProtectionZoneDefinition::id)).toList();}
    synchronized ProtectionZoneDefinition at(Location location){if(location==null||location.getWorld()==null)return null;UUID world=location.getWorld().getUID();int x=location.getBlockX()>>4,z=location.getBlockZ()>>4;for(ProtectionZoneDefinition zone:zones.values())if(zone.contains(world,x,z))return zone;return null;}
    synchronized ProtectionZoneDefinition overlap(ProtectionZoneDefinition candidate,String excluded){for(ProtectionZoneDefinition zone:zones.values())if(!zone.id().equals(excluded)&&candidate.overlaps(zone))return zone;return null;}
    synchronized void put(ProtectionZoneDefinition zone){ProtectionZoneDefinition collision=overlap(zone,zone.id());if(collision!=null)throw new IllegalArgumentException("That boundary overlaps "+collision.displayName()+".");zones.put(zone.id(),zone);save();}
    synchronized ProtectionZoneDefinition remove(String id){ProtectionZoneDefinition removed=zones.remove(CityRegistry.normalizeId(id));if(removed!=null)save();return removed;}
    private void save(){YamlConfiguration yaml=new YamlConfiguration();yaml.set("schema-version",1);for(ProtectionZoneDefinition zone:zones.values()){
        String path="zones."+zone.id();yaml.set(path+".display-name",zone.displayName());yaml.set(path+".world",zone.worldName());yaml.set(path+".world-uuid",zone.worldId().toString());yaml.set(path+".center-chunk-x",zone.centerChunkX());yaml.set(path+".center-chunk-z",zone.centerChunkZ());yaml.set(path+".chunk-radius",zone.chunkRadius());yaml.set(path+".enabled",zone.enabled());for(CityFlag flag:CityFlag.values())yaml.set(path+".flags."+flag.key(),zone.allows(flag)?"allow":"deny");}
        try{yaml.save(file);}catch(IOException exception){throw new IllegalStateException("Could not save "+file.getName(),exception);}}
}
