package com.bestgearsetup.supplies;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.SearchResults;
import com.bestgearsetup.calc.Antifire;
import com.bestgearsetup.calc.Dps;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.Levels;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.calc.SpecialPlan;
import com.bestgearsetup.calc.Style;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.ItemCosts;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Summary;
import com.bestgearsetup.data.WikiData;
import com.bestgearsetup.data.Monsters;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

public class GodWarsProtectionTest
{
	private static final Gson GSON = RuneLiteAPI.GSON;
	private static Game data;
	private static Monsters monsters;

	@BeforeClass
	public static void loadSnapshot() throws Exception
	{
		data = WikiData.get(GSON).gameData(GSON);
		monsters = Monsters.get(GSON);
	}

	private static Monster named(String name)
	{
		Monster monster = new Monster();
		monster.setName(name);
		return monster;
	}

	private static Gear item(String name)
	{
		for (Slot slot : Slot.values())
			for (Gear item : data.getItems(slot))
				if (item.getName().equals(name))
					return item;
		throw new AssertionError("Missing bundled item " + name);
	}

	/** Every god's items the catalogue holds, nothing owned and every item priced the same. */
	private static List<GodWarsProtection.Need> needs(Monster monster)
	{
		return GodWarsProtection.needs(data, monster, item -> null, id -> false, item -> 1000);
	}

	private static Setup setup(Outfit loadout, SpecialPlan special)
	{
		return new Setup(Combat.MELEE, loadout, new Dps(5, 10, 1, 4, 5, null), 0, 0, Collections.emptySet(),
			Collections.emptySet(), special, null);
	}

	@Test
	public void everyAreaNamesBundledMonstersAndEveryGodHasItems()
	{
		Set<String> names = monsters.getSummaries().stream().map(Summary::getName).collect(Collectors.toSet());
		JsonObject table = Names.load("/com/bestgearsetup/gwd-protection.json");
		Set<String> gods = table.getAsJsonObject("items").keySet();
		int areas = 0;
		for (JsonElement row : table.getAsJsonArray("areas"))
		{
			areas++;
			for (JsonElement target : row.getAsJsonObject().getAsJsonArray("targets"))
			{
				assertTrue("Unknown monster " + target, names.contains(target.getAsString()));
				assertFalse(GodWarsProtection.gods(named(target.getAsString())).isEmpty());
			}
			for (JsonElement god : row.getAsJsonObject().getAsJsonArray("gods"))
				assertTrue("Unknown god " + god, gods.contains(god.getAsString()));
		}
		assertEquals(5, areas);
		for (String god : gods)
		{
			Monster target = named(god.equals("zaros") ? "nex" : god.equals("zamorak") ? "k'ril tsutsaroth" : god.equals("bandos")
				? "general graardor" : god.equals("saradomin") ? "commander zilyana" : "kree'arra (normal)");
			GodWarsProtection.Need need = needs(target).get(0);
			assertEquals(god, need.getGod());
			assertTrue(god + " has " + need.getItems().size() + " items", need.getItems().size() >= 20);
		}
	}

	@Test
	public void routesFollowTheStrategyPages()
	{
		assertEquals(Arrays.asList("bandos", "zamorak"), GodWarsProtection.gods(named("sergeant steelwill")));
		assertEquals(Arrays.asList("saradomin", "zamorak"), GodWarsProtection.gods(named("bree")));
		assertEquals(Arrays.asList("armadyl", "zamorak"), GodWarsProtection.gods(named("kree'arra (normal)")));
		assertEquals(Collections.singletonList("zamorak"), GodWarsProtection.gods(named("k'ril tsutsaroth")));
		assertEquals(Collections.singletonList("zaros"), GodWarsProtection.gods(named("glacies")));
		// Game-mode versions and other bosses have no walk through the dungeon.
		assertTrue(GodWarsProtection.gods(named("general graardor (pvm arena)")).isEmpty());
		assertTrue(GodWarsProtection.gods(named("vorkath")).isEmpty());
		assertTrue(GodWarsProtection.gods(new Monster()).isEmpty());
	}

	@Test
	public void godItemsFollowTheWikiListNotTheirNames()
	{
		Set<String> bandos = new HashSet<>();
		Set<String> zaros = new HashSet<>();
		for (GodWarsProtection.Need need : needs(named("nex")))
			if (need.getGod().equals("zaros"))
				need.getItems().forEach(item -> zaros.add(item.getName()));
		for (GodWarsProtection.Need need : needs(named("general graardor")))
			if (need.getGod().equals("bandos"))
				need.getItems().forEach(item -> bandos.add(item.getName()));
		// The ancient mace is Bandos' and the ancient wyvern shield no god's.
		assertTrue(bandos.containsAll(Arrays.asList("ancient mace", "bandos cloak", "bandos tassets", "book of war", "war blessing")));
		assertTrue(zaros.containsAll(Arrays.asList("torva full helm", "zaryte crossbow", "ancient godsword", "hood of darkness",
			"ancient ceremonial top")));
		assertFalse(zaros.contains("ancient mace"));
		assertFalse(zaros.contains("ancient wyvern shield"));
		assertFalse(bandos.contains("saradomin banner"));
	}

	@Test
	public void candidatesAreOwnedFirstThenCheapest()
	{
		Gear cloak = item("zamorak cloak");
		Gear hasta = item("zamorakian hasta");
		ToLongFunction<Gear> price = item -> item == cloak ? 500 : item.isTradeable() ? 100_000 : ItemCosts.UNKNOWN;
		List<GodWarsProtection.Need> needs = GodWarsProtection.needs(data, named("k'ril tsutsaroth"), item -> null,
			id -> id == hasta.getId(), price);
		List<Gear> zamorak = needs.get(0).getItems();
		assertEquals(hasta, zamorak.get(0));
		assertEquals(cloak, zamorak.get(1));
		// Unusable items (not wearable, excluded, not owned in an owned-only search) are left out; none leaves a note.
		List<GodWarsProtection.Need> none = GodWarsProtection.needs(data, named("k'ril tsutsaroth"), item -> "no", id -> false, price);
		assertTrue(none.get(0).getItems().isEmpty());
		assertTrue(GodWarsProtection.note(none).contains("No usable Zamorak item"));
		assertTrue(GodWarsProtection.note(needs).startsWith("God Wars Dungeon: followers attack unless you wear an item of their god"));
		assertNull(GodWarsProtection.note(Collections.emptyList()));
	}

	@Test
	public void wornOrSpecGodItemsCoverTheirGodAndTheRestAreCarried()
	{
		List<GodWarsProtection.Need> needs = needs(named("general graardor"));
		Outfit loadout = new Outfit();
		loadout.set(Slot.LEGS, item("bandos tassets"));
		loadout.set(Slot.SHIELD, item("unholy book"));
		Setup setup = setup(loadout, null);
		assertTrue(needs.get(1).covered(setup));
		// A shield behind a two-handed weapon isn't worn.
		loadout.set(Slot.WEAPON, item("bandos godsword"));
		assertFalse(needs.get(1).covered(setup));
		// Without the book only the tassets' god is covered; the other is carried.
		loadout.set(Slot.WEAPON, null);
		loadout.set(Slot.SHIELD, null);
		assertTrue(needs.get(0).covered(setup));
		assertNull(needs.get(0).supply(setup, new ArrayList<>()));
		assertFalse(needs.get(1).covered(setup));
		Supplies.Supply zamorak = needs.get(1).supply(setup, new ArrayList<>());
		assertEquals(1, zamorak.getCount());
		assertTrue(zamorak.getName(), zamorak.getName().endsWith("(Zamorak item)"));
		assertEquals(1 + Supplies.ALTERNATIVES, zamorak.getIds().size());
		assertEquals(needs.get(1).getItems().get(0).getId(), (int) zamorak.getIds().get(0));
		// A spec weapon carried for the kill covers its god.
		Outfit bare = new Outfit();
		bare.set(Slot.WEAPON, item("abyssal whip"));
		Dps dps = new Dps(5, 10, 1, 4, 5, null);
		Setup spec = setup(bare, new SpecialPlan(item("bandos godsword"), null, null, null, null, null, null, dps, dps, null, 2, 0, 0));
		assertTrue(needs.get(0).covered(spec));
		assertFalse(needs.get(1).covered(spec));
	}

	@Test
	public void oneCarriedItemCoversEveryGodItBelongsTo()
	{
		Gear staff = item("staff of light");
		List<GodWarsProtection.Need> needs = GodWarsProtection.needs(data, named("commander zilyana"), item -> null,
			id -> id == staff.getId(), item -> 0);
		Setup setup = setup(new Outfit(), null);
		List<Gear> carried = new ArrayList<>();
		Supplies.Supply saradomin = needs.get(0).supply(setup, carried);
		assertEquals(staff.getId(), (int) saradomin.getIds().get(0));
		// The staff of light is Zamorak's too, so nothing more is carried for him.
		assertEquals("zamorak", needs.get(1).getGod());
		assertNull(needs.get(1).supply(setup, carried));
	}

	@Test
	public void theTripCarriesUncoveredGodItemsAndFoodFillsWhatIsLeft()
	{
		Monster graardor = monsters.monster("general graardor");
		assertNotNull(graardor);
		List<GodWarsProtection.Need> needs = needs(graardor);
		SearchResults results = new SearchResults(graardor, graardor.getHitpoints(), Collections.<Style.Type, List<Setup>>emptyMap(),
			Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), false, Collections.emptyList(), false, false,
			Collections.emptyList(), null, null, 0, 99, 99, Levels.maxed(), Collections.emptySet(), Antifire.NONE, needs, null, null);
		Outfit loadout = new Outfit();
		loadout.set(Slot.LEGS, item("bandos tassets"));
		Setup setup = setup(loadout, null);
		List<Supplies.Supply> supplies = Supplies.plan(setup, results, Collections.emptyList(), 1, true, id -> false,
			Antifire.NONE, id -> false);
		List<Supplies.Supply> godItems = supplies.stream().filter(s -> s.getName().endsWith(" item)")).collect(Collectors.toList());
		assertEquals(1, godItems.size());
		assertTrue(godItems.get(0).getName().endsWith("(Zamorak item)"));
		// The carried god item takes a slot the food would have filled, and sits before the food.
		assertEquals(Supplies.INVENTORY_SLOTS, Supplies.usedSlots(setup, supplies));
		assertTrue(supplies.indexOf(godItems.get(0)) < supplies.size() - 1);
		// With the option off the results carry no needs, so nothing is added.
		SearchResults off = new SearchResults(graardor, graardor.getHitpoints(), Collections.<Style.Type, List<Setup>>emptyMap(),
			Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), false, Collections.emptyList(), false, false,
			Collections.emptyList(), null, null, 0, 99, 99, Levels.maxed(), Collections.emptySet(), Antifire.NONE,
			Collections.emptyList(), null, null);
		assertTrue(Supplies.plan(setup, off, Collections.emptyList(), 1, true, id -> false, Antifire.NONE, id -> false).stream()
			.noneMatch(s -> s.getName().endsWith(" item)")));
	}
}
