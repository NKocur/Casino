package com.corporatecraft.casino;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

final class NpcEngine implements Listener {
    private static final int ENTITY_VERSION = 1;
    private final CasinoPlugin plugin;
    private final NpcStore store;
    private final NpcPackRegistry packs;
    private final NamespacedKey npcKey, roleKey, versionKey;
    private final Map<UUID, NpcDefinition> definitions = new HashMap<>();
    private final Map<UUID, RuntimeNpc> runtimes = new HashMap<>();
    private final Map<String, NpcBehaviorHandler> behaviors = new HashMap<>();
    private final Map<String, Long> interactionCooldowns = new HashMap<>();
    private BukkitTask task;
    private int ticks;

    NpcEngine(CasinoPlugin plugin, NpcStore store, NpcPackRegistry packs) throws SQLException {
        this.plugin = plugin; this.store = store; this.packs = packs;
        npcKey = new NamespacedKey(plugin, "managed_npc_id"); roleKey = new NamespacedKey(plugin, "managed_npc_role");
        versionKey = new NamespacedKey(plugin, "managed_npc_version");
        for (NpcDefinition definition : store.all()) definitions.put(definition.id(), definition);
    }

    void start() {
        for (NpcDefinition definition : List.copyOf(definitions.values())) ensure(definition, false);
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1L, 2L);
    }

    void shutdown() { if (task != null) { task.cancel(); task = null; } }
    List<NpcDefinition> all() { return definitions.values().stream().sorted(java.util.Comparator.comparing(NpcDefinition::displayName)).toList(); }
    NpcDefinition get(UUID id) { return definitions.get(id); }
    NpcPackRegistry packs() { return packs; }

    NpcDefinition create(NpcArchetype archetype, Location home) throws SQLException {
        NpcDefinition definition = NpcDefinition.create(archetype, home); store.save(definition); definitions.put(definition.id(), definition);
        ensure(definition, true); return definitions.get(definition.id());
    }

    void update(NpcDefinition definition) throws SQLException {
        if (!definition.enabled()) {
            RuntimeNpc runtime = runtimes.remove(definition.id()); if (runtime != null) runtime.remove();
            removeEntity(definition.mannequinId()); removeEntity(definition.carrierId()); definition = definition.withEntities(null, null);
            store.save(definition); definitions.put(definition.id(), definition); return;
        }
        store.save(definition); definitions.put(definition.id(), definition);
        if (definition.mannequinId() == null || definition.carrierId() == null) ensure(definition, true); else apply(definition);
    }

    void delete(UUID id) throws SQLException {
        RuntimeNpc runtime = runtimes.remove(id); if (runtime != null) runtime.remove();
        NpcDefinition definition = definitions.remove(id);
        if (definition != null) {
            removeEntity(definition.mannequinId()); removeEntity(definition.carrierId()); store.delete(id);
        }
    }

    void repair(NpcDefinition definition) {
        RuntimeNpc current = runtimes.remove(definition.id()); if (current != null) current.remove();
        removeEntity(definition.mannequinId()); removeEntity(definition.carrierId());
        NpcDefinition cleared = definition.withEntities(null, null); definitions.put(cleared.id(), cleared);
        try { store.save(cleared); ensure(cleared, true); }
        catch (SQLException exception) { plugin.getLogger().log(java.util.logging.Level.SEVERE, "Could not repair NPC " + definition.id(), exception); }
    }

    void registerBehavior(NpcBehaviorHandler handler) { behaviors.put(handler.type().toLowerCase(Locale.ROOT), handler); }

    NpcDefinition definition(Entity entity) {
        String encoded = entity.getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
        if (encoded == null) return null;
        try { return definitions.get(UUID.fromString(encoded)); }
        catch (IllegalArgumentException ignored) { return null; }
    }

    void preview(Player player, NpcDefinition npc) {
        World world = plugin.getServer().getWorld(npc.worldId()); if (world == null || player.getWorld() != world) return;
        double y = npc.homeY() + 0.15; int points = Math.max(24, Math.min(96, npc.wanderRadius() * 3));
        for (int index = 0; index < points; index++) {
            double angle = Math.PI * 2 * index / points;
            player.spawnParticle(org.bukkit.Particle.DUST, npc.homeX() + Math.cos(angle) * npc.wanderRadius(), y,
                    npc.homeZ() + Math.sin(angle) * npc.wanderRadius(), 1, 0, 0, 0, 0,
                    new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(60, 210, 120), 1));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Entity clicked = event.getRightClicked();
        NpcDefinition npc = definition(clicked); if (npc == null) return;
        event.setCancelled(true); Player player = event.getPlayer();
        if (player.isSneaking() && player.hasPermission("casino.npc.admin")) return;
        String cooldownKey = player.getUniqueId() + ":" + npc.id(); long now = System.currentTimeMillis();
        // Suppress only duplicate packets/double-fires. A normal second click
        // should always advance the conversation instead of appearing broken.
        if (now - interactionCooldowns.getOrDefault(cooldownKey, 0L) < 250) return;
        interactionCooldowns.put(cooldownKey, now);
        RuntimeNpc runtime = runtimes.get(npc.id()); if (runtime != null) { runtime.pauseUntil = ticks + 50; runtime.face(player); }
        Mannequin mannequin = clicked instanceof Mannequin body ? body : runtime == null ? null : runtime.mannequin;
        NpcBehaviorHandler behavior = behaviors.get(npc.behavior().toLowerCase(Locale.ROOT));
        if (behavior == null || mannequin == null || !behavior.interact(player, npc, mannequin)) say(player, npc, dialogue(npc), "Good day to ye.");
        if (mannequin != null) mannequin.swingMainHand();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) { if (definition(event.getEntity()) != null) event.setCancelled(true); }

    @EventHandler public void onDeath(EntityDeathEvent event) {
        NpcDefinition npc = definition(event.getEntity()); if (npc == null) return;
        event.getDrops().clear(); plugin.getServer().getScheduler().runTask(plugin, () -> repair(npc));
    }

    private void tick() {
        ticks += 2;
        for (NpcDefinition definition : List.copyOf(definitions.values())) {
            if (!definition.enabled()) continue;
            RuntimeNpc runtime = runtime(definition); if (runtime == null) continue;
            runtime.tick(ticks);
        }
        if (ticks % 1200 == 0) interactionCooldowns.entrySet().removeIf(entry -> System.currentTimeMillis() - entry.getValue() > 60_000);
    }

    private RuntimeNpc runtime(NpcDefinition definition) {
        RuntimeNpc existing = runtimes.get(definition.id()); if (existing != null && existing.valid()) return existing;
        Entity mannequinEntity = definition.mannequinId() == null ? null : plugin.getServer().getEntity(definition.mannequinId());
        Entity carrierEntity = definition.carrierId() == null ? null : plugin.getServer().getEntity(definition.carrierId());
        if (mannequinEntity instanceof Mannequin mannequin && carrierEntity instanceof Villager carrier) {
            RuntimeNpc bound = new RuntimeNpc(definition.id(), mannequin, carrier); runtimes.put(definition.id(), bound); apply(definition); return bound;
        }
        return null;
    }

    private void ensure(NpcDefinition definition, boolean force) {
        if (!definition.enabled()) return;
        RuntimeNpc loaded = runtime(definition); if (loaded != null) return;
        if (!force && (definition.mannequinId() != null || definition.carrierId() != null)) return;
        World world = plugin.getServer().getWorld(definition.worldId()); if (world == null) return;
        Location home = definition.home(world); if (!home.getChunk().isLoaded() && !force) return;
        Villager carrier = world.spawn(home, Villager.class, mob -> {
            mob.setInvisible(true); mob.setSilent(true); mob.setInvulnerable(true); mob.setPersistent(true);
            mob.setRemoveWhenFarAway(false); mob.setCollidable(false); mob.setCanPickupItems(false); mob.setProfession(Villager.Profession.NONE);
            mark(mob, definition.id(), "carrier");
        });
        plugin.getServer().getMobGoals().removeAllGoals(carrier);
        carrier.getPathfinder().setCanOpenDoors(true); carrier.getPathfinder().setCanPassDoors(true); carrier.getPathfinder().setCanFloat(true);
        Mannequin mannequin = world.spawn(home, Mannequin.class, body -> {
            body.setInvulnerable(true); body.setPersistent(true); body.setGravity(false); body.setCollidable(false); body.setAI(false);
            body.setImmovable(false); mark(body, definition.id(), "body");
        });
        RuntimeNpc runtime = new RuntimeNpc(definition.id(), mannequin, carrier); runtimes.put(definition.id(), runtime);
        NpcDefinition persisted = definition.withEntities(mannequin.getUniqueId(), carrier.getUniqueId()); definitions.put(definition.id(), persisted);
        try { store.save(persisted); } catch (SQLException exception) { runtime.remove(); throw new IllegalStateException("Could not persist NPC entities", exception); }
        apply(persisted);
    }

    private void apply(NpcDefinition definition) {
        RuntimeNpc runtime = runtimes.get(definition.id()); if (runtime == null || !runtime.valid()) return;
        // Keep the normal persistent entity nameplate. A mannequin description
        // produces a second contextual label at close range, so leave it empty.
        runtime.mannequin.customName(net.kyori.adventure.text.Component.text(definition.displayName()));
        runtime.mannequin.setCustomNameVisible(true);
        runtime.mannequin.setDescription(null);
        runtime.mannequin.setProfile(profile(definition.skinId(), definition.displayName()));
        if (definition.movement() == NpcMovement.STATIONARY) {
            runtime.carrier.getPathfinder().stopPathfinding();
            World world = plugin.getServer().getWorld(definition.worldId());
            if (world != null && runtime.carrier.getLocation().distanceSquared(definition.home(world)) > 1) runtime.carrier.teleport(definition.home(world));
        }
    }

    private ResolvableProfile profile(String skinId, String displayName) {
        if (skinId.toLowerCase(Locale.ROOT).startsWith("player:"))
            return ResolvableProfile.resolvableProfile().name(skinId.substring("player:".length())).build();
        NpcSkin skin = packs.skin(skinId); if (skin == null) return Mannequin.defaultProfile();
        if (skin.textureValue() != null && !skin.textureValue().isBlank()) {
            String profileName = displayName.replaceAll("[^A-Za-z0-9_]", "");
            if (profileName.isBlank()) profileName = "Npc"; if (profileName.length() > 16) profileName = profileName.substring(0, 16);
            ProfileProperty property = skin.textureSignature() == null || skin.textureSignature().isBlank()
                    ? new ProfileProperty("textures", skin.textureValue())
                    : new ProfileProperty("textures", skin.textureValue(), skin.textureSignature());
            return ResolvableProfile.resolvableProfile().uuid(UUID.nameUUIDFromBytes(("npc-skin:" + skin.id()).getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                    .name(profileName).addProperty(property).build();
        }
        return skin.playerName() == null || skin.playerName().isBlank() ? Mannequin.defaultProfile()
                : ResolvableProfile.resolvableProfile().name(skin.playerName()).build();
    }

    private void mark(Entity entity, UUID id, String role) {
        entity.getPersistentDataContainer().set(npcKey, PersistentDataType.STRING, id.toString());
        entity.getPersistentDataContainer().set(roleKey, PersistentDataType.STRING, role);
        entity.getPersistentDataContainer().set(versionKey, PersistentDataType.INTEGER, ENTITY_VERSION);
    }

    private void say(Player player, NpcDefinition npc, List<String> phrases, String fallback) {
        String phrase = phrases.isEmpty() ? fallback : phrases.get(ThreadLocalRandom.current().nextInt(phrases.size()));
        player.sendMessage(CasinoPlugin.color("&6" + npc.displayName() + "&7: &f" + phrase));
    }
    private static List<String> dialogue(NpcDefinition npc) {
        List<String> phrases = new ArrayList<>(npc.greetings().size() + npc.interactions().size() + npc.idlePhrases().size());
        phrases.addAll(npc.greetings());
        phrases.addAll(npc.interactions());
        phrases.addAll(npc.idlePhrases());
        return phrases;
    }
    private void removeEntity(UUID id) { if (id != null) { Entity entity = plugin.getServer().getEntity(id); if (entity != null) entity.remove(); } }

    private final class RuntimeNpc {
        final UUID id; final Mannequin mannequin; final Villager carrier;
        int nextWander = ticks + 40, pauseUntil, stuckTicks; Location lastLocation;
        RuntimeNpc(UUID id, Mannequin mannequin, Villager carrier) { this.id=id;this.mannequin=mannequin;this.carrier=carrier;lastLocation=carrier.getLocation(); }
        boolean valid() { return mannequin.isValid() && carrier.isValid(); }
        void remove() { if (mannequin.isValid()) mannequin.remove(); if (carrier.isValid()) carrier.remove(); }

        void tick(int now) {
            NpcDefinition npc = definitions.get(id); if (npc == null) return;
            Location carrierLocation = carrier.getLocation();
            mannequin.teleport(carrierLocation); mannequin.setBodyYaw(carrierLocation.getYaw());
            Player nearest = nearestPlayer(carrierLocation, npc.lookDistance());
            if (nearest != null && (!carrier.getPathfinder().hasPath() || now < pauseUntil)) face(nearest);
            if (npc.movement() == NpcMovement.WANDER) wander(npc, now); else carrier.getPathfinder().stopPathfinding();
            if (carrier.getPathfinder().hasPath()) {
                if (lastLocation.getWorld() == carrierLocation.getWorld() && lastLocation.distanceSquared(carrierLocation) < 0.0025) stuckTicks += 2; else stuckTicks = 0;
                if (stuckTicks > 160) { carrier.teleport(npc.home(carrier.getWorld())); carrier.getPathfinder().stopPathfinding(); stuckTicks = 0; }
            } else stuckTicks = 0;
            lastLocation = carrierLocation;
        }

        void wander(NpcDefinition npc, int now) {
            if (now < pauseUntil) { carrier.getPathfinder().stopPathfinding(); return; }
            Location home = npc.home(carrier.getWorld());
            if (carrier.getLocation().distanceSquared(home) > Math.pow(npc.wanderRadius() + 4.0, 2)) {
                carrier.getPathfinder().moveTo(home, npc.speed()); return;
            }
            if (carrier.getPathfinder().hasPath() || now < nextWander) return;
            Location target = randomTarget(npc, carrier.getWorld());
            if (target != null) carrier.getPathfinder().moveTo(target, npc.speed());
            nextWander = now + ThreadLocalRandom.current().nextInt(60, 180);
        }

        void face(Player player) {
            Location at = mannequin.getLocation(); Vector direction = player.getEyeLocation().toVector().subtract(at.toVector());
            if (direction.lengthSquared() < 0.001) return; at.setDirection(direction); mannequin.setRotation(at.getYaw(), Math.max(-40, Math.min(40, at.getPitch())));
        }
    }

    private static Player nearestPlayer(Location location, double distance) {
        Player nearest = null; double best = distance * distance;
        for (Player player : location.getWorld().getNearbyPlayers(location, distance)) {
            double squared = player.getLocation().distanceSquared(location); if (squared < best) { best = squared; nearest = player; }
        }
        return nearest;
    }

    private static Location randomTarget(NpcDefinition npc, World world) {
        if (npc.wanderRadius() <= 0) return npc.home(world);
        Random random = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = Math.sqrt(random.nextDouble()) * npc.wanderRadius();
            int x = (int) Math.floor(npc.homeX() + Math.cos(angle) * distance), z = (int) Math.floor(npc.homeZ() + Math.sin(angle) * distance);
            int baseY = (int) Math.floor(npc.homeY());
            for (int offset = 4; offset >= -4; offset--) {
                Block feet = world.getBlockAt(x, baseY + offset, z), head = feet.getRelative(0, 1, 0), below = feet.getRelative(0, -1, 0);
                if (feet.isPassable() && head.isPassable() && below.getType().isSolid() && below.getType() != Material.MAGMA_BLOCK)
                    return new Location(world, x + 0.5, feet.getY(), z + 0.5);
            }
        }
        return null;
    }
}
