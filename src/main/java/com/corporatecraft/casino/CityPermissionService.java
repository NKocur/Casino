package com.corporatecraft.casino;

import org.bukkit.entity.Player;

final class CityPermissionService {
    boolean canBuild(Player player, ProtectionContext area) {
        return bypass(player)
                || area.city() != null && player.hasPermission("casino.city." + area.city().id() + ".build")
                || area.zone() != null && player.hasPermission("casino.zone." + area.zone().id() + ".build");
    }

    boolean canOpenContainers(Player player, ProtectionContext area) {
        return canBuild(player, area)
                || area.city() != null && player.hasPermission("casino.city." + area.city().id() + ".containers")
                || area.zone() != null && player.hasPermission("casino.zone." + area.zone().id() + ".containers");
    }

    boolean bypass(Player player) { return player.hasPermission("casino.city.bypass") || player.hasPermission("casino.protection.bypass"); }
}
