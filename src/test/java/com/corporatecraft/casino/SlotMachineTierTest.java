package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SlotMachineTierTest {
    @Test void defaultStakeBandsNeverOverlap() {
        Set<BigDecimal> seen = new HashSet<>();
        for (SlotMachineTier tier : SlotMachineTier.values()) {
            for (BigDecimal wager : tier.defaultWagers()) assertTrue(seen.add(wager), tier + " overlaps at " + wager);
        }
    }

    @Test void tiersAreStrictlyOrderedLowThenMidThenHigh() {
        assertTrue(SlotMachineTier.LUCKY_BONES.defaultWagers().stream().allMatch(value ->
                value.compareTo(SlotMachineTier.SKULLJACK.defaultWagers().getFirst()) < 0));
        assertTrue(SlotMachineTier.SKULLJACK.defaultWagers().stream().allMatch(value ->
                value.compareTo(SlotMachineTier.DREAD_ADMIRAL.defaultWagers().getFirst()) < 0));
    }

    @Test void commandAliasesResolveToTheExpectedTier() {
        assertEquals(SlotMachineTier.LUCKY_BONES, SlotMachineTier.parse("luckybones").orElseThrow());
        assertEquals(SlotMachineTier.SKULLJACK, SlotMachineTier.parse("machine").orElseThrow());
        assertEquals(SlotMachineTier.DREAD_ADMIRAL, SlotMachineTier.parse("kraken").orElseThrow());
    }
}
