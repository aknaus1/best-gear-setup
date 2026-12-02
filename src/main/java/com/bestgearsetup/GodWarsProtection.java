package com.bestgearsetup;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import lombok.Value;

/**
 * God Wars Dungeon protection: a god's followers attack unless one item devoted to that god is worn, so a trip to
 * a general wears or carries the god items its Wiki Strategies page recommends bringing (Wiki: God Wars Dungeon,
 * the generals' Strategies pages). gwd-protection.json holds each stronghold's targets, the gods it needs and each god's items.
 * A setup already wearing one (or carrying one for its special) covers that god; otherwise the trip carries one to
 * wear on the way in. The gear search itself never trades DPS for a god item.
 */
public final class GodWarsProtection
{
	private static final JsonObject DATA = Names.load("/com/bestgearsetup/gwd-protection.json");
	private static final List<Area> AREAS = areas();
	private static final Map<String, Names.NameList> ITEMS = items();

	private GodWarsProtection()
	{
	}

	private static List<Area> areas()
	{
		List<Area> areas = new ArrayList<>();
		for (JsonElement row : DATA.getAsJsonArray("areas"))
		{
			List<String> gods = new ArrayList<>();
			for (JsonElement god : row.getAsJsonObject().getAsJsonArray("gods"))
				gods.add(god.getAsString());
			areas.add(new Area(Names.NameList.of(row.getAsJsonObject().get("targets")), gods));
		}
		return areas;
	}

	private static Map<String, Names.NameList> items()
	{
		Map<String, Names.NameList> items = new HashMap<>();
		for (Map.Entry<String, JsonElement> god : DATA.getAsJsonObject("items").entrySet())
			items.put(god.getKey(), Names.NameList.of(god.getValue()));
		return items;
	}

	/** The gods whose items a trip to {@code monster} needs, the stronghold's own first; empty outside the dungeon. */
	public static List<String> gods(Monster monster)
	{
		for (Area area : AREAS)
			if (area.targets.matches(monster.getLowerName()))
				return area.gods;
		return Collections.emptyList();
	}

	/**
	 * The gods a trip to {@code monster} needs, each with the items the search could wear for it ({@code unusable}
	 * gives the reason an item can't be worn, null when it can), owned first and then cheapest.
	 */
	public static List<Need> needs(GameData data, Monster monster, Function<Gear, String> unusable, IntPredicate owned,
		ToLongFunction<Gear> price)
	{
		List<Need> needs = new ArrayList<>();
		for (String god : gods(monster))
		{
			Names.NameList names = ITEMS.get(god);
			List<Gear> items = new ArrayList<>();
			for (Slot slot : Slot.values())
				for (Gear item : data.getItems(slot))
					if (names.matches(item.getName()) && unusable.apply(item) == null)
						items.add(item);
			items.sort(Comparator.comparing((Gear item) -> !owned.test(item.getId())).thenComparingLong(item ->
			{
				long cost = price.applyAsLong(item);
				return ItemCosts.isKnown(cost) ? cost : Long.MAX_VALUE;
			}));
			needs.add(new Need(god, items));
		}
		return needs;
	}

	/** The search note for the trip's god items, or null outside the dungeon: the gods needed, then any none can cover. */
	public static String note(List<Need> needs)
	{
		if (needs.isEmpty())
			return null;
		List<String> gods = new ArrayList<>();
		List<String> missing = new ArrayList<>();
		for (Need need : needs)
			(need.items.isEmpty() ? missing : gods).add(GameData.titleCase(need.god));
		gods.addAll(missing);
		return "God Wars Dungeon: followers attack unless you wear an item of their god, so this trip needs one item each of "
			+ String.join(", ", gods) + ": a setup wearing one is covered, otherwise it carries one to wear on the way in."
			+ (missing.isEmpty() ? "" : " No usable " + String.join(" or ", missing)
			+ " item (not owned, excluded or not wearable), so none is planned.");
	}

	@Value
	private static class Area
	{
		Names.NameList targets;
		List<String> gods;
	}

	/** One god a trip needs and the items that can cover it, owned first then cheapest; none when no item can. */
	@Value
	public static class Need
	{
		String god;
		List<Gear> items;

		private boolean isItem(Gear item)
		{
			return item != null && ITEMS.get(god).matches(item.getName());
		}

		/** Whether the setup already has a {@code god} item: worn (a shield behind a two-handed weapon isn't) or carried for its special. */
		public boolean covered(Setup setup)
		{
			Outfit worn = setup.getLoadout();
			Gear weapon = worn.getWeapon();
			for (Slot slot : Slot.values())
				if (!(slot == Slot.SHIELD && weapon != null && weapon.isTwoHanded()) && isItem(worn.get(slot)))
					return true;
			SpecialPlan special = setup.getSpecial();
			return special != null && (isItem(special.getWeapon()) || isItem(special.getOffhand()));
		}

		/**
		 * The item a setup not covering this god carries, with up to {@link TripSupplies#ALTERNATIVES} others the bank may
		 * show in its place; null when none can or it is covered, by the setup or an item {@code carried} for an earlier
		 * god (a staff of light is both Saradomin's and Zamorak's). The item carried is added to {@code carried}.
		 */
		public TripSupplies.Supply supply(Setup setup, List<Gear> carried)
		{
			if (items.isEmpty() || covered(setup) || carried.stream().anyMatch(this::isItem))
				return null;
			carried.add(items.get(0));
			List<Integer> ids = new ArrayList<>();
			for (Gear item : items.subList(0, Math.min(items.size(), 1 + TripSupplies.ALTERNATIVES)))
				ids.add(item.getId());
			return new TripSupplies.Supply(GameData.titleCase(items.get(0).getName()) + " (" + GameData.titleCase(god) + " item)",
				ids, 1);
		}
	}
}
