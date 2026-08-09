package com.corporatecraft.casino;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

final class BlackjackMenu implements Listener {
    private final CasinoPlugin plugin;
    private final CasinoLedger ledger;
    private final VaultEconomyGateway economy;
    private final PayoutService payouts;
    private final BlackjackRig rig;
    private final BlackjackGame game;
    private final SecureRandom random = new SecureRandom();
    private final String currencySymbol;
    private final long sessionTimeoutTicks;
    private final Map<UUID, MenuHolder> sessions = new HashMap<>();
    private final Set<String> activeTables = new HashSet<>();

    BlackjackMenu(CasinoPlugin plugin, CasinoLedger ledger, VaultEconomyGateway economy,
                  PayoutService payouts, BlackjackRig rig) {
        this.plugin=plugin; this.ledger=ledger; this.economy=economy; this.payouts=payouts; this.rig=rig;
        currencySymbol = plugin.getConfig().getString("currency-symbol", "$");
        sessionTimeoutTicks = Math.max(5, plugin.getConfig().getLong("card-session-timeout-seconds", 30)) * 20L;
        game = new BlackjackGame();
    }

    void open(Player player) { open(player, null, 0); }
    void open(Player player, Block origin, float yaw) {
        MenuHolder existing = sessions.get(player.getUniqueId());
        if (existing != null) {
            existing.cancelAbandonment();
            redraw(existing, player);
            player.openInventory(existing.inventory);
            existing.cancelAbandonment();
            player.sendMessage(CasinoPlugin.color("&eResumed your active blackjack hand."));
            return;
        }
        recover(player);
        MenuHolder holder = new MenuHolder(player.getUniqueId(), BlackjackGame.WAGER, origin, yaw);
        holder.inventory = plugin.getServer().createInventory(holder, 54, CasinoPlugin.color("&2Blackwake Twenty-One"));
        redraw(holder, player); player.openInventory(holder.inventory);
    }

    @EventHandler public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof MenuHolder holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !holder.playerId.equals(player.getUniqueId())
                || holder.dealing || holder.finishing) return;
        int slot = event.getRawSlot();
        if (holder.round == null) {
            if (slot == 52) deal(player, holder);
            return;
        }
        if (!holder.round.active()) {
            if (slot == 52) {
                holder.round=null; holder.roundId=null; holder.totalWager=null; holder.finishing=false;holder.resolved=false;
                redraw(holder,player);
            }
            return;
        }
        if (slot == 47) {
            int players=holder.round.playerCards().size(),dealers=holder.round.dealerCards().size();
            holder.round.hit();showDrawnCards(holder,players,dealers);actionSound(player);afterAction(player, holder);
        }
        else if (slot == 49) {
            int players=holder.round.playerCards().size(),dealers=holder.round.dealerCards().size();
            holder.round.stand();showDrawnCards(holder,players,dealers);actionSound(player);settle(player, holder);
        }
        else if (slot == 51 && holder.round.canSplit()) split(player, holder);
    }

    @EventHandler public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof MenuHolder) event.setCancelled(true);
    }
    @EventHandler public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof MenuHolder holder)
                || !(event.getPlayer() instanceof Player player) || holder.finishing) return;
        scheduleAbandonment(player, holder);
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        MenuHolder holder = sessions.get(event.getPlayer().getUniqueId());
        if (holder != null && !holder.finishing) scheduleAbandonment(event.getPlayer(), holder);
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) { recover(event.getPlayer()); }

    private void deal(Player player, MenuHolder holder) {
        String tableKey = holder.origin == null ? null : key(holder.origin);
        if (tableKey != null && !activeTables.add(tableKey)) {
            player.sendMessage(CasinoPlugin.color("&cThat blackjack table already has an active hand.")); return;
        }
        try {
            VaultEconomyGateway.Result charge = economy.withdraw(player, holder.wager.doubleValue());
            if (!charge.successful()) { release(holder); player.sendMessage(CasinoPlugin.color("&cBet rejected: " + safeError(charge.error()))); return; }
            try { holder.roundId = ledger.startBlackjackRound(player.getUniqueId(), holder.wager); }
            catch (SQLException exception) { economy.deposit(player, holder.wager.doubleValue()); release(holder); throw exception; }
            BlackjackGame.Round dealt = game.deal(random);
            holder.totalWager = holder.wager; holder.round = dealt; holder.dealing = true;
            sessions.put(player.getUniqueId(), holder);
            if (holder.origin != null) rig.deal(holder.origin, holder.yaw, holder.round);
            redraw(holder, player); player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1, .9f);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                try {
                    if (holder.finishing||holder.resolved) return;
                    holder.dealing = false;
                    if (holder.round.active()) redraw(holder, player); else settle(player, holder);
                } catch (RuntimeException exception) {
                    release(holder); plugin.report(player, "The blackjack deal animation stopped unexpectedly; the wager remains recoverable.", exception);
                }
            }, 20);
        } catch (SQLException | ReflectiveOperationException | RuntimeException exception) {
            release(holder); plugin.report(player, "The blackjack hand could not be started safely.", exception);
        }
    }

    private void split(Player player, MenuHolder holder) {
        try {
            VaultEconomyGateway.Result charge = economy.withdraw(player, holder.wager.doubleValue());
            if (!charge.successful()) { player.sendMessage(CasinoPlugin.color("&cSplit rejected: " + safeError(charge.error()))); return; }
            BigDecimal doubled = holder.wager.multiply(BigDecimal.valueOf(2));
            try { ledger.updateBlackjackWager(holder.roundId, doubled); }
            catch (SQLException exception) { economy.deposit(player, holder.wager.doubleValue()); throw exception; }
            holder.totalWager = doubled;
            holder.round.split();
            if(holder.origin!=null)rig.deal(holder.origin,holder.yaw,holder.round);
            actionSound(player);afterAction(player,holder);
        } catch (SQLException | ReflectiveOperationException | RuntimeException exception) {
            holder.dealing = false;
            if (holder.round != null && !holder.round.active()) settle(player, holder);
            plugin.report(player, "The hand could not be split safely.", exception);
        }
    }

    private void afterAction(Player player, MenuHolder holder) {
        if (holder.round.active()) redraw(holder, player); else settle(player, holder);
    }

    private void showDrawnCards(MenuHolder holder,int previousPlayerCards,int previousDealerCards){
        if(holder.origin!=null)rig.addDrawnCards(holder.origin,holder.yaw,holder.round,previousPlayerCards,previousDealerCards);
    }

    private void settle(Player player, MenuHolder holder) {
        if (holder.finishing || holder.resolved || holder.round == null || holder.round.active()) return;
        holder.finishing = true;
        try {
            BlackjackGame.Settlement settlement = game.settle(holder.round, holder.wager);
            ledger.resolveBlackjackRound(holder.roundId, holder.round, holder.totalWager, settlement);
            if(holder.origin!=null)rig.revealHole(holder.origin,holder.round.dealerCards().get(1));
            holder.resolved=true;redraw(holder, player); release(holder); holder.finishing=false;
            if (settlement.coinCount() > 0 && player.isOnline()) payouts.deliverPending(player);
            if (player.isOnline()) player.playSound(player.getLocation(),
                    holder.round.result() == BlackjackGame.Result.DEALER_WIN ? Sound.BLOCK_NOTE_BLOCK_BASS
                            : Sound.ENTITY_PLAYER_LEVELUP, 1, holder.round.result() == BlackjackGame.Result.DEALER_WIN ? .6f : 1);
        } catch (SQLException | RuntimeException exception) {
            release(holder); plugin.report(player, "The blackjack result could not finish cleanly; unresolved wagers remain refundable and winnings remain pending.", exception);
        }
    }

    private void redraw(MenuHolder holder, Player player) {
        Inventory inv=holder.inventory; inv.clear();
        inv.setItem(4, item(Material.WRITABLE_BOOK, "&6Blackwake Twenty-One",
                "&7Eight decks; dealer hits soft 17.", "&7Doubling disabled; split once with equal ranks.",
                "&7Win: 10D  Blackjack: 11D  Push: 5D",
                "&7Closed hands can be resumed before the timeout."));
        if (holder.round == null) {
            String wallet; try { wallet=money(BigDecimal.valueOf(economy.balance(player))); }
            catch (ReflectiveOperationException exception) { wallet="unavailable"; }
            inv.setItem(52, item(Material.PAPER, "&aDEAL", "&7Wager: "+money(holder.wager), "&7Wallet: "+wallet));
            return;
        }
        boolean reveal = !holder.round.active();
        List<BlackjackGame.Card> dealer=holder.round.dealerCards();
        for (int i=0; i<dealer.size() && i<9; i++) inv.setItem(10+i,
                i==1 && !reveal ? hiddenCard() : card(dealer.get(i)));
        List<List<BlackjackGame.Card>> hands=holder.round.playerHands();
        for(int hand=0;hand<hands.size();hand++)for(int c=0;c<hands.get(hand).size()&&c<8;c++)inv.setItem((hand==0?28:37)+c,card(hands.get(hand).get(c)));
        int shownDealer = reveal ? holder.round.dealerValue().total() : BlackjackGame.value(List.of(dealer.getFirst())).total();
        inv.setItem(19, item(Material.IRON_NUGGET,"&fDealer: "+shownDealer+(reveal?"":" + ?")));
        inv.setItem(45, item(Material.GOLD_NUGGET,"&eActive hand "+(holder.round.activeHandIndex()+1)+": "+holder.round.playerValue().total(),
                holder.round.playerValue().soft()?"&7Soft hand (Ace counts as 11)":"&7Hard hand"));
        if (holder.round.active() && !holder.dealing) {
            inv.setItem(47,item(Material.LIME_DYE,"&aHIT","&7Take another card"));
            inv.setItem(49,item(Material.RED_DYE,"&cSTAND","&7End your turn"));
            if (holder.round.canSplit()) inv.setItem(51,item(Material.GOLD_BLOCK,"&6SPLIT",
                    "&7Add "+money(holder.wager),"&7No resplitting"));
        } else if (holder.dealing) inv.setItem(49,item(Material.CLOCK,"&eDealing opening hand..."));
        else {
            inv.setItem(49, resultItem(holder));
            inv.setItem(52,item(Material.PAPER,"&aNEW HAND","&7Keep this wager and deal again"));
        }
    }

    private ItemStack resultItem(MenuHolder holder) {
        return switch (holder.round.result()) {
            case PLAYER_BLACKJACK -> item(Material.DIAMOND_BLOCK,"&bBLACKJACK!","&7Paid 11 Doubloons");
            case PLAYER_WIN -> item(Material.GOLD_BLOCK,"&6YOU WIN!","&7Paid 2x in doubloons");
            case PUSH -> item(Material.IRON_BLOCK,"&fPUSH","&7Wager returned as doubloons");
            case DEALER_WIN -> item(Material.COAL_BLOCK,"&8DEALER WINS","&7No payout");
            case MIXED -> item(Material.GOLD_BLOCK,"&6SPLIT RESULTS","&7Paid "+game.settle(holder.round,holder.wager).coinCount()+" Doubloons");
            case ACTIVE -> item(Material.CLOCK,"&eHand active");
        };
    }
    private static ItemStack card(BlackjackGame.Card card) {
        boolean red=card.suit()==BlackjackGame.Suit.HEARTS || card.suit()==BlackjackGame.Suit.DIAMONDS;
        ItemStack item=item(Material.PAPER,(red?"&c":"&f")+rank(card.rank())+" of "+suit(card.suit()));
        ItemMeta meta=item.getItemMeta();meta.setItemModel(org.bukkit.NamespacedKey.fromString(BlackjackCardModels.id(card)));
        item.setItemMeta(meta);return item;
    }
    private static ItemStack hiddenCard() {
        ItemStack item=item(Material.PAPER,"&8Dealer's hidden card");ItemMeta meta=item.getItemMeta();
        meta.setItemModel(org.bukkit.NamespacedKey.fromString(BlackjackCardModels.backId()));item.setItemMeta(meta);return item;
    }
    private static String rank(BlackjackGame.Rank rank) { return switch(rank) {
        case ACE->"Ace"; case JACK->"Jack"; case QUEEN->"Queen"; case KING->"King";
        default -> String.valueOf(rank.ordinal()+1);
    }; }
    private static String suit(BlackjackGame.Suit suit) { return switch(suit) {
        case SPADES->"Spades"; case HEARTS->"Hearts"; case CLUBS->"Clubs"; case DIAMONDS->"Diamonds";
    }; }
    private void recover(Player player) {
        if (sessions.containsKey(player.getUniqueId())) return;
        try {
            BigDecimal refund=ledger.abandonedBlackjackWager(player.getUniqueId()); if (refund.signum()==0) return;
            VaultEconomyGateway.Result result=economy.deposit(player,refund.doubleValue());
            if (!result.successful()) { player.sendMessage(CasinoPlugin.color("&cA blackjack refund is pending: "+safeError(result.error()))); return; }
            ledger.markBlackjackRefunded(player.getUniqueId());
            player.sendMessage(CasinoPlugin.color("&aRefunded "+money(refund)+" from an interrupted blackjack hand."));
        } catch (SQLException | ReflectiveOperationException exception) { plugin.report(player,"An interrupted blackjack wager could not be refunded yet.",exception); }
    }
    private void scheduleAbandonment(Player player, MenuHolder holder) {
        if (holder.round == null || !holder.round.active() || holder.finishing || holder.resolved) return;
        holder.cancelAbandonment();
        holder.abandonment = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            holder.abandonment = null;
            if (sessions.get(holder.playerId) != holder || holder.round == null || !holder.round.active()
                    || holder.finishing || holder.resolved) return;
            try {
                int players=holder.round.playerCards().size(),dealers=holder.round.dealerCards().size();
                while(holder.round.active())holder.round.stand();showDrawnCards(holder,players,dealers);settle(player, holder);
                if (player.isOnline()) player.sendMessage(CasinoPlugin.color("&eYour abandoned blackjack hand automatically stood."));
            } catch (RuntimeException exception) {
                release(holder); plugin.report(player, "The abandoned blackjack hand could not be completed safely.", exception);
            }
        }, sessionTimeoutTicks);
    }
    private void release(MenuHolder holder) { holder.cancelAbandonment();sessions.remove(holder.playerId); if(holder.origin!=null) activeTables.remove(key(holder.origin)); }
    private void actionSound(Player player) { player.playSound(player.getLocation(),Sound.ITEM_BOOK_PAGE_TURN,.8f,1.1f); }
    private String money(BigDecimal amount){return currencySymbol+amount.setScale(2,java.math.RoundingMode.HALF_UP);}
    private static String safeError(String error){return error==null||error.isBlank()?"economy transaction failed":error;}
    private static String key(Block b){return b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ();}
    private static ItemStack item(Material material,String name,String...lore){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(CasinoPlugin.color(name));meta.setLore(java.util.Arrays.stream(lore).map(CasinoPlugin::color).toList());item.setItemMeta(meta);return item;}

    private static final class MenuHolder implements InventoryHolder {
        private final UUID playerId; private BigDecimal wager,totalWager; private final Block origin; private final float yaw;
        private Inventory inventory; private BlackjackGame.Round round; private UUID roundId; private boolean dealing,finishing,resolved;private BukkitTask abandonment;
        private MenuHolder(UUID playerId,BigDecimal wager,Block origin,float yaw){this.playerId=playerId;this.wager=wager;this.origin=origin;this.yaw=yaw;}
        private void cancelAbandonment(){if(abandonment!=null){abandonment.cancel();abandonment=null;}}
        @Override public Inventory getInventory(){return inventory;}
    }
}
