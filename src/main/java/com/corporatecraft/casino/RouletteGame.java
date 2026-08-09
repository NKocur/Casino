package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.random.RandomGenerator;

public final class RouletteGame {
    public static final BigDecimal WAGER = new BigDecimal("500");
    public enum BetType { RUBY, ONYX, ODD, EVEN, LOW, HIGH, DOZEN, COLUMN, SIX_LINE, CORNER, STREET, SPLIT, STRAIGHT }
    public enum Color { GREEN, RUBY, ONYX }
    private static final Set<Integer> RUBY_NUMBERS = Set.of(1,3,5,7,9,12,14,16,18,19,21,23,25,27,30,32,34,36);

    public Outcome spin(Bet bet, BigDecimal wager, RandomGenerator random) {
        Objects.requireNonNull(bet); positive(wager); Objects.requireNonNull(random);
        int number=random.nextInt(37); boolean won=bet.numbers.contains(number);
        int coins=won?payoutCoins(bet.type):0;
        BigDecimal value=SlotGame.DOUBLOON_VALUE.multiply(BigDecimal.valueOf(coins));
        BigDecimal multiplier=value.divide(wager,8,RoundingMode.HALF_UP).stripTrailingZeros();
        return new Outcome(number,color(number),won,multiplier,coins,value);
    }

    public static int payoutCoins(BetType type){return switch(type){
        case RUBY,ONYX,ODD,EVEN,LOW,HIGH->4; case DOZEN,COLUMN->6; case SIX_LINE->12;
        case CORNER->18; case STREET->24; case SPLIT->36; case STRAIGHT->72;
    };}
    public static Color color(int number){if(number<0||number>36)throw new IllegalArgumentException("number must be 0-36");if(number==0)return Color.GREEN;return RUBY_NUMBERS.contains(number)?Color.RUBY:Color.ONYX;}

    public record Bet(BetType type,Set<Integer> numbers){
        public Bet{Objects.requireNonNull(type);numbers=Set.copyOf(numbers);int expected=switch(type){
            case RUBY,ONYX,ODD,EVEN,LOW,HIGH->18;case DOZEN,COLUMN->12;case SIX_LINE->6;case CORNER->4;case STREET->3;case SPLIT->2;case STRAIGHT->1;};
            if(numbers.size()!=expected||numbers.stream().anyMatch(n->n<0||n>36))throw new IllegalArgumentException("invalid "+type+" numbers");}
        public int number(){return numbers.size()==1?numbers.iterator().next():-1;}
        public static Bet outside(BetType type){Set<Integer> values=new LinkedHashSet<>();for(int n=1;n<=36;n++){boolean include=switch(type){case RUBY->color(n)==Color.RUBY;case ONYX->color(n)==Color.ONYX;case ODD->n%2==1;case EVEN->n%2==0;case LOW->n<=18;case HIGH->n>=19;default->false;};if(include)values.add(n);}return new Bet(type,values);}
        public static Bet straight(int n){return new Bet(BetType.STRAIGHT,Set.of(n));}
        public static Bet dozen(int index){if(index<1||index>3)throw new IllegalArgumentException();Set<Integer>s=new LinkedHashSet<>();for(int n=(index-1)*12+1;n<=index*12;n++)s.add(n);return new Bet(BetType.DOZEN,s);}
        public static Bet column(int index){if(index<1||index>3)throw new IllegalArgumentException();Set<Integer>s=new LinkedHashSet<>();for(int n=index;n<=36;n+=3)s.add(n);return new Bet(BetType.COLUMN,s);}
        public static Bet street(int number){if(number<1||number>36)throw new IllegalArgumentException("street anchor must be 1-36");int start=((number-1)/3)*3+1;return new Bet(BetType.STREET,Set.of(start,start+1,start+2));}
        public static Bet sixLine(int number){if(number<1||number>36)throw new IllegalArgumentException("six-line anchor must be 1-36");int row=Math.min(10,(number-1)/3);int start=row*3+1;return new Bet(BetType.SIX_LINE,Set.of(start,start+1,start+2,start+3,start+4,start+5));}
        public static Bet corner(int number){if(number<1||number>32||number%3==0)throw new IllegalArgumentException("select a top-left corner number");return new Bet(BetType.CORNER,Set.of(number,number+1,number+3,number+4));}
        public static Bet split(int first,int second){int difference=Math.abs(first-second);if(first<1||second<1||first>36||second>36||!(difference==3||(difference==1&&(Math.min(first,second)-1)/3==(Math.max(first,second)-1)/3)))throw new IllegalArgumentException("numbers are not adjacent");return new Bet(BetType.SPLIT,Set.of(first,second));}
    }
    public record Outcome(int number,Color color,boolean won,BigDecimal multiplier,int coinCount,BigDecimal prizeValue){}
    private static void positive(BigDecimal value){Objects.requireNonNull(value);if(value.signum()<=0)throw new IllegalArgumentException("wager must be positive");}
}
