package com.bestgearsetup.account;

import java.util.*;
import java.util.stream.Collectors;
import javax.inject.*;
import com.bestgearsetup.Options;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.*;
import lombok.*;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.*;
import static java.util.Collections.*;
import static net.runelite.api.gameval.InventoryID.*;

/**
 * Tracks which items the player owns across bank, inventory, worn equipment, looting bag, POH costume room and,
 * with Dude, Where's My Stuff?, other recorded storage, with stack sizes so ammunition can be priced by the
 * shortfall. The native containers are persisted per RuneScape profile so the bank, looting bag and costume room
 * are remembered after each has been opened once; DWMS supplies its own remembered storage each session.
 * Inventory + equipped only searches see just the carried containers: no bank, other storage or items marked
 * owned by hand.
 *
 * <p>A deposit, withdrawal or equip arrives as one container event per side, so between them a moved item looks
 * lost or doubled. Container events therefore only update the per-location maps; the combined ownership that
 * searches, prices and invalidation read is published by {@link #settle()} once its totals agree on two
 * consecutive game ticks, which also covers a transfer whose two updates land on different ticks.
 */
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class OwnedItems {
    private static final String BANK_KEY = "ownedBank", INVENTORY_KEY = "ownedInventory", WORN_KEY = "ownedWorn";
    private static final String MANUAL_KEY = "ownedManual";
    /** The containers read here and the profile keys they are saved under. */
    private static final Map<Integer, String> KEYS = Map.of(BANK, BANK_KEY, INV, INVENTORY_KEY,
        WORN, WORN_KEY, LOOTING_BAG, "ownedLootingBag", POH_COSTUMES, "ownedCostumeRoom");
    /** The quantity assumed for an item marked owned by hand: enough of any requested stack. */
    public static final long UNLIMITED = Long.MAX_VALUE;

    private final ConfigManager configManager;
    private final ItemManager itemManager;

    /** Quantity held per canonical item id, per container. */
    volatile Map<Integer, Long> bank = emptyMap();
    volatile Map<Integer, Long> inventory = emptyMap();
    volatile Map<Integer, Long> worn = emptyMap();
    /**
     * The looting bag and the POH costume room (every costume room storage shares one container), by container id.
     * One not seen yet on this profile is absent rather than empty, so DWMS's copy of it still counts.
     */
    volatile Map<Integer, Map<Integer, Long>> storage = emptyMap();
    /**
     * Canonical ids equipped right now: set from the live worn container and cleared on logout. Unlike
     * {@link #worn} it is never persisted, so remembered equipment doesn't show as equipped while logged out.
     */
    volatile Set<Integer> equipped = emptySet();
    /** Items the player marked as owned by hand (e.g. an untracked storage); no quantity is known. */
    private volatile Set<Integer> manual = emptySet();

    /**
     * One published ownership category: owned ids with their reviewed equivalent charge states, and the total
     * quantity per id across locations ({@link #UNLIMITED} for items marked owned by hand). Ids and quantities
     * are read together, so a search never pairs ids from one moment with stacks from another.
     */
    @Value
    public static class Snapshot {
        Set<Integer> ids;
        Map<Integer, Long> quantities;
    }

    private static final Snapshot EMPTY = new Snapshot(emptySet(), emptyMap());
    /** Everything owned, and the inventory and worn equipment alone. */
    private volatile Snapshot owned = EMPTY, carried = EMPTY;
    /** Totals seen on the previous tick; a total is published once the next tick sees it again. Client thread. */
    private Map<Integer, Long> pendingOwned;
    private Map<Integer, Long> pendingCarried;
    /** Something moved since the totals were last combined, and whether the combined totals are still unpublished. */
    private volatile boolean moved, unsettled;
    /** Storage recorded by Dude, Where's My Stuff?, replaced whole on each of its replies. */
    private volatile List<StoredLocation> storedLocations = List.of();
    /** Whether Dude, Where's My Stuff? answered the last storage request. */
    @Getter private volatile boolean storageConnected;

    @Getter private volatile boolean bankKnown;

    /** Reload the persisted containers for the current profile. */
    public void load(){
        storedLocations = List.of();
        storageConnected = false;
        bank = readQuantities(BANK_KEY);
        inventory = readQuantities(INVENTORY_KEY);
        worn = readQuantities(WORN_KEY);
        manual = read(MANUAL_KEY);
        Map<Integer, Map<Integer, Long>> seen = new HashMap<>();
        for(int id : new int[]{LOOTING_BAG, POH_COSTUMES}){
            String saved = saved(KEYS.get(id));
            if(saved != null) seen.put(id, parseQuantities(saved));
        }
        storage = seen;
        bankKnown = saved(BANK_KEY) != null;
        rebuild();
    }

    /**
     * Must be called on the client thread (canonicalises item ids). Returns whether items came or went from the
     * container, not only stack sizes changed.
     */
    public boolean onContainerChanged(int containerId, ItemContainer container){
        // Like Dude, Where's My Stuff?, take the costume room with or without the flag of another player's container.
        if((containerId & 0x7FFF) == POH_COSTUMES) containerId = POH_COSTUMES;
        String key = KEYS.get(containerId);
        if(key == null) return false;

        Map<Integer, Long> ids = new HashMap<>();
        for(Item item : container.getItems()){
            if(holdsItem(item))
                ids.merge(itemManager.canonicalize(item.getId()), (long) item.getQuantity(), Long::sum);
        }

        if(containerId == WORN) equipped = unmodifiableSet(new HashSet<>(ids.keySet()));

        Map<Integer, Long> previous = containerId == BANK ? bank : containerId == INV ? inventory
            : containerId == WORN ? worn : storage.get(containerId);
        // The first sight of the bank, looting bag or costume room counts as a change even when it is empty.
        boolean itemsChanged = previous == null || !ids.keySet().equals(previous.keySet())
            || (containerId == BANK && !bankKnown);
        if(!itemsChanged && ids.equals(previous)) return false;
        if(containerId == BANK){
            bank = ids;
            bankKnown = true;
        } else if(containerId == INV){
            inventory = ids;
        } else if(containerId == WORN){
            worn = ids;
        } else {
            Map<Integer, Map<Integer, Long>> next = new HashMap<>(storage);
            next.put(containerId, ids);
            storage = next;
        }
        configManager.setRSProfileConfiguration(Options.GROUP, key, serialize(ids));
        moved = true;
        // Location and worn markers update now; settle() publishes the combined ownership once transfers land.
        return itemsChanged;
    }

    /**
     * Whether a container slot holds a real item. A bank placeholder is not owned: it has quantity 0 and its
     * own placeholder id, which {@link ItemManager#canonicalize} would otherwise map back to the real item.
     */
    private boolean holdsItem(Item item){
        return item.getId() > 0 && item.getQuantity() > 0
            && itemManager.getItemComposition(item.getId()).getPlaceholderTemplateId() == -1;
    }

    public Set<Integer> getManual(){ return unmodifiableSet(manual); }

    public boolean isManual(int itemId){ return manual.contains(itemId); }

    public void setManual(int itemId, boolean owned){
        Set<Integer> next = new HashSet<>(manual);
        // No item has a negative or zero id.
        if(owned ? itemId <= 0 || !next.add(itemId) : !next.remove(itemId)) return;
        manual = next;
        configManager.setRSProfileConfiguration(Options.GROUP, MANUAL_KEY,
            next.stream().map(String::valueOf).collect(Collectors.joining(",")));
        rebuild();
    }

    public boolean owns(int itemId){ return owned.getIds().contains(itemId); }

    /** Whether the item (canonical id) is equipped right now; always false while logged out. */
    public boolean isWorn(int itemId){ return equipped.contains(itemId); }

    /** Logged out: nothing is equipped until the worn container is seen again. */
    public void clearEquipped(){ equipped = emptySet(); }

    /** Immutable view of the owned ids at this moment, unaffected by later container changes. */
    public Set<Integer> snapshot(){ return owned.getIds(); }

    /** Immutable quantities at this moment: held stacks per id, {@link #UNLIMITED} for manual entries. */
    public Map<Integer, Long> quantitySnapshot(){ return owned.getQuantities(); }

    /** The published ownership a search of this mode uses: ids and stacks from the same moment. */
    public Snapshot capture(SearchMode mode){ return mode == SearchMode.INVENTORY_ONLY ? carried : owned; }

    /**
     * Coins plus platinum tokens at 1,000 gp each, in the published ownership searches use: bank, inventory, worn
     * equipment and recorded storage.
     */
    public long coins(){ return coins(owned.getQuantities()); }

    /** A stack marked owned by hand has no count, so it adds nothing; the sum saturates instead of overflowing. */
    static long coins(Map<Integer, Long> quantities){
        long tokens = counted(quantities.get(ItemID.PLATINUM));
        return saturatedAdd(counted(quantities.get(ItemID.COINS)), tokens > UNLIMITED / 1_000 ? UNLIMITED : tokens * 1_000);
    }

    private static long counted(Long quantity){ return quantity == null || quantity == UNLIMITED ? 0 : quantity; }

    /** Whether any of the account's items are known: a seen or saved bank, container or recorded storage. */
    public boolean anyKnown(){ return isBankKnown() || count() > 0; }

    /** Distinct items seen in the bank, inventory, worn equipment and other storage, excluding manual entries. */
    public int count(){
        Set<Integer> all = new HashSet<>();
        containers().forEach(container -> all.addAll(container.keySet()));
        return all.size();
    }

    /**
     * Replace the whole Dude, Where's My Stuff? snapshot, including removals; it is not persisted here. The next
     * {@link #settle()} counts it. Returns whether anything shown changed: the connection, or what is stored where.
     */
    synchronized boolean setStoredLocations(List<StoredLocation> locations, boolean connected){
        boolean statusChanged = storageConnected != connected;
        storageConnected = connected;
        if(storedLocations.equals(locations)) return statusChanged;
        storedLocations = unmodifiableList(new ArrayList<>(locations));
        moved = true;
        return true;
    }

    /**
     * Other storage: the looting bag and costume room as last seen here, then DWMS's records without its copies of
     * those two once they have been seen here (all its POH storage but the spice rack is the costume room's).
     */
    public List<StoredLocation> getStoredLocations(){
        Map<Integer, Map<Integer, Long>> seen = storage;
        List<StoredLocation> all = new ArrayList<>();
        if(!seen.getOrDefault(LOOTING_BAG, Map.of()).isEmpty())
            all.add(new StoredLocation("carryable", "Looting bag", seen.get(LOOTING_BAG)));
        if(!seen.getOrDefault(POH_COSTUMES, Map.of()).isEmpty())
            all.add(new StoredLocation("poh", "Costume room", seen.get(POH_COSTUMES)));
        for(var location : storedLocations){
            boolean costumes = "poh".equals(location.getCategory()) && !"Spice Rack".equals(location.getName());
            if(!seen.containsKey(costumes ? POH_COSTUMES
                : "Looting Bag".equals(location.getName()) ? LOOTING_BAG : -1))
                all.add(location);
        }
        return all;
    }

    /** Where the item or one of its reviewed ownership equivalents is, for tooltips: "Bank", "POH: Toy Box"... */
    public Set<String> locations(int itemId, Collection<Integer> variants){
        Set<Integer> ids = new HashSet<>(variants);
        ids.add(itemId);
        Set<String> names = new LinkedHashSet<>();
        if(!disjoint(ids, worn.keySet())) names.add("Equipment");
        if(!disjoint(ids, inventory.keySet())) names.add("Inventory");
        if(!disjoint(ids, bank.keySet())) names.add("Bank");
        for(var location : getStoredLocations())
            if(!disjoint(ids, location.getItems().keySet())) names.add(location.displayName());
        if(!disjoint(ids, manual)) names.add("Marked by hand");
        return names;
    }

    private List<Map<Integer, Long>> containers(){
        List<Map<Integer, Long>> containers = new ArrayList<>(Arrays.asList(bank, inventory, worn));
        for(var location : getStoredLocations()) containers.add(location.getItems());
        return containers;
    }

    /**
     * Publish the current totals at once, without waiting for them to settle: on loading a profile, marking an
     * item owned by hand, reading the live containers at start-up or clearing recorded storage.
     */
    public synchronized void rebuild(){
        owned = snapshot(owned, combine(containers(), manual));
        carried = snapshot(carried, held());
        pendingOwned = null;
        pendingCarried = null;
        moved = false;
        unsettled = false;
    }

    /**
     * Client thread, once per game tick (after the optional storage reply): publish each total that matches the
     * one seen on the previous tick. Returns whether published ownership changed.
     */
    public synchronized boolean settle(){
        // Nothing has moved since the totals were published: most ticks end here, without walking the bank.
        if(!moved && !unsettled) return false;
        unsettled = moved;
        moved = false;
        var total = combine(containers(), manual);
        var held = held();
        Snapshot ownedBefore = owned;
        Snapshot carriedBefore = carried;
        if(total.equals(pendingOwned)) owned = snapshot(owned, total);
        if(held.equals(pendingCarried)) carried = snapshot(carried, held);
        pendingOwned = total;
        pendingCarried = held;
        return ownedBefore != owned || carriedBefore != carried;
    }

    /** The inventory and worn equipment combined. */
    private Map<Integer, Long> held(){ return combine(Arrays.asList(inventory, worn), Set.of()); }

    /** Firing ammunition only changes stack sizes; the owned set is re-expanded only when items come or go. */
    private static Snapshot snapshot(Snapshot previous, Map<Integer, Long> quantities){
        if(previous.getQuantities().equals(quantities)) return previous;
        Set<Integer> ids = previous.getQuantities().keySet().equals(quantities.keySet())
            ? previous.getIds() : expand(quantities.keySet());
        return new Snapshot(ids, unmodifiableMap(quantities));
    }

    /** Sum stacks across containers; a manual entry has no known quantity, so it covers any stack. */
    static Map<Integer, Long> combine(Collection<Map<Integer, Long>> containers, Set<Integer> manual){
        Map<Integer, Long> total = new HashMap<>();
        for(var container : containers)
            container.forEach((id, qty) -> total.merge(id, qty, OwnedItems::saturatedAdd));
        for(int id : manual) total.put(id, UNLIMITED);
        return total;
    }

    static long saturatedAdd(long a, long b){
        long sum = a + b;
        return sum < 0 ? UNLIMITED : sum;
    }

    /** Exact holdings plus reviewed charge states; resale components are not separately held items. */
    public static Set<Integer> expand(Set<Integer> actual){
        Set<Integer> all = new HashSet<>(actual);
        for(int id : actual){
            for(int variant : ItemVariationMapping.getVariations(ItemVariationMapping.map(id))){
                if(OwnershipRules.equivalent(id, variant) && ItemCosts.equivalent(id, variant))
                    all.add(variant);
            }
        }
        return unmodifiableSet(all);
    }

    static String serialize(Map<Integer, Long> quantities){
        return quantities.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue()).collect(Collectors.joining(","));
    }

    /** "id:quantity" entries; a bare "id" from older versions counts as one. */
    static Map<Integer, Long> parseQuantities(String value){
        if(value == null || value.isEmpty()) return emptyMap();
        Map<Integer, Long> out = new HashMap<>();
        for(String part : value.split(",")){
            var fields = part.trim().split(":", 2);
            try {
                long qty = fields.length > 1 ? Long.parseLong(fields[1].trim()) : 1;
                if(qty > 0) out.merge(Integer.parseInt(fields[0].trim()), qty, OwnedItems::saturatedAdd);
            } catch(NumberFormatException ignored){
                // skip corrupt entries
            }
        }
        return out;
    }

    private String saved(String key){ return configManager.getRSProfileConfiguration(Options.GROUP, key); }

    private Map<Integer, Long> readQuantities(String key){ return parseQuantities(saved(key)); }

    private Set<Integer> read(String key){
        String value = saved(key);
        return value == null || value.isEmpty() ? emptySet() : Names.ids(Arrays.asList(value.split(",")), new HashSet<>());
    }
}
