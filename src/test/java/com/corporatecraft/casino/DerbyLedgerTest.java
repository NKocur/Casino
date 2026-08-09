package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class DerbyLedgerTest {
    @TempDir Path temporaryDirectory;

    @Test void venueLocationAndFacingPersist() throws Exception {
        UUID world=UUID.randomUUID();
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+temporaryDirectory.resolve("venue.db"))){
            ledger.addDerbyVenue(world,8,70,12,180);
            CasinoLedger.DerbyVenue venue=ledger.findDerbyVenue(world,8,70,12);
            assertNotNull(venue);assertEquals(180f,venue.yaw());assertEquals(1,ledger.derbyVenues().size());
            ledger.removeDerbyVenue(venue);assertNull(ledger.findDerbyVenue(world,8,70,12));
        }
    }

    @Test void resolvedWinningBetQueuesDoubloonsAtomically() throws Exception {
        UUID round=UUID.randomUUID(),player=UUID.randomUUID();
        DerbyGame game=new DerbyGame(new BigDecimal("5"),BigDecimal.TEN);
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+temporaryDirectory.resolve("payout.db"))){
            ledger.recordDerbyBet(round,player,DerbyGame.Horse.EMERALD_PRIVATEER,new BigDecimal("50"));
            assertEquals(1,ledger.openDerbyBets().size());
            assertEquals(java.util.List.of(player),ledger.resolveDerbyRound(round,DerbyGame.Horse.EMERALD_PRIVATEER,game));
            assertEquals(25,ledger.takePending(player));assertTrue(ledger.openDerbyBets().isEmpty());
        }
    }

    @Test void interruptedBetRemainsRefundableUntilMarked() throws Exception {
        UUID round=UUID.randomUUID(),player=UUID.randomUUID();
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+temporaryDirectory.resolve("refund.db"))){
            ledger.recordDerbyBet(round,player,DerbyGame.Horse.CURSED_KRAKEN,new BigDecimal("100"));
            CasinoLedger.DerbyBet bet=ledger.openDerbyBets().getFirst();assertEquals(new BigDecimal("100"),bet.wager());
            ledger.markDerbyBetRefunded(bet);assertTrue(ledger.openDerbyBets().isEmpty());
        }
    }
}
