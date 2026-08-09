package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CoinTossLedgerTest {
    @TempDir Path directory;

    @Test void bothMachineCellsResolveToOneOriginAndRemoveTogether() throws Exception {
        UUID world=UUID.randomUUID();
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+directory.resolve("cells.db"))){
            ledger.addCoinTossMachine(world,4,65,9,180);
            CasinoLedger.CoinTossMachine top=ledger.findCoinTossMachine(world,4,66,9);
            assertNotNull(top);assertEquals(65,top.y());assertEquals(180f,top.yaw());
            assertEquals(2,ledger.removeCoinTossMachine(top).size());assertNull(ledger.findCoinTossMachine(world,4,65,9));
        }
    }

    @Test void winningTossQueuesExactlyFourDoubloons() throws Exception {
        UUID player=UUID.randomUUID();CoinTossGame game=new CoinTossGame();
        CoinTossGame.Outcome outcome=game.toss(CoinTossGame.Side.HEADS,new java.util.Random(){@Override public boolean nextBoolean(){return true;}});
        try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+directory.resolve("payout.db"))){
            ledger.recordCoinToss(player,CoinTossGame.WAGER,outcome);assertEquals(4,ledger.takePending(player));
        }
    }
}
