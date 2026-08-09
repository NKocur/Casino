package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;

/** Pure rules for the Blackwake Corsair Coin Toss. */
public final class CoinTossGame {
    public static final BigDecimal WAGER = new BigDecimal("520");
    public static final int WIN_COINS = 4;
    public static final List<BigDecimal> WAGERS = List.of(new BigDecimal("520"), new BigDecimal("2600"));
    private static final BigDecimal WAGER_PER_WIN_COIN = new BigDecimal("130");

    public enum Side { HEADS, TAILS }

    public Outcome toss(Side selection, RandomGenerator random) { return toss(selection, WAGER, random); }

    public Outcome toss(Side selection, BigDecimal wager, RandomGenerator random) {
        Objects.requireNonNull(selection, "selection"); Objects.requireNonNull(wager, "wager");
        Objects.requireNonNull(random, "random");
        if (!WAGERS.contains(wager)) throw new IllegalArgumentException("unsupported Coin Toss wager");
        Side result = random.nextBoolean() ? Side.HEADS : Side.TAILS;
        boolean won = selection == result;
        int coins = won ? payoutCoins(wager) : 0;
        BigDecimal value = SlotGame.DOUBLOON_VALUE.multiply(BigDecimal.valueOf(coins));
        BigDecimal multiplier = value.divide(wager, 8, RoundingMode.HALF_UP).stripTrailingZeros();
        return new Outcome(selection, result, won, coins, value, multiplier);
    }

    public static int payoutCoins(BigDecimal wager) {
        if (!WAGERS.contains(wager)) throw new IllegalArgumentException("unsupported Coin Toss wager");
        return wager.divide(WAGER_PER_WIN_COIN).intValueExact();
    }

    public record Outcome(Side selection, Side result, boolean won, int coinCount,
                          BigDecimal prizeValue, BigDecimal multiplier) { }
}
