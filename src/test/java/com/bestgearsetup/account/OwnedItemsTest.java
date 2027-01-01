package com.bestgearsetup.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.OwnershipRules;
import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

public class OwnedItemsTest
{
	/** Main code gets the client's Gson in startUp; tests use the same instance. */
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	@Test
	public void ordinaryAndTrimmedGloriesRequireSeparateOwnership()
	{
		int[] ordinary = {ItemID.AMULET_OF_GLORY, ItemID.AMULET_OF_GLORY_1, ItemID.AMULET_OF_GLORY_2,
			ItemID.AMULET_OF_GLORY_3, ItemID.AMULET_OF_GLORY_4, ItemID.AMULET_OF_GLORY_5, ItemID.AMULET_OF_GLORY_6};
		int[] trimmed = {ItemID.TRAIL_AMULET_OF_GLORY, ItemID.TRAIL_AMULET_OF_GLORY_1,
			ItemID.TRAIL_AMULET_OF_GLORY_2, ItemID.TRAIL_AMULET_OF_GLORY_3, ItemID.TRAIL_AMULET_OF_GLORY_4,
			ItemID.TRAIL_AMULET_OF_GLORY_5, ItemID.TRAIL_AMULET_OF_GLORY_6};
		for (int[] family : new int[][]{ordinary, trimmed})
		{
			for (int id : family)
			{
				Set<Integer> owned = OwnedItems.expand(Collections.singleton(id));
				for (int variant : family)
				{
					assertTrue("Glory " + id + " should grant charge variant " + variant, owned.contains(variant));
				}
				for (int variant : family == ordinary ? trimmed : ordinary)
				{
					assertFalse("Glory " + id + " must not grant " + variant, owned.contains(variant));
				}
			}
		}
	}

	@Test
	public void imbuedSalveVariantsCountAsImbuedButEnchantedSalveDoesNot()
	{
		int[][] tiers = {{4081}, {10588}, {12017, 25250, 26763}, {12018, 25278, 26782}};
		for (int[] tier : tiers)
		{
			for (int id : tier)
			{
				Set<Integer> owned = OwnedItems.expand(Collections.singleton(id));
				for (int[] other : tiers)
				{
					for (int variant : other)
					{
						assertEquals("Salve " + id + " grants " + variant, tier == other, owned.contains(variant));
					}
				}
			}
		}
	}

	@Test
	public void diaryTiersRequireTheirOwnOwnershipEvidence()
	{
		int[][] tiers = {
			{ItemID.ZEAH_BLESSING_MEDIUM, ItemID.ZEAH_BLESSING_ELITE},
			{ItemID.ATJUN_GLOVES_HARD, ItemID.ATJUN_GLOVES_ELITE},
			{ItemID.VARROCK_ARMOUR_HARD, ItemID.VARROCK_ARMOUR_ELITE},
			{ItemID.ARDY_CAPE_HARD, ItemID.ARDY_CAPE_ELITE},
			{ItemID.LUMBRIDGE_RING_HARD, ItemID.LUMBRIDGE_RING_ELITE},
			{ItemID.FALADOR_SHIELD_HARD, ItemID.FALADOR_SHIELD_ELITE},
			{ItemID.MORYTANIA_LEGS_HARD, ItemID.MORYTANIA_LEGS_ELITE},
			{ItemID.WILDERNESS_SWORD_HARD, ItemID.WILDERNESS_SWORD_ELITE},
			{ItemID.FREMENNIK_BOOTS_HARD, ItemID.FREMENNIK_BOOTS_ELITE},
			{ItemID.DESERT_AMULET_HARD, ItemID.DESERT_AMULET_ELITE},
			{ItemID.SEERS_HEADBAND_HARD, ItemID.SEERS_HEADBAND_ELITE},
			{ItemID.WESTERN_BANNER_HARD, ItemID.WESTERN_BANNER_ELITE}
		};
		for (int[] family : tiers)
		{
			assertTrue(OwnedItems.expand(Collections.singleton(family[0])).contains(family[0]));
			assertFalse("Lower diary tier grants " + family[1],
				OwnedItems.expand(Collections.singleton(family[0])).contains(family[1]));
			assertTrue(OwnedItems.expand(Collections.singleton(family[1])).contains(family[1]));
		}
	}

	@Test
	public void twistedAncestralDoesNotPretendItsBaseIsSeparatelyHeld()
	{
		int[][] pieces = {
			{ItemID.ANCESTRAL_HAT_TWISTED, ItemID.ANCESTRAL_HAT},
			{ItemID.ANCESTRAL_ROBE_TOP_TWISTED, ItemID.ANCESTRAL_ROBE_TOP},
			{ItemID.ANCESTRAL_ROBE_BOTTOM_TWISTED, ItemID.ANCESTRAL_ROBE_BOTTOM}
		};
		for (int[] piece : pieces)
		{
			Set<Integer> owned = OwnedItems.expand(Collections.singleton(piece[0]));
			assertTrue(owned.contains(piece[0]));
			assertFalse(owned.contains(piece[1]));
		}
	}

	@Test
	public void decoratedEquipmentDoesNotPretendItsComponentsAreSeparatelyHeld()
	{
		Set<Integer> owned = OwnedItems.expand(Collections.singleton(ItemID.DRAGON_SCIMITAR_ORNAMENT));
		assertFalse(owned.contains(ItemID.DRAGON_SCIMITAR));
		assertFalse(owned.contains(ItemID.DRAGON_SCIMITAR_ORNAMENT_KIT));
		assertFalse(OwnedItems.expand(Collections.singleton(ItemID.DRAGON_SCIMITAR))
			.contains(ItemID.DRAGON_SCIMITAR_ORNAMENT));
		assertFalse(OwnedItems.expand(Collections.singleton(ItemID.DRAGON_SCIMITAR_ORNAMENT_KIT))
			.contains(ItemID.DRAGON_SCIMITAR));
	}

	@Test
	public void paidUpgradesStillRequireTheirExtraComponents()
	{
		Set<Integer> base = OwnedItems.expand(new HashSet<>(Arrays.asList(ItemID.AVERNIC_TREADS, ItemID.ELIDINIS_WARD)));
		assertFalse(base.contains(ItemID.AVERNIC_TREADS_MAX));
		assertFalse(base.contains(ItemID.ELIDINIS_WARD_FORTIFIED));
		assertFalse(OwnedItems.expand(Collections.singleton(ItemID.AVERNIC_TREADS_MAX)).contains(ItemID.AVERNIC_TREADS));
	}

	@Test
	public void materialOwnershipDoesNotGrantFinishedEquipment()
	{
		Set<Integer> owned = OwnedItems.expand(Collections.singleton(ItemID.PRIF_ARMOUR_SEED));
		assertFalse(owned.contains(ItemID.CRYSTAL_HELMET));
		assertFalse(owned.contains(ItemID.CRYSTAL_CHESTPLATE));
		assertFalse(owned.contains(ItemID.CRYSTAL_PLATELEGS));
	}

	@Test
	public void removingTheDecoratedItemRemovesItsOwnership()
	{
		assertTrue(OwnedItems.expand(Collections.singleton(ItemID.ANCESTRAL_HAT_TWISTED)).contains(ItemID.ANCESTRAL_HAT_TWISTED));
		assertFalse(OwnedItems.expand(Collections.emptySet()).contains(ItemID.ANCESTRAL_HAT_TWISTED));
	}

	@Test
	public void stackSizesSurvivePersistenceAndOldEntriesCountAsOne()
	{
		Map<Integer, Long> bank = OwnedItems.parseQuantities("9242:159,11865:1");
		assertEquals(Long.valueOf(159), bank.get(9242));
		assertEquals(bank, OwnedItems.parseQuantities(OwnedItems.serialize(bank)));
		// Caches written before quantities were tracked hold bare ids: owned, but only one unit is assumed.
		assertEquals(Long.valueOf(1), OwnedItems.parseQuantities("9242,oops,4164").get(9242));
		assertEquals(2, OwnedItems.parseQuantities("9242,oops,4164").size());
		assertTrue(OwnedItems.parseQuantities("9242:0").isEmpty());
	}

	@Test
	public void containersAddUpAndManualEntriesCoverAnyQuantity()
	{
		Map<Integer, Long> total = OwnedItems.combine(Arrays.asList(
			Collections.singletonMap(9242, 159L), Collections.singletonMap(9242, 41L), Collections.<Integer, Long>emptyMap()),
			Collections.singleton(4164));
		assertEquals(Long.valueOf(200), total.get(9242));
		assertEquals(Long.valueOf(OwnedItems.UNLIMITED), total.get(4164));
	}

	@Test
	public void inventoryOnlySnapshotsLeaveOutTheBank()
	{
		OwnedItems owned = new OwnedItems(null, null);
		owned.bank = Collections.singletonMap(ItemID.ABYSSAL_WHIP, 1L);
		owned.inventory = Collections.singletonMap(9242, 159L);
		owned.worn = Collections.singletonMap(ItemID.AMULET_OF_GLORY_4, 1L);
		owned.rebuild();

		Set<Integer> carried = owned.capture(SearchMode.INVENTORY_ONLY).getIds();
		assertFalse(carried.contains(ItemID.ABYSSAL_WHIP));
		assertTrue(carried.contains(9242));
		// Charge variants are expanded the same way as for the full snapshot.
		assertTrue(carried.contains(ItemID.AMULET_OF_GLORY_1));
		assertEquals(Long.valueOf(159), owned.capture(SearchMode.INVENTORY_ONLY).getQuantities().get(9242));
		assertFalse(owned.capture(SearchMode.INVENTORY_ONLY).getQuantities().containsKey(ItemID.ABYSSAL_WHIP));

		for (SearchMode mode : new SearchMode[]{SearchMode.OWNED_ONLY, SearchMode.BUDGET, SearchMode.UNLIMITED, null})
		{
			assertTrue(owned.capture(mode).getIds().contains(ItemID.ABYSSAL_WHIP));
			assertTrue(owned.capture(mode).getQuantities().containsKey(ItemID.ABYSSAL_WHIP));
		}
	}

	/** RuneLite's ItemManager for these tests: the given ids are placeholders that canonicalise to their item. */
	private static ItemManager itemsWithPlaceholders(Map<Integer, Integer> placeholderToItem)
	{
		ItemManager itemManager = mock(ItemManager.class);
		when(itemManager.getItemComposition(anyInt())).thenAnswer(call ->
		{
			ItemComposition composition = mock(ItemComposition.class);
			boolean placeholder = placeholderToItem.containsKey(call.<Integer>getArgument(0));
			when(composition.getPlaceholderTemplateId()).thenReturn(placeholder ? 14401 : -1);
			return composition;
		});
		when(itemManager.canonicalize(anyInt())).thenAnswer(call ->
			placeholderToItem.getOrDefault(call.<Integer>getArgument(0), call.<Integer>getArgument(0)));
		return itemManager;
	}

	private static ItemContainer holding(Item... items)
	{
		ItemContainer container = mock(ItemContainer.class);
		when(container.getItems()).thenReturn(items);
		return container;
	}

	@Test
	public void onlyItemsComingOrGoingCountAsAContainerChange()
	{
		OwnedItems owned = new OwnedItems(mock(ConfigManager.class), itemsWithPlaceholders(new HashMap<>()));
		int bow = 20997;
		int arrows = 11212;
		assertTrue(owned.onContainerChanged(InventoryID.WORN, holding(new Item(bow, 1), new Item(arrows, 100))));
		// Firing an arrow only shrinks the stack.
		assertFalse(owned.onContainerChanged(InventoryID.WORN, holding(new Item(bow, 1), new Item(arrows, 99))));
		assertFalse(owned.onContainerChanged(InventoryID.WORN, holding(new Item(bow, 1), new Item(arrows, 99))));
		// The last arrow fired.
		assertTrue(owned.onContainerChanged(InventoryID.WORN, holding(new Item(bow, 1))));
	}

	@Test
	public void bankPlaceholdersAreNotOwned()
	{
		int whip = ItemID.ABYSSAL_WHIP;
		int inquisitorHelm = 24419;
		int inquisitorHelmPlaceholder = 24420;
		int inquisitorMace = 24417;
		int macePlaceholder = 24418;
		Map<Integer, Integer> placeholders = new HashMap<>();
		placeholders.put(inquisitorHelmPlaceholder, inquisitorHelm);
		placeholders.put(macePlaceholder, inquisitorMace);
		OwnedItems owned = new OwnedItems(mock(ConfigManager.class), itemsWithPlaceholders(placeholders));

		owned.onContainerChanged(InventoryID.BANK, holding(
			new Item(whip, 1),
			// An empty placeholder, as the bank reports it.
			new Item(inquisitorHelmPlaceholder, 0),
			// A placeholder id is never owned, whatever quantity the container gives it.
			new Item(macePlaceholder, 1),
			new Item(-1, 0)));
		// Ownership is published once the bank's contents have held for two game ticks.
		owned.settle();
		owned.settle();

		assertTrue(owned.owns(whip));
		assertFalse(owned.owns(inquisitorHelm));
		assertFalse(owned.owns(inquisitorMace));
		assertEquals(Collections.singletonMap(whip, 1L), owned.bank);
		assertEquals(1, owned.count());
	}

	@Test
	public void itemsCarriedWornOrMarkedOwnedStayOwnedBesideTheirBankPlaceholder()
	{
		int helm = 24419;
		int helmPlaceholder = 24420;
		int mace = 24417;
		int macePlaceholder = 24418;
		int plateskirt = 24425;
		int plateskirtPlaceholder = 24426;
		Map<Integer, Integer> placeholders = new HashMap<>();
		placeholders.put(helmPlaceholder, helm);
		placeholders.put(macePlaceholder, mace);
		placeholders.put(plateskirtPlaceholder, plateskirt);
		OwnedItems owned = new OwnedItems(mock(ConfigManager.class), itemsWithPlaceholders(placeholders));

		// Each item has only a placeholder in the bank: the helm is carried, the mace worn, and the
		// plateskirt is marked owned by hand (e.g. in a STASH unit or the POH costume room).
		owned.onContainerChanged(InventoryID.BANK, holding(new Item(helmPlaceholder, 0),
			new Item(macePlaceholder, 0), new Item(plateskirtPlaceholder, 0)));
		owned.onContainerChanged(InventoryID.INV, holding(new Item(helm, 1)));
		owned.onContainerChanged(InventoryID.WORN, holding(new Item(mace, 1)));
		owned.setManual(plateskirt, true);

		for (int id : new int[]{helm, mace, plateskirt})
		{
			assertTrue("Owned beside its placeholder: " + id, owned.owns(id));
			assertTrue(owned.quantitySnapshot().get(id) > 0);
		}
		assertEquals(1L, (long) owned.quantitySnapshot().get(helm));
		assertTrue(owned.isWorn(mace));
		// Carried and worn items are owned in an Inventory + equipped only search too; manual entries aren't.
		assertTrue(owned.capture(SearchMode.INVENTORY_ONLY).getIds().contains(helm));
		assertTrue(owned.capture(SearchMode.INVENTORY_ONLY).getIds().contains(mace));
		assertFalse(owned.capture(SearchMode.INVENTORY_ONLY).getIds().contains(plateskirt));
		assertTrue(owned.bank.isEmpty());
	}

	@Test
	public void lootingBagAndCostumeRoomCountAsOwnedAndSurviveARestart()
	{
		int whip = ItemID.ABYSSAL_WHIP;
		int helm = 24419;
		ConfigManager config = savingConfig();
		OwnedItems owned = new OwnedItems(config, itemsWithPlaceholders(new HashMap<>()));
		owned.load();
		assertTrue(owned.getStoredLocations().isEmpty());

		assertTrue(owned.onContainerChanged(InventoryID.LOOTING_BAG, holding(new Item(whip, 1))));
		// The costume room may arrive flagged as another player's container, as Dude, Where's My Stuff? also handles.
		assertTrue(owned.onContainerChanged(InventoryID.POH_COSTUMES | 0x8000, holding(new Item(helm, 1), new Item(-1, 0))));
		owned.settle();
		owned.settle();
		assertTrue(owned.owns(whip));
		assertTrue(owned.owns(helm));
		assertEquals(Collections.singleton("Looting bag"), owned.locations(whip, Collections.emptyList()));
		assertEquals(Collections.singleton("POH: Costume room"), owned.locations(helm, Collections.emptyList()));
		assertEquals(2, owned.count());
		// Neither is carried: an Inventory + equipped only search can't use them.
		assertFalse(owned.capture(SearchMode.INVENTORY_ONLY).getIds().contains(whip));
		assertFalse(owned.capture(SearchMode.INVENTORY_ONLY).getIds().contains(helm));

		// The helm is taken out of the costume room and the room is seen empty.
		assertTrue(owned.onContainerChanged(InventoryID.POH_COSTUMES, holding()));
		assertFalse(owned.onContainerChanged(InventoryID.POH_COSTUMES, holding()));
		owned.settle();
		owned.settle();
		assertFalse(owned.owns(helm));

		// After a restart both are remembered: the bag's contents, and the room as seen (empty), not unknown.
		OwnedItems restarted = new OwnedItems(config, itemsWithPlaceholders(new HashMap<>()));
		restarted.load();
		assertTrue(restarted.owns(whip));
		assertEquals(Long.valueOf(1), restarted.quantitySnapshot().get(whip));
		assertFalse(restarted.owns(helm));
		assertTrue(restarted.storage.containsKey(InventoryID.POH_COSTUMES));
		assertEquals(1, restarted.getStoredLocations().size());
		// The room is remembered as seen empty, so seeing it empty again changes nothing.
		assertFalse(restarted.onContainerChanged(InventoryID.POH_COSTUMES, holding()));
	}

	@Test
	public void storageSeenHereReplacesDudeWheresMyStuffsCopyOfIt()
	{
		int whip = ItemID.ABYSSAL_WHIP;
		int helm = 24419;
		int spice = 2007;
		int stashed = 10366;
		OwnedItems owned = new OwnedItems(mock(ConfigManager.class), itemsWithPlaceholders(new HashMap<>()));
		owned.setStoredLocations(Arrays.asList(
			new StoredLocation("carryable", "Looting Bag", Collections.singletonMap(whip, 1L)),
			new StoredLocation("poh", "Armour Case", Collections.singletonMap(helm, 1L)),
			new StoredLocation("poh", "Spice Rack", Collections.singletonMap(spice, 4L)),
			new StoredLocation("stash", "Falador Party Room", Collections.singletonMap(stashed, 1L))), true);
		owned.rebuild();
		// Not yet seen here: DWMS's copies are all that is known, so they count.
		assertEquals(4, owned.getStoredLocations().size());
		assertTrue(owned.owns(whip));
		assertTrue(owned.owns(helm));

		owned.onContainerChanged(InventoryID.LOOTING_BAG, holding(new Item(whip, 1)));
		owned.onContainerChanged(InventoryID.POH_COSTUMES, holding(new Item(helm, 1)));
		owned.rebuild();
		// The same storage is counted once, from the copy read here.
		assertEquals(Long.valueOf(1), owned.quantitySnapshot().get(whip));
		assertEquals(Long.valueOf(1), owned.quantitySnapshot().get(helm));
		assertEquals(Collections.singleton("Looting bag"), owned.locations(whip, Collections.emptyList()));
		assertEquals(Collections.singleton("POH: Costume room"), owned.locations(helm, Collections.emptyList()));
		List<String> names = new ArrayList<>();
		owned.getStoredLocations().forEach(location -> names.add(location.displayName()));
		// The spice rack isn't in the costume room's container, and STASH units aren't read here.
		assertEquals(Arrays.asList("Looting bag", "POH: Costume room", "POH: Spice Rack", "STASH: Falador Party Room"), names);
		assertEquals(Long.valueOf(4), owned.quantitySnapshot().get(spice));
		assertEquals(4, owned.count());

		// An emptied bag seen here outranks DWMS's older copy holding the whip.
		owned.onContainerChanged(InventoryID.LOOTING_BAG, holding());
		owned.rebuild();
		assertFalse(owned.owns(whip));
		assertEquals(3, owned.getStoredLocations().size());
	}

	@Test
	public void potionStorageCountsAsOwnedButNotCarriedAndPersists()
	{
		int prayerPotion = 2434; // Prayer potion(4)
		ConfigManager config = savingConfig();
		ItemManager items = itemsWithPlaceholders(new HashMap<>());
		when(items.canonicalize(prayerPotion)).thenReturn(prayerPotion);
		OwnedItems owned = new OwnedItems(config, items);
		owned.load();
		assertFalse(owned.isPotionStorageKnown());

		owned.setPotionStorage(Collections.singletonMap(prayerPotion, 3L));
		assertFalse(owned.owns(prayerPotion));
		assertFalse(owned.settle());
		assertTrue(owned.settle());
		assertTrue(owned.isPotionStorageKnown());
		assertTrue(owned.owns(prayerPotion));
		assertEquals(Long.valueOf(3L), owned.quantitySnapshot().get(prayerPotion));
		assertEquals(Collections.singleton("Potion storage"), owned.locations(prayerPotion, Collections.emptyList()));
		// Potion storage is owned storage, not carried equipment/inventory.
		assertFalse(owned.capture(SearchMode.INVENTORY_ONLY).getIds().contains(prayerPotion));
		assertFalse(owned.capture(SearchMode.INVENTORY_ONLY).getQuantities().containsKey(prayerPotion));

		OwnedItems restarted = new OwnedItems(config, items);
		restarted.load();
		assertTrue(restarted.isPotionStorageKnown());
		assertTrue(restarted.owns(prayerPotion));
		assertEquals(Long.valueOf(3L), restarted.quantitySnapshot().get(prayerPotion));
	}

	@Test
	public void emptyPotionStorageIsKnownButNotReportedAsALocation()
	{
		ItemManager items = itemsWithPlaceholders(new HashMap<>());
		OwnedItems owned = new OwnedItems(mock(ConfigManager.class), items);
		assertFalse(owned.anyKnown());
		owned.setPotionStorage(Collections.emptyMap());
		assertTrue(owned.isPotionStorageKnown());
		assertTrue(owned.anyKnown());
		assertTrue(owned.getStoredLocations().isEmpty());
	}

	@Test
	public void storedPotionsSettleWithGearAndReplaceEvenAStaleExternalCopy()
	{
		int brew = ItemID._4DOSEPOTIONOFSARADOMIN, whip = ItemID.ABYSSAL_WHIP;
		var config = savingConfig();
		var owned = new OwnedItems(config, itemsWithPlaceholders(new HashMap<>()));
		owned.setStoredLocations(List.of(new StoredLocation("world", "Potion Storage", Map.of(brew, 99L))), true);
		owned.onContainerChanged(InventoryID.INV, holding(new Item(whip, 1)));
		owned.setPotionStorage(Map.of(brew, 2L));
		assertFalse(owned.settle());
		assertFalse(owned.owns(whip));
		owned.setPotionStorage(Map.of(brew, 2L));
		assertTrue(owned.settle());
		assertTrue(owned.owns(whip));
		assertEquals(Long.valueOf(2), owned.quantitySnapshot().get(brew));
		org.mockito.Mockito.verify(config).setRSProfileConfiguration(anyString(),
			org.mockito.Mockito.eq("ownedPotionStorage"), any());
		// A transfer with inventory one tick ahead must never publish four bottles.
		owned.onContainerChanged(InventoryID.INV, holding(new Item(whip, 1), new Item(brew, 2)));
		assertFalse(owned.settle());
		owned.setPotionStorage(Map.of());
		owned.settle();
		owned.settle();
		assertEquals(Long.valueOf(2), owned.quantitySnapshot().get(brew));
		assertEquals(Set.of("Inventory"), owned.locations(brew, List.of()));
		assertTrue(owned.getStoredLocations().isEmpty());
	}

	/** A ConfigManager whose profile settings are kept in memory, like a saved RuneScape profile. */
	private static ConfigManager savingConfig()
	{
		Map<String, String> saved = new HashMap<>();
		ConfigManager config = mock(ConfigManager.class);
		doAnswer(call -> saved.put(call.getArgument(1), String.valueOf((Object) call.getArgument(2))))
			.when(config).setRSProfileConfiguration(anyString(), anyString(), any());
		when(config.getRSProfileConfiguration(anyString(), anyString())).thenAnswer(call -> saved.get(call.<String>getArgument(1)));
		return config;
	}
}
