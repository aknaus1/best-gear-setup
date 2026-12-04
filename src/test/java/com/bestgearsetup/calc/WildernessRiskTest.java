package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.gameData;
import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.ItemCosts;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Slot;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

public class WildernessRiskTest
{
	/** Main code gets the client's Gson in startUp; tests use the same instance. */
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	private final Gear sword = weapon(1, "sword", "sword", 4, "slash,slash,aggressive");
	private final Gear cheapHelm = item(2, "cheap helm", Slot.HEAD);
	private final Gear expensiveHelm = item(3, "expensive helm", Slot.HEAD);
	private final Gear ring = item(4, "expensive ring", Slot.RING);
	private final Gear boots = item(5, "expensive boots", Slot.FEET);

	public WildernessRiskTest()
	{
		sword.setMeleeStr(50);
		sword.setSlashBonus(50);
		sword.setPrice(10);
		cheapHelm.setMeleeStr(6);
		cheapHelm.setPrice(999);
		expensiveHelm.setMeleeStr(20);
		expensiveHelm.setPrice(1_000);
		ring.setMeleeStr(40);
		ring.setPrice(2_000);
		boots.setPrayerBonus(10);
		boots.setPrice(2_000);
	}

	private Limits.LimitsBuilder settings()
	{
		return Limits.builder().mode(SearchMode.UNLIMITED).spellbooks(Collections.emptySet())
			.wildernessRiskLimited(true).maxExpensiveItems(1).expensiveItemThreshold(1_000)
			.resultsPerClass(10);
	}

	private Optimizer optimizer(Limits settings, boolean owned)
	{
		Context context = new Context(monster(1, 0), Levels.maxed(), false,
			99, 99, 99, 99, null, false);
		return com.bestgearsetup.calc.Optimizers.of(gameData(Arrays.asList(sword, cheapHelm, expensiveHelm, ring, boots),
			Collections.emptyList()), context, settings, id -> owned, Gear::getPrice);
	}

	private Setup best(Optimizer optimizer)
	{
		List<Setup> results = optimizer.optimize(Combat.MELEE, () -> false, done -> { });
		assertFalse(results.isEmpty());
		return results.get(0);
	}

	@Test
	public void ownedUpgradesDoNotPruneCheapAlternativesAndPairsReallocateAllowance()
	{
		for (SearchMode mode : SearchMode.values())
		{
			Optimizer optimizer = optimizer(settings().mode(mode).budget(0).build(), true);
			Setup result = best(optimizer);
			assertEquals(cheapHelm, result.getLoadout().get(Slot.HEAD));
			assertEquals(ring, result.getLoadout().get(Slot.RING));
			assertEquals(1, optimizer.getAccess().expensiveItemCount(result.getLoadout()));
			assertEquals(0, result.getBuyCost());
		}
	}

	@Test
	public void riskIsValuedAtItsOwnPricesWhereTheSearchBuysAtOthers()
	{
		// As No GE does: the helm and ring cost nothing to buy (e.g. Tokkul), but the killer gets their GE value.
		Context context = new Context(monster(1, 0), Levels.maxed(), false, 99, 99, 99, 99, null, false);
		Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(gameData(Arrays.asList(sword, cheapHelm, expensiveHelm, ring,
			boots), Collections.emptyList()), context, settings().maxExpensiveItems(0).build(), id -> false, item -> 0);
		optimizer.getAccess().setRiskPriceFn(Gear::getPrice);
		Setup result = best(optimizer);
		assertEquals(cheapHelm, result.getLoadout().get(Slot.HEAD));
		assertNull(result.getLoadout().get(Slot.RING));
	}

	@Test
	public void zeroLimitAllowsOnlyCheapEquipment()
	{
		Optimizer optimizer = optimizer(settings().maxExpensiveItems(0).build(), false);
		Setup result = best(optimizer);
		assertEquals(cheapHelm, result.getLoadout().get(Slot.HEAD));
		assertEquals(0, optimizer.getAccess().expensiveItemCount(result.getLoadout()));
	}

	@Test
	public void disabledLimitAndLargerAllowanceRetainBothUpgrades()
	{
		for (Limits config : Arrays.asList(settings().wildernessRiskLimited(false).build(),
			settings().maxExpensiveItems(2).build()))
		{
			Setup result = best(optimizer(config, true));
			assertEquals(expensiveHelm, result.getLoadout().get(Slot.HEAD));
			assertEquals(ring, result.getLoadout().get(Slot.RING));
		}
	}

	@Test
	public void fillAndForcedFillCannotExceedTheLimit()
	{
		for (Map<Slot, Lock> locks : Arrays.asList(Collections.<Slot, Lock>emptyMap(),
			Collections.singletonMap(Slot.FEET, Lock.fill())))
		{
			Optimizer optimizer = optimizer(settings().fillMode(FillMode.PRAYER).locks(locks).build(), true);
			Setup result = best(optimizer);
			assertEquals(1, optimizer.getAccess().expensiveItemCount(result.getLoadout()));
			assertNull(result.getLoadout().get(Slot.FEET));
		}
	}

	@Test
	public void conflictingLocksLeaveNoSetup()
	{
		Map<Slot, Lock> locks = new EnumMap<>(Slot.class);
		locks.put(Slot.HEAD, Lock.item(expensiveHelm.getId()));
		locks.put(Slot.RING, Lock.item(ring.getId()));
		assertTrue(optimizer(settings().locks(locks).build(), true)
			.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
	}

	@Test
	public void zeroAllowanceRejectsExpensiveWeaponsEvenWhenOwned()
	{
		sword.setPrice(1_000);
		assertTrue(optimizer(settings().maxExpensiveItems(0).build(), true)
			.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
	}

	@Test
	public void setBonusSeedsCannotBypassTheCap()
	{
		Gear head = item(11665, "void melee helm", Slot.HEAD);
		Gear body = item(8839, "void knight top", Slot.BODY);
		Gear legs = item(8840, "void knight robe", Slot.LEGS);
		Gear hands = item(8842, "void knight gloves", Slot.HANDS);
		for (Gear item : Arrays.asList(head, body, legs, hands))
		{
			item.setPrice(1_000);
		}
		Context context = new Context(monster(1, 0), Levels.maxed(), false,
			99, 99, 99, 99, null, false);
		Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(gameData(Arrays.asList(sword, head, body, legs, hands),
			Collections.emptyList()), context, settings().build(), id -> true, Gear::getPrice);
		for (Setup result : optimizer.optimize(Combat.MELEE, () -> false, done -> { }))
		{
			assertTrue(optimizer.getAccess().expensiveItemCount(result.getLoadout()) <= 1);
		}
		assertFalse(optimizer.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
	}

	@Test
	public void unknownPricesCountAsExpensiveAndTheThresholdIsInclusive()
	{
		expensiveHelm.setPrice(ItemCosts.UNKNOWN);
		Optimizer optimizer = optimizer(settings().build(), true);
		Outfit loadout = new Outfit();
		loadout.set(Slot.HEAD, expensiveHelm);
		loadout.set(Slot.RING, ring);
		loadout.set(Slot.WEAPON, sword);
		loadout.set(Slot.BODY, cheapHelm);
		assertEquals(2, optimizer.getAccess().expensiveItemCount(loadout));
		Setup result = best(optimizer(settings().maxExpensiveItems(0).build(), true));
		assertEquals(cheapHelm, result.getLoadout().get(Slot.HEAD));
		expensiveHelm.setPrice(1_000);
		assertEquals(2, optimizer(settings().build(), false).getAccess().expensiveItemCount(loadout));
	}

	@Test
	public void freeBreakableUntradeablesCountTheirRepairFee()
	{
		Gear fireCape = item(6570, "fire cape", Slot.CAPE);
		fireCape.setMeleeStr(4);
		fireCape.setPrice(0);
		Context context = new Context(monster(1, 0), Levels.maxed(), false,
			99, 99, 99, 99, null, false);
		Limits limit = settings().expensiveItemThreshold(100_000).build();
		Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(gameData(Arrays.asList(sword, cheapHelm, expensiveHelm, fireCape),
			Collections.emptyList()), context, limit, id -> true, Gear::getPrice);
		Outfit loadout = new Outfit();
		loadout.set(Slot.CAPE, fireCape);
		assertEquals("A 150k repair fee reaches the 100k threshold", 1, optimizer.getAccess().expensiveItemCount(loadout));
		expensiveHelm.setPrice(100_000);
		Setup result = best(optimizer);
		assertEquals(1, optimizer.getAccess().expensiveItemCount(result.getLoadout()));
		assertEquals(expensiveHelm, result.getLoadout().get(Slot.HEAD));
		assertNull("The stronger helm takes the only allowance, so the cape can't join it",
			result.getLoadout().get(Slot.CAPE));
	}

	@Test
	public void budgetAndRiskAreIndependentConstraints()
	{
		Optimizer optimizer = optimizer(settings().mode(SearchMode.BUDGET).budget(1_009).build(), false);
		Setup result = best(optimizer);
		assertTrue(result.getBuyCost() <= 1_009);
		assertEquals(cheapHelm, result.getLoadout().get(Slot.HEAD));
		assertEquals(0, optimizer.getAccess().expensiveItemCount(result.getLoadout()));
	}

	/** Owned gear below the expensive threshold, so only the total cap on what dying loses tells the items apart. */
	private Optimizer totalCapOptimizer(int kept, long cap, Gear... items)
	{
		Context context = new Context(monster(1, 0), Levels.maxed(), false,
			99, 99, 99, 99, null, false);
		Limits limit = settings().maxExpensiveItems(kept).expensiveItemThreshold(1_000_000).maxTotalRisk(cap)
			.build();
		return com.bestgearsetup.calc.Optimizers.of(gameData(Arrays.asList(items), Collections.emptyList()), context,
			limit, id -> true, Gear::getPrice);
	}

	@Test
	public void lostOnDeathSkipsTheMostValuableKeptItemsAndCountsSpecItemsOnce()
	{
		expensiveHelm.setPrice(900);
		ring.setPrice(800);
		boots.setPrice(100);
		Outfit worn = new Outfit();
		worn.set(Slot.WEAPON, sword);
		worn.set(Slot.HEAD, expensiveHelm);
		worn.set(Slot.RING, ring);
		assertEquals(810, totalCapOptimizer(1, 0, sword).getAccess().lostOnDeath(worn));
		assertEquals(1_710, totalCapOptimizer(0, 0, sword).getAccess().lostOnDeath(worn));
		assertEquals(0, totalCapOptimizer(3, 0, sword).getAccess().lostOnDeath(worn));
		Outfit held = new Outfit();
		held.set(Slot.WEAPON, sword);
		held.set(Slot.FEET, boots);
		assertEquals("The shared weapon is risked once", 910, totalCapOptimizer(1, 0, sword).getAccess().lostOnDeath(worn, held));
		Gear fireCape = item(6570, "fire cape", Slot.CAPE);
		fireCape.setPrice(0);
		worn.set(Slot.CAPE, fireCape);
		assertEquals("The fire cape's 150k repair fee makes it the kept item", 1_710,
			totalCapOptimizer(1, 0, sword).getAccess().lostOnDeath(worn));
		ring.setPrice(ItemCosts.UNKNOWN);
		assertEquals("An unknown value is kept first", 150_910, totalCapOptimizer(1, 0, sword).getAccess().lostOnDeath(worn));
		assertEquals(Long.MAX_VALUE, totalCapOptimizer(0, 0, sword).getAccess().lostOnDeath(worn));
	}

	@Test
	public void totalCapTradesStrongItemsForCheaperOnes()
	{
		expensiveHelm.setPrice(900);
		ring.setPrice(800);
		cheapHelm.setPrice(100);
		Gear[] items = {sword, cheapHelm, expensiveHelm, ring};
		Setup uncapped = best(totalCapOptimizer(1, 0, items));
		assertEquals(expensiveHelm, uncapped.getLoadout().get(Slot.HEAD));
		assertEquals(ring, uncapped.getLoadout().get(Slot.RING));
		// The ring is kept; the cheaper helm and the sword lose 110 together, where the stronger helm would lose 910.
		Optimizer optimizer = totalCapOptimizer(1, 200, items);
		Setup result = best(optimizer);
		assertEquals(cheapHelm, result.getLoadout().get(Slot.HEAD));
		assertEquals(ring, result.getLoadout().get(Slot.RING));
		assertEquals(110, optimizer.getAccess().lostOnDeath(result.getLoadout()));
		// Under 100 only one item beside the sword fits: the ring, kept, beats either helm.
		optimizer = totalCapOptimizer(1, 100, items);
		result = best(optimizer);
		assertNull(result.getLoadout().get(Slot.HEAD));
		assertEquals(ring, result.getLoadout().get(Slot.RING));
		for (Setup setup : optimizer.optimize(Combat.MELEE, () -> false, done -> { }))
		{
			assertTrue(optimizer.getAccess().lostOnDeath(setup.getLoadout()) <= 100);
		}
	}

	@Test
	public void totalCapWithNothingKeptRejectsADearWeapon()
	{
		assertTrue(totalCapOptimizer(0, 5, sword, cheapHelm).optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		cheapHelm.setPrice(100);
		Setup result = best(totalCapOptimizer(0, 10, sword, cheapHelm));
		assertEquals(sword, result.getLoadout().getWeapon());
		assertNull(result.getLoadout().get(Slot.HEAD));
	}

	@Test
	public void ammunitionCountsPerEquippedItemAndLoadedAmmoIsExcluded()
	{
		Optimizer optimizer = optimizer(settings().ammoCount(10_000).build(), true);
		Outfit loadout = new Outfit();
		loadout.set(Slot.AMMO, cheapHelm);
		loadout.setLoadedAmmo(ring);
		assertEquals(0, optimizer.getAccess().expensiveItemCount(loadout));
		loadout.set(Slot.AMMO, ring);
		assertEquals(1, optimizer.getAccess().expensiveItemCount(loadout));
	}
}
