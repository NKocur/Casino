package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.util.Objects;

final class ExchangeMath {
    private ExchangeMath() { }

    static BigDecimal cashValue(int coins, BigDecimal valuePerCoin) {
        if (coins < 0) throw new IllegalArgumentException("coins must not be negative");
        Objects.requireNonNull(valuePerCoin, "valuePerCoin");
        if (valuePerCoin.signum() <= 0) throw new IllegalArgumentException("valuePerCoin must be positive");
        return valuePerCoin.multiply(BigDecimal.valueOf(coins));
    }
}
