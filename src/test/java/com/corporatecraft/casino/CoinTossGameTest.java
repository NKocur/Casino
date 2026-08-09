package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CoinTossGameTest {
    private final CoinTossGame game=new CoinTossGame();

    @Test void matchingCallPaysFourPhysicalDoubloons(){
        CoinTossGame.Outcome outcome=game.toss(CoinTossGame.Side.HEADS,new FixedRandom(true));
        assertTrue(outcome.won());assertEquals(CoinTossGame.Side.HEADS,outcome.result());assertEquals(4,outcome.coinCount());assertEquals(new BigDecimal("1000"),outcome.prizeValue());
    }

    @Test void wrongCallPaysNothing(){
        CoinTossGame.Outcome outcome=game.toss(CoinTossGame.Side.TAILS,new FixedRandom(true));
        assertFalse(outcome.won());assertEquals(0,outcome.coinCount());assertEquals(BigDecimal.ZERO,outcome.prizeValue());
    }

    @Test void oneMillionTossesConvergeOnFairCoinAndApprovedRtp(){
        Random random=new Random(20260808);long wins=0,paid=0;
        for(int i=0;i<1_000_000;i++){CoinTossGame.Outcome outcome=game.toss(CoinTossGame.Side.HEADS,random);if(outcome.won())wins++;paid+=outcome.prizeValue().longValueExact();}
        assertEquals(.5,wins/1_000_000d,.002);
        assertEquals(1000d/(2*520d),paid/(1_000_000d*520d),.004);
    }

    @Test void everyWagerTierHasWholeDoubloonPayoutAndIdenticalRtp(){
        int[] expectedCoins={4,20};
        for(int i=0;i<CoinTossGame.WAGERS.size();i++){
            BigDecimal wager=CoinTossGame.WAGERS.get(i);
            CoinTossGame.Outcome win=game.toss(CoinTossGame.Side.HEADS,wager,new FixedRandom(true));
            assertEquals(expectedCoins[i],win.coinCount());
            assertEquals(25d/26d,win.prizeValue().doubleValue()/(wager.doubleValue()*2),.0000001);
        }
    }

    @Test void arbitraryWagersAreRejected(){
        assertThrows(IllegalArgumentException.class,()->game.toss(CoinTossGame.Side.HEADS,
                new BigDecimal("500"),new FixedRandom(true)));
    }

    private static final class FixedRandom extends Random{private final boolean value;private FixedRandom(boolean value){this.value=value;}@Override public boolean nextBoolean(){return value;}}
}
