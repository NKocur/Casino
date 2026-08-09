package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Converts prize value to scarce physical doubloons with a hard one-stack ceiling per play. */
final class CoinPayout {
    static final int HARD_MAX = 64;

    private CoinPayout() { }

    static int coins(BigDecimal prizeValue, BigDecimal coinValue, int configuredMax) {
        if (prizeValue == null || coinValue == null || coinValue.signum() <= 0)
            throw new IllegalArgumentException("Prize and positive coin value are required");
        if (configuredMax < 1 || configuredMax > HARD_MAX)
            throw new IllegalArgumentException("max coin payout must be between 1 and " + HARD_MAX);
        if (prizeValue.signum() <= 0) return 0;
        int converted = prizeValue.divide(coinValue, 0, RoundingMode.DOWN)
                .min(BigDecimal.valueOf(configuredMax)).intValue();
        return Math.max(1, converted);
    }

    static int configuredMax(CasinoPlugin plugin) {
        return Math.max(1, Math.min(HARD_MAX, plugin.getConfig().getInt("max-coin-payout", HARD_MAX)));
    }
}
