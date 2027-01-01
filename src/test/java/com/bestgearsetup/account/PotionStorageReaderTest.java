package com.bestgearsetup.account;

import static net.runelite.api.gameval.InterfaceID.Bankmain.POTIONSTORE_ITEMS;
import static net.runelite.api.gameval.ItemID.RANARRVIAL;
import static net.runelite.api.gameval.ItemID.VIAL_EMPTY;
import static net.runelite.api.gameval.ItemID._1DOSEPRAYERRESTORE;
import static net.runelite.api.gameval.ItemID._2DOSEPRAYERRESTORE;
import static net.runelite.api.gameval.ItemID._3DOSEPRAYERRESTORE;
import static net.runelite.api.gameval.ItemID._4DOSEPRAYERRESTORE;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.GameState;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetType;
import org.junit.Before;
import org.junit.Test;

public class PotionStorageReaderTest
{
	private static final int EMPTY = 10, PRAYER = 11, UNFINISHED = 12;
	private final Client client = mock(Client.class);
	private final Widget store = mock(Widget.class);
	private final OwnedItems owned = mock(OwnedItems.class);
	private final PotionStorageReader reader = new PotionStorageReader(client, owned);
	private int doses = 10, selected = 4;
	private boolean failUnfinished;

	@Before
	public void setUp()
	{
		when(client.getTickCount()).thenReturn(100);
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getWidget(POTIONSTORE_ITEMS)).thenReturn(store);
		when(store.getVarTransmitTrigger()).thenReturn(new int[]{VarPlayerID.POTIONSTORE_PRAYER_POTION});
		when(client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS)).thenReturn(7);
		// An empty row still occupies its five native children ahead of the prayer potion.
		table(EnumID.POTIONSTORE_POTIONS, EMPTY, PRAYER);
		table(EnumID.POTIONSTORE_UNFINISHED_POTIONS, UNFINISHED);
		table(PRAYER, _1DOSEPRAYERRESTORE, _2DOSEPRAYERRESTORE, _3DOSEPRAYERRESTORE, _4DOSEPRAYERRESTORE);
		table(UNFINISHED, RANARRVIAL);
		int[] stack = new int[1];
		when(client.getIntStack()).thenReturn(stack);
		doAnswer(call -> {
			Object[] args = (Object[]) call.getRawArguments()[0];
			int script = (int) args[0], key = (int) args[1];
			assertTrue(script == ScriptID.POTIONSTORE_DOSES || script == ScriptID.POTIONSTORE_WITHDRAW_DOSES);
			if (key == UNFINISHED && failUnfinished)
				throw new IllegalStateException("Potion scripts not ready");
			if (script == ScriptID.POTIONSTORE_DOSES)
				stack[0] = key == EMPTY ? 0 : key == PRAYER ? doses : 3;
			else
				stack[0] = key == PRAYER ? selected : 1;
			return null;
		}).when(client).runScript(any(Object[].class));
	}

	private void table(int key, int... values)
	{
		EnumComposition table = mock(EnumComposition.class);
		when(table.getIntVals()).thenReturn(values);
		for (int i = 0; i < values.length; i++)
			when(table.getIntValue(i + 1)).thenReturn(values[i]);
		when(client.getEnum(key)).thenReturn(table);
	}

	@Test
	public void noBankOrUnreadyStoreNeverOverwritesRememberedItems()
	{
		when(client.getGameState()).thenReturn(GameState.LOGIN_SCREEN);
		assertFalse(reader.refresh());
		when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
		when(client.getWidget(POTIONSTORE_ITEMS)).thenReturn(null, store);
		assertFalse(reader.refresh());
		when(store.getVarTransmitTrigger()).thenReturn(null, new int[0]);
		assertFalse(reader.refresh());
		assertFalse(reader.refresh());
		verifyNoInteractions(owned);
		verify(client, never()).runScript(any(Object[].class));
	}

	@Test
	public void lookupsAreScriptFreeAndPreserveNativeChildOrderAcrossBothLists()
	{
		assertTrue(reader.refresh());
		verify(owned).setPotionStorage(Map.of(_4DOSEPRAYERRESTORE, 2L, RANARRVIAL, 3L, VIAL_EMPTY, 7L));
		clearInvocations(client, owned);
		reader.changed(-1);
		reader.changed(1);
		assertFalse(reader.refresh());
		assertEquals(5, reader.findPotion(_2DOSEPRAYERRESTORE).child);
		assertEquals(10, reader.findPotion(RANARRVIAL).child);
		assertEquals(19, reader.findPotion(VIAL_EMPTY).child);
		reader.changed(VarPlayerID.POTIONSTORE_PRAYER_POTION);
		reader.findPotion(_4DOSEPRAYERRESTORE);
		assertFalse(reader.prepareWidgets(5));
		verify(client, never()).runScript(any(Object[].class));
		verifyNoInteractions(owned);
	}

	@Test
	public void quantityAndDoseChangesCountOnlyWholeBottlesAtTheSelectedSize()
	{
		assertTrue(reader.refresh());
		doses = 3;
		reader.changed(VarPlayerID.POTIONSTORE_PRAYER_POTION);
		assertTrue(reader.refresh());
		assertNull(reader.findPotion(_4DOSEPRAYERRESTORE));
		verify(owned).setPotionStorage(Map.of(RANARRVIAL, 3L, VIAL_EMPTY, 7L));
		selected = 2;
		reader.changed(VarPlayerID.POTIONSTORE_BASE_VAR_6);
		assertTrue(reader.refresh());
		PotionStorageReader.Entry entry = reader.findPotion(_4DOSEPRAYERRESTORE);
		assertEquals(_2DOSEPRAYERRESTORE, entry.id);
		assertEquals(1, entry.count);
		when(client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS)).thenReturn(0);
		reader.changed(VarPlayerID.POTIONSTORE_VIALS);
		assertTrue(reader.refresh());
		assertNull(reader.findPotion(VIAL_EMPTY));
		verify(owned).setPotionStorage(Map.of(_2DOSEPRAYERRESTORE, 1L, RANARRVIAL, 3L));
	}

	@Test
	public void aFailedReadDoesNotPublishPartialResultsAndRetriesWithoutAnotherChange()
	{
		assertTrue(reader.refresh());
		clearInvocations(owned);
		doses = 0;
		reader.changed(VarPlayerID.POTIONSTORE_PRAYER_POTION);
		failUnfinished = true;
		when(client.getTickCount()).thenReturn(101);
		assertFalse(reader.refresh());
		assertFalse(reader.prepareWidgets(5));
		verifyNoInteractions(owned);
		failUnfinished = false;
		clearInvocations(client);
		assertFalse(reader.refresh());
		verify(client, never()).runScript(any(Object[].class));
		when(client.getTickCount()).thenReturn(102);
		assertTrue(reader.refresh());
		assertNull(reader.findPotion(_4DOSEPRAYERRESTORE));
		verify(owned).setPotionStorage(Map.of(RANARRVIAL, 3L, VIAL_EMPTY, 7L));
	}

	@Test
	public void restartingWithTheSameWidgetRechecksDoseAndQuantity()
	{
		assertTrue(reader.refresh());
		reader.reset();
		doses = 9;
		selected = 3;
		assertTrue(reader.refresh());
		assertEquals(3, reader.findPotion(_4DOSEPRAYERRESTORE).count);
		verify(owned).setPotionStorage(Map.of(_3DOSEPRAYERRESTORE, 3L, RANARRVIAL, 3L, VIAL_EMPTY, 7L));
	}

	@Test
	public void invalidRowsKeepTheirPositionsAndDoNotBlockOtherPotions()
	{
		for (int invalid : new int[]{0, 5})
		{
			selected = invalid;
			assertTrue(reader.refresh());
			assertNull(reader.findPotion(_4DOSEPRAYERRESTORE));
			assertEquals(10, reader.findPotion(RANARRVIAL).child);
			assertEquals(19, reader.findPotion(VIAL_EMPTY).child);
			assertFalse(reader.refresh());
			reader.changed(VarPlayerID.POTIONSTORE_BASE_VAR_1);
		}
	}

	@Test
	public void nativeStoreWithoutVialChildrenStillAcceptsAValidPotionTarget()
	{
		when(client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS)).thenReturn(0);
		when(store.getChildren()).thenReturn(new Widget[15]);
		when(store.getChild(5)).thenReturn(mock(Widget.class));
		assertTrue(reader.refresh());
		assertTrue(reader.prepareWidgets(5));
		assertFalse(reader.prepareWidgets(10));
		verify(store, never()).createChild(anyInt(), anyInt());
	}

	@Test
	public void onlyPrepareUnopenedStorageOnceAndNeverReuseTargetsAcrossBanks()
	{
		assertTrue(reader.refresh());
		when(store.getChildren()).thenReturn(null, new Widget[20]);
		when(store.getChild(5)).thenReturn(mock(Widget.class));
		assertTrue(reader.prepareWidgets(5));
		assertTrue(reader.prepareWidgets(5));
		verify(store, times(20)).createChild(anyInt(), anyInt());
		verify(store).createChild(5, WidgetType.GRAPHIC);
		verify(store).createChild(16, WidgetType.RECTANGLE);
		verify(store).createChild(19, WidgetType.TEXT);
		clearInvocations(owned);
		when(client.getWidget(POTIONSTORE_ITEMS)).thenReturn(null);
		assertFalse(reader.prepareWidgets(5));
		assertFalse(reader.refresh());
		assertNull(reader.findPotion(VIAL_EMPTY));
		verifyNoInteractions(owned);
		when(client.getWidget(POTIONSTORE_ITEMS)).thenReturn(store);
		assertTrue(reader.refresh());
		reader.reset();
		assertNull(reader.findPotion(_4DOSEPRAYERRESTORE));
		assertFalse(reader.prepareWidgets(5));
	}
}
