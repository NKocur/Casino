package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NpcModelsTest {
    @Test
    void parsingAndImmutableUpdatesAreSafe() {
        assertEquals(NpcMovement.STATIONARY, NpcMovement.parse(null));
        assertEquals(NpcMovement.WANDER, NpcMovement.parse("wander"));
        assertEquals(NpcMovement.WANDER, NpcMovement.STATIONARY.next());

        NpcDefinition npc = new NpcDefinition(
                UUID.randomUUID(), "pack:crew", "Crew", UUID.randomUUID(), "world",
                1, 2, 3, 45, 5, NpcMovement.STATIONARY, 1, 10,
                "pack:skin", "dialogue", List.of(), List.of(), List.of(), true, null, null);
        NpcDefinition changed = npc.withMovement(NpcMovement.WANDER).withSpeed(-10).withRadius(-4);

        assertEquals(NpcMovement.STATIONARY, npc.movement());
        assertEquals(NpcMovement.WANDER, changed.movement());
        assertEquals(0.25, changed.speed());
        assertEquals(0, changed.wanderRadius());
    }
}
