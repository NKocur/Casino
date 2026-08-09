package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CasinoLedgerTest {
    @TempDir Path temporaryDirectory;

    @Test void recordsAndRecoversPendingCoinPayout() throws Exception {
        UUID player = UUID.randomUUID();
        SlotGame.Outcome outcome = new SlotGame().evaluate(SlotMachineTier.DREAD_ADMIRAL,
                SlotGame.Symbol.SKULL, new BigDecimal("10000"), List.of(
                        SlotGame.Symbol.SKULL, SlotGame.Symbol.SKULL, SlotGame.Symbol.SKULL));
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:" + temporaryDirectory.resolve("casino.db"))) {
            ledger.recordSpin(player, SlotMachineTier.DREAD_ADMIRAL, SlotGame.Symbol.SKULL,
                    new BigDecimal("10000"), outcome);
            assertEquals(64, ledger.takePending(player));
            assertEquals(0, ledger.takePending(player));
        }
    }

    @Test void slotTierAndFacingPersistWithEachMachine() throws Exception {
        UUID world = UUID.randomUUID();
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:"
                + temporaryDirectory.resolve("slot-tier.db"))) {
            ledger.addMachine(world, 3, 65, 7, SlotMachineTier.DREAD_ADMIRAL, 270);
            CasinoLedger.Machine machine = ledger.findMachine(world, 3, 65, 7);
            assertNotNull(machine);
            assertEquals(SlotMachineTier.DREAD_ADMIRAL, machine.tier());
            assertEquals(270f, machine.yaw());
        }
    }

    @Test void legacySlotRowsMigrateToSkulljackWithoutBeingLost() throws Exception {
        UUID world = UUID.randomUUID();
        Path database = temporaryDirectory.resolve("legacy-slot.db");
        String url = "jdbc:sqlite:" + database;
        try (var connection = DriverManager.getConnection(url); var statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE casino_machines (
                    world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                    PRIMARY KEY(world_uuid,x,y,z))
                    """);
            statement.executeUpdate("INSERT INTO casino_machines VALUES('" + world + "',1,64,2)");
        }
        try (CasinoLedger ledger = new CasinoLedger(url)) {
            CasinoLedger.Machine migrated = ledger.findMachine(world, 1, 64, 2);
            assertNotNull(migrated);
            assertEquals(SlotMachineTier.SKULLJACK, migrated.tier());
        }
    }

    @Test void storesBothRouletteCellsAndRemovesThemAsOneTable() throws Exception {
        UUID world = UUID.randomUUID();
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:" + temporaryDirectory.resolve("roulette.db"))) {
            ledger.addRouletteTable(world, 10, 64, 20, 11, 64, 20, 180);
            CasinoLedger.RouletteTable fromSecondHalf = ledger.findRouletteTable(world, 11, 64, 20);
            assertNotNull(fromSecondHalf);
            assertEquals(10, fromSecondHalf.x());
            assertEquals(2, ledger.removeRouletteTable(fromSecondHalf).size());
            assertNull(ledger.findRouletteTable(world, 10, 64, 20));
            assertNull(ledger.findRouletteTable(world, 11, 64, 20));
        }
    }

    @Test void roulettePayoutUsesCrashSafePendingLedger() throws Exception {
        UUID player = UUID.randomUUID();
        RouletteGame.Outcome outcome = new RouletteGame.Outcome(7, RouletteGame.Color.RUBY, true,
                new BigDecimal("2"), 20, new BigDecimal("200"));
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:" + temporaryDirectory.resolve("payout.db"))) {
            ledger.recordRouletteSpin(player, RouletteGame.Bet.outside(RouletteGame.BetType.RUBY),
                    new BigDecimal("100"), outcome);
            assertEquals(20, ledger.takePending(player));
        }
    }

    @Test void blackjackTableMapsBothCellsToOneOrigin() throws Exception {
        UUID world=UUID.randomUUID();
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+temporaryDirectory.resolve("blackjack-table.db"))){
            ledger.addBlackjackTable(world,4,70,8,5,70,8,180);
            CasinoLedger.BlackjackTable table=ledger.findBlackjackTable(world,5,70,8);
            assertNotNull(table);assertEquals(4,table.x());assertEquals(2,ledger.removeBlackjackTable(table).size());
            assertNull(ledger.findBlackjackTable(world,4,70,8));
        }
    }

    @Test void unfinishedBlackjackWagerCanBeRecovered() throws Exception {
        UUID player=UUID.randomUUID();
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+temporaryDirectory.resolve("blackjack-refund.db"))){
            ledger.startBlackjackRound(player,new BigDecimal("50"));
            assertEquals(new BigDecimal("50"),ledger.abandonedBlackjackWager(player));
            ledger.markBlackjackRefunded(player);
            assertEquals(BigDecimal.ZERO,ledger.abandonedBlackjackWager(player));
        }
    }

    @Test void casinoWarTableMapsBothCellsToOneOrigin() throws Exception {
        UUID world = UUID.randomUUID();
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:"
                + temporaryDirectory.resolve("war-table.db"))) {
            ledger.addWarTable(world, 12, 70, 18, 13, 70, 18, 90);
            CasinoLedger.WarTable table = ledger.findWarTable(world, 13, 70, 18);
            assertNotNull(table);
            assertEquals(12, table.x());
            assertEquals(2, ledger.removeWarTable(table).size());
            assertNull(ledger.findWarTable(world, 12, 70, 18));
        }
    }

    @Test void unfinishedCasinoWarWagersIncludeMainTieAndWarCharges() throws Exception {
        UUID player = UUID.randomUUID();
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:"
                + temporaryDirectory.resolve("war-refund.db"))) {
            UUID round = ledger.startWarRound(player, new BigDecimal("50"), new BigDecimal("50"));
            ledger.addWarWager(round, new BigDecimal("50"));
            assertEquals(new BigDecimal("150"), ledger.abandonedWarWager(player));
            ledger.markWarRefunded(player);
            assertEquals(BigDecimal.ZERO, ledger.abandonedWarWager(player));
        }
    }

    @Test void resolvedCasinoWarRoundQueuesItsDoubloonPayoutAtomically() throws Exception {
        UUID player = UUID.randomUUID();
        CasinoWarGame game = new CasinoWarGame();
        CasinoWarGame.Round hand = game.dealFromDeck(List.of(
                new BlackjackGame.Card(BlackjackGame.Rank.ACE, BlackjackGame.Suit.SPADES),
                new BlackjackGame.Card(BlackjackGame.Rank.KING, BlackjackGame.Suit.HEARTS)));
        CasinoWarGame.Settlement settlement = game.settle(hand, CasinoWarGame.WAGER, BigDecimal.ZERO);
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:"
                + temporaryDirectory.resolve("war-payout.db"))) {
            UUID round = ledger.startWarRound(player, CasinoWarGame.WAGER, BigDecimal.ZERO);
            ledger.resolveWarRound(round, hand, CasinoWarGame.WAGER, BigDecimal.ZERO,
                    BigDecimal.ZERO, settlement);
            assertEquals(4, ledger.takePending(player));
            assertEquals(BigDecimal.ZERO, ledger.abandonedWarWager(player));
        }
    }

    @Test void exchangeClerkLocationAndFacingPersist() throws Exception {
        UUID world = UUID.randomUUID();
        try (CasinoLedger ledger = new CasinoLedger("jdbc:sqlite:"
                + temporaryDirectory.resolve("exchange-clerk.db"))) {
            ledger.addExchangeClerk(world, 14, 70, -3, 180);
            CasinoLedger.ExchangeClerk clerk = ledger.findExchangeClerk(world, 14, 70, -3);
            assertNotNull(clerk);
            assertEquals(180f, clerk.yaw());
            assertEquals(1, ledger.exchangeClerks().size());
            assertEquals(1, ledger.exchangeClerks(world).size());
            ledger.removeExchangeClerk(clerk);
            assertNull(ledger.findExchangeClerk(world, 14, 70, -3));
        }
    }
}
