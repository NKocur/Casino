package com.corporatecraft.casino;

import java.util.Collection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class CityChunkIndex {
    private final Map<UUID, List<CityDefinition>> worlds = new HashMap<>();

    void rebuild(Collection<CityDefinition> cities) {
        worlds.clear();
        for (CityDefinition city : cities) {
            if (!city.enabled()) continue;
            worlds.computeIfAbsent(city.worldId(), ignored -> new ArrayList<>()).add(city);
        }
    }

    CityDefinition find(UUID worldId, int chunkX, int chunkZ) {
        for (CityDefinition city : worlds.getOrDefault(worldId, List.of()))
            if (city.contains(worldId, chunkX, chunkZ)) return city;
        return null;
    }
}
