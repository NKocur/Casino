package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

final class ExchangeMathTest {
    @Test void coinsConvertAtTheConfiguredRate() {
        assertEquals(new BigDecimal("1600"), ExchangeMath.cashValue(32, new BigDecimal("50")));
    }

    @Test void zeroCoinsHaveZeroCashValue() {
        assertEquals(BigDecimal.ZERO, ExchangeMath.cashValue(0, new BigDecimal("50")));
    }

    @Test void negativeCoinAmountsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ExchangeMath.cashValue(-1, new BigDecimal("50")));
    }
}
