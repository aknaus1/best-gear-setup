package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import org.mockito.ArgumentCaptor;
import com.bestgearsetup.BestGearSetupPlugin.Highlight;
import com.bestgearsetup.account.AccountInternals;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.bank.BankButton;
import com.bestgearsetup.bank.BankView;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Summary;
import com.bestgearsetup.ui.PanelInternals;
import com.bestgearsetup.ui.Sidebar;
import com.bestgearsetup.ui.Theme;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import javax.swing.AbstractButton;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.overlay.OverlayManager;
import org.junit.Test;

/** Another plugin's section and settings card hosted in the sidebar, and the account snapshot it can subscribe to. */
public class ExtensionHostTest
{
	private BestGearSetupPlugin hostedRaid() throws Exception
	{
		BestGearSetupPlugin p = plugin();
		p.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		com.google.gson.Gson gson = net.runelite.http.api.RuneLiteAPI.GSON;
		p.gameData = com.bestgearsetup.data.WikiData.get(gson).gameData(gson);
		SwingUtilities.invokeAndWait(() -> p.panel.onDataLoaded(p.gameData));
		send(p, "account", "version", 1, "reply", "bestgearsetupfights");
		send(p, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", new JPanel(), "targets", List.of("Chambers of Xeric"));
		SwingUtilities.invokeAndWait(() -> p.panel.showSearch("cox"));
		return p;
	}

	private void selectRaid(BestGearSetupPlugin p) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> field((Container) PanelInternals.named(p.panel, "search")).postActionEvent());
		assertTrue(PanelInternals.named(p.panel, "extension").isVisible());
	}

	@Test
	public void onlyTheHostedExtensionCanSetRaidScalingWithinBounds() throws Exception
	{
		BestGearSetupPlugin plugin = hostedRaid();
		var items = ConfigItemsForTests.items();
		for (String key : List.of("raidPartySize", "toaRaidLevel", "toaPathLevel", "miningLevel"))
		{
			var range = items.stream().filter(item -> key.equals(item.getItem().keyName()))
				.findFirst().orElseThrow().getRange();
			int min = range.min();
			int max = range.max();
			for (int valid : new int[]{min, max / 2, max})
			{
				String text = String.valueOf(valid);
				send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", key, "value", text);
				assertEquals(key, text, settings.remove("set:" + key));
			}
			for (Object invalid : List.of(String.valueOf(min - 1), String.valueOf(max + 1), 1, true,
				"", " 1", "+1", "01", "1.0", "1e1", "1a", "2147483648"))
			{
				send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", key, "value", invalid);
				assertFalse(key + " = " + invalid, settings.containsKey("set:" + key));
			}
			send(plugin, "set", "version", 1, "id", "another", "key", key, "value", "1");
			assertFalse(settings.containsKey("set:" + key));
		}
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "currentHitpoints", "value", "1");
		assertFalse(settings.containsKey("set:currentHitpoints"));
	}

	@Test
	public void changingProfilesLeavesTheRaidAndClearsItsBankImmediately() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(4151), "inventory", List.of());
		assertTrue(p.getBankHighlightIds().contains(4151));
		SwingUtilities.invokeAndWait(() ->
		{
			// Queue one last layout before the profile changes, while the panel reset must wait.
			p.onPluginMessage(new PluginMessage("bestgearsetup", "layout", Map.of("version", 1,
				"id", "bestgearsetupfights", "worn", List.of(22947), "inventory", List.of())));
			p.onRuneScapeProfileChanged(null);
			assertTrue(p.getBankHighlightIds().isEmpty());
		});
		send(p, "offer", "version", 1, "id", "bestgearsetupfights");
		assertEquals("", lastAccount().get("target"));
		assertTrue(p.getBankHighlightIds().isEmpty());
		assertFalse(PanelInternals.named(p.panel, "extension").isVisible());
		assertTrue(PanelInternals.named(p.panel, "results").isVisible());
		assertTrue(PanelInternals.statusLabel(p.panel).isVisible());
		assertTrue(PanelInternals.statusLabel(p.panel).getText().contains("Account changed"));
	}

	private Map<String, Object> lastAccount()
	{
		return posted.stream().filter(m -> "account".equals(m.getName())).reduce((x, y) -> y).get().getData();
	}

	@Test
	public void raidOutfitCanDifferFromThePackedKitWithoutChangingBankOutlines() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		List<List<Integer>> inventory = List.of(List.of(0, 11804), List.of(2, 2444));
		List<Integer> worn = List.of(4151, 6585);
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", inventory,
			"specItems", List.of(11804), "phaseGear", worn);
		Set<Integer> bank = p.getBankHighlightIds();
		assertTrue(bank.containsAll(List.of(4151, 6585, 11804, 2444)));

		// The recalculated room uses the items actually brought into the raid.
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", inventory,
			"specItems", List.of(11804), "phaseGear", List.of(4587, 1725, -1, "4151"));
		assertTrue(gearOutlined(p).containsAll(List.of(4587, 1725)));
		assertFalse(gearOutlined(p).contains(-1));
		assertEquals(bank, p.getBankHighlightIds());
		assertEquals(List.of(4587, 1725), BankHighlightTest.drawn(p, true, false, 4151, 6585, 4587, 1725, 11804, 2444));
		assertTrue(BankHighlightTest.drawn(p, false, false, 4587, 1725).isEmpty());
		assertEquals(List.of(4151, 6585, 11804, 2444), BankHighlightTest.drawn(p, true, true, 4151, 6585, 4587, 1725, 11804, 2444));

		// A planned special weapon can be the regular weapon in the displayed outfit.
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", inventory,
			"specItems", List.of(11804), "phaseGear", List.of(11804));
		assertEquals(List.of(11804), BankHighlightTest.drawn(p, true, false, 4587, 1725, 11804));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", inventory,
			"specItems", List.of(11804), "phaseGear", worn);
		assertEquals(Highlight.SPEC, p.getHighlights().get(11804));
		assertEquals(List.of(4151, 6585), BankHighlightTest.drawn(p, true, false, 4151, 6585, 4587, 1725, 11804));
		assertEquals(bank, p.getBankHighlightIds());
	}

	@Test
	public void phaseOutlinesIncludePackedUnknownGearAndLoadedDartsOnlyWhileShown() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		int unknown = 999999, darts = 11230;
		assertNull(p.gameData.findItem(unknown));
		List<List<Integer>> inventory = List.of(List.of(0, unknown));
		List<List<Integer>> preparation = List.of(List.of(2, darts));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(12926), "inventory", inventory,
			"preparation", preparation, "phaseGear", List.of(unknown, darts));
		assertEquals(List.of(unknown, darts), BankHighlightTest.drawn(p, true, false, unknown, darts, 12926));
		Set<Integer> bank = p.getBankHighlightIds();
		assertTrue(bank.containsAll(List.of(unknown, darts, 12926)));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(12926), "inventory", inventory,
			"preparation", preparation, "phaseGear", List.of());
		assertEquals(Highlight.BANK_ONLY, p.getHighlights().get(unknown));
		assertEquals(Highlight.OTHER, p.getHighlights().get(darts));
		assertEquals(bank, p.getBankHighlightIds());
	}

	@Test
	public void specialOnlyGearAndItsVariantsKeepTheirBankCellsAndOlderLayoutsClearTheRole() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		// The live client supplies the cache name of the ornamented godsword.
		p.gameData.addVariantItems(net.runelite.http.api.RuneLiteAPI.GSON,
			id -> id == 20370 ? "Bandos godsword (or)" : null, id -> false);
		List<List<Integer>> inventory = List.of(List.of(0, 11804), List.of(), List.of(0, 4151), List.of(2, 2444, 169));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory", inventory,
			"specItems", List.of(11804, 10828, 2444, "4151", -1));
		assertEquals(Highlight.GEAR, p.getHighlights().get(10828));
		assertEquals(Highlight.GEAR, p.getHighlights().get(4151));
		assertEquals(Highlight.SPEC, p.getHighlights().get(11804));
		assertEquals(Highlight.SPEC, p.getHighlights().get(20370));
		assertEquals(Highlight.OTHER, p.getHighlights().get(2444));
		assertFalse(p.getBankHighlightIds().contains(-1));
		Set<Integer> bank = p.getBankHighlightIds();
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory", inventory,
			"specItems", List.of(11804), "phaseGear", List.of(4151));
		assertEquals(bank, p.getBankHighlightIds());
		assertEquals(Highlight.BANK_ONLY, p.getHighlights().get(10828));
		assertEquals(Highlight.GEAR, p.getHighlights().get(4151));
		assertEquals(Highlight.SPEC, p.getHighlights().get(11804));
		assertEquals(Highlight.OTHER, p.getHighlights().get(2444));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory", inventory,
			"phaseGear", List.of(11804));
		assertEquals(Highlight.GEAR, p.getHighlights().get(20370));
		assertEquals(Highlight.BANK_ONLY, p.getHighlights().get(4151));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory", inventory,
			"phaseGear", List.of());
		assertFalse(p.getHighlights().containsValue(Highlight.GEAR));
		assertEquals(bank, p.getBankHighlightIds());
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory", inventory);
		assertEquals(Highlight.GEAR, p.getHighlights().get(4151));
		assertEquals(bank, p.getBankHighlightIds());
		assertEquals(Highlight.GEAR, p.getHighlights().get(11804));
		assertFalse(p.getHighlights().containsValue(Highlight.SPEC));
	}

	@Test
	public void preparationIsSeparateFromTheHostedInventoryAndClearedByOlderPlans() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		BankView bank = mock(BankView.class);
		set(p, "bankView", bank);
		List<List<Integer>> supplies = List.of(List.of(1, 554, 4694), List.of(2, 2444, 169));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(4151), "inventory", List.of(),
			"preparation", supplies, "prayer", true);
		verify(bank).setSelection(any(), any(), any(), any(), eq(List.of()), eq(supplies), eq(true));
		assertTrue(p.getBankHighlightIds().containsAll(List.of(554, 4694, 2444, 169)));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(4151), "inventory", List.of());
		assertEquals(Set.of(4151), p.getBankHighlightIds());
	}

	@Test
	public void aWieldedDartKeepsTheBlessingInTheAmmoCell() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		List<Integer> worn = List.of(22947, 11230);
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", List.of());
		assertTrue("old senders", p.getBankHighlightIds().containsAll(worn));
		BankView bank = mock(BankView.class);
		set(p, "bankView", bank);
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", List.of(),
			"wornSlots", Map.of("AMMO", 22947, "WEAPON", 11230));
		ArgumentCaptor<Setup> setup = ArgumentCaptor.forClass(Setup.class);
		verify(bank).setSelection(setup.capture(), any(), any(), any(), eq(List.of()), eq(List.of()), eq(false));
		assertEquals(22947, setup.getValue().getLoadout().get(Slot.AMMO).getId());
		assertEquals(11230, setup.getValue().getLoadout().getWeapon().getId());
		assertTrue(p.getBankHighlightIds().containsAll(worn));
		// Slots keyed by anything but their names are ignored, and the rest of the layout still applies.
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", worn, "inventory", List.of(List.of(0, 4151)),
			"wornSlots", new java.util.TreeMap<>(Map.of(1, 22947, 3, 11230)));
		assertEquals(Set.of(4151), p.getBankHighlightIds());
	}

	/**
	 * The host's own result (a followed form's, or a version picked by hand) outlines its gear: the previous form's
	 * stay while the next is searched, its result replaces them, and a failure clears them.
	 */
	@Test
	public void inventoryOutlinesFollowTheShownResult() throws Exception
	{
		BestGearSetupPlugin p = plugin();
		Summary crawling = new Summary();
		crawling.setName("Kalphite Queen (Crawling)");
		p.gameData = new Game(Collections.singletonList(crawling), Collections.emptyMap(), Arrays.asList(gear(4151, Slot.WEAPON),
			gear(12926, Slot.WEAPON)), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		net.runelite.client.game.ItemManager images = mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(images.getImage(org.mockito.ArgumentMatchers.anyInt())).thenAnswer(i ->
			new net.runelite.client.util.AsyncBufferedImage(null, 32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB));
		SwingUtilities.invokeAndWait(() ->
		{
			p.panel = new Sidebar(p, p.config, images, mock(net.runelite.client.game.SpriteManager.class),
				mock(net.runelite.client.game.SkillIconManager.class));
			p.panel.onDataLoaded(p.gameData);
			p.panel.showResults(result(4151));
			assertEquals(Set.of(4151), gearOutlined(p));
			p.panel.showSearching(crawling);
			assertEquals(Set.of(4151), gearOutlined(p));
			p.panel.showResults(result(12926));
			assertEquals(Set.of(12926), gearOutlined(p));
			p.panel.clearResults("");
			assertTrue(p.getHighlights().isEmpty());
		});
	}

	/** The items outlined as gear; the result's trip supplies are outlined too. */
	private static Set<Integer> gearOutlined(BestGearSetupPlugin p)
	{
		Set<Integer> gear = new java.util.HashSet<>();
		p.getHighlights().forEach((id, kind) -> { if (kind == Highlight.GEAR) gear.add(id); });
		return gear;
	}

	private static SearchResults result(int weapon)
	{
		Outfit worn = new Outfit();
		worn.set(Slot.WEAPON, gear(weapon, Slot.WEAPON));
		Setup setup = new Setup(Combat.MELEE, worn, new com.bestgearsetup.calc.Dps(3, 0, 1, 4, 12, null), 0, 0,
			Collections.emptySet(), Collections.emptySet(), null, null);
		return TestResults.of(new com.bestgearsetup.data.Monster(), 100, Map.of(com.bestgearsetup.calc.Style.Type.SLASH,
			List.of(setup)), List.of(), Map.of(), Map.of(), false);
	}

	/** The extension leaving takes its phase outlines with it. */
	@Test
	public void withdrawingTheExtensionClearsItsPhaseOutlines() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory",
			List.of(List.of(0, 4151)), "phaseGear", List.of());
		assertEquals(Highlight.BANK_ONLY, p.getHighlights().get(4151));
		send(p, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertFalse(p.getHighlights().containsValue(Highlight.BANK_ONLY));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory",
			List.of(List.of(0, 4151)), "phaseGear", List.of());
		assertFalse("a late layout changes nothing", p.getHighlights().containsValue(Highlight.BANK_ONLY));
	}

	@Test
	public void withdrawingAnExtensionRemovesOpenSuggestionsAndInvalidatesOldClicks() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		Container list = (Container) PanelInternals.named(p.panel, "suggestions");
		Component row = list.getComponent(0);
		send(p, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertEquals(0, list.getComponentCount());
		SwingUtilities.invokeAndWait(() ->
		{
			row.dispatchEvent(new java.awt.event.MouseEvent(row, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			field((Container) PanelInternals.named(p.panel, "search")).postActionEvent();
		});
		assertFalse(PanelInternals.named(p.panel, "extension").isVisible());
		send(p, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", new JPanel(), "targets", List.of("Chambers of Xeric"));
		SwingUtilities.invokeAndWait(() -> p.panel.showSearch("cox"));
		selectRaid(p);
	}

	@Test
	public void hostedRaidReceivesEffectiveShopStockAndChanges() throws Exception
	{
		settings.put("mode", "BUDGET");
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		Map<Integer, Integer> coins = new HashMap<>(Map.of(9144, 33));
		send(p, "shopAccess", "version", 1, "coins", coins, "other", Map.of(4151, "50 points"));
		assertEquals(Map.of(), lastAccount().get("shops"));
		settings.put("noGe", "true");
		changed(p, Options.NO_GE_KEY);
		coins.clear();
		assertEquals(Map.of("version", 1, "coins", Map.of(9144, 33), "other", Map.of(4151, "50 points")), lastAccount().get("shops"));
		send(p, "shopAccess", "version", 1, "coins", coins, "other", Map.of());
		assertEquals(Map.of("version", 1, "coins", Map.of(), "other", Map.of()), lastAccount().get("shops"));
		send(p, "shopAccess", "version", 1, "stopped", true);
		assertEquals(Map.of(), lastAccount().get("shops"));
	}

	/** What the plugin posted, in order. */
	private final List<PluginMessage> posted = new ArrayList<>();
	private final Map<String, String> settings = new HashMap<>();

	private BestGearSetupPlugin plugin() throws Exception
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{ return ConfigItemsForTests.descriptor(); }
			@Override public Map<Slot, Lock> getLocks() { return Collections.emptyMap(); }
			@Override public Set<Integer> getExcluded() { return Collections.singleton(4151); }
			@Override public void setConfig(String key, Object value) { settings.put("set:" + key, (String) value); }
		};
		plugin.config = new Options()
		{
			@Override public SearchMode mode() { return SearchMode.valueOf(settings.getOrDefault("mode", "OWNED_ONLY")); }
			@Override public String budget() { return settings.getOrDefault("budget", "50m"); }
			@Override public boolean noGe() { return Boolean.parseBoolean(settings.get("noGe")); }
			@Override public boolean tradeableOnly() { return Boolean.parseBoolean(settings.get("tradeableOnly")); }
			@Override public String locks() { return "WEAPON:4151"; }
		};
		com.bestgearsetup.data.OwnershipRules.init(net.runelite.http.api.RuneLiteAPI.GSON);
		plugin.ownedItems = new OwnedItems(null, null);
		plugin.clientToolbar = mock(ClientToolbar.class);
		plugin.clientThread = new ClientThread()
		{
			@Override public void invoke(Runnable runnable) { runnable.run(); }
			@Override public void invokeLater(Runnable runnable) { runnable.run(); }
		};
		plugin.eventBus = new EventBus()
		{
			@Override public void post(Object event)
			{
				if (event instanceof PluginMessage) { posted.add((PluginMessage) event); }
			}
			@Override public void unregister(Object object) { }
		};
		Sidebar[] panels = new Sidebar[1];
		SwingUtilities.invokeAndWait(() -> panels[0] = new Sidebar(plugin, plugin.config, null, null, null));
		plugin.panel = panels[0];
		return plugin;
	}

	private static void send(BestGearSetupPlugin plugin, String name, Object... keysAndValues) throws Exception
	{
		Map<String, Object> data = new HashMap<>();
		for (int i = 0; i < keysAndValues.length; i += 2)
		{
			data.put((String) keysAndValues[i], keysAndValues[i + 1]);
		}
		plugin.onPluginMessage(new PluginMessage("bestgearsetup", name, data));
		SwingUtilities.invokeAndWait(() -> {});
	}

	/** Whether the component is shown under the results, on the results page. */
	private static boolean underResults(BestGearSetupPlugin plugin, JPanel section)
	{
		return section.getParent() == PanelInternals.named(plugin.panel, "extension")
			&& SwingUtilities.isDescendingFrom(section, PanelInternals.named(plugin.panel, "resultsScroll"));
	}

	/** The Assumptions card holding these settings, or null. */
	private static Container card(BestGearSetupPlugin plugin, JPanel settings)
	{
		return SwingUtilities.isDescendingFrom(settings, PanelInternals.named(plugin.panel, "fightEditor"))
			? SwingUtilities.getAncestorNamed("extensionSection", settings) : null;
	}

	/** The title on the hosted settings card's header. */
	private static String cardTitle(BestGearSetupPlugin plugin)
	{
		return ((AbstractButton) PanelInternals.named(plugin.panel, "extensionToggle")).getText();
	}

	/** The client refuses to start a plugin whose subscriber isn't named after its event. */
	@Test
	public void theEventBusAcceptsThePluginsSubscribers()
	{
		new EventBus().register(new BestGearSetupPlugin());
	}

	@Test
	public void aHostedSectionSitsWithTheResultsAndItsSettingsInAssumptionsUntilWithdrawn() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		JPanel options = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", options);
		assertTrue(underResults(plugin, fights));
		// Below the result itself, which is rebuilt without it.
		Component results = PanelInternals.named(plugin.panel, "results");
		Container column = results.getParent().getParent();
		List<Component> order = Arrays.asList(column.getComponents());
		assertEquals(order.indexOf(results.getParent()) + 1, order.indexOf(fights.getParent().getParent()));
		SwingUtilities.invokeAndWait(() -> plugin.panel.clearResults("Account changed"));
		assertTrue(underResults(plugin, fights));
		// Its settings are one more Assumptions card, under the title it gave; no page or button of its own.
		assertTrue(cardTitle(plugin), cardTitle(plugin).contains("Fights"));
		assertSame(PanelInternals.named(plugin.panel, "extensionCard"), card(plugin, options).getParent());
		// Between the Trip and Raid scaling cards.
		Component slot = PanelInternals.named(plugin.panel, "extensionCard").getParent();
		List<Component> cards = Arrays.asList(slot.getParent().getComponents());
		assertEquals(cards.indexOf(PanelInternals.named(plugin.panel, "tripSection").getParent()) + 1, cards.indexOf(slot));
		assertEquals(cards.indexOf(PanelInternals.named(plugin.panel, "raidScalingSection").getParent()) - 1, cards.indexOf(slot));
		assertNull(PanelInternals.named(plugin.panel, "extensionEditor"));
		assertNull(PanelInternals.named(plugin.panel, "extensionButton"));
		assertEquals(2, posted.size());
		assertEquals("the account snapshot comes first", "account", posted.get(0).getName());
		assertEquals("bestgearsetupfights", posted.get(1).getNamespace());
		assertEquals("hosted", posted.get(1).getName());
		assertEquals(Map.of("version", 1, "bankSections", true, "raidSettings", true), posted.get(1).getData());

		// Offered again (after "ready"): the new components replace the old ones.
		JPanel again = new JPanel();
		JPanel optionsAgain = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", again,
			"settings", optionsAgain);
		assertNull(fights.getParent());
		assertNull(card(plugin, options));
		assertTrue(underResults(plugin, again));
		assertTrue(cardTitle(plugin), cardTitle(plugin).contains("Fights"));
		assertSame(card(plugin, optionsAgain), PanelInternals.named(plugin.panel, "extensionSection"));
		assertEquals(1, ((Container) PanelInternals.named(plugin.panel, "extensionCard")).getComponentCount());
		assertEquals(4, posted.size());

		// Withdrawn: both are handed back, detached, and nothing of them is left.
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertNull(again.getParent());
		assertFalse(SwingUtilities.isDescendingFrom(optionsAgain, plugin.panel));
		assertEquals(0, ((Container) PanelInternals.named(plugin.panel, "extension")).getComponentCount());
		assertEquals(0, ((Container) PanelInternals.named(plugin.panel, "extensionCard")).getComponentCount());
		assertEquals(4, posted.size());
	}

	/** The section's entry leads the Version picker, picked; while it is, the section stands in for the result. */
	@Test
	public void theOfferedEntryLeadsTheVersionPickerAndTheSectionShowsInPlaceOfTheResult() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		Summary zulrah = new Summary();
		zulrah.setName("Zulrah");
		plugin.gameData = new Game(Collections.singletonList(zulrah), Collections.singletonMap("head", Arrays.asList(gear(10828, Slot.HEAD))),
			Arrays.asList(gear(4151, Slot.WEAPON), gear(12926, Slot.WEAPON)), Collections.emptyList(), Collections.emptyMap(),
			Collections.emptyMap());
		JPanel fights = new JPanel();
		Component section = PanelInternals.named(plugin.panel, "extension");
		Component results = PanelInternals.named(plugin.panel, "results");
		Component versionRow = PanelInternals.named(plugin.panel, "version");
		javax.swing.JComboBox<Object> versions = PanelInternals.versionBox(plugin.panel);
		Outfit worn = new Outfit();
		worn.set(Slot.WEAPON, gear(4151, Slot.WEAPON));
		Setup single = new Setup(Combat.MELEE, worn, null, 0, 0, Collections.emptySet(), Collections.emptySet(), null, null);
		SwingUtilities.invokeAndWait(() ->
		{
			plugin.panel.onDataLoaded(plugin.gameData);
			plugin.panel.selectMonster(zulrah, false);
			plugin.setBankHighlightedSetup(single);
		});
		// Nothing hosted: an offer does nothing.
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights", "entry", "Full fight");
		assertEquals(1, versions.getItemCount());
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", new JPanel());
		assertFalse("the section waits for its entry", section.isVisible());
		assertFalse(versionRow.isVisible());
		posted.clear();

		send(plugin, "offer", "version", 1, "id", "another", "entry", "Full fight");
		assertEquals(1, versions.getItemCount());
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights", "entry", "Full fight");
		assertEquals(2, versions.getItemCount());
		assertEquals("Full fight", versions.getItemAt(0));
		assertEquals("picked by default", "Full fight", versions.getSelectedItem());
		assertTrue(versionRow.isVisible());
		assertTrue(section.isVisible());
		assertFalse("the single result isn't shown twice", results.isVisible());
		assertEquals(1, posted.size());
		assertEquals("bestgearsetupfights", posted.get(0).getNamespace());
		assertEquals("selected", posted.get(0).getName());
		assertEquals(Map.of("version", 1, "selected", true), posted.get(0).getData());
		assertTrue("the result's setup leaves the bank", plugin.getBankHighlightIds().isEmpty());

		// The fight's items take the bank: worn in the equipment cells, carried in the inventory.
		send(plugin, "layout", "version", 1, "id", "bestgearsetupfights", "worn", Arrays.asList(10828, 12926, "x", 5),
			"inventory", Arrays.asList(Arrays.asList(0, 4151, 7L), "x"));
		assertEquals(Set.of(10828, 12926, 4151), plugin.getBankHighlightIds());
		// Its supplies too, each in its inventory slot: what it is, then the ids one of which is withdrawn.
		send(plugin, "layout", "version", 1, "id", "bestgearsetupfights", "worn", Arrays.asList(10828, 12926),
			"inventory", Arrays.asList(Arrays.asList(0, 4151), List.of(), Arrays.asList(2, 2444, 169), Arrays.asList(2, 2444, 169)));
		assertEquals(Set.of(10828, 12926, 4151, 2444, 169), plugin.getBankHighlightIds());
		assertEquals("a carried switch is gear", Highlight.GEAR, plugin.getHighlights().get(4151));
		assertEquals(Highlight.OTHER, plugin.getHighlights().get(169));
		send(plugin, "layout", "version", 1, "id", "bestgearsetupfights", "worn", Arrays.asList(10828, 12926),
			"inventory", Arrays.asList(Arrays.asList(0, 4151)));
		assertFalse("the section says its own status", PanelInternals.statusLabel(plugin.panel).isVisible());
		// A rule changed in the section's result is stored here, as one changed in a result is; nothing else is.
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "excluded", "value", "4151,11802");
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "mode", "value", "BUDGET");
		send(plugin, "set", "version", 1, "id", "another", "key", "locks", "value", "");
		assertEquals("4151,11802", settings.get("set:excluded"));
		assertFalse(settings.containsKey("set:mode"));
		assertFalse(settings.containsKey("set:locks"));
		// CoX Challenge Mode too, as the boolean's own text; anything else isn't stored.
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "coxChallengeMode", "value", "yes");
		assertFalse(settings.containsKey("set:coxChallengeMode"));
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "coxChallengeMode", "value", "true");
		assertEquals("true", settings.get("set:coxChallengeMode"));
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "coxChallengeMode", "value", "false");
		assertEquals("false", settings.get("set:coxChallengeMode"));
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "excludedSpellbooks", "value", "ancient");
		assertEquals("ancient", settings.get("set:excludedSpellbooks"));
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "thrall", "value", "false");
		assertEquals("false", settings.get("set:thrall"));
		// Oversized values and impossible item ids are ignored.
		send(plugin, "set", "version", 1, "id", "bestgearsetupfights", "key", "excluded", "value", "1,".repeat(40_000));
		assertEquals("4151,11802", settings.get("set:excluded"));
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", -5, "owned", true);
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", 0, "owned", true);
		assertTrue(plugin.ownedItems.getManual().isEmpty());
		// A mark is set or removed only by a real Boolean: a missing or mistyped one leaves it as it was.
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", 4151, "owned", true);
		assertTrue(plugin.ownedItems.isManual(4151));
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", 4151);
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", 4151, "owned", "false");
		assertTrue(plugin.ownedItems.isManual(4151));
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", 4151, "owned", false);
		assertTrue(plugin.ownedItems.getManual().isEmpty());
		// A phase's outfit outlines only its own gear; picking another version by hand gives the result's outlines back.
		send(plugin, "layout", "version", 1, "id", "bestgearsetupfights", "worn", Arrays.asList(10828, 12926),
			"inventory", Arrays.asList(Arrays.asList(0, 4151)), "phaseGear", List.of());
		assertEquals(Highlight.BANK_ONLY, plugin.getHighlights().get(4151));
		// A result arriving meanwhile, or a clear, waits; an offer repeated with each search changes nothing.
		SwingUtilities.invokeAndWait(() -> plugin.setBankHighlightedSetup(single));
		assertEquals(Set.of(10828, 12926, 4151), plugin.getBankHighlightIds());
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights", "entry", "Full fight");
		assertEquals(2, versions.getItemCount());
		assertEquals(1, posted.size());

		// Picking the single version brings the result and its bank setup back, without a search.
		SwingUtilities.invokeAndWait(() -> versions.setSelectedItem(zulrah));
		assertFalse(section.isVisible());
		assertTrue(results.isVisible());
		assertEquals(Map.of("version", 1, "selected", false), posted.get(1).getData());
		assertTrue(PanelInternals.statusLabel(plugin.panel).isVisible());
		assertEquals(Set.of(4151), plugin.getBankHighlightIds());
		assertEquals(Map.of(4151, Highlight.GEAR), plugin.getHighlights());
		send(plugin, "layout", "version", 1, "id", "bestgearsetupfights", "worn", Arrays.asList(10828),
			"inventory", Collections.emptyList());
		assertEquals("only while its entry is picked", Set.of(4151), plugin.getBankHighlightIds());
		// The user's pick stays through the offers of later searches of the target.
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights", "entry", "Full fight");
		SwingUtilities.invokeAndWait(() -> plugin.panel.selectMonster(zulrah, false));
		assertEquals(zulrah, versions.getSelectedItem());
		assertEquals(2, posted.size());

		// Picked again, then taken back (the target has no fight after all): the result returns.
		SwingUtilities.invokeAndWait(() -> versions.setSelectedIndex(0));
		assertTrue(section.isVisible());
		SwingUtilities.invokeAndWait(() -> plugin.panel.selectMonster(zulrah, false));
		assertEquals("searching the target again keeps the entry picked", "Full fight", versions.getSelectedItem());
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights");
		assertEquals(1, versions.getItemCount());
		assertEquals(zulrah, versions.getSelectedItem());
		assertFalse(versionRow.isVisible());
		assertFalse(section.isVisible());
		assertTrue(results.isVisible());
		assertEquals(Map.of("version", 1, "selected", false), posted.get(posted.size() - 1).getData());

		// Clearing the search, or the extension leaving, drops the entry and shows the results again.
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights", "entry", "Full raid");
		assertTrue(section.isVisible());
		SwingUtilities.invokeAndWait(plugin.panel::clearSearch);
		assertEquals(0, versions.getItemCount());
		assertFalse(section.isVisible());
		assertTrue(results.isVisible());
		SwingUtilities.invokeAndWait(() -> plugin.panel.selectMonster(zulrah, false));
		send(plugin, "offer", "version", 1, "id", "bestgearsetupfights", "entry", "Full raid");
		assertTrue(section.isVisible());
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertEquals(1, versions.getItemCount());
		assertFalse(section.isVisible());
		assertTrue(results.isVisible());
	}

	/** The extension's own search items are listed with the monsters; one searched shows the section, with no monster. */
	@Test
	public void theExtensionsTargetsAreSearchItemsOfTheirOwn() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", new JPanel(), "targets", Arrays.asList("Chambers of Xeric", 7, "Theatre of Blood"));
		Component section = PanelInternals.named(plugin.panel, "extension");
		Component results = PanelInternals.named(plugin.panel, "results");
		Container suggestions = (Container) PanelInternals.named(plugin.panel, "suggestions");
		net.runelite.client.ui.components.IconTextField search =
			(net.runelite.client.ui.components.IconTextField) PanelInternals.named(plugin.panel, "search");
		javax.swing.JTextField typed = field(search);
		SwingUtilities.invokeAndWait(() -> search.setText("of"));
		assertEquals("the names, not what else came with them", 2, suggestions.getComponentCount());
		SwingUtilities.invokeAndWait(() -> search.setText("tob"));
		assertEquals("by its initials", 1, suggestions.getComponentCount());
		SwingUtilities.invokeAndWait(() -> search.setText("toa"));
		assertEquals(0, suggestions.getComponentCount());
		SwingUtilities.invokeAndWait(() -> search.setText(" COX "));
		assertEquals(1, suggestions.getComponentCount());
		posted.clear();

		SwingUtilities.invokeAndWait(typed::postActionEvent);
		assertEquals("Chambers of Xeric", search.getText());
		assertEquals(0, suggestions.getComponentCount());
		assertTrue(section.isVisible());
		assertFalse(results.isVisible());
		assertEquals("no version of it to pick", 0, PanelInternals.versionBox(plugin.panel).getItemCount());
		assertEquals(Map.of("version", 1, "selected", true), posted.get(posted.size() - 1).getData());
		assertEquals("Chambers of Xeric", posted.get(posted.size() - 2).getData().get("target"));

		// Cleared, the results are back and the extension hears that nothing is searched.
		posted.clear();
		SwingUtilities.invokeAndWait(plugin::clearGearSearch);
		assertFalse(section.isVisible());
		assertTrue(results.isVisible());
		assertEquals("", search.getText());
		assertTrue(posted.stream().anyMatch(m -> Map.of("version", 1, "selected", false).equals(m.getData())));
		assertEquals("", posted.stream().filter(m -> "account".equals(m.getName())).reduce((x, y) -> y).get().getData().get("target"));

		// Searched again, then the extension leaves: its items go with it.
		SwingUtilities.invokeAndWait(() -> search.setText("theatre"));
		SwingUtilities.invokeAndWait(typed::postActionEvent);
		assertTrue(section.isVisible());
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertFalse(section.isVisible());
		assertTrue(results.isVisible());
		SwingUtilities.invokeAndWait(() -> search.setText("theatre"));
		assertEquals(0, suggestions.getComponentCount());
	}

	/** The text field inside, where Enter is pressed. */
	private static javax.swing.JTextField field(Container in)
	{
		for (Component c : in.getComponents())
		{
			javax.swing.JTextField found = c instanceof javax.swing.JTextField ? (javax.swing.JTextField) c
				: c instanceof Container ? field((Container) c) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static Gear gear(int id, Slot slot)
	{
		Gear gear = new Gear();
		gear.setId(id);
		gear.setName("item " + id);
		gear.setSlot(slot);
		return gear;
	}

	/** A section that hides itself, as when the target isn't one of its fights, takes no room. */
	@Test
	public void aHiddenSectionTakesNoRoom() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		fights.setPreferredSize(new java.awt.Dimension(200, 80));
		fights.setVisible(false);
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", new JPanel());
		assertEquals(0, PanelInternals.named(plugin.panel, "extension").getPreferredSize().height);
		fights.setVisible(true);
		assertEquals(80, PanelInternals.named(plugin.panel, "extension").getPreferredSize().height);
	}

	@Test
	public void hostedIsSaidBeforeThePanelIsShownAndThemed() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		boolean[] shownWhenTold = {true};
		plugin.eventBus = new EventBus()
		{
			@Override public void post(Object event)
			{
				shownWhenTold[0] = SwingUtilities.isDescendingFrom(fights, plugin.panel);
			}
		};
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", new JPanel());
		assertFalse("the extension rebuilds for its new place before the theme is applied", shownWhenTold[0]);
		assertTrue(SwingUtilities.isDescendingFrom(fights, plugin.panel));
	}

	@Test
	public void theHostedPanelIsThemedAgainWhenItAsksSoNestedRebuildsMatch() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		JPanel result = new JPanel();
		fights.add(result);
		JPanel options = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", options);
		Theme.setCustom("{\"well\": \"#654321\"}");
		Theme.use(Theme.CUSTOM);
		try
		{
			// A plan finishing adds to a panel two levels down: no container event reaches the host.
			JPanel row = new JPanel();
			row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			SwingUtilities.invokeAndWait(() -> result.add(row));
			send(plugin, "restyle", "version", 1, "id", "other");
			assertEquals("only the hosted extension may ask", ColorScheme.DARKER_GRAY_COLOR, row.getBackground());
			JPanel optionRow = new JPanel();
			optionRow.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			SwingUtilities.invokeAndWait(() -> options.add(optionRow));
			send(plugin, "restyle", "version", 1, "id", "bestgearsetupfights");
			assertEquals(new Color(0x654321), row.getBackground());
			assertEquals("the settings card is themed with the section", new Color(0x654321), optionRow.getBackground());

			// Withdrawn: a late request themes nothing.
			send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
			JPanel late = new JPanel();
			late.setBackground(ColorScheme.DARKER_GRAY_COLOR);
			SwingUtilities.invokeAndWait(() -> result.add(late));
			send(plugin, "restyle", "version", 1, "id", "bestgearsetupfights");
			assertEquals(ColorScheme.DARKER_GRAY_COLOR, late.getBackground());
		}
		finally
		{
			Theme.use(Theme.CLASSIC);
			Theme.setCustom("");
		}
	}

	@Test
	public void startingPostsReadyAndStoppingHandsThePanelBack() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		plugin.onPluginChanged(new PluginChanged(plugin, true));
		assertTrue(posted.stream().anyMatch(m -> "bestgearsetup".equals(m.getNamespace()) && "ready".equals(m.getName())));
		posted.clear();
		JPanel fights = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", fights,
			"settings", new JPanel());
		posted.clear();

		set(plugin, "overlayManager", mock(OverlayManager.class));
		set(plugin, "bankView", mock(BankView.class));
		set(plugin, "bankButton", mock(BankButton.class));
		set(plugin, "monsterIcons", new com.bestgearsetup.ui.MonsterIcons(null, null));
		plugin.storedItemsBridge = mock(com.bestgearsetup.account.StoredItemsBridge.class);
		plugin.executor = mock(ExecutorService.class);
		Sidebar panel = plugin.panel;
		SwingUtilities.invokeAndWait(plugin::shutDown);
		assertNull(fights.getParent());
		assertFalse(SwingUtilities.isDescendingFrom(fights, panel));
		assertEquals(1, posted.size());
		assertEquals("bestgearsetupfights", posted.get(0).getNamespace());
		assertEquals("unhosted", posted.get(0).getName());
		assertEquals(Collections.singletonMap("version", 1), posted.get(0).getData());
	}

	@Test
	public void subscribersAreForgottenWhenTheyWithdrawOrThePluginStops() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		send(plugin, "account", "version", 1, "reply", "another");
		// Naming a plugin that isn't hosted unsubscribes nothing: anyone could send it.
		send(plugin, "extension", "version", 1, "id", "another", "title", "Fights");
		posted.clear();
		changed(plugin, Options.BUDGET_KEY);
		assertEquals(2, posted.size());
		// The hosted extension withdrawing forgets its subscription.
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", new JPanel());
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		posted.clear();
		changed(plugin, Options.BUDGET_KEY);
		assertEquals(1, posted.size());
		assertEquals("another", posted.get(0).getNamespace());
		// Restarting in one go, withdrawn and offered again before the panel catches up, keeps the new subscription.
		SwingUtilities.invokeAndWait(() ->
		{
			plugin.onPluginMessage(new PluginMessage("bestgearsetup", "extension", Map.of("version", 1, "id", "another",
				"title", "Other", "component", new JPanel(), "settings", new JPanel())));
			plugin.onPluginMessage(new PluginMessage("bestgearsetup", "extension", Map.of("version", 1, "id", "another",
				"title", "Other")));
			plugin.onPluginMessage(new PluginMessage("bestgearsetup", "account", Map.of("version", 1, "reply", "another")));
		});
		SwingUtilities.invokeAndWait(() -> {});
		posted.clear();
		changed(plugin, Options.BUDGET_KEY);
		assertEquals(1, posted.size());

		set(plugin, "overlayManager", mock(OverlayManager.class));
		set(plugin, "bankView", mock(BankView.class));
		set(plugin, "bankButton", mock(BankButton.class));
		set(plugin, "monsterIcons", new com.bestgearsetup.ui.MonsterIcons(null, null));
		plugin.storedItemsBridge = mock(com.bestgearsetup.account.StoredItemsBridge.class);
		plugin.executor = mock(ExecutorService.class);
		SwingUtilities.invokeAndWait(plugin::shutDown);
		Field replies = BestGearSetupPlugin.class.getDeclaredField("accountReplies");
		replies.setAccessible(true);
		assertTrue(((Set<?>) replies.get(plugin)).isEmpty());
	}

	@Test
	public void theAccountSnapshotIsSentOnRequestAndWhenItsSettingsChange() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		Map<Integer, Long> bank = new HashMap<>();
		bank.put(4151, 1L);
		bank.put(995, 2_000_000L);
		AccountInternals.setBank(plugin.ownedItems, bank);
		plugin.ownedItems.rebuild();

		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		assertEquals(1, posted.size());
		PluginMessage answer = posted.get(0);
		assertEquals("bestgearsetupfights", answer.getNamespace());
		assertEquals("account", answer.getName());
		Map<String, Object> data = answer.getData();
		assertEquals(1, data.get("version"));
		assertEquals(bank, data.get("owned"));
		assertEquals("OWNED_ONLY", data.get("mode"));
		assertEquals(50_000_000L, data.get("budget"));
		assertEquals("WEAPON:4151", data.get("locks"));
		assertEquals(Collections.singletonList(4151), new ArrayList<>((Collection<?>) data.get("excluded")));
		assertEquals("no target is searched yet", "", data.get("target"));
		// A copy: changing it changes nothing here.
		((Map<Integer, Long>) data.get("owned")).clear();
		assertEquals(bank, plugin.ownedItems.quantitySnapshot());

		// A subscriber hears about the settings it was sent, not others.
		settings.put("budget", "1m");
		changed(plugin, Options.BUDGET_KEY);
		changed(plugin, "killsPerTrip");
		assertEquals(2, posted.size());
		assertEquals(1_000_000L, posted.get(1).getData().get("budget"));

		// Inventory + equipped only sends what that mode searches: nothing is carried here.
		settings.put("mode", "INVENTORY_ONLY");
		changed(plugin, Options.MODE_KEY);
		assertEquals(3, posted.size());
		assertEquals("INVENTORY_ONLY", posted.get(2).getData().get("mode"));
		assertEquals(Collections.emptyMap(), posted.get(2).getData().get("owned"));
	}

	@Test
	public void storedPotionsReachFightsOnlyOnceSettledAndOnlyInOwnedModes() throws Exception
	{
		var plugin = plugin();
		plugin.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		var bottles = Map.of(2434, 3L);
		AccountInternals.setPotionStorage(plugin.ownedItems, bottles);
		plugin.onGameTick(null);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(Map.of(), lastAccount().get("owned"));
		plugin.onGameTick(null);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(bottles, lastAccount().get("owned"));
		assertEquals(false, lastAccount().get("bankKnown"));
		settings.put("mode", "INVENTORY_ONLY");
		changed(plugin, Options.MODE_KEY);
		assertEquals(Map.of(), lastAccount().get("owned"));
	}

	@Test
	public void firstEmptyBankIsPublishedWithSettledItems() throws Exception
	{
		var plugin = plugin();
		plugin.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		assertEquals(false, lastAccount().get("bankKnown"));
		var bank = mock(net.runelite.api.ItemContainer.class);
		org.mockito.Mockito.when(bank.getItems()).thenReturn(new net.runelite.api.Item[0]);
		// Leave a matching pre-bank total in the pending snapshot.
		plugin.ownedItems.onContainerChanged(net.runelite.api.gameval.InventoryID.LOOTING_BAG, bank);
		plugin.onGameTick(null);
		plugin.onGameTick(null);
		plugin.ownedItems.onContainerChanged(net.runelite.api.gameval.InventoryID.BANK, bank);
		plugin.onGameTick(null);
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		assertEquals(false, lastAccount().get("bankKnown"));
		plugin.onGameTick(null);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(true, lastAccount().get("bankKnown"));
		assertEquals(Map.of(), lastAccount().get("owned"));
		settings.put("mode", "INVENTORY_ONLY");
		changed(plugin, Options.MODE_KEY);
		assertEquals(false, lastAccount().get("bankKnown"));
	}

	@Test
	public void markingAnItemDoesNotConfirmThePendingBank() throws Exception
	{
		var plugin = plugin();
		plugin.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		var bank = mock(net.runelite.api.ItemContainer.class);
		org.mockito.Mockito.when(bank.getItems()).thenReturn(new net.runelite.api.Item[0]);
		plugin.ownedItems.onContainerChanged(net.runelite.api.gameval.InventoryID.BANK, bank);
		plugin.onGameTick(null);
		plugin.setManualOwned(4151, true);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(false, lastAccount().get("bankKnown"));
		assertEquals(Map.of(4151, Long.MAX_VALUE), lastAccount().get("owned"));
		plugin.onGameTick(null);
		plugin.onGameTick(null);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(true, lastAccount().get("bankKnown"));
	}

	/** Tradeable only is sent as the search applies it: in Best in slot alone, and not once No GE's stock limits it. */
	@Test
	public void theSnapshotSaysWhetherTradeableOnlyApplies() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		assertEquals(false, lastAccount().get("tradeableOnly"));
		settings.put("tradeableOnly", "true");
		changed(plugin, Options.TRADE_KEY);
		assertEquals("not in Owned only", false, lastAccount().get("tradeableOnly"));
		settings.put("mode", "UNLIMITED");
		changed(plugin, Options.MODE_KEY);
		assertEquals(true, lastAccount().get("tradeableOnly"));
		int before = posted.size();
		settings.put("tradeableOnly", "false");
		changed(plugin, Options.TRADE_KEY);
		assertEquals("unticking it sends the snapshot again", before + 1, posted.size());
		assertEquals(false, lastAccount().get("tradeableOnly"));
		settings.put("tradeableOnly", "true");
		changed(plugin, Options.TRADE_KEY);
		assertEquals(true, lastAccount().get("tradeableOnly"));
		settings.put("noGe", "true");
		changed(plugin, Options.NO_GE_KEY);
		assertEquals("No GE without Field Guide's stock leaves it on", true, lastAccount().get("tradeableOnly"));
		int sent = posted.size();
		send(plugin, "shopAccess", "version", 1, "coins", Map.of(9144, 33), "other", Map.of());
		assertEquals("the stock arriving sends it again", sent + 1, posted.size());
		assertEquals(false, lastAccount().get("tradeableOnly"));
	}

	/** Snapshots asked for from several threads leave from the Swing thread, in order, none older than the one before. */
	@Test
	public void accountSnapshotsLeaveInOrderFromTheSwingThread() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		List<Boolean> onSwing = new ArrayList<>();
		EventBus bus = plugin.eventBus;
		plugin.eventBus = new EventBus()
		{
			@Override public void post(Object event)
			{
				onSwing.add(SwingUtilities.isEventDispatchThread());
				bus.post(event);
			}
		};
		settings.put("budget", "0m");
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		Thread[] threads = new Thread[4];
		for (int i = 0; i < threads.length; i++)
		{
			String budget = (i + 1) + "m";
			threads[i] = new Thread(() ->
			{
				synchronized (settings) { settings.put("budget", budget); }
				plugin.onConfigChanged(changed(Options.BUDGET_KEY));
			});
			threads[i].start();
		}
		for (Thread thread : threads)
			thread.join();
		SwingUtilities.invokeAndWait(() -> {});
		assertTrue(onSwing.stream().allMatch(Boolean::booleanValue));
		// Changes that arrive together may share a snapshot, but the last one always reads the final setting.
		assertTrue(posted.size() >= 2 && posted.size() <= 5);
		assertEquals(Long.parseLong(settings.get("budget").replace("m", "")) * 1_000_000L, lastAccount().get("budget"));
	}

	/** With an extension's own target shown there is no search to run again, so the mark itself sends the account. */
	@Test
	public void aManualOwnedMarkIsSentWhenNoSearchWouldSendIt() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		plugin.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		assertEquals(1, posted.size());
		plugin.setManualOwned(4151, true);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(2, posted.size());
		assertTrue(((Map<?, ?>) posted.get(1).getData().get("owned")).containsKey(4151));
	}

	/** An extension's mark is for the account it was sent under: one still waiting when the account changes is dropped. */
	@Test
	public void anOwnedMarkThatWaitedAcrossAnAccountSwitchIsDropped() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		plugin.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", new JPanel());
		ClientThread direct = plugin.clientThread;
		List<Runnable> waiting = new java.util.ArrayList<>();
		plugin.clientThread = new ClientThread()
		{
			@Override public void invoke(Runnable runnable) { waiting.add(runnable); }
		};
		send(plugin, "owned", "version", 1, "id", "bestgearsetupfights", "item", 4151, "owned", true);
		assertEquals(1, waiting.size());
		plugin.clientThread = direct;
		SwingUtilities.invokeAndWait(() -> plugin.onRuneScapeProfileChanged(null));
		waiting.forEach(Runnable::run);
		assertFalse(plugin.ownedItems.isManual(4151));
		// The same holds when the switch lands before the mark reaches the client thread: it keeps its first epoch.
		plugin.setManualOwned(4151, true, Integer.MIN_VALUE);
		assertFalse(plugin.ownedItems.isManual(4151));
		plugin.setManualOwned(4151, true);
		assertTrue(plugin.ownedItems.isManual(4151));
	}

	/** Anyone may subscribe to the account, but the list of subscribers is bounded. */
	@Test
	public void accountSubscribersAreBounded() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		plugin.ownedItems = new OwnedItems(mock(net.runelite.client.config.ConfigManager.class), null);
		for (int i = 0; i < 40; i++)
		{
			send(plugin, "account", "version", 1, "reply", "subscriber" + i);
		}
		// Each asker got its own snapshot, the ones past the limit included.
		assertEquals(40, posted.size());
		assertEquals("subscriber39", posted.get(39).getNamespace());
		posted.clear();
		plugin.setManualOwned(4151, true);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(32, posted.size());
		// The hosted extension can subscribe however full the list was before it arrived.
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", new JPanel());
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		posted.clear();
		plugin.setManualOwned(4151, false);
		SwingUtilities.invokeAndWait(() -> {});
		assertEquals(33, posted.size());
		assertTrue(posted.stream().anyMatch(message -> "bestgearsetupfights".equals(message.getNamespace())
			&& "account".equals(message.getName())));
	}

	/** A layout's cells past the last inventory slot, or of no known group, are outlined no more than they are laid out. */
	@Test
	public void cellsTheBankLeavesOutAreNotOutlined() throws Exception
	{
		BestGearSetupPlugin p = hostedRaid();
		selectRaid(p);
		List<Object> cells = new java.util.ArrayList<>(Collections.nCopies(28, List.of()));
		cells.add(Arrays.asList(0, 4151));
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828), "inventory", cells);
		assertEquals(Set.of(10828), p.getBankHighlightIds());
		send(p, "layout", "version", 1, "id", "bestgearsetupfights", "worn", List.of(10828),
			"inventory", Arrays.asList(Arrays.asList(9, 4151), Arrays.asList(-1, 4151), Arrays.asList(5, 385)));
		assertEquals(Set.of(10828, 385), p.getBankHighlightIds());
	}

	/** Hosting again reuses the settings card, and a withdrawn panel's settings are let go. */
	@Test
	public void theSettingsCardIsReusedAndEmptiedWhenWithdrawn() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel first = new JPanel();
		JPanel second = new JPanel();
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", first);
		Container card = card(plugin, first);
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights", "component", new JPanel(),
			"settings", second);
		assertSame(card, card(plugin, second));
		assertNull(first.getParent());
		send(plugin, "extension", "version", 1, "id", "bestgearsetupfights", "title", "Fights");
		assertNull(second.getParent());
	}

	/** The extension plans for the target searched here, so it hears when that changes or is cleared. */
	@Test
	public void theSnapshotNamesTheSearchedTargetAndIsSentAgainWhenItIsCleared() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		send(plugin, "account", "version", 1, "reply", "bestgearsetupfights");
		posted.clear();
		Summary zulrah = new Summary();
		zulrah.setName("Zulrah (Serpentine)");
		// Without loaded data no search starts, and nothing is said.
		SwingUtilities.invokeAndWait(() -> plugin.findBestSetup(zulrah));
		assertTrue(posted.isEmpty());

		set(plugin, "lastSearched", zulrah);
		changed(plugin, Options.BUDGET_KEY);
		assertEquals("Zulrah (Serpentine)", posted.get(0).getData().get("target"));
		assertEquals("its search found it off task", false, posted.get(0).getData().get("onTask"));
		set(plugin, "searchedOnTask", true);
		changed(plugin, Options.BUDGET_KEY);
		assertEquals(true, posted.get(1).getData().get("onTask"));
		posted.clear();
		SwingUtilities.invokeAndWait(plugin::clearGearSearch);
		assertEquals(1, posted.size());
		assertEquals("account", posted.get(0).getName());
		assertEquals("", posted.get(0).getData().get("target"));
		assertEquals(false, posted.get(0).getData().get("onTask"));
	}

	@Test
	public void unknownVersionsAndWrongTypesAreIgnored() throws Exception
	{
		BestGearSetupPlugin plugin = plugin();
		JPanel fights = new JPanel();
		send(plugin, "extension", "version", 2, "id", "x", "title", "Fights", "component", fights,
			"settings", new JPanel());
		send(plugin, "extension", "id", "x", "title", "Fights", "component", fights,
			"settings", new JPanel());
		send(plugin, "extension", "version", 1L, "id", "x", "title", "Fights", "component", fights,
			"settings", new JPanel());
		send(plugin, "extension", "version", 1, "id", 7, "title", "Fights", "component", fights,
			"settings", new JPanel());
		send(plugin, "extension", "version", 1, "id", "x", "component", fights);
		send(plugin, "extension", "version", 1, "id", "x", "title", "Fights", "component", "not a component",
			"settings", new JPanel());
		// A section needs its settings card.
		send(plugin, "extension", "version", 1, "id", "x", "title", "Fights", "component", fights);
		send(plugin, "extension", "version", 1, "id", "x", "title", "Fights", "component", fights, "settings", "no");
		send(plugin, "account", "version", 1, "reply", 7);
		send(plugin, "account", "version", 2, "reply", "x");
		// Withdrawing a panel that isn't hosted does nothing.
		send(plugin, "extension", "version", 1, "id", "x", "title", "Fights");
		plugin.onPluginMessage(new PluginMessage("other", "extension",
			Map.of("version", 1, "id", "x", "title", "Fights", "component", fights, "settings", new JPanel())));
		SwingUtilities.invokeAndWait(() -> {});
		assertNull(fights.getParent());
		assertTrue(posted.isEmpty());
	}

	/** A setting changed on another thread; the account snapshots it sends leave from the Swing thread. */
	private static void changed(BestGearSetupPlugin plugin, String key) throws Exception
	{
		plugin.onConfigChanged(changed(key));
		SwingUtilities.invokeAndWait(() -> {});
	}

	private static ConfigChanged changed(String key)
	{
		ConfigChanged event = new ConfigChanged();
		event.setGroup(Options.GROUP);
		event.setKey(key);
		return event;
	}

	private static void set(Object target, String name, Object value) throws Exception
	{
		Field field = BestGearSetupPlugin.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}
}
