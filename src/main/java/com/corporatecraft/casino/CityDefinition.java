package com.corporatecraft.casino;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

record CityDefinition(String id, String displayName, UUID worldId, String worldName,
                      int centerChunkX, int centerChunkZ, int chunkRadius,
                      boolean enabled, CitySpawn spawn, Map<CityFlag, Boolean> flags) {
    static final int HARD_MAX_RADIUS = 4096;

    CityDefinition {
        if (id == null || !id.matches("[a-z0-9][a-z0-9_-]{0,31}"))
            throw new IllegalArgumentException("City IDs use 1-32 lowercase letters, numbers, _ or -.");
        if (displayName == null || displayName.isBlank()) throw new IllegalArgumentException("Display name is required.");
        if (worldId == null || worldName == null || worldName.isBlank()) throw new IllegalArgumentException("World is required.");
        if (chunkRadius < 0 || chunkRadius > HARD_MAX_RADIUS)
            throw new IllegalArgumentException("Chunk radius must be between 0 and " + HARD_MAX_RADIUS + ".");
        EnumMap<CityFlag, Boolean> configured = new EnumMap<>(CityFlag.class);
        if (flags != null) configured.putAll(flags);
        flags = Map.copyOf(configured);
    }

    int minChunkX() { return centerChunkX - chunkRadius; }
    int maxChunkX() { return centerChunkX + chunkRadius; }
    int minChunkZ() { return centerChunkZ - chunkRadius; }
    int maxChunkZ() { return centerChunkZ + chunkRadius; }
    int widthChunks() { return chunkRadius * 2 + 1; }
    int minBlockX() { return minChunkX() << 4; }
    int maxBlockX() { return ((maxChunkX() + 1) << 4) - 1; }
    int minBlockZ() { return minChunkZ() << 4; }
    int maxBlockZ() { return ((maxChunkZ() + 1) << 4) - 1; }

    boolean contains(UUID candidateWorld, int chunkX, int chunkZ) {
        return enabled && worldId.equals(candidateWorld)
                && chunkX >= minChunkX() && chunkX <= maxChunkX()
                && chunkZ >= minChunkZ() && chunkZ <= maxChunkZ();
    }

    boolean overlaps(CityDefinition other) {
        return worldId.equals(other.worldId)
                && minChunkX() <= other.maxChunkX() && maxChunkX() >= other.minChunkX()
                && minChunkZ() <= other.maxChunkZ() && maxChunkZ() >= other.minChunkZ();
    }

    boolean allows(CityFlag flag) { return flags.getOrDefault(flag, flag.allowedByDefault()); }
    boolean configures(CityFlag flag) { return flags.containsKey(flag); }

    CityDefinition withDisplayName(String name) {
        return new CityDefinition(id, name, worldId, worldName, centerChunkX, centerChunkZ,
                chunkRadius, enabled, spawn, flags);
    }
    CityDefinition withCenter(int x, int z) {
        return new CityDefinition(id, displayName, worldId, worldName, x, z, chunkRadius, enabled, spawn, flags);
    }
    CityDefinition withRadius(int radius) {
        return new CityDefinition(id, displayName, worldId, worldName, centerChunkX, centerChunkZ,
                radius, enabled, spawn, flags);
    }
    CityDefinition withEnabled(boolean value) {
        return new CityDefinition(id, displayName, worldId, worldName, centerChunkX, centerChunkZ,
                chunkRadius, value, spawn, flags);
    }
    CityDefinition withSpawn(CitySpawn value) {
        return new CityDefinition(id, displayName, worldId, worldName, centerChunkX, centerChunkZ,
                chunkRadius, enabled, value, flags);
    }
    CityDefinition withFlag(CityFlag flag, boolean allowed) {
        EnumMap<CityFlag, Boolean> changed = new EnumMap<>(CityFlag.class);
        changed.putAll(flags); changed.put(flag, allowed);
        return new CityDefinition(id, displayName, worldId, worldName, centerChunkX, centerChunkZ,
                chunkRadius, enabled, spawn, changed);
    }
    CityDefinition inheritFlag(CityFlag flag) {
        EnumMap<CityFlag, Boolean> changed = new EnumMap<>(CityFlag.class);
        changed.putAll(flags); changed.remove(flag);
        return new CityDefinition(id, displayName, worldId, worldName, centerChunkX, centerChunkZ,
                chunkRadius, enabled, spawn, changed);
    }
}

record CitySpawn(double x, double y, double z, float yaw, float pitch) { }
