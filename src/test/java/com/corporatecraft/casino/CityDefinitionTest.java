package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class CityDefinitionTest {
    private static final UUID WORLD = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test void radiusThreeProducesSevenBySevenChunkBounds() {
        CityDefinition city = city("varrock", 12, -8, 3);
        assertEquals(7, city.widthChunks());
        assertEquals(9, city.minChunkX()); assertEquals(15, city.maxChunkX());
        assertEquals(-11, city.minChunkZ()); assertEquals(-5, city.maxChunkZ());
        assertEquals(112, city.maxBlockX() - city.minBlockX() + 1);
        assertEquals(112, city.maxBlockZ() - city.minBlockZ() + 1);
    }

    @Test void containmentIncludesEveryEdgeChunk() {
        CityDefinition city = city("falador", 0, 0, 1);
        assertTrue(city.contains(WORLD, -1, -1));
        assertTrue(city.contains(WORLD, 1, 1));
        assertFalse(city.contains(WORLD, 2, 0));
        assertFalse(city.contains(UUID.randomUUID(), 0, 0));
    }

    @Test void touchingChunkClaimsOverlapButAdjacentClaimsDoNot() {
        CityDefinition first = city("first", 0, 0, 1);
        assertTrue(first.overlaps(city("overlap", 2, 0, 1)));
        assertFalse(first.overlaps(city("adjacent", 3, 0, 1)));
    }

    @Test void protectionDefaultsMatchProtectedPublicCity() {
        CityDefinition city = city("lumbridge", 0, 0, 1);
        assertFalse(city.allows(CityFlag.BUILDING));
        assertFalse(city.allows(CityFlag.CONTAINERS));
        assertFalse(city.allows(CityFlag.PVP));
        assertTrue(city.allows(CityFlag.PUBLIC_INTERACTIONS));
    }

    @Test void supportsServerScaleSpawnRegions() {
        CityDefinition city = city("spawn", 0, 0, 512);
        assertEquals(1025, city.widthChunks());
        assertEquals(16400, city.maxBlockX() - city.minBlockX() + 1);
    }

    private static CityDefinition city(String id, int x, int z, int radius) {
        return new CityDefinition(id, id, WORLD, "world", x, z, radius, true, null, Map.of());
    }
}
