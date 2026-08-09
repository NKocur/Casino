package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.Random;
import org.junit.jupiter.api.Test;

final class DerbyGameTest {
    private final DerbyGame game = new DerbyGame(new BigDecimal("5"), new BigDecimal("50"), 64);

    @Test void winningBetReturnsFiveTimesTheWagerAsPhysicalCoins() {
        DerbyGame.Outcome outcome = game.settle(DerbyGame.Horse.CRIMSON_CORSAIR,
                DerbyGame.Horse.CRIMSON_CORSAIR, new BigDecimal("50"));
        assertTrue(outcome.won()); assertEquals(new BigDecimal("250"), outcome.payoutValue());
        assertEquals(5, outcome.coinCount());
    }

    @Test void losingBetPaysNothing() {
        DerbyGame.Outcome outcome = game.settle(DerbyGame.Horse.PALE_MARAUDER,
                DerbyGame.Horse.GOLDEN_DOUBLOON, new BigDecimal("100"));
        assertFalse(outcome.won()); assertEquals(0, outcome.coinCount());
    }

    @Test void winnerSelectionCanReachEveryHorse() {
        Random random = new Random(42); boolean[] seen = new boolean[DerbyGame.Horse.values().length];
        for (int i=0;i<500;i++) seen[game.chooseWinner(random).ordinal()] = true;
        for (boolean value : seen) assertTrue(value);
    }
}
