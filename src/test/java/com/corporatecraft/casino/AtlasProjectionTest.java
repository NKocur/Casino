package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class AtlasProjectionTest {
    private static final UUID WORLD = UUID.fromString("00000000-0000-0000-0000-000000000042");

    @Test void fitsAFullCityInsideTheDrawableMap() {
        CityDefinition city = city("spawn", 0, 0, 64);
        AtlasProjection projection = AtlasProjection.covering(List.of(city));
        assertTrue(projection.contains(0, 0));
        assertTrue(projection.pixelX(city.minBlockX()) >= AtlasProjection.LEFT);
        assertTrue(projection.pixelX(city.maxBlockX() + 1.0) <= AtlasProjection.RIGHT);
        assertTrue(projection.pixelY(city.minBlockZ()) >= AtlasProjection.TOP);
        assertTrue(projection.pixelY(city.maxBlockZ() + 1.0) <= AtlasProjection.BOTTOM);
    }

    @Test void overviewIncludesWidelySeparatedCitiesAndClipsOutsidePlayers() {
        CityDefinition west = city("west", -100, 0, 8), east = city("east", 100, 0, 8);
        AtlasProjection projection = AtlasProjection.covering(List.of(west, east));
        assertTrue(projection.contains(west.centerChunkX() * 16.0, 0));
        assertTrue(projection.contains(east.centerChunkX() * 16.0, 0));
        assertFalse(projection.contains(100000, 0));
        assertEquals(AtlasProjection.RIGHT, projection.clampedPixelX(100000));
    }

    @Test void cursorCoordinatesCoverMinecraftMapRange() {
        assertEquals(-128, AtlasProjection.cursorCoordinate(0));
        assertEquals(0, AtlasProjection.cursorCoordinate(64));
        assertEquals(126, AtlasProjection.cursorCoordinate(127));
    }

    @Test void pixelCoordinatesCanBeMappedBackForTerrainSampling() {
        AtlasProjection projection = AtlasProjection.covering(List.of(city("port", 20, -10, 4)));
        double worldX = 328.0, worldZ = -152.0;
        int pixelX = projection.pixelX(worldX), pixelY = projection.pixelY(worldZ);
        assertTrue(Math.abs(projection.worldX(pixelX) - worldX) < 4.0);
        assertTrue(Math.abs(projection.worldZ(pixelY) - worldZ) < 4.0);
    }

    @Test void protectionZoneDefinesAtlasTerrainExtentAroundContainedCities() {
        CityDefinition city = city("port", 0, 0, 2);
        ProtectionZoneDefinition zone = new ProtectionZoneDefinition("island", "Island", WORLD, "world",
                0, 0, 20, true, Map.of());
        AtlasProjection projection = AtlasProjection.covering(List.of(city), List.of(zone));
        assertTrue(projection.contains(zone.minBlockX(), zone.minBlockZ()));
        assertTrue(projection.contains(zone.maxBlockX(), zone.maxBlockZ()));
    }

    private static CityDefinition city(String id, int chunkX, int chunkZ, int radius) {
        return new CityDefinition(id, id, WORLD, "world", chunkX, chunkZ, radius, true, null, Map.of());
    }
}
