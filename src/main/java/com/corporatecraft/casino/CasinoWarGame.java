package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;

/** Six-deck high-card War: win returns 4 Doubloons, tie returns 1, loss returns 0. */
public final class CasinoWarGame {
    public static final BigDecimal WAGER=new BigDecimal("500");
    public enum Result{PLAYER_WIN,DEALER_WIN,INITIAL_TIE,SURRENDER,WAR_PLAYER_WIN,WAR_DEALER_WIN,WAR_TIE}
    public record Settlement(BigDecimal mainReturn,BigDecimal tieReturn,BigDecimal prizeValue,int coinCount){}
    public Round deal(RandomGenerator random){Objects.requireNonNull(random);List<BlackjackGame.Card> deck=new ArrayList<>(312);for(int d=0;d<6;d++)for(BlackjackGame.Suit s:BlackjackGame.Suit.values())for(BlackjackGame.Rank r:BlackjackGame.Rank.values())deck.add(new BlackjackGame.Card(r,s));for(int i=deck.size()-1;i>0;i--){int j=random.nextInt(i+1);BlackjackGame.Card c=deck.get(i);deck.set(i,deck.get(j));deck.set(j,c);}return dealFromDeck(deck);}
    Round dealFromDeck(List<BlackjackGame.Card> deck){if(deck==null||deck.size()<2)throw new IllegalArgumentException("two cards required");BlackjackGame.Card player=deck.get(0),dealer=deck.get(1);int comparison=Integer.compare(strength(player.rank()),strength(dealer.rank()));return new Round(player,dealer,comparison>0?Result.PLAYER_WIN:comparison<0?Result.DEALER_WIN:Result.SURRENDER);}
    public Settlement settle(Round round,BigDecimal mainWager,BigDecimal ignoredTieWager){Objects.requireNonNull(round);if(mainWager==null||mainWager.signum()<=0)throw new IllegalArgumentException("positive wager required");int coins=switch(round.result){case PLAYER_WIN->4;case SURRENDER->1;default->0;};BigDecimal value=SlotGame.DOUBLOON_VALUE.multiply(BigDecimal.valueOf(coins));return new Settlement(value,BigDecimal.ZERO,value,coins);}
    private static int strength(BlackjackGame.Rank r){return switch(r){case ACE->14;case KING->13;case QUEEN->12;case JACK->11;default->r.value();};}
    public static final class Round{private final BlackjackGame.Card playerOpening,dealerOpening;private final Result result;private Round(BlackjackGame.Card p,BlackjackGame.Card d,Result r){playerOpening=p;dealerOpening=d;result=r;}public BlackjackGame.Card playerOpening(){return playerOpening;}public BlackjackGame.Card dealerOpening(){return dealerOpening;}public Result result(){return result;}public boolean openingTied(){return result==Result.SURRENDER;}public boolean awaitingDecision(){return false;}public BlackjackGame.Card playerWar(){return null;}public BlackjackGame.Card dealerWar(){return null;}public void surrender(){throw new IllegalStateException("ties settle automatically");}public void goToWar(){throw new IllegalStateException("ties settle automatically");}}
}
