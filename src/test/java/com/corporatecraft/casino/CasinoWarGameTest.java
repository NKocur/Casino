package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class CasinoWarGameTest {
    private final CasinoWarGame game=new CasinoWarGame();

    @Test void winTieAndLossPayFourOneAndZeroDoubloons(){
        assertEquals(4,settle(BlackjackGame.Rank.ACE,BlackjackGame.Rank.KING).coinCount());
        assertEquals(1,settle(BlackjackGame.Rank.SEVEN,BlackjackGame.Rank.SEVEN).coinCount());
        assertEquals(0,settle(BlackjackGame.Rank.TWO,BlackjackGame.Rank.THREE).coinCount());
    }

    @Test void tiesSettleImmediatelyAndCannotGoToWar(){
        CasinoWarGame.Round round=game.dealFromDeck(List.of(card(BlackjackGame.Rank.JACK),card(BlackjackGame.Rank.JACK)));
        assertEquals(CasinoWarGame.Result.SURRENDER,round.result());assertFalse(round.awaitingDecision());
        assertThrows(IllegalStateException.class,round::surrender);assertThrows(IllegalStateException.class,round::goToWar);
    }

    @Test void exactSixDeckRtpIsApproximatelyNinetySixPointThreePercent(){
        long gross=0,outcomes=0,wins=0,ties=0,losses=0;
        BlackjackGame.Rank[] ranks=BlackjackGame.Rank.values();
        for(BlackjackGame.Rank player:ranks)for(BlackjackGame.Rank dealer:ranks){
            long orderedPairs=24L*(24-(player==dealer?1:0));
            int coins=settle(player,dealer).coinCount();gross+=orderedPairs*coins*250L;outcomes+=orderedPairs;
            if(coins==4)wins+=orderedPairs;else if(coins==1)ties+=orderedPairs;else losses+=orderedPairs;
        }
        assertEquals(312L*311L,outcomes);assertEquals(outcomes,wins+ties+losses);
        assertEquals(.9630225,gross/(outcomes*500d),.000001);
    }

    private CasinoWarGame.Settlement settle(BlackjackGame.Rank player,BlackjackGame.Rank dealer){return game.settle(game.dealFromDeck(List.of(card(player),card(dealer))),CasinoWarGame.WAGER,BigDecimal.ZERO);}
    private static BlackjackGame.Card card(BlackjackGame.Rank rank){return new BlackjackGame.Card(rank,BlackjackGame.Suit.SPADES);}
}
