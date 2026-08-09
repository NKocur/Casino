package com.corporatecraft.casino;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

enum CityFlag {
    BUILDING("building", false),
    CONTAINERS("containers", false),
    PUBLIC_INTERACTIONS("public-interactions", true),
    PVP("pvp", false),
    EXPLOSIONS("explosions", false),
    FIRE_SPREAD("fire-spread", false),
    MOB_GRIEFING("mob-griefing", false),
    HOSTILE_MOB_SPAWNING("hostile-mob-spawning", true);

    private final String key;
    private final boolean allowedByDefault;

    CityFlag(String key, boolean allowedByDefault) {
        this.key = key;
        this.allowedByDefault = allowedByDefault;
    }

    String key() { return key; }
    boolean allowedByDefault() { return allowedByDefault; }

    static Optional<CityFlag> parse(String value) {
        String normalized = value.toLowerCase(Locale.ROOT).replace('_', '-');
        return Arrays.stream(values()).filter(flag -> flag.key.equals(normalized)).findFirst();
    }
}
