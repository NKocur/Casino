package com.corporatecraft.casino;

import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;

/** Extension point for exchange, shop, quest, travel, and other feature modules. */
interface NpcBehaviorHandler {
    String type();
    /** @return true when the behavior fully handled this interaction. */
    boolean interact(Player player, NpcDefinition npc, Mannequin mannequin);
}
