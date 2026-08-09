package com.corporatecraft.casino;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

record ProtectionZoneDefinition(String id, String displayName, UUID worldId, String worldName,
                                int centerChunkX, int centerChunkZ, int chunkRadius,
                                boolean enabled, Map<CityFlag, Boolean> flags) {
    static final int HARD_MAX_RADIUS = 4096;

    ProtectionZoneDefinition {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_-]{0,31}"))
            throw new IllegalArgumentException("Zone IDs use 1-32 lowercase letters, numbers, _ or -.");
        if (displayName == null || displayName.isBlank()) throw new IllegalArgumentException("Display name is required.");
        if (worldId == null || worldName == null || worldName.isBlank()) throw new IllegalArgumentException("World is required.");
        if (chunkRadius < 0 || chunkRadius > HARD_MAX_RADIUS)
            throw new IllegalArgumentException("Chunk radius must be between 0 and " + HARD_MAX_RADIUS + ".");
        EnumMap<CityFlag, Boolean> complete = new EnumMap<>(CityFlag.class);
        for (CityFlag flag : CityFlag.values())
            complete.put(flag, flags != null && flags.containsKey(flag) ? flags.get(flag) : flag.allowedByDefault());
        flags = Map.copyOf(complete);
    }

    int minChunkX(){return centerChunkX-chunkRadius;} int maxChunkX(){return centerChunkX+chunkRadius;}
    int minChunkZ(){return centerChunkZ-chunkRadius;} int maxChunkZ(){return centerChunkZ+chunkRadius;}
    int widthChunks(){return chunkRadius*2+1;} int minBlockX(){return minChunkX()<<4;}
    int maxBlockX(){return ((maxChunkX()+1)<<4)-1;} int minBlockZ(){return minChunkZ()<<4;}
    int maxBlockZ(){return ((maxChunkZ()+1)<<4)-1;}
    boolean contains(UUID world,int x,int z){return enabled&&worldId.equals(world)&&x>=minChunkX()&&x<=maxChunkX()&&z>=minChunkZ()&&z<=maxChunkZ();}
    boolean overlaps(ProtectionZoneDefinition other){return worldId.equals(other.worldId)&&minChunkX()<=other.maxChunkX()&&maxChunkX()>=other.minChunkX()&&minChunkZ()<=other.maxChunkZ()&&maxChunkZ()>=other.minChunkZ();}
    boolean allows(CityFlag flag){return flags.getOrDefault(flag,flag.allowedByDefault());}
    ProtectionZoneDefinition withCenter(int x,int z){return new ProtectionZoneDefinition(id,displayName,worldId,worldName,x,z,chunkRadius,enabled,flags);}
    ProtectionZoneDefinition withRadius(int radius){return new ProtectionZoneDefinition(id,displayName,worldId,worldName,centerChunkX,centerChunkZ,radius,enabled,flags);}
    ProtectionZoneDefinition withEnabled(boolean value){return new ProtectionZoneDefinition(id,displayName,worldId,worldName,centerChunkX,centerChunkZ,chunkRadius,value,flags);}
    ProtectionZoneDefinition withFlag(CityFlag flag,boolean allow){EnumMap<CityFlag,Boolean> changed=new EnumMap<>(CityFlag.class);changed.putAll(flags);changed.put(flag,allow);return new ProtectionZoneDefinition(id,displayName,worldId,worldName,centerChunkX,centerChunkZ,chunkRadius,enabled,changed);}
}
