package com.bestgearsetup.supplies;

import com.bestgearsetup.data.*;
import com.bestgearsetup.supplies.GodWarsProtection.Need;
import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import lombok.Value;

/** Selects the protection items available for a trip before a single-target search. */
public final class GodWarsTrip {
    private static final JsonObject DATA = Names.load("/com/bestgearsetup/gwd-protection.json");
    private static final List<Area> AREAS = areas();
    private static final Map<String, Names.NameList> ITEMS = items();

    private GodWarsTrip(){}

    private static Map<String, Names.NameList> items(){
        Map<String, Names.NameList> items = new HashMap<>();
        for(var god : DATA.getAsJsonObject("items").entrySet())
            items.put(god.getKey(), Names.NameList.of(god.getValue()));
        return items;
    }

    private static List<Area> areas(){
        List<Area> areas = new ArrayList<>();
        for(var row : DATA.getAsJsonArray("areas")){
            List<String> gods = new ArrayList<>();
            for(var god : row.getAsJsonObject().getAsJsonArray("gods")) gods.add(god.getAsString());
            areas.add(new Area(Names.NameList.of(row.getAsJsonObject().get("targets")), gods));
        }
        return areas;
    }

    /** The gods whose items a trip to {@code monster} needs, the stronghold's own first; empty outside the dungeon. */
    public static List<String> gods(Monster monster){
        for(Area area : AREAS)
            if(area.targets.matches(monster.getLowerName())) return area.gods;
        return Collections.emptyList();
    }

    /**
     * The gods a trip to {@code monster} needs, each with the items the search could wear for it ({@code unusable}
     * gives the reason an item can't be worn, null when it can), owned first and then cheapest.
     */
    public static List<Need> needs(Game data, Monster monster, Function<Gear, String> unusable, IntPredicate owned,
        ToLongFunction<Gear> price){
        List<Need> needs = new ArrayList<>();
        for(String god : gods(monster)){
            var names = ITEMS.get(god);
            List<Gear> items = new ArrayList<>();
            for(Gear item : data.allItems())
                if(names.matches(item.getName()) && unusable.apply(item) == null) items.add(item);
            items.sort(Comparator.comparing((Gear item) -> !owned.test(item.getId())).thenComparingLong(item -> {
                long cost = price.applyAsLong(item);
                return ItemCosts.isKnown(cost) ? cost : Long.MAX_VALUE;
            }));
            needs.add(new Need(god, items, names));
        }
        return needs;
    }

    /** The search note for the trip's god items, or null outside the dungeon: the gods needed, then any none can cover. */
    public static String note(List<Need> needs){
        if(needs.isEmpty()) return null;
        List<String> gods = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for(Need need : needs)
            (need.getItems().isEmpty() ? missing : gods).add(Game.titleCase(need.getGod()));
        gods.addAll(missing);
        return "God Wars Dungeon: followers attack unless you wear an item of their god, so this trip needs one item each of "
            + String.join(", ", gods) + ": a setup wearing one is covered, otherwise it carries one to wear on the way in."
            + (missing.isEmpty() ? "" : " No usable " + String.join(" or ", missing)
            + " item (not owned, excluded or not wearable), so none is planned.");
    }

    @Value
    private static class Area {
        Names.NameList targets;
        List<String> gods;
    }
}
