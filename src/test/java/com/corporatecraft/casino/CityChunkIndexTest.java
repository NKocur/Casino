package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CityChunkIndexTest {
    @Test void indexesEnabledCitiesAndOmitsDisabledCities() {
        UUID world = UUID.randomUUID();
        CityDefinition enabled = new CityDefinition("enabled", "Enabled", world, "world", 4, 5, 1, true, null, Map.of());
        CityDefinition disabled = new CityDefinition("disabled", "Disabled", world, "world", 20, 20, 1, false, null, Map.of());
        CityChunkIndex index = new CityChunkIndex(); index.rebuild(List.of(enabled, disabled));
        assertEquals(enabled, index.find(world, 3, 4));
        assertEquals(enabled, index.find(world, 5, 6));
        assertNull(index.find(world, 6, 5));
        assertNull(index.find(world, 20, 20));
    }

    @Test void findsChunksInARegionWithoutExpandingEveryClaimedChunk() {
        UUID world = UUID.randomUUID();
        CityDefinition huge = new CityDefinition("spawn", "Spawn", world, "world", 0, 0, 512, true, null, Map.of());
        CityChunkIndex index = new CityChunkIndex(); index.rebuild(List.of(huge));
        assertEquals(huge, index.find(world, -512, 512));
        assertEquals(huge, index.find(world, 512, -512));
        assertNull(index.find(world, 513, 0));
    }
}
