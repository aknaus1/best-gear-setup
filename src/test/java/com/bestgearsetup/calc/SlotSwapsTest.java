package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.piety;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Slot;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** What-if swaps for a found setup: the items ranked around the one worn, and the recalculated setups they give. */
public class SlotSwapsTest
{
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	private final Gear sword = weapon(100, "sword", "slash sword", 4, "chop,slash,aggressive");
	private final Gear maul = weapon(101, "maul", "2h sword", 6, "hack,slash,aggressive");
	private final Gear shield = item(500, "shield", Slot.SHIELD);
	private final Gear weakHelm = helm(200, "weak helm", 0, 500);
	private final Gear ownedHelm = helm(201, "owned helm", 4, 1_000);
	private final Gear boughtHelm = helm(202, "bought helm", 12, 5_000);
	private final Gear dearHelm = helm(203, "dear helm", 30, 50_000_000);
	private final Gear dearerCopy = helm(204, "dearer copy", 30, 60_000_000);
	private final Gear bestHelm = helm(205, "best helm", 60, 100_000_000);
	private final Gear excludedHelm = helm(206, "excluded helm", 80, 1_000);
	private final Gear unwearableHelm = helm(207, "unwearable helm", 90, 1_000);
	private final Set<Integer> owned = new HashSet<>(Arrays.asList(100, 101, 200, 201, 500));
	private final Context ctx = TestFactories.combatContext(monster(100, 20), Levels.maxed(), false, true, piety());

	public SlotSwapsTest()
	{
		sword.setMeleeStr(80);
		sword.setSlashBonus(80);
		maul.setMeleeStr(120);
		maul.setSlashBonus(80);
		maul.setTwoHanded(true);
		shield.setMeleeStr(10);
		unwearableHelm.setDefenceReq(200);
	}

	private static Gear helm(int id, String name, int strength, long price)
	{
		Gear helm = item(id, name, Slot.HEAD);
		helm.setMeleeStr(strength);
		helm.setPrice(price);
		return helm;
	}

	private Optimizer optimizer(Style.Type type, Gear... items)
	{
		Game data = TestData.gameData(Arrays.asList(items), Collections.emptyList());
		Limits settings = Limits.builder().mode(SearchMode.BUDGET).budget(10_000)
			.styles(EnumSet.of(type)).excluded(Collections.singleton(excludedHelm.getId()))
			.spellbooks(Collections.emptySet()).build();
		return Optimizers.of(data, ctx, settings, owned::contains, Gear::getPrice);
	}

	private static List<Gear> items(List<Setup> swaps, Slot slot)
	{
		return swaps.stream().map(s -> s.getLoadout().get(slot)).collect(Collectors.toList());
	}

	@Test
	public void swapsListTheBestItemsForTheSlot()
	{
		Optimizer optimizer = optimizer(Style.Type.SLASH, sword, weakHelm, ownedHelm, boughtHelm, dearHelm, dearerCopy, bestHelm,
			excludedHelm, unwearableHelm);
		Setup found = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertSame(boughtHelm, found.getLoadout().get(Slot.HEAD));
		Dps before = found.getDps();

		List<Setup> swaps = optimizer.swaps(found, Slot.HEAD, 4, "");
		// Over budget above, owned below; the excluded and unwearable helms never, nor a copy tied with a cheaper one.
		assertEquals(Arrays.asList(bestHelm, dearHelm, ownedHelm, weakHelm), items(swaps, Slot.HEAD));
		for (int i = 1; i < swaps.size(); i++)
		{
			assertTrue(swaps.get(i - 1).getDps().getDps() > swaps.get(i).getDps().getDps());
		}
		assertTrue(swaps.get(1).getDps().getDps() > before.getDps());
		assertTrue(swaps.get(2).getDps().getDps() < before.getDps());
		assertEquals(50_000_000, swaps.get(1).getBuyCost());
		assertEquals(0, swaps.get(2).getBuyCost());
		// The found setup is untouched.
		assertSame(boughtHelm, found.getLoadout().get(Slot.HEAD));
		assertSame(before, found.getDps());

		// Fewer asked for keeps the best; more than there are lists them all.
		assertEquals(Arrays.asList(bestHelm, dearHelm, ownedHelm), items(optimizer.swaps(found, Slot.HEAD, 3, ""), Slot.HEAD));
		assertEquals(Arrays.asList(bestHelm, dearHelm, ownedHelm, weakHelm), items(optimizer.swaps(found, Slot.HEAD, 6, ""), Slot.HEAD));
		assertEquals(Arrays.asList(bestHelm, dearHelm), items(optimizer.swaps(found, Slot.HEAD, 2, ""), Slot.HEAD));
	}

	@Test
	public void swapsTiedOnDpsGoToPrayerThenDefenceThenPrice()
	{
		Gear prayerCopy = helm(212, "prayer copy", 30, 70_000_000);
		prayerCopy.setPrayerBonus(3);
		Optimizer optimizer = optimizer(Style.Type.SLASH, sword, ownedHelm, boughtHelm, dearHelm, dearerCopy, prayerCopy);
		Setup found = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		// The dearer copy ties the dear helm in everything but price, so only the dear helm is listed.
		assertEquals(Arrays.asList(prayerCopy, dearHelm, ownedHelm), items(optimizer.swaps(found, Slot.HEAD, 4, ""), Slot.HEAD));
		// A search lists every match, ties in that order.
		assertEquals(Arrays.asList(prayerCopy, dearHelm, dearerCopy, ownedHelm),
			items(optimizer.swaps(found, Slot.HEAD, 10, "e"), Slot.HEAD));
	}

	@Test
	public void bestInSlotKeepsTheShownItemsThatTieIt()
	{
		Gear ownedAmulet = item(600, "owned amulet", Slot.NECK);
		ownedAmulet.setSlashBonus(5);
		ownedAmulet.setPrice(1_000);
		owned.add(ownedAmulet.getId());
		Gear prayerAmulet = item(601, "prayer amulet", Slot.NECK);
		prayerAmulet.setSlashBonus(5);
		prayerAmulet.setPrayerBonus(2);
		prayerAmulet.setPrice(50_000_000);
		Gear prayerRing = item(602, "prayer ring", Slot.RING);
		prayerRing.setSlashBonus(3);
		prayerRing.setPrayerBonus(1);
		prayerRing.setPrice(30_000_000);
		Gear ownedRing = item(603, "owned ring (or)", Slot.RING);
		ownedRing.setSlashBonus(3);
		ownedRing.setPrice(40_000_000);
		owned.add(ownedRing.getId());
		Gear[] items = {sword, boughtHelm, bestHelm, ownedAmulet, prayerAmulet, prayerRing, ownedRing};
		Setup shown = optimizer(Style.Type.SLASH, items).optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		Game data = TestData.gameData(Arrays.asList(items), Collections.emptyList());
		Optimizer bis = Optimizers.of(data, ctx, Limits.builder().mode(SearchMode.UNLIMITED).styles(EnumSet.of(Style.Type.SLASH))
			.spellbooks(Collections.emptySet()).build(), id -> false, Gear::getPrice);
		Setup best = bis.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertSame(ownedAmulet, shown.getLoadout().get(Slot.NECK));
		assertSame(prayerAmulet, best.getLoadout().get(Slot.NECK));

		assertSame(prayerRing, best.getLoadout().get(Slot.RING));

		// The amulets tie, so the peek keeps the shown one; the owned ring ties the prayer ring, so it is worn too
		// (owned, not shown); the best helm raises the DPS, so it stays.
		Setup peek = bis.keepingTies(best, shown, g -> owned.contains(g.getId()));
		assertSame(ownedAmulet, peek.getLoadout().get(Slot.NECK));
		assertSame(ownedRing, peek.getLoadout().get(Slot.RING));
		assertSame(bestHelm, peek.getLoadout().get(Slot.HEAD));
		assertEquals(best.getDps().getDps(), peek.getDps().getDps(), 1e-9);
		// Showing Best in slot itself, the owned ring still replaces the unowned one; owning nothing changes nothing.
		assertSame(ownedRing, bis.keepingTies(best, best, g -> owned.contains(g.getId())).getLoadout().get(Slot.RING));
		assertNull(bis.keepingTies(best, best, g -> false));
	}

	/** A search lists the best matching items for the slot, whatever their style or DPS. */
	@Test
	public void searchedSwapsListTheBestMatchesForTheSlot()
	{
		Gear mageHelm = helm(208, "mage helm", 0, 1_000);
		mageHelm.setMagicBonus(6);
		mageHelm.setMeleeStr(0);
		Gear plateHelm = helm(209, "plate helm", 2, 1_000);
		plateHelm.setMagicBonus(-6);
		Gear equalHelm = helm(211, "equal helm", 12, 9_000);
		Optimizer optimizer = optimizer(Style.Type.SLASH, sword, weakHelm, ownedHelm, boughtHelm, dearHelm, bestHelm, mageHelm,
			plateHelm, equalHelm);
		Setup found = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertEquals(Arrays.asList(bestHelm, dearHelm), items(optimizer.swaps(found, Slot.HEAD, 2, " HELM"), Slot.HEAD));
		assertEquals(Collections.singletonList(weakHelm), items(optimizer.swaps(found, Slot.HEAD, 4, "weak"), Slot.HEAD));
		// Any style: a magic helm in a melee setup is listed too.
		assertEquals(Collections.singletonList(mageHelm), items(optimizer.swaps(found, Slot.HEAD, 4, "mage"), Slot.HEAD));
		assertEquals(Collections.singletonList(plateHelm), items(optimizer.swaps(found, Slot.HEAD, 4, "plate"), Slot.HEAD));
		// Same DPS as the worn helm: listed too, searched for or not.
		assertEquals(Collections.singletonList(equalHelm), items(optimizer.swaps(found, Slot.HEAD, 4, "equal"), Slot.HEAD));
		assertTrue(items(optimizer.swaps(found, Slot.HEAD, 10, ""), Slot.HEAD).contains(equalHelm));
	}

	@Test
	public void swapsAreRankedByDpsUnderAnotherSearchAim()
	{
		Gear accurateHelm = item(208, "accurate helm", Slot.HEAD);
		accurateHelm.setSlashBonus(300);
		owned.add(accurateHelm.getId());
		Context tough = TestFactories.combatContext(monster(300, 300), Levels.maxed(), false, true, piety());
		Limits maxHit = Limits.builder().mode(SearchMode.OWNED_ONLY).calcMode(CalcMode.MAX_HIT)
			.styles(EnumSet.of(Style.Type.SLASH)).spellbooks(Collections.emptySet()).build();
		Setup found = Optimizers.of(TestData.gameData(Arrays.asList(sword, weakHelm), Collections.emptyList()), tough, maxHit,
			owned::contains, Gear::getPrice).optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		// The owned helm has the higher max hit, which the search aims for, but the accurate helm more DPS, which the
		// swaps show and are ranked by.
		List<Setup> swaps = Optimizers.of(TestData.gameData(Arrays.asList(sword, weakHelm, ownedHelm, accurateHelm),
			Collections.emptyList()), tough, maxHit, owned::contains, Gear::getPrice).swaps(found, Slot.HEAD, 4, "");
		// The weak helm adds nothing over the empty slot worn: listed last, at the same DPS.
		assertEquals(Arrays.asList(accurateHelm, ownedHelm, weakHelm), items(swaps, Slot.HEAD));
		assertTrue(swaps.get(0).getDps().getMaxHit() < swaps.get(1).getDps().getMaxHit());
		assertTrue(swaps.get(1).getDps().getDps() > found.getDps().getDps());
	}

	@Test
	public void swappedSetupsAreRecalculatedForTheirOutfit()
	{
		Setup found = optimizer(Style.Type.SLASH, sword, ownedHelm, boughtHelm, dearHelm)
			.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		// A fresh optimiser, as the panel builds one per tab after the search.
		for (Setup swap : optimizer(Style.Type.SLASH, sword, ownedHelm, boughtHelm, dearHelm).swaps(found, Slot.HEAD, 4, ""))
		{
			Dps expected = Calc.calculate(swap.getLoadout(), ctx);
			assertEquals(expected.getDps(), swap.getDps().getDps(), 1e-9);
			assertEquals(expected.getMaxHit(), swap.getDps().getMaxHit());
			assertEquals(Combat.MELEE, swap.getCombatClass());
			assertNull(swap.getSpecial());
			assertSame(sword, swap.getLoadout().getWeapon());
		}
	}

	@Test
	public void weaponSwapsFollowTheWeaponsHandsAndStyles()
	{
		Optimizer optimizer = optimizer(Style.Type.SLASH, sword, maul, shield, ownedHelm);
		Setup found = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertSame(shield, found.getLoadout().get(Slot.SHIELD));

		// Nothing goes in the shield slot beside a two-handed weapon; a two-handed weapon takes the shield off.
		List<Setup> weapons = optimizer.swaps(found, Slot.WEAPON, 4, "");
		assertEquals(Collections.singletonList(maul), items(weapons, Slot.WEAPON));
		assertNull(weapons.get(0).getLoadout().get(Slot.SHIELD));
		assertEquals(Style.Type.SLASH, weapons.get(0).getLoadout().getStyle().getType());
		assertTrue(optimizer.swaps(weapons.get(0), Slot.SHIELD, 4, "").isEmpty());
	}

	@Test
	public void ammoSwapsFitTheWeapon()
	{
		Gear bow = weapon(900, "bow", "bow", 5, "rapid,ranged,rapid");
		bow.setRangedBonus(60);
		Gear arrows = item(800, "arrows", Slot.AMMO);
		arrows.setRangedStr(20);
		Gear betterArrows = item(801, "better arrows", Slot.AMMO);
		betterArrows.setRangedStr(50);
		betterArrows.setPrice(1_000_000);
		Gear bolts = item(802, "bolts", Slot.AMMO);
		bolts.setRangedStr(100);
		bow.setAmmunition(Arrays.asList(arrows.getId(), betterArrows.getId()));
		owned.add(arrows.getId());
		Optimizer optimizer = optimizer(Style.Type.RANGED, bow, arrows, betterArrows, bolts);
		Setup found = optimizer.optimize(Combat.RANGED, () -> false, done -> { }).get(0);
		assertSame(arrows, found.getLoadout().get(Slot.AMMO));

		List<Setup> swaps = optimizer.swaps(found, Slot.AMMO, 4, "");
		assertEquals(Collections.singletonList(betterArrows), items(swaps, Slot.AMMO));
	}
}
