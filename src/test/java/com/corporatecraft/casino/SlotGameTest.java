package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SlotGameTest {
    private static final SlotGame.Symbol BET = SlotGame.Symbol.SKULL;
    private final SlotGame game = new SlotGame();

    @Test void eachSpinUsesExactlyOneUniformRollPerDisplayedReel() {
        CountingRandom random = new CountingRandom(0, 1, 2);
        SlotGame.Outcome outcome = game.spin(SlotMachineTier.SKULLJACK, BET,
                SlotMachineTier.SKULLJACK.defaultWager(), random);
        assertEquals(List.of(SlotGame.Symbol.SKULL, SlotGame.Symbol.DOUBLOON,
                SlotGame.Symbol.PARROT), outcome.reels());
        assertEquals(3, random.calls);
    }

    @Test void cyclicPushMappingIsBalancedAndNeverUsesTheSelectedSymbol() {
        assertEquals(SlotGame.Symbol.DOUBLOON, SlotGame.pushSymbol(SlotGame.Symbol.SKULL));
        assertEquals(SlotGame.Symbol.PARROT, SlotGame.pushSymbol(SlotGame.Symbol.DOUBLOON));
        assertEquals(SlotGame.Symbol.SKULL, SlotGame.pushSymbol(SlotGame.Symbol.PARROT));
        for (SlotGame.Symbol symbol : SlotGame.Symbol.values()) assertNotEquals(symbol, SlotGame.pushSymbol(symbol));
    }

    @Test void deckHandAllTwentySevenOutcomesMatchItsExactRtpTable() {
        for (SlotGame.Symbol selection : SlotGame.Symbol.values()) {
            Summary summary = enumerate(SlotMachineTier.LUCKY_BONES, selection);
            assertEquals(1, summary.results.get(SlotGame.ResultType.JACKPOT));
            assertEquals(1, summary.results.get(SlotGame.ResultType.PUSH));
            assertEquals(25, summary.results.get(SlotGame.ResultType.LOSS));
            assertEquals(260, summary.totalPayout);
        }
    }

    @Test void skulljackAllTwentySevenOutcomesMatchItsExactRtpTable() {
        for (SlotGame.Symbol selection : SlotGame.Symbol.values()) {
            Summary summary = enumerate(SlotMachineTier.SKULLJACK, selection);
            assertEquals(1, summary.results.get(SlotGame.ResultType.JACKPOT));
            assertEquals(12, summary.results.get(SlotGame.ResultType.WIN));
            assertEquals(1, summary.results.get(SlotGame.ResultType.PUSH));
            assertEquals(13, summary.results.get(SlotGame.ResultType.LOSS));
            assertEquals(13_000, summary.totalPayout);
            assertEquals(6, summary.classes.get(SlotGame.Classification.TWO_SELECTED));
            assertEquals(6, summary.classes.get(SlotGame.Classification.ONE_SELECTED_MATCHING_PAIR));
        }
    }

    @Test void dreadAdmiralAllTwentySevenOutcomesMatchItsExactRtpTable() {
        for (SlotGame.Symbol selection : SlotGame.Symbol.values()) {
            Summary summary = enumerate(SlotMachineTier.DREAD_ADMIRAL, selection);
            assertEquals(1, summary.results.get(SlotGame.ResultType.JACKPOT));
            assertEquals(12, summary.results.get(SlotGame.ResultType.WIN));
            assertEquals(6, summary.results.get(SlotGame.ResultType.PUSH));
            assertEquals(8, summary.results.get(SlotGame.ResultType.LOSS));
            assertEquals(260_000, summary.totalPayout);
            assertEquals(2, count(summary, SlotGame.Classification.TRIPLE_PUSH,
                    SlotGame.Classification.TRIPLE_UNSELECTED));
            assertEquals(6, summary.classes.get(SlotGame.Classification.NO_SELECTED_MIXED));
        }
    }

    @Test void orderIndependentExamplesClassifyCorrectly() {
        BigDecimal wager = SlotMachineTier.SKULLJACK.defaultWager();
        assertEquals(SlotGame.Classification.TWO_SELECTED,
                evaluate(SlotMachineTier.SKULLJACK, wager, BET, SlotGame.Symbol.DOUBLOON, BET).classification());
        assertEquals(SlotGame.Classification.TWO_SELECTED,
                evaluate(SlotMachineTier.SKULLJACK, wager, SlotGame.Symbol.DOUBLOON, BET, BET).classification());
        assertEquals(SlotGame.Classification.ONE_SELECTED_MATCHING_PAIR,
                evaluate(SlotMachineTier.SKULLJACK, wager, BET, SlotGame.Symbol.PARROT,
                        SlotGame.Symbol.PARROT).classification());
        assertEquals(SlotGame.Classification.ONE_EACH,
                evaluate(SlotMachineTier.DREAD_ADMIRAL, new BigDecimal("10000"), BET,
                        SlotGame.Symbol.DOUBLOON, SlotGame.Symbol.PARROT).classification());
    }

    @Test void threeMillionSpinSimulationConvergesToSpecifiedRatesAndRtp() {
        simulate(SlotMachineTier.LUCKY_BONES, 11L, null, null, null);
        simulate(SlotMachineTier.SKULLJACK, 22L, 13.0 / 27.0, 1.0 / 27.0, 13.0 / 27.0);
        simulate(SlotMachineTier.DREAD_ADMIRAL, 33L, 13.0 / 27.0, 6.0 / 27.0, 8.0 / 27.0);
    }

    private Summary enumerate(SlotMachineTier tier, SlotGame.Symbol selection) {
        Summary summary = new Summary();
        for (SlotGame.Symbol first : SlotGame.Symbol.values())
            for (SlotGame.Symbol second : SlotGame.Symbol.values())
                for (SlotGame.Symbol third : SlotGame.Symbol.values())
                    summary.add(game.evaluate(tier, selection, tier.defaultWager(), List.of(first, second, third)));
        assertEquals(27, summary.count);
        return summary;
    }

    private SlotGame.Outcome evaluate(SlotMachineTier tier, BigDecimal wager, SlotGame.Symbol... reels) {
        return game.evaluate(tier, BET, wager, List.of(reels));
    }

    private static int count(Summary summary, SlotGame.Classification first, SlotGame.Classification second) {
        return summary.classes.get(first) + summary.classes.get(second);
    }

    private void simulate(SlotMachineTier tier, long seed, Double expectedProfit,
                          Double expectedPush, Double expectedLoss) {
        final int spins = 1_000_000;
        Random random = new Random(seed);
        long payout = 0; int profit = 0, push = 0, loss = 0;
        BigDecimal wager = tier.defaultWager();
        for (int index = 0; index < spins; index++) {
            SlotGame.Outcome outcome = game.spin(tier, BET, wager, random);
            payout += outcome.payoutValue().longValueExact();
            int comparison = outcome.payoutValue().compareTo(wager);
            if (comparison > 0) profit++; else if (comparison == 0) push++; else loss++;
        }
        double observedRtp = payout / (wager.doubleValue() * spins);
        assertTrue(Math.abs(observedRtp - 26.0 / 27.0) < .015,
                tier + " RTP was " + observedRtp);
        if (expectedProfit != null) {
            assertTrue(Math.abs(profit / (double) spins - expectedProfit) < .002);
            assertTrue(Math.abs(push / (double) spins - expectedPush) < .002);
            assertTrue(Math.abs(loss / (double) spins - expectedLoss) < .002);
        }
    }

    private static final class Summary {
        private final Map<SlotGame.ResultType,Integer> results = zeroes(SlotGame.ResultType.class);
        private final Map<SlotGame.Classification,Integer> classes = zeroes(SlotGame.Classification.class);
        private int count; private long totalPayout;
        private void add(SlotGame.Outcome outcome) {
            count++; totalPayout += outcome.payoutValue().longValueExact();
            results.compute(outcome.resultType(), (ignored, value) -> value + 1);
            classes.compute(outcome.classification(), (ignored, value) -> value + 1);
        }
        private static <E extends Enum<E>> Map<E,Integer> zeroes(Class<E> type) {
            Map<E,Integer> values = new EnumMap<>(type);
            for (E value : type.getEnumConstants()) values.put(value, 0);
            return values;
        }
    }

    private static final class CountingRandom extends Random {
        private final int[] values; private int index; private int calls;
        private CountingRandom(int... values) { this.values = values; }
        @Override public int nextInt(int bound) { calls++; return values[index++] % bound; }
    }
}
