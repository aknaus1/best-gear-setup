package com.bestgearsetup.data;

import java.util.*;
import java.util.function.*;
import net.runelite.client.game.*;
import static net.runelite.api.gameval.ItemID.*;

/** Tradable components needed to acquire equipment, rather than its resale value. */
public final class ItemCosts {
    /**
     * Untradeables bought for coins from a shop, at their full price: the Culinaromancer's Chest gloves after all
     * Recipe for Disaster subquests, without the Lumbridge diary discount.
     */
    private static final Map<Integer, Long> SHOP_PRICES = Map.of(HUNDRED_GAUNTLETS_LEVEL_1, 65L,
        HUNDRED_GAUNTLETS_LEVEL_2, 130L, HUNDRED_GAUNTLETS_LEVEL_3, 325L,
        HUNDRED_GAUNTLETS_LEVEL_4, 650L, HUNDRED_GAUNTLETS_LEVEL_5, 1_300L,
        HUNDRED_GAUNTLETS_LEVEL_6, 1_950L, HUNDRED_GAUNTLETS_LEVEL_7, 3_250L,
        HUNDRED_GAUNTLETS_LEVEL_8, 6_500L, HUNDRED_GAUNTLETS_LEVEL_9, 130_000L,
        HUNDRED_GAUNTLETS_LEVEL_10, 130_000L);

    /**
     * Perdu's fee to repair untradeables that break on an unprotected PvP death, by item name, from the OSRS Wiki's
     * (broken) page. Ancient sceptres also charge the ancient staff's current price, which their acquisition
     * price already covers.
     */
    private static final Map<String, Integer> REPAIR_COSTS = Names.exact("pvp repair fees");

    private ItemCosts(){}

    /**
     * Coins needed to repair the item after an unprotected PvP death, or 0 if it doesn't break. Variants share
     * their base item's catalogue name, so a trimmed dragon defender pays the fee as well as losing its kit.
     */
    public static long pvpRepairCost(Gear item){
        String name = item.getName() == null ? "" : item.getName().toLowerCase(Locale.ROOT);
        if(name.startsWith("decorative armour")) return 5_000;
        return REPAIR_COSTS.getOrDefault(name, 0);
    }

    /** Component quantities, including consumed upgrades absent from RuneLite's resale mappings. */
    public static Map<Integer, Long> components(int itemId){
        Map<Integer, Long> components = new HashMap<>();
        // The acquisition base: cosmetic variants sold separately can share a RuneLite family without sharing one.
        int base = OwnershipRules.identity(itemId), family = ItemVariationMapping.map(itemId);
        var mappings = mappings(itemId, base);
        if(mappings == null){
            components.put(base, 1L);
        } else {
            for(var mapping : mappings){
                // Reward currencies have a cash-out value, but cannot be bought to acquire gear.
                if(mapping.getTradeableItem() != GRACE
                    && mapping.getTradeableItem() != MOTHERLODE_NUGGET)
                    components.merge(mapping.getTradeableItem(), mapping.getQuantity(), Long::sum);
            }
        }

        if(family == ItemVariationMapping.map(BLOOD_AMULET)){
            components.put(ENCHANTED_ONYX_AMULET, 1L);
            components.put(BLOOD_SHARD, 1L);
        } else if(family == ItemVariationMapping.map(INFERNAL_DEFENDER)
            || family == ItemVariationMapping.map(INFERNAL_DEFENDER_GHOMMAL_5)
            || family == ItemVariationMapping.map(INFERNAL_DEFENDER_GHOMMAL_6)){
            components.remove(base);
            components.put(INFERNAL_DEFENDER_HILT, 1L);
        } else if(family == ItemVariationMapping.map(ABYSSAL_TENTACLE)){
            components.put(ABYSSAL_WHIP, 1L);
        } else if(family == ItemVariationMapping.map(ECHO_BOOTS)){
            components.put(ECHO_CRYSTAL, 1L);
        }
        return Collections.unmodifiableMap(components);
    }

    /**
     * RuneLite's tradable-component mappings for the item or its variation base; null if it has none. A trouver-locked
     * item maps to the parchment (and its coin refund) only, which would make an earned item such as the infernal
     * cape (l) buyable for the parchment's price: it counts as its unlocked item instead.
     */
    private static Collection<ItemMapping> mappings(int itemId, int base){
        var mappings = ItemMapping.map(itemId);
        mappings = mappings == null && base != itemId ? ItemMapping.map(base) : mappings;
        return mappings == null || mappings.stream().anyMatch(m -> m.getTradeableItem() == TROUVER_PARCHMENT)
            ? null : mappings;
    }

    /** Price of an item that cannot be bought without a component that has no current quote. */
    public static final long UNKNOWN = -1;

    /**
     * Current component prices, or {@link #UNKNOWN} if any purchasable component has no quote. RuneLite's mapped
     * bases (an empty blowpipe, an inactive bow, an uncharged helm) and consumed upgrades are always purchasable.
     * Only an item RuneLite maps to nothing is bought as its own variation base, and only when that base can be
     * traded; otherwise it costs its coin shop price, or nothing when it is earned rather than bought.
     *
     * @param tradeable whether the game cache marks an item id as tradeable
     */
    public static long price(Gear item, IntToLongFunction quote, IntPredicate tradeable){
        int base = OwnershipRules.identity(item.getId());
        boolean unmapped = mappings(item.getId(), base) == null;
        long total = SHOP_PRICES.getOrDefault(base, 0L);
        for(var component : components(item.getId()).entrySet()){
            int id = component.getKey();
            long price = quote.applyAsLong(id);
            if(price > 0)
                total += price * component.getValue();
            else if(!unmapped || id != base || item.isTradeable() || tradeable.test(id))
                return UNKNOWN;
        }
        return total;
    }

    public static boolean isKnown(long price){ return price >= 0; }

    /**
     * Whether an item is acquired by buying tradable components: RuneLite maps it to a tradable base
     * (charged Sanguinesti staff, Tumeken's shadow, trident of the swamp; a tormented synapse for the
     * demonic weapons; imbued rings) or it consumes a tradable upgrade. Earned-only untradeables
     * such as fire capes have neither.
     */
    public static boolean hasTradableComponents(int itemId){
        int base = OwnershipRules.identity(itemId);
        boolean mapped = mappings(itemId, base) != null;
        for(int id : components(itemId).keySet())
            if(mapped || id != base) return true;
        return false;
    }

    /** Variants with additional paid components must not be granted merely by owning the base. */
    public static boolean equivalent(int first, int second){ return components(first).equals(components(second)); }
}
