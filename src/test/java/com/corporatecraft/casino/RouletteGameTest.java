package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RouletteGameTest {
    private final RouletteGame game = new RouletteGame();

    @Test void everyBetHasTheSameStandardEuropeanRtp() {
        List<RouletteGame.Bet> bets=List.of(
                RouletteGame.Bet.outside(RouletteGame.BetType.RUBY), RouletteGame.Bet.outside(RouletteGame.BetType.EVEN),
                RouletteGame.Bet.dozen(2), RouletteGame.Bet.column(3), RouletteGame.Bet.sixLine(7),
                RouletteGame.Bet.corner(4), RouletteGame.Bet.street(13), RouletteGame.Bet.split(17,20),
                RouletteGame.Bet.straight(36));
        for(RouletteGame.Bet bet:bets){
            long gross=0;
            for(int n=0;n<=36;n++)gross+=game.spin(bet,RouletteGame.WAGER,new FixedRandom(n)).prizeValue().longValueExact();
            assertEquals(18_000,gross,"37 spins return 36 wagers for "+bet.type());
        }
    }

    @Test void oneMillionStraightSpinsConvergeNearEuropeanRtp() {
        Random random=new Random(81723);long paid=0;
        for(int i=0;i<1_000_000;i++)paid+=game.spin(RouletteGame.Bet.straight(17),RouletteGame.WAGER,random).prizeValue().longValueExact();
        double rtp=paid/(1_000_000d*RouletteGame.WAGER.doubleValue());
        assertEquals(36d/37d,rtp,.006);
    }

    @Test void wholeDoubloonPayoutsMatchTheApprovedTable() {
        assertEquals(4,RouletteGame.payoutCoins(RouletteGame.BetType.RUBY));
        assertEquals(6,RouletteGame.payoutCoins(RouletteGame.BetType.DOZEN));
        assertEquals(12,RouletteGame.payoutCoins(RouletteGame.BetType.SIX_LINE));
        assertEquals(18,RouletteGame.payoutCoins(RouletteGame.BetType.CORNER));
        assertEquals(24,RouletteGame.payoutCoins(RouletteGame.BetType.STREET));
        assertEquals(36,RouletteGame.payoutCoins(RouletteGame.BetType.SPLIT));
        assertEquals(72,RouletteGame.payoutCoins(RouletteGame.BetType.STRAIGHT));
    }

    @Test void zeroIsGreenAndLosesOutsideBets() {
        RouletteGame.Outcome outcome=game.spin(RouletteGame.Bet.outside(RouletteGame.BetType.EVEN),RouletteGame.WAGER,new FixedRandom(0));
        assertFalse(outcome.won());assertEquals(RouletteGame.Color.GREEN,outcome.color());assertEquals(0,outcome.coinCount());
    }

    @Test void geometryRejectsInvalidSplitsAndCorners() {
        assertThrows(IllegalArgumentException.class,()->RouletteGame.Bet.split(3,4));
        assertThrows(IllegalArgumentException.class,()->RouletteGame.Bet.corner(3));
        assertThrows(IllegalArgumentException.class,()->RouletteGame.Bet.street(0));
        assertThrows(IllegalArgumentException.class,()->RouletteGame.Bet.sixLine(0));
        assertEquals(2,RouletteGame.Bet.split(3,6).numbers().size());
        assertEquals(4,RouletteGame.Bet.corner(4).numbers().size());
    }

    private static final class FixedRandom extends Random{private final int value;private FixedRandom(int value){this.value=value;}@Override public int nextInt(int bound){assertEquals(37,bound);return value;}}
}
