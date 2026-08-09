package com.corporatecraft.casino;

import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

final class NpcPackRegistry {
    private final CasinoPlugin plugin;
    private final File root;
    private final File localSkinRoot;
    private Map<String, NpcArchetype> archetypes = Map.of();
    private Map<String, NpcSkin> skins = Map.of();

    NpcPackRegistry(CasinoPlugin plugin) {
        this.plugin = plugin; this.root = new File(plugin.getDataFolder(), "npc-packs");
        this.localSkinRoot = new File(plugin.getDataFolder(), "npc-skins");
        ensureExample(); reload();
    }

    synchronized int reload() {
        Map<String, NpcArchetype> loadedArchetypes = new LinkedHashMap<>();
        Map<String, NpcSkin> loadedSkins = new LinkedHashMap<>();
        File[] packs = root.listFiles(File::isDirectory);
        if (packs != null) {
            java.util.Arrays.sort(packs, Comparator.comparing(File::getName));
            for (File directory : packs) try { loadPack(directory, loadedArchetypes, loadedSkins); }
            catch (IOException exception) { throw new IllegalStateException("Could not read NPC pack " + directory.getName(), exception); }
        }
        try { loadLocalSkins(loadedSkins); }
        catch (IOException exception) { throw new IllegalStateException("Could not read the local NPC skin library", exception); }
        this.archetypes = Map.copyOf(loadedArchetypes); this.skins = Map.copyOf(loadedSkins);
        return archetypes.size();
    }

    synchronized List<NpcArchetype> archetypes() { return archetypes.values().stream().sorted(Comparator.comparing(NpcArchetype::id)).toList(); }
    synchronized List<NpcSkin> skins() { return skins.values().stream().sorted(Comparator.comparing(NpcSkin::id)).toList(); }
    synchronized NpcArchetype archetype(String raw) {
        String id = reference(raw); NpcArchetype exact = archetypes.get(id); if (exact != null) return exact;
        List<NpcArchetype> suffix = archetypes.values().stream().filter(value -> value.id().endsWith(":" + id)).toList();
        return suffix.size() == 1 ? suffix.getFirst() : null;
    }
    synchronized NpcSkin skin(String raw) {
        String id = reference(raw); NpcSkin exact = skins.get(id); if (exact != null) return exact;
        List<NpcSkin> suffix = skins.values().stream().filter(value -> value.id().endsWith(":" + id)).toList();
        return suffix.size() == 1 ? suffix.getFirst() : null;
    }

    private void loadPack(File directory, Map<String, NpcArchetype> archetypeTarget, Map<String, NpcSkin> skinTarget) throws IOException {
        File metadata = new File(directory, "pack.yml"); if (!metadata.isFile()) return;
        YamlConfiguration pack = YamlConfiguration.loadConfiguration(metadata);
        String packId = normalize(pack.getString("id", directory.getName()));
        File skinFile = new File(directory, "skins.yml");
        if (skinFile.isFile()) {
            ConfigurationSection section = YamlConfiguration.loadConfiguration(skinFile).getConfigurationSection("skins");
            if (section != null) for (String local : section.getKeys(false)) {
                String base = "skins." + local, id = packId + ":" + normalize(local);
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(skinFile);
                putUnique(skinTarget, id, new NpcSkin(id, yaml.getString(base + ".player-name"),
                        yaml.getString(base + ".texture-value"), yaml.getString(base + ".texture-signature")));
            }
        }
        File archetypeDir = new File(directory, "archetypes"); File[] files = archetypeDir.listFiles(file -> file.isFile() && file.getName().endsWith(".yml"));
        if (files == null) return;
        java.util.Arrays.sort(files, Comparator.comparing(File::getName));
        for (File file : files) {
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            String local = normalize(yaml.getString("id", file.getName().replaceFirst("\\.yml$", "")));
            String id = packId + ":" + local;
            List<String> greetings = strings(yaml, "dialogue.greeting"), interactions = strings(yaml, "dialogue.interact"), idle = strings(yaml, "dialogue.idle");
            String dialogueFile = yaml.getString("dialogue-file");
            if (dialogueFile != null) {
                File external = new File(directory, dialogueFile);
                if (!external.getCanonicalPath().startsWith(directory.getCanonicalPath())) throw new IllegalStateException("Dialogue path escapes pack: " + dialogueFile);
                YamlConfiguration dialogue = YamlConfiguration.loadConfiguration(external);
                greetings = strings(dialogue, "greeting"); interactions = strings(dialogue, "interact"); idle = strings(dialogue, "idle");
            }
            String skin = yaml.getString("skin", "default"); if (!skin.contains(":")) skin = packId + ":" + normalize(skin);
            putUnique(archetypeTarget, id, new NpcArchetype(id, yaml.getString("display-name", CityRegistry.pretty(local)), skin,
                    NpcMovement.parse(yaml.getString("movement.mode", "stationary")), yaml.getInt("movement.radius", 8),
                    yaml.getDouble("movement.speed", 0.8), yaml.getDouble("look-distance", 8),
                    normalize(yaml.getString("behavior", "dialogue")), greetings, interactions, idle));
        }
    }

    private void loadLocalSkins(Map<String, NpcSkin> target) throws IOException {
        if (!localSkinRoot.exists() && !localSkinRoot.mkdirs())
            throw new IOException("Could not create " + localSkinRoot);
        File[] files = localSkinRoot.listFiles(file -> file.isFile() && file.getName().toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) return;
        java.util.Arrays.sort(files, Comparator.comparing(File::getName));
        for (File metadata : files) {
            String baseName = metadata.getName().replaceFirst("(?i)\\.yml$", "");
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(metadata);
            String localId = normalize(yaml.getString("id", baseName));
            File png = new File(localSkinRoot, baseName + ".png");
            if (!png.isFile()) throw new IllegalStateException("NPC skin " + metadata.getName() + " is missing " + png.getName());
            var image = ImageIO.read(png);
            if (image == null || image.getWidth() != 64 || (image.getHeight() != 64 && image.getHeight() != 32))
                throw new IllegalStateException("NPC skin " + png.getName() + " must be a 64x64 PNG (64x32 legacy skins are also accepted)");
            String playerName = yaml.getString("player-name");
            String textureValue = yaml.getString("texture-value");
            if ((playerName == null || playerName.isBlank()) && (textureValue == null || textureValue.isBlank()))
                throw new IllegalStateException("NPC skin " + metadata.getName() + " needs texture-value or player-name");
            String id = "local:" + localId;
            putUnique(target, id, new NpcSkin(id, playerName, textureValue, yaml.getString("texture-signature")));
        }
    }

    private void ensureExample() {
        if (!root.exists() && !root.mkdirs()) throw new IllegalStateException("Could not create npc-packs folder");
        if (!localSkinRoot.exists() && !localSkinRoot.mkdirs()) throw new IllegalStateException("Could not create npc-skins folder");
        saveExample("npc-packs/example/pack.yml"); saveExample("npc-packs/example/skins.yml");
        saveExample("npc-packs/example/archetypes/townsfolk.yml"); saveExample("npc-packs/example/dialogue/townsfolk.yml");
    }

    private void saveExample(String path) {
        File target = new File(plugin.getDataFolder(), path);
        if (!target.exists()) plugin.saveResource(path, false);
    }

    private static List<String> strings(YamlConfiguration yaml, String path) {
        return new ArrayList<>(yaml.getStringList(path));
    }
    private static <T> void putUnique(Map<String, T> target, String id, T value) {
        if (target.putIfAbsent(id, value) != null) throw new IllegalStateException("Duplicate NPC pack ID: " + id);
    }
    private static String normalize(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT).replace(' ', '-');
        if (!normalized.matches("[a-z0-9][a-z0-9_.-]{0,47}")) throw new IllegalArgumentException("Invalid NPC pack ID: " + value);
        return normalized;
    }
    private static String reference(String value) {
        if (value != null && value.contains(":")) {
            String[] pieces = value.split(":", 2); return normalize(pieces[0]) + ":" + normalize(pieces[1]);
        }
        return normalize(value);
    }
}
