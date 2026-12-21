package com.bestgearsetup.search;

import com.bestgearsetup.ConfigSettings;
import com.bestgearsetup.Options;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Value key of everything one style tab's optimiser reads, so a repeated search can reuse that tab's setups. Each
 * part is an immutable copy compared by value; the game data is not a part, as the cache is cleared (and its epoch
 * moved on) whenever new data is published.
 *
 * <p>Ownership is narrowed to what the optimiser can ask: {@code Access.owns} tests an item's id and its
 * ownership variants, all of which {@link #gearIds} holds, and {@code heldQuantity} is read only
 * for ammunition shortfalls, where a stack counts up to the requested ammo quantity (as in
 * {@code BestGearSetupPlugin.supplyDiffers}). Potions owned reach a tab only through the boosted levels, which are
 * a part instead. Food, coins and loot therefore never change the key. Prices are always a part: held-only searches
 * still price a locked item they don't own, and the optimiser compares items' expensive status (a price threshold)
 * outside the Wilderness limit too.
 */
public final class SearchInputs {
    /**
     * Settings no style tab reads: menu, combat following and highlight presentation, trip supplies, the target list's boss filter,
     * and the style toggles, which only choose which tabs run (each tab searches its own {@link Style.Type}).
     */
    public static final Set<String> UNSEARCHED = Set.of("showMenuOption", "activeEncounter", "highlightBankGear",
        "bankHighlightColor", "inventoryHighlightGear", "inventoryHighlightSpec",
        "inventoryHighlightOther", "inventoryHighlightColor", "theme", "customTheme", "fillFood", "killsPerTrip", "godItems",
        "bossesOnly", "styleStab", "styleSlash", "styleCrush", "styleRanged", "styleMagic", "styleAtlatl");
    /**
     * One copy of each large part (prices, owned ids) by content, shared by every key built with it: keys then
     * compare by reference and cost no more memory than a pointer each. A few recent contents are enough, as prices
     * change only with Grand Exchange refreshes and owned gear only when equipment is gained or lost.
     */
    public static final SearchCache<Object, Object> SHARED = new SearchCache<>(8);

    private final List<Object> values;
    private final int hash;

    private SearchInputs(Object... values){
        this.values = Arrays.asList(values);
        hash = this.values.hashCode();
    }

    /**
     * The shared key of one search; {@link #tab} adds the style. {@code boosted} holds the potion-boosted levels
     * the combat context uses, {@code unlocks} stays null when unknown (the context then assumes every gated
     * prayer, which an empty set would not). {@code riskQuotes} value Wilderness risk and expensive items; No GE's
     * {@code quotes} hold shop prices instead, so a Grand Exchange refresh can change only them.
     */
    public static SearchInputs of(Game data, String target, Levels levels, int[] boosted, Set<String> unlocks,
        boolean eliteDiary, boolean karuulm, int mining, int maxCombat, Map<Integer, Long> quotes,
        Map<Integer, Long> riskQuotes, Set<Integer> owned, Map<Integer, Long> quantities, Options config){
        var gear = gearIds(data);
        var consumables = consumableIds(data);
        int count = config.ammoCount();
        Map<Integer, Long> ammo = new HashMap<>();
        quantities.forEach((id, held) -> {
            if(count > 0 && held > 0 && consumables.contains(id)) ammo.put(id, Math.min(held, count));
        });
        var settings = ConfigSettings.capture(config);
        for(String name : UNSEARCHED) settings[ConfigSettings.index(name)] = null;
        // Best in slot never reads the budget, so a new budget reuses its tabs (and the comparison's).
        if(config.mode() == SearchMode.UNLIMITED)
            settings[ConfigSettings.index(Options.BUDGET_KEY)] = null;
        return new SearchInputs(target, levels, Arrays.stream(boosted).boxed().collect(Collectors.toList()),
            unlocks == null ? null : new HashSet<>(unlocks), eliteDiary, karuulm, mining, maxCombat,
            shared(Collections.unmodifiableMap(quotes)),
            riskQuotes == quotes ? null : shared(Collections.unmodifiableMap(riskQuotes)),
            shared(Collections.unmodifiableSet(owned.stream().filter(gear::contains).collect(Collectors.toSet()))),
            shared(Collections.unmodifiableMap(ammo)), Arrays.asList(settings));
    }

    /** The key of one style tab of this search. */
    public SearchInputs tab(Style.Type type){ return new SearchInputs(this, type); }

    @SuppressWarnings("unchecked")
    private static <T> T shared(T value){
        long epoch = SHARED.epoch();
        Object known = SHARED.get(value, epoch);
        if(known != null) return (T) known;
        SHARED.put(value, value, epoch);
        return value;
    }

    @Override public int hashCode(){ return hash; }

    @Override public boolean equals(Object other){
        // Different hashes settle most comparisons; shared parts then compare by reference.
        return other instanceof SearchInputs && hash == ((SearchInputs) other).hash
            && values.equals(((SearchInputs) other).values);
    }

    /** Equipment ids with their variants, and the earned bases that let a search buy an upgrade. */
    public static Set<Integer> gearIds(Game data){
        Set<Integer> ids = new HashSet<>(idsWithVariants(data, item -> true));
        ids.addAll(OwnershipRules.upgradeBaseIds());
        return Collections.unmodifiableSet(ids);
    }

    public static Set<Integer> consumableIds(Game data){ return idsWithVariants(data, Weapons::consumedPerAttack); }

    private static Set<Integer> idsWithVariants(Game data, Predicate<Gear> wanted){
        Set<Integer> ids = new HashSet<>();
        for(Gear item : data.allItems()){
            if(wanted.test(item)){
                ids.add(item.getId());
                ids.addAll(item.getVariants());
            }
        }
        return Collections.unmodifiableSet(ids);
    }

    public static Set<Integer> excluded(Options config){
        return Names.ids(Arrays.asList(config.excluded().split(",")), new LinkedHashSet<>());
    }
}
