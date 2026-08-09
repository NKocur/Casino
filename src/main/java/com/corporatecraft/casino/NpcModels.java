package com.corporatecraft.casino;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;

enum NpcMovement {
    STATIONARY, WANDER;
    static NpcMovement parse(String value) {
        if (value == null || value.isBlank()) return STATIONARY;
        try { return valueOf(value.toUpperCase(Locale.ROOT).replace('-', '_')); }
        catch (IllegalArgumentException exception) { return STATIONARY; }
    }
    NpcMovement next() { return this == STATIONARY ? WANDER : STATIONARY; }
}

record NpcSkin(String id, String playerName, String textureValue, String textureSignature) { }

record NpcArchetype(String id, String displayName, String skinId, NpcMovement movement,
                    int wanderRadius, double speed, double lookDistance, String behavior,
                    List<String> greetings, List<String> interactions, List<String> idlePhrases) {
    NpcArchetype {
        greetings = List.copyOf(greetings); interactions = List.copyOf(interactions); idlePhrases = List.copyOf(idlePhrases);
    }
}

record NpcDefinition(UUID id, String archetypeId, String displayName, UUID worldId, String worldName,
                     double homeX, double homeY, double homeZ, float homeYaw,
                     int wanderRadius, NpcMovement movement, double speed, double lookDistance,
                     String skinId, String behavior, List<String> greetings,
                     List<String> interactions, List<String> idlePhrases, boolean enabled,
                     UUID mannequinId, UUID carrierId) {
    static final int MAX_WANDER_RADIUS = 128;

    NpcDefinition {
        if (id == null || worldId == null) throw new IllegalArgumentException("NPC and world IDs are required.");
        displayName = clean(displayName, "Townsfolk");
        archetypeId = clean(archetypeId, "custom"); skinId = clean(skinId, "default");
        behavior = clean(behavior, "dialogue"); worldName = clean(worldName, "world");
        wanderRadius = Math.max(0, Math.min(MAX_WANDER_RADIUS, wanderRadius));
        speed = Math.max(0.25, Math.min(2.0, speed)); lookDistance = Math.max(0, Math.min(32, lookDistance));
        greetings = List.copyOf(greetings == null ? List.of() : greetings);
        interactions = List.copyOf(interactions == null ? List.of() : interactions);
        idlePhrases = List.copyOf(idlePhrases == null ? List.of() : idlePhrases);
    }

    static NpcDefinition create(NpcArchetype archetype, Location home) {
        return new NpcDefinition(UUID.randomUUID(), archetype.id(), archetype.displayName(),
                home.getWorld().getUID(), home.getWorld().getName(), home.getX(), home.getY(), home.getZ(), home.getYaw(),
                archetype.wanderRadius(), archetype.movement(), archetype.speed(), archetype.lookDistance(),
                archetype.skinId(), archetype.behavior(), archetype.greetings(), archetype.interactions(),
                archetype.idlePhrases(), true, null, null);
    }

    Location home(World world) { return new Location(world, homeX, homeY, homeZ, homeYaw, 0); }
    NpcDefinition withName(String value) { return copy(value, wanderRadius, movement, speed, skinId, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, enabled, mannequinId, carrierId); }
    NpcDefinition withRadius(int value) { return copy(displayName, value, movement, speed, skinId, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, enabled, mannequinId, carrierId); }
    NpcDefinition withMovement(NpcMovement value) { return copy(displayName, wanderRadius, value, speed, skinId, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, enabled, mannequinId, carrierId); }
    NpcDefinition withSpeed(double value) { return copy(displayName, wanderRadius, movement, value, skinId, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, enabled, mannequinId, carrierId); }
    NpcDefinition withSkin(String value) { return copy(displayName, wanderRadius, movement, speed, value, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, enabled, mannequinId, carrierId); }
    NpcDefinition withPhrases(List<String> greeting, List<String> interaction, List<String> idle) { return copy(displayName, wanderRadius, movement, speed, skinId, greeting, interaction, idle, homeX, homeY, homeZ, homeYaw, enabled, mannequinId, carrierId); }
    NpcDefinition withHome(Location location) { return copy(displayName, wanderRadius, movement, speed, skinId, greetings, interactions, idlePhrases, location.getX(), location.getY(), location.getZ(), location.getYaw(), enabled, mannequinId, carrierId); }
    NpcDefinition withEnabled(boolean value) { return copy(displayName, wanderRadius, movement, speed, skinId, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, value, mannequinId, carrierId); }
    NpcDefinition withEntities(UUID mannequin, UUID carrier) { return copy(displayName, wanderRadius, movement, speed, skinId, greetings, interactions, idlePhrases, homeX, homeY, homeZ, homeYaw, enabled, mannequin, carrier); }

    private NpcDefinition copy(String name, int radius, NpcMovement move, double moveSpeed, String skin,
                               List<String> greeting, List<String> interaction, List<String> idle,
                               double x, double y, double z, float yaw, boolean active, UUID mannequin, UUID carrier) {
        return new NpcDefinition(id, archetypeId, name, worldId, worldName, x, y, z, yaw, radius, move,
                moveSpeed, lookDistance, skin, behavior, greeting, interaction, idle, active, mannequin, carrier);
    }

    private static String clean(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
