package com.corporatecraft.casino;

import java.util.Objects;
import org.bukkit.Location;
import org.bukkit.entity.Player;

final class ProtectionPolicy {
    private final CityRegistry cities; private final ProtectionZoneRegistry zones; private final CityPermissionService permissions;
    ProtectionPolicy(CityRegistry cities,ProtectionZoneRegistry zones,CityPermissionService permissions){this.cities=cities;this.zones=zones;this.permissions=permissions;}
    ProtectionContext at(Location location){return new ProtectionContext(cities.at(location),zones.at(location));}
    boolean canBuild(Player player,ProtectionContext area){return area==null||area.empty()||area.allows(CityFlag.BUILDING)||permissions.canBuild(player,area);}
    boolean canOpenContainers(Player player,ProtectionContext area){return area==null||area.empty()||area.allows(CityFlag.CONTAINERS)||permissions.canOpenContainers(player,area);}
    boolean bypass(Player player){return permissions.bypass(player);}
}

record ProtectionContext(CityDefinition city,ProtectionZoneDefinition zone){
    boolean empty(){return city==null&&zone==null;}
    boolean allows(CityFlag flag){
        if(city!=null&&city.configures(flag))return city.allows(flag);
        if(zone!=null)return zone.allows(flag);
        return city==null||city.allows(flag);
    }
    String displayName(){return city!=null?city.displayName():zone!=null?zone.displayName():"the protected area";}
    String key(){return (city==null?"":city.id())+"|"+(zone==null?"":zone.id());}
    static boolean same(ProtectionContext first,ProtectionContext second){return Objects.equals(first==null?"":first.key(),second==null?"":second.key());}
}
