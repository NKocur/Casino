package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.util.random.RandomGenerator;

/** Pure rules and payout math for the scheduled Blackwake Wall Derby. */
final class DerbyGame {
    enum Horse {
        CRIMSON_CORSAIR("Crimson Corsair", "crimson_corsair"),
        GOLDEN_DOUBLOON("Golden Doubloon", "golden_doubloon"),
        CURSED_KRAKEN("Cursed Kraken", "cursed_kraken"),
        PALE_MARAUDER("Pale Marauder", "pale_marauder"),
        EMERALD_PRIVATEER("Emerald Privateer", "emerald_privateer");

        private final String displayName;
        private final String asset;
        Horse(String displayName, String asset) { this.displayName = displayName; this.asset = asset; }
        String displayName() { return displayName; }
        String asset() { return asset; }
    }

    record Outcome(Horse selection, Horse winner, BigDecimal wager,
                   BigDecimal multiplier, BigDecimal payoutValue, int coinCount) {
        boolean won() { return selection == winner; }
    }

    private final BigDecimal winMultiplier;
    private final BigDecimal coinValue;
    private final int maxCoins;

    DerbyGame(BigDecimal winMultiplier, BigDecimal coinValue) {
        this(winMultiplier, coinValue, CoinPayout.HARD_MAX);
    }

    DerbyGame(BigDecimal winMultiplier, BigDecimal coinValue, int maxCoins) {
        if (winMultiplier.signum() <= 0 || coinValue.signum() <= 0) throw new IllegalArgumentException("Positive values required");
        if (maxCoins < 1 || maxCoins > CoinPayout.HARD_MAX) throw new IllegalArgumentException("invalid maxCoins");
        this.winMultiplier = winMultiplier;
        this.coinValue = coinValue;
        this.maxCoins = maxCoins;
    }

    Horse chooseWinner(RandomGenerator random) {
        return Horse.values()[random.nextInt(Horse.values().length)];
    }

    Outcome settle(Horse selection, Horse winner, BigDecimal wager) {
        if (selection == null || winner == null || wager == null || wager.signum() <= 0)
            throw new IllegalArgumentException("A positive wager and both horses are required");
        BigDecimal multiplier = selection == winner ? winMultiplier : BigDecimal.ZERO;
        BigDecimal payout = wager.multiply(multiplier);
        int coins = CoinPayout.coins(payout, coinValue, maxCoins);
        return new Outcome(selection, winner, wager, multiplier, payout, coins);
    }
}
