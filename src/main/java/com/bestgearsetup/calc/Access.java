package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;
import java.util.function.*;
import lombok.*;
import static com.bestgearsetup.calc.Weapons.*;
import static com.bestgearsetup.data.ItemCosts.*;
import static java.lang.Math.*;

/**
 * What one search lets the player wear and what it costs: the equipment rules, ownership, buying within the budget
 * and the Wilderness risk of dying with a setup, with the reasons an item is left out.
 */
@RequiredArgsConstructor
public class Access {
    /** Slot.values() copies the array on every call; the cost loops share this one. */
    private static final Slot[] SLOTS = Slot.values();

    private final Game data;
    private final Limits settings;
    private final Levels levels;
    private final Monster monster;
    /** Whether the player owns an item id (bank, inventory, worn or marked owned). */
    private final IntPredicate owned;
    /** Units of an item id held; ammunition beyond this is bought for the ammo quantity. */
    private final IntToLongFunction ownedQuantity;
    /** Acquisition cost of an item, including tradable components of untradeables. */
    private final ToLongFunction<Gear> priceFn;
    /**
     * What losing an item on death costs, when not {@link #priceFn}: No GE buys at shop prices, but the killer gets
     * the item's Grand Exchange value.
     */
    @Setter private ToLongFunction<Gear> riskPriceFn;
    private final Map<Integer, Long> riskValues = new HashMap<>();
    // Ownership is fixed for one search but queried in the innermost cost loops; Gear's Lombok
    // equals/hashCode cover every stat, so these caches key on identity.
    private final Map<Gear, List<Integer>> ownershipVariants = new IdentityHashMap<>();
    private final Map<Gear, Boolean> ownedItems = new IdentityHashMap<>();

    boolean usable(Gear item){ return equipmentAllowed(item) && levels.canEquip(item) && available(item); }

    boolean equipmentAllowed(Gear item){ return disallowedReason(item) == null; }

    /** Why the search's equipment rules leave the item out, whatever the player's levels and items, or null if they don't. */
    private String disallowedReason(Gear item){
        if(settings.getExcluded().contains(item.getId())) return "you excluded it";
        if(!Rules.equipmentAllowed(monster, item)) return "it can't be used against " + monster.getDisplayName();
        if(!settings.isMembersItems() && item.isMembers()) return "members equipment is turned off";
        if(!settings.isDmmItems() && item.isDmmEquipment()) return "DMM equipment is turned off";
        if(!settings.isBetaItems() && item.isBetaEquipment()) return "beta equipment is turned off";
        return !settings.isBountyHunterItems() && item.isBountyHunterEquipment() ? "BH equipment is turned off" : null;
    }

    /**
     * Whether the player owns the item or an equivalent of it, as this search counts ownership: the exact item or a
     * reviewed equivalent charge state.
     */
    public boolean owns(Gear item){
        // get-then-put: computeIfAbsent would allocate a capturing lambda on every call in the cost loops.
        Boolean known = ownedItems.get(item);
        if(known == null){
            known = owned.test(item.getId());
            if(!known)
                for(int variant : ownershipVariants(item))
                    if(owned.test(variant)){
                        known = true;
                        break;
                    }
            ownedItems.put(item, known);
        }
        return known;
    }

    private List<Integer> ownershipVariants(Gear item){
        return item.getVariants().isEmpty() ? Collections.emptyList()
            : ownershipVariants.computeIfAbsent(item, Gear::getOwnershipVariants);
    }

    boolean available(Gear item){
        // Best in slot has no limit: untradeables and every diary tier are assumed obtainable. With No GE, it has
        // whatever a shop stocks, in any currency.
        if(settings.getMode() == SearchMode.UNLIMITED)
            return settings.getShopStock() != null ? settings.getShopStock().stocks(item)
                : !settings.isTradeableOnly() || owns(item) || buyable(item);
        if(owns(item) && ammoShortfall(item) == 0) return true;
        if(settings.getMode().isHeldOnly()){
            // The player chose to wear a locked item, so an owned-only search uses it even when it isn't held.
            // It still costs what buying it would (itemCost), so the result shows the price to pay.
            return item.getSlot() != null && lockedItem(item.getSlot()) == item;
        }
        if(!buyable(item)) return false;
        // An unpriced purchase cannot be shown to fit a budget; uncounted ammunition needs no price. Only items
        // used up per attack (ammo-slot ammunition, blowpipe darts, thrown weapons) are ammunition here: armour and
        // reusable weapons with ranged bonuses are still bought once and need a price.
        long price = price(item);
        return isKnown(price) ? price <= settings.getBudget() : settings.getAmmoCount() <= 0 && consumedPerAttack(item);
    }

    /** The item the slot is locked to, or null. */
    Gear lockedItem(Slot slot){
        Lock lock = settings.getLocks().get(slot);
        return lock == null || lock.getKind() != Lock.Kind.ITEM ? null : data.getItem(slot, lock.getItemId());
    }

    /** Bought rather than earned: never a diary reward, which needs its diary tier. */
    private boolean buyable(Gear item){ return !DiaryRewards.isReward(item.getId()) && purchasable(item); }

    /**
     * Tradeable, or bought through tradable components (a charged staff, a demonic weapon's synapse, an
     * imbued ring). Other untradeables (fire capes, quest gear) count in owned modes only when owned. With No GE,
     * only what a shop stocks, tradeable or not (Void Knight equipment for points); earned gear still needs owning.
     */
    private boolean purchasable(Gear item){
        var shops = settings.getShopStock();
        if(OwnershipRules.requiresOwnership(item.getId()) || item.isEarnedCosmetic()){
            // Earned gear is bought only as a reviewed upgrade of an earned item the player owns (an Avernic defender's
            // hilt for a dragon defender), whose price counts just the parts to buy. Shops don't sell those parts.
            return upgradable(item) && isKnown(price(item));
        }
        return shops != null ? shops.stocks(item) : item.isTradeable() || hasTradableComponents(item.getId());
    }

    /** Earned gear whose reviewed upgrade the player could buy onto an owned base, priced or not. */
    private boolean upgradable(Gear item){
        return (OwnershipRules.requiresOwnership(item.getId()) || item.isEarnedCosmetic()) && settings.getShopStock() == null
            && OwnershipRules.upgradeBases(item.getId()).stream().anyMatch(this::ownsItem);
    }

    private boolean ownsItem(int id){
        Gear base = data.findItem(id);
        return base != null ? owns(base) : owned.test(id);
    }


    /** Why this item cannot be worn in this search, in plain words, or null if it can. */
    public String unusableReason(Gear item){
        String disallowed = disallowedReason(item);
        if(disallowed != null) return disallowed;
        String missing = levels.missingRequirements(item);
        if(missing != null) return "it needs " + missing;
        if(available(item)) return null;
        if(settings.getShopStock() != null && !settings.getShopStock().stocks(item))
            return "no shop stocks it (No GE)";
        // Only a missing price stops an upgrade of an owned earned base.
        String unpriced = "it has no current Grand Exchange price";
        if(settings.getMode() == SearchMode.UNLIMITED)
            return upgradable(item) && !isKnown(price(item)) ? unpriced
                : "you don't own it and it can't be bought (Tradeable only)";
        if(DiaryRewards.isReward(item.getId()))
            return settings.getMode() == SearchMode.INVENTORY_ONLY ? "this diary tier isn't in your inventory or equipment"
                : "you don't own this diary tier";
        if(settings.getMode().isHeldOnly()){
            boolean carried = settings.getMode() == SearchMode.INVENTORY_ONLY;
            return owns(item) ? "you have " + heldQuantity(item) + " of the " + settings.getAmmoCount()
                + " requested (Ammo quantity) and the search uses " + (carried ? "carried" : "owned") + " items only"
                : carried ? "it isn't in your inventory or equipment and the search uses carried items only"
                : "you don't own it and the search uses owned items only";
        }
        if(!purchasable(item))
            return upgradable(item) ? unpriced : settings.getShopStock() != null ? "it must be earned and you don't own it"
                : "it's untradeable and you don't own it";
        long price = price(item);
        return !isKnown(price) ? unpriced
            : "it costs " + Budget.format(price) + ", over your " + Budget.format(settings.getBudget()) + " budget";
    }


    /**
     * Why a lock leaves the slot without mandatory protection, or null if it doesn't.
     *
     * @param item the locked item, or null for an empty / fill lock
     */
    public String protectionLockReason(Slot slot, Gear item){
        return SlayerEquipment.lockConflict(monster, settings, slot, item);
    }

    /** Acquisition price, or {@link ItemCosts#UNKNOWN} if a tradable component has no current quote. */
    private long price(Gear item){
        long price = priceFn.applyAsLong(item);
        return isKnown(price) ? price : UNKNOWN;
    }

    boolean unpriced(Gear item){
        if(item == null || isKnown(price(item))) return false;
        if(consumedPerAttack(item)){
            // Only the units still to buy need a price; none are needed when the quantity isn't counted.
            return ammoShortfall(item) > 0;
        }
        return !owns(item);
    }

    /** Items in the setup that must be bought but have no current price, so its cost is incomplete. */
    public int unpricedItems(Outfit l){
        int count = 0;
        for(Slot s : SLOTS) if(unpriced(l.get(s))) count++;
        return unpriced(l.getLoadedAmmo()) ? count + 1 : count;
    }

    /**
     * GP to acquire the item. Ammunition and thrown weapons cost price x the configured ammo count, less the
     * stack held; blessings and reusable weapons are bought once.
     */
    long itemCost(Gear item){
        if(consumedPerAttack(item)) return ammoCost(item);
        // Unpriced purchases are unavailable in budget mode; elsewhere cost only breaks ties and is reported as incomplete.
        return item == null || owns(item) ? 0 : max(0, price(item));
    }

    /** Price of the ammunition still to buy: the configured quantity minus the stack already held. */
    long ammoCost(Gear item){
        long shortfall = ammoShortfall(item);
        return shortfall == 0 ? 0 : max(0, price(item)) * shortfall;
    }

    /** Units of the configured ammo quantity not covered by what the player holds; 0 if not counted. */
    private long ammoShortfall(Gear item){
        long count = settings.getAmmoCount();
        if(count <= 0 || !consumedPerAttack(item)) return 0;
        return max(0, count - heldQuantity(item));
    }

    /** Units held of the item and its catalogued variants. */
    private long heldQuantity(Gear item){
        return heldQuantity(item.getId(), ownershipVariants(item), ownedQuantity);
    }

    /** Count each reviewed variant as the base item, preserving the unlimited marker on overflow. */
    public static long heldQuantity(int id, List<Integer> variants, IntToLongFunction quantities){
        long held = max(0, quantities.applyAsLong(id));
        for(int variant : variants){
            if(variant == id) continue;
            long more = max(0, quantities.applyAsLong(variant));
            held = held > Long.MAX_VALUE - more ? Long.MAX_VALUE : held + more;
        }
        return held;
    }

    /** Total GP for everything in the setup the player does not own. */
    public long cost(Outfit l){
        long total = 0;
        for(Slot s : SLOTS) total += itemCost(l.get(s));
        total += ammoCost(l.getLoadedAmmo());
        return total;
    }

    boolean withinBudget(long cost){ return settings.getMode() != SearchMode.BUDGET || cost <= settings.getBudget(); }

    /** Count equipped items by acquisition value plus PvP repair fee, independently of ownership and budget. */
    public int expensiveItemCount(Outfit loadout){
        int count = 0;
        for(Slot slot : SLOTS) if(expensive(loadout.get(slot))) count++;
        return count;
    }

    boolean expensive(Gear item){ return item != null && riskValue(item) >= max(0, settings.getExpensiveItemThreshold()); }

    /** What dying with the item loses: its acquisition value plus PvP repair fee, the most for an unknown value. */
    long riskValue(Gear item){
        return riskValues.computeIfAbsent(item.getId(),
            id -> riskValue(item, riskPriceFn == null ? price(item) : riskPriceFn.applyAsLong(item)));
    }

    /** The item's {@code value} plus repair fee: a broken untradeable costs it to use again, on top of anything it drops. */
    private static long riskValue(Gear item, long value){
        return isKnown(value) ? value + pvpRepairCost(item) : Long.MAX_VALUE;
    }

    /** How an item weighs against the Wilderness limits: its risk value under a total cap, else whether it's expensive. */
    long risk(Gear item){
        if(!settings.isWildernessRiskLimited()) return 0;
        return settings.getMaxTotalRisk() > 0 ? riskValue(item) : expensive(item) ? 1 : 0;
    }

    /** The risk values of the different items worn across the loadouts, highest first. */
    long[] riskValues(Outfit... loadouts){
        return items(loadouts).values().stream().mapToLong(item -> -riskValue(item)).sorted().map(v -> -v).toArray();
    }

    /** The different items worn across the loadouts, by id. */
    private static Map<Integer, Gear> items(Outfit... loadouts){
        Map<Integer, Gear> items = new HashMap<>();
        for(Outfit l : loadouts){
            for(Slot slot : SLOTS){
                Gear item = l.get(slot);
                if(item != null) items.put(item.getId(), item);
            }
        }
        return items;
    }

    /** GP lost dying with the loadouts carried together: every item's risk value but the most valuable ones kept. */
    long lostOnDeath(Outfit... loadouts){ return lost(riskValues(loadouts), settings.getMaxExpensiveItems()); }

    /**
     * GP a found setup loses dying in the Wilderness, its spec items included: each item's {@code price} plus repair
     * fee, but for the {@code kept} most valuable; {@link Long#MAX_VALUE} when an item lost has no price.
     */
    public static long lostOnDeath(Setup setup, int kept, ToLongFunction<Gear> price){
        var items = items(setup.getLoadout());
        var special = setup.getSpecial();
        if(special != null)
            for(Gear item : Arrays.asList(special.getWeapon(), special.getOffhand(), special.getAmmo()))
                if(item != null) items.put(item.getId(), item);
        return lost(items.values().stream().mapToLong(item -> riskValue(item, price.applyAsLong(item)))
            .map(v -> -v).sorted().map(v -> -v).toArray(), kept);
    }

    /** The sum of the risk values (highest first) after the {@code kept} most valuable. */
    private static long lost(long[] values, int kept){
        long lost = 0;
        for(int i = max(0, kept); i < values.length; i++){
            if(values[i] == Long.MAX_VALUE) return Long.MAX_VALUE;
            lost += values[i];
        }
        return lost;
    }

    /**
     * Whether the loadouts carried together keep within the Wilderness limits: a spec weapon, and an off-hand or
     * ammunition held only for the spec, are risked like the worn gear. Only the items kept on death may be expensive,
     * and the rest may lose at most the total cap.
     */
    boolean withinWildernessRisk(Outfit... loadouts){
        if(!settings.isWildernessRiskLimited()) return true;
        var values = riskValues(loadouts);
        int kept = max(0, settings.getMaxExpensiveItems());
        return values.length <= kept || values[kept] < max(0, settings.getExpensiveItemThreshold())
            && (settings.getMaxTotalRisk() <= 0 || lost(values, kept) <= settings.getMaxTotalRisk());
    }
}
