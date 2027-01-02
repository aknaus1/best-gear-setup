package com.bestgearsetup.bank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;
import com.bestgearsetup.account.BoostAccess;
import com.bestgearsetup.account.PotionStorageReader;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Potion;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Spell;
import com.bestgearsetup.supplies.Supplies;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BooleanSupplier;
import net.runelite.api.Client;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.ScriptEvent;
import net.runelite.api.ScriptID;
import net.runelite.api.events.ClientTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.ScriptCallbackEvent;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.WidgetClosed;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.vars.InputType;
import net.runelite.api.widgets.JavaScriptCallback;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.stubbing.Answer;

public class BankViewTest
{
	/** Main code gets the client's Gson in startUp; tests use the same instance. */
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	@Test
	public void nativeBankButtonAppearsOnlyWithSelectionAndTogglesLayout() throws Exception
	{
		Fixture bank = new Fixture();
		BankButton button = new BankButton(bank.client, bank.thread, bank.view);
		button.start();
		assertTrue(bank.universe.children.isEmpty());
		assertEquals("", bank.search);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		button.onClientTick(new ClientTick());
		WidgetState background = bank.universe.children.get(0);
		WidgetState icon = bank.universe.children.get(1);
		assertEquals(408, background.value("OriginalX"));
		assertEquals(5, background.value("OriginalY"));
		assertEquals(25, background.value("OriginalWidth"));
		assertEquals(25, background.value("OriginalHeight"));
		assertEquals(411, icon.value("OriginalX"));
		assertEquals(8, icon.value("OriginalY"));
		assertEquals(19, icon.value("OriginalWidth"));
		assertEquals("Gear layout", background.values.get("Action0"));
		assertFalse(background.values.containsKey("Action1"));
		bank.click(background, 1);
		assertEquals("", bank.search);
		assertEquals(InputType.NONE.getType(), bank.mode);
		assertTrue(bank.view.isActive());
		assertEquals(72, bank.items[0].value("OriginalY"));
		assertEquals(Integer.MAX_VALUE, bank.items[0].value("DragDeadTime"));
		assertEquals("Show all items", background.values.get("Action0"));
		assertEquals(SpriteID.Miscgraphics3.UNKNOWN_BUTTON_SQUARE_SMALL_SELECTED, background.value("SpriteId"));
		bank.click(background, 1);
		assertEquals("", bank.search);
		assertFalse(bank.items[2].widget.isSelfHidden());
		assertEquals(5, bank.items[0].value("DragDeadTime"));
		bank.click(background, 1);
		bank.view.setSelection(null);
		bank.view.refreshSelection();
		button.onClientTick(new ClientTick());
		assertTrue(background.widget.isSelfHidden());
		assertTrue(bank.universe.children.get(1).widget.isSelfHidden());
		assertFalse(background.values.containsKey("Action0"));
		bank.click(background, 1);
		assertEquals("", bank.search);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		button.onClientTick(new ClientTick());
		assertEquals(2, bank.universe.children.size());
		assertFalse(background.widget.isSelfHidden());
		assertEquals("Gear layout", background.values.get("Action0"));
	}

	@Test
	public void nativeBankButtonSitsRightOfQuestHelpersButtonWhileItIsShown() throws Exception
	{
		Fixture bank = new Fixture();
		Widget questHelper = bank.universe.widget.createChild(-1, WidgetType.GRAPHIC);
		questHelper.setName("quest-helper");
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		BankButton button = new BankButton(bank.client, bank.thread, bank.view);
		button.start();
		WidgetState background = bank.universe.children.get(1);
		WidgetState icon = bank.universe.children.get(2);
		assertEquals(434, background.value("OriginalX"));
		assertEquals(437, icon.value("OriginalX"));
		questHelper.setHidden(true);
		button.onClientTick(new ClientTick());
		assertEquals(408, background.value("OriginalX"));
		assertEquals(411, icon.value("OriginalX"));
		assertEquals(3, bank.universe.children.size());
	}

	@Test
	public void nativeBankButtonDoesNotDuplicateOnRebuildAndReleasesWidgetsOnStop() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		BankButton button = new BankButton(bank.client, bank.thread, bank.view);
		button.start();
		button.onClientTick(new ClientTick());
		button.onClientTick(new ClientTick());
		assertEquals(2, bank.universe.children.size());
		WidgetState background = bank.universe.children.get(0);
		JavaScriptCallback oldClick = (JavaScriptCallback) ((Object[]) background.values.get("OnOpListener"))[0];
		button.onWidgetClosed(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
		assertTrue(background.widget.isSelfHidden());
		bank.universe = new WidgetState(-1, 0, -1);
		button.onClientTick(new ClientTick());
		assertEquals(2, bank.universe.children.size());
		button.stop();
		assertTrue(bank.universe.children.get(0).widget.isSelfHidden());
		assertTrue(bank.universe.children.get(1).widget.isSelfHidden());
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		oldClick.run(scriptEvent(1));
		assertEquals("", bank.search);
	}

	@Test
	public void wideScrollWidgetDoesNotPushFilteredItemsOutsideTheBankViewport() throws Exception
	{
		Fixture bank = new Fixture();
		bank.container.values.put("Width", 1000);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926, 12924)));
		assertTrue(bank.view.show());
		assertEquals(51, bank.items[0].value("OriginalX"));
		assertEquals(51, bank.items[1].value("OriginalX"));
		assertEquals(288, bank.items[1].value("OriginalY"));
	}

	@Test
	public void cellsOwnItemClaimsItAheadOfAnAlternativeEarlierInTheBank() throws Exception
	{
		Fixture bank = new Fixture();
		// 12926 sits first in the bank but is only an alternative (like a combination rune) for 12924.
		bank.view.setSelection(setup(Slot.WEAPON, item(12924, 12926)));
		assertTrue(bank.view.show());
		assertEquals(72, bank.items[1].value("OriginalY"));
		assertEquals(288, bank.items[0].value("OriginalY"));
		assertFalse(bank.items[0].widget.isSelfHidden());
	}

	@Test
	public void extraGearRunesAndBoostsEachStartTheirOwnRowBelowTheLayout() throws Exception
	{
		Fixture bank = new Fixture(ItemID.AIRRUNE, ItemID.MISTRUNE, ItemID.MINDRUNE, ItemID._4DOSE2ATTACK,
			ItemID._4DOSE2COMBAT);
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, item(12926, 12924));
		Spell spell = new Spell();
		spell.setName("wind strike");
		loadout.setSpell(spell);
		Potion attack = new Potion();
		attack.setId(ItemID._4DOSE2ATTACK);
		bank.view.setSelection(new Setup(Combat.MAGIC, loadout, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null), Collections.singletonList(attack));
		assertTrue(bank.view.show());
		// Own cells: the weapon; air and mind runes in the pouch row under the equipment. The
		// (missing) pouch takes the first slot and the super attack is a pre-pot.
		assertEquals(72, bank.items[0].value("OriginalY"));
		assertEquals(180, bank.items[4].value("OriginalY"));
		assertEquals(51, bank.items[4].value("OriginalX"));
		assertEquals(180, bank.items[6].value("OriginalY"));
		assertEquals(99, bank.items[6].value("OriginalX"));
		assertEquals(216, bank.items[7].value("OriginalY"));
		assertEquals(51, bank.items[7].value("OriginalX"));
		// The extra super combat comes before the gear variant and the mist rune.
		assertEquals(324, bank.items[1].value("OriginalY"));
		assertEquals(360, bank.items[5].value("OriginalY"));
		assertEquals(51, bank.items[5].value("OriginalX"));
		assertEquals(288, bank.items[8].value("OriginalY"));
		assertEquals(51, bank.items[8].value("OriginalX"));
		assertEquals(396, bank.container.value("ScrollHeight"));
	}

	@Test
	public void runePouchAndRunePlaceholderKeepTheirCellsAheadOfCombinationRunes() throws Exception
	{
		// The air runes are in a rune pouch: the bank only has their placeholder, and a mist rune.
		Fixture bank = new Fixture(ItemID.AIRRUNE, ItemID.MISTRUNE, ItemID.MINDRUNE, ItemID.BH_RUNE_POUCH);
		bank.items[4].values.put("ItemQuantity", 0);
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, item(12926));
		Spell spell = new Spell();
		spell.setName("wind strike");
		loadout.setSpell(spell);
		bank.view.setSelection(new Setup(Combat.MAGIC, loadout, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null), Collections.emptyList());
		assertTrue(bank.view.show());
		// The placeholder counts as owning air runes, so it keeps the air cell and the mist rune is an extra.
		assertFalse(bank.items[4].widget.isSelfHidden());
		assertEquals(180, bank.items[4].value("OriginalY"));
		assertEquals(51, bank.items[4].value("OriginalX"));
		assertEquals(288, bank.items[5].value("OriginalY"));
		// The rune pouch takes the first inventory slot.
		assertFalse(bank.items[7].widget.isSelfHidden());
		assertEquals(0, bank.items[7].value("OriginalY"));
		assertEquals(243, bank.items[7].value("OriginalX"));
		// Gear placeholders still give way to real items.
		assertTrue(bank.items[3].widget.isSelfHidden());
	}

	@Test
	public void extraPotionsAreGroupedByTypeWithEachTypeOnItsOwnRow() throws Exception
	{
		// Bank order mixes the types; there is no 4-dose super attack.
		Fixture bank = new Fixture(ItemID._3DOSE2ATTACK, ItemID._4DOSE2COMBAT, ItemID._2DOSE2ATTACK,
			ItemID._2DOSE2COMBAT);
		Potion attack = new Potion();
		attack.setId(ItemID._4DOSE2ATTACK);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926, 12924)), Collections.singletonList(attack));
		assertTrue(bank.view.show());
		// The highest dose of the potion itself fills its cell ahead of the stand-in super combat.
		assertEquals(216, bank.items[4].value("OriginalY"));
		assertEquals(51, bank.items[4].value("OriginalX"));
		// The remaining super attack and both super combats have separate rows above the extra gear.
		assertEquals(360, bank.items[1].value("OriginalY"));
		assertEquals(288, bank.items[6].value("OriginalY"));
		assertEquals(51, bank.items[6].value("OriginalX"));
		assertEquals(324, bank.items[5].value("OriginalY"));
		assertEquals(51, bank.items[5].value("OriginalX"));
		assertEquals(324, bank.items[7].value("OriginalY"));
		assertEquals(99, bank.items[7].value("OriginalX"));
	}

	@Test
	public void filterIncludesVariantsAmmoAndPlaceholdersButSkipsUnrelatedItems() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926, 12924)));
		assertTrue(bank.view.show());
		assertTrue(bank.heading.widget.isSelfHidden());
		assertEquals(72, bank.items[0].value("OriginalY"));
		assertEquals(288, bank.items[1].value("OriginalY"));
		assertEquals(324, bank.container.value("ScrollHeight"));
		assertFalse(bank.items[0].widget.isSelfHidden());
		assertFalse(bank.items[1].widget.isSelfHidden());
		assertTrue(bank.items[2].widget.isSelfHidden());
		// The weapon's placeholder passes the filter, but a real item already holds its cell.
		assertTrue(bank.items[3].widget.isSelfHidden());
		assertEquals(1, bank.filter(12926));
		assertEquals(0, bank.filter(-1));
		assertEquals(1, bank.filter(4153));
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, item(12926, 12924));
		loadout.setLoadedAmmo(item(11230, 11231));
		bank.view.setSelection(new Setup(Combat.RANGED, loadout, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null));
		bank.view.refreshSelection();
		assertEquals(0, bank.filter(11231));
		assertEquals(1, bank.filter(12926));
	}

	@Test
	public void withdrawnItemLeavesItsPlaceholderInTheCell() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		assertTrue(bank.view.show());
		assertEquals(72, bank.items[0].value("OriginalY"));
		assertTrue(bank.items[3].widget.isSelfHidden());
		// Withdrawing the weapon leaves only its placeholder, which takes the empty weapon cell.
		bank.items[0].values.put("ItemId", -1);
		bank.rebuild();
		assertTrue(bank.items[0].widget.isSelfHidden());
		assertFalse(bank.items[3].widget.isSelfHidden());
		assertEquals(72, bank.items[3].value("OriginalY"));
		assertEquals(51, bank.items[3].value("OriginalX"));
	}

	@Test
	public void layoutPreservesWithdrawalIdentitySeparatesVariantsAndRestoresDragging() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926, 12924)));
		assertTrue(bank.view.show());
		assertEquals(51, bank.items[0].value("OriginalX"));
		assertEquals(72, bank.items[0].value("OriginalY"));
		assertEquals(288, bank.items[1].value("OriginalY"));
		assertEquals(0, bank.items[0].value("Index"));
		assertEquals(12926, bank.items[0].value("ItemId"));
		assertEquals(Integer.MAX_VALUE, bank.items[0].value("DragDeadZone"));
		assertEquals(Integer.MAX_VALUE, bank.items[0].value("DragDeadTime"));
		assertEquals(324, bank.container.value("ScrollHeight"));
		bank.view.clear();
		for (WidgetState item : bank.items)
		{
			assertFalse(item.widget.isSelfHidden());
			assertEquals(5, item.value("DragDeadZone"));
			assertEquals(5, item.value("DragDeadTime"));
			assertEquals(0, item.value("OriginalY"));
		}
		assertEquals(InputType.NONE.getType(), bank.mode);
		assertEquals("", bank.search);
	}

	@Test
	public void anotherSearchTakesOverAndClearDoesNotEraseIt() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.view.show();
		bank.view.onScriptPreFired(new ScriptPreFired(ScriptID.BANKMAIN_SEARCH_TOGGLE));
		assertFalse(bank.view.isActive());
		bank.mode = InputType.SEARCH.getType();
		bank.search = "rune";
		bank.rebuild();
		assertEquals(-1, bank.filter(12926));
		assertEquals(5, bank.items[0].value("DragDeadZone"));
		bank.view.clear();
		assertEquals("rune", bank.search);
		assertEquals(InputType.SEARCH.getType(), bank.mode);
	}

	@Test
	public void gearTabUsesNativeTabCallbacksWithoutOpeningSearchAndReleasesOnOtherTabs() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.mode = InputType.SEARCH.getType();
		bank.search = "rune";
		assertTrue(bank.view.show());
		assertEquals(InputType.NONE.getType(), bank.mode);
		assertEquals("", bank.search);
		assertEquals(1, bank.callback("getSearchingTagTab"));
		assertEquals(1, bank.callback("bankBuildTab"));
		assertEquals(1, bank.filter(12926));
		assertEquals(0, bank.filter(100));
		// A server inventory rebuild must keep the view active without a message-layer marker.
		bank.rebuild();
		assertTrue(bank.view.isActive());
		assertEquals(72, bank.items[0].value("OriginalY"));
		MenuEntry viewTagTab = mock(MenuEntry.class);
		when(viewTagTab.getOption()).thenReturn("View tag tab");
		bank.view.onMenuOptionClicked(new MenuOptionClicked(viewTagTab));
		assertFalse(bank.view.isActive());
		assertEquals(5, bank.items[0].value("DragDeadTime"));
		assertEquals(0, bank.callback("bankBuildTab"));
		assertEquals(0, bank.callback("getSearchingTagTab"));
		bank.rebuild();
		assertFalse(bank.items[2].widget.isSelfHidden());
	}

	@Test
	public void showReleasesOtherPluginTabsButNotThePotionStore() throws Exception
	{
		Fixture store = new Fixture();
		store.view.setSelection(setup(Slot.WEAPON, item(12926)));
		store.tab = 15;
		store.container.values.put("Hidden", true);
		assertTrue(store.view.isPotionStoreOpen());
		assertFalse(store.view.show());
		assertFalse(store.view.isActive());
		assertEquals(15, store.tab);
		assertTrue(store.posted.isEmpty());

		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.tab = 3;
		assertTrue(bank.view.show());
		assertTrue(bank.view.isActive());
		assertEquals(0, bank.tab);
		// Bank Tags and Quest Helper close their own tabs on a search toggle.
		assertEquals(1, bank.posted.size());
		assertEquals(ScriptID.BANKMAIN_SEARCH_TOGGLE, ((ScriptPreFired) bank.posted.get(0)).getScriptId());
		assertEquals(InputType.NONE.getType(), bank.mode);
		assertEquals(1, bank.filter(12926));
		assertEquals(0, bank.filter(100));

		Fixture hidden = new Fixture();
		hidden.view.setSelection(setup(Slot.WEAPON, item(12926)));
		hidden.container.values.put("Hidden", true);
		assertFalse(hidden.view.show());
		assertTrue(hidden.posted.isEmpty());
	}

	@Test
	public void clearingSelectionAndClosingBankReleaseOnlyOurSearch() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.view.show();
		bank.view.setSelection(null);
		bank.view.refreshSelection();
		assertEquals("", bank.search);
		assertFalse(bank.items[2].widget.isSelfHidden());
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.view.show();
		bank.view.onWidgetClosed(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
		assertEquals(InputType.NONE.getType(), bank.mode);
		assertEquals("", bank.search);
		assertEquals(5, bank.items[0].value("DragDeadTime"));
		assertEquals(-1, bank.filter(12926));
	}

	@Test
	public void layoutShowingAsTheBankClosesOpensAgainWithIt() throws Exception
	{
		Fixture bank = new Fixture();
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.view.show();
		bank.view.onWidgetClosed(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
		assertFalse(bank.view.isActive());
		bank.view.onWidgetLoaded(loaded());
		assertTrue(bank.view.isActive());
		bank.view.clear();
		bank.view.onWidgetClosed(new WidgetClosed(InterfaceID.BANKMAIN, 0, true));
		bank.view.onWidgetLoaded(loaded());
		assertFalse(bank.view.isActive());
	}

	private static WidgetLoaded loaded()
	{
		WidgetLoaded event = new WidgetLoaded();
		event.setGroupId(InterfaceID.BANKMAIN);
		return event;
	}

	@Test
	public void closedBankOrEmptySelectionDoesNotStartASearch() throws Exception
	{
		Fixture bank = new Fixture();
		assertFalse(bank.view.show());
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)));
		bank.open = false;
		assertFalse(bank.view.show());
		assertEquals("", bank.search);
		assertEquals(InputType.NONE.getType(), bank.mode);
	}

	@Test
	public void tripSuppliesFillTheInventoryInOrderAndFoodAlternativesShareItsCell()
	{
		Potion ranging = new Potion();
		ranging.setId(2444);
		ranging.setName("ranging potion");
		List<Supplies.Supply> supplies = Arrays.asList(
			new Supplies.Supply("Ranging Potion", Collections.singletonList(2444), 2),
			new Supplies.Supply("Prayer potion", Collections.singletonList(2434), 3),
			new Supplies.Supply("Manta ray", Arrays.asList(391, 385), 20));
		Map<Integer, Integer> cells = BankLayouts.cellsFor(setup(Slot.WEAPON, item(12926)),
			Collections.singletonList(ranging), supplies);
		// Two ranging bottles take slots 0 and 1, three restores slots 2 to 4, food slot 5 onwards; each kind's
		// first slot is its cell.
		assertEquals(4, (int) cells.get(2444));
		assertEquals(6, (int) cells.get(2434));
		assertEquals(13, (int) cells.get(391));
		assertEquals("A spare food fills the main food's cell when it's missing", 13, (int) cells.get(385));
	}

	@Test
	public void spareFoodsShareTheFoodBlock() throws Exception
	{
		Fixture bank = new Fixture(391, ItemID.SHARK, 11936, 7946);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926, 12924)), Collections.emptyList(), BankView::itemIds,
			Collections.singletonList(new Supplies.Supply("Manta ray",
				Arrays.asList(391, ItemID.SHARK, 11936, 7946), 20)));
		assertTrue(bank.view.show());
		// The manta rays take the first inventory slot.
		assertEquals(243, bank.items[4].value("OriginalX"));
		assertEquals(0, bank.items[4].value("OriginalY"));
		// The three other foods share a row on the right, above the extra gear.
		assertEquals(324, bank.items[1].value("OriginalY"));
		for (int i = 0; i < 3; i++)
		{
			assertEquals(288, bank.items[5 + i].value("OriginalY"));
			assertEquals(243 + 48 * i, bank.items[5 + i].value("OriginalX"));
		}
	}

	@Test
	public void packedKarambwansAlsoWithdrawFromTheFoodRowBelowTheInventory() throws Exception
	{
		int cooked = ItemID.TBWT_COOKED_KARAMBWAN;
		Fixture bank = new Fixture(ItemID.SHARK, ItemID.MANTARAY, cooked,
			ItemID._4DOSEPOTIONOFSARADOMIN, ItemID._3DOSEPOTIONOFSARADOMIN);
		bank.items[6].widget.setItemQuantity(14);
		bank.items[6].widget.setAction(0, "Withdraw-1");
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds, List.of(
			new Supplies.Supply("Manta ray", List.of(ItemID.MANTARAY, ItemID.SHARK), 2),
			new Supplies.Supply("Cooked karambwan", List.of(cooked), 2),
			new Supplies.Supply("Saradomin brew", BoostAccess.doseIds(ItemID._4DOSEPOTIONOFSARADOMIN), 1)));
		assertTrue(bank.view.show());
		assertCell(bank, 5, 4);
		assertCell(bank, 6, 6);
		assertCell(bank, 7, 12);
		assertEquals(ItemID.MANTARAY, bank.spares[1].widget.getItemId());
		assertEquals(cooked, bank.spares[2].widget.getItemId());
		assertEquals(0, bank.spares[2].widget.getOriginalY());
		// Shark and karambwan share a row, with the spare brew dose below them.
		assertCell(bank, 4, 68);
		assertCell(bank, 8, 76);
		Widget spare = bank.spares[0].widget;
		assertEquals(cooked, spare.getItemId());
		assertEquals(14, spare.getItemQuantity());
		assertEquals(291, spare.getOriginalX());
		assertEquals(288, spare.getOriginalY());
		assertEquals("Withdraw-1", spare.getActions()[0]);
		MenuEntry withdraw = mock(MenuEntry.class);
		when(withdraw.getOption()).thenReturn("Withdraw-1");
		when(withdraw.getType()).thenReturn(MenuAction.CC_OP);
		when(withdraw.getIdentifier()).thenReturn(1);
		when(withdraw.getParam0()).thenReturn(bank.spares[0].value("Index"));
		when(withdraw.getParam1()).thenReturn(InterfaceID.Bankmain.ITEMS);
		bank.view.onMenuOptionClicked(new MenuOptionClicked(withdraw));
		verify(withdraw).setParam0(6);
		// Emptying the real stack removes both copies. The manta ray can reuse the first spare slot.
		bank.items[6].widget.setItemQuantity(0);
		bank.rebuild();
		assertEquals(ItemID.MANTARAY, spare.getItemId());
		assertTrue(bank.spares[1].widget.isSelfHidden());
		assertTrue(bank.spares[2].widget.isSelfHidden());
	}

	@Test
	public void karambwanFoodRowUsesTheLastSpareSlotButNeverATabHeading() throws Exception
	{
		int cooked = ItemID.TBWT_COOKED_KARAMBWAN;
		Fixture bank = new Fixture(ItemID.SHARK, cooked);
		Widget[] children = bank.container.widget.getChildren();
		// Move the heading up to leave just one spare slot.
		children[bank.items.length + 1] = bank.heading.widget;
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds, List.of(
			new Supplies.Supply("Shark", List.of(ItemID.SHARK), 3),
			new Supplies.Supply("Cooked karambwan", List.of(cooked), 2)));
		assertTrue(bank.view.show());
		assertCell(bank, 5, 7);
		assertEquals(cooked, bank.spares[0].widget.getItemId());
		assertEquals(288, bank.spares[0].widget.getOriginalY());
		assertEquals(9 * 36, bank.container.widget.getScrollHeight());
		assertTrue(bank.spares[2].widget.isSelfHidden());
		// No spare slots. The real stack stays in the inventory with no empty food row.
		children[bank.items.length] = bank.heading.widget;
		bank.rebuild();
		assertCell(bank, 5, 7);
		assertEquals(-1, bank.heading.widget.getItemId());
		assertEquals(7 * 36, bank.container.widget.getScrollHeight());
	}

	@Test
	public void spareBrewDosesStartBelowFoodAndKarambwansEvenWithoutAFourDoseBottle() throws Exception
	{
		Fixture bank = new Fixture(ItemID.SHARK, ItemID.MANTARAY, ItemID.TBWT_COOKED_KARAMBWAN,
			ItemID._2DOSEPOTIONOFSARADOMIN, ItemID._3DOSEPOTIONOFSARADOMIN, ItemID._1DOSEPOTIONOFSARADOMIN);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds, List.of(
			new Supplies.Supply("Manta ray", List.of(ItemID.MANTARAY, ItemID.SHARK, ItemID.TBWT_COOKED_KARAMBWAN), 27),
			new Supplies.Supply("Saradomin brew", BoostAccess.doseIds(ItemID._4DOSEPOTIONOFSARADOMIN), 1)));
		assertTrue(bank.view.show());
		assertCell(bank, 5, 4);
		assertCell(bank, 8, 55);
		assertCell(bank, 4, 68);
		assertCell(bank, 6, 69);
		assertCell(bank, 7, 76);
		assertCell(bank, 9, 77);
		assertEquals("An unpacked karambwan already has a food cell and needs no copy",
			ItemID.MANTARAY, bank.spares[0].widget.getItemId());
	}

	@Test
	public void alternativesStackIndependentlyInTwoBlocksUnderTheLayout() throws Exception
	{
		// Items 4 to 6 are the trip's own; the rest are other doses, potions and foods the bank also holds.
		Fixture bank = new Fixture(ItemID._4DOSE2ATTACK, ItemID._4DOSEPRAYERRESTORE, ItemID.SHARK,
			ItemID._3DOSE2ATTACK, ItemID._2DOSE2COMBAT, ItemID._3DOSEPRAYERRESTORE, ItemID._4DOSE2RESTORE,
			ItemID._3DOSE2RESTORE, ItemID._4DOSE2ANTIPOISON, ItemID._3DOSE2ANTIPOISON, ItemID.ANTIVENOM_4, 391, 7946);
		Potion attack = new Potion();
		attack.setId(ItemID._4DOSE2ATTACK);
		List<Integer> restores = new ArrayList<>(BoostAccess.doseIds(ItemID._4DOSEPRAYERRESTORE));
		restores.addAll(BoostAccess.doseIds(ItemID._4DOSE2RESTORE));
		List<Integer> cures = new ArrayList<>(BoostAccess.doseIds(ItemID._4DOSE2ANTIPOISON));
		cures.addAll(BoostAccess.doseIds(ItemID.ANTIVENOM_4));
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), Collections.singletonList(attack), BankView::itemIds,
			Arrays.asList(new Supplies.Supply("Prayer potion", restores, 1), new Supplies.Supply("Superantipoison", cures, 1),
				new Supplies.Supply("Shark", Arrays.asList(ItemID.SHARK, 391, 7946), 2)));
		assertTrue(bank.view.show());
		// Boosts on the left, each potion on its own row, and prayer restores on the right.
		assertCell(bank, 7, 64);
		assertCell(bank, 8, 72);
		assertTrue(bank.items[9].widget.isSelfHidden());
		assertCell(bank, 10, 69);
		assertTrue(bank.items[11].widget.isSelfHidden());
		// Cures follow the boosts and other foods follow the restores.
		assertCell(bank, 13, 80);
		assertCell(bank, 14, 88);
		assertCell(bank, 15, 76);
		assertCell(bank, 16, 77);
		assertEquals(432, bank.container.value("ScrollHeight"));
	}

	@Test
	public void anExtensionsInventoryTakesItsSlotsAndRepeatsWhatIsCarriedTwice() throws Exception
	{
		Fixture bank = new Fixture(4151, ItemID.SHARK, 391);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds, Arrays.asList(
			Arrays.asList(5, ItemID.SHARK, 391), List.of(), Arrays.asList(9, 1), Arrays.asList(5, ItemID.SHARK, 391),
			Arrays.asList(0, 4151)), List.of());
		assertTrue(bank.view.show());
		// The shark in slot 0 and again, as a spare slot's copy, in slot 3; the whip in slot 4; the other food below.
		assertCell(bank, 5, 4);
		assertCell(bank, 4, 12);
		assertCell(bank, 6, 68);
		Widget copy = bank.spares[0].widget;
		assertEquals(ItemID.SHARK, copy.getItemId());
		assertEquals(51 + 7 * 48, copy.getOriginalX());
		assertEquals(0, copy.getOriginalY());
	}

	private static void assertCell(Fixture bank, int item, int cell)
	{
		assertEquals("item " + item + " column", 51 + cell % 8 * 48, bank.items[item].value("OriginalX"));
		assertEquals("item " + item + " row", cell / 8 * 36, bank.items[item].value("OriginalY"));
	}

	@Test
	public void preparationDoesNotDisplaceInventoryAndScrollsWithMissingItems() throws Exception
	{
		Fixture bank = new Fixture(ItemID.BH_RUNE_POUCH, ItemID.FIRERUNE, ItemID._4DOSE2ATTACK, ItemID.SHARK);
		when(bank.container.widget.getCanvasLocation()).thenReturn(new net.runelite.api.Point(10, 20));
		List<List<Integer>> inventory = new ArrayList<>(Collections.nCopies(28, List.of()));
		inventory.set(0, List.of(1, ItemID.BH_RUNE_POUCH));
		inventory.set(1, List.of(2, ItemID._4DOSE2ATTACK));
		inventory.set(27, List.of(5, ItemID.SHARK));
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds, inventory,
			List.of(List.of(1, ItemID.FIRERUNE), List.of(1, ItemID.COSMICRUNE), List.of(2, ItemID._4DOSE2ATTACK)));
		assertTrue(bank.view.show());
		assertCell(bank, 4, 4);
		assertCell(bank, 6, 5);
		assertCell(bank, 7, 55);
		assertEquals(51, bank.items[5].value("OriginalX"));
		assertEquals(180, bank.items[5].value("OriginalY"));
		assertEquals(ItemID._4DOSE2ATTACK, bank.spares[0].widget.getItemId());
		assertEquals(216, bank.spares[0].widget.getOriginalY());
		assertEquals(252, bank.container.value("ScrollHeight"));
		bank.container.widget.setScrollY(120);
		assertEquals(Map.of(new java.awt.Rectangle(109, 80, 36, 32), ItemID.COSMICRUNE), bank.view.missingCells());
		bank.view.clear();
		assertTrue(bank.view.missingCells().isEmpty());
	}

	@Test
	public void aFourthPrePotWrapsAboveAlternativesOnTheNativeBankGrid() throws Exception
	{
		Fixture bank = new Fixture(ItemID._4DOSE2ATTACK, ItemID._4DOSE2STRENGTH,
			ItemID._4DOSERANGERSPOTION, ItemID._4DOSE1MAGIC, ItemID._3DOSE1MAGIC);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds, List.of(),
			List.of(List.of(2, ItemID._4DOSE2ATTACK), List.of(2, ItemID._4DOSE2STRENGTH),
				List.of(2, ItemID._4DOSERANGERSPOTION), List.of(2, ItemID._4DOSE1MAGIC, ItemID._3DOSE1MAGIC)));
		assertTrue(bank.view.show());
		assertCell(bank, 4, 48);
		assertCell(bank, 5, 49);
		assertCell(bank, 6, 50);
		assertCell(bank, 7, 56);
		assertCell(bank, 8, 64);
		assertEquals(9 * 36, bank.container.value("ScrollHeight"));
	}

	@Test
	public void repeatedFoodFillsSpareSlotsWhoseClicksWithdrawFromTheRealStack() throws Exception
	{
		Fixture bank = new Fixture(ItemID.SHARK);
		bank.items[4].widget.setName("Shark");
		bank.items[4].widget.setAction(0, "Withdraw-1");
		bank.items[4].widget.setAction(1, "Examine");
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), Collections.emptyList(), BankView::itemIds,
			Collections.singletonList(new Supplies.Supply("Shark", Collections.singletonList(ItemID.SHARK), 3)));
		assertTrue(bank.view.show());
		// The real stack takes the first inventory slot; two spare bank slots repeat it in the next two, fainter.
		assertEquals(243, bank.items[4].value("OriginalX"));
		assertEquals(0, bank.items[4].value("OriginalY"));
		for (int i = 0; i < 2; i++)
		{
			Widget copy = bank.spares[i].widget;
			assertFalse(copy.isSelfHidden());
			assertEquals(ItemID.SHARK, copy.getItemId());
			assertEquals(291 + 48 * i, copy.getOriginalX());
			assertEquals(0, copy.getOriginalY());
			assertTrue(copy.getOpacity() > 0);
			assertEquals(Arrays.asList("Withdraw-1", "Examine"), Arrays.asList(copy.getActions()));
		}
		assertTrue(bank.spares[2].widget.isSelfHidden());
		// No widgets are created; the game builds a copy's menu and its click goes to the real stack's slot.
		assertEquals(bank.items.length + Fixture.SPARE_SLOTS + 1, bank.container.widget.getChildren().length);
		MenuEntry withdraw = mock(MenuEntry.class);
		when(withdraw.getOption()).thenReturn("Withdraw-1");
		when(withdraw.getType()).thenReturn(MenuAction.CC_OP);
		when(withdraw.getIdentifier()).thenReturn(1);
		when(withdraw.getParam0()).thenReturn(bank.spares[1].value("Index"));
		when(withdraw.getParam1()).thenReturn(InterfaceID.Bankmain.ITEMS);
		bank.view.onMenuOptionClicked(new MenuOptionClicked(withdraw));
		verify(withdraw).setParam0(4);
		// Clearing the view empties the copies, and a later click on that slot is left alone.
		bank.view.clear();
		assertTrue(bank.spares[0].widget.isSelfHidden());
		assertEquals(-1, bank.spares[0].widget.getItemId());
		assertEquals(0, bank.spares[0].widget.getActions().length);
		MenuEntry later = mock(MenuEntry.class);
		when(later.getOption()).thenReturn("Withdraw-1");
		when(later.getType()).thenReturn(MenuAction.CC_OP);
		when(later.getIdentifier()).thenReturn(1);
		when(later.getParam0()).thenReturn(bank.spares[1].value("Index"));
		when(later.getParam1()).thenReturn(InterfaceID.Bankmain.ITEMS);
		bank.view.onMenuOptionClicked(new MenuOptionClicked(later));
		verify(later, never()).setParam0(anyInt());
	}

	@Test
	public void storedBottlesAndTheirRepeatsUseNativeWithdrawalOpsAndTheStoreChild() throws Exception
	{
		Fixture bank = new Fixture();
		int prayer = ItemID._4DOSEPRAYERRESTORE;
		bank.storedSupply(prayer, 2, 17, 35);
		when(bank.client.getVarbitValue(VarbitID.BANK_QUANTITY_TYPE)).thenReturn(3);
		when(bank.client.getVarbitValue(VarbitID.BANK_REQUESTEDQUANTITY)).thenReturn(13);
		assertTrue(bank.view.show());
		for (int i = 0; i < 2; i++)
		{
			Widget bottle = bank.spares[i].widget;
			assertEquals(243 + 48 * i, bottle.getOriginalX());
			assertEquals(prayer, bottle.getItemId());
			assertEquals(17, bottle.getItemQuantity());
			assertFalse(bottle.isSelfHidden());
			// The game interprets the one-based op, regardless of its label.
			String[] labels = {"13", "1", "5", "10", "13", "X", "All", "All-but-1"};
			for (int op = 1; op <= labels.length; op++)
			{
				assertEquals("Withdraw-" + labels[op - 1], bottle.getActions()[op - 1]);
				bank.assertStoreClick(bottle, op, 35);
			}
		}
		assertTrue(bank.view.missingCells().isEmpty());
		bank.rebuild();
		bank.assertStoreClick(bank.spares[0].widget, 1, 35);
		bank.assertStoreClick(bank.spares[1].widget, 1, 35);
		bank.view.clear();
		for (int i = 0; i < 2; i++)
		{
			Widget spare = bank.spares[i].widget;
			assertTrue(spare.isSelfHidden());
			assertEquals(-1, spare.getItemId());
			assertEquals(0, spare.getItemQuantity());
			assertEquals(0, spare.getActions().length);
			assertEquals(5, spare.getDragDeadTime());
		}
	}

	@Test
	public void storedVialsUseTheirOwnCountAndFollowTheBankDefault() throws Exception
	{
		Fixture bank = new Fixture();
		bank.storedSupply(ItemID.VIAL_EMPTY, 1, 75, 504);
		assertTrue(bank.view.show());
		Widget vial = bank.spares[0].widget;
		assertEquals(75, vial.getItemQuantity());
		assertEquals("Withdraw-1", vial.getActions()[0]);
		assertNull(vial.getActions()[1]);
		assertNull(vial.getActions()[4]);
		bank.assertStoreClick(vial, 1, 504);
		String[] defaults = {"1", "5", "10", "1", "All"};
		for (int i = 1; i < defaults.length; i++)
		{
			when(bank.client.getVarbitValue(VarbitID.BANK_QUANTITY_TYPE)).thenReturn(i);
			bank.rebuild();
			assertEquals("Withdraw-" + defaults[i], vial.getActions()[0]);
			assertEquals("Withdraw-1", vial.getActions()[1]);
		}
		bank.view.clear();
		assertTrue(vial.isSelfHidden());
		assertEquals(-1, vial.getItemId());
	}

	@Test
	public void realBottlesWinButAPlaceholderYieldsToStorage() throws Exception
	{
		int prayer = ItemID._4DOSEPRAYERRESTORE;
		Fixture bank = new Fixture(prayer);
		bank.items[4].widget.setAction(0, "Withdraw-1");
		bank.storedSupply(prayer, 1, 3, 20);
		assertTrue(bank.view.show());
		Widget stack = bank.items[4].widget;
		assertFalse(stack.isSelfHidden());
		assertCell(bank, 4, 4);
		Widget extra = bank.spares[0].widget;
		assertEquals(prayer, extra.getItemId());
		assertEquals(288, extra.getOriginalY());
		MenuEntry click = bank.withdrawal(extra, 1);
		bank.view.onMenuOptionClicked(new MenuOptionClicked(click));
		verify(click).setParam0(stack.getIndex());
		stack.setItemQuantity(0);
		bank.rebuild();
		assertTrue(stack.isSelfHidden());
		assertEquals(3, bank.spares[0].widget.getItemQuantity());
		bank.assertStoreClick(bank.spares[0].widget, 1, 20);
		// No whole bottle left at the selected dose. Restore the ordinary placeholder.
		when(bank.storage.findPotion(prayer)).thenReturn(null);
		bank.rebuild();
		assertFalse(stack.isSelfHidden());
		assertTrue(bank.spares[0].widget.isSelfHidden());
		assertEquals(0, bank.spares[0].widget.getActions().length);
	}

	@Test
	public void shortTripsAndHostedPlansOfferTheHighestDoseOnlyWhilePrayerIsRecommended() throws Exception
	{
		var setup = setup(Slot.WEAPON, item(12926));
		for (var inventory : List.of(List.<List<Integer>>of(), List.of(List.of(5, ItemID.SHARK))))
		{
			Fixture bank = new Fixture(ItemID._1DOSEPRAYERRESTORE, ItemID._4DOSEPRAYERRESTORE,
				ItemID._2DOSEPRAYERRESTORE, ItemID._3DOSEPRAYERRESTORE, ItemID.SHARK);
			bank.view.setSelection(setup, List.of(), BankView::itemIds, List.of(), inventory, List.of(), true);
			assertTrue(bank.view.show());
			for (int item : new int[]{5, 7, 6, 4})
			{
				assertCell(bank, item, 68);
				assertFalse(bank.items[item].widget.isSelfHidden());
				for (int i = 4; i <= 7; i++)
					if (i != item) assertTrue(bank.items[i].widget.isSelfHidden());
				bank.items[item].widget.setItemQuantity(0);
				bank.rebuild();
			}
			bank.items[5].widget.setItemQuantity(2);
			if (!inventory.isEmpty()) assertCell(bank, 8, 4);
			bank.view.setSelection(setup, List.of(), BankView::itemIds, List.of(), inventory, List.of(), false);
			bank.rebuild();
			for (int i = 4; i <= 7; i++) assertTrue(bank.items[i].widget.isSelfHidden());
		}
	}

	@Test
	public void prayerExtrasIncludeSanfewAndMoonlightMothsAndKeepOnlyTheBestMix() throws Exception
	{
		Fixture bank = new Fixture(ItemID.SANFEW_SALVE_4_DOSE, ItemID.SANFEW_SALVE_1_DOSE,
			ItemID.HUNTER_MIX_MOONMOTH_1DOSE, ItemID.HUNTER_MIX_MOONMOTH_2DOSE, ItemID.BUTTERFLY_JAR_MOONMOTH,
			ItemID.BUTTERFLY_JAR_SUNMOTH, ItemID._2DOSE2RESTORE, ItemID._3DOSE2RESTORE, ItemID._1DOSEPRAYERRESTORE);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds,
			List.of(), List.of(), List.of(), true);
		assertTrue(bank.view.show());
		assertCell(bank, 12, 68);
		assertCell(bank, 11, 69);
		assertCell(bank, 4, 70);
		assertCell(bank, 7, 71);
		assertCell(bank, 8, 76);
		for (int i : new int[]{5, 6, 9, 10}) assertTrue(bank.items[i].widget.isSelfHidden());
		bank.items[4].widget.setItemQuantity(0);
		bank.items[7].widget.setItemQuantity(0);
		bank.rebuild();
		assertCell(bank, 5, 70);
		assertCell(bank, 6, 71);
	}

	@Test
	public void aRequiredRestoreKeepsItsSlotAndStoredPrayerStaysOptional() throws Exception
	{
		int prayer = ItemID._4DOSEPRAYERRESTORE;
		for (int id : List.of(ItemID._4DOSE2RESTORE, ItemID.SANFEW_SALVE_4_DOSE))
		{
			Fixture bank = new Fixture(id);
			bank.storedSupply(prayer, 1, 8, 20);
			bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds,
				List.of(new Supplies.Supply("Restore", List.of(id), 1)));
			assertTrue(bank.view.show());
			assertCell(bank, 4, 4);
			assertEquals(288, bank.spares[0].widget.getOriginalY());
			bank.assertStoreClick(bank.spares[0].widget, 1, 20);
		}
	}

	@Test
	public void theatrePrayerPotionsStayBelowTheInventoryEvenWhenTheRestoreIsMissing() throws Exception
	{
		int restore = ItemID._4DOSE2RESTORE;
		var cell = new ArrayList<>(List.of(3));
		cell.addAll(BoostAccess.doseIds(restore));
		Fixture bank = new Fixture(ItemID._1DOSEPRAYERRESTORE, ItemID._4DOSEPRAYERRESTORE,
			ItemID._2DOSEPRAYERRESTORE, ItemID._3DOSEPRAYERRESTORE, restore, ItemID._3DOSE2RESTORE);
		when(bank.container.widget.getCanvasLocation()).thenReturn(new net.runelite.api.Point(0, 0));
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds, List.of(cell, cell), List.of());
		assertTrue(bank.view.show());
		assertCell(bank, 8, 4);
		assertTrue(bank.items[9].widget.isSelfHidden());
		assertFalse(bank.items[5].widget.isSelfHidden());
		assertCell(bank, 5, 68);
		assertEquals(restore, bank.spares[1].widget.getItemId());
		assertEquals(288, bank.spares[1].widget.getOriginalY());
		for (int i : new int[]{4, 6, 7}) assertTrue(bank.items[i].widget.isSelfHidden());
		bank.items[8].values.put("ItemId", -1);
		bank.items[9].values.put("ItemId", -1);
		bank.rebuild();
		assertTrue(bank.view.missingCells().containsValue(restore));
		assertCell(bank, 5, 68);
		assertTrue(bank.items[4].widget.isSelfHidden());
	}

	@Test
	public void storedPrayerDosesJoinTheatreExtrasOnceAfterRepeatedRestores() throws Exception
	{
		int restore = ItemID._4DOSE2RESTORE, prayer = ItemID._4DOSEPRAYERRESTORE;
		Fixture bank = new Fixture(restore, ItemID._1DOSEPRAYERRESTORE);
		bank.storedSupply(prayer, 1, 7, 20);
		var cell = List.of(3, restore);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds, List.of(cell, cell), List.of());
		assertTrue(bank.view.show());
		assertEquals(restore, bank.spares[0].widget.getItemId());
		var bottle = bank.spares[1].widget;
		assertEquals(prayer, bottle.getItemId());
		assertEquals(243, bottle.getOriginalX());
		assertEquals(288, bottle.getOriginalY());
		assertTrue(bank.items[5].widget.isSelfHidden());
		bank.assertStoreClick(bottle, 1, 20);

		bank.items[5].values.put("ItemId", prayer);
		bank.rebuild();
		assertCell(bank, 5, 68);
		assertEquals(restore, bottle.getItemId());
		assertTrue(bank.spares[2].widget.isSelfHidden());

		// The ordinary prayer fallback still fills a cell when the plan allows it.
		bank.items[4].values.put("ItemId", -1);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds,
			List.of(List.of(3, restore, prayer)), List.of());
		bank.rebuild();
		assertCell(bank, 5, 4);
	}

	@Test
	public void storedRestoreBeatsABankedAlternativeAndRepeatsFromTheStore() throws Exception
	{
		int restore = ItemID._4DOSE2RESTORE;
		Fixture bank = new Fixture(ItemID._1DOSEPRAYERRESTORE);
		bank.storedSupply(restore, 2, 200, 25);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds,
			List.of(new Supplies.Supply("Super restore", List.of(restore, ItemID._4DOSEPRAYERRESTORE,
				ItemID._1DOSEPRAYERRESTORE), 2)));
		assertTrue(bank.view.show());
		assertCell(bank, 4, 68);
		for (int i = 0; i < 2; i++)
		{
			Widget bottle = bank.spares[i].widget;
			assertEquals(restore, bottle.getItemId());
			bank.assertStoreClick(bottle, 1, 25);
		}
		bank.view.stop();
		verify(bank.storage).reset();
		assertFalse(bank.view.isActive());
	}

	@Test
	public void aDisplacedBankStackKeepsItsFamilyAndDoseOrder() throws Exception
	{
		Fixture bank = new Fixture(ItemID._4DOSE2ATTACK, ItemID._3DOSE2ATTACK,
			ItemID._3DOSEPRAYERRESTORE, ItemID._2DOSEPRAYERRESTORE);
		bank.storedSupply(ItemID._4DOSEPRAYERRESTORE, 1, 8, 20);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), BankView::itemIds, List.of(
			List.of(2, ItemID._4DOSE2ATTACK, ItemID._3DOSE2ATTACK),
			List.of(2, ItemID._4DOSEPRAYERRESTORE, ItemID._3DOSEPRAYERRESTORE, ItemID._2DOSEPRAYERRESTORE)),
			List.of());
		assertTrue(bank.view.show());
		assertCell(bank, 5, 64);
		assertCell(bank, 6, 72);
		assertCell(bank, 7, 73);
	}

	@Test
	public void aSuccessfulRefreshUpdatesTheActiveLayoutAndRemovesDepletedBottles() throws Exception
	{
		int prayer = ItemID._4DOSEPRAYERRESTORE;
		Fixture bank = new Fixture();
		bank.storedSupply(prayer, 1, 7, 20);
		assertTrue(bank.view.show());
		verify(bank.storage, never()).refresh();
		when(bank.storage.refresh()).thenReturn(true, true);
		when(bank.storage.findPotion(prayer)).thenReturn(new PotionStorageReader.Entry(prayer, 2, 20));
		bank.view.onClientTick(new ClientTick());
		assertEquals(2, bank.spares[0].widget.getItemQuantity());
		when(bank.storage.findPotion(prayer)).thenReturn(null);
		bank.view.onClientTick(new ClientTick());
		assertTrue(bank.spares[0].widget.isSelfHidden());
		assertEquals(0, bank.spares[0].widget.getActions().length);
	}

	@Test
	public void actualStoredDoseDeterminesWhichBottleWins() throws Exception
	{
		int four = ItemID._4DOSEPRAYERRESTORE, two = ItemID._2DOSEPRAYERRESTORE;
		Fixture bank = new Fixture(two);
		bank.storedSupply(four, 1, 8, 20);
		bank.view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds,
			List.of(new Supplies.Supply("Prayer potion", List.of(four, two, ItemID._1DOSEPRAYERRESTORE), 1)));
		assertTrue(bank.view.show());
		assertTrue(bank.items[4].widget.isSelfHidden());
		bank.assertStoreClick(bank.spares[1].widget, 1, 20);
		bank.assertStoreClick(bank.spares[0].widget, 1, 20);
		var single = new PotionStorageReader.Entry(ItemID._1DOSEPRAYERRESTORE, 32, 20);
		when(bank.storage.findPotion(four)).thenReturn(single);
		when(bank.storage.findPotion(ItemID._1DOSEPRAYERRESTORE)).thenReturn(single);
		bank.rebuild();
		assertCell(bank, 4, 4);
		assertEquals(two, bank.spares[0].widget.getItemId());
		assertTrue(bank.spares[1].widget.isSelfHidden());
	}

	@Test
	public void fullBankLeavesStoredPotionsMissingWithoutReplacingTheHeading() throws Exception
	{
		Fixture bank = new Fixture();
		int prayer = ItemID._4DOSEPRAYERRESTORE;
		bank.storedSupply(prayer, 2, 5, 15);
		Widget[] children = bank.container.widget.getChildren();
		children[bank.items.length] = bank.heading.widget;
		when(bank.container.widget.getCanvasLocation()).thenReturn(new net.runelite.api.Point(0, 0));
		assertTrue(bank.view.show());
		assertEquals(-1, bank.heading.widget.getItemId());
		assertEquals(0, bank.heading.widget.getActions().length);
		assertTrue(bank.view.missingCells().containsValue(prayer));
	}

	@Test
	public void aReusedSlotCannotWithdrawADifferentPotionOrRedirectAnUnrelatedOp() throws Exception
	{
		Fixture bank = new Fixture();
		bank.storedSupply(ItemID._4DOSEPRAYERRESTORE, 1, 2, 15);
		assertTrue(bank.view.show());
		MenuEntry click = bank.withdrawal(bank.spares[0].widget, 1);
		when(click.getItemId()).thenReturn(ItemID._4DOSE2RESTORE);
		MenuOptionClicked event = new MenuOptionClicked(click);
		bank.view.onMenuOptionClicked(event);
		assertTrue(event.isConsumed());
		when(click.getOption()).thenReturn("Examine");
		event = new MenuOptionClicked(click);
		bank.view.onMenuOptionClicked(event);
		assertFalse(event.isConsumed());
		verify(click, never()).setParam1(anyInt());
	}

	@Test
	public void unavailableStoreCancelsOnlyWithdrawalClicks() throws Exception
	{
		Fixture bank = new Fixture();
		bank.storedSupply(ItemID._4DOSEPRAYERRESTORE, 1, 2, 15);
		assertTrue(bank.view.show());
		Widget bottle = bank.spares[0].widget;
		when(bank.storage.prepareWidgets(15)).thenReturn(false);
		MenuEntry click = bank.withdrawal(bottle, 1);
		MenuOptionClicked event = new MenuOptionClicked(click);
		bank.view.onMenuOptionClicked(event);
		assertTrue(event.isConsumed());
		verify(click, never()).setParam1(anyInt());
		when(click.getType()).thenReturn(MenuAction.RUNELITE);
		event = new MenuOptionClicked(click);
		bank.view.onMenuOptionClicked(event);
		assertFalse(event.isConsumed());
		verify(click, never()).setParam0(anyInt());
	}

	private static Setup setup(Slot slot, Gear item)
	{
		Outfit loadout = new Outfit();
		loadout.set(slot, item);
		return new Setup(Combat.MELEE, loadout, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null);
	}

	private static Gear item(int id, Integer... variants)
	{
		Gear item = new Gear();
		item.setId(id);
		item.setVariants(Arrays.asList(variants));
		return item;
	}

	private static ScriptEvent scriptEvent(int op)
	{
		ScriptEvent event = mock(ScriptEvent.class);
		when(event.getOp()).thenReturn(op);
		return event;
	}

	/** The bank view with the selection shortcuts these tests use: no trip, each item with its own ids. */
	private static class SelectionView extends BankView
	{
		SelectionView(Client client, ItemManager itemManager, BankSearch bankSearch, EventBus eventBus,
			ClientThread thread, PotionStorageReader storage)
		{
			super(client, itemManager, bankSearch, eventBus, thread, storage);
		}

		void setSelection(Setup setup, List<Potion> potions, java.util.function.Function<Gear, List<Integer>> ids,
			List<Supplies.Supply> supplies)
		{
			setSelection(setup, potions, ids, supplies, List.of(), List.of(), false);
		}

		void setSelection(Setup setup, java.util.function.Function<Gear, List<Integer>> ids,
			List<List<Integer>> inventory, List<List<Integer>> preparation)
		{
			setSelection(setup, List.of(), ids, List.of(), inventory, preparation, false);
		}

		void setSelection(Setup setup)
		{
			setSelection(setup, Collections.emptyList());
		}

		void setSelection(Setup setup, List<Potion> potions)
		{
			setSelection(setup, potions, BankView::itemIds, Collections.emptyList());
		}
	}

	/** Minimal game-script fixture: native tab/search mode, filtering, and rebuilt bank widgets. */
	private static class Fixture
	{
		/** Unused item slots the game builds after the real stacks, before the tab headings. */
		static final int SPARE_SLOTS = 3;
		private final WidgetState[] items;
		private final WidgetState[] spares = new WidgetState[SPARE_SLOTS];
		private final WidgetState container = new WidgetState(-1, 0, -1);
		private WidgetState universe = new WidgetState(-1, 0, -1);
		private final WidgetState heading = new WidgetState(-1, 0, 1410);
		private final int[] ints = new int[24];
		private int stackSize = 2;
		private final Object[] objects = new Object[1];
		private boolean open = true;
		private int mode;
		private String search = "";
		private int tab;
		private final List<Object> posted = new ArrayList<>();
		private final Map<Integer, ItemComposition> compositions = new HashMap<>();
		private final SelectionView view;
		private final PotionStorageReader storage = mock(PotionStorageReader.class);
		private final Client client;
		private final ClientThread thread;

		/** The bank holds 12926, 12924, 100 and an empty placeholder, then one of each extra item. */
		Fixture(int... extraItems) throws Exception
		{
			items = new WidgetState[4 + extraItems.length];
			items[0] = new WidgetState(12926, 1, 0);
			items[1] = new WidgetState(12924, 1, 1);
			items[2] = new WidgetState(100, 1, 2);
			items[3] = new WidgetState(4153, 0, 3);
			for (int i = 0; i < extraItems.length; i++)
			{
				items[4 + i] = new WidgetState(extraItems[i], 1, 4 + i);
			}
			Widget[] children = new Widget[items.length + SPARE_SLOTS + 1];
			for (int i = 0; i < items.length; i++)
			{
				children[i] = items[i].widget;
			}
			for (int i = 0; i < SPARE_SLOTS; i++)
			{
				spares[i] = new WidgetState(-1, 0, items.length + i);
				spares[i].values.put("SelfHidden", true);
				children[items.length + i] = spares[i].widget;
			}
			children[children.length - 1] = heading.widget;
			heading.values.put("OriginalHeight", 20);
			container.values.put("Width", 460);
			container.values.put("Height", 140);
			container.values.put("ScrollHeight", 36);
			container.values.put("Children", children);
			container.values.put("OnInvTransmitListener", new Object[]{ScriptID.BANKMAIN_BUILD});
			client = mock(Client.class);
			ItemContainer bankItems = mock(ItemContainer.class);
			when(bankItems.size()).thenReturn(items.length);
			when(client.getItemContainer(InventoryID.BANK)).thenReturn(bankItems);
			when(client.getWidget(anyInt())).thenAnswer(i -> !open ? null
				: i.<Integer>getArgument(0) == InterfaceID.Bankmain.UNIVERSE ? universe.widget : container.widget);
			when(client.getVarcIntValue(anyInt())).thenAnswer(i ->
				i.<Integer>getArgument(0) == VarClientID.MESLAYERMODE ? mode : 0);
			when(client.getVarcStrValue(anyInt())).thenAnswer(i -> search);
			when(client.getVarbitValue(anyInt())).thenAnswer(i -> tab);
			doAnswer(i -> tab = i.getArgument(1)).when(client).setVarbit(anyInt(), anyInt());
			doThrow(new AssertionError("Plugin Hub plugins may not call menuAction")).when(client)
				.menuAction(anyInt(), anyInt(), any(), anyInt(), anyInt(), any(), any());
			doAnswer(i ->
			{
				if (i.<Integer>getArgument(0) == VarClientID.MESLAYERMODE)
				{
					mode = i.getArgument(1);
				}
				return null;
			}).when(client).setVarcIntValue(anyInt(), anyInt());
			doAnswer(i -> search = i.getArgument(1)).when(client).setVarcStrValue(anyInt(), any());
			when(client.getIntStack()).thenReturn(ints);
			when(client.getObjectStack()).thenReturn(objects);
			when(client.getIntStackSize()).thenAnswer(i -> stackSize);
			when(client.getObjectStackSize()).thenReturn(1);
			when(client.getItemDefinition(anyInt())).thenAnswer(i -> composition(i.getArgument(0)));
			doAnswer(i ->
			{
				Object[] script = (Object[]) i.getRawArguments()[0];
				if ((int) script[0] == ScriptID.MESSAGE_LAYER_CLOSE)
				{
					mode = InputType.NONE.getType();
					search = "";
					return null; // BankSearch.reset calls layoutBank itself after closing the message layer.
				}
				else if ((int) script[0] == ScriptID.BANKMAIN_SEARCH_TOGGLE)
				{
					mode = InputType.SEARCH.getType();
				}
				rebuild();
				return null;
			}).when(client).runScript(any(Object[].class));
			thread = new ClientThread()
			{
				@Override
				public void invoke(Runnable action) { action.run(); }
				@Override
				public void invokeLater(Runnable action) { action.run(); }
				@Override
				public void invokeLater(BooleanSupplier action) { assertTrue(action.getAsBoolean()); }
			};
			// The real BankSearch and ItemManager, built through their injected constructors.
			BankSearch bankSearch = mock(BankSearch.class, withSettings().useConstructor(client, thread)
				.defaultAnswer(CALLS_REAL_METHODS));
			// ItemManager only reads item definitions in these tests; its background tasks stay dormant.
			ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
			ItemManager manager = mock(ItemManager.class, withSettings()
				.useConstructor(client, executor, thread, new EventBus(), null, null).defaultAnswer(CALLS_REAL_METHODS));
			EventBus eventBus = new EventBus()
			{
				@Override
				public void post(Object event) { posted.add(event); }
			};
			view = new SelectionView(client, manager, bankSearch, eventBus, thread, storage);
		}

		void storedSupply(int id, int slots, int quantity, int child)
		{
			when(storage.findPotion(id)).thenReturn(new PotionStorageReader.Entry(id, quantity, child));
			when(storage.prepareWidgets(child)).thenReturn(true);
			view.setSelection(setup(Slot.WEAPON, item(12926)), List.of(), BankView::itemIds,
				List.of(new Supplies.Supply("Stored supply", List.of(id), slots)));
		}

		MenuEntry withdrawal(Widget item, int op)
		{
			MenuEntry entry = mock(MenuEntry.class);
			String action = item.getActions()[op - 1];
			int index = item.getIndex();
			when(entry.getOption()).thenReturn(action);
			when(entry.getType()).thenReturn(op > 5 ? MenuAction.CC_OP_LOW_PRIORITY : MenuAction.CC_OP);
			when(entry.getIdentifier()).thenReturn(op);
			when(entry.getParam0()).thenReturn(index);
			when(entry.getParam1()).thenReturn(InterfaceID.Bankmain.ITEMS);
			when(entry.getWidget()).thenReturn(item);
			return entry;
		}

		void assertStoreClick(Widget item, int op, int child)
		{
			MenuEntry click = withdrawal(item, op);
			MenuOptionClicked event = new MenuOptionClicked(click);
			view.onMenuOptionClicked(event);
			assertFalse(event.isConsumed());
			verify(click).setParam1(InterfaceID.Bankmain.POTIONSTORE_ITEMS);
			verify(click).setParam0(child);
			verify(click, never()).setIdentifier(anyInt());
		}

		private ItemComposition composition(int id)
		{
			return compositions.computeIfAbsent(id, key ->
			{
				ItemComposition composition = mock(ItemComposition.class);
				when(composition.getNote()).thenReturn(-1);
				when(composition.getPlaceholderTemplateId()).thenReturn(key == 4153 ? 14401 : -1);
				when(composition.getPlaceholderId()).thenReturn(key == 4153 ? 12926 : -1);
				return composition;
			});
		}

		int filter(int id)
		{
			ints[0] = -1;
			ints[1] = id;
			objects[0] = search;
			ScriptCallbackEvent event = new ScriptCallbackEvent();
			event.setEventName("bankSearchFilter");
			view.onScriptCallbackEvent(event);
			return ints[0];
		}

		int callback(String name)
		{
			ints[stackSize - 1] = 0;
			ScriptCallbackEvent event = new ScriptCallbackEvent();
			event.setEventName(name);
			view.onScriptCallbackEvent(event);
			return ints[stackSize - 1];
		}

		void click(WidgetState widget, int op)
		{
			JavaScriptCallback action = (JavaScriptCallback) ((Object[]) widget.values.get("OnOpListener"))[0];
			action.run(scriptEvent(op));
		}

		void rebuild()
		{
			view.onScriptPreFired(new ScriptPreFired(ScriptID.BANKMAIN_BUILD));
			boolean singleTab = callback("bankBuildTab") == 1;
			for (WidgetState item : items)
			{
				int result = mode == InputType.SEARCH.getType() || singleTab ? filter(item.value("ItemId")) : 1;
				item.values.put("SelfHidden", result == 0);
				item.values.put("OriginalY", 0);
				item.values.put("OriginalX", item.value("Index") * 48);
			}
			heading.values.put("SelfHidden", false);
			stackSize = 22;
			ints[stackSize - 9] = container.value("ScrollHeight");
			view.onScriptPreFired(new ScriptPreFired(ScriptID.BANKMAIN_FINISHBUILDING));
			assertEquals(container.value("ScrollHeight"), ints[stackSize - 9]);
			stackSize = 2;
			view.onScriptPostFired(new ScriptPostFired(ScriptID.BANKMAIN_FINISHBUILDING));
		}
	}

	private static class WidgetState
	{
		private final Map<String, Object> values = new HashMap<>();
		private final List<WidgetState> children = new ArrayList<>();
		private final Widget widget = mock(Widget.class);

		WidgetState(int id, int quantity, int index)
		{
			values.put("ItemId", id);
			values.put("ItemQuantity", quantity);
			values.put("Index", index);
			values.put("OriginalWidth", 36);
			values.put("OriginalHeight", 32);
			values.put("DragDeadZone", 5);
			values.put("DragDeadTime", 5);
			// A property bag: setters store under the property name, getters read it back (setHidden is SelfHidden).
			when(widget.getChildren()).thenAnswer(i -> values.get("Children"));
			when(widget.getName()).thenAnswer(i -> values.get("Name"));
			when(widget.getText()).thenAnswer(i -> values.get("Text"));
			when(widget.getOnInvTransmitListener()).thenAnswer(i -> values.get("OnInvTransmitListener"));
			when(widget.getOnOpListener()).thenAnswer(i -> values.get("OnOpListener"));
			when(widget.getItemId()).thenAnswer(i -> intValue("ItemId"));
			when(widget.getItemQuantity()).thenAnswer(i -> intValue("ItemQuantity"));
			when(widget.getIndex()).thenAnswer(i -> intValue("Index"));
			when(widget.getActions()).thenAnswer(i -> actions());
			when(widget.getItemQuantityMode()).thenAnswer(i -> intValue("ItemQuantityMode"));
			when(widget.getOriginalWidth()).thenAnswer(i -> intValue("OriginalWidth"));
			when(widget.getOriginalHeight()).thenAnswer(i -> intValue("OriginalHeight"));
			when(widget.getOpacity()).thenAnswer(i -> intValue("Opacity"));
			when(widget.getDragDeadTime()).thenAnswer(i -> intValue("DragDeadTime"));
			when(widget.getDragDeadZone()).thenAnswer(i -> intValue("DragDeadZone"));
			when(widget.getHeight()).thenAnswer(i -> intValue("Height"));
			when(widget.getWidth()).thenAnswer(i -> intValue("Width"));
			when(widget.getOriginalX()).thenAnswer(i -> intValue("OriginalX"));
			when(widget.getOriginalY()).thenAnswer(i -> intValue("OriginalY"));
			when(widget.getScrollHeight()).thenAnswer(i -> intValue("ScrollHeight"));
			when(widget.getScrollY()).thenAnswer(i -> intValue("ScrollY"));
			when(widget.getSpriteId()).thenAnswer(i -> intValue("SpriteId"));
			when(widget.isHidden()).thenAnswer(i -> flag("Hidden"));
			when(widget.isSelfHidden()).thenAnswer(i -> flag("SelfHidden"));
			when(widget.setHidden(anyBoolean())).thenAnswer(store("SelfHidden"));
			when(widget.setHasListener(anyBoolean())).thenAnswer(store("HasListener"));
			when(widget.setName(any())).thenAnswer(store("Name"));
			when(widget.setText(any())).thenAnswer(store("Text"));
			when(widget.setOriginalX(anyInt())).thenAnswer(store("OriginalX"));
			when(widget.setOriginalY(anyInt())).thenAnswer(store("OriginalY"));
			when(widget.setOriginalWidth(anyInt())).thenAnswer(store("OriginalWidth"));
			when(widget.setOriginalHeight(anyInt())).thenAnswer(store("OriginalHeight"));
			when(widget.setItemId(anyInt())).thenAnswer(store("ItemId"));
			when(widget.setItemQuantity(anyInt())).thenAnswer(store("ItemQuantity"));
			when(widget.setItemQuantityMode(anyInt())).thenAnswer(store("ItemQuantityMode"));
			when(widget.setOpacity(anyInt())).thenAnswer(store("Opacity"));
			when(widget.setScrollHeight(anyInt())).thenAnswer(store("ScrollHeight"));
			when(widget.setScrollY(anyInt())).thenAnswer(store("ScrollY"));
			when(widget.setSpriteId(anyInt())).thenAnswer(store("SpriteId"));
			doAnswer(store("DragDeadTime")).when(widget).setDragDeadTime(anyInt());
			doAnswer(store("DragDeadZone")).when(widget).setDragDeadZone(anyInt());
			doAnswer(i -> values.put("OnOpListener", i.getRawArguments()[0])).when(widget)
				.setOnOpListener(any(Object[].class));
			doAnswer(i -> values.put("Action" + i.getArgument(0), i.getArgument(1))).when(widget)
				.setAction(anyInt(), any());
			doAnswer(i -> values.keySet().removeIf(key -> key.startsWith("Action"))).when(widget).clearActions();
			when(widget.createChild(anyInt(), anyInt())).thenAnswer(i ->
			{
				WidgetState child = new WidgetState(-1, 0, children.size());
				children.add(child);
				values.put("Children", children.stream().map(c -> c.widget).toArray(Widget[]::new));
				return child.widget;
			});
		}

		private Answer<Widget> store(String property)
		{
			return i ->
			{
				values.put(property, i.getArgument(0));
				return widget;
			};
		}

		private int intValue(String property)
		{
			Object value = values.get(property);
			return value == null ? 0 : (int) value;
		}

		private String[] actions()
		{
			int count = values.keySet().stream().filter(key -> key.startsWith("Action"))
				.mapToInt(key -> Integer.parseInt(key.substring("Action".length()))).max().orElse(-1) + 1;
			String[] actions = new String[count];
			for (int i = 0; i < count; i++)
			{
				actions[i] = (String) values.get("Action" + i);
			}
			return actions;
		}

		private boolean flag(String property)
		{
			return Boolean.TRUE.equals(values.get(property));
		}

		int value(String name) { return (int) values.get(name); }
	}
}
