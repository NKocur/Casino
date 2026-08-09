package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;

public final class SlotGame {
    static final BigDecimal DOUBLOON_VALUE = new BigDecimal("250");

    public enum Symbol { SKULL, DOUBLOON, PARROT }
    public enum ResultType { LOSS, PUSH, WIN, JACKPOT }
    public enum Classification {
        THREE_SELECTED,
        TWO_SELECTED,
        ONE_SELECTED_MATCHING_PAIR,
        ONE_EACH,
        TRIPLE_PUSH,
        TRIPLE_UNSELECTED,
        NO_SELECTED_MIXED
    }

    public Outcome spin(SlotMachineTier tier, Symbol selection, BigDecimal wager, RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        Symbol[] symbols = Symbol.values();
        // These are the only three RNG calls: one independent, uniform choice per reel.
        List<Symbol> reels = List.of(symbols[random.nextInt(symbols.length)],
                symbols[random.nextInt(symbols.length)], symbols[random.nextInt(symbols.length)]);
        return evaluate(tier, selection, wager, reels);
    }

    Outcome evaluate(SlotMachineTier tier, Symbol selection, BigDecimal wager, List<Symbol> reels) {
        Objects.requireNonNull(tier, "tier"); Objects.requireNonNull(selection, "selection");
        positive(wager, "wager"); Objects.requireNonNull(reels, "reels");
        if (reels.size() != 3 || reels.stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("exactly three non-null reels are required");

        int selectedMatches = (int) reels.stream().filter(selection::equals).count();
        Classification classification = classify(selection, reels, selectedMatches);
        Award award = switch (tier) {
            case LUCKY_BONES -> switch (classification) {
                case THREE_SELECTED -> new Award(ResultType.JACKPOT, 1, BigDecimal.ZERO);
                case TRIPLE_PUSH -> new Award(ResultType.PUSH, 0, wager);
                default -> Award.loss();
            };
            case SKULLJACK -> switch (classification) {
                case THREE_SELECTED -> new Award(ResultType.JACKPOT, 8, BigDecimal.ZERO);
                case TWO_SELECTED -> new Award(ResultType.WIN, 4, BigDecimal.ZERO);
                case ONE_SELECTED_MATCHING_PAIR -> new Award(ResultType.WIN, 3, BigDecimal.ZERO);
                case TRIPLE_PUSH -> new Award(ResultType.PUSH, 0, wager);
                default -> Award.loss();
            };
            case DREAD_ADMIRAL -> switch (classification) {
                case THREE_SELECTED -> new Award(ResultType.JACKPOT, 64, BigDecimal.ZERO);
                case TWO_SELECTED -> new Award(ResultType.WIN, 48, BigDecimal.ZERO);
                case ONE_SELECTED_MATCHING_PAIR -> new Award(ResultType.WIN, 44, BigDecimal.ZERO);
                case ONE_EACH -> new Award(ResultType.PUSH, 40, BigDecimal.ZERO);
                case TRIPLE_PUSH, TRIPLE_UNSELECTED -> new Award(ResultType.LOSS, 32, BigDecimal.ZERO);
                case NO_SELECTED_MIXED -> new Award(ResultType.LOSS, 20, BigDecimal.ZERO);
            };
        };
        BigDecimal payoutValue = DOUBLOON_VALUE.multiply(BigDecimal.valueOf(award.coins))
                .add(award.cashPayout);
        BigDecimal multiplier = payoutValue.divide(wager, 8, RoundingMode.HALF_UP).stripTrailingZeros();
        return new Outcome(List.copyOf(reels), selectedMatches, multiplier, award.coins,
                payoutValue, award.cashPayout, classification, award.resultType);
    }

    static Symbol pushSymbol(Symbol selection) {
        Symbol[] symbols = Symbol.values();
        return symbols[(selection.ordinal() + 1) % symbols.length];
    }

    private static Classification classify(Symbol selection, List<Symbol> reels, int matches) {
        if (matches == 3) return Classification.THREE_SELECTED;
        if (matches == 2) return Classification.TWO_SELECTED;
        if (matches == 1) {
            List<Symbol> others = reels.stream().filter(symbol -> symbol != selection).toList();
            return others.get(0) == others.get(1)
                    ? Classification.ONE_SELECTED_MATCHING_PAIR : Classification.ONE_EACH;
        }
        if (new HashSet<>(reels).size() == 1)
            return reels.getFirst() == pushSymbol(selection)
                    ? Classification.TRIPLE_PUSH : Classification.TRIPLE_UNSELECTED;
        return Classification.NO_SELECTED_MIXED;
    }

    private static BigDecimal positive(BigDecimal value, String name) {
        Objects.requireNonNull(value, name);
        if (value.signum() <= 0) throw new IllegalArgumentException(name + " must be positive");
        return value;
    }

    private record Award(ResultType resultType, int coins, BigDecimal cashPayout) {
        private static Award loss() { return new Award(ResultType.LOSS, 0, BigDecimal.ZERO); }
    }

    public record Outcome(List<Symbol> reels, int selectedMatches, BigDecimal multiplier,
                          int coinCount, BigDecimal payoutValue, BigDecimal cashPayout,
                          Classification classification, ResultType resultType) { }
}
