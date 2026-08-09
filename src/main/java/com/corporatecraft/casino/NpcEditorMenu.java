package com.corporatecraft.casino;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

final class NpcEditorMenu implements Listener {
    private final CasinoPlugin plugin; private final NpcEngine engine;
    private final NamespacedKey wandKey;
    private final Map<UUID, Prompt> prompts = new HashMap<>();

    NpcEditorMenu(CasinoPlugin plugin, NpcEngine engine) {
        this.plugin=plugin;this.engine=engine;this.wandKey=new NamespacedKey(plugin, "npc_editor_wand");
    }

    void giveWand(Player player) {
        ItemStack wand = item(Material.BLAZE_ROD, "&6NPC Editor Wand", "&7Right-click a managed NPC", "&7to open its administration menu.");
        wand.editMeta(meta -> meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1));
        player.getInventory().addItem(wand).values().forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        player.sendMessage(CasinoPlugin.color("&aYou received an NPC Editor Wand."));
    }

    private boolean isWand(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    void open(Player player, NpcDefinition npc) {
        EditorHolder holder = new EditorHolder(npc.id());
        holder.inventory = plugin.getServer().createInventory(holder, 54, CasinoPlugin.color("&0NPC Editor: " + npc.displayName()));
        render(holder.inventory, npc); player.openInventory(holder.inventory);
    }

    private void openSkins(Player player, NpcDefinition npc, int requestedPage) {
        List<String> skinIds = new ArrayList<>();
        skinIds.add("default");
        skinIds.addAll(engine.packs().skins().stream().map(NpcSkin::id).toList());
        int pages = Math.max(1, (skinIds.size() + 44) / 45);
        int page = Math.max(0, Math.min(pages - 1, requestedPage));
        SkinHolder holder = new SkinHolder(npc.id(), page, skinIds);
        holder.inventory = plugin.getServer().createInventory(holder, 54, CasinoPlugin.color("&0Choose NPC Skin"));
        ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int slot = 45; slot < 54; slot++) holder.inventory.setItem(slot, filler);
        int start = page * 45;
        for (int slot = 0; slot < 45 && start + slot < skinIds.size(); slot++) {
            String skinId = skinIds.get(start + slot);
            boolean selected = npc.skinId().equalsIgnoreCase(skinId);
            holder.inventory.setItem(slot, item(selected ? Material.LIME_DYE : Material.PLAYER_HEAD,
                    selected ? "&a" + skinId : "&6" + skinId, selected ? "&7Currently selected" : "&7Click to use this skin"));
        }
        if (page > 0) holder.inventory.setItem(45, item(Material.ARROW, "&ePrevious Page"));
        holder.inventory.setItem(49, item(Material.BARRIER, "&cBack to NPC Editor", "&7Page " + (page + 1) + " of " + pages));
        if (page + 1 < pages) holder.inventory.setItem(53, item(Material.ARROW, "&eNext Page"));
        player.openInventory(holder.inventory);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNpcInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getPlayer().hasPermission("casino.npc.admin")) return;
        NpcDefinition npc = engine.definition(event.getRightClicked()); if (npc == null) return;
        boolean usingWand = isWand(event.getPlayer().getInventory().getItemInMainHand());
        if (!usingWand && !event.getPlayer().isSneaking()) return;
        event.setCancelled(true); open(event.getPlayer(), npc);
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (event.getInventory().getHolder() instanceof SkinHolder holder) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getInventory()) return;
            NpcDefinition npc = engine.get(holder.id); if (npc == null) { player.closeInventory(); return; }
            try {
                int slot = event.getSlot(), index = holder.page * 45 + slot;
                if (slot < 45 && index < holder.skinIds.size()) {
                    NpcDefinition updated = npc.withSkin(holder.skinIds.get(index)); engine.update(updated); open(player, updated);
                } else if (slot == 45 && holder.page > 0) openSkins(player, npc, holder.page - 1);
                else if (slot == 49) open(player, npc);
                else if (slot == 53 && (holder.page + 1) * 45 < holder.skinIds.size()) openSkins(player, npc, holder.page + 1);
            } catch (SQLException | RuntimeException exception) { plugin.report(player, "The NPC skin could not be changed.", exception); }
            return;
        }
        if (!(event.getInventory().getHolder() instanceof EditorHolder holder)) return;
        event.setCancelled(true); if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != event.getInventory()) return;
        NpcDefinition npc = engine.get(holder.id); if (npc == null) { player.closeInventory(); return; }
        try {
            switch (event.getSlot()) {
                case 10 -> prompt(player, npc, PromptType.NAME, "Type the NPC's new name, or 'cancel'.");
                case 12 -> {
                    if (event.isRightClick()) prompt(player, npc, PromptType.SKIN, "Type a pack skin ID or Minecraft player name, or 'cancel'.");
                    else openSkins(player, npc, 0);
                }
                case 14 -> save(player, npc.withMovement(npc.movement().next()));
                case 16 -> save(player, npc.withRadius(npc.wanderRadius() + (event.isRightClick() ? -4 : 4)));
                case 26 -> prompt(player, npc, PromptType.BEHAVIOR, "Type a registered behavior ID, such as dialogue, shop, quest, travel, or exchange.");
                case 28 -> save(player, npc.withSpeed(event.isShiftClick() ? 1.0 : npc.speed() + (event.isRightClick() ? -0.1 : 0.1)));
                case 30 -> phrase(player, npc, PromptType.GREETING, event.isShiftClick());
                case 32 -> phrase(player, npc, PromptType.INTERACT, event.isShiftClick());
                case 34 -> phrase(player, npc, PromptType.IDLE, event.isShiftClick());
                case 38 -> save(player, npc.withHome(player.getLocation()));
                case 40 -> { engine.preview(player, npc); player.sendMessage(CasinoPlugin.color("&aShowing the wander boundary.")); }
                case 42 -> save(player, npc.withEnabled(!npc.enabled()));
                case 49 -> {
                    if (!event.isShiftClick()) { player.sendMessage(CasinoPlugin.color("&cShift-click Delete NPC to confirm.")); return; }
                    engine.delete(npc.id()); player.closeInventory(); player.sendMessage(CasinoPlugin.color("&aNPC deleted."));
                }
                default -> { return; }
            }
            NpcDefinition updated = engine.get(npc.id()); if (updated != null && player.getOpenInventory().getTopInventory().getHolder() == holder) render(holder.inventory, updated);
        } catch (SQLException | RuntimeException exception) { plugin.report(player, "The NPC could not be updated.", exception); }
    }

    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof EditorHolder || event.getInventory().getHolder() instanceof SkinHolder) event.setCancelled(true);
    }

    @EventHandler public void onChat(AsyncChatEvent event) {
        Prompt prompt = prompts.remove(event.getPlayer().getUniqueId()); if (prompt == null) return;
        event.setCancelled(true); String input = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        plugin.getServer().getScheduler().runTask(plugin, () -> accept(event.getPlayer(), prompt, input));
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) { prompts.remove(event.getPlayer().getUniqueId()); }

    private void accept(Player player, Prompt prompt, String input) {
        if (input.equalsIgnoreCase("cancel")) { player.sendMessage(CasinoPlugin.color("&7NPC edit cancelled.")); return; }
        NpcDefinition npc = engine.get(prompt.id); if (npc == null) return;
        try {
            NpcDefinition updated = switch (prompt.type) {
                case NAME -> npc.withName(limit(input, 32));
                case SKIN -> {
                    String skin = engine.packs().skin(input) != null || input.contains(":") ? input : "player:" + input;
                    yield npc.withSkin(limit(skin, 80));
                }
                case BEHAVIOR -> withBehavior(npc, limit(input.toLowerCase(Locale.ROOT), 32));
                case GREETING -> addPhrase(npc, NpcStore.PhraseType.GREETING, limit(input, 160));
                case INTERACT -> addPhrase(npc, NpcStore.PhraseType.INTERACT, limit(input, 160));
                case IDLE -> addPhrase(npc, NpcStore.PhraseType.IDLE, limit(input, 160));
            };
            engine.update(updated); player.sendMessage(CasinoPlugin.color("&aNPC updated. Sneak-right-click it to reopen the editor."));
        } catch (SQLException | RuntimeException exception) { plugin.report(player, "The NPC could not be updated.", exception); }
    }

    private void phrase(Player player, NpcDefinition npc, PromptType type, boolean clear) throws SQLException {
        if (clear) {
            NpcDefinition updated = switch (type) {
                case GREETING -> npc.withPhrases(List.of(), npc.interactions(), npc.idlePhrases());
                case INTERACT -> npc.withPhrases(npc.greetings(), List.of(), npc.idlePhrases());
                case IDLE -> npc.withPhrases(npc.greetings(), npc.interactions(), List.of());
                default -> npc;
            };
            save(player, updated); player.sendMessage(CasinoPlugin.color("&aThose phrases were cleared.")); return;
        }
        prompt(player, npc, type, "Type a phrase to add, or 'cancel'. Shift-click the menu button to clear all phrases.");
    }

    private void prompt(Player player, NpcDefinition npc, PromptType type, String message) {
        prompts.put(player.getUniqueId(), new Prompt(npc.id(), type)); player.closeInventory(); player.sendMessage(CasinoPlugin.color("&e" + message));
    }

    private void save(Player player, NpcDefinition npc) throws SQLException { engine.update(npc); }

    private static NpcDefinition addPhrase(NpcDefinition npc, NpcStore.PhraseType type, String phrase) {
        List<String> greeting = new ArrayList<>(npc.greetings()), interaction = new ArrayList<>(npc.interactions()), idle = new ArrayList<>(npc.idlePhrases());
        switch (type) { case GREETING -> greeting.add(phrase); case INTERACT -> interaction.add(phrase); case IDLE -> idle.add(phrase); }
        return npc.withPhrases(greeting, interaction, idle);
    }

    private static NpcDefinition withBehavior(NpcDefinition npc, String behavior) {
        return new NpcDefinition(npc.id(), npc.archetypeId(), npc.displayName(), npc.worldId(), npc.worldName(), npc.homeX(), npc.homeY(), npc.homeZ(), npc.homeYaw(),
                npc.wanderRadius(), npc.movement(), npc.speed(), npc.lookDistance(), npc.skinId(), behavior, npc.greetings(), npc.interactions(), npc.idlePhrases(),
                npc.enabled(), npc.mannequinId(), npc.carrierId());
    }

    private static void render(Inventory inventory, NpcDefinition npc) {
        inventory.clear(); ItemStack filler = item(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int slot = 0; slot < inventory.getSize(); slot++) inventory.setItem(slot, filler);
        inventory.setItem(10, item(Material.NAME_TAG, "&6Name", "&f" + npc.displayName(), "&7Click, then type in chat."));
        inventory.setItem(12, item(Material.PLAYER_HEAD, "&6Skin", "&f" + npc.skinId(), "&7Left-click: choose from skin library", "&7Right-click: enter player name/ID"));
        inventory.setItem(14, item(Material.LEATHER_BOOTS, "&6Movement", "&f" + npc.movement(), "&7Click to toggle stationary/wander."));
        inventory.setItem(16, item(Material.COMPASS, "&6Wander Radius", "&f" + npc.wanderRadius() + " blocks", "&7Left: +4  Right: -4"));
        inventory.setItem(26, item(Material.REPEATER, "&6Behavior Hook", "&f" + npc.behavior(), "&7Click, then type an integration ID."));
        inventory.setItem(28, item(Material.SUGAR, "&6Movement Speed", String.format(Locale.ROOT, "&f%.1f", npc.speed()), "&7Left: +0.1  Right: -0.1", "&7Shift-click: normal speed (1.0)"));
        inventory.setItem(30, item(Material.BELL, "&6Greeting Phrases", "&f" + npc.greetings().size() + " phrases", "&7Included in right-click dialogue.", "&7Click to add. Shift-click to clear."));
        inventory.setItem(32, item(Material.WRITABLE_BOOK, "&6Interaction Phrases", "&f" + npc.interactions().size() + " phrases", "&7Included in right-click dialogue.", "&7Click to add. Shift-click to clear."));
        inventory.setItem(34, item(Material.PAPER, "&6Additional Phrases", "&f" + npc.idlePhrases().size() + " phrases", "&7Included in right-click dialogue.", "&7Click to add. Shift-click to clear."));
        inventory.setItem(38, item(Material.LODESTONE, "&6Set Home Here", "&7Uses your current location and facing."));
        inventory.setItem(40, item(Material.ENDER_EYE, "&aPreview Wander Area", "&7Displays its circular boundary."));
        inventory.setItem(42, item(npc.enabled() ? Material.LIME_DYE : Material.GRAY_DYE, npc.enabled() ? "&aEnabled" : "&7Disabled", "&7Click to toggle."));
        inventory.setItem(49, item(Material.BARRIER, "&cDelete NPC", "&7Shift-click to permanently delete."));
    }

    private static ItemStack item(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material); ItemMeta meta = item.getItemMeta(); meta.setDisplayName(CasinoPlugin.color(name));
        meta.setLore(Arrays.stream(lore).map(CasinoPlugin::color).toList()); item.setItemMeta(meta); return item;
    }
    private static String limit(String input, int max) { if (input.isBlank()) throw new IllegalArgumentException("Value cannot be blank."); return input.length() <= max ? input : input.substring(0, max); }
    private enum PromptType { NAME, SKIN, BEHAVIOR, GREETING, INTERACT, IDLE }
    private record Prompt(UUID id, PromptType type) { }
    private static final class EditorHolder implements InventoryHolder {
        final UUID id; Inventory inventory; EditorHolder(UUID id){this.id=id;} @Override public Inventory getInventory(){return inventory;}
    }
    private static final class SkinHolder implements InventoryHolder {
        final UUID id; final int page; final List<String> skinIds; Inventory inventory;
        SkinHolder(UUID id,int page,List<String> skinIds){this.id=id;this.page=page;this.skinIds=List.copyOf(skinIds);}
        @Override public Inventory getInventory(){return inventory;}
    }
}
