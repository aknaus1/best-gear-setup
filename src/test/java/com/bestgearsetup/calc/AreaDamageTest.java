package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.piety;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Spell;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class AreaDamageTest
{
	private static Outfit loadout(Gear weapon, String style)
	{
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, weapon);
		l.setStyle(Style.parse(style));
		return l;
	}

	private static Context context(Monster target, int targets)
	{
		return TestFactories.combatContext(target, Levels.maxed(), false, true, piety()).withFightOptions(targets, 0);
	}

	@Test
	public void allScytheVariantsUseMonsterSizeAndOnlyUnusedHitsSplash()
	{
		for (String name : new String[]{"scythe of vitur", "holy scythe of vitur", "sanguine scythe of vitur"})
		{
			Gear w = weapon(22325, name, "scythe", 5, "chop,slash,aggressive");
			w.setMeleeStr(130);
			Outfit l = loadout(w, "chop,slash,aggressive");
			for (int size = 1; size <= 4; size++)
			{
				Monster m = monster(1, 0);
				m.setSize(size);
				Dps single = Calc.calculate(l, context(m, 1));
				int hits = Math.min(3, size);
				int max = 0;
				for (int hit = 0; hit < hits; hit++)
				{
					max += 47 >> hit;
				}
				assertEquals(max, single.getMaxHit());
				double mean = 0;
				for (int hit = 0; hit < hits; hit++)
				{
					int bound = 47 >> hit;
					mean += bound / 2.0 + 1.0 / (bound + 1);
				}
				assertEquals(single.getAccuracy() * mean, single.getAverageHit(), 1e-10);
				Dps group = Calc.calculate(l, context(m, 9));
				assertEquals(single.getPrimaryDps(), group.getPrimaryDps(), 1e-10);
				assertEquals(4 - hits, group.getTargetsHit());
				assertEquals(group.getAccuracy() * (81 / 2.0 + 1.0 / 48 + 1.0 / 24 + 1.0 / 12) / 3,
					group.getDps(), 1e-10);
			}
		}
	}

	@Test
	public void hallowfellCleavesTwoUniqueTargetsAtHalfMaxRegardlessOfMonsterSize()
	{
		Gear sword = weapon(34027, "hallowfell", "2h sword", 6, "slash,slash,aggressive", "smash,crush,aggressive");
		sword.setMeleeStr(130);
		sword.setTwoHanded(true);
		for (String style : sword.getStyles())
		{
			Outfit l = loadout(sword, style);
			for (int size : new int[]{1, 2, 3, 5})
			{
				Monster m = monster(100, 0);
				m.setSize(size);
				Dps single = Calc.calculate(l, context(m, 1));
				assertEquals(47, single.getMaxHit());
				assertEquals(1, single.getTargetsHit());
				assertEquals(single.getDps(), single.getPrimaryDps(), 1e-10);
				for (int targets : new int[]{2, 3, 9})
				{
					Dps group = Calc.calculate(l, context(m, targets));
					int hits = Math.min(3, targets);
					double secondary = single.getAccuracy() * (23 / 2.0 + 1.0 / 24);
					assertEquals(hits, group.getTargetsHit());
					assertEquals(single.getAverageHit() + secondary * (hits - 1), group.getAverageHit(), 1e-10);
					assertEquals(group.getAverageHit() / 3.6, group.getDps(), 1e-10);
					assertEquals(single.getPrimaryDps(), group.getPrimaryDps(), 1e-10);
					assertEquals(single.getMaxHit(), group.getMaxHit());
				}
			}
		}
	}

	@Test
	public void hallowfellAppliesEncounterCapsToEachCleaveAfterHalvingRawMax()
	{
		Gear sword = weapon(34027, "hallowfell", "2h sword", 6, "slash,slash,aggressive");
		sword.setMeleeStr(130);
		Outfit l = loadout(sword, "slash,slash,aggressive");
		Monster regular = monster(1, 0);
		int raw = Calc.calculate(l, context(regular, 1)).getMaxHit();
		Monster verzik = regular.copy();
		verzik.setId(8369);
		verzik.setName("verzik vitur (phase 1)");
		Mitigation.Rule rule = Mitigation.rule(verzik, l);
		Dps area = Calc.calculate(l, context(verzik, 3));
		assertEquals(area.getAccuracy() * (rule.average(0, raw) + rule.mean(1) / (raw + 1.0)
			+ 2 * (rule.average(0, raw / 2) + rule.mean(1) / (raw / 2 + 1.0))),
			area.getAverageHit(), 1e-10);
		assertEquals(rule.maximum(raw), area.getMaxHit());
		assertEquals(Calc.calculate(l, context(verzik, 1)).getDps(), area.getPrimaryDps(), 1e-10);
	}

	@Test
	public void hallowfellThrallIsNotMultipliedByCleaveTargets()
	{
		Gear sword = weapon(34027, "hallowfell", "2h sword", 6, "slash,slash,aggressive");
		sword.setMeleeStr(110);
		Outfit l = loadout(sword, "slash,slash,aggressive");
		Monster m = monster(1, 0);
		Context base = context(m, 3);
		Context thrall = new Context(m, Levels.maxed(), false, base.getAttack(), base.getStrength(),
			base.getRanged(), base.getMagic(), piety(), true).withFightOptions(3, 0);
		Dps before = Calc.calculate(l, base);
		Dps after = Calc.calculate(l, thrall);
		assertEquals(Thrall.GREATER.getDps(), after.getDps() - before.getDps(), 1e-10);
		assertEquals(Thrall.GREATER.getDps(), after.getPrimaryDps() - before.getPrimaryDps(), 1e-10);
	}

	@Test
	public void optimizerChoosesHallowfellForCleaveButFasterSwordWithAoeOff()
	{
		Gear hallowfell = weapon(34027, "hallowfell", "2h sword", 6, "slash,slash,aggressive");
		hallowfell.setMeleeStr(110);
		hallowfell.setSlashBonus(117);
		hallowfell.setTwoHanded(true);
		Gear fast = weapon(1, "fast sword", "slash sword", 4, "slash,slash,aggressive");
		fast.setMeleeStr(110);
		fast.setSlashBonus(117);
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED)
			.spellbooks(Collections.emptySet()).build();
		for (int targets : new int[]{1, 3})
		{
			Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Arrays.asList(hallowfell, fast), Collections.emptyList()),
				context(monster(100, 0), targets), settings, id -> false, Gear::getPrice);
			Setup best = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
			assertEquals(targets == 1 ? fast : hallowfell, best.getLoadout().getWeapon());
		}
	}

	@Test
	public void venatorUsesTwoReducedBouncesAndReturnsLastBounceWithTwoEnemies()
	{
		Gear bow = weapon(27655, "venator bow", "bow", 5, "rapid,ranged,rapid");
		bow.setRangedStr(130);
		Outfit l = loadout(bow, "rapid,ranged,rapid");
		Monster m = monster(1, 0);
		Dps single = Calc.calculate(l, context(m, 1));
		int bounceMax = single.getMaxHit() * 2 / 3;
		double bounce = single.getAccuracy() * (bounceMax / 2.0 + 1.0 / (bounceMax + 1)) / 2.4;
		for (int targets : new int[]{2, 3, 9})
		{
			Dps area = Calc.calculate(l, context(m, targets));
			assertEquals(single.getDps() + bounce * 2, area.getDps(), 1e-10);
			assertEquals(single.getDps() + (targets == 2 ? bounce : 0), area.getPrimaryDps(), 1e-10);
			assertEquals(Math.min(3, targets), area.getTargetsHit());
			assertEquals(single.getMaxHit() + (targets == 2 ? single.getMaxHit() * 2 / 3 : 0), area.getMaxHit());
		}
	}

	@Test
	public void venatorBouncesApplyCapsAfterScalingRawHit()
	{
		Gear bow = weapon(27655, "venator bow", "bow", 5, "rapid,ranged,rapid");
		bow.setRangedStr(650);
		Outfit l = loadout(bow, "rapid,ranged,rapid");
		Monster regular = monster(1, 0);
		int raw = Calc.calculate(l, context(regular, 1)).getMaxHit();
		Monster zulrah = regular.copy();
		zulrah.setId(2042);
		Mitigation.Rule rule = Mitigation.rule(zulrah, l);
		Dps area = Calc.calculate(l, context(zulrah, 3));
		double expected = area.getAccuracy() * (rule.average(0, raw) + rule.mean(1) / (raw + 1.0)
			+ 2 * (rule.average(0, raw * 2 / 3) + rule.mean(1) / (raw * 2 / 3 + 1.0)));
		assertEquals(expected, area.getAverageHit(), 1e-10);
	}

	@Test
	public void chinchompasUseHeavyDefenceDistanceAndTheirOwnTargetLimit()
	{
		Gear chin = weapon(10034, "red chinchompa", "chinchompa", 4, "medium fuse,ranged,rapid");
		chin.setRangedStr(15);
		chin.setRangedBonus(70);
		Outfit l = loadout(chin, "medium fuse,ranged,rapid");
		Monster m = monster(100, 0);
		m.setDefHeavy(200);
		m.setDefLight(0);
		Context ctx = context(m, 1);
		Dps near = Calc.calculate(l, ctx.withFightOptions(1, 1));
		Dps middle = Calc.calculate(l, ctx.withFightOptions(1, 5));
		Dps far = Calc.calculate(l, ctx.withFightOptions(1, 8));
		assertTrue(middle.getAccuracy() > near.getAccuracy());
		assertEquals(near.getAccuracy(), far.getAccuracy(), 1e-10);
		Dps area = Calc.calculate(l, ctx.withFightOptions(12, 5));
		assertEquals(11, area.getTargetsHit());
		assertEquals(middle.getDps() * 11, area.getDps(), 1e-10);
		assertEquals(middle.getDps(), area.getPrimaryDps(), 1e-10);
		chin.setName("black chinchompa");
		assertEquals(12, Calc.calculate(l, ctx.withFightOptions(12, 5)).getTargetsHit());
		m.setDefHeavy(0);
		assertTrue(Calc.calculate(l, ctx.withFightOptions(1, 5)).getAccuracy() > middle.getAccuracy());
	}

	@Test
	public void chinchompasShareAccuracyButDropNeckDamageAfterTheFirstRoll()
	{
		for (String name : new String[]{"salve amulet (i)", "salve amulet (ei)", "amulet of avarice"})
		{
			Monster m = monster(100, 50, "undead");
			m.setName("revenant dragon");
			Gear chin = weapon(11959, "black chinchompa", "chinchompa", 4, "medium fuse,ranged,rapid");
			chin.setRangedStr(30);
			Outfit l = loadout(chin, "medium fuse,ranged,rapid");
			Dps plain = Calc.calculate(l, context(m, 1));
			l.set(Slot.NECK, TestData.item(40001, name, Slot.NECK));
			Dps single = Calc.calculate(l, context(m, 1));
			assertTrue(single.getAccuracy() > plain.getAccuracy());
			Dps group = Calc.calculate(l, context(m, 12));
			assertEquals(single.getDps(), group.getPrimaryDps(), 1e-10);
			assertEquals(single.getDps() + 11 * plain.getDps() * single.getAccuracy() / plain.getAccuracy(),
				group.getDps(), 1e-10);
		}
	}

	@Test
	public void salveBoostsOnlyOneAncientHitAndOccultWinsOnAStack()
	{
		Gear staff = weapon(4675, "ancient staff", "staff", 5, "spell,magic,magic");
		Gear occult = TestData.item(12002, "occult necklace", Slot.NECK);
		occult.setMagicBonus(12);
		occult.setMagicStr(5);
		Monster m = monster(100, 50, "undead");
		for (String suffix : new String[]{"(i)", "(ei)"})
		{
			Gear salve = TestData.item(12018, "salve amulet " + suffix, Slot.NECK);
			for (String name : new String[]{"ice burst", "ice barrage"})
			{
				Spell spell = new Spell();
				spell.setName(name);
				spell.setSpellbook("ancient");
				spell.setMaxHit(name.endsWith("burst") ? 22 : 30);
				spell.setSpellWeapons(Collections.singletonList("4675"));
				Outfit l = loadout(staff, "spell,magic,magic");
				l.setSpell(spell);
				double plain = Calc.calculate(l, context(m, 1)).getDps();
				l.set(Slot.NECK, salve);
				Dps first = Calc.calculate(l, context(m, 1));
				assertTrue(first.getDps() > plain);
				for (int n : new int[]{1, 2, 9})
				{
					Dps group = Calc.calculate(l, context(m, n));
					assertEquals(first.getDps(), group.getPrimaryDps(), 1e-10);
					assertEquals(first.getDps() + (n - 1) * plain, group.getDps(), 1e-10);
					if (n == 2) continue;
					var game = TestData.gameData(Arrays.asList(staff, salve, occult), Collections.singletonList(spell));
					var limits = Limits.builder().mode(SearchMode.UNLIMITED).spellbooks(Collections.singleton("ancient")).build();
					var search = Optimizers.of(game, context(m, n), limits, id -> false, Gear::getPrice);
					var best = search.optimize(Combat.MAGIC, () -> false, done -> { }).get(0);
					assertEquals(n == 1 ? salve : occult, best.getLoadout().get(Slot.NECK));
				}
			}
		}
	}

	@Test
	public void barrageUsesTheImbuedHelmetWhereSalveDoesNotApply()
	{
		Gear staff = weapon(4675, "ancient staff", "staff", 5, "spell,magic,magic");
		Outfit l = loadout(staff, "spell,magic,magic");
		Spell spell = new Spell();
		spell.setName("ice barrage");
		spell.setSpellbook("ancient");
		spell.setMaxHit(30);
		l.setSpell(spell);
		Context task = new Context(monster(100, 50, "undead"), Levels.maxed(), true, 99, 99, 99, 99, piety(), false);
		l.set(Slot.HEAD, TestData.item(11865, "slayer helmet (i)", Slot.HEAD));
		double helm = Calc.calculate(l, task).getDps();
		l.set(Slot.NECK, TestData.item(12018, "salve amulet (ei)", Slot.NECK));
		double first = Calc.calculate(l, task).getDps();
		assertTrue(first > helm);
		assertEquals(first + 8 * helm, Calc.calculate(l, task.withFightOptions(9, 0)).getDps(), 1e-10);
	}

	@Test
	public void ancientBurstAndBarrageSplashButBlitzDoesNot()
	{
		Gear staff = weapon(4675, "ancient staff", "staff", 5, "spell,magic,magic");
		Outfit l = loadout(staff, "spell,magic,magic");
		Monster m = monster(1, 0);
		for (String name : new String[]{"ice burst", "ice barrage", "blood barrage", "ice blitz"})
		{
			Spell spell = new Spell();
			spell.setName(name);
			spell.setSpellbook("ancient");
			spell.setMaxHit(30);
			l.setSpell(spell);
			Dps single = Calc.calculate(l, context(m, 1));
			Dps area = Calc.calculate(l, context(m, 12));
			int hits = name.endsWith("blitz") ? 1 : 9;
			assertEquals(hits, area.getTargetsHit());
			assertEquals(single.getDps() * hits, area.getDps(), 1e-10);
			assertEquals(single.getDps(), area.getPrimaryDps(), 1e-10);
		}
	}

	@Test
	public void thrallIsAddedOnceAndOrdinaryWeaponsNeverGainAreaDamage()
	{
		Monster m = monster(1, 0);
		Gear bow = weapon(27655, "venator bow", "bow", 5, "rapid,ranged,rapid");
		bow.setRangedStr(80);
		Outfit l = loadout(bow, "rapid,ranged,rapid");
		Context base = context(m, 3);
		Context thrall = new Context(m, Levels.maxed(), false, base.getAttack(), base.getStrength(),
			base.getRanged(), base.getMagic(), piety(), true).withFightOptions(3, 0);
		Dps before = Calc.calculate(l, base);
		Dps after = Calc.calculate(l, thrall);
		assertEquals(Thrall.GREATER.getDps(), after.getDps() - before.getDps(), 1e-10);
		assertEquals(Thrall.GREATER.getDps(), after.getPrimaryDps() - before.getPrimaryDps(), 1e-10);
		bow.setName("magic shortbow");
		assertEquals(Calc.calculate(l, context(m, 1)).getDps(), Calc.calculate(l, base).getDps(), 1e-10);
		assertEquals(1, Calc.calculate(l, base).getTargetsHit());
	}

	@Test
	public void optimizerCanChooseLowerSingleTargetSpellForGreaterTotalDamage()
	{
		Gear staff = weapon(4675, "ancient staff", "staff", 5, "spell,magic,magic");
		Spell burst = new Spell();
		burst.setName("ice burst");
		burst.setSpellbook("ancient");
		burst.setMaxHit(22);
		burst.setSpellWeapons(Collections.singletonList("4675"));
		Spell blitz = new Spell();
		blitz.setName("ice blitz");
		blitz.setSpellbook("ancient");
		blitz.setMaxHit(26);
		blitz.setSpellWeapons(Collections.singletonList("4675"));
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED)
			.spellbooks(Collections.singleton("ancient")).build();
		for (int targets : new int[]{1, 9})
		{
			Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Collections.singletonList(staff), Arrays.asList(burst, blitz)),
				context(monster(1, 0), targets), settings, id -> false, Gear::getPrice);
			Setup best = optimizer.optimize(Combat.MAGIC, () -> false, done -> { }).get(0);
			assertEquals(targets == 1 ? blitz : burst, best.getLoadout().getSpell());
		}
	}
}
