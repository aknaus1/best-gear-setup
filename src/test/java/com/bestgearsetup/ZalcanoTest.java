package com.bestgearsetup;

import com.bestgearsetup.account.AccountInternals;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.GameDataLoader;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.ShopStock;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Summary;
import com.bestgearsetup.ui.PanelInternals;
import com.bestgearsetup.ui.Sidebar;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.util.AsyncBufferedImage;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ZalcanoTest
{
	private static Game game;
	private static final int CRYSTAL = ItemID.CRYSTAL_PICKAXE;
	private static final int DRAGON = ItemID.DRAGON_PICKAXE;
	private static final int RUNE = ItemID.RUNE_PICKAXE;
	private static final Options DEFAULT = new Options() {};

	@BeforeClass
	public static void load() throws Exception
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
		game = new GameDataLoader(RuneLiteAPI.GSON).loadGameData();
	}

	private Zalcano plan(SearchMode mode, Set<Integer> held, int mining, int attack)
	{
		return new Zalcano(game, Assumptions.capture(DEFAULT, Map.of("mode", mode)), null, Map.of(),
			held, mining, attack, 70, 77);
	}

	@Test
	public void skillingItemsMatchTheCache()
	{
		var data = Names.load("/com/bestgearsetup/skilling.json");
		var actual = new java.util.ArrayList<Integer>();
		for (var tier : data.getAsJsonArray("tools"))
		{
			for (var item : tier.getAsJsonArray())
			{
				var row = item.getAsJsonArray();
				for (int i = 5; i < row.size(); i++) actual.add(row.get(i).getAsInt());
			}
		}
		data.getAsJsonObject("wear").entrySet().forEach(slot ->
			slot.getValue().getAsJsonObject().entrySet().forEach(item -> actual.add(item.getValue().getAsInt())));
		assertEquals(List.of(
			ItemID.CRYSTAL_PICKAXE, ItemID.ZALCANO_PICKAXE, ItemID.TRAILBLAZER_PICKAXE_NO_INFERNAL,
			ItemID.TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL, ItemID.DRAGON_PICKAXE_PRETTY, ItemID.DRAGON_PICKAXE,
			ItemID.INFERNAL_PICKAXE, ItemID.INFERNAL_PICKAXE_EMPTY, ItemID.TRAILBLAZER_PICKAXE,
			ItemID.TRAILBLAZER_PICKAXE_EMPTY, ItemID.TRAILBLAZER_RELOADED_PICKAXE, ItemID.TRAILBLAZER_RELOADED_PICKAXE_EMPTY,
			ItemID._3A_PICKAXE, ItemID.CRYSTAL_PICKAXE_INACTIVE, ItemID.RUNE_PICKAXE,
			ItemID.TRAIL_GILDED_PICKAXE, ItemID.ADAMANT_PICKAXE, ItemID.MITHRIL_PICKAXE,
			ItemID.BLACK_PICKAXE, ItemID.STEEL_PICKAXE, ItemID.IRON_PICKAXE,
			ItemID.BRONZE_PICKAXE, ItemID.VARROCK_ARMOUR_ELITE, ItemID.VARROCK_ARMOUR_HARD,
			ItemID.VARROCK_ARMOUR_MEDIUM, ItemID.VARROCK_ARMOUR_EASY, ItemID.GRACEFUL_TOP,
			ItemID.MOTHERLODE_REWARD_TOP, ItemID.MOTHERLODE_REWARD_TOP_GOLD, ItemID.CELESTIAL_SIGNET_CHARGED,
			ItemID.CELESTIAL_RING_CHARGED, ItemID.CELESTIAL_SIGNET, ItemID.CELESTIAL_RING,
			ItemID.GRACEFUL_HOOD, ItemID.MOTHERLODE_REWARD_HAT, ItemID.MOTHERLODE_REWARD_HAT_GOLD,
			ItemID.GRACEFUL_CAPE, ItemID.GRACEFUL_LEGS, ItemID.MOTHERLODE_REWARD_LEGS,
			ItemID.MOTHERLODE_REWARD_LEGS_GOLD, ItemID.GRACEFUL_GLOVES, ItemID.GRACEFUL_BOOTS,
			ItemID.MOTHERLODE_REWARD_BOOTS, ItemID.MOTHERLODE_REWARD_BOOTS_GOLD), actual);
	}

	@Test
	public void equalSpeedPrefersOwnedGearAndEmptyJewelleryIsLabelled()
	{
		var result = plan(SearchMode.UNLIMITED, Set.of(ItemID.INFERNAL_PICKAXE), 70, 60);
		assertEquals(ItemID.INFERNAL_PICKAXE, result.worn.getWeapon().getId());
		var options = Assumptions.capture(DEFAULT, Map.of("mode", SearchMode.OWNED_ONLY, "fillFood", false));
		var held = Set.of(ItemID.CRYSTAL_PICKAXE_INACTIVE, ItemID.CELESTIAL_RING);
		result = new Zalcano(game, options, null, Map.of(), held, 99, 99, 99, 99);
		assertEquals(ItemID.CRYSTAL_PICKAXE_INACTIVE, result.worn.getWeapon().getId());
		assertTrue(result.estimate.contains("Pickaxe 34"));
		assertTrue(result.worn.get(Slot.RING).getName().contains("empty"));
		assertEquals(1, result.pack.size());
	}

	@Test
	public void onlyAuditedFormsSkipCombat()
	{
		var records = game.getMonsters();
		assertEquals(18, records.stream().filter(Summary::isBoss)
			.filter(m -> Zalcano.applies(m.getId()) || Zalcano.GUIDES.containsKey(m.getId())).count());
		for (int id : Zalcano.GUIDES.keySet())
		{
			assertTrue("orphan guide " + id, records.stream().anyMatch(m -> m.getId() == id));
		}
		assertTrue(Zalcano.applies(NpcID.ZALCANO));
		assertTrue(Zalcano.applies(NpcID.ZALCANO_WEAK));
		assertTrue(Zalcano.GUIDES.get(NpcID.ZALCANO_GOLEM).contains("tephra"));
		assertTrue(Zalcano.GUIDES.get(NpcID.BARBASSAULT_PEN_QUEEN_NEW).contains("omega eggs"));
		for (int id : List.of(12191, 12195, 494, 14009, 14014, 11755, 11758, 1228))
		{
			assertFalse(Zalcano.GUIDES.containsKey(id));
			assertFalse(Zalcano.applies(id));
		}
	}

	@Test
	public void dragonOrnamentsKeepTheirNameAndExactIdEvenWithAPlainCopy()
	{
		for (int id : List.of(ItemID.DRAGON_PICKAXE_PRETTY, ItemID.ZALCANO_PICKAXE,
			ItemID.TRAILBLAZER_PICKAXE_NO_INFERNAL, ItemID.TRAILBLAZER_RELOADED_PICKAXE_NO_INFERNAL))
		{
			String label = id == ItemID.DRAGON_PICKAXE_PRETTY ? "Dragon pickaxe (kit)" : "Dragon pickaxe (or)";
			for (var held : List.of(Set.of(id), Set.of(DRAGON, id)))
			{
				for (var mode : List.of(SearchMode.OWNED_ONLY, SearchMode.INVENTORY_ONLY, SearchMode.BUDGET))
				{
					var worn = plan(mode, held, 95, 60);
					assertEquals(id, worn.worn.getWeapon().getId());
					assertEquals(label, worn.worn.getWeapon().getName());
					var bank = com.bestgearsetup.bank.BankLayouts.cellsFor(
						BestGearSetupPlugin.bankSetup(worn.worn), List.of(), worn.pack);
					assertTrue(bank.containsKey(id));
					assertFalse(bank.containsKey(DRAGON));
					assertTrue(worn.estimate.contains("Pickaxe 34"));
					var carried = plan(mode, held, 95, 59).pack.get(0);
					assertEquals(List.of(id), carried.getIds());
					assertEquals(label, carried.getName());
				}
			}
			var options = Assumptions.capture(DEFAULT, Map.of("mode", SearchMode.UNLIMITED, "tradeableOnly", true));
			var result = new Zalcano(game, options, null, Map.of(), Set.of(id), 99, 99, 70, 77);
			assertEquals(id, result.worn.getWeapon().getId());
			assertEquals(label, result.worn.getWeapon().getName());
			assertTrue(plan(SearchMode.OWNED_ONLY, Set.of(DRAGON), 95, 60).inputs.contains(id));
		}
	}

	@Test
	public void dragonKitsAloneDoNotCountAndOnlyPlainToolsAreSuggestedForPurchase()
	{
		var kits = Set.of(ItemID.DRAGON_PICKAXE_UPGRADE_KIT, ItemID.ZALCANO_PICKAXE_KIT, ItemID.WBR_DRAGON_PICKAXE_BROKEN);
		assertNull(plan(SearchMode.OWNED_ONLY, kits, 95, 60).worn.getWeapon());
		var result = plan(SearchMode.UNLIMITED, kits, 70, 60);
		assertEquals(DRAGON, result.worn.getWeapon().getId());
		assertEquals("Dragon pickaxe (get)", result.worn.getWeapon().getName());
		var options = Assumptions.capture(DEFAULT, Map.of("mode", SearchMode.OWNED_ONLY,
			"excluded", String.valueOf(ItemID.ZALCANO_PICKAXE)));
		var held = Set.of(ItemID.ZALCANO_PICKAXE, DRAGON);
		result = new Zalcano(game, options, null, Map.of(), held, 95, 60, 70, 77);
		assertEquals(DRAGON, result.worn.getWeapon().getId());
		assertEquals("Dragon pickaxe", result.worn.getWeapon().getName());
		var other = ItemID.TRAILBLAZER_PICKAXE_NO_INFERNAL;
		result = new Zalcano(game, options, null, Map.of(), Set.of(other, ItemID.ZALCANO_PICKAXE), 95, 60, 70, 77);
		assertEquals(other, result.worn.getWeapon().getId());
	}

	@Test
	public void ownedToolsAndMiningThresholds()
	{
		var held = Set.of(CRYSTAL, DRAGON, RUNE);
		var mode = SearchMode.OWNED_ONLY;
		assertEquals(DRAGON, plan(mode, held, 70, 70).worn.getWeapon().getId());
		assertEquals(CRYSTAL, plan(mode, held, 71, 70).worn.getWeapon().getId());
		for (int mining : List.of(71, 74, 75, 84, 85, 94, 95, 99))
		{
			var result = plan(mode, held, mining, 70);
			int max = mining >= 95 ? 35 : mining >= 85 ? 34 : mining >= 75 ? 33 : 32;
			assertTrue(result.estimate, result.estimate.contains("Pickaxe " + max));
			assertTrue(result.estimate.contains("15.5"));
		}
		var empty = plan(mode, Set.of(), 99, 99);
		assertNull(empty.worn.getWeapon());
		assertTrue(empty.estimate.contains("No usable pickaxe"));
	}

	@Test
	public void carryBelowAttackRequirementAndLeaveRoomForTephra()
	{
		var held = Set.of(ItemID.VARROCK_ARMOUR_ELITE, ItemID.GRACEFUL_TOP, ItemID.CELESTIAL_RING_CHARGED,
			ItemID.GRACEFUL_HOOD, ItemID.DRAGON_PICKAXE_PRETTY, ItemID.DARK_CRAB);
		var result = plan(SearchMode.INVENTORY_ONLY, held, 95, 59);
		assertNull(result.worn.getWeapon());
		assertEquals(ItemID.VARROCK_ARMOUR_ELITE, result.worn.get(Slot.BODY).getId());
		assertEquals(ItemID.CELESTIAL_RING_CHARGED, result.worn.get(Slot.RING).getId());
		assertEquals(ItemID.GRACEFUL_HOOD, result.worn.get(Slot.HEAD).getId());
		assertEquals(List.of(ItemID.DRAGON_PICKAXE_PRETTY), result.pack.get(0).getIds());
		assertTrue(result.pack.get(1).getIds().contains(ItemID._4DOSESTAMINA));
		assertEquals(List.of(ItemID.DARK_CRAB), result.pack.get(2).getIds());
		assertEquals(6, result.pack.stream().mapToInt(s -> s.getCount()).sum());
		assertTrue(result.estimate.contains("Pickaxe 34"));
	}

	@Test
	public void purchasesRespectBudgetTradeabilityAndShopStock()
	{
		var best = SearchMode.UNLIMITED;
		assertEquals(CRYSTAL, plan(best, Set.of(), 99, 99).worn.getWeapon().getId());
		var tradable = Assumptions.capture(DEFAULT, Map.of("mode", best, "tradeableOnly", true));
		var tool = new Zalcano(game, tradable, null, Map.of(), Set.of(), 99, 99, 0, 0);
		assertEquals(DRAGON, tool.worn.getWeapon().getId());
		assertNull(tool.worn.get(Slot.RING));
		assertTrue(tool.estimate.contains("Log in"));
		assertEquals(CRYSTAL, new Zalcano(game, tradable, null, Map.of(), Set.of(CRYSTAL),
			99, 99, 0, 0).worn.getWeapon().getId());
		var budget = Assumptions.capture(DEFAULT, Map.of("mode", SearchMode.BUDGET, "budget", "10k"));
		Map<Integer, Long> prices = Map.of(DRAGON, 10001L, RUNE, 10000L);
		assertEquals(RUNE, new Zalcano(game, budget, null, prices, Set.of(ItemID.IRON_PICKAXE), 99, 99, 0, 0).worn.getWeapon().getId());
		var shops = ShopStock.of(Map.of(RUNE, 10000L), Map.of());
		assertEquals(RUNE, new Zalcano(game, tradable, shops, prices, Set.of(), 99, 99, 0, 0).worn.getWeapon().getId());
		var exclude = Assumptions.capture(tradable, Map.of("excluded", String.valueOf(DRAGON)));
		assertEquals(RUNE, new Zalcano(game, exclude, null, prices, Set.of(DRAGON), 99, 99, 0, 0).worn.getWeapon().getId());
	}

	@Test
	public void onlyRelevantItemChangesRebuildThePlan()
	{
		var plugin = spy(new BestGearSetupPlugin());
		doNothing().when(plugin).rerun();
		plugin.lastSearched = game.matchNpc(NpcID.ZALCANO, null, 0);
		plugin.searchMode = SearchMode.OWNED_ONLY;
		plugin.ownedItems = new OwnedItems(null, null);
		plugin.searchQuantities = Map.of(RUNE, 1L);
		plugin.searchOwned = Set.of(RUNE);
		plugin.miningInputs = plan(plugin.searchMode, plugin.searchOwned, 99, 99).inputs;
		for (int id : List.of(ItemID.ZALCANO_ORE, ItemID.ZALCANO_REFINED_ORE, ItemID.ZALCANO_IMBUED_ORE,
			ItemID._4DOSESTAMINA, ItemID.COINS))
		{
			AccountInternals.setInventory(plugin.ownedItems, Map.of(RUNE, 1L, id, 1L));
			plugin.ownedItems.rebuild();
			plugin.invalidateIfOwnershipChanged();
		}
		verify(plugin, never()).rerun();
		for (int id : List.of(CRYSTAL, DRAGON, ItemID.ZEAH_GRACEFUL_HOOD_ARCEUUS, ItemID.SHARK))
		{
			AccountInternals.setInventory(plugin.ownedItems, Map.of(RUNE, 1L, id, 1L));
			plugin.ownedItems.rebuild();
			plugin.invalidateIfOwnershipChanged();
		}
		verify(plugin, times(4)).rerun();
	}

	@Test
	public void switchingToAGuideClearsTheSkillingResultAndBank() throws Exception
	{
		var plugin = new BestGearSetupPlugin()
		{
			@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{
				return ConfigItemsForTests.descriptor();
			}

			@Override Map<Integer, Long> snapshotPrices(Game data, ShopStock shops)
			{
				return Map.of();
			}
		};
		plugin.config = Assumptions.capture(DEFAULT, Map.of("mode", SearchMode.UNLIMITED));
		plugin.gameData = game;
		plugin.client = mock(Client.class);
		plugin.itemManager = mock(ItemManager.class);
		plugin.executor = mock(ExecutorService.class);
		when(plugin.itemManager.getImage(anyInt())).thenReturn(mock(AsyncBufferedImage.class));
		when(plugin.client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(plugin.client.getRealSkillLevel(any(Skill.class))).thenReturn(99);
		// An incomplete login snapshot does not persist profile settings in the fixture.
		when(plugin.client.getRealSkillLevel(Skill.SLAYER)).thenReturn(0);
		plugin.ownedItems = new OwnedItems(null, null);
		plugin.clientThread = new ClientThread()
		{
			@Override public void invokeLater(Runnable runnable) { runnable.run(); }
		};
		SwingUtilities.invokeAndWait(() -> plugin.panel = new Sidebar(plugin, plugin.config, plugin.itemManager, null, null));
		for (int id : List.of(NpcID.ZALCANO, NpcID.ZALCANO_WEAK, NpcID.ZALCANO_GOLEM))
		{
			SwingUtilities.invokeAndWait(() -> plugin.findBestSetup(game.matchNpc(id, null, 0)));
			SwingUtilities.invokeAndWait(() ->
			{
				var status = PanelInternals.statusLabel(plugin.panel).getText();
				assertTrue(status, status.contains("tephra"));
				boolean guide = id == NpcID.ZALCANO_GOLEM;
				assertEquals(guide, PanelInternals.resultsPanel(plugin.panel).getComponentCount() == 0);
				assertEquals(guide, plugin.getBankHighlightIds().isEmpty());
				if (!guide)
				{
					assertTrue(plugin.getBankHighlightIds().contains(CRYSTAL));
					assertTrue(plugin.getBankHighlightIds().contains(ItemID.SHARK));
					assertTrue(plugin.getBankHighlightIds().contains(ItemID._4DOSESTAMINA));
					assertTrue(PanelInternals.resultsPanel(plugin.panel).getPreferredSize().height > 100);
				}
			});
		}
		verifyNoInteractions(plugin.executor);
	}
}
