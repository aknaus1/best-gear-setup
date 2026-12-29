package com.bestgearsetup.data;

import com.google.common.base.Suppliers;
import com.google.gson.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Supplier;
import net.runelite.client.game.ItemVariationMapping;

/** Ownership identities are separate from RuneLite's resale and broad cosmetic families. */
public final class OwnershipRules {

/** RuneLite's injected Gson: plugins may not create their own (Plugin Hub disallowed API). */
private static volatile Gson gson;
/** Entries whose variants are charge counts or other providers of the same earned imbue. */
private static final Names.NameList CHARGE_STATES=Names.list("ownership charge states");
/** Earned imbues and upgrades, which buying the tradable base doesn't give. */
private static final Names.NameList EARNED=Names.list("earned upgrades");
/** Exact ids of earned versions whose base is bought, such as raid ornaments. */
private static final Names.NameList EARNED_IDS=Names.list("earned item ids");
private static final Supplier<Rules> RULES=Suppliers.memoize(Rules::new);

/** Built once from the bundled catalogue, on first use rather than at class load, so it can use the client's Gson. */
private static final class Rules {
	private final Map<Integer,Integer> states=new HashMap<>();
	private final Set<Integer> equipmentFamilies=new HashSet<>();
	private final Set<Integer> earned=new HashSet<>();
	private final Map<Integer,List<Integer>> bases=Names.relatedIds("earned upgrade bases");

	Rules(){
		try {
			// The cached catalogue the plugin also loads: no second parse, monster list or deep copy.
			for(Gear item : catalogue().getEquipment().allItems()){
				boolean charge=CHARGE_STATES.matches(item.getName()), upgrade=EARNED.matches(item.getName());
				for(int id : item.allIds()){
					equipmentFamilies.add(ItemVariationMapping.map(id));
					if(charge) states.put(id,item.getId());
					if(upgrade) earned.add(id);
				}
			}
		} catch(IOException e){
			throw new UncheckedIOException(e);
		}
		// Zero-stat hilts are absent from the equipment snapshot, but each tier is a separate unlock.
		for(int hilt : Gear.HILTS.values()) equipmentFamilies.add(ItemVariationMapping.map(hilt));
		// Reviewed charge states sharing their base's identity; ornament blowpipes keep their own.
		Names.relatedIds("ownership charge groups").forEach((base,ids) -> {
			states.put(base,base);
			ids.forEach(id -> states.put(id,base));
		});
	}
}

private OwnershipRules(){}

/** Give the rules the client's Gson; the plugin calls this before anything can query them. */
public static void init(Gson clientGson){gson=clientGson;}

/** Build the rules on a background thread before UI or client-thread code first queries them. */
public static void load(){RULES.get();}

/** The cached catalogue the plugin also loads: no second parse, monster list or deep copy. */
private static WikiData catalogue() throws IOException {
	var loaded=WikiData.loaded();
	if(loaded!=null) return loaded;
	Gson client=gson;
	if(client==null)
		throw new IllegalStateException("OwnershipRules.init must be given the client's Gson first");
	return WikiData.get(client);
}

/** Only reviewed charge states and identical earned tiers share ownership; unknown gear stays exact. */
public static boolean equivalent(int first,int second){
	return first==second || identity(first)==identity(second);
}

/** Acquisition identity for gear; non-equipment such as potion doses keeps its RuneLite family. */
static int identity(int id){
	if(DiaryRewards.isReward(id)) return id;
	Integer state=RULES.get().states.get(id);
	if(state!=null) return state;
	int base=ItemVariationMapping.map(id);
	return RULES.get().equipmentFamilies.contains(base) ? id : base;
}

/**
 * The earned items, any one of which an earned upgrade is made from by buying the parts its price counts (a dragon
 * defender, trimmed or locked, for an Avernic defender's hilt); empty if only owning the upgrade itself will do.
 */
public static List<Integer> upgradeBases(int id){return RULES.get().bases.getOrDefault(id,Collections.emptyList());}

/** Every earned upgrade base, which a search's ownership must track like gear. */
public static Set<Integer> upgradeBaseIds(){
	Set<Integer> ids=new HashSet<>(Gear.HILTS.values());
	RULES.get().bases.values().forEach(ids::addAll);
	return ids;
}

/** Earned imbues cannot be acquired just by buying the tradable base in a budget search. */
public static boolean requiresOwnership(int id){
	return DiaryRewards.isReward(id) || RULES.get().earned.contains(id) || EARNED_IDS.matches(String.valueOf(id));
}
}
