package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.piety;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.EquipmentRequirements;
import com.bestgearsetup.data.EquipmentRequirementsTest;
import com.bestgearsetup.data.Game;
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

public class EquipmentFiltersTest
{
	/** Main code gets the client's Gson in startUp; tests use the same instance. */
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	private final Gear sword = weapon(4151, "sword", "slash sword", 4, "slash,slash,aggressive");

	public EquipmentFiltersTest()
	{
		sword.setSlashBonus(80);
		sword.setMeleeStr(80);
	}

	private List<Setup> run(Limits.LimitsBuilder builder, Gear... gear)
	{
		Game data = TestData.gameData(Arrays.asList(gear), Collections.emptyList());
		Context ctx = TestFactories.combatContext(monster(100, 20), Levels.maxed(), false, true, piety());
		Limits settings = builder.mode(SearchMode.UNLIMITED)
			.spellbooks(Collections.singleton("standard")).resultsPerClass(1).build();
		// Even owned equipment must obey category filters.
		return com.bestgearsetup.calc.Optimizers.of(data, ctx, settings, id -> true, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { });
	}

	@Test
	public void bountyHunterIsExcludedByDefaultAndCanBeEnabled()
	{
		Gear bh = weapon(24617, "vesta's blighted longsword", "slash sword", 4, "slash,slash,aggressive");
		bh.setSlashBonus(150);
		bh.setMeleeStr(150);
		assertEquals(sword, run(Limits.builder(), sword, bh).get(0).getLoadout().getWeapon());
		assertEquals(bh, run(Limits.builder().bountyHunterItems(true), sword, bh)
			.get(0).getLoadout().getWeapon());
	}

	@Test
	public void dmmBetaAndMembersFiltersAreIndependent()
	{
		Gear dmm = item(22616, "vesta's chainbody (dmm)", Slot.BODY);
		Gear beta = item(99901, "test helm (beta)", Slot.HEAD);
		Gear members = item(6737, "berserker ring", Slot.RING);
		dmm.setMeleeStr(10);
		beta.setMeleeStr(10);
		members.setMeleeStr(10);
		members.setMembers(true);
		Setup defaults = run(Limits.builder(), sword, dmm, beta, members).get(0);
		assertNull(defaults.getLoadout().get(Slot.BODY));
		assertNull(defaults.getLoadout().get(Slot.HEAD));
		assertEquals(members, defaults.getLoadout().get(Slot.RING));
		Setup enabled = run(Limits.builder().dmmItems(true).betaItems(true).membersItems(false),
			sword, dmm, beta, members).get(0);
		assertEquals(dmm, enabled.getLoadout().get(Slot.BODY));
		assertEquals(beta, enabled.getLoadout().get(Slot.HEAD));
		assertNull(enabled.getLoadout().get(Slot.RING));
	}

	@Test
	public void disabledCategoryCannotBypassFiltersThroughWeaponLock()
	{
		Gear bh = weapon(24617, "vesta's blighted longsword", "slash sword", 4, "slash,slash,aggressive");
		Map<Slot, Lock> locks = Collections.singletonMap(Slot.WEAPON, Lock.item(bh.getId()));
		assertTrue(run(Limits.builder().locks(locks), sword, bh).isEmpty());
		assertEquals(bh, run(Limits.builder().bountyHunterItems(true).locks(locks), sword, bh)
			.get(0).getLoadout().getWeapon());
	}

	@Test
	public void disabledCategoryCannotBypassFiltersThroughArmourLock()
	{
		Gear dmm = item(22616, "vesta's chainbody (dmm)", Slot.BODY);
		dmm.setMeleeStr(10);
		Map<Slot, Lock> locks = new EnumMap<>(Slot.class);
		locks.put(Slot.BODY, Lock.item(dmm.getId()));
		assertNull(run(Limits.builder().locks(locks), sword, dmm).get(0).getLoadout().get(Slot.BODY));
		assertEquals(dmm, run(Limits.builder().dmmItems(true).locks(locks), sword, dmm)
			.get(0).getLoadout().get(Slot.BODY));
	}

	@Test
	public void ownedAndLockedBlackMaskCannotBypassBaseCombatLevel()
	{
		Gear mask = item(8921, "black mask", Slot.HEAD);
		mask.setMeleeStr(50);
		// As in the bundled snapshot: 10 Defence, 20 Strength and 40 combat.
		EquipmentRequirementsTest.applyTo(EquipmentRequirements.get().resolve(mask, id -> 0, id -> false), mask);
		Game data = TestData.gameData(Arrays.asList(sword, mask), Collections.emptyList());
		Levels levels = new Levels(1, 20, 10, 1, 1, 1, 10, 1);
		// Large boosts may change damage, but must not grant permission to equip the mask.
		Context ctx = new Context(monster(1, 0), levels, false, 99, 99, 99, 99, piety(), false);
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED)
			.build();
		List<Setup> results = com.bestgearsetup.calc.Optimizers.of(data, ctx, settings, id -> true, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { });
		assertFalse(results.isEmpty());
		assertNull(results.get(0).getLoadout().get(Slot.HEAD));
		Limits locked = settings.toBuilder()
			.locks(Collections.singletonMap(Slot.HEAD, Lock.item(mask.getId()))).build();
		List<Setup> lockedResults = com.bestgearsetup.calc.Optimizers.of(data, ctx, locked, id -> true, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { });
		assertFalse(lockedResults.isEmpty());
		assertNull(lockedResults.get(0).getLoadout().get(Slot.HEAD));
	}

	@Test
	public void weaponLockCannotBypassWearRulesOrTheBudget()
	{
		sword.setAttackReq(70);
		sword.setPrice(1000);
		Game data = TestData.gameData(Collections.singletonList(sword), Collections.emptyList());
		Limits settings = Limits.builder().mode(SearchMode.OWNED_ONLY)
			.locks(Collections.singletonMap(Slot.WEAPON, Lock.item(sword.getId()))).build();
		Levels low = new Levels(1, 99, 99, 99, 99, 99, 99, 99);
		Context lowContext = TestFactories.combatContext(monster(100, 20), low, false, true, piety());
		Context maxed = TestFactories.combatContext(monster(100, 20), Levels.maxed(), false, true, piety());
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, lowContext, settings, id -> true, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		// Owned items only and Inventory + equipped only wear an unowned lock, priced as a purchase.
		for (SearchMode mode : new SearchMode[]{SearchMode.OWNED_ONLY, SearchMode.INVENTORY_ONLY})
		{
			Setup worn = com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(mode).build(), id -> false,
				Gear::getPrice).optimize(Combat.MELEE, () -> false, done -> { }).get(0);
			assertEquals(sword, worn.getLoadout().getWeapon());
			assertEquals(1000, worn.getBuyCost());
		}
		Setup owned = com.bestgearsetup.calc.Optimizers.of(data, maxed, settings, id -> true, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertEquals(sword, owned.getLoadout().getWeapon());
		assertEquals(0, owned.getBuyCost());
		// A budget still has to cover the lock.
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.BUDGET).budget(999).build(),
			id -> false, Gear::getPrice).optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		assertEquals(1000, com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.BUDGET).budget(1000).build(),
			id -> false, Gear::getPrice).optimize(Combat.MELEE, () -> false, done -> { }).get(0).getBuyCost());
		sword.setTradeable(false);
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.BUDGET).budget(Long.MAX_VALUE).build(),
			id -> false, Gear::getPrice).optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		// Owned items only still wears an unowned untradeable lock; it just can't be bought.
		assertEquals(sword, com.bestgearsetup.calc.Optimizers.of(data, maxed, settings, id -> false, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { }).get(0).getLoadout().getWeapon());
		// Best in slot has no limit: an unowned untradeable is still used.
		assertEquals(sword, com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.UNLIMITED).build(),
			id -> false, Gear::getPrice).optimize(Combat.MELEE, () -> false, done -> { }).get(0).getLoadout().getWeapon());
	}

	@Test
	public void ammunitionLockCannotBypassWearRulesOrTheBudget()
	{
		Gear bow = weapon(600, "bow", "bow", 5, "rapid,ranged,rapid");
		bow.setRangedBonus(60);
		bow.setAmmunition(Collections.singletonList(700));
		Gear arrow = item(700, "arrow", Slot.AMMO);
		arrow.setRangedStr(60);
		arrow.setRangedReq(90);
		arrow.setPrice(1000);
		Game data = TestData.gameData(Arrays.asList(bow, arrow), Collections.emptyList());
		Limits settings = Limits.builder().mode(SearchMode.OWNED_ONLY)
			.locks(Collections.singletonMap(Slot.AMMO, Lock.item(arrow.getId()))).build();
		Levels low = new Levels(99, 99, 99, 1, 99, 99, 99, 99);
		Context lowContext = TestFactories.combatContext(monster(100, 20), low, false, true, piety());
		Context maxed = TestFactories.combatContext(monster(100, 20), Levels.maxed(), false, true, piety());
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, lowContext, settings, id -> true, Gear::getPrice)
			.optimize(Combat.RANGED, () -> false, done -> { }).isEmpty());
		// Owned items only and Inventory + equipped only use unowned locked ammunition, priced as a purchase.
		for (SearchMode mode : new SearchMode[]{SearchMode.OWNED_ONLY, SearchMode.INVENTORY_ONLY})
		{
			Setup used = com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(mode).build(), id -> id == bow.getId(),
				Gear::getPrice).optimize(Combat.RANGED, () -> false, done -> { }).get(0);
			assertEquals(arrow, used.getLoadout().get(Slot.AMMO));
		}
		// Counting ammunition: 100 locked arrows, none held, are priced as 100 to buy.
		Setup counted = com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().ammoCount(100).build(), id -> id == bow.getId(),
			Gear::getPrice).optimize(Combat.RANGED, () -> false, done -> { }).get(0);
		assertEquals(arrow, counted.getLoadout().get(Slot.AMMO));
		assertEquals(100 * 1000, counted.getBuyCost());
		assertEquals(arrow, com.bestgearsetup.calc.Optimizers.of(data, maxed, settings, id -> true, Gear::getPrice)
			.optimize(Combat.RANGED, () -> false, done -> { }).get(0).getLoadout().get(Slot.AMMO));
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.BUDGET).budget(999).build(),
			id -> id == bow.getId(), Gear::getPrice).optimize(Combat.RANGED, () -> false, done -> { }).isEmpty());
		arrow.setTradeable(false);
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.BUDGET).budget(Long.MAX_VALUE).build(),
			id -> id == bow.getId(), Gear::getPrice).optimize(Combat.RANGED, () -> false, done -> { }).isEmpty());
		assertEquals(arrow, com.bestgearsetup.calc.Optimizers.of(data, maxed, settings.toBuilder().mode(SearchMode.UNLIMITED).build(),
			id -> id == bow.getId(), Gear::getPrice).optimize(Combat.RANGED, () -> false, done -> { }).get(0)
			.getLoadout().get(Slot.AMMO));
	}
}
