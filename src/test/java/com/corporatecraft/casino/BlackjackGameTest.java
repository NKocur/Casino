package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class BlackjackGameTest {
    private final BlackjackGame game=new BlackjackGame();

    @Test void aceFallsBackFromElevenToOne(){
        BlackjackGame.HandValue value=BlackjackGame.value(List.of(card(BlackjackGame.Rank.ACE),card(BlackjackGame.Rank.SIX),card(BlackjackGame.Rank.TEN)));
        assertEquals(17,value.total());assertFalse(value.soft());
    }

    @Test void naturalPaysElevenDoubloons(){
        BlackjackGame.Round round=game.dealFromDeck(List.of(card(BlackjackGame.Rank.ACE),card(BlackjackGame.Rank.NINE),card(BlackjackGame.Rank.KING),card(BlackjackGame.Rank.SEVEN)));
        assertEquals(BlackjackGame.Result.PLAYER_BLACKJACK,round.result());
        BlackjackGame.Settlement payout=game.settle(round,BlackjackGame.WAGER);
        assertEquals(11,payout.coinCount());assertEquals(new BigDecimal("2750"),payout.prizeValue());
    }

    @Test void dealerHitsSoftSeventeen(){
        BlackjackGame.Round round=game.dealFromDeck(List.of(card(BlackjackGame.Rank.TEN),card(BlackjackGame.Rank.ACE),card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.SIX),card(BlackjackGame.Rank.TWO)));
        round.stand();assertEquals(19,round.dealerValue().total());assertEquals(3,round.dealerCards().size());
    }

    @Test void normalWinAndPushPayWholeDoubloons(){
        BlackjackGame.Round win=game.dealFromDeck(List.of(card(BlackjackGame.Rank.TEN),card(BlackjackGame.Rank.NINE),card(BlackjackGame.Rank.KING),card(BlackjackGame.Rank.SEVEN),card(BlackjackGame.Rank.TWO)));
        win.stand();assertEquals(10,game.settle(win,BlackjackGame.WAGER).coinCount());
        BlackjackGame.Round push=game.dealFromDeck(List.of(card(BlackjackGame.Rank.TEN),card(BlackjackGame.Rank.NINE),card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.NINE)));
        push.stand();assertEquals(5,game.settle(push,BlackjackGame.WAGER).coinCount());
    }

    @Test void doublingIsDisabledAndOnlyOneSplitIsAllowed(){
        BlackjackGame.Round round=game.dealFromDeck(List.of(card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.SIX),card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.TEN),card(BlackjackGame.Rank.THREE),card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.TEN)));
        assertThrows(IllegalStateException.class,round::doubleDown);round.split();
        assertEquals(2,round.playerHands().size());assertFalse(round.canSplit());assertThrows(IllegalStateException.class,round::split);
    }

    @Test void splitHandsSettleIndependently(){
        BlackjackGame.Round round=game.dealFromDeck(List.of(card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.NINE),card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.EIGHT),card(BlackjackGame.Rank.KING),card(BlackjackGame.Rank.TWO)));
        round.split();round.stand();round.stand();
        assertEquals(BlackjackGame.Result.MIXED,round.result());
        assertEquals(10,game.settle(round,BlackjackGame.WAGER).coinCount());
    }

    private static BlackjackGame.Card card(BlackjackGame.Rank rank){return new BlackjackGame.Card(rank,BlackjackGame.Suit.SPADES);}
}
