package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class ProtectionContextTest {
    private static final UUID WORLD=UUID.fromString("00000000-0000-0000-0000-000000000001");
    @Test void cityInheritsZoneUnlessItExplicitlyOverridesFlag(){
        ProtectionZoneDefinition zone=new ProtectionZoneDefinition("realm","Realm",WORLD,"world",0,0,10,true,Map.of(CityFlag.PVP,false));
        CityDefinition inherited=new CityDefinition("port","Port",WORLD,"world",0,0,1,true,null,Map.of());
        assertFalse(new ProtectionContext(inherited,zone).allows(CityFlag.PVP));
        CityDefinition override=inherited.withFlag(CityFlag.PVP,true);
        assertTrue(new ProtectionContext(override,zone).allows(CityFlag.PVP));
        assertFalse(new ProtectionContext(override.inheritFlag(CityFlag.PVP),zone).allows(CityFlag.PVP));
    }

    @Test void hostileSpawningCanBeDeniedByZoneAndAllowedByCityOverride(){
        ProtectionZoneDefinition zone=new ProtectionZoneDefinition("safe","Safe",WORLD,"world",0,0,10,true,
                Map.of(CityFlag.HOSTILE_MOB_SPAWNING,false));
        CityDefinition city=new CityDefinition("arena","Arena",WORLD,"world",0,0,1,true,null,Map.of());
        assertFalse(new ProtectionContext(city,zone).allows(CityFlag.HOSTILE_MOB_SPAWNING));
        assertTrue(new ProtectionContext(city.withFlag(CityFlag.HOSTILE_MOB_SPAWNING,true),zone)
                .allows(CityFlag.HOSTILE_MOB_SPAWNING));
    }
}
