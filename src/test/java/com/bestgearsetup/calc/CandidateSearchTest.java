package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Slot;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** Candidate pruning and trial evaluation on synthetic gear. */
public class CandidateSearchTest
{
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	private static Gear stabSword()
	{
		Gear sword = weapon(100, "sword", "stab sword", 4, "stab,stab,accurate", "lunge,stab,aggressive");
		sword.setStabBonus(60);
		sword.setMeleeStr(40);
		return sword;
	}

	private static Limits.LimitsBuilder settings()
	{
		return Limits.builder().mode(SearchMode.UNLIMITED)
			.spellbooks(new HashSet<>());
	}

	private static double dps(Gear sword, Gear head, Context ctx, String style)
	{
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, sword);
		l.set(Slot.HEAD, head);
		l.setStyle(Style.parse(style));
		return Calc.calculate(l, ctx).getDps();
	}

	private static double best(Gear sword, Gear head, Context ctx)
	{
		return Math.max(dps(sword, head, ctx, "stab,stab,accurate"), dps(sword, head, ctx, "lunge,stab,aggressive"));
	}

	/**
	 * +1 attack and +1 strength reach the same max hit as +3 strength while keeping some accuracy, so they beat
	 * both +3 attack and +3 strength, though each single-stat ranking puts them last.
	 */
	@Test
	public void balancedItemSurvivesPruning()
	{
		Gear sword = stabSword();
		Gear attack = item(201, "attack helm", Slot.HEAD);
		attack.setStabBonus(3);
		Gear strength = item(202, "strength helm", Slot.HEAD);
		strength.setMeleeStr(3);
		Gear balanced = item(203, "balanced helm", Slot.HEAD);
		balanced.setStabBonus(1);
		balanced.setMeleeStr(1);
		Context ctx = TestFactories.combatContext(monster(100, 60), Levels.maxed(), false, false, null);
		double best = best(sword, balanced, ctx);
		assertTrue(best > best(sword, strength, ctx));
		assertTrue(best > best(sword, attack, ctx));

		Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Arrays.asList(sword, attack, strength, balanced),
			Collections.emptyList()), ctx, settings().build(), id -> true, i -> 0);
		assertTrue(optimizer.candidates(Combat.MELEE).get(Slot.HEAD).contains(balanced));
		Setup result = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertEquals(balanced, result.getLoadout().get(Slot.HEAD));
		assertEquals(best, result.getDps().getDps(), 1e-12);
	}

	/** A dominated item (no better stat, no cheaper, no less risky) is pruned; a cheaper equal one is not. */
	@Test
	public void dominatedItemsArePruned()
	{
		Gear sword = stabSword();
		Gear good = item(201, "good helm", Slot.HEAD);
		good.setStabBonus(5);
		good.setMeleeStr(2);
		good.setPrice(1_000);
		Gear worse = item(202, "worse helm", Slot.HEAD);
		worse.setStabBonus(4);
		worse.setMeleeStr(2);
		worse.setPrice(1_000);
		Gear cheaper = item(203, "cheaper helm", Slot.HEAD);
		cheaper.setStabBonus(4);
		cheaper.setMeleeStr(2);
		cheaper.setPrice(10);
		Context ctx = TestFactories.combatContext(monster(100, 60), Levels.maxed(), false, false, null);
		Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Arrays.asList(sword, good, worse, cheaper),
			Collections.emptyList()), ctx, settings().mode(SearchMode.BUDGET).budget(10_000).build(), id -> false,
			Gear::getPrice);
		assertEquals(Arrays.asList(good, cheaper), optimizer.candidates(Combat.MELEE).get(Slot.HEAD));
	}

	/** A later, pricier partial still needs the cheaper of two useful choices in the next slot. */
	@Test
	public void budgetKeepsTheAffordableTradeInEitherItemOrder()
	{
		Gear sword = stabSword();
		Gear helm = item(201, "helm", Slot.HEAD);
		helm.setStabBonus(32);
		helm.setPrice(60);
		Gear strong = item(202, "strong amulet", Slot.NECK);
		strong.setStabBonus(30);
		strong.setPrice(75);
		Gear cheap = item(203, "cheap amulet", Slot.NECK);
		cheap.setStabBonus(20);
		cheap.setPrice(40);
		// This one is worth keeping for slash weapons, but loses to the cheap amulet for stab.
		Gear slash = item(204, "slash amulet", Slot.NECK);
		slash.setStabBonus(19);
		slash.setSlashBonus(30);
		slash.setPrice(40);
		Context ctx = TestFactories.combatContext(monster(100, 60), Levels.maxed(), false, false, null);
		Limits limits = settings().mode(SearchMode.BUDGET).budget(100).build();
		for (boolean reverse : new boolean[]{false, true})
		{
			var items = Arrays.asList(sword, helm, strong, slash, cheap);
			if (reverse)
				Collections.reverse(items);
			Optimizer optimizer = Optimizers.of(TestData.gameData(items, Collections.emptyList()), ctx,
				limits, id -> id == sword.getId(), Gear::getPrice);
			assertEquals(3, optimizer.candidates(Combat.MELEE).get(Slot.NECK).size());
			Setup best = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
			assertEquals(helm, best.getLoadout().get(Slot.HEAD));
			assertEquals(cheap, best.getLoadout().get(Slot.NECK));
			assertEquals(100, best.getBuyCost());
		}
	}

	/** The trial evaluation only ever chooses a stance the experience filter allows, even when another scores more. */
	@Test
	public void trialOptionsFollowTheExperienceFilter()
	{
		Gear sword = stabSword();
		Context ctx = TestFactories.combatContext(monster(300, 300), Levels.maxed(), false, false, null);
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, sword);
		double accurate = dps(sword, null, ctx, "stab,stab,accurate");
		double aggressive = dps(sword, null, ctx, "lunge,stab,aggressive");
		boolean accurateWins = accurate > aggressive;
		assertTrue(accurate != aggressive);

		Optimizer free = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Collections.singletonList(sword), Collections.emptyList()), ctx,
			settings().build(), id -> true, i -> 0);
		l.setStyle(Style.parse(accurateWins ? "lunge,stab,aggressive" : "stab,stab,accurate"));
		assertEquals(Math.max(accurate, aggressive), free.scoreWithBestOption(l, Combat.MELEE), 1e-12);
		assertEquals(accurateWins ? "accurate" : "aggressive", l.getStyle().getStance());

		// Forbid the winning stance's experience: the other one is chosen although it scores less.
		Optimizer filtered = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Collections.singletonList(sword), Collections.emptyList()),
			ctx, settings().attackXp(!accurateWins).strengthXp(accurateWins).build(), id -> true, i -> 0);
		assertEquals(Math.min(accurate, aggressive), filtered.scoreWithBestOption(l, Combat.MELEE), 1e-12);
		assertEquals(accurateWins ? "aggressive" : "accurate", l.getStyle().getStance());
	}

	/** A trial over the expensive-item cap is worth nothing, whatever its option. */
	@Test
	public void trialOverTheCapScoresNothing()
	{
		Gear sword = stabSword();
		sword.setPrice(5_000_000);
		Context ctx = TestFactories.combatContext(monster(100, 60), Levels.maxed(), false, false, null);
		Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Collections.singletonList(sword), Collections.emptyList()),
			ctx, settings().wildernessRiskLimited(true).maxExpensiveItems(0).build(), id -> true, Gear::getPrice);
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, sword);
		l.setStyle(Style.parse("lunge,stab,aggressive"));
		assertEquals(0, optimizer.scoreWithBestOption(l, Combat.MELEE), 0);
	}
}
