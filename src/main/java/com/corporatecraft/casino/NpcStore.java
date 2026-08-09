package com.corporatecraft.casino;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class NpcStore implements AutoCloseable {
    private final Connection connection;

    NpcStore(String jdbcUrl) throws SQLException {
        connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("CREATE TABLE IF NOT EXISTS npc_definitions ("
                    + "id TEXT PRIMARY KEY, archetype_id TEXT NOT NULL, display_name TEXT NOT NULL, "
                    + "world_uuid TEXT NOT NULL, world_name TEXT NOT NULL, home_x REAL NOT NULL, home_y REAL NOT NULL, home_z REAL NOT NULL, home_yaw REAL NOT NULL, "
                    + "wander_radius INTEGER NOT NULL, movement TEXT NOT NULL, speed REAL NOT NULL, look_distance REAL NOT NULL, "
                    + "skin_id TEXT NOT NULL, behavior TEXT NOT NULL, enabled INTEGER NOT NULL, mannequin_uuid TEXT, carrier_uuid TEXT)");
            statement.execute("CREATE TABLE IF NOT EXISTS npc_phrases (npc_id TEXT NOT NULL, phrase_type TEXT NOT NULL, ordinal INTEGER NOT NULL, phrase TEXT NOT NULL, "
                    + "PRIMARY KEY(npc_id,phrase_type,ordinal), FOREIGN KEY(npc_id) REFERENCES npc_definitions(id) ON DELETE CASCADE)");
        }
    }

    synchronized List<NpcDefinition> all() throws SQLException {
        Map<UUID, EnumMap<PhraseType, List<String>>> phrases = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT npc_id,phrase_type,phrase FROM npc_phrases ORDER BY npc_id,phrase_type,ordinal");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                UUID id = UUID.fromString(result.getString(1)); PhraseType type = PhraseType.valueOf(result.getString(2));
                phrases.computeIfAbsent(id, ignored -> new EnumMap<>(PhraseType.class))
                        .computeIfAbsent(type, ignored -> new ArrayList<>()).add(result.getString(3));
            }
        }
        List<NpcDefinition> definitions = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("SELECT * FROM npc_definitions ORDER BY display_name,id");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                UUID id = UUID.fromString(result.getString("id")); Map<PhraseType, List<String>> text = phrases.getOrDefault(id, new EnumMap<>(PhraseType.class));
                definitions.add(new NpcDefinition(id, result.getString("archetype_id"), result.getString("display_name"),
                        UUID.fromString(result.getString("world_uuid")), result.getString("world_name"),
                        result.getDouble("home_x"), result.getDouble("home_y"), result.getDouble("home_z"), result.getFloat("home_yaw"),
                        result.getInt("wander_radius"), NpcMovement.parse(result.getString("movement")), result.getDouble("speed"),
                        result.getDouble("look_distance"), result.getString("skin_id"), result.getString("behavior"),
                        text.getOrDefault(PhraseType.GREETING, List.of()), text.getOrDefault(PhraseType.INTERACT, List.of()),
                        text.getOrDefault(PhraseType.IDLE, List.of()), result.getInt("enabled") != 0,
                        nullableUuid(result.getString("mannequin_uuid")), nullableUuid(result.getString("carrier_uuid"))));
            }
        }
        return definitions;
    }

    synchronized void save(NpcDefinition npc) throws SQLException {
        boolean previous = connection.getAutoCommit(); connection.setAutoCommit(false);
        try {
            try (PreparedStatement statement = connection.prepareStatement("INSERT INTO npc_definitions VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                    + "ON CONFLICT(id) DO UPDATE SET archetype_id=excluded.archetype_id,display_name=excluded.display_name,world_uuid=excluded.world_uuid,world_name=excluded.world_name,"
                    + "home_x=excluded.home_x,home_y=excluded.home_y,home_z=excluded.home_z,home_yaw=excluded.home_yaw,wander_radius=excluded.wander_radius,movement=excluded.movement,"
                    + "speed=excluded.speed,look_distance=excluded.look_distance,skin_id=excluded.skin_id,behavior=excluded.behavior,enabled=excluded.enabled,mannequin_uuid=excluded.mannequin_uuid,carrier_uuid=excluded.carrier_uuid")) {
                int index = 1; statement.setString(index++, npc.id().toString()); statement.setString(index++, npc.archetypeId());
                statement.setString(index++, npc.displayName()); statement.setString(index++, npc.worldId().toString()); statement.setString(index++, npc.worldName());
                statement.setDouble(index++, npc.homeX()); statement.setDouble(index++, npc.homeY()); statement.setDouble(index++, npc.homeZ()); statement.setFloat(index++, npc.homeYaw());
                statement.setInt(index++, npc.wanderRadius()); statement.setString(index++, npc.movement().name()); statement.setDouble(index++, npc.speed());
                statement.setDouble(index++, npc.lookDistance()); statement.setString(index++, npc.skinId()); statement.setString(index++, npc.behavior());
                statement.setInt(index++, npc.enabled() ? 1 : 0); statement.setString(index++, string(npc.mannequinId())); statement.setString(index, string(npc.carrierId()));
                statement.executeUpdate();
            }
            try (PreparedStatement delete = connection.prepareStatement("DELETE FROM npc_phrases WHERE npc_id=?")) {
                delete.setString(1, npc.id().toString()); delete.executeUpdate();
            }
            savePhrases(npc.id(), PhraseType.GREETING, npc.greetings()); savePhrases(npc.id(), PhraseType.INTERACT, npc.interactions());
            savePhrases(npc.id(), PhraseType.IDLE, npc.idlePhrases());
            connection.commit();
        } catch (SQLException exception) { connection.rollback(); throw exception; }
        finally { connection.setAutoCommit(previous); }
    }

    synchronized void delete(UUID id) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM npc_definitions WHERE id=?")) {
            statement.setString(1, id.toString()); statement.executeUpdate();
        }
    }

    private void savePhrases(UUID id, PhraseType type, List<String> phrases) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("INSERT INTO npc_phrases(npc_id,phrase_type,ordinal,phrase) VALUES(?,?,?,?)")) {
            for (int index = 0; index < phrases.size(); index++) {
                statement.setString(1, id.toString()); statement.setString(2, type.name()); statement.setInt(3, index); statement.setString(4, phrases.get(index)); statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    @Override public synchronized void close() throws SQLException { connection.close(); }
    private static UUID nullableUuid(String value) { return value == null || value.isBlank() ? null : UUID.fromString(value); }
    private static String string(UUID value) { return value == null ? null : value.toString(); }
    enum PhraseType { GREETING, INTERACT, IDLE }
}
