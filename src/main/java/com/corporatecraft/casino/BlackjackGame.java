package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;

public final class BlackjackGame {
    public static final BigDecimal WAGER=new BigDecimal("1250");
    public enum Suit{SPADES,HEARTS,CLUBS,DIAMONDS}public enum Rank{ACE(11),TWO(2),THREE(3),FOUR(4),FIVE(5),SIX(6),SEVEN(7),EIGHT(8),NINE(9),TEN(10),JACK(10),QUEEN(10),KING(10);private final int value;Rank(int v){value=v;}int value(){return value;}}
    public enum Result{ACTIVE,PLAYER_BLACKJACK,PLAYER_WIN,DEALER_WIN,PUSH,MIXED}
    public record Card(Rank rank,Suit suit){public Card{Objects.requireNonNull(rank);Objects.requireNonNull(suit);}}
    public record HandValue(int total,boolean soft){}public record Settlement(BigDecimal multiplier,BigDecimal prizeValue,int coinCount){}
    public Round deal(RandomGenerator random){Objects.requireNonNull(random);List<Card> deck=new ArrayList<>(416);for(int d=0;d<8;d++)for(Suit s:Suit.values())for(Rank r:Rank.values())deck.add(new Card(r,s));for(int i=deck.size()-1;i>0;i--){int j=random.nextInt(i+1);Card c=deck.get(i);deck.set(i,deck.get(j));deck.set(j,c);}return dealFromDeck(deck);}
    Round dealFromDeck(List<Card> ordered){if(ordered.size()<4)throw new IllegalArgumentException("four cards required");Round r=new Round(new ArrayList<>(ordered));List<Card> hand=new ArrayList<>();hand.add(r.draw());r.dealer.add(r.draw());hand.add(r.draw());r.dealer.add(r.draw());r.hands.add(hand);r.states.add(Result.ACTIVE);boolean player=blackjack(hand),dealer=blackjack(r.dealer);if(player||dealer)r.states.set(0,player&&dealer?Result.PUSH:player?Result.PLAYER_BLACKJACK:Result.DEALER_WIN);return r;}
    public Settlement settle(Round round,BigDecimal wagerPerHand){Objects.requireNonNull(round);if(round.active())throw new IllegalStateException("round active");int coins;if(round.result()==Result.PLAYER_BLACKJACK)coins=11;else{coins=0;for(Result r:round.states)coins+=r==Result.PLAYER_WIN?10:r==Result.PUSH?5:0;}BigDecimal value=SlotGame.DOUBLOON_VALUE.multiply(BigDecimal.valueOf(coins));BigDecimal total=wagerPerHand.multiply(BigDecimal.valueOf(round.hands.size()));return new Settlement(value.divide(total,8,RoundingMode.HALF_UP).stripTrailingZeros(),value,coins);}
    public static HandValue value(List<Card> cards){int total=0,aces=0;for(Card c:cards){total+=c.rank.value;if(c.rank==Rank.ACE)aces++;}while(total>21&&aces>0){total-=10;aces--;}return new HandValue(total,aces>0);}
    private static boolean blackjack(List<Card> cards){return cards.size()==2&&value(cards).total==21;}
    public final class Round{private final List<Card> deck,dealer=new ArrayList<>();private final List<List<Card>> hands=new ArrayList<>();private final List<Result> states=new ArrayList<>();private int activeHand;private boolean split;
        private Round(List<Card>d){deck=d;}public List<Card> playerCards(){return List.copyOf(hands.get(Math.min(activeHand,hands.size()-1)));}public List<List<Card>> playerHands(){return hands.stream().map(List::copyOf).toList();}public List<Result> handResults(){return List.copyOf(states);}public int activeHandIndex(){return activeHand;}public List<Card> dealerCards(){return List.copyOf(dealer);}public HandValue playerValue(){return value(playerCards());}public HandValue dealerValue(){return value(dealer);}public boolean active(){return states.stream().anyMatch(r->r==Result.ACTIVE);}public Result result(){if(active())return Result.ACTIVE;if(!split)return states.getFirst();Result first=states.getFirst();return states.stream().allMatch(first::equals)?first:Result.MIXED;}public boolean canSplit(){return !split&&hands.size()==1&&hands.getFirst().size()==2&&hands.getFirst().get(0).rank==hands.getFirst().get(1).rank;}
        public void split(){if(!canSplit())throw new IllegalStateException("hand cannot split");List<Card> first=hands.getFirst();Card second=first.remove(1);List<Card> other=new ArrayList<>();other.add(second);first.add(draw());other.add(draw());hands.add(other);states.add(Result.ACTIVE);split=true;activeHand=0;finishAutomaticHand();}
        public void hit(){requireActive();List<Card> h=hands.get(activeHand);h.add(draw());if(value(h).total>21){states.set(activeHand,Result.DEALER_WIN);advance();}else if(value(h).total==21)stand();}
        public void stand(){requireActive();advance();}
        public void doubleDown(){throw new IllegalStateException("doubling is disabled");}
        private void advance(){int next=activeHand+1;while(next<hands.size()&&states.get(next)!=Result.ACTIVE)next++;if(next<hands.size()){activeHand=next;finishAutomaticHand();return;}playDealer();}
        private void finishAutomaticHand(){if(states.get(activeHand)!=Result.ACTIVE)return;int total=value(hands.get(activeHand)).total;if(total>21){states.set(activeHand,Result.DEALER_WIN);advance();}else if(total==21)advance();}
        private void playDealer(){while(dealerValue().total<17||(dealerValue().total==17&&dealerValue().soft))dealer.add(draw());int dt=dealerValue().total;for(int i=0;i<hands.size();i++){if(states.get(i)!=Result.ACTIVE)continue;int pt=value(hands.get(i)).total;states.set(i,pt>21?Result.DEALER_WIN:dt>21||pt>dt?Result.PLAYER_WIN:pt<dt?Result.DEALER_WIN:Result.PUSH);}}
        private Card draw(){if(deck.isEmpty())throw new IllegalStateException("shoe empty");return deck.removeFirst();}private void requireActive(){if(!active()||states.get(activeHand)!=Result.ACTIVE)throw new IllegalStateException("no active hand");}
    }
}
