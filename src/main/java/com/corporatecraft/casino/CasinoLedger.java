package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.UUID;

final class CasinoLedger implements AutoCloseable {
    private final Connection connection;

    CasinoLedger(String jdbcUrl) throws SQLException {
        connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS casino_machines (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        machine_type TEXT NOT NULL DEFAULT 'SKULLJACK', yaw REAL NOT NULL DEFAULT 0,
                        PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS casino_spins (
                        spin_id TEXT PRIMARY KEY, player_uuid TEXT NOT NULL, selection TEXT NOT NULL,
                        wager TEXT NOT NULL, reels TEXT NOT NULL, multiplier TEXT NOT NULL,
                        coin_payout INTEGER NOT NULL, created_at TEXT NOT NULL,
                        machine_type TEXT NOT NULL DEFAULT 'SKULLJACK'
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS pending_coin_payouts (
                        player_uuid TEXT PRIMARY KEY, amount INTEGER NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS roulette_cells (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        origin_x INTEGER NOT NULL, origin_y INTEGER NOT NULL, origin_z INTEGER NOT NULL,
                        yaw REAL NOT NULL,
                        PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS roulette_spins (
                        spin_id TEXT PRIMARY KEY, player_uuid TEXT NOT NULL, bet_type TEXT NOT NULL,
                        bet_number INTEGER NOT NULL, wager TEXT NOT NULL, result_number INTEGER NOT NULL,
                        result_color TEXT NOT NULL, multiplier TEXT NOT NULL, coin_payout INTEGER NOT NULL,
                        created_at TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS coin_toss_cells (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        origin_x INTEGER NOT NULL, origin_y INTEGER NOT NULL, origin_z INTEGER NOT NULL,
                        yaw REAL NOT NULL,
                        PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS coin_toss_spins (
                        spin_id TEXT PRIMARY KEY, player_uuid TEXT NOT NULL, selection TEXT NOT NULL,
                        result TEXT NOT NULL, wager TEXT NOT NULL, multiplier TEXT NOT NULL,
                        coin_payout INTEGER NOT NULL, created_at TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS blackjack_cells (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        origin_x INTEGER NOT NULL, origin_y INTEGER NOT NULL, origin_z INTEGER NOT NULL,
                        yaw REAL NOT NULL,
                        PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS blackjack_rounds (
                        round_id TEXT PRIMARY KEY, player_uuid TEXT NOT NULL, wager TEXT NOT NULL,
                        result TEXT NOT NULL, player_hand TEXT NOT NULL, dealer_hand TEXT NOT NULL,
                        multiplier TEXT NOT NULL, coin_payout INTEGER NOT NULL,
                        created_at TEXT NOT NULL, resolved_at TEXT
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS casino_war_cells (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        origin_x INTEGER NOT NULL, origin_y INTEGER NOT NULL, origin_z INTEGER NOT NULL,
                        yaw REAL NOT NULL,
                        PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS casino_war_rounds (
                        round_id TEXT PRIMARY KEY, player_uuid TEXT NOT NULL,
                        main_wager TEXT NOT NULL, tie_wager TEXT NOT NULL, war_wager TEXT NOT NULL,
                        result TEXT NOT NULL, opening_cards TEXT NOT NULL, war_cards TEXT NOT NULL,
                        payout_value TEXT NOT NULL, coin_payout INTEGER NOT NULL,
                        created_at TEXT NOT NULL, resolved_at TEXT
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS derby_venues (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        yaw REAL NOT NULL, PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS exchange_clerks (
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        yaw REAL NOT NULL, PRIMARY KEY(world_uuid, x, y, z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS boatmen (
                        boatman_id TEXT PRIMARY KEY, name TEXT NOT NULL,
                        world_uuid TEXT NOT NULL, x INTEGER NOT NULL, y INTEGER NOT NULL, z INTEGER NOT NULL,
                        yaw REAL NOT NULL, arrival_x REAL NOT NULL, arrival_y REAL NOT NULL,
                        arrival_z REAL NOT NULL, arrival_yaw REAL NOT NULL,
                        UNIQUE(world_uuid,x,y,z)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS boatman_trips (
                        trip_id TEXT PRIMARY KEY, player_uuid TEXT NOT NULL,
                        source_id TEXT NOT NULL, destination_id TEXT NOT NULL,
                        fare TEXT NOT NULL, created_at TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS derby_bets (
                        round_id TEXT NOT NULL, player_uuid TEXT NOT NULL, horse TEXT NOT NULL,
                        wager TEXT NOT NULL, result TEXT NOT NULL DEFAULT 'ACTIVE', winner TEXT,
                        multiplier TEXT NOT NULL DEFAULT '0', coin_payout INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT NOT NULL, resolved_at TEXT,
                        PRIMARY KEY(round_id, player_uuid)
                    )
                    """);
        }
        ensureColumn("casino_machines", "machine_type", "TEXT NOT NULL DEFAULT 'SKULLJACK'");
        ensureColumn("casino_machines", "yaw", "REAL NOT NULL DEFAULT 0");
        ensureColumn("casino_spins", "machine_type", "TEXT NOT NULL DEFAULT 'SKULLJACK'");
        ensureColumn("roulette_spins", "bet_numbers", "TEXT NOT NULL DEFAULT ''");
    }

    synchronized void addMachine(UUID world, int x, int y, int z) throws SQLException {
        addMachine(world, x, y, z, SlotMachineTier.SKULLJACK, 0);
    }

    synchronized void addMachine(UUID world, int x, int y, int z, SlotMachineTier tier, float yaw) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR IGNORE INTO casino_machines(world_uuid,x,y,z,machine_type,yaw) VALUES(?,?,?,?,?,?)")) {
            location(statement, world, x, y, z);
            statement.setString(5, tier.name());
            statement.setFloat(6, yaw);
            statement.executeUpdate();
        }
    }

    synchronized boolean isMachine(UUID world, int x, int y, int z) throws SQLException {
        return findMachine(world, x, y, z) != null;
    }

    synchronized Machine findMachine(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT machine_type,yaw FROM casino_machines WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) return null;
                SlotMachineTier tier;
                try { tier = SlotMachineTier.valueOf(results.getString(1)); }
                catch (IllegalArgumentException | NullPointerException ignored) { tier = SlotMachineTier.SKULLJACK; }
                return new Machine(world, x, y, z, tier, results.getFloat(2));
            }
        }
    }

    synchronized void removeMachine(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM casino_machines WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z); statement.executeUpdate();
        }
    }

    synchronized UUID recordSpin(UUID player, SlotGame.Symbol selection, BigDecimal wager,
                                 SlotGame.Outcome outcome) throws SQLException {
        return recordSpin(player, SlotMachineTier.SKULLJACK, selection, wager, outcome);
    }

    synchronized UUID recordSpin(UUID player, SlotMachineTier tier, SlotGame.Symbol selection, BigDecimal wager,
                                 SlotGame.Outcome outcome) throws SQLException {
        UUID spinId = UUID.randomUUID();
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO casino_spins(spin_id,player_uuid,selection,wager,reels,multiplier,
                    coin_payout,created_at,machine_type) VALUES(?,?,?,?,?,?,?,?,?)
                    """)) {
                statement.setString(1, spinId.toString());
                statement.setString(2, player.toString());
                statement.setString(3, selection.name());
                statement.setString(4, wager.stripTrailingZeros().toPlainString());
                statement.setString(5, outcome.reels().stream().map(Enum::name).collect(java.util.stream.Collectors.joining(",")));
                statement.setString(6, outcome.multiplier().stripTrailingZeros().toPlainString());
                statement.setInt(7, outcome.coinCount());
                statement.setString(8, Instant.now().toString());
                statement.setString(9, tier.name());
                statement.executeUpdate();
            }
            if (outcome.coinCount() > 0) addPending(player, outcome.coinCount());
            connection.commit();
            return spinId;
        } catch (SQLException exception) {
            connection.rollback();
            throw exception;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    synchronized void addRouletteTable(UUID world, int originX, int originY, int originZ,
                                       int secondX, int secondY, int secondZ, float yaw) throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO roulette_cells VALUES(?,?,?,?,?,?,?,?)")) {
            rouletteCell(statement, world, originX, originY, originZ, originX, originY, originZ, yaw);
            statement.executeUpdate();
            rouletteCell(statement, world, secondX, secondY, secondZ, originX, originY, originZ, yaw);
            statement.executeUpdate();
            connection.commit();
        } catch (SQLException exception) {
            connection.rollback();
            throw exception;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    synchronized RouletteTable findRouletteTable(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT origin_x,origin_y,origin_z,yaw FROM roulette_cells WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? new RouletteTable(world, results.getInt(1), results.getInt(2),
                        results.getInt(3), results.getFloat(4)) : null;
            }
        }
    }

    synchronized java.util.List<TableCell> removeRouletteTable(RouletteTable table) throws SQLException {
        java.util.List<TableCell> cells = new java.util.ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT x,y,z FROM roulette_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(select, table.world(), table.x(), table.y(), table.z());
            try (ResultSet results = select.executeQuery()) {
                while (results.next()) cells.add(new TableCell(results.getInt(1), results.getInt(2), results.getInt(3)));
            }
        }
        try (PreparedStatement delete = connection.prepareStatement("""
                DELETE FROM roulette_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(delete, table.world(), table.x(), table.y(), table.z());
            delete.executeUpdate();
        }
        return java.util.List.copyOf(cells);
    }

    synchronized UUID recordRouletteSpin(UUID player, RouletteGame.Bet bet, BigDecimal wager,
                                         RouletteGame.Outcome outcome) throws SQLException {
        UUID spinId = UUID.randomUUID();
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement(
                    """
                    INSERT INTO roulette_spins(spin_id,player_uuid,bet_type,bet_number,wager,
                    result_number,result_color,multiplier,coin_payout,created_at,bet_numbers)
                    VALUES(?,?,?,?,?,?,?,?,?,?,?)
                    """)) {
                statement.setString(1, spinId.toString());
                statement.setString(2, player.toString());
                statement.setString(3, bet.type().name());
                statement.setInt(4, bet.number());
                statement.setString(5, wager.stripTrailingZeros().toPlainString());
                statement.setInt(6, outcome.number());
                statement.setString(7, outcome.color().name());
                statement.setString(8, outcome.multiplier().stripTrailingZeros().toPlainString());
                statement.setInt(9, outcome.coinCount());
                statement.setString(10, Instant.now().toString());
                statement.setString(11, outcome == null ? "" : bet.numbers().stream().sorted()
                        .map(String::valueOf).collect(java.util.stream.Collectors.joining(",")));
                statement.executeUpdate();
            }
            if (outcome.coinCount() > 0) addPending(player, outcome.coinCount());
            connection.commit();
            return spinId;
        } catch (SQLException exception) {
            connection.rollback();
            throw exception;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    synchronized void addCoinTossMachine(UUID world, int x, int y, int z, float yaw) throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO coin_toss_cells VALUES(?,?,?,?,?,?,?,?)")) {
            tableCell(statement, world, x, y, z, x, y, z, yaw); statement.executeUpdate();
            tableCell(statement, world, x, y + 1, z, x, y, z, yaw); statement.executeUpdate();
            connection.commit();
        } catch (SQLException exception) { connection.rollback(); throw exception; }
        finally { connection.setAutoCommit(true); }
    }

    synchronized CoinTossMachine findCoinTossMachine(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT origin_x,origin_y,origin_z,yaw FROM coin_toss_cells WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? new CoinTossMachine(world, results.getInt(1), results.getInt(2),
                        results.getInt(3), results.getFloat(4)) : null;
            }
        }
    }

    synchronized java.util.List<TableCell> removeCoinTossMachine(CoinTossMachine machine) throws SQLException {
        java.util.List<TableCell> cells = new java.util.ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT x,y,z FROM coin_toss_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(select, machine.world(), machine.x(), machine.y(), machine.z());
            try (ResultSet results = select.executeQuery()) {
                while (results.next()) cells.add(new TableCell(results.getInt(1), results.getInt(2), results.getInt(3)));
            }
        }
        try (PreparedStatement delete = connection.prepareStatement("""
                DELETE FROM coin_toss_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(delete, machine.world(), machine.x(), machine.y(), machine.z()); delete.executeUpdate();
        }
        return java.util.List.copyOf(cells);
    }

    synchronized UUID recordCoinToss(UUID player, BigDecimal wager, CoinTossGame.Outcome outcome) throws SQLException {
        UUID spin = UUID.randomUUID(); connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO coin_toss_spins VALUES(?,?,?,?,?,?,?,?)")) {
                statement.setString(1, spin.toString()); statement.setString(2, player.toString());
                statement.setString(3, outcome.selection().name()); statement.setString(4, outcome.result().name());
                statement.setString(5, wager.stripTrailingZeros().toPlainString());
                statement.setString(6, outcome.multiplier().stripTrailingZeros().toPlainString());
                statement.setInt(7, outcome.coinCount()); statement.setString(8, Instant.now().toString());
                statement.executeUpdate();
            }
            if (outcome.coinCount() > 0) addPending(player, outcome.coinCount());
            connection.commit(); return spin;
        } catch (SQLException exception) { connection.rollback(); throw exception; }
        finally { connection.setAutoCommit(true); }
    }

    synchronized void addBlackjackTable(UUID world, int originX, int originY, int originZ,
                                        int secondX, int secondY, int secondZ, float yaw) throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO blackjack_cells VALUES(?,?,?,?,?,?,?,?)")) {
            tableCell(statement, world, originX, originY, originZ, originX, originY, originZ, yaw);
            statement.executeUpdate();
            tableCell(statement, world, secondX, secondY, secondZ, originX, originY, originZ, yaw);
            statement.executeUpdate();
            connection.commit();
        } catch (SQLException exception) {
            connection.rollback(); throw exception;
        } finally { connection.setAutoCommit(true); }
    }

    synchronized BlackjackTable findBlackjackTable(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT origin_x,origin_y,origin_z,yaw FROM blackjack_cells WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? new BlackjackTable(world, results.getInt(1), results.getInt(2),
                        results.getInt(3), results.getFloat(4)) : null;
            }
        }
    }

    synchronized java.util.List<TableCell> removeBlackjackTable(BlackjackTable table) throws SQLException {
        java.util.List<TableCell> cells = new java.util.ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT x,y,z FROM blackjack_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(select, table.world(), table.x(), table.y(), table.z());
            try (ResultSet results = select.executeQuery()) {
                while (results.next()) cells.add(new TableCell(results.getInt(1), results.getInt(2), results.getInt(3)));
            }
        }
        try (PreparedStatement delete = connection.prepareStatement("""
                DELETE FROM blackjack_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(delete, table.world(), table.x(), table.y(), table.z()); delete.executeUpdate();
        }
        return java.util.List.copyOf(cells);
    }

    synchronized UUID startBlackjackRound(UUID player, BigDecimal wager) throws SQLException {
        UUID round = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO blackjack_rounds VALUES(?,?,?,'ACTIVE','','','0',0,?,NULL)")) {
            statement.setString(1, round.toString()); statement.setString(2, player.toString());
            statement.setString(3, wager.stripTrailingZeros().toPlainString());
            statement.setString(4, Instant.now().toString()); statement.executeUpdate();
        }
        return round;
    }

    synchronized void updateBlackjackWager(UUID round, BigDecimal wager) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE blackjack_rounds SET wager=? WHERE round_id=? AND result='ACTIVE'")) {
            statement.setString(1, wager.stripTrailingZeros().toPlainString()); statement.setString(2, round.toString());
            if (statement.executeUpdate() != 1) throw new SQLException("Blackjack round is not active");
        }
    }

    synchronized void resolveBlackjackRound(UUID round, BlackjackGame.Round hand, BigDecimal wager,
                                            BlackjackGame.Settlement settlement) throws SQLException {
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE blackjack_rounds SET wager=?,result=?,player_hand=?,dealer_hand=?,
                    multiplier=?,coin_payout=?,resolved_at=? WHERE round_id=? AND result='ACTIVE'
                    """)) {
                statement.setString(1, wager.stripTrailingZeros().toPlainString());
                statement.setString(2, hand.result().name());
                statement.setString(3, hand.playerHands().stream().map(CasinoLedger::encodeCards)
                        .collect(java.util.stream.Collectors.joining("|")));
                statement.setString(4, encodeCards(hand.dealerCards()));
                statement.setString(5, settlement.multiplier().stripTrailingZeros().toPlainString());
                statement.setInt(6, settlement.coinCount()); statement.setString(7, Instant.now().toString());
                statement.setString(8, round.toString());
                if (statement.executeUpdate() != 1) throw new SQLException("Blackjack round is not active");
            }
            UUID player = blackjackPlayer(round);
            if (settlement.coinCount() > 0) addPending(player, settlement.coinCount());
            connection.commit();
        } catch (SQLException exception) {
            connection.rollback(); throw exception;
        } finally { connection.setAutoCommit(true); }
    }

    synchronized BigDecimal abandonedBlackjackWager(UUID player) throws SQLException {
        BigDecimal total = BigDecimal.ZERO;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT wager FROM blackjack_rounds WHERE player_uuid=? AND result='ACTIVE'")) {
            statement.setString(1, player.toString());
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) total = total.add(new BigDecimal(results.getString(1)));
            }
        }
        return total;
    }

    synchronized void markBlackjackRefunded(UUID player) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE blackjack_rounds SET result='REFUNDED',resolved_at=?
                WHERE player_uuid=? AND result='ACTIVE'
                """)) {
            statement.setString(1, Instant.now().toString()); statement.setString(2, player.toString());
            statement.executeUpdate();
        }
    }

    synchronized void addWarTable(UUID world, int originX, int originY, int originZ,
                                  int secondX, int secondY, int secondZ, float yaw) throws SQLException {
        connection.setAutoCommit(false);
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO casino_war_cells VALUES(?,?,?,?,?,?,?,?)")) {
            tableCell(statement, world, originX, originY, originZ, originX, originY, originZ, yaw);
            statement.executeUpdate();
            tableCell(statement, world, secondX, secondY, secondZ, originX, originY, originZ, yaw);
            statement.executeUpdate();
            connection.commit();
        } catch (SQLException exception) {
            connection.rollback();
            throw exception;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    synchronized WarTable findWarTable(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT origin_x,origin_y,origin_z,yaw FROM casino_war_cells WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? new WarTable(world, results.getInt(1), results.getInt(2),
                        results.getInt(3), results.getFloat(4)) : null;
            }
        }
    }

    synchronized java.util.List<TableCell> removeWarTable(WarTable table) throws SQLException {
        java.util.List<TableCell> cells = new java.util.ArrayList<>();
        try (PreparedStatement select = connection.prepareStatement("""
                SELECT x,y,z FROM casino_war_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(select, table.world(), table.x(), table.y(), table.z());
            try (ResultSet results = select.executeQuery()) {
                while (results.next()) cells.add(new TableCell(results.getInt(1), results.getInt(2), results.getInt(3)));
            }
        }
        try (PreparedStatement delete = connection.prepareStatement("""
                DELETE FROM casino_war_cells
                WHERE world_uuid=? AND origin_x=? AND origin_y=? AND origin_z=?
                """)) {
            location(delete, table.world(), table.x(), table.y(), table.z());
            delete.executeUpdate();
        }
        return java.util.List.copyOf(cells);
    }

    synchronized UUID startWarRound(UUID player, BigDecimal mainWager, BigDecimal tieWager) throws SQLException {
        UUID round = UUID.randomUUID();
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO casino_war_rounds VALUES(?,?,?,?,?,'ACTIVE','','','0',0,?,NULL)")) {
            statement.setString(1, round.toString());
            statement.setString(2, player.toString());
            statement.setString(3, amount(mainWager));
            statement.setString(4, amount(tieWager));
            statement.setString(5, "0");
            statement.setString(6, Instant.now().toString());
            statement.executeUpdate();
        }
        return round;
    }

    synchronized void addWarWager(UUID round, BigDecimal warWager) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE casino_war_rounds SET war_wager=? WHERE round_id=? AND result='ACTIVE'")) {
            statement.setString(1, amount(warWager));
            statement.setString(2, round.toString());
            if (statement.executeUpdate() != 1) throw new SQLException("Casino War round is not active");
        }
    }

    synchronized void resolveWarRound(UUID roundId, CasinoWarGame.Round round,
                                      BigDecimal mainWager, BigDecimal tieWager, BigDecimal warWager,
                                      CasinoWarGame.Settlement settlement) throws SQLException {
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement("""
                    UPDATE casino_war_rounds SET main_wager=?,tie_wager=?,war_wager=?,result=?,
                    opening_cards=?,war_cards=?,payout_value=?,coin_payout=?,resolved_at=?
                    WHERE round_id=? AND result='ACTIVE'
                    """)) {
                statement.setString(1, amount(mainWager));
                statement.setString(2, amount(tieWager));
                statement.setString(3, amount(warWager));
                statement.setString(4, round.result().name());
                statement.setString(5, encodePair(round.playerOpening(), round.dealerOpening()));
                statement.setString(6, encodePair(round.playerWar(), round.dealerWar()));
                statement.setString(7, amount(settlement.prizeValue()));
                statement.setInt(8, settlement.coinCount());
                statement.setString(9, Instant.now().toString());
                statement.setString(10, roundId.toString());
                if (statement.executeUpdate() != 1) throw new SQLException("Casino War round is not active");
            }
            UUID player = warPlayer(roundId);
            if (settlement.coinCount() > 0) addPending(player, settlement.coinCount());
            connection.commit();
        } catch (SQLException exception) {
            connection.rollback();
            throw exception;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    synchronized BigDecimal abandonedWarWager(UUID player) throws SQLException {
        BigDecimal total = BigDecimal.ZERO;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT main_wager,tie_wager,war_wager FROM casino_war_rounds WHERE player_uuid=? AND result='ACTIVE'")) {
            statement.setString(1, player.toString());
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) {
                    total = total.add(new BigDecimal(results.getString(1)))
                            .add(new BigDecimal(results.getString(2)))
                            .add(new BigDecimal(results.getString(3)));
                }
            }
        }
        return total;
    }

    synchronized void markWarRefunded(UUID player) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE casino_war_rounds SET result='REFUNDED',resolved_at=?
                WHERE player_uuid=? AND result='ACTIVE'
                """)) {
            statement.setString(1, Instant.now().toString());
            statement.setString(2, player.toString());
            statement.executeUpdate();
        }
    }

    synchronized void addExchangeClerk(UUID world, int x, int y, int z, float yaw) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO exchange_clerks(world_uuid,x,y,z,yaw) VALUES(?,?,?,?,?)")) {
            location(statement, world, x, y, z); statement.setFloat(5, yaw); statement.executeUpdate();
        }
    }

    synchronized ExchangeClerk findExchangeClerk(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT yaw FROM exchange_clerks WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? new ExchangeClerk(world, x, y, z, results.getFloat(1)) : null;
            }
        }
    }

    synchronized java.util.List<ExchangeClerk> exchangeClerks() throws SQLException {
        java.util.List<ExchangeClerk> clerks = new java.util.ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT world_uuid,x,y,z,yaw FROM exchange_clerks"); ResultSet results = statement.executeQuery()) {
            while (results.next()) clerks.add(new ExchangeClerk(UUID.fromString(results.getString(1)),
                    results.getInt(2), results.getInt(3), results.getInt(4), results.getFloat(5)));
        }
        return java.util.List.copyOf(clerks);
    }

    synchronized java.util.List<ExchangeClerk> exchangeClerks(UUID world) throws SQLException {
        java.util.List<ExchangeClerk> clerks = new java.util.ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT x,y,z,yaw FROM exchange_clerks WHERE world_uuid=?")) {
            statement.setString(1, world.toString());
            try (ResultSet results = statement.executeQuery()) {
                while (results.next()) clerks.add(new ExchangeClerk(world, results.getInt(1),
                        results.getInt(2), results.getInt(3), results.getFloat(4)));
            }
        }
        return java.util.List.copyOf(clerks);
    }

    synchronized void removeExchangeClerk(ExchangeClerk clerk) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM exchange_clerks WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, clerk.world(), clerk.x(), clerk.y(), clerk.z()); statement.executeUpdate();
        }
    }

    synchronized void addBoatman(UUID id, String name, UUID world, int x, int y, int z, float yaw,
                                 double arrivalX, double arrivalY, double arrivalZ, float arrivalYaw) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO boatmen VALUES(?,?,?,?,?,?,?,?,?,?,?)")) {
            statement.setString(1,id.toString());statement.setString(2,name);statement.setString(3,world.toString());
            statement.setInt(4,x);statement.setInt(5,y);statement.setInt(6,z);statement.setFloat(7,yaw);
            statement.setDouble(8,arrivalX);statement.setDouble(9,arrivalY);statement.setDouble(10,arrivalZ);
            statement.setFloat(11,arrivalYaw);statement.executeUpdate();
        }
    }

    synchronized Boatman findBoatman(UUID id) throws SQLException {
        try(PreparedStatement statement=connection.prepareStatement("SELECT name,world_uuid,x,y,z,yaw,arrival_x,arrival_y,arrival_z,arrival_yaw FROM boatmen WHERE boatman_id=?")){
            statement.setString(1,id.toString());try(ResultSet r=statement.executeQuery()){return r.next()?boatman(id,r):null;}}
    }

    synchronized Boatman findBoatman(UUID world,int x,int y,int z)throws SQLException{
        try(PreparedStatement statement=connection.prepareStatement("SELECT boatman_id,name,world_uuid,x,y,z,yaw,arrival_x,arrival_y,arrival_z,arrival_yaw FROM boatmen WHERE world_uuid=? AND x=? AND y=? AND z=?")){
            location(statement,world,x,y,z);try(ResultSet r=statement.executeQuery()){return r.next()?new Boatman(UUID.fromString(r.getString(1)),r.getString(2),UUID.fromString(r.getString(3)),r.getInt(4),r.getInt(5),r.getInt(6),r.getFloat(7),r.getDouble(8),r.getDouble(9),r.getDouble(10),r.getFloat(11)):null;}}
    }

    synchronized java.util.List<Boatman> boatmen()throws SQLException{
        java.util.List<Boatman> values=new java.util.ArrayList<>();try(PreparedStatement s=connection.prepareStatement("SELECT boatman_id,name,world_uuid,x,y,z,yaw,arrival_x,arrival_y,arrival_z,arrival_yaw FROM boatmen ORDER BY name,boatman_id");ResultSet r=s.executeQuery()){while(r.next())values.add(new Boatman(UUID.fromString(r.getString(1)),r.getString(2),UUID.fromString(r.getString(3)),r.getInt(4),r.getInt(5),r.getInt(6),r.getFloat(7),r.getDouble(8),r.getDouble(9),r.getDouble(10),r.getFloat(11)));}return java.util.List.copyOf(values);
    }

    synchronized java.util.List<Boatman> boatmen(UUID world)throws SQLException{return boatmen().stream().filter(b->b.world().equals(world)).toList();}
    synchronized void renameBoatman(UUID id,String name)throws SQLException{try(PreparedStatement s=connection.prepareStatement("UPDATE boatmen SET name=? WHERE boatman_id=?")){s.setString(1,name);s.setString(2,id.toString());if(s.executeUpdate()!=1)throw new SQLException("Boatman not found");}}
    synchronized void removeBoatman(UUID id)throws SQLException{try(PreparedStatement s=connection.prepareStatement("DELETE FROM boatmen WHERE boatman_id=?")){s.setString(1,id.toString());s.executeUpdate();}}
    synchronized void recordBoatmanTrip(UUID player,UUID source,UUID destination,BigDecimal fare)throws SQLException{try(PreparedStatement s=connection.prepareStatement("INSERT INTO boatman_trips VALUES(?,?,?,?,?,?)")){s.setString(1,UUID.randomUUID().toString());s.setString(2,player.toString());s.setString(3,source.toString());s.setString(4,destination.toString());s.setString(5,fare.stripTrailingZeros().toPlainString());s.setString(6,Instant.now().toString());s.executeUpdate();}}

    private static Boatman boatman(UUID id,ResultSet r)throws SQLException{return new Boatman(id,r.getString(1),UUID.fromString(r.getString(2)),r.getInt(3),r.getInt(4),r.getInt(5),r.getFloat(6),r.getDouble(7),r.getDouble(8),r.getDouble(9),r.getFloat(10));}

    synchronized void addDerbyVenue(UUID world, int x, int y, int z, float yaw) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO derby_venues(world_uuid,x,y,z,yaw) VALUES(?,?,?,?,?)")) {
            location(statement, world, x, y, z); statement.setFloat(5, yaw); statement.executeUpdate();
        }
    }

    synchronized DerbyVenue findDerbyVenue(UUID world, int x, int y, int z) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT yaw FROM derby_venues WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, world, x, y, z);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? new DerbyVenue(world, x, y, z, results.getFloat(1)) : null;
            }
        }
    }

    synchronized java.util.List<DerbyVenue> derbyVenues() throws SQLException {
        java.util.List<DerbyVenue> venues = new java.util.ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT world_uuid,x,y,z,yaw FROM derby_venues");
             ResultSet results = statement.executeQuery()) {
            while (results.next()) venues.add(new DerbyVenue(UUID.fromString(results.getString(1)),
                    results.getInt(2), results.getInt(3), results.getInt(4), results.getFloat(5)));
        }
        return java.util.List.copyOf(venues);
    }

    synchronized void removeDerbyVenue(DerbyVenue venue) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM derby_venues WHERE world_uuid=? AND x=? AND y=? AND z=?")) {
            location(statement, venue.world(), venue.x(), venue.y(), venue.z()); statement.executeUpdate();
        }
    }

    synchronized void recordDerbyBet(UUID round, UUID player, DerbyGame.Horse horse, BigDecimal wager)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO derby_bets(round_id,player_uuid,horse,wager,created_at) VALUES(?,?,?,?,?)
                """)) {
            statement.setString(1, round.toString()); statement.setString(2, player.toString());
            statement.setString(3, horse.name()); statement.setString(4, amount(wager));
            statement.setString(5, Instant.now().toString()); statement.executeUpdate();
        }
    }

    synchronized java.util.List<DerbyBet> openDerbyBets() throws SQLException {
        java.util.List<DerbyBet> bets = new java.util.ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT round_id,player_uuid,horse,wager FROM derby_bets WHERE result='ACTIVE'
                """); ResultSet results = statement.executeQuery()) {
            while (results.next()) bets.add(new DerbyBet(UUID.fromString(results.getString(1)),
                    UUID.fromString(results.getString(2)), DerbyGame.Horse.valueOf(results.getString(3)),
                    new BigDecimal(results.getString(4))));
        }
        return java.util.List.copyOf(bets);
    }

    synchronized void markDerbyBetRefunded(DerbyBet bet) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE derby_bets SET result='REFUNDED',resolved_at=?
                WHERE round_id=? AND player_uuid=? AND result='ACTIVE'
                """)) {
            statement.setString(1, Instant.now().toString()); statement.setString(2, bet.round().toString());
            statement.setString(3, bet.player().toString()); statement.executeUpdate();
        }
    }

    synchronized java.util.List<UUID> resolveDerbyRound(UUID round, DerbyGame.Horse winner,
                                                        DerbyGame game) throws SQLException {
        java.util.List<UUID> winners = new java.util.ArrayList<>();
        connection.setAutoCommit(false);
        try {
            java.util.List<DerbyBet> bets = new java.util.ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT player_uuid,horse,wager FROM derby_bets WHERE round_id=? AND result='ACTIVE'
                    """)) {
                statement.setString(1, round.toString());
                try (ResultSet results = statement.executeQuery()) {
                    while (results.next()) bets.add(new DerbyBet(round, UUID.fromString(results.getString(1)),
                            DerbyGame.Horse.valueOf(results.getString(2)), new BigDecimal(results.getString(3))));
                }
            }
            for (DerbyBet bet : bets) {
                DerbyGame.Outcome outcome = game.settle(bet.horse(), winner, bet.wager());
                try (PreparedStatement update = connection.prepareStatement("""
                        UPDATE derby_bets SET result=?,winner=?,multiplier=?,coin_payout=?,resolved_at=?
                        WHERE round_id=? AND player_uuid=? AND result='ACTIVE'
                        """)) {
                    update.setString(1, outcome.won() ? "WIN" : "LOSS"); update.setString(2, winner.name());
                    update.setString(3, amount(outcome.multiplier())); update.setInt(4, outcome.coinCount());
                    update.setString(5, Instant.now().toString()); update.setString(6, round.toString());
                    update.setString(7, bet.player().toString()); update.executeUpdate();
                }
                if (outcome.coinCount() > 0) { addPending(bet.player(), outcome.coinCount()); winners.add(bet.player()); }
            }
            connection.commit(); return java.util.List.copyOf(winners);
        } catch (SQLException exception) {
            connection.rollback(); throw exception;
        } finally { connection.setAutoCommit(true); }
    }

    synchronized int takePending(UUID player) throws SQLException {
        connection.setAutoCommit(false);
        try {
            int amount = 0;
            try (PreparedStatement select = connection.prepareStatement(
                    "SELECT amount FROM pending_coin_payouts WHERE player_uuid=?")) {
                select.setString(1, player.toString());
                try (ResultSet results = select.executeQuery()) { if (results.next()) amount = results.getInt(1); }
            }
            if (amount > 0) {
                try (PreparedStatement delete = connection.prepareStatement(
                        "DELETE FROM pending_coin_payouts WHERE player_uuid=?")) {
                    delete.setString(1, player.toString()); delete.executeUpdate();
                }
            }
            connection.commit();
            return amount;
        } catch (SQLException exception) {
            connection.rollback(); throw exception;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void addPending(UUID player, int amount) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO pending_coin_payouts(player_uuid,amount) VALUES(?,?)
                ON CONFLICT(player_uuid) DO UPDATE SET amount=amount+excluded.amount
                """)) {
            statement.setString(1, player.toString()); statement.setInt(2, amount); statement.executeUpdate();
        }
    }

    private void ensureColumn(String table, String column, String definition) throws SQLException {
        boolean found = false;
        try (Statement statement = connection.createStatement();
             ResultSet results = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (results.next()) if (column.equalsIgnoreCase(results.getString("name"))) found = true;
        }
        if (!found) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        }
    }

    private static void location(PreparedStatement statement, UUID world, int x, int y, int z) throws SQLException {
        statement.setString(1, world.toString()); statement.setInt(2, x); statement.setInt(3, y); statement.setInt(4, z);
    }

    private static void rouletteCell(PreparedStatement statement, UUID world, int x, int y, int z,
                                     int originX, int originY, int originZ, float yaw) throws SQLException {
        statement.setString(1, world.toString());
        statement.setInt(2, x); statement.setInt(3, y); statement.setInt(4, z);
        statement.setInt(5, originX); statement.setInt(6, originY); statement.setInt(7, originZ);
        statement.setFloat(8, yaw);
    }

    private static void tableCell(PreparedStatement statement, UUID world, int x, int y, int z,
                                  int originX, int originY, int originZ, float yaw) throws SQLException {
        rouletteCell(statement, world, x, y, z, originX, originY, originZ, yaw);
    }

    private UUID blackjackPlayer(UUID round) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT player_uuid FROM blackjack_rounds WHERE round_id=?")) {
            statement.setString(1, round.toString());
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) throw new SQLException("Blackjack round is missing");
                return UUID.fromString(results.getString(1));
            }
        }
    }

    private UUID warPlayer(UUID round) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT player_uuid FROM casino_war_rounds WHERE round_id=?")) {
            statement.setString(1, round.toString());
            try (ResultSet results = statement.executeQuery()) {
                if (!results.next()) throw new SQLException("Casino War round is missing");
                return UUID.fromString(results.getString(1));
            }
        }
    }

    private static String encodePair(BlackjackGame.Card first, BlackjackGame.Card second) {
        return encodeCard(first) + "," + encodeCard(second);
    }

    private static String encodeCard(BlackjackGame.Card card) {
        return card == null ? "" : card.rank().name() + "_" + card.suit().name();
    }

    private static String amount(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String encodeCards(java.util.List<BlackjackGame.Card> cards) {
        return cards.stream().map(card -> card.rank().name() + "_" + card.suit().name())
                .collect(java.util.stream.Collectors.joining(","));
    }

    record RouletteTable(UUID world, int x, int y, int z, float yaw) { }
    record CoinTossMachine(UUID world, int x, int y, int z, float yaw) { }
    record Machine(UUID world, int x, int y, int z, SlotMachineTier tier, float yaw) { }
    record BlackjackTable(UUID world, int x, int y, int z, float yaw) { }
    record WarTable(UUID world, int x, int y, int z, float yaw) { }
    record DerbyVenue(UUID world, int x, int y, int z, float yaw) { }
    record ExchangeClerk(UUID world, int x, int y, int z, float yaw) { }
    record Boatman(UUID id,String name,UUID world,int x,int y,int z,float yaw,
                   double arrivalX,double arrivalY,double arrivalZ,float arrivalYaw) { }
    record DerbyBet(UUID round, UUID player, DerbyGame.Horse horse, BigDecimal wager) { }
    record TableCell(int x, int y, int z) { }

    @Override public synchronized void close() throws SQLException { connection.close(); }
}
