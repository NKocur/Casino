package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** Owns the single global scheduled Derby round shared by every wall venue. */
final class DerbyController {
    private static final int BETTING_WARNING_SECONDS = 60;
    enum Phase { BETTING, LOCKED, RACING }
    record Bet(DerbyGame.Horse horse, BigDecimal wager) { }

    private final CasinoPlugin plugin;
    private final CasinoLedger ledger;
    private final VaultEconomyGateway economy;
    private final PayoutService payouts;
    private final DerbyRig rig;
    private final DerbyGame game;
    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Bet> bets = new HashMap<>();
    private final int intervalSeconds, lockSeconds, raceSeconds;
    private UUID round = UUID.randomUUID();
    private int untilRace;
    private int racingRemaining;
    private DerbyGame.Horse winner;
    private BukkitTask ticker;

    DerbyController(CasinoPlugin plugin, CasinoLedger ledger, VaultEconomyGateway economy,
                    PayoutService payouts, DerbyRig rig) throws SQLException, ReflectiveOperationException {
        this.plugin=plugin;this.ledger=ledger;this.economy=economy;this.payouts=payouts;this.rig=rig;
        game = new DerbyGame(decimal("derby-win-multiplier","5"), decimal("physical-coin-value","50"),
                CoinPayout.configuredMax(plugin));
        intervalSeconds=Math.max(60,plugin.getConfig().getInt("derby-race-interval-seconds",600));
        lockSeconds=Math.max(5,Math.min(intervalSeconds-5,plugin.getConfig().getInt("derby-betting-lock-seconds",30)));
        raceSeconds=Math.max(5,plugin.getConfig().getInt("derby-race-duration-seconds",15));
        untilRace=intervalSeconds;
        refundInterruptedBets();
    }

    void start() { ticker=plugin.getServer().getScheduler().runTaskTimer(plugin,this::tick,20L,20L); }
    Phase phase(){return racingRemaining>0?Phase.RACING:untilRace<=lockSeconds?Phase.LOCKED:Phase.BETTING;}
    int secondsRemaining(){return phase()==Phase.RACING?racingRemaining:untilRace;}
    Bet bet(UUID player){return bets.get(player);}
    UUID round(){return round;}

    boolean startEarly() {
        if (phase() == Phase.RACING) return false;
        untilRace = 0;
        broadcast("&eAn administrator has called the Wall Derby early. Betting is now closed!");
        startRace();
        return true;
    }

    String placeBet(Player player, DerbyGame.Horse horse, BigDecimal wager) {
        if(phase()!=Phase.BETTING)return "Betting is closed for this race.";
        if(bets.containsKey(player.getUniqueId()))return "You already placed a bet in this race.";
        try{
            VaultEconomyGateway.Result charge=economy.withdraw(player,wager.doubleValue());
            if(!charge.successful())return "Bet rejected: "+safe(charge.error());
            try{ledger.recordDerbyBet(round,player.getUniqueId(),horse,wager);}
            catch(SQLException exception){economy.deposit(player,wager.doubleValue());throw exception;}
            bets.put(player.getUniqueId(),new Bet(horse,wager));
            return null;
        }catch(SQLException|ReflectiveOperationException exception){plugin.report(player,"The Derby bet could not be placed safely.",exception);return "The bet could not be placed.";}
    }

    void shutdown() {
        if(ticker!=null)ticker.cancel();
        try{refundInterruptedBets();}catch(SQLException|ReflectiveOperationException exception){
            plugin.getLogger().severe("Could not refund open Derby bets: "+exception.getMessage());}
    }

    private void tick() {
        if(racingRemaining>0){if(--racingRemaining==0)finishRace();return;}
        untilRace--;
        if(untilRace==lockSeconds+BETTING_WARNING_SECONDS)
            broadcast("&6Blackwake Wall Derby betting closes in &e60 seconds&6! Place your bets now.");
        if(untilRace==lockSeconds)broadcast("&eWall Derby betting is now closed! Race begins in &f"+lockSeconds+" seconds&e.");
        if(untilRace<=0)startRace();
    }

    private void startRace() {
        winner=game.chooseWinner(random);racingRemaining=raceSeconds;
        broadcast("&6The Blackwake Wall Derby has begun!");
        try{for(CasinoLedger.DerbyVenue venue:ledger.derbyVenues()){
            World world=plugin.getServer().getWorld(venue.world());if(world==null)continue;
            Block center=world.getBlockAt(venue.x(),venue.y(),venue.z());
            rig.race(center,venue.yaw(),winner,raceSeconds*20,random);
        }}catch(SQLException exception){plugin.getLogger().severe("Could not animate Derby venues: "+exception.getMessage());}
    }

    private void finishRace() {
        try{
            List<UUID> winningPlayers=ledger.resolveDerbyRound(round,winner,game);
            broadcast("&6Derby winner: &e"+winner.displayName()+"&6! Winning bets pay physical doubloons.");
            for(UUID id:winningPlayers){Player player=plugin.getServer().getPlayer(id);if(player!=null&&player.isOnline())payouts.deliverPending(player);}
            for(CasinoLedger.DerbyVenue venue:ledger.derbyVenues()){
                World world=plugin.getServer().getWorld(venue.world());if(world!=null)rig.reset(world.getBlockAt(venue.x(),venue.y(),venue.z()),venue.yaw());}
        }catch(SQLException exception){
            plugin.getLogger().severe("Could not settle Derby round "+round+"; retrying: "+exception.getMessage());
            racingRemaining=1; return;
        }
        bets.clear();round=UUID.randomUUID();winner=null;untilRace=intervalSeconds;
    }

    private void refundInterruptedBets() throws SQLException, ReflectiveOperationException {
        for(CasinoLedger.DerbyBet bet:ledger.openDerbyBets()){
            VaultEconomyGateway.Result result=economy.deposit(Bukkit.getOfflinePlayer(bet.player()),bet.wager().doubleValue());
            if(result.successful())ledger.markDerbyBetRefunded(bet);
        }
        bets.clear();
    }
    private BigDecimal decimal(String path,String fallback){return new BigDecimal(plugin.getConfig().getString(path,fallback));}
    private void broadcast(String message){if(plugin.getConfig().getBoolean("derby-broadcasts",true))Bukkit.broadcastMessage(CasinoPlugin.color(message));}
    private static String safe(String value){return value==null||value.isBlank()?"insufficient funds":value;}
}
