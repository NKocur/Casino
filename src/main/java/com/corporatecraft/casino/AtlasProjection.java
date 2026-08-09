package com.corporatecraft.casino;

import java.util.Collection;

/** Converts world block coordinates into the atlas's drawable map rectangle. */
final class AtlasProjection {
    static final int LEFT = 5, RIGHT = 122, TOP = 17, BOTTOM = 115;
    private final double minX, minZ, scale, originX, originY;
    private final double maxX, maxZ;

    private AtlasProjection(double minX, double maxX, double minZ, double maxZ) {
        this.minX = minX; this.maxX = maxX; this.minZ = minZ; this.maxZ = maxZ;
        double width = Math.max(16.0, maxX - minX);
        double depth = Math.max(16.0, maxZ - minZ);
        this.scale = Math.min((RIGHT - LEFT) / width, (BOTTOM - TOP) / depth);
        double renderedWidth = width * scale, renderedDepth = depth * scale;
        this.originX = LEFT + ((RIGHT - LEFT) - renderedWidth) / 2.0;
        this.originY = TOP + ((BOTTOM - TOP) - renderedDepth) / 2.0;
    }

    static AtlasProjection covering(Collection<CityDefinition> cities) {
        return covering(cities, java.util.List.of());
    }

    static AtlasProjection covering(Collection<CityDefinition> cities, Collection<ProtectionZoneDefinition> zones) {
        if (cities.isEmpty() && zones.isEmpty()) return null;
        double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (CityDefinition city : cities) {
            minX = Math.min(minX, city.minBlockX()); minZ = Math.min(minZ, city.minBlockZ());
            maxX = Math.max(maxX, city.maxBlockX() + 1.0); maxZ = Math.max(maxZ, city.maxBlockZ() + 1.0);
        }
        for (ProtectionZoneDefinition zone : zones) {
            minX = Math.min(minX, zone.minBlockX()); minZ = Math.min(minZ, zone.minBlockZ());
            maxX = Math.max(maxX, zone.maxBlockX() + 1.0); maxZ = Math.max(maxZ, zone.maxBlockZ() + 1.0);
        }
        double span = Math.max(maxX - minX, maxZ - minZ);
        double padding = Math.max(32.0, span * 0.06);
        return new AtlasProjection(minX - padding, maxX + padding, minZ - padding, maxZ + padding);
    }

    int pixelX(double worldX) { return (int) Math.round(originX + (worldX - minX) * scale); }
    int pixelY(double worldZ) { return (int) Math.round(originY + (worldZ - minZ) * scale); }
    double worldX(int pixelX) { return minX + (pixelX - originX) / scale; }
    double worldZ(int pixelY) { return minZ + (pixelY - originY) / scale; }
    boolean contains(double worldX, double worldZ) {
        return worldX >= minX && worldX <= maxX && worldZ >= minZ && worldZ <= maxZ;
    }
    int clampedPixelX(double worldX) { return Math.max(LEFT, Math.min(RIGHT, pixelX(worldX))); }
    int clampedPixelY(double worldZ) { return Math.max(TOP, Math.min(BOTTOM, pixelY(worldZ))); }
    static byte cursorCoordinate(int pixel) { return (byte) Math.max(-128, Math.min(127, pixel * 2 - 128)); }
}
