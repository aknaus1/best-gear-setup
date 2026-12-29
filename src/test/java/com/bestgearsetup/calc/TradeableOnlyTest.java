package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.ItemCosts;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Monsters;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.SampleShops;
import com.bestgearsetup.data.ShopStock;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import com.google.gson.Gson;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** Tradeable only: Best in slot leaves out earned untradeables but keeps gear bought through tradable parts. */
public class TradeableOnlyTest
{
	private static final Gson GSON = RuneLiteAPI.GSON;
	private static Game data;
	private static Context ctx;
	private static Gear whip;
	private static Gear fireCape;
	private static Gear trident;

	@BeforeClass
	public static void load() throws Exception
	{
		data = WikiData.get(GSON).gameData(GSON);
		Monster target = Monsters.get(GSON).monster(data.searchMonsterGroups("vorkath", 1, true).get(0).getPrimary().getName());
		ctx = TestFactories.combatContext(target, Levels.maxed(), false, true, TestData.piety());
		whip = data.getItem(Slot.WEAPON, 4151);
		fireCape = data.getItem(Slot.CAPE, 6570);
		trident = data.getItem(Slot.WEAPON, 11907);
		assertNotNull(whip);
		assertNotNull(fireCape);
		assertNotNull(trident);
		assertFalse(fireCape.isTradeable());
		assertFalse(trident.isTradeable());
		assertTrue("Charged trident is bought through its parts", ItemCosts.hasTradableComponents(trident.getId()));
	}

	private static Access access(SearchMode mode, boolean tradeableOnly, ShopStock shops, Set<Integer> owned)
	{
		Limits settings = Limits.builder().mode(mode).budget(Long.MAX_VALUE).tradeableOnly(tradeableOnly).shopStock(shops)
			.antifire(Antifire.SUPER).protectMagic(false).spellbooks(Collections.singleton("standard")).build();
		return Optimizers.of(data, ctx, settings, owned::contains, item -> 1_000L).getAccess();
	}

	@Test
	public void bestInSlotKeepsOnlyGearThatCanBeBought()
	{
		Access plain = access(SearchMode.UNLIMITED, false, null, Collections.emptySet());
		assertTrue(plain.available(fireCape));

		Access tradeable = access(SearchMode.UNLIMITED, true, null, Collections.emptySet());
		assertTrue(tradeable.available(whip));
		assertTrue(tradeable.available(trident));
		assertFalse(tradeable.available(fireCape));
		assertEquals("you don't own it and it can't be bought (Tradeable only)", tradeable.unusableReason(fireCape));
		// Avernic defenders need a dragon defender, not just the hilt; the bonecrusher necklace a diary reward; the
		// charged ring an earned imbue; (bh) gear Bounty Hunter points; emberlight an Arclight; a magma helm a
		// Zulrah mutagen; a black dragon hunter crossbow a boss head; Gauntlet crystal armour Gauntlet materials.
		for (int earned : new int[]{22322, 27550, 27552, 22986, 20657, 27853, 27857, 27859, 27861, 29589, 13197, 25918, 23890})
		{
			Gear item = data.findItem(earned);
			assertNotNull(item);
			assertFalse(item.getName(), tradeable.available(item));
			assertFalse(item.getName(), access(SearchMode.BUDGET, false, null, Collections.emptySet()).available(item));
		}
		// Untradeables the player owns stay.
		assertTrue(access(SearchMode.UNLIMITED, true, null, Collections.singleton(6570)).available(fireCape));
	}

	@Test
	public void upgradesCostOnlyThePartsToBuy()
	{
		assertEquals(Map.of(22477, 1L), ItemCosts.components(22322));
		assertEquals(Map.of(22988, 1L, 22111, 1L), ItemCosts.components(22986));
		assertEquals(Map.of(20143, 1L), ItemCosts.components(19722));
		for (int upgrade : new int[]{22322, 22986, 19722})
			for (int base : OwnershipRules.upgradeBases(upgrade))
				assertFalse(upgrade + " counts its base " + base, ItemCosts.components(upgrade).containsKey(base));
	}

	@Test
	public void anOwnedEarnedBaseLetsTheUpgradeBeBought()
	{
		Gear avernic = data.findItem(22322);
		Gear ghommal = data.findItem(27552);
		Gear emberlight = data.findItem(29589);
		Set<Integer> bases = Set.of(12954, 19675);
		for (SearchMode mode : new SearchMode[]{SearchMode.UNLIMITED, SearchMode.BUDGET})
		{
			boolean tradeableOnly = mode == SearchMode.UNLIMITED;
			Access owner = access(mode, tradeableOnly, null, bases);
			assertTrue(mode + ": hilt on an owned dragon defender", owner.available(avernic));
			// An Arclight also needs untradeable ancient shards to infuse, so emberlight still needs owning.
			assertFalse(mode + ": emberlight", owner.available(emberlight));
			// Ghommal's defenders also need Combat Achievements: owning the dragon defender isn't enough.
			assertFalse(mode.name(), owner.available(ghommal));
			assertFalse(mode.name(), access(mode, tradeableOnly, null, Collections.emptySet()).available(avernic));
		}
		// A trimmed or locked dragon defender reverts to the plain one.
		for (int variant : new int[]{19722, 24143, 27008})
			assertTrue(access(SearchMode.BUDGET, false, null, Set.of(variant)).available(avernic));
		// Shops don't sell hilts: No GE still needs the defender itself.
		assertFalse(access(SearchMode.BUDGET, false, SampleShops.get(), bases).available(avernic));
	}

	@Test
	public void anUnpricedUpgradeSaysItHasNoPrice()
	{
		Gear avernic = data.findItem(22322);
		Set<Integer> defender = Set.of(12954);
		for (SearchMode mode : new SearchMode[]{SearchMode.UNLIMITED, SearchMode.BUDGET})
		{
			Limits settings = Limits.builder().mode(mode).budget(Long.MAX_VALUE).tradeableOnly(mode == SearchMode.UNLIMITED)
				.antifire(Antifire.SUPER).protectMagic(false).spellbooks(Collections.singleton("standard")).build();
			Access unpriced = Optimizers.of(data, ctx, settings, defender::contains, item -> ItemCosts.UNKNOWN).getAccess();
			assertFalse(mode.name(), unpriced.available(avernic));
			assertEquals(mode.name(), "it has no current Grand Exchange price", unpriced.unusableReason(avernic));
		}
		assertEquals("it's untradeable and you don't own it",
			access(SearchMode.BUDGET, false, null, Collections.emptySet()).unusableReason(avernic));
	}

	@Test
	public void cosmeticsOfEarnedGearStayEarned()
	{
		Game expanded = data.withMonsters(GSON, data.getMonsters());
		expanded.addVariantItems(GSON, id -> "variant " + id, id -> false);
		Gear trimmed = expanded.getItem(Slot.SHIELD, 19722);
		assertNotNull("dragon defender (t)", trimmed);
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED).tradeableOnly(true)
			.antifire(Antifire.SUPER).protectMagic(false).spellbooks(Collections.singleton("standard")).build();
		Access tradeable = Optimizers.of(expanded, ctx, settings, id -> false, item -> 1_000L).getAccess();
		assertFalse(tradeable.available(trimmed));
		// A dragon defender alone never grants its trimmed decoration.
		Set<Integer> defender = Collections.singleton(12954);
		Access owner = Optimizers.of(expanded, ctx, settings, defender::contains, item -> 1_000L).getAccess();
		assertFalse(owner.available(trimmed));
		for (Gear item : expanded.allItems())
			if (item.isEarnedCosmetic())
				assertFalse(item.getName(), owner.available(item));
		for (Gear item : expanded.allItems())
		{
			Gear source = data.findItem(item.getId());
			if (source == null && item.isEarnedCosmetic() && OwnershipRules.upgradeBases(item.getId()).isEmpty())
				assertFalse(item.getName(), tradeable.available(item));
		}
		// Raid ornaments need a kit only the raid gives, though the staff itself is bought through its parts.
		Gear holy = expanded.findItem(25731);
		assertNotNull(holy);
		assertFalse(tradeable.available(holy));
		assertTrue(tradeable.available(expanded.findItem(22323)));
	}

	@Test
	public void unrestrictedSearchRequiresTheDecorationOrMatchingHilt()
	{
		Gear five = data.findItem(27550);
		Gear six = data.findItem(27552);
		Access plain = access(SearchMode.UNLIMITED, false, null, Set.of());
		assertTrue(plain.usable(data.findItem(22322)));
		assertFalse(plain.usable(five));
		assertFalse(plain.equipmentAllowed(six));
		assertFalse(plain.usable(data.findItem(27253)));
		assertTrue(plain.usable(data.findItem(27251)));
		assertTrue(access(SearchMode.UNLIMITED, false, null, Set.of(25934)).usable(five));
		assertFalse(access(SearchMode.UNLIMITED, false, null, Set.of(25934)).usable(six));
		assertTrue(access(SearchMode.UNLIMITED, false, null, Set.of(25936)).usable(six));
		assertFalse(access(SearchMode.UNLIMITED, true, null, Set.of(25936)).usable(six));
		assertTrue(access(SearchMode.UNLIMITED, true, null, Set.of(27552)).usable(six));
		assertEquals(70, six.getAttackReq());
		assertEquals(70, five.getDefenceReq());
		Game expanded = data.withMonsters(GSON, data.getMonsters());
		expanded.addVariantItems(GSON, id -> "variant " + id, id -> false);
		for (int id : new int[]{19722, 20366, 24666, 25731, 27246, 27553, 33335})
		{
			Gear copy = expanded.findItem(id);
			assertNotNull("variant " + id, copy);
			assertTrue(copy.getName(), copy.isKitted());
			assertFalse(plain.equipmentAllowed(copy));
			assertTrue(access(SearchMode.UNLIMITED, false, null, Set.of(id)).equipmentAllowed(copy));
		}
	}

	@Test
	public void ownedDecorationsStillRequireBaseLevels()
	{
		for (int id : new int[]{12419, 12420, 12421, 12457, 12458, 12459})
		{
			assertEquals(25, data.findItem(id).getDefenceReq());
			assertEquals(50, data.findItem(id).getMagicReq());
		}
		assertEquals(70, data.findItem(25918).getRangedReq());
	}

	@Test
	public void matchingHiltChoosesOnlyItsDefenderInTheFinishedSetup()
	{
		Game subset = TestData.gameData(List.of(whip, data.findItem(22322), data.findItem(27550),
			data.findItem(27552)), List.of());
		Context fight = TestFactories.combatContext(TestData.monster(100, 20), Levels.maxed(), false, true, TestData.piety());
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED).spellbooks(Set.of()).build();
		for (int[] pair : new int[][]{{25926, 22322}, {25932, 22322}, {25934, 27550}, {25936, 27552}})
		{
			Set<Integer> owned = OwnedItems.expand(Set.of(pair[0]));
			Optimizer optimizer = Optimizers.of(subset, fight, settings, owned::contains, item -> 1000L);
			Setup result = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
			assertEquals(pair[1], result.getLoadout().get(Slot.SHIELD).getId());
		}
	}

	@Test
	public void zulrahMeleeRespectsRancourHitpointsAndOwnership() throws Exception
	{
		Monster zulrah = Monsters.get(GSON).monster(data.searchMonsterGroups("zulrah", 1, true).get(0).getPrimary().getName());
		assertTrue(data.findItem(29801).isTradeable());
		for (int hp : new int[]{89, 90})
		{
			Levels levels = new Levels(99, 99, 99, 99, 99, 99, hp, 99);
			assertEquals(hp >= 90, levels.canEquip(data.findItem(29804)));
			Context fight = TestFactories.combatContext(zulrah, levels, false, true, TestData.piety());
			for (boolean tradeable : new boolean[]{false, true})
			{
				Limits settings = Limits.builder().mode(SearchMode.UNLIMITED).tradeableOnly(tradeable)
					.spellbooks(Set.of("standard")).build();
				TargetSearch search = new TargetSearch(settings, s -> Optimizers.of(data, fight, s, id -> false, item -> 1000L));
				for (Style.Type type : new Style.Type[]{Style.Type.STAB, Style.Type.SLASH})
				{
					Gear neck = search.search(type, () -> false, done -> { }).get(0).getLoadout().get(Slot.NECK);
					assertEquals(type + " at " + hp + " HP, Tradeable only " + tradeable, hp >= 90 ? 29801 : 19553, neck.getId());
				}
			}
		}
	}

	@Test
	public void searchesStillFindSetupsWithoutUntradeables()
	{
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED).tradeableOnly(true)
			.antifire(Antifire.SUPER).protectMagic(false).spellbooks(Collections.singleton("standard")).build();
		Optimizer optimizer = Optimizers.of(data, ctx, settings, id -> false, item -> 1_000L);
		for (Combat cls : Combat.values())
		{
			for (Setup r : optimizer.optimize(cls, () -> false, done -> { }))
			{
				for (Slot slot : Slot.values())
				{
					Gear item = r.getLoadout().get(slot);
					assertTrue(cls + ": " + (item == null ? "" : item.getName()), item == null || optimizer.getAccess().available(item));
				}
			}
		}
	}

	@Test
	public void noGeTakesOverInBestInSlot()
	{
		Access shops = access(SearchMode.UNLIMITED, true, SampleShops.get(), Collections.emptySet());
		assertFalse(shops.available(whip));
		assertNull(shops.unusableReason(data.getItem(Slot.BODY, 8839)));
	}
}
