package com.corporatecraft.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BoatmanLedgerTest {
    @TempDir Path directory;
    @Test void destinationsPersistRenameAndRemove()throws Exception{UUID id=UUID.randomUUID(),world=UUID.randomUUID();try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+directory.resolve("boatmen.db"))){ledger.addBoatman(id,"Casino Dock",world,4,65,8,180,2.5,65,8.5,90);CasinoLedger.Boatman b=ledger.findBoatman(world,4,65,8);assertNotNull(b);assertEquals(id,b.id());assertEquals(2.5,b.arrivalX());ledger.renameBoatman(id,"Harbor Dock");assertEquals("Harbor Dock",ledger.findBoatman(id).name());assertEquals(1,ledger.boatmen(world).size());ledger.removeBoatman(id);assertNull(ledger.findBoatman(id));}}
    @Test void successfulTripsAreAuditable()throws Exception{UUID a=UUID.randomUUID(),b=UUID.randomUUID(),player=UUID.randomUUID(),world=UUID.randomUUID();try(CasinoLedger ledger=new CasinoLedger("jdbc:sqlite:"+directory.resolve("trips.db"))){ledger.addBoatman(a,"A",world,1,64,1,0,0,64,0,0);ledger.addBoatman(b,"B",world,2,64,2,0,3,64,3,0);ledger.recordBoatmanTrip(player,a,b,new BigDecimal("100"));try(var c=java.sql.DriverManager.getConnection("jdbc:sqlite:"+directory.resolve("trips.db"));var s=c.createStatement();var r=s.executeQuery("SELECT fare FROM boatman_trips")){assertTrue(r.next());assertEquals("100",r.getString(1));}}}
}
