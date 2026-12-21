package com.bestgearsetup;

import com.bestgearsetup.account.*;
import com.bestgearsetup.bank.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.bestgearsetup.live.*;
import com.bestgearsetup.search.*;
import com.bestgearsetup.supplies.*;
import com.bestgearsetup.ui.*;
import com.google.gson.Gson;
import com.google.inject.Provides;
import java.awt.*;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.JComponent;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.*;
import net.runelite.api.gameval.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.*;
import net.runelite.client.eventbus.*;
import net.runelite.client.events.*;
import net.runelite.client.game.*;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.*;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.colorpicker.*;
import net.runelite.client.ui.overlay.*;
import net.runelite.client.util.Text;
import static com.bestgearsetup.Options.*;
import static java.util.Collections.*;
import static javax.swing.SwingUtilities.*;

@Slf4j
@PluginDescriptor(
    name = "Best Gear Setup",
    description = "Find the best gear setup for any monster, using your owned items or a budget",
    tags = {"gear", "setup", "dps", "bis", "best", "calculator", "bank", "budget", "boss", "slayer", "optimizer"}
)
public class BestGearSetupPlugin extends Plugin implements SetupActions {
    /** Ticks without combat before an encounter ends, about ten seconds: longer than any attack or phase gap. */
    private static final int ENGAGEMENT_TICKS = 16;
    private static final long PRICES_MILLIS = 300_000;
    /** The longest setting value an extension may store: far above any real list of locks, items or spells. */
    private static final int MAX_SETTING_LENGTH = 65_536;
    /** Settings that change neither a search nor the sidebar. */
    private static final List<String> NO_SEARCH_KEYS = Arrays.asList("showMenuOption", "activeEncounter", GUIDE_KEY,
        HIGHLIGHT_BANK_GEAR_KEY, BANK_HIGHLIGHT_COLOR_KEY,
        HIGHLIGHT_INVENTORY_GEAR_KEY, HIGHLIGHT_INVENTORY_SPEC_KEY, HIGHLIGHT_INVENTORY_OTHER_KEY, INVENTORY_HIGHLIGHT_COLOR_KEY);

    @Inject Client client;

    @Inject ClientThread clientThread;

    @Inject ClientToolbar clientToolbar;


    @Inject Options config;

    @Inject private ConfigManager configManager;

    @Inject GameDataLoader api;

    /** The client's Gson; Plugin Hub builds reject plugins that create their own. */
    @Inject private Gson gson;

    @Inject ItemManager itemManager;

    @Inject private SpriteManager spriteManager;

    @Inject private SkillIconManager skillIconManager;

    @Inject private OverlayManager overlayManager;

    @Inject private BankOverlay bankOverlay;

    @Inject private InventoryOverlay inventoryOverlay;

    @Inject private BankView bankView;

    private BankButton bankButton;
    private MonsterIcons monsterIcons;

    @Inject private PartyService partyService;

    private LiveSpecs liveSpecs;
    /** A {@link PartySpecs}, held as Object so this class never loads the Special Attack Counter's classes. */
    private Object partySpecs;

    @Inject EventBus eventBus;

    @Inject PluginManager pluginManager;

    @Inject private ColorPickerManager colorPickerManager;

    enum Highlight { GEAR, SPEC, OTHER, BANK_ONLY }

    /** One immutable selection shared by both overlays, replaced when the sidebar changes the plan. */
    @Getter(lombok.AccessLevel.PACKAGE)
    private volatile Map<Integer, Highlight> highlights = Map.of();

    /** All highlighted item IDs for the bank, regardless of the inventory display choices. */
    public Set<Integer> getBankHighlightIds(){ return highlights.keySet(); }

    @Getter @Inject
    OwnedItems ownedItems;

    Sidebar panel;
    private NavigationButton navButton;
    ExecutorService executor;
    @Getter volatile Game gameData;
    volatile Future<?> search;
    final AtomicInteger searchGeneration = new AtomicInteger();
    /** Runs searches on the search thread; reads {@link #api} only then, as Guice and tests set it after construction. */
    SearchRunner runner = new SearchRunner(() -> api, searchGeneration, this::onPanel, this::recalculate,
        () -> searchFailed = true);
    /** Work {@link #offThread} queued for the search thread. */
    private final Queue<Runnable> recalculations = new ConcurrentLinkedQueue<>();
    /** Bumped on startup and shutdown so loading work queued by an earlier run cannot publish into this one. */
    final AtomicInteger lifecycle = new AtomicInteger();
    private volatile Map<Integer, Long> prices = emptyMap();
    /** Client thread: the Grand Exchange prices last read, the catalogue they are of and when ({@link #gePrices}). */
    private Map<Integer, Long> gePrices;
    private Game pricedGame;
    private long pricedAt;
    /** The shop stock the latest search priced with (No GE), or null. */
    private volatile ShopStock shopPrices;
    /** What shops sell this account, as Field Guide last said; null while Field Guide is off. No GE needs it. */
    private volatile ShopStock fieldGuideShops;
    /** Immutable Field Guide stock for extensions, which cannot share our classes. */
    private volatile Map<String, Object> shopMessage = Map.of();
    private volatile int profileGeneration;
    /** The plugin whose panel the sidebar hosts (Swing thread), and the plugins sent the account snapshot. */
    private String extensionId;
    /** The extension's Version entry is picked: the bank follows its layout, and the result's own waits here. */
    private volatile boolean extensionShown;
    private volatile Runnable resultBank = () -> { };
    private final Set<String> accountReplies = ConcurrentHashMap.newKeySet();
    /** Plugins due an account snapshot, and whether the Swing thread is asked to post them ({@link #sendAccount}). */
    private final Set<String> accountQueue = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean accountQueued = new AtomicBoolean();
    volatile Summary lastSearched;
    /** The hosted extension's own search item that is searched in place of a monster, or null. */
    private volatile String extensionTarget;
    /** Whether that target is on the Slayer task, as its search resolved the Slayer task setting. */
    private volatile boolean searchedOnTask;
    /** Equipment ids and their variants: the only ownership changes that can alter a result. */
    volatile Set<Integer> gearIds = emptySet();
    /** Last levels written to the profile; client thread only. */
    private String lastRememberedLevels;
    /** Ownership the latest search was computed with; null when no results depend on it. */
    volatile Set<Integer> searchOwned;
    /** The latest search's mode: Inventory + equipped only compares carried items alone. */
    volatile SearchMode searchMode;
    /** Stack sizes and ammo quantity the latest search was computed with. */
    volatile Map<Integer, Long> searchQuantities;
    volatile int searchAmmoCount;
    /**
     * Stack sizes at the last relevant supply change since the search, or null if none; only a further change
     * restarts the settle timer.
     */
    private volatile Map<Integer, Long> observedQuantities;
    /** Ammunition and thrown weapons (and their variants): the stacks whose size can alter a result. */
    volatile Set<Integer> consumableIds = emptySet();
    /** Swing thread only: waits for a changing stack to settle (e.g. while firing) before searching again. */
    javax.swing.Timer supplyRefresh;
    /** How long a stack must stay unchanged before a quantity-only change reruns the search. */
    int supplySettleMillis = 5000;
    /** The bank, inventory or worn equipment changed since the last tick. Client thread only. */
    private boolean containersChanged;
    /** Optional Dude, Where's My Stuff? storage; null while the plugin is stopped. */
    StoredItemsBridge storedItemsBridge;
    /** Read and written on the client thread only. */
    private NPC lookupTarget;
    /** Client thread: the followed NPC and id, and the NPC you are in combat with and the tick it was last seen. */
    private NPC activeTarget;
    private int activeTargetId = -1;
    private NPC engagedNpc;
    private int engagedTick;
    /** Bumped when following stops or a search is cleared, so a queued selection is dropped. */
    private final AtomicInteger activeSequence = new AtomicInteger();
    /** A theme change is queued for the panel; the theme and Custom theme keys saved together re-theme it once. */
    private final AtomicBoolean themeQueued = new AtomicBoolean();
    /** Whether the latest search failed, whether it read a live NPC (its task location), and its live raid scaling. */
    volatile boolean searchFailed, searchedLive;
    volatile List<Object> searchedRaid;
    /** Swing thread only: whether this run has started loading the bundled data. */
    private boolean dataRequested;

    @Provides Options provideConfig(ConfigManager configManager){ return configManager.getConfig(Options.class); }

    @Override protected void startUp(){
        // Before any event handler can reach ownership rules (bank and inventory changes).
        OwnershipRules.init(gson);
        lifecycle.incrementAndGet();
        // "Yama tank on Magic" (+60 Magic defence) became the default phase; drop the retired value.
        if("YAMA_MAGIC_TANK".equals(configManager.getConfiguration(GROUP, PHASE_KEY)))
            configManager.unsetConfiguration(GROUP, PHASE_KEY);
        executor = Executors.newSingleThreadExecutor(r -> {
            var t = new Thread(r, "best-gear-setup");
            t.setDaemon(true);
            // On machines with few cores the game's own threads must win: searching takes longer instead of
            // the client stuttering.
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        migratePreferences();
        Theme.setCustom(config.customTheme());
        Theme.use(config.theme());
        panel = new Sidebar(this, config, itemManager, spriteManager, skillIconManager);
        monsterIcons = new MonsterIcons(client, clientThread);
        panel.setIcons(monsterIcons::get);
        panel.showGuide(!"true".equals(configManager.getConfiguration(GROUP, GUIDE_KEY)));
        panel.reloadSeenChanges();
        navButton = NavigationButton.builder().tooltip("Best Gear Setup").icon(Sidebar.createNavIcon()).priority(8)
            .panel(panel).build();
        clientToolbar.addNavigation(navButton);
        overlayManager.add(bankOverlay);
        overlayManager.add(inventoryOverlay);
        eventBus.register(bankView);
        bankButton = new BankButton(client, clientThread, bankView);
        bankButton.onLayout = () -> onPanel(p -> p.guideDone("bank"));
        eventBus.register(bankButton);
        bankButton.start();
        liveSpecs = new LiveSpecs(client, clientThread, config, this::liveSpecsChanged);
        eventBus.register(liveSpecs);
        try {
            Object bridge = new PartySpecs(client, clientThread, partyService, liveSpecs);
            eventBus.register(bridge);
            partySpecs = bridge;
        } catch(LinkageError e){
            // The Special Attack Counter's classes are missing or changed: only own specials are tracked.
            log.warn("Party specs unavailable; tracking own specs only", e);
        }

        ownedItems.load();
        storedItemsBridge = new StoredItemsBridge(configManager, eventBus, ownedItems);
        eventBus.register(storedItemsBridge);
        panel.updateOwnedStatus();
        // Enabled while logged in: no container event fires until something changes, so read them now.
        clientThread.invokeLater(this::readLiveContainers);
        // Loading waits for the game cache (login screen), so live wear levels can be read; see onGameStateChanged.
        dataRequested = false;
        if(cacheReady()) requestGameData();
    }

    /** Field Guide answers if it's running, once this plugin can hear it; if it starts later, its "ready" asks again. */
    @Subscribe public void onPluginChanged(PluginChanged event){
        if(event.getPlugin() == this && event.isLoaded()){
            askFieldGuideForShops();
            // Extensions offer their panels again.
            eventBus.post(new PluginMessage("bestgearsetup", "ready"));
        }
    }

    private void askFieldGuideForShops(){
        eventBus.post(new PluginMessage("fieldguide", "shopAccess", Map.of("reply", "bestgearsetup", "version", 1)));
    }

    @Override protected void shutDown(){
        fieldGuideShops = null;
        shopMessage = Map.of();
        lifecycle.incrementAndGet();
        searchGeneration.incrementAndGet();
        // Release the setups (and through them the catalogue) and stop running searches from storing more.
        runner.tabCache.clear();
        SearchInputs.SHARED.clear();
        monsterIcons.stop();
        overlayManager.remove(bankOverlay);
        overlayManager.remove(inventoryOverlay);
        eventBus.unregister(bankView);
        eventBus.unregister(bankButton);
        bankButton.stop();
        bankButton = null;
        eventBus.unregister(liveSpecs);
        liveSpecs = null;
        StoredItemsBridge bridge = storedItemsBridge;
        storedItemsBridge = null;
        eventBus.unregister(bridge);
        // The bridge and settling ownership belong to the client thread.
        clientThread.invoke(bridge::reset);
        if(partySpecs != null){
            eventBus.unregister(partySpecs);
            partySpecs = null;
        }
        setBankHighlightedSetup(null);
        // The lifecycle guard skips the usual refresh: release the layout and restore dragging unconditionally.
        clientThread.invokeLater(bankView::clear);
        clientToolbar.removeNavigation(navButton);
        // RuneLite stops plugins on the Swing thread: hand the hosted panel back, detached.
        if(extensionId != null){
            panel.host(null, null, null, List.of(), Map.of());
            unhost();
            extensionId = null;
        }
        accountReplies.clear();
        accountQueue.clear();
        // Running work stops itself on the lifecycle and search generations bumped above.
        executor.shutdown();
        executor = null;
        panel = null;
        navButton = null;
        gameData = null;
        gearIds = emptySet();
        consumableIds = emptySet();
        forgetSearch();
        dropTarget();
        if(supplyRefresh != null) supplyRefresh.stop();
    }

    /** Swing thread, later: act on the panel unless the plugin has stopped by then. */
    private void onPanel(Consumer<Sidebar> action){
        invokeLater(() -> {
            if(panel != null) action.accept(panel);
        });
    }

    /** As {@link #onPanel(Consumer)}, and only while the search of this generation is still the current one. */
    void onPanel(int generation, Consumer<Sidebar> action){
        onPanel(p -> {
            if(generation == searchGeneration.get()) action.accept(p);
        });
    }

    private boolean cacheReady(){ return client.getGameState().getState() >= GameState.LOGIN_SCREEN.getState(); }

    /**
     * Swing thread: load the bundled data once per plugin run. A plugin enabled at client launch starts before
     * the game cache has loaded, so loading waits until the client reaches the login screen.
     */
    private void requestGameData(){
        if(executor == null || dataRequested) return;
        dataRequested = true;
        int life = lifecycle.get();
        Sidebar target = panel;
        executor.submit(() -> loadGameData(life, target));
    }

    /**
     * Load the bundled data for one plugin run. Results are published on the Swing thread, where startup and
     * shutdown also run, and only while that run is current: a later run never receives an earlier run's data.
     */
    private void loadGameData(int life, Sidebar target){
        try {
            Game bundled = api.loadGameData();
            // Build ownership identities here, from the catalogue just read, off the Swing and client threads.
            OwnershipRules.load();
            Game data = prepareGameData(bundled);
            if(life != lifecycle.get() || data == null) return;
            // Without live cache identities, folded cosmetics are neither listed nor owned: retry on the next state change.
            boolean incomplete = data == bundled;
            var gear = SearchInputs.gearIds(data);
            var consumables = SearchInputs.consumableIds(data);
            invokeLater(() -> {
                if(life == lifecycle.get()){
                    // Searches of the earlier catalogue can no longer read or store tabs (see findBestSetup).
                    runner.tabCache.clear();
                    gameData = data;
                    gearIds = gear;
                    consumableIds = consumables;
                    target.onDataLoaded(data);
                    if(incomplete) dataRequested = false;
                }
            });
        } catch(IOException | RuntimeException e){
            if(life != lifecycle.get()) return;
            log.warn("Unable to load game data", e);
            invokeLater(() -> {
                if(life == lifecycle.get())
                    target.showLoadError("Could not read the bundled game data: " + e.getMessage());
            });
        }
    }

    /**
     * Raise bundled wear levels to any stricter level in the live game cache, so a game update that changes an
     * item's parameters takes effect without a new snapshot. Runs before the data is published; the cache is
     * read on the client thread and skipped if the client is not ready.
     *
     * @return prepared catalogue, or null if waiting for the client thread was interrupted
     */
    private Game prepareGameData(Game data){
        if(!cacheReady()){
            log.debug("Game cache not loaded; using the bundled wear levels");
            return data;
        }
        CompletableFuture<Game> read = new CompletableFuture<>();
        clientThread.invoke(() -> {
            try {
                // Prepare a separate snapshot: a timed-out or stale callback cannot mutate published data.
                Game prepared = data.withMonsters(gson, data.getMonsters());
                prepared.addVariantItems(gson, id -> client.getItemDefinition(id).getName(),
                    id -> client.getItemDefinition(id).isTradeable());
                int raised = 0;
                for(Gear item : prepared.allItems())
                    raised += EquipmentRequirements.get().resolve(item, client.getItemDefinition(item.getId()))
                        .raise(item) ? 1 : 0;
                log.debug("Live cache raised wear levels on {} items", raised);
                read.complete(prepared);
            } catch(RuntimeException e){
                read.completeExceptionally(e);
            }
        });
        try {
            return read.get(10, TimeUnit.SECONDS);
        } catch(InterruptedException e){
            return null;
        } catch(ExecutionException | TimeoutException e){
            log.warn("Live cache identities unavailable; using the bundled catalogue until the next retry", e);
            return data;
        }
    }

    /** Retry after the bundled data failed to load. */
    public void reloadGameData(){
        dataRequested = false;
        requestGameData();
    }

    // ------------------------------------------------------------ events

    @Subscribe public void onGameStateChanged(GameStateChanged event){
        if(event.getGameState() != GameState.LOGGED_IN) dropTarget();
        // Logging out may switch accounts, so recorded storage is dropped; a world hop keeps the account and its storage.
        if(event.getGameState() == GameState.LOGIN_SCREEN && storedItemsBridge != null)
            storedItemsBridge.reset();
        if(event.getGameState().getState() >= GameState.LOGIN_SCREEN.getState())
            invokeLater(this::requestGameData);
        if(event.getGameState().getState() < GameState.LOGGING_IN.getState()){
            ownedItems.clearEquipped();
            onPanel(Sidebar::updateOwnedStatus);
        }
    }

    /** Client thread: take the current inventory and equipment, as if their containers had just changed. */
    private void readLiveContainers(){
        if(client.getGameState() != GameState.LOGGED_IN) return;
        for(int containerId : new int[]{InventoryID.INV, InventoryID.WORN}){
            var container = client.getItemContainer(containerId);
            if(container != null) ownedItems.onContainerChanged(containerId, container);
        }
        // Nothing is moving: publish what was read rather than waiting for it to settle.
        ownedItems.rebuild();
        onPanel(Sidebar::updateOwnedStatus);
        sendAccount(accountReplies);
    }

    @Subscribe public void onItemContainerChanged(ItemContainerChanged event){
        // Storing or retrieving items moves them through the inventory: ask DWMS for its storage again. Firing
        // ammunition only shrinks a stack, so it asks only once the last of it is gone.
        if(ownedItems.onContainerChanged(event.getContainerId(), event.getItemContainer()))
            containersChanged = true;
        onPanel(Sidebar::updateOwnedStatus);
    }

    /**
     * Client thread: RuneLite delivers the tick's container events before GameTick. Ownership is published once
     * its totals agree on two consecutive ticks, after Dude, Where's My Stuff? has answered when it was asked.
     */
    @Subscribe public void onGameTick(GameTick event){
        StoredItemsBridge bridge = storedItemsBridge;
        if(bridge != null && client.getGameState() == GameState.LOGGED_IN && bridge.request(containersChanged)){
            containersChanged = false;
            int life = lifecycle.get();
            // DWMS queues its reply on the client thread; queue behind it before checking ownership.
            clientThread.invokeLater(() -> {
                if(life == lifecycle.get() && bridge == storedItemsBridge)
                    settleOwnedItems(bridge.complete());
            });
        } else {
            containersChanged = false;
            settleOwnedItems(false);
        }
        followCombat();
    }

    /** Client thread: once per tick, follow the NPC you are in combat with; new instances and transformed ids each get a search. */
    private void followCombat(){
        Player player = config.activeEncounter() && client.getGameState() == GameState.LOGGED_IN ? client.getLocalPlayer() : null;
        boolean following = player != null;
        // Targeting alone (clicking or walking up to an NPC) is not combat; it is once the NPC attacks you back.
        if(following && player.getInteracting() instanceof NPC && player.getInteracting().getInteracting() == player)
            engage((NPC) player.getInteracting());
        NPC npc = following ? engaged() : null;
        if(npc != null && npc == activeTarget && npc.getId() == activeTargetId) return;
        if(npc == null || !isAttackable(npc)){
            if(activeTarget != null) dropTarget();
            return;
        }
        Game data = gameData;
        if(data == null) return;
        // Remembered even without a match, so an NPC missing from the data isn't looked up every tick.
        activeTarget = npc;
        int npcId = npc.getId();
        activeTargetId = npcId;
        Summary match = data.matchNpc(npcId, npc.getName(), npc.getCombatLevel());
        if(match == null && !extensionShown) return;
        lookupTarget = npc;
        // Either way a selection still queued for an earlier target is dropped.
        int sequence = activeSequence.incrementAndGet();
        // A changed raid level, party or path level makes the shown results stale.
        boolean same = match != null && showsSameType(match) && liveRaid(npc, match).key().equals(searchedRaid);
        if(same && !extensionShown) return;
        onPanel(p -> {
            // Offer even a return to the original target, but keep reusable results if the extension ignores it.
            if(sequence == activeSequence.get() && config.activeEncounter()
                && !followInExtension(data, npcId, match) && match != null && !same)
                p.selectMonster(match, true);
        });
    }

    /** Swing thread: a visible plan can select the target synchronously before a search replaces it. */
    private boolean followInExtension(Game data, int npcId, Summary match){
        if(!extensionShown || extensionId == null) return false;
        // Several catalog entries can share an NPC id, even across fights (the two Nightmare totems).
        List<String> monsters = new ArrayList<>();
        // Some targets, such as the ejected Warden cores, have no independent catalog entry.
        if(match != null){ monsters.add(match.getName()); }
        for(Summary variant : data.getMonsters())
            if(variant != match && variant.getIds().contains(npcId)) monsters.add(variant.getName());
        var handled = new AtomicBoolean();
        eventBus.post(new PluginMessage(extensionId, "encounter",
            Map.of("version", 1, "npcId", npcId, "monsters", monsters, "handled", handled)));
        return handled.get();
    }

    /**
     * Whether the results shown (or being searched) fit this monster: the same variant, searched for a live NPC.
     * Another NPC of the type then needs no new search.
     */
    boolean showsSameType(Summary match){
        Summary last = lastSearched;
        return last != null && last.getId() == match.getId() && last.getName().equals(match.getName())
            && searchedLive && !searchFailed;
    }

    /** Client thread: the live raid scaling a search for this NPC reads; none without one or with Use active raid off. */
    private LiveRaid liveRaid(NPC npc, Summary summary){
        return npc == null || !config.autoRaid() ? new LiveRaid() : LiveRaid.read(client, summary);
    }

    /** Your own hits, blocked or not, mark the NPC you are fighting. */
    @Subscribe public void onHitsplatApplied(HitsplatApplied event){
        if(event.getActor() instanceof NPC && event.getHitsplat().isMine())
            engage((NPC) event.getActor());
    }

    @Subscribe public void onNpcDespawned(NpcDespawned event){
        if(event.getNpc() == engagedNpc) engagedNpc = null;
    }

    private void dropTarget(){
        activeTarget = null;
        activeTargetId = -1;
        engagedNpc = null;
        activeSequence.incrementAndGet();
    }

    /** Client thread: record combat with an NPC. With several in combat (AoE, chinning) the one you target leads. */
    private void engage(NPC npc){
        Player player = client.getLocalPlayer();
        if(npc != engagedNpc && engaged() != null && (player == null || player.getInteracting() != npc)) return;
        engagedNpc = npc;
        engagedTick = client.getTickCount();
    }

    /** Client thread: the NPC you are in combat with, or null once it has died or combat with it has lapsed. */
    private NPC engaged(){
        NPC npc = engagedNpc;
        if(npc != null && (npc.getHealthRatio() == 0 || npc.isDead() || client.getTickCount() - engagedTick > ENGAGEMENT_TICKS)){
            engagedNpc = null;
            return null;
        }
        return npc;
    }

    /** Client thread: publish settled ownership, then search again if gear was really gained or lost. */
    private void settleOwnedItems(boolean locationsChanged){
        var idsBefore = ownedItems.snapshot();
        boolean changed = ownedItems.settle();
        if(changed){
            invalidateIfOwnershipChanged();
            sendAccount(accountReplies);
        }
        // Firing ammunition only changes stack sizes: repaint the owned markers, but rebuild the Gear lists only
        // when items come or go, or recorded storage changes.
        boolean listsChanged = locationsChanged || ownedItems.snapshot() != idsBefore;
        if(changed || listsChanged)
            onPanel(listsChanged ? Sidebar::onManualOwnedChanged : Sidebar::updateOwnedStatus);
    }

    /**
     * Results are valid only for the items owned when they were computed: if equipment was gained or lost since,
     * discard them and search again with the new ownership. A changed ammunition or thrown-weapon stack that
     * affects the requested ammo quantity searches again once the stack stops changing, so firing doesn't restart
     * the search every attack. Food, potions and other non-gear changes are ignored.
     */
    void invalidateIfOwnershipChanged(){
        Set<Integer> before = searchOwned;
        if(before == null || lastSearched == null) return;
        SearchMode mode = searchMode;
        var now = ownedItems.capture(mode).getIds();
        if(before != now && gearOwnershipDiffers(before, now, gearIds)){
            searchOwned = now;
            rerun();
            return;
        }
        // Compare with the last observed supply, not the search's: unrelated container events (food, potions)
        // must not keep pushing back the refresh of a stack that has already settled.
        var quantities = ownedItems.capture(mode).getQuantities();
        Map<Integer, Long> observed = observedQuantities;
        if(supplyDiffers(observed != null ? observed : searchQuantities, quantities, consumableIds, searchAmmoCount)){
            observedQuantities = quantities;
            invokeLater(this::scheduleSupplyRefresh);
        }
    }

    /** Swing thread: (re)start the settle timer; each further relevant stack change pushes the refresh back. */
    void scheduleSupplyRefresh(){
        if(supplyRefresh == null){
            supplyRefresh = new javax.swing.Timer(supplySettleMillis, e -> refreshSupply());
            supplyRefresh.setRepeats(false);
        }
        supplyRefresh.setInitialDelay(supplySettleMillis);
        supplyRefresh.restart();
    }

    /** Swing thread: the stack has settled; search again if it still differs from the one the results used. */
    void refreshSupply(){
        var now = ownedItems.capture(searchMode).getQuantities();
        if(searchOwned != null && supplyDiffers(searchQuantities, now, consumableIds, searchAmmoCount)){
            searchQuantities = now;
            observedQuantities = null;
            rerun();
        }
    }

    /**
     * Whether a held stack changed in a way the search could see: only the part of each stack up to the requested
     * ammo quantity matters, so a large stack shrinking above that quantity changes nothing.
     */
    static boolean supplyDiffers(Map<Integer, Long> before, Map<Integer, Long> now, Set<Integer> consumables,
        long ammoCount){
        return before != null && ammoCount > 0 && consumables.stream().anyMatch(id ->
            Math.min(before.getOrDefault(id, 0L), ammoCount) != Math.min(now.getOrDefault(id, 0L), ammoCount));
    }

    static boolean gearOwnershipDiffers(Set<Integer> before, Set<Integer> now, Set<Integer> gear){
        return gear.stream().anyMatch(id -> before.contains(id) != now.contains(id));
    }

    @Subscribe public void onRuneScapeProfileChanged(RuneScapeProfileChanged event){
        profileGeneration++;
        extensionShown = false;
        dropTarget();
        int generation = searchGeneration.incrementAndGet();
        runner.tabCache.clear();
        setBankHighlightedSetup(null);
        if(search != null) search.cancel(false);
        // Loaded first: forgetting the search sends the account's items to an extension.
        ownedItems.load();
        forgetSearch();
        lastRememberedLevels = null;
        StoredItemsBridge bridge = storedItemsBridge;
        if(bridge != null) clientThread.invoke(bridge::reset);
        onPanel(p -> {
            if(generation == searchGeneration.get()){
                p.resetExtension();
                p.clearResults("Account changed. Click " + Theme.text("searchLabel")
                    + " to use this account's levels and items.");
            }
            p.syncFromConfig();
            p.updateOwnedStatus();
        });
    }

    /** Switching RuneLite profile can change the theme and the seen changes without a config change event for them. */
    @Subscribe public void onProfileChanged(ProfileChanged event){
        if(configManager != null) PreferenceMigration.inventoryHighlights(configManager);
        // First, so re-theming the open editor marks cards seen against this profile's state, not the last one's.
        onPanel(Sidebar::reloadSeenChanges);
        applyTheme();
    }

    private void applyTheme(){
        if(!themeQueued.compareAndSet(false, true)) return;
        // Cleared even without a panel, so a theme changed while it's closed still applies later.
        invokeLater(() -> themeQueued.set(false));
        onPanel(p -> {
            Theme.setCustom(config.customTheme());
            Theme.use(config.theme());
            p.syncFromConfig();
            p.applyTheme();
        });
    }

    @Subscribe public void onConfigChanged(ConfigChanged event){
        String key = event.getKey();
        if(!GROUP.equals(event.getGroup()) || panel == null) return;
        // The account's settings, and what decides whether Tradeable only applies (mode and No GE are among them).
        if(Arrays.asList(MODE_KEY, BUDGET_KEY, LOCKS_KEY, EXCLUDED_KEY, NO_GE_KEY,
            TRADEABLE_ONLY_KEY).contains(key))
            sendAccount(accountReplies);
        if(THEME_KEY.equals(key) || CUSTOM_THEME_KEY.equals(key)){
            applyTheme();
            return;
        }
        // The boss filter only changes search suggestions.
        if(BOSSES_ONLY_KEY.equals(key)){
            onPanel(Sidebar::refreshSearchFilter);
            return;
        }
        // Per-account keys (owned items) change with every bank update; they must not trigger a search. Nor does
        // noting which changes the panel's cards have shown.
        if(event.getProfile() != null || key.startsWith("setupPick_") || SEEN_KEY.equals(key)
            || OLD_HIGHLIGHT_INVENTORY_KEY.equals(key))
            return;
        // These still show in the panel (and count towards the Settings dot) when changed on RuneLite's page.
        if(NO_SEARCH_KEYS.contains(key)){
            onPanel(Sidebar::syncFromConfig);
            return;
        }
        // Kills per trip and food filling change only the trip's supplies, not the gear.
        boolean suppliesOnly = "killsPerTrip".equals(key) || "fillFood".equals(key);
        onPanel(p -> {
            p.syncFromConfig();
            if(suppliesOnly) p.refreshSupplies();
        });
        if(!suppliesOnly) rerun();
    }

    @Subscribe public void onMenuEntryAdded(MenuEntryAdded event){
        if(!config.showMenuOption() || event.getMenuEntry().getType() != MenuAction.EXAMINE_NPC) return;
        var entry = event.getMenuEntry();
        NPC npc = entry.getNpc();
        if(npc == null || !isAttackable(npc)) return;
        // Added alongside Examine (index -1 places it just above), so it is never the left-click option.
        client.getMenu().createMenuEntry(-1).setOption("Best setup").setTarget(event.getTarget())
            .setIdentifier(event.getIdentifier()).setType(MenuAction.RUNELITE)
            .onClick(e -> lookupNpc(npc.getId(), npc.getName(), npc.getCombatLevel(), npc));
    }

    /**
     * Field Guide asks for a monster's best setup: {"npc": id, "name": optional, "level": optional, 0 unknown}, or
     * says what shops sell this account (see {@link ShopStock#fromFieldGuide}). Malformed requests are ignored.
     */
    @Subscribe public void onPluginMessage(PluginMessage message){
        onExtensionMessage(message);
        var data = message.getData();
        boolean ours = "bestgearsetup".equals(message.getNamespace());
        if("fieldguide".equals(message.getNamespace()) && "ready".equals(message.getName())){
            askFieldGuideForShops();
        } else if(ours && "shopAccess".equals(message.getName())){
            setFieldGuideShops(data);
        } else if(ours && "lookup".equals(message.getName()) && data != null && data.get("npc") instanceof Integer
            && (data.get("name") == null || data.get("name") instanceof String)
            && (data.get("level") == null || data.get("level") instanceof Integer)){
            int id = (Integer) data.get("npc");
            int level = data.get("level") == null ? 0 : (Integer) data.get("level");
            String name = (String) data.get("name");
            // No live NPC: the search plans the fight, as for a monster searched in the panel.
            clientThread.invoke(() -> lookupNpc(id, name, level, null));
        }
    }

    /**
     * Extensions (version 1): "extension" {id, title, component, settings, targets, icons} hosts another plugin's section and
     * its settings as an Assumptions card, replying "hosted", and without a component drops them (and its account
     * subscription); its targets are names the monster search lists as items of their own, each with the picture of
     * the bundled monster icons names for it, and one searched shows the section in place of a result; "icon" {id,
     * monster, to} hands the Consumer the picture (an Image) of the bundled monster of that name, on the Swing thread
     * once it is drawn; "offer" {id, entry} names the section's entry in the Version picker, where picking it shows the
     * section in place of the result ("selected" {selected} tells the extension); "layout" {id, worn, inventory} gives
     * the bank the worn item ids to lay out meanwhile and the inventory by slot, each empty or a group
     * ({@link BankView#setSelection(Setup, java.util.function.Function, List, List)}) and its item ids; "set" {id, key,
     * value} stores a rule setting its result changed, "owned" {id, item, owned} a mark and "chooseLock" {id, slot}
     * opens the lock search; "restyle" {id} themes new components; "account" {reply} subscribes
     * to the account snapshot, which names the searched target, whether the Slayer task setting puts it on task and
     * whether Tradeable only applies.
     * One extension at a time.
     */
    private void onExtensionMessage(PluginMessage message){
        var data = message.getData();
        String name = message.getName();
        if(!"bestgearsetup".equals(message.getNamespace()) || !Integer.valueOf(1).equals(data.get("version")))
            return;
        Object id = data.get("id");
        Object title = data.get("title");
        Object body = data.get("component");
        Object settings = data.get("settings");
        Object reply = data.get("reply");
        if("account".equals(name) && reply instanceof String){
            // In order with the withdrawals below, so a restarted extension's new subscription outlasts its old withdrawal.
            onPanel(p -> {
                accountReplies.add((String) reply);
                sendAccount(List.of((String) reply));
            });
        }
        Object entry = data.get("entry");
        Object key = data.get("key");
        Object value = data.get("value");
        List<Integer> worn = only(data.get("worn"), n -> n instanceof Integer);
        Object inventory = data.get("inventory");
        Object item = data.get("item");
        int profile = profileGeneration;
        onPanel(p -> {
            if(profile != profileGeneration || extensionId == null || !extensionId.equals(id)) return;
            // The hosted panel changed its components: theme them too.
            if("restyle".equals(name)) p.restyleExtension();
            if("offer".equals(name)) p.offer(entry instanceof String ? (String) entry : null);
            if("icon".equals(name) && data.get("monster") instanceof String && data.get("to") instanceof Consumer){
                @SuppressWarnings("unchecked")
                Consumer<Image> to = (Consumer<Image>) data.get("to");
                p.picture((String) data.get("monster"), to);
            }
            if("set".equals(name) && value instanceof String && ((String) value).length() <= MAX_SETTING_LENGTH
                && (Arrays.asList("locks", "excluded", "excludedPrayers", "blockedSpells",
                    "forcedSpells", EXCLUDED_SPELLBOOKS_KEY).contains(key)
                // Stored as the Assumptions checkbox stores it; its config change re-syncs the box and searches again.
                || ("coxChallengeMode".equals(key) || "thrall".equals(key)) && List.of("true", "false").contains(value)))
                setConfig((String) key, value);
            if("owned".equals(name) && item instanceof Integer)
                setManualOwned((Integer) item, Boolean.TRUE.equals(data.get("owned")));
            for(Slot slot : Slot.values()){
                if("chooseLock".equals(name) && slot.name().equals(data.get("slot")))
                    p.showLockSearch(slot);
            }
            if("layout".equals(name) && extensionShown && gameData != null
                && data.get("worn") instanceof List && inventory instanceof List){
                var outfit = new Outfit();
                if(data.get("wornSlots") instanceof Map){
                    // Walked rather than looked up: a sorted map of other keys would throw on a String key.
                    ((Map<?, ?>) data.get("wornSlots")).forEach((slotName, idInSlot) -> {
                        for(Slot slot : Slot.values()){
                            if(slot.name().equals(slotName) && idInSlot instanceof Integer)
                                outfit.set(slot, gameData.getItem(slot, (Integer) idInSlot));
                        }
                    });
                } else {
                    // Older senders put loaded darts in inventory. A worn dart is the weapon.
                    for(int held : worn){
                        Gear gear = gameData.getItem(Slot.WEAPON, held);
                        if(gear == null){ gear = gameData.findItem(held); }
                        if(gear != null){ outfit.set(gear.getSlot(), gear); }
                    }
                }
                List<List<Integer>> cells = new ArrayList<>();
                for(Object cell : (List<?>) inventory){
                    List<Integer> ids = only(cell, n -> n instanceof Integer);
                    // A piece of gear brings its own variants.
                    Gear gear = ids.size() == 2 && ids.get(0) == 0 ? gameData.findItem(ids.get(1)) : null;
                    if(gear != null){
                        ids = new ArrayList<>(bankItemIds(gear));
                        ids.add(0, 0);
                    }
                    cells.add(ids);
                }
                List<List<Integer>> preparation = new ArrayList<>();
                for(Object cell : only(data.get("preparation"), valueCell -> valueCell instanceof List)){
                    List<Integer> ids = only(cell, n -> n instanceof Integer && (Integer) n > 0);
                    if(ids.size() > 1 && ids.get(0) <= 2) preparation.add(ids);
                }
                bank(new Setup(Combat.MELEE, outfit, Dps.ZERO, 0, 0, Set.of(), Set.of(), null, null), List.of(), List.of(), cells,
                    only(data.get("specItems"), idValue -> idValue instanceof Integer), preparation,
                    data.get("phaseGear") instanceof List ? only(data.get("phaseGear"), n -> n instanceof Integer) : null);
            }
        });
        if(!"extension".equals(name) || !(id instanceof String) || !(title instanceof String)
            || body != null && !(body instanceof JComponent && settings instanceof JComponent)) return;
        List<String> targets = only(body == null ? null : data.get("targets"), t -> t instanceof String);
        Map<String, String> pictures = new HashMap<>();
        if(body != null && data.get("icons") instanceof Map){
            ((Map<?, ?>) data.get("icons")).forEach((target, monster) -> {
                if(target instanceof String && monster instanceof String)
                    pictures.put((String) target, (String) monster);
            });
        }
        onPanel(p -> {
            // Only the hosted extension's withdrawal drops it, and its subscription with it: no other plugin can by naming it.
            if(body == null && !id.equals(extensionId)) return;
            if(body == null){
                accountReplies.remove(id);
                accountQueue.remove(id);
            }
            if(extensionId != null && !extensionId.equals(id)){
                accountReplies.remove(extensionId);
                accountQueue.remove(extensionId);
                p.resetExtension();
                unhost();
            }
            // Before hosting, so the extension rebuilds for its new place before the theme is applied.
            if(body != null){
                // The snapshot first, as when a reply left inside the request: the extension's offer asks for it next.
                sendAccount(List.of((String) id));
                eventBus.post(new PluginMessage((String) id, "hosted", Map.of("version", 1, "bankSections", true)));
            }
            p.host((String) title, (JComponent) body, body == null ? null : (JComponent) settings, targets, pictures);
            extensionId = body == null ? null : (String) id;
        });
    }

    /** The list's items that pass the test (of their type), in order; none if it isn't a list. */
    @SuppressWarnings("unchecked")
    private static <T> List<T> only(Object list, Predicate<Object> test){
        List<T> kept = new ArrayList<>();
        for(Object item : list instanceof List ? (List<?>) list : List.of())
            if(test.test(item)) kept.add((T) item);
        return kept;
    }

    /** Tell the hosted extension its components were handed back. */
    private void unhost(){ eventBus.post(new PluginMessage(extensionId, "unhosted", Map.of("version", 1))); }

    /** Swing thread: the extension's Version entry was picked or left; the bank drops, or takes back, the result's setup. */
    public void extensionSelected(boolean on){
        extensionShown = on;
        if(on) bank(null, List.of(), List.of(), null, List.of(), List.of(), null);
        else resultBank.run();
        if(extensionId != null)
            eventBus.post(new PluginMessage(extensionId, "selected", Map.of("version", 1, "selected", on)));
    }

    /** Swing thread: one of the extension's own search items was searched in place of a monster, or with null left. */
    public void searchExtension(String target){
        if(!Objects.equals(target, extensionTarget)){
            extensionTarget = target;
            sendAccount(accountReplies);
        }
    }

    /**
     * Send the owned items a search in the current mode reads, and the search settings, to the plugins subscribed to
     * them. Every snapshot leaves from the Swing thread, in order and read as it leaves, so none is older than the one
     * before; there it leaves at once, as a searched target must reach the extension before its selection does.
     */
    private void sendAccount(Collection<String> to){
        accountQueue.addAll(to);
        if(isEventDispatchThread())
            postAccounts();
        else if(accountQueued.compareAndSet(false, true))
            invokeLater(this::postAccounts);
    }

    /** Swing thread: post the queued account snapshots; dropped once the plugin has stopped. */
    private void postAccounts(){
        accountQueued.set(false);
        for(var queued = accountQueue.iterator(); queued.hasNext(); ){
            String id = queued.next();
            queued.remove();
            Summary searched = lastSearched;
            String target = searched != null ? searched.getName() : extensionTarget;
            var shops = shopStock(config);
            if(panel != null)
                eventBus.post(new PluginMessage(id, "account", Map.of("version", 1,
                    "owned", new HashMap<>(ownedItems.capture(config.mode()).getQuantities()), "mode", config.mode().name(),
                    "budget", Math.max(0, Budget.parse(config.budget())), "locks", config.locks(),
                    "excluded", new ArrayList<>(getExcluded()), "target", target == null ? "" : target, "onTask", searchedOnTask,
                    "shops", shops == null ? Map.of() : shopMessage, "tradeableOnly",
                        SearchRunner.tradeableOnly(config, shops))));
        }
    }

    private static boolean isAttackable(NPC npc){
        var comp = npc.getTransformedComposition();
        if(comp == null) comp = npc.getComposition();
        return comp != null && comp.getActions() != null && Arrays.stream(comp.getActions())
            .anyMatch(action -> action != null && "attack".equalsIgnoreCase(Text.removeTags(action)));
    }

    /**
     * Client thread: open the panel on the monster matching an NPC id, name and combat level (0 if unknown). The
     * live NPC, when there is one (the right-click entry), also places the search, e.g. for the Slayer task's area;
     * a lookup without one (from Field Guide) drops the earlier one.
     */
    private void lookupNpc(int id, String name, int level, NPC live){
        lookupTarget = live;
        onPanel(p -> {
            clientToolbar.openPanel(navButton);
            Game data = gameData;
            if(data == null){
                p.showStatus("Game data is still loading, try again in a moment.");
                return;
            }
            Summary match = data.matchNpc(id, name, level);
            if(live != null && followInExtension(data, id, match)) return;
            if(match == null){
                p.showSearch(name == null ? "" : Text.removeTags(name));
                p.showError("No monster data for " + (name == null ? "NPC" : Text.removeTags(name)) + " (id " + id + ").");
                return;
            }
            p.selectMonster(match, true);
        });
    }

    // ------------------------------------------------------------ search

    private boolean matchesTarget(NPC npc, Summary selected){
        Game data = gameData;
        if(npc == null || data == null || selected == null || npc.getWorldView() == null
            || npc.getWorldView().npcs().byIndex(npc.getIndex()) != npc) return false;
        Summary match = data.matchNpc(npc.getId(), npc.getName(), npc.getCombatLevel());
        return match != null && match.getId() == selected.getId();
    }

    /**
     * Start a best-setup search for the monster. Runs off the client thread; results are
     * delivered to the panel on the Swing thread. A new search cancels the previous one.
     */
    public void findBestSetup(Summary summary){
        Game data = gameData;
        // Read with the data, on the Swing thread that publishes new data: a search of an earlier catalogue can
        // then never store under a newer one.
        long epoch = runner.tabCache.epoch();
        if(data == null || executor == null) return;
        // Another target's task state says nothing of this one; the search below resolves it.
        searchedOnTask &= lastSearched != null && lastSearched.getName().equals(summary.getName());
        lastSearched = summary;
        extensionTarget = null;
        sendAccount(accountReplies);
        searchFailed = false;
        searchedLive = false;
        int generation = searchGeneration.incrementAndGet();
        if(search != null) search.cancel(false);
        panel.showSearching(summary);

        clientThread.invokeLater(guarded(generation, () -> {
            // A profile change or shutdown can invalidate a search before its client-thread snapshot runs.
            if(generation != searchGeneration.get() || executor == null) return;
            long began = System.nanoTime();
            // Logged out, use the levels last seen on this profile so results match the logged-in ones.
            var live = readLevels();
            Remembered known = live != null ? live : Remembered.parse(
                configManager.getRSProfileConfiguration(GROUP, Remembered.CONFIG_KEY));
            rememberLevels(live);
            boolean rememberedLevels = live == null && known != null;
            Levels levels = known == null ? null : known.getLevels();
            int mining = known == null ? 99 : known.getMining();
            var prayerUnlocks = readPrayerUnlocks();
            Boolean kourendElite = readKourendEliteDiary();
            Map<String, Object> detected = new HashMap<>();
            List<String> detectedNotes = new ArrayList<>();
            if(config.thrall() && !getExcludedSpellbooks().contains("arceuus")){
                // Thralls need A Kingdom Divided; logged out, the last known state is used.
                Boolean kingdomDivided = readRemembered("kingdomDivided",
                    () -> Quest.A_KINGDOM_DIVIDED.getState(client) == QuestState.FINISHED);
                detected.put("thrall", !Boolean.FALSE.equals(kingdomDivided));
                if(kingdomDivided == null)
                    detectedNotes.add("Thralls: A Kingdom Divided is unknown until you log in; thralls are assumed available.");
                else if(!kingdomDivided)
                    detectedNotes.add("Thralls: not added, because A Kingdom Divided isn't complete.");
            }
            NPC npc = matchingLiveTarget(summary);
            searchedLive = npc != null;
            var assignment = AccountFacts.task(client, configManager, gson);
            WorldPoint taskLocation = npc != null ? npc.getWorldLocation()
                : AccountFacts.ready(client) && client.getLocalPlayer() != null
                    ? client.getLocalPlayer().getWorldLocation() : null;
            // A live target is checked where it stands; otherwise the search plans the assigned fight.
            Boolean matched = npc != null ? AccountFacts.matches(assignment, summary.getName(), taskLocation)
                : AccountFacts.matchesAssignment(assignment, summary.getName());
            boolean karuulmDungeon = AccountFacts.karuulmSearch(assignment, summary.getName(),
                npc == null ? null : npc.getWorldLocation(), taskLocation);
            boolean onTask = config.taskMode().resolve(matched, false);
            detected.put("onSlayerTask", onTask);
            if(onTask != searchedOnTask){
                searchedOnTask = onTask;
                sendAccount(accountReplies);
            }
            // The task summary's hover text: one short line.
            String taskNote = config.taskMode() != AutoState.AUTO ? "Slayer task " + config.taskMode() + " (Fight override)."
                : matched == null ? "Slayer task unknown; task bonus not assumed."
                : !onTask ? "This target is off task."
                : npc == null && assignment.locationRestricted ? "On task, assuming the assigned location."
                : "Slayer task matched to this target.";
            if(WildernessTargets.only(summary.getName())){
                detected.put("wilderness", true);
                detectedNotes.add("Wilderness: on, because this target only appears in the Wilderness.");
            }
            Boolean diary = AccountFacts.diary(client, configManager);
            detected.put("kandarinDiary", Boolean.TRUE.equals(diary));
            if(diary == null){ detectedNotes.add("Kandarin hard diary: unknown, so the enchanted bolt bonus isn't assumed."); }
            var liveRaid = liveRaid(npc, summary);
            searchedRaid = liveRaid.key();
            detected.putAll(liveRaid.values);
            Map<String, Object> landed = liveSpecs == null ? emptyMap() : liveSpecs.overrides(summary.getName());
            detected.putAll(landed);
            if(!landed.isEmpty()){
                detectedNotes.add("Pre-fight preparation: specs landed on this target so far, in place of the Fight settings.");
            }
            Options assumptions = Assumptions.capture(config, detected);
            onPanel(generation, p -> p.showAssumptions("Task: "
                + (matched == null && assumptions.taskMode() == AutoState.AUTO ? "unknown" : onTask ? "on" : "off")
                + (assumptions.taskMode() == AutoState.AUTO ? " (Auto)" : " (override)"), taskNote));
            // ItemManager prices must be read on the client thread; snapshot them for the search and UI.
            var shops = shopStock(assumptions);
            var quotes = snapshotPrices(data, shops);
            // The Best in slot comparison ignores No GE, so it is priced at the Grand Exchange like any other.
            var geQuotes = gePrices(data);
            prices = quotes;
            shopPrices = shops;
            // Ownership is fixed for the whole search; later gear changes invalidate the results instead.
            var mode = assumptions.mode();
            searchMode = mode;
            var ownership = ownedItems.capture(mode);
            var owned = searchOwned = ownership.getIds();
            var quantities = searchQuantities = ownership.getQuantities();
            observedQuantities = null;
            searchAmmoCount = config.ammoCount();
            // Rada's blessing 4 is an Elite diary reward, so owning it anywhere proves completion before the varbit
            // is seen, even when the search only uses carried items.
            Boolean eliteDiary = kourendElite == null && ownedItems.snapshot().contains(ItemID.ZEAH_BLESSING_ELITE)
                ? Boolean.TRUE : kourendElite;
            // The antifire follows ownership, so it is settled with it, for the search and its tab cache key.
            var antifire = BoostAccess.antifire(mode, owned, SearchInputs.excluded(assumptions));
            if(antifire == Antifire.REGULAR && !owned.contains(antifire.getItemId()) && !owned.contains(antifire.getExtendedId())
                && (mode == SearchMode.OWNED_ONLY || mode == SearchMode.INVENTORY_ONLY)){
                detectedNotes.add("Antifire: none owned, so an antifire potion is assumed against dragonfire.");
            }
            Options settled = Assumptions.capture(assumptions, Map.of("antifire", antifire));
            log.debug("Search snapshot held the client thread {} ms", (System.nanoTime() - began) / 1_000_000);
            search = executor.submit(() -> runner.runSearch(data, summary, levels, rememberedLevels, prayerUnlocks,
                eliteDiary, karuulmDungeon, mining, quotes, geQuotes, shops, owned, quantities, generation, settled, liveRaid,
                detectedNotes, epoch, false));
        }));
    }

    /** A search's client-thread snapshot that reports a failure instead of leaving the panel on "Searching setups...". */
    private Runnable guarded(int generation, Runnable snapshot){
        return () -> {
            try {
                snapshot.run();
            } catch(RuntimeException | Error e){
                log.warn("Best setup search failed", e);
                if(generation == searchGeneration.get()){ searchFailed = true; }
                onPanel(generation, p -> {
                    p.clearResults("");
                    p.showError(SearchRunner.failure(e));
                });
            }
        };
    }

    /** Specs landed on a live target: refresh the open result if it is that target. */
    private void liveSpecsChanged(String target){
        Summary last = lastSearched;
        if(last != null && LiveSpecs.sameTarget(target, last.getName())) rerun();
    }

    /** The logged-in account's base levels, or null when logged out. Client thread only. */
    private Remembered readLevels(){
        return client.getGameState() != GameState.LOGGED_IN ? null
            : Remembered.of(Arrays.stream(Remembered.SKILLS).mapToInt(client::getRealSkillLevel).toArray());
    }

    /** Persist the account's levels (null when logged out) for logged-out searches, once all have loaded and only when changed. */
    private void rememberLevels(Remembered levels){
        if(levels == null || !levels.complete()) return;
        String value = levels.serialize();
        if(!value.equals(lastRememberedLevels)){
            lastRememberedLevels = value;
            configManager.setRSProfileConfiguration(GROUP, Remembered.CONFIG_KEY, value);
        }
    }

    @Subscribe public void onVarbitChanged(VarbitChanged event){
        if(event.getVarbitId() == VarbitID.KANDARIN_DIARY_HARD_COMPLETE)
            AccountFacts.diary(client, configManager);
        // The count drops on every task kill; only its completion changes the remembered assignment. Searches
        // read the live record anyway, so per-kill counts need not be persisted.
        if(event.getVarpId() == VarPlayerID.SLAYER_COUNT && event.getValue() == 0
            || event.getVarpId() == VarPlayerID.SLAYER_TARGET || event.getVarpId() == VarPlayerID.SLAYER_AREA
            || event.getVarbitId() == VarbitID.SLAYER_TARGET_BOSSID)
            AccountFacts.task(client, configManager, gson);
        if(Unlocks.isUnlockVarbit(event.getVarbitId())) readPrayerUnlocks();
        if(event.getVarbitId() == VarbitID.KOUREND_DIARY_ELITE_COMPLETE) readKourendEliteDiary();
    }

    /**
     * Whether the Elite Kourend & Kebos Diary is complete (it waives the Karuulm heat-protection boots): read while
     * logged in and remembered for the profile. Null if never seen. Client thread only.
     */
    private Boolean readKourendEliteDiary(){
        return readRemembered("kourendEliteDiary", () -> client.getVarbitValue(VarbitID.KOUREND_DIARY_ELITE_COMPLETE) == 1);
    }

    /** Client thread: the live answer while logged in, saved under the profile key; otherwise the saved one. */
    private Boolean readRemembered(String key, BooleanSupplier live){
        if(client.getGameState() == GameState.LOGGED_IN){
            boolean complete = live.getAsBoolean();
            configManager.setRSProfileConfiguration(GROUP, key, complete);
            return complete;
        }
        String remembered = configManager.getRSProfileConfiguration(GROUP, key);
        return remembered == null ? null : Boolean.valueOf(remembered);
    }

    @Subscribe public void onStatChanged(StatChanged event){ rememberLevels(readLevels()); }

    /**
     * Gated prayers the account has unlocked: read from the game while logged in and remembered for the
     * profile, so logged-out searches use the last known unlocks. Null if never seen. Client thread only.
     */
    private Set<String> readPrayerUnlocks(){
        if(client.getGameState() == GameState.LOGGED_IN){
            var unlocked = Unlocks.read(client);
            configManager.setRSProfileConfiguration(GROUP, Unlocks.CONFIG_KEY, Unlocks.serialize(unlocked));
            return unlocked;
        }
        return Unlocks.parse(configManager.getRSProfileConfiguration(GROUP, Unlocks.CONFIG_KEY));
    }

    /**
     * Runs calculator work for the shown results on the search thread, after any search in progress but between the
     * Best in slot comparison's tabs; once a newer search starts, {@code dropped} runs instead.
     */
    public void offThread(Runnable work, Runnable dropped){
        if(executor != null){
            int generation = searchGeneration.get();
            recalculations.add(() -> (generation == searchGeneration.get() ? work : dropped).run());
            executor.submit(this::recalculate);
        }
    }

    void recalculate(){
        for(Runnable work; (work = recalculations.poll()) != null; ){
            try {
                work.run();
            } catch(RuntimeException | Error e){
                // Would otherwise vanish inside the executor's Future.
                log.warn("Recalculation failed", e);
            }
        }
    }

    /** Clear the bank highlights, or publish a setup without its boosts. */
    public void setBankHighlightedSetup(Setup setup){ setBankHighlightedSetup(setup, emptyList(), emptyList()); }

    /** Publish the displayed setup's equipment, loaded ammunition, spell runes, boosts and trip supplies to the bank. */
    public void setBankHighlightedSetup(Setup setup, List<Potion> potions, List<Supplies.Supply> supplies){
        resultBank = () -> bank(setup, potions, supplies, null, List.of(), List.of(), null);
        if(!extensionShown) resultBank.run();
    }

    private void bank(Setup setup, List<Potion> potions, List<Supplies.Supply> supplies, List<List<Integer>> inventory,
        List<Integer> specItems, List<List<Integer>> preparation, List<Integer> phaseGear){
        Set<Integer> gear = new HashSet<>();
        Set<Integer> spec = new HashSet<>();
        Set<Integer> other = new HashSet<>();
        if(setup != null){
            for(Slot slot : Slot.values()) highlight(gear, setup.getLoadout().get(slot));
            highlight(gear, setup.getLoadout().getLoadedAmmo());
            var special = setup.getSpecial();
            if(special != null)
                highlight(spec, special.getWeapon(), special.getOffhand(), special.getAmmo(), special.getLoadedAmmo());
            var runes = Runes.required(setup);
            if(!runes.isEmpty()) other.addAll(Runes.POUCHES);
            for(int rune : runes){
                other.add(rune);
                other.addAll(Runes.substitutes(rune));
            }
            // Raid supplies are handed out inside the raid, never withdrawn.
            potions.stream().filter(potion -> !potion.isRaidSupply()).forEach(potion -> other.addAll(BoostAccess.itemIds(potion)));
            supplies.forEach(supply -> other.addAll(supply.getIds()));
            if(inventory != null){
                for(var cell : preparation) other.addAll(cell.subList(1, cell.size()));
                for(var cell : inventory){
                    if(cell.size() > 1){
                        // Only gear cells can be special. Their variants inherit the primary item's role.
                        Set<Integer> group = cell.get(0) != 0 ? other : specItems.contains(cell.get(1)) ? spec : gear;
                        group.addAll(cell.subList(1, cell.size()));
                    }
                }
            }
        }
        // Regular gear takes priority when a special attack keeps an item equipped.
        Map<Integer, Highlight> selection = new HashMap<>();
        other.forEach(id -> selection.put(id, Highlight.OTHER));
        spec.forEach(id -> selection.put(id, Highlight.SPEC));
        gear.forEach(id -> selection.put(id, Highlight.GEAR));
        // Older layouts omit phaseGear. An empty list means the page has no outfit.
        if(phaseGear != null){
            Set<Integer> active = new HashSet<>(phaseGear);
            for(int id : phaseGear) highlight(active, gameData.findItem(id));
            for(int id : gear)
                if(!active.contains(id)){ selection.put(id, Highlight.BANK_ONLY); }
        }
        highlights = unmodifiableMap(selection);
        if(bankView != null){
            if(inventory != null)
                bankView.setSelection(setup, this::bankItemIds, inventory, preparation);
            else
                bankView.setSelection(setup, setup == null ? emptyList() : potions, this::bankItemIds, supplies);
            int life = lifecycle.get();
            clientThread.invokeLater(() -> {
                if(life == lifecycle.get()) bankView.refreshSelection();
            });
        }
    }

    /** Swing thread: cancel current and queued work and release the selected setup and target. */
    public void clearGearSearch(){
        searchGeneration.incrementAndGet();
        if(search != null){
            search.cancel(false);
            search = null;
        }
        if(supplyRefresh != null) supplyRefresh.stop();
        forgetSearch();
        activeSequence.incrementAndGet();
        setBankHighlightedSetup(null);
        if(panel != null) panel.clearSearch();
    }

    /** Forget the latest search and the ownership and target it was computed with. */
    private void forgetSearch(){
        lastSearched = null;
        extensionTarget = null;
        searchedOnTask = false;
        sendAccount(accountReplies);
        searchOwned = null;
        searchQuantities = null;
        observedQuantities = null;
        lookupTarget = null;
    }

    private void highlight(Set<Integer> ids, Gear... items){
        for(Gear item : items)
            if(item != null) ids.addAll(bankItemIds(item));
    }

    /**
     * The item and its charge states, then its same-stats cosmetic variants, which can be worn in its place: the
     * bank shows whichever is there, and a recoloured or ornamented copy is highlighted too.
     */
    private List<Integer> bankItemIds(Gear item){
        var ids = BankView.itemIds(item);
        for(Gear other : CosmeticVariants.others(gameData, item)) ids.addAll(BankView.itemIds(other));
        return ids;
    }

    // ------------------------------------------------------------ locks, exclusions, potions (panel API)

    /** Returns the spellbooks excluded from searches. */
    public Set<String> getExcludedSpellbooks(){
        var excluded = Unlocks.excluded(config == null ? "" : config.excludedSpellbooks());
        excluded.retainAll(SPELLBOOKS);
        return excluded;
    }

    /** Updates the exclusion for one spellbook. */
    public void setSpellbookExcluded(String book, boolean excluded){
        var books = getExcludedSpellbooks();
        if(excluded) books.add(book);
        else books.remove(book);
        setConfig(EXCLUDED_SPELLBOOKS_KEY, String.join(",", books));
    }

    /** Returns the current blocked and forced spell rules. */
    public SpellFilter getSpellFilter(){
        return config == null ? SpellFilter.NONE : SpellFilter.parse(config.blockedSpells(), config.forcedSpells());
    }

    /** Whether the selected spell setup uses sunfire runes. */
    public boolean isSunfireRunes(){ return config != null && config.sunfireRunes(); }

    public int getKillsPerTrip(){ return config.killsPerTrip(); }

    /** A setup's trip supplies for the Kills per trip setting, from the items owned now. */
    public List<Supplies.Supply> tripSupplies(Setup setup, SearchResults results, List<Potion> potions){
        return Supplies.plan(setup, results, potions, config.killsPerTrip(), config.fillFood(), ownedItems::owns,
            results.getAntifire(), getExcluded()::contains);
    }

    /** Updates one spell rule, moving it between the blocked and forced lists. */
    public void setSpellRule(String name, SpellRule rule){
        var changed = getSpellFilter().withRule(name, rule);
        String blocked = SpellFilter.format(changed.getBlocked()), forced = SpellFilter.format(changed.getForced());
        if(!blocked.equals(SpellFilter.format(SpellFilter.parse(config.blockedSpells(), "").getBlocked())))
            setConfig(BLOCKED_SPELLS_KEY, blocked);
        if(!forced.equals(SpellFilter.format(SpellFilter.parse("", config.forcedSpells()).getForced())))
            setConfig(FORCED_SPELLS_KEY, forced);
    }

    /** Clears all blocked spell rules. */
    public void clearBlockedSpells(){ setConfig(BLOCKED_SPELLS_KEY, ""); }

    /** Clears all forced spell rules. */
    public void clearForcedSpells(){ setConfig(FORCED_SPELLS_KEY, ""); }

    /** Returns combat spells ordered by spellbook, level, and name. */
    public List<Spell> getCombatSpells(){
        Game data = gameData;
        if(data == null) return emptyList();
        return data.getSpells().stream().filter(spell -> spell.getMaxHit() > 0)
            .sorted(Comparator.comparingInt((Spell spell) -> spellbookOrder(spell.getSpellbook()))
                .thenComparingInt(Spell::getLevel).thenComparing(spell -> spell.getName().toLowerCase(Locale.ROOT)))
            .collect(Collectors.toList());
    }

    /** The spellbook icon sprite for a combat spell, or -1 when unknown. */
    public static int spellSprite(String spellName){ return Runes.sprite(spellName); }

    /** Orders the supported spellbooks before other spellbooks. */
    private static int spellbookOrder(String spellbook){
        int order = 0;
        while(order < SPELLBOOKS.size() && !SPELLBOOKS.get(order).equalsIgnoreCase(spellbook)) order++;
        return order;
    }

    public Map<Slot, Lock> getLocks(){ return Lock.parse(config.locks()); }

    public void setLock(Slot slot, Lock lock){
        var locks = getLocks();
        if(lock == null) locks.remove(slot);
        else locks.put(slot, lock);
        setConfig(LOCKS_KEY, Lock.format(locks));
    }

    /** Lock an item's own slot to it; an excluded item is restored first so the lock can be used. */
    public void lockItem(Gear item){
        setExcluded(item.getId(), false);
        setLock(item.getSlot(), Lock.item(item.getId()));
    }

    /** Open the Gear view's item search for a lock, limited to this slot (null for any). */
    public void chooseLockItem(Slot slot){
        if(panel != null) panel.showLockSearch(slot);
    }

    public Set<Integer> getExcluded(){ return SearchInputs.excluded(config); }

    public void setExcluded(int itemId, boolean excluded){ setExcluded(singleton(itemId), excluded); }

    /** Exclude or restore several items at once, e.g. every variant of a weapon. */
    public void setExcluded(Collection<Integer> itemIds, boolean excluded){
        var ids = getExcluded();
        if(excluded ? ids.addAll(itemIds) : ids.removeAll(itemIds))
            setConfig(EXCLUDED_KEY, ids.stream().map(String::valueOf).collect(Collectors.joining(",")));
    }

    /** Lower-case names of the prayers excluded in Rules. */
    public Set<String> getExcludedPrayers(){ return Unlocks.excluded(config == null ? "" : config.excludedPrayers()); }

    public void setPrayerExcluded(String name, boolean excluded){
        var names = getExcludedPrayers();
        if(excluded ? names.add(name.toLowerCase(Locale.ROOT)) : names.remove(name.toLowerCase(Locale.ROOT)))
            setConfig(EXCLUDED_PRAYERS_KEY, String.join(",", names));
    }

    public void clearLocks(){ setConfig(LOCKS_KEY, ""); }

    public void clearExclusions(){ setConfig(EXCLUDED_KEY, ""); }

    @Override public boolean isManual(int id){ return getOwnedItems().isManual(id); }

    public void setManualOwned(int itemId, boolean owned){
        // Publish on the client thread, which settles ownership each tick from the same pending totals.
        clientThread.invoke(() -> {
            ownedItems.setManual(itemId, owned);
            // A search sends the account itself; with an extension's own target shown there is none to re-run.
            if(lastSearched == null){ sendAccount(accountReplies); }
            // Owned items are per-account settings, which onConfigChanged ignores, so refresh the lists here.
            onPanel(Sidebar::onManualOwnedChanged);
            rerun();
        });
    }

    /** Whether the Field Guide plugin is installed and on, checked each time a result item's menu opens. */
    public boolean fieldGuideActive(){
        // Field Guide shares lookups with this plugin through PluginMessages.
        return pluginOn("Field Guide");
    }

    /** Whether a plugin with this name is installed and on. */
    public boolean pluginOn(String name){
        return pluginManager != null && pluginManager.getPlugins().stream()
            .anyMatch(plugin -> name.equals(plugin.getName()) && pluginManager.isPluginActive(plugin));
    }

    /** Open Field Guide on an item; it moves the request to the client thread itself. */
    public void lookUpInFieldGuide(int itemId){
        eventBus.post(new PluginMessage("fieldguide", "lookup", Map.of("item", itemId)));
    }

    /**
     * Re-run the last search, e.g. after a setting changed. The queued rerun is dropped if, by the time it runs,
     * the plugin restarted, the account changed or any newer search started (which also coalesces repeated
     * requests into one search).
     */
    public void rerun(){
        Summary last = lastSearched;
        if(last == null) return;
        int life = lifecycle.get(), generation = searchGeneration.get();
        invokeLater(() -> {
            if(life == lifecycle.get() && generation == searchGeneration.get() && last == lastSearched)
                findBestSetup(last);
        });
    }

    /** Field Guide's latest answer (null when it stopped); No GE searches again with it when it changes. */
    private void setFieldGuideShops(Map<String, Object> data){
        var shops = ShopStock.fromFieldGuide(data);
        shopMessage = shops == null ? Map.of() : Map.of("version", 1, "coins", Map.copyOf((Map<?, ?>) data.get("coins")),
            "other", Map.copyOf((Map<?, ?>) data.get("other")));
        ShopStock before = fieldGuideShops;
        fieldGuideShops = shops;
        if(!Objects.equals(before, shops)){
            onPanel(Sidebar::updateNoGe);
            if(config.noGe()){
                sendAccount(accountReplies);
                rerun();
            }
        }
    }

    /** Whether Field Guide has said what shops sell this account, which No GE needs. */
    public boolean hasShopAccess(){ return fieldGuideShops != null; }

    /** No GE's shop stock when the search may buy (budget or best in slot) and Field Guide has answered, else null. */
    ShopStock shopStock(Options config){ return SearchRunner.shopStock(config, fieldGuideShops); }

    /**
     * Client thread only: each catalogue item's Grand Exchange price. Every read asks the client for each item's
     * definition, which stalls a frame when a search follows each gear change, so they are read again only after a
     * few minutes, and never kept from before the prices have loaded.
     */
    Map<Integer, Long> gePrices(Game data){
        long now = System.currentTimeMillis();
        if(gePrices == null || data != pricedGame || now - pricedAt >= PRICES_MILLIS){
            Map<Integer, Long> read = new HashMap<>();
            for(Gear item : data.allItems())
                read.computeIfAbsent(item.getId(), key -> ItemCosts.price(item, itemManager::getItemPrice,
                    id -> itemManager.getItemComposition(id).isTradeable()));
            gePrices = unmodifiableMap(read);
            pricedGame = data;
            pricedAt = itemManager.getItemPrice(ItemID.ABYSSAL_WHIP) > 0 ? now : 0;
        }
        return gePrices;
    }

    /**
     * Client thread only. With No GE, an item a shop stocks costs its shop price (0 if bought with another
     * currency); everything else keeps its Grand Exchange price, as owned gear and the expensive-item limit use it.
     */
    Map<Integer, Long> snapshotPrices(Game data, ShopStock shops){
        var ge = gePrices(data);
        if(shops == null) return ge;
        Map<Integer, Long> map = new HashMap<>();
        for(Gear item : data.allItems())
            map.computeIfAbsent(item.getId(), id -> shops.stocks(item) ? shops.price(item) : ge.get(id));
        // No id is negative: this keys the search cache to Field Guide's answer, which can change what's stocked
        // without changing a price.
        map.put(-1, (long) shops.hashCode());
        return map;
    }

    /** What the latest No GE search prices this item in when no coin shop stocks it, e.g. "375 Tokkul"; else null. */
    public String shopCurrency(Gear item){
        ShopStock shops = shopPrices;
        return shops == null ? null : shops.otherPrice(item);
    }

    /** Whether the latest search priced shop-stocked items at their shop price (No GE). */
    public boolean shopPriced(Gear item){
        ShopStock shops = shopPrices;
        return shops != null && shops.stocks(item);
    }

    /** Owned directly or through a reviewed equivalent charge state. */
    public boolean owns(Gear item){
        return ownedItems.owns(item.getId()) || item.getOwnershipVariants().stream().anyMatch(ownedItems::owns);
    }

    /** Worn directly or as a reviewed equivalent charge state. */
    public boolean wears(Gear item){
        return ownedItems.isWorn(item.getId()) || item.getOwnershipVariants().stream().anyMatch(ownedItems::isWorn);
    }

    /** Where the item and its reviewed ownership variants are: "Bank", "Inventory", "POH: Toy Box"... */
    public Set<String> itemLocations(Gear item){ return ownedItems.locations(item.getId(), item.getOwnershipVariants()); }

    /** Units held of the item and its catalogued variants; {@link OwnedItems#UNLIMITED} if marked owned by hand. */
    public long heldQuantity(Gear item){
        var quantities = ownedItems.quantitySnapshot();
        long held = quantities.getOrDefault(item.getId(), 0L);
        for(int variant : item.getOwnershipVariants()){
            if(variant != item.getId()){
                long more = quantities.getOrDefault(variant, 0L);
                held = held > OwnedItems.UNLIMITED - more ? OwnedItems.UNLIMITED : held + more;
            }
        }
        return held;
    }

    /**
     * Acquisition cost of the item or its tradable components, snapshotted at search time, or
     * {@link ItemCosts#UNKNOWN} if a tradable component has no current price.
     */
    public long price(Gear item){ return SearchRunner.price(prices, item); }

    private void migratePreferences(){
        Map<String, String> stored = new HashMap<>();
        for(String key : new String[]{PreferenceMigration.MARKER, GUIDE_KEY, ON_TASK_KEY, "taskMode",
            "raidPartySize", "toaRaidLevel", "toaPathLevel", "coxChallengeMode"}){
                stored.put(key, configManager.getConfiguration(GROUP, key));
            }
        PreferenceMigration.plan(stored).forEach((key, value) -> configManager.setConfiguration(GROUP, key, value));
        PreferenceMigration.inventoryHighlights(configManager);
    }

    /** Client thread: the interacting or looked-up NPC if it is a live, nearby instance of this monster. */
    private NPC matchingLiveTarget(Summary summary){
        if(!AccountFacts.ready(client)) return null;
        Player player = client.getLocalPlayer();
        if(player == null) return null;
        NPC npc = player.getInteracting() instanceof NPC ? (NPC) player.getInteracting() : null;
        if(!matchesTarget(npc, summary)){ npc = lookupTarget; }
        return matchesTarget(npc, summary) && player.getWorldView() == npc.getWorldView()
            && npc.getHealthRatio() != 0 && player.getWorldArea().distanceTo(npc.getWorldArea()) <= 128 ? npc : null;
    }

    /** Sections, names, descriptions and ranges of the config items, for the panels that edit them. */
    public ConfigDescriptor getConfigDescriptor(){ return configManager.getConfigDescriptor(config); }

    /**
     * Open RuneLite's color picker by the given component. {@code onChange} previews each change and
     * {@code onClose} receives the color chosen when the picker is closed.
     */
    public void pickColor(Component owner, Color current, String title, Consumer<Color> onChange, Consumer<Color> onClose){
        var picker = colorPickerManager.create(windowForComponent(owner), current, title, true);
        picker.setLocationRelativeTo(owner);
        picker.setOnColorChange(onChange);
        picker.setOnClose(onClose);
        picker.setVisible(true);
    }

    /** Open this plugin's page in RuneLite's configuration panel. */
    public void openConfiguration(){
        // The configuration plugin opens an overlay owner's settings for this menu action; it is the
        // supported way for a plugin to show its own configuration page.
        var owner = new Overlay(this){
            @Override public Dimension render(Graphics2D graphics){ return null; }
        };
        eventBus.post(new OverlayMenuClicked(new OverlayMenuEntry(MenuAction.RUNELITE_OVERLAY_CONFIG, "", ""), owner));
    }

    /** Persist a setting changed from the panel. */
    /** Client thread: the bank button's bounds while the Getting started guide points at it. */
    Rectangle guideBankButton(){
        Sidebar p = panel;
        return p != null && bankButton != null && "bankButton".equals(p.guideTarget()) ? bankButton.bounds() : null;
    }

    /** Saved setup choices for one monster variant in the current RuneLite profile. */
    public String setupPicks(String key){
        return configManager == null ? null : configManager.getConfiguration(GROUP, key);
    }

    public void setConfig(String key, Object value){ configManager.setConfiguration(GROUP, key, value); }

    /** The editor card changes last seen in this RuneLite profile, as saved under {@link Options#SEEN_KEY}. */
    public String seenChanges(){ return configManager == null ? null : configManager.getConfiguration(GROUP, SEEN_KEY); }
}
