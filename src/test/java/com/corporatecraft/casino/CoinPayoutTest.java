package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

final class CoinPayoutTest {
    @Test void everyPositivePrizeDispensesAtLeastOneCoin() {
        assertEquals(1, CoinPayout.coins(new BigDecimal("5"), new BigDecimal("50"), 64));
    }

    @Test void noIndividualPayoutCanExceedOneStack() {
        assertEquals(64, CoinPayout.coins(new BigDecimal("999999"), BigDecimal.ONE, 64));
    }

    @Test void losingPrizeDispensesNothing() {
        assertEquals(0, CoinPayout.coins(BigDecimal.ZERO, new BigDecimal("50"), 64));
    }
}
