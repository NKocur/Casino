package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class ProtectionZoneDefinitionTest {
    private static final UUID WORLD=UUID.fromString("00000000-0000-0000-0000-000000000001");
    @Test void largeZoneContainsCitiesWithoutConflictingWithTheirBounds(){
        ProtectionZoneDefinition zone=new ProtectionZoneDefinition("island","Island",WORLD,"world",0,0,20,true,Map.of());
        assertTrue(zone.contains(WORLD,-20,20));assertFalse(zone.contains(WORLD,21,0));assertEquals(41,zone.widthChunks());
    }
    @Test void zoneDefaultsProvideProtectedBaseline(){
        ProtectionZoneDefinition zone=new ProtectionZoneDefinition("spawn","Spawn",WORLD,"world",0,0,1,true,Map.of());
        assertFalse(zone.allows(CityFlag.BUILDING));assertFalse(zone.allows(CityFlag.PVP));assertTrue(zone.allows(CityFlag.PUBLIC_INTERACTIONS));
    }
}
