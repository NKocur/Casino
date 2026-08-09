package com.corporatecraft.casino;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

final class CityRegistry {
    private final CasinoPlugin plugin;
    private final File file;
    private final Map<String, CityDefinition> cities = new LinkedHashMap<>();
    private final CityChunkIndex index = new CityChunkIndex();

    CityRegistry(CasinoPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "cities.yml");
        load();
    }

    synchronized void load() {
        cities.clear();
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            if (file.exists()) yaml.load(file);
            ConfigurationSection root = yaml.getConfigurationSection("cities");
            if (root != null) for (String rawId : root.getKeys(false)) {
                ConfigurationSection section = root.getConfigurationSection(rawId);
                if (section == null) continue;
                String id = normalizeId(rawId);
                UUID worldId = UUID.fromString(section.getString("world-uuid", ""));
                String worldName = section.getString("world", "world");
                Map<CityFlag, Boolean> flags = new java.util.EnumMap<>(CityFlag.class);
                for (CityFlag flag : CityFlag.values()) {
                    Object configured = section.get("flags." + flag.key());
                    if (configured instanceof Boolean value) flags.put(flag, value);
                    else if (configured instanceof String value && !value.equalsIgnoreCase("inherit"))
                        flags.put(flag, value.equalsIgnoreCase("allow"));
                }
                CitySpawn spawn = null;
                if (section.isConfigurationSection("spawn")) spawn = new CitySpawn(
                        section.getDouble("spawn.x"), section.getDouble("spawn.y"), section.getDouble("spawn.z"),
                        (float) section.getDouble("spawn.yaw"), (float) section.getDouble("spawn.pitch"));
                CityDefinition city = new CityDefinition(id, section.getString("display-name", pretty(id)),
                        worldId, worldName, section.getInt("center-chunk-x"), section.getInt("center-chunk-z"),
                        section.getInt("chunk-radius"), section.getBoolean("enabled", true), spawn, flags);
                CityDefinition collision = overlap(city, id);
                if (collision != null) throw new IllegalStateException("City " + id + " overlaps " + collision.id());
                cities.put(id, city);
            }
            index.rebuild(cities.values());
            if (!file.exists()) save();
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException exception) {
            throw new IllegalStateException("Could not load " + file.getName() + ": " + exception.getMessage(), exception);
        }
    }

    synchronized CityDefinition get(String id) { return cities.get(normalizeId(id)); }

    synchronized List<CityDefinition> all() {
        return cities.values().stream().sorted(Comparator.comparing(CityDefinition::id)).toList();
    }

    synchronized CityDefinition at(Location location) {
        if (location == null || location.getWorld() == null) return null;
        return index.find(location.getWorld().getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    synchronized CityDefinition at(World world, int chunkX, int chunkZ) {
        return index.find(world.getUID(), chunkX, chunkZ);
    }

    synchronized CityDefinition overlap(CityDefinition candidate, String excludedId) {
        String excluded = excludedId == null ? null : normalizeId(excludedId);
        for (CityDefinition current : cities.values())
            if (!current.id().equals(excluded) && candidate.overlaps(current)) return current;
        return null;
    }

    synchronized void put(CityDefinition city) {
        CityDefinition collision = overlap(city, city.id());
        if (collision != null) throw new IllegalArgumentException("That boundary overlaps " + collision.displayName() + ".");
        cities.put(city.id(), city); index.rebuild(cities.values()); save();
    }

    synchronized CityDefinition remove(String id) {
        CityDefinition removed = cities.remove(normalizeId(id));
        if (removed != null) { index.rebuild(cities.values()); save(); }
        return removed;
    }

    synchronized Location spawn(CityDefinition city) {
        World world = plugin.getServer().getWorld(city.worldId());
        if (world == null) world = plugin.getServer().getWorld(city.worldName());
        if (world == null) return null;
        CitySpawn spawn = city.spawn();
        if (spawn != null) return new Location(world, spawn.x(), spawn.y(), spawn.z(), spawn.yaw(), spawn.pitch());
        int x = (city.centerChunkX() << 4) + 8;
        int z = (city.centerChunkZ() << 4) + 8;
        return new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1.0, z + 0.5);
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("schema-version", 1);
        for (CityDefinition city : cities.values()) {
            String path = "cities." + city.id();
            yaml.set(path + ".display-name", city.displayName());
            yaml.set(path + ".world", city.worldName());
            yaml.set(path + ".world-uuid", city.worldId().toString());
            yaml.set(path + ".center-chunk-x", city.centerChunkX());
            yaml.set(path + ".center-chunk-z", city.centerChunkZ());
            yaml.set(path + ".chunk-radius", city.chunkRadius());
            yaml.set(path + ".enabled", city.enabled());
            if (city.spawn() != null) {
                yaml.set(path + ".spawn.x", city.spawn().x()); yaml.set(path + ".spawn.y", city.spawn().y());
                yaml.set(path + ".spawn.z", city.spawn().z()); yaml.set(path + ".spawn.yaw", city.spawn().yaw());
                yaml.set(path + ".spawn.pitch", city.spawn().pitch());
            }
            for (CityFlag flag : CityFlag.values()) yaml.set(path + ".flags." + flag.key(),
                    city.configures(flag) ? city.allows(flag) ? "allow" : "deny" : "inherit");
        }
        try { yaml.save(file); }
        catch (IOException exception) { throw new IllegalStateException("Could not save " + file.getName(), exception); }
    }

    static String normalizeId(String value) { return value.toLowerCase(Locale.ROOT); }

    static String pretty(String id) {
        List<String> words = new ArrayList<>();
        for (String word : id.split("[-_]"))
            if (!word.isBlank()) words.add(Character.toUpperCase(word.charAt(0)) + word.substring(1));
        return String.join(" ", words);
    }
}
