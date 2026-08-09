package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NpcStoreTest {
    @Test
    void roundTripsDefinitionAndPhraseLists() throws Exception {
        UUID world = UUID.randomUUID();
        UUID body = UUID.randomUUID();
        UUID carrier = UUID.randomUUID();
        NpcDefinition original = new NpcDefinition(
                UUID.randomUUID(), "example:townsfolk", "Dockhand", world, "world",
                12.5, 64, -7.5, 90, 9, NpcMovement.WANDER, 0.9, 8,
                "example:weathered", "dialogue",
                List.of("Ahoy, {player}!"), List.of("Need directions?"), List.of("Fine weather."),
                true, body, carrier);

        try (NpcStore store = new NpcStore("jdbc:sqlite::memory:")) {
            store.save(original);
            NpcDefinition loaded = store.all().getFirst();
            assertEquals(original, loaded);

            NpcDefinition changed = loaded.withName("Harbormaster").withRadius(300);
            store.save(changed);
            loaded = store.all().getFirst();
            assertEquals("Harbormaster", loaded.displayName());
            assertEquals(NpcDefinition.MAX_WANDER_RADIUS, loaded.wanderRadius());

            store.delete(original.id());
            assertTrue(store.all().isEmpty());
        }
    }
}
