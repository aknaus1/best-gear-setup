package com.bestgearsetup.supplies;

import com.bestgearsetup.data.*;
import com.bestgearsetup.supplies.GodWarsProtection.Need;
import java.util.*;
import java.util.function.*;

/** Selects the protection items available for a trip before a single-target search. */
public final class GodWarsTrip {

// Keep the first matching stronghold when target patterns overlap.
private static final Map<Names.NameList,List<String>> AREAS=new LinkedHashMap<>();
private static final Map<String,Names.NameList> ITEMS=new HashMap<>();

static {
	var data=Names.load("/com/bestgearsetup/gwd-protection.json");
	for(var god : data.getAsJsonObject("items").entrySet())
		ITEMS.put(god.getKey(),Names.NameList.of(god.getValue()));
	for(var row : data.getAsJsonArray("areas")){
		var area=row.getAsJsonObject();
		var gods=new ArrayList<String>();
		area.getAsJsonArray("gods").forEach(god -> gods.add(god.getAsString()));
		AREAS.put(Names.NameList.of(area.get("targets")),gods);
	}
}

private GodWarsTrip(){}

/** The gods whose items a trip to {@code monster} needs, the stronghold's own first; empty outside the dungeon. */
public static List<String> gods(Monster monster){
	for(var area : AREAS.entrySet())
		if(area.getKey().matches(monster.getLowerName())) return area.getValue();
	return Collections.emptyList();
}

/**
 * The gods a trip to {@code monster} needs, each with the items the search could wear for it ({@code unusable}
 * gives the reason an item can't be worn, null when it can), owned first and then cheapest.
 */
public static List<Need> needs(Game data,Monster monster,Function<Gear,String> unusable,IntPredicate owned,
	ToLongFunction<Gear> price){
	var needs=new ArrayList<Need>();
	for(String god : gods(monster)){
		var names=ITEMS.get(god);
		var items=new ArrayList<Gear>();
		for(Gear item : data.allItems())
			if(names.matches(item.getName()) && unusable.apply(item)==null) items.add(item);
		items.sort(Comparator.comparing((Gear item) -> !owned.test(item.getId())).thenComparingLong(item -> {
			long cost=price.applyAsLong(item);
			return ItemCosts.isKnown(cost) ? cost : Long.MAX_VALUE;
		}));
		needs.add(new Need(god,items,names));
	}
	return needs;
}

/** The search note for the trip's god items, or null outside the dungeon: the gods needed, then any none can cover. */
public static String note(List<Need> needs){
	if(needs.isEmpty()) return null;
	List<String> gods=new ArrayList<>(), missing=new ArrayList<>();
	for(Need need : needs)
		(need.getItems().isEmpty() ? missing : gods).add(Game.titleCase(need.getGod()));
	gods.addAll(missing);
	return "God Wars Dungeon: followers attack unless you wear an item of their god, so this trip needs one item each of "
		+ String.join(", ",gods)+": a setup wearing one is covered, otherwise it carries one to wear on the way in."
		+ (missing.isEmpty() ? "" : " No usable "+String.join(" or ",missing)
		+ " item (not owned, excluded or not wearable), so none is planned.");
}
}
