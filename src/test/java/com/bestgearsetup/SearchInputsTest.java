package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import com.bestgearsetup.calc.Antifire;
import com.bestgearsetup.calc.Levels;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.calc.Style;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.GameDataLoader;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Summary;
import com.bestgearsetup.live.LiveRaid;
import com.bestgearsetup.search.SearchInputs;
import com.bestgearsetup.search.SearchRunner;
import com.bestgearsetup.ui.Sidebar;
import java.awt.Color;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** Search cache keys, and the plugin reusing a style tab only while everything it reads is unchanged. */
public class SearchInputsTest
{
	private static final int SHARK = ItemID.SHARK;
	private static final int WHIP = ItemID.ABYSSAL_WHIP;
	private static final int ARROW = ItemID.DRAGON_ARROW;
	private static Game data;
	private static Map<Integer, Long> prices;

	@BeforeClass
	public static void load() throws Exception
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
		data = new GameDataLoader(RuneLiteAPI.GSON).loadGameData();
		prices = new HashMap<>();
		for (Slot slot : Slot.values())
		{
			for (Gear item : data.getItems(slot))
			{
				prices.put(item.getId(), 100_000L);
			}
		}
		assertTrue(SearchInputs.gearIds(data).contains(WHIP));
		assertFalse(SearchInputs.gearIds(data).contains(SHARK));
		assertFalse(SearchInputs.gearIds(data).contains(ItemID.COINS));
		// Owning a bonecrusher lets a search buy the bonecrusher necklace, so it changes the key like gear.
		assertTrue(SearchInputs.gearIds(data).contains(13116));
		assertTrue(SearchInputs.gearIds(data).contains(ItemID.CA_OFFHAND_MASTER));
		assertTrue(SearchInputs.gearIds(data).contains(ItemID.CA_OFFHAND_GRANDMASTER));
		assertTrue(SearchInputs.consumableIds(data).contains(ARROW));
	}

	private static Options config(Map<String, Object> overrides)
	{
		return Assumptions.capture(new Options() { }, overrides);
	}

	private static Options config(String key, Object value)
	{
		Map<String, Object> overrides = new HashMap<>();
		overrides.put("ammoCount", 100);
		overrides.put(key, value);
		return config(overrides);
	}

	private static SearchInputs key(Options config, Set<Integer> owned, Map<Integer, Long> quantities)
	{
		return SearchInputs.of(data, "vorkath", Levels.maxed(), new int[]{118, 118, 112, 112}, null, false, false,
			99, 0, new HashMap<>(prices), prices, new HashSet<>(owned), new HashMap<>(quantities), config);
	}

	private static SearchInputs key(Options config)
	{
		return key(config, Collections.singleton(WHIP), Collections.emptyMap());
	}

	@Test
	public void sameInputsGiveEqualKeysPerStyle()
	{
		Options a = config("budget", "20m");
		SearchInputs first = key(a);
		SearchInputs again = key(config("budget", "20m"));
		assertEquals(first, again);
		assertEquals(first.hashCode(), again.hashCode());
		assertEquals(first.tab(Style.Type.SLASH), again.tab(Style.Type.SLASH));
		assertNotEquals(first.tab(Style.Type.SLASH), again.tab(Style.Type.CRUSH));
		// A to B and back to A finds A's key again.
		assertNotEquals(first, key(config("budget", "30m")));
		assertEquals(first, key(a));
	}

	@Test
	public void unknownPrayerUnlocksDifferFromNone()
	{
		Options config = config("budget", "10m");
		SearchInputs unknown = SearchInputs.of(data, "vorkath", Levels.maxed(), new int[4], null, false, false, 99,
			0, prices, prices, Collections.emptySet(), Collections.emptyMap(), config);
		SearchInputs none = SearchInputs.of(data, "vorkath", Levels.maxed(), new int[4], Collections.emptySet(),
			false, false, 99, 0, prices, prices, Collections.emptySet(), Collections.emptyMap(), config);
		assertNotEquals(unknown, none);
	}

	/** Each input outside the settings changes the key. */
	@Test
	public void everyOtherInputChangesTheKey()
	{
		Options config = config("budget", "10m");
		Levels maxed = Levels.maxed();
		Levels lower = Levels.builder().attack(98).strength(99).defence(99).ranged(99).magic(99)
			.hitpoints(99).prayer(99).slayer(99).build();
		int[] boosted = {118, 118, 112, 112};
		Set<Integer> owned = Collections.singleton(WHIP);
		SearchInputs base = SearchInputs.of(data, "vorkath", maxed, boosted, null, false, false, 99, 0, prices, prices, owned,
			Collections.emptyMap(), config);
		List<SearchInputs> changed = Arrays.asList(
			SearchInputs.of(data, "zulrah", maxed, boosted, null, false, false, 99, 0, prices, prices, owned, Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", lower, boosted, null, false, false, 99, 0, prices, prices, owned, Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", maxed, new int[]{118, 118, 112, 113}, null, false, false, 99, 0, prices, prices, owned,
				Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", maxed, boosted, Collections.singleton("piety"), false, false, 99, 0, prices, prices,
				owned, Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", maxed, boosted, null, true, false, 99, 0, prices, prices, owned, Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", maxed, boosted, null, false, true, 99, 0, prices, prices, owned, Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", maxed, boosted, null, false, false, 98, 0, prices, prices, owned, Collections.emptyMap(), config),
			SearchInputs.of(data, "vorkath", maxed, boosted, null, false, false, 99, 100, prices, prices, owned, Collections.emptyMap(), config));
		for (int i = 0; i < changed.size(); i++)
		{
			assertNotEquals("input " + i, base, changed.get(i));
		}
	}

	/** Every setting changes the key, except the few no style tab reads. */
	@Test
	public void everySearchedSettingChangesTheKey()
	{
		Options defaults = new Options() { };
		SearchInputs base = key(config(Collections.emptyMap()));
		Set<String> seen = new HashSet<>();
		for (ConfigItemDescriptor item : ConfigItemsForTests.items())
		{
			String name = item.key();
			seen.add(name);
			Object changed = changed(ConfigSettings.getter(name).apply(defaults));
			SearchInputs other = key(config(Collections.singletonMap(name, changed)));
			if (SearchInputs.UNSEARCHED.contains(name))
			{
				assertEquals(name + " is not read by a style tab", base, other);
			}
			else
			{
				assertNotEquals(name + " must change the key", base, other);
			}
		}
		assertTrue("every excluded setting is a config item", seen.containsAll(SearchInputs.UNSEARCHED));
	}

	private static Object changed(Object value)
	{
		if (value instanceof Boolean)
		{
			return !(Boolean) value;
		}
		if (value instanceof Integer)
		{
			return (Integer) value + 1;
		}
		if (value instanceof Double)
		{
			return (Double) value + 1;
		}
		if (value instanceof String)
		{
			return value + "1";
		}
		if (value instanceof Color)
		{
			return new Color(((Color) value).getRGB() ^ 1);
		}
		if (value instanceof Enum)
		{
			Object[] constants = ((Enum<?>) value).getDeclaringClass().getEnumConstants();
			assertTrue(value + " has another choice", constants.length > 1);
			return constants[(((Enum<?>) value).ordinal() + 1) % constants.length];
		}
		throw new AssertionError("No change for a " + value.getClass());
	}

	@Test
	public void onlyOwnershipASearchCanSeeChangesTheKey()
	{
		Options config = config("budget", "10m");
		Map<Integer, Long> stacks = new HashMap<>();
		stacks.put(SHARK, 4L);
		stacks.put(ARROW, 500L);
		SearchInputs base = key(config, new HashSet<>(Arrays.asList(WHIP, SHARK, ARROW)), stacks);
		assertEquals("coins and food don't change a search", base,
			key(config, new HashSet<>(Arrays.asList(WHIP, SHARK, ARROW, ItemID.COINS)), stacks));
		Map<Integer, Long> eaten = new HashMap<>(stacks);
		eaten.put(SHARK, 1L);
		eaten.put(ItemID.COINS, 2_000_000L);
		assertEquals(base, key(config, new HashSet<>(Arrays.asList(WHIP, SHARK, ARROW)), eaten));
		Map<Integer, Long> fired = new HashMap<>(stacks);
		fired.put(ARROW, 400L);
		assertEquals("a stack above the ammo quantity counts as that quantity", base,
			key(config, new HashSet<>(Arrays.asList(WHIP, SHARK, ARROW)), fired));
		fired.put(ARROW, 99L);
		assertNotEquals("below it, the shortfall changes", base,
			key(config, new HashSet<>(Arrays.asList(WHIP, SHARK, ARROW)), fired));
		assertNotEquals("losing gear changes the key", base,
			key(config, new HashSet<>(Arrays.asList(SHARK, ARROW)), stacks));
		Map<Integer, Long> repriced = new HashMap<>(prices);
		repriced.put(WHIP, 1L);
		assertNotEquals(base, SearchInputs.of(data, "vorkath", Levels.maxed(), new int[]{118, 118, 112, 112}, null,
			false, false, 99, 0, repriced, prices, new HashSet<>(Arrays.asList(WHIP, SHARK, ARROW)), stacks, config));
	}

	@Test
	public void aFailureWithoutAMessageNamesItsKind()
	{
		assertEquals("Search failed: NullPointerException", SearchRunner.failure(new NullPointerException()));
		assertEquals("Search failed: IllegalStateException", SearchRunner.failure(new IllegalStateException(" ")));
		assertEquals("Search failed: no data", SearchRunner.failure(new RuntimeException("no data")));
	}

	/** No GE prices a stocked item at its shop price, but its Wilderness risk at the Grand Exchange's. */
	@Test
	public void grandExchangeRiskPricesChangeTheKey()
	{
		Options config = config("noGe", true);
		Map<Integer, Long> shop = new HashMap<>(prices);
		shop.put(WHIP, 5_000L);
		Map<Integer, Long> refreshed = new HashMap<>(prices);
		refreshed.put(WHIP, 3_000_000L);
		Set<Integer> owned = Collections.singleton(WHIP);
		SearchInputs before = SearchInputs.of(data, "vorkath", Levels.maxed(), new int[4], null, false, false, 99, 0, shop,
			prices, owned, Collections.emptyMap(), config);
		assertEquals(before, SearchInputs.of(data, "vorkath", Levels.maxed(), new int[4], null, false, false, 99, 0,
			new HashMap<>(shop), new HashMap<>(prices), owned, Collections.emptyMap(), config));
		assertNotEquals("same shop prices, new GE price", before, SearchInputs.of(data, "vorkath", Levels.maxed(), new int[4],
			null, false, false, 99, 0, shop, refreshed, owned, Collections.emptyMap(), config));
	}

	@Test
	public void ammoStacksDontMatterWhenTheQuantityIsNotCounted()
	{
		Options uncounted = config("ammoCount", 0);
		assertEquals(key(uncounted, Collections.singleton(ARROW), Collections.singletonMap(ARROW, 5L)),
			key(uncounted, Collections.singleton(ARROW), Collections.singletonMap(ARROW, 5000L)));
	}

	/**
	 * The plugin's search: repeated inputs return the same tab lists without searching; changed ones search again.
	 * Each search is followed by its Best in slot comparison, whose tabs are cached the same way.
	 */
	@Test
	public void repeatedSearchReusesTabsAndChangedInputsSearchAgain() throws Exception
	{
		List<List<Setup>> returned = new ArrayList<>();
		int[] searched = {0};
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		plugin.runner = new Runner(plugin)
		{
			@Override
			public List<Setup> searchTab(SearchInputs key, long epoch, BooleanSupplier cancelled, DoubleConsumer progress,
				Supplier<List<Setup>> search)
			{
				List<Setup> found = super.searchTab(key, epoch, cancelled, progress, () ->
				{
					searched[0]++;
					return search.get();
				});
				returned.add(found);
				return found;
			}
		};
		plugin.api = new GameDataLoader(RuneLiteAPI.GSON);
		// The notes read the live locks; a finished search publishes its results.
		plugin.config = new Options() { };
		plugin.panel = mock(Sidebar.class);
		Summary target = data.matchNpc(8061, "Vorkath", 732);
		assertTrue(target.getName().startsWith("vorkath"));
		Map<String, Object> settings = new HashMap<>();
		settings.put("styleMagic", false);
		settings.put("styleAtlatl", false);
		search(plugin, target, settings);
		assertEquals("stab, slash, crush and ranged, then each in Best in slot", 8, searched[0]);
		List<List<Setup>> firstTabs = new ArrayList<>(returned);
		assertFalse(firstTabs.get(3).isEmpty());
		returned.clear();
		search(plugin, target, settings);
		assertEquals("nothing searched again", 8, searched[0]);
		for (int i = 0; i < firstTabs.size(); i++)
		{
			assertSame(firstTabs.get(i), returned.get(i));
		}
		// Only ranged now: its tab is reused.
		settings.put("styleStab", false);
		settings.put("styleSlash", false);
		settings.put("styleCrush", false);
		returned.clear();
		search(plugin, target, settings);
		assertEquals(8, searched[0]);
		assertSame(firstTabs.get(3), returned.get(0));
		assertSame(firstTabs.get(7), returned.get(1));
		// A setting the optimiser reads searches again.
		settings.put("currentHitpoints", 50);
		search(plugin, target, settings);
		assertEquals(10, searched[0]);
		// Clearing (a data reload, account change or shutdown) drops every tab.
		plugin.runner.tabCache.clear();
		settings.remove("currentHitpoints");
		search(plugin, target, settings);
		assertEquals(12, searched[0]);
		// The comparison keeps only decorations. A direct search also uses the owned whip.
		settings.put("antifire", Antifire.SUPER);
		settings.put("mode", SearchMode.UNLIMITED);
		search(plugin, target, settings);
		assertEquals(13, searched[0]);
		SwingUtilities.invokeAndWait(() -> { });
		verify(plugin.panel, times(6)).showResults(any());
		verify(plugin.panel, times(5)).showBestInSlot(any(), any());
		verify(plugin.panel, never()).showError(any());
	}

	/** Exercise real fuse names, accuracy bands, reach and the cache across repeated searches. */
	@Test
	public void distanceChangesTheBestChinchompaFuse()
	{
		Summary target = data.matchNpc(2215, "General Graardor", 624);
		Game chins = new Game(List.of(target), Map.of(), List.of(data.getItem(Slot.WEAPON, 10034)),
			List.of(), Map.of(), Map.of());
		Sidebar panel = mock(Sidebar.class);
		GameDataLoader loader = new GameDataLoader(RuneLiteAPI.GSON);
		SearchRunner runner = new SearchRunner(() -> loader, new java.util.concurrent.atomic.AtomicInteger(),
			(generation, action) -> action.accept(panel), () -> { }, () -> { throw new AssertionError(); });
		int[] distances = {0, 3, 4, 6, 7, 10, 10};
		for (int i = 0; i < distances.length; i++)
		{
			Options options = config(Map.of("mode", SearchMode.UNLIMITED, "aoe", true, "targetDistance", distances[i],
				"defenceXp", i == 6, "thrall", false, "godItems", false));
			runner.runSearch(chins, target, null, false, null, null, false, 99, prices, prices, null,
				Set.of(), Map.of(), 0, options, new LiveRaid(), List.of(), runner.tabCache.epoch(), Set.of());
		}
		var results = org.mockito.ArgumentCaptor.forClass(SearchResults.class);
		verify(panel, times(7)).showResults(results.capture());
		List<SearchResults> searches = results.getAllValues();
		assertTrue(searches.get(0).getNotes().contains("Fighting distance: 1 tile."));
		assertTrue(searches.get(3).getNotes().contains("Fighting distance: 6 tiles."));
		for (int i = 0; i < 5; i++)
		{
			Setup best = searches.get(i).getByType().get(Style.Type.RANGED).get(0);
			assertEquals(i < 2 ? "short fuse" : "medium fuse", best.getLoadout().getStyle().getName());
			assertEquals(9, best.getDps().getTargetsHit());
		}
		assertTrue(searches.get(5).isEmpty());
		assertEquals("long fuse", searches.get(6).getByType().get(Style.Type.RANGED).get(0)
			.getLoadout().getStyle().getName());
	}

	/** Best in slot reads no budget, so a new budget searches its own tabs again but reuses the comparison's. */
	@Test
	public void budgetChangeReusesBestInSlotComparison() throws Exception
	{
		int[] searched = {0};
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		plugin.runner = new Runner(plugin)
		{
			@Override
			public List<Setup> searchTab(SearchInputs key, long epoch, BooleanSupplier cancelled, DoubleConsumer progress,
				Supplier<List<Setup>> search)
			{
				return super.searchTab(key, epoch, cancelled, progress, () ->
				{
					searched[0]++;
					return search.get();
				});
			}
		};
		plugin.api = new GameDataLoader(RuneLiteAPI.GSON);
		plugin.config = new Options() { };
		plugin.panel = mock(Sidebar.class);
		Summary target = data.matchNpc(8061, "Vorkath", 732);
		Map<String, Object> settings = new HashMap<>();
		for (String style : Arrays.asList("styleStab", "styleSlash", "styleCrush", "styleMagic", "styleAtlatl"))
		{
			settings.put(style, false);
		}
		settings.put("mode", SearchMode.BUDGET);
		settings.put("budget", "10m");
		search(plugin, target, settings);
		assertEquals("ranged, then ranged in Best in slot", 2, searched[0]);
		settings.put("budget", "50m");
		search(plugin, target, settings);
		assertEquals("only the budget search's own tab", 3, searched[0]);
		assertEquals(key(SearchRunner.bestInSlot(config("budget", "10m")), Collections.emptySet(), Collections.emptyMap()),
			key(SearchRunner.bestInSlot(config("budget", "50m")), Collections.emptySet(), Collections.emptyMap()));
	}

	/**
	 * Recalculations for the shown results (what-if swaps) run between the Best in slot comparison's tabs rather than
	 * after all of it, and are dropped once a newer search starts.
	 */
	@Test
	public void recalculationsRunBetweenComparisonTabsAndNotForAnOlderSearch()
	{
		List<String> order = new ArrayList<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		plugin.runner = new Runner(plugin)
		{
			@Override
			public List<Setup> searchTab(SearchInputs key, long epoch, BooleanSupplier cancelled, DoubleConsumer progress,
				Supplier<List<Setup>> search)
			{
				order.add("tab");
				if (order.size() == 1)
					plugin.offThread(() -> order.add("swaps"), () -> order.add("dropped"));
				return super.searchTab(key, epoch, cancelled, progress, search);
			}
		};
		java.util.concurrent.ExecutorService executor = mock(java.util.concurrent.ExecutorService.class);
		plugin.executor = executor;
		plugin.api = new GameDataLoader(RuneLiteAPI.GSON);
		plugin.config = new Options() { };
		plugin.panel = mock(Sidebar.class);
		Map<String, Object> settings = new HashMap<>();
		for (String style : Arrays.asList("styleStab", "styleSlash", "styleCrush", "styleMagic", "styleAtlatl"))
			settings.put(style, false);
		settings.put("mode", SearchMode.BUDGET);
		search(plugin, data.matchNpc(8061, "Vorkath", 732), settings);
		assertEquals(Arrays.asList("tab", "swaps", "tab"), order);

		org.mockito.ArgumentCaptor<Runnable> queued = org.mockito.ArgumentCaptor.forClass(Runnable.class);
		plugin.offThread(() -> order.add("stale"), () -> order.add("dropped"));
		plugin.searchGeneration.incrementAndGet();
		verify(executor, times(2)).submit(queued.capture());
		queued.getValue().run();
		assertEquals(Arrays.asList("tab", "swaps", "tab", "dropped"), order);
	}

	/** The Best in slot comparison has one key for every gear source, No GE or not: Best in slot's, at the same ownership. */
	@Test
	public void bestInSlotComparisonKeyIgnoresGearSourceAndNoGe()
	{
		Map<String, Object> budget = new HashMap<>();
		budget.put("noGe", true);
		Options compared = SearchRunner.bestInSlot(config(budget));
		assertEquals(SearchMode.UNLIMITED, compared.mode());
		assertFalse(compared.noGe());
		SearchInputs key = key(compared, Collections.emptySet(), Collections.emptyMap());
		Options owned = config(Collections.singletonMap("mode", SearchMode.OWNED_ONLY));
		assertEquals(key, key(SearchRunner.bestInSlot(owned), Collections.emptySet(), Collections.emptyMap()));
		Map<String, Object> plain = new HashMap<>();
		plain.put("mode", SearchMode.UNLIMITED);
		plain.put("antifire", Antifire.SUPER);
		assertEquals(key, key(config(plain), Collections.emptySet(), Collections.emptyMap()));
		assertNotEquals("the searched gear source", key, key(config(budget), Collections.emptySet(), Collections.emptyMap()));
	}

	/** A cancelled optimiser can return part of a list, so its tab is never remembered; a reused tab is done at once. */
	@Test
	public void cancelledTabIsNotRememberedAndReusedTabReportsDone()
	{
		SearchRunner runner = new BestGearSetupPlugin().runner;
		SearchInputs key = key(config("budget", "10m")).tab(Style.Type.STAB);
		long epoch = runner.tabCache.epoch();
		List<Setup> partial = new ArrayList<>();
		assertEquals(partial, runner.searchTab(key, epoch, () -> true, done -> { }, () -> partial));
		double[] progress = {0};
		List<Setup> complete = runner.searchTab(key, epoch, () -> false, done -> progress[0] = done, ArrayList::new);
		assertEquals("searched, not reused", 0, progress[0], 0);
		assertSame(complete, runner.searchTab(key, epoch, () -> false, done -> progress[0] = done, () ->
		{
			throw new AssertionError("searched again");
		}));
		assertEquals(1, progress[0], 0);
	}

	private static void search(BestGearSetupPlugin plugin, Summary target, Map<String, Object> settings)
	{
		plugin.runner.runSearch(data, target, null, false, null, null, false, 99, prices, prices, null, Collections.singleton(WHIP),
			Collections.emptyMap(), plugin.searchGeneration.get(), config(settings), new LiveRaid(), new ArrayList<>(),
			plugin.runner.tabCache.epoch(), Collections.emptySet());
	}

	/** Wired to the plugin like its own runner, for tests that watch or change how a tab is searched. */
	private static class Runner extends SearchRunner
	{
		Runner(BestGearSetupPlugin plugin)
		{
			super(() -> plugin.api, plugin.searchGeneration, plugin::onPanel, plugin::recalculate,
				() -> plugin.searchFailed = true);
		}
	}
}
