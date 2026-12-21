package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.piety;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Spell;
import java.util.Collections;
import org.junit.Test;

public class CalcTest
{
	private static final Levels MAXED = Levels.maxed();

	private static Outfit meleeLoadout(Gear weapon, String style)
	{
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, weapon);
		l.setStyle(Style.parse(style));
		return l;
	}

	@Test
	public void meleeMaxHitMatchesWikiFormula()
	{
		// 99 Str + super combat = 118; piety x1.23 = 145; +3 aggressive +8 = 156.
		// max = floor((156 * (130 + 64) + 320) / 640) = 47
		Gear w = weapon(1, "test sword", "slash sword", 4, "chop,slash,aggressive");
		w.setMeleeStr(130);
		Context ctx = TestFactories.combatContext(monster(1, 0), MAXED, false, true, piety());
		Dps r = Calc.calculate(meleeLoadout(w, "chop,slash,aggressive"), ctx);
		assertEquals(47, r.getMaxHit());
		assertEquals(4, r.getAttackSpeedTicks());
	}

	@Test
	public void krakenRangedReductionRoundsEachHitAndKeepsPositiveHitsAtOne()
	{
		Gear bow = weapon(861, "magic shortbow", "bow", 4, "rapid,ranged,rapid");
		bow.setRangedBonus(70);
		Outfit l = meleeLoadout(bow, "rapid,ranged,rapid");
		for (int strength : new int[]{-50, 0, 30, 100, 170})
		{
			bow.setRangedStr(strength);
			Monster ordinary = monster(100, 20);
			Dps normal = Calc.calculate(l, TestFactories.combatContext(ordinary, MAXED, false, true, piety()));
			long total = 1;
			for (int hit = 1; hit <= normal.getMaxHit(); hit++)
			{
				total += Math.max(1, hit / 7);
			}
			for (int id : new int[]{492, 494})
			{
				Monster kraken = ordinary.copy();
				kraken.setId(id);
				Dps reduced = Calc.calculate(l, TestFactories.combatContext(kraken, MAXED, false, true, piety()));
				assertEquals(normal.getAccuracy(), reduced.getAccuracy(), 1e-12);
				assertEquals(Math.max(1, normal.getMaxHit() / 7), reduced.getMaxHit());
				double expected = normal.getAccuracy() * total / (normal.getMaxHit() + 1.0);
				assertEquals(expected, reduced.getAverageHit(), 1e-12);
				assertEquals(expected / (normal.getAttackSpeedTicks() * 0.6), reduced.getDps(), 1e-12);
			}
		}
	}

	@Test
	public void krakenReductionDoesNotReduceThrallsMagicOrTentacleRangedDamage()
	{
		Gear bow = weapon(861, "magic shortbow", "bow", 4, "rapid,ranged,rapid");
		bow.setRangedStr(100);
		Outfit l = meleeLoadout(bow, "rapid,ranged,rapid");
		Monster target = monster(100, 20);
		Dps ordinary = Calc.calculate(l, TestFactories.combatContext(target, MAXED, false, true, piety()));
		target.setId(5535);
		assertEquals(ordinary.getDps(), Calc.calculate(l,
			TestFactories.combatContext(target, MAXED, false, true, piety())).getDps(), 1e-12);
		target.setId(494);
		Context ctx = TestFactories.combatContext(target, MAXED, false, true, piety());
		Dps withoutThrall = Calc.calculate(l, ctx);
		Context thrall = new Context(target, MAXED, false, ctx.getAttack(), ctx.getStrength(),
			ctx.getRanged(), ctx.getMagic(), piety(), true);
		assertEquals(withoutThrall.getDps() + Thrall.GREATER.getDps(),
			Calc.calculate(l, thrall).getDps(), 1e-12);
		Gear trident = weapon(11907, "trident of the seas", "powered staff", 4, "accurate,magic,accurate");
		l = meleeLoadout(trident, "accurate,magic,accurate");
		double magicDps = Calc.calculate(l, ctx).getDps();
		target.setId(1);
		assertEquals(magicDps, Calc.calculate(l, ctx).getDps(), 1e-12);
		assertTrue(magicDps > 0);
	}

	@Test
	public void directCalculatorCannotScoreIllegalMeleeOnKnownBosses()
	{
		Gear halberd = weapon(29796, "noxious halberd", "polearm", 5, "swipe,slash,aggressive");
		halberd.setMeleeStr(100);
		for (int id : new int[]{492, 494, 7706})
		{
			Monster target = monster(100, 20);
			target.setId(id);
			assertEquals(0, Calc.calculate(meleeLoadout(halberd, "swipe,slash,aggressive"),
				TestFactories.combatContext(target, MAXED, false, true, piety())).getDps(), 0);
		}
	}

	@Test
	public void dpsIsAverageHitOverAttackInterval()
	{
		Gear w = weapon(1, "test sword", "slash sword", 4, "chop,slash,aggressive");
		w.setMeleeStr(130);
		w.setSlashBonus(100);
		Context ctx = TestFactories.combatContext(monster(100, 50), MAXED, false, true, piety());
		Dps r = Calc.calculate(meleeLoadout(w, "chop,slash,aggressive"), ctx);
		double expected = r.getAccuracy() * (r.getMaxHit() / 2.0 + 1.0 / (r.getMaxHit() + 1)) / (4 * 0.6);
		assertEquals(expected, r.getDps(), 1e-9);
	}

	@Test
	public void hitChanceFormula()
	{
		// a > d: 1 - (d + 2) / (2(a + 1))
		assertEquals(1 - 1002.0 / (2 * 2001), HitChance.single(2000, 1000), 1e-12);
		// a <= d: a / (2(d + 1))
		assertEquals(1000.0 / (2 * 2001), HitChance.single(1000, 2000), 1e-12);
		// fang rolls twice, so it is always at least as accurate
		assertTrue(HitChance.twoAttackRolls(1000, 2000) > HitChance.single(1000, 2000));
		assertTrue(HitChance.twoAttackRolls(3000, 2000) > HitChance.single(3000, 2000));
	}

	@Test
	public void twistedBowScalesWithTargetMagic()
	{
		Gear tbow = weapon(20997, "twisted bow", "bow", 6, "rapid,ranged,rapid");
		Gear plainBow = weapon(2, "plain bow", "bow", 6, "rapid,ranged,rapid");
		for (Gear b : new Gear[]{tbow, plainBow})
		{
			b.setRangedBonus(70);
			b.setRangedStr(20);
			b.setAmmunition(Collections.singletonList(11212));
		}
		Gear arrows = item(11212, "dragon arrow", Slot.AMMO);
		arrows.setRangedStr(60);

		Monster highMagic = monster(100, 0);
		highMagic.setMagicLevel(250);
		Context ctx = TestFactories.combatContext(highMagic, MAXED, false, true, piety());

		Outfit l = new Outfit();
		l.set(Slot.AMMO, arrows);
		l.setStyle(Style.parse("rapid,ranged,rapid"));
		l.set(Slot.WEAPON, plainBow);
		int baseMax = Calc.calculate(l, ctx).getMaxHit();
		l.set(Slot.WEAPON, tbow);
		Dps r = Calc.calculate(l, ctx);

		// At 250 magic the twisted bow deals 215% damage (OSRS Wiki).
		assertEquals(baseMax * 215 / 100, r.getMaxHit());
		assertEquals(5, r.getAttackSpeedTicks());
	}

	@Test
	public void ammoSlotRangedStrengthIgnoredWhenWeaponDoesNotFireIt()
	{
		Gear bofa = weapon(25865, "bow of faerdhinen", "bow", 4, "rapid,ranged,rapid");
		bofa.setRangedStr(106);
		Gear arrows = item(11212, "dragon arrow", Slot.AMMO);
		arrows.setRangedStr(60);
		Context ctx = TestFactories.combatContext(monster(1, 0), MAXED, false, true, piety());

		Outfit l = new Outfit();
		l.set(Slot.WEAPON, bofa);
		l.setStyle(Style.parse("rapid,ranged,rapid"));
		int without = Calc.calculate(l, ctx).getMaxHit();
		l.set(Slot.AMMO, arrows);
		assertEquals(without, Calc.calculate(l, ctx).getMaxHit());
	}

	@Test
	public void salveOverridesSlayerHelmOnUndead()
	{
		Gear w = weapon(1, "test sword", "slash sword", 4, "chop,slash,aggressive");
		w.setMeleeStr(100);
		Outfit l = meleeLoadout(w, "chop,slash,aggressive");
		l.set(Slot.HEAD, item(11864, "slayer helmet", Slot.HEAD));
		l.set(Slot.NECK, item(10588, "salve amulet (e)", Slot.NECK));

		Context plain = TestFactories.combatContext(monster(1, 0), MAXED, false, true, piety());
		Context undeadOnTask = TestFactories.combatContext(monster(1, 0, "undead"), MAXED, true, true, piety());

		Outfit bare = meleeLoadout(w, "chop,slash,aggressive");
		int base = Calc.calculate(bare, plain).getMaxHit();
		// Salve (e) is x1.2 and does not stack with the slayer helmet's 7/6.
		assertEquals(base * 6 / 5, Calc.calculate(l, undeadOnTask).getMaxHit());
	}

	@Test
	public void voidMeleeBoostsEffectiveLevels()
	{
		Gear w = weapon(1, "test sword", "slash sword", 4, "chop,slash,aggressive");
		w.setMeleeStr(100);
		Context ctx = TestFactories.combatContext(monster(1, 0), MAXED, false, false, null);
		Outfit l = meleeLoadout(w, "chop,slash,aggressive");
		int base = Calc.calculate(l, ctx).getMaxHit();

		l.set(Slot.HEAD, item(11665, "void melee helm", Slot.HEAD));
		l.set(Slot.BODY, item(8839, "void knight top", Slot.BODY));
		l.set(Slot.LEGS, item(8840, "void knight robe", Slot.LEGS));
		l.set(Slot.HANDS, item(8842, "void knight gloves", Slot.HANDS));
		// 99 + 3 + 8 = 110 -> x1.1 = 121; floor((121*164+320)/640) = 31 vs floor((110*164+320)/640) = 28
		assertEquals(28, base);
		assertEquals(31, Calc.calculate(l, ctx).getMaxHit());
	}

	@Test
	public void scytheHitsThreeTimesOnLargeTargets()
	{
		Gear scythe = weapon(22325, "scythe of vitur", "scythe", 5, "chop,slash,aggressive");
		scythe.setMeleeStr(75);
		Monster small = monster(1, 0);
		Monster large = monster(1, 0);
		large.setSize(3);
		Outfit l = meleeLoadout(scythe, "chop,slash,aggressive");
		double one = Calc.calculate(l, TestFactories.combatContext(small, MAXED, false, true, piety())).getDps();
		double three = Calc.calculate(l, TestFactories.combatContext(large, MAXED, false, true, piety())).getDps();
		assertTrue(three > one * 1.7);
	}

	@Test
	public void poweredStaffAndAutocast()
	{
		Gear sang = weapon(22323, "sanguinesti staff", "powered staff", 4, "accurate,magic,accurate");
		Context ctx = TestFactories.combatContext(monster(1, 0), MAXED, false, false, null);
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, sang);
		l.setStyle(Style.parse("accurate,magic,accurate"));
		// Base 33; the 20% +8 damage roll can reach 41.
		assertEquals(41, Calc.calculate(l, ctx).getMaxHit());

		Gear staff = weapon(1381, "staff of fire", "staff", 5, "spell,magic,magic");
		staff.setMagicStr(10);
		Spell surge = new Spell();
		surge.setName("fire surge");
		surge.setSpellbook("standard");
		surge.setMaxHit(24);
		Outfit cast = new Outfit();
		cast.set(Slot.WEAPON, staff);
		cast.setStyle(Style.parse("spell,magic,magic"));
		cast.setSpell(surge);
		// 24 * 1.10 = 26.4 -> 26
		Dps r = Calc.calculate(cast, ctx);
		assertEquals(26, r.getMaxHit());
		assertEquals(5, r.getAttackSpeedTicks());
	}

	@Test
	public void atlatlUsesStrengthAndMeleeStrengthBonus()
	{
		Gear atlatl = weapon(29000, "eclipse atlatl", "bow", 4, "rapid,ranged,rapid");
		atlatl.setRangedBonus(87);
		atlatl.setMeleeStr(40);
		Gear strengthAmulet = item(1725, "amulet of strength", Slot.NECK);
		strengthAmulet.setMeleeStr(100);
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, atlatl);
		l.set(Slot.NECK, strengthAmulet);
		l.setStyle(Style.parse("rapid,ranged,rapid"));
		Context ctx = TestFactories.combatContext(monster(1, 0), MAXED, false, true, piety());
		// Strength 99 + super combat = 118; x1.23 (rigour damage) = 145; + 0 (rapid) + 8 = 153
		// max = floor((153 * (140 + 64) + 320) / 640) = 49
		Dps r = Calc.calculate(l, ctx);
		assertEquals(49, r.getMaxHit());
		assertEquals(3, r.getAttackSpeedTicks());
		assertEquals(Style.Type.ATLATL, Weapons.tabType(atlatl, l.getStyle()));
	}

	@Test
	public void eclipseMoonSetAddsBurnDamage()
	{
		Gear atlatl = weapon(29000, "eclipse atlatl", "bow", 4, "rapid,ranged,rapid");
		atlatl.setMeleeStr(40);
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, atlatl);
		l.setStyle(Style.parse("rapid,ranged,rapid"));
		Context ctx = TestFactories.combatContext(monster(50, 0), MAXED, false, true, piety());
		Dps without = Calc.calculate(l, ctx);
		l.set(Slot.HEAD, item(29010, "eclipse moon helm", Slot.HEAD));
		l.set(Slot.BODY, item(29004, "eclipse moon chestplate", Slot.BODY));
		l.set(Slot.LEGS, item(29007, "eclipse moon tassets", Slot.LEGS));
		Dps with = Calc.calculate(l, ctx);
		// Burns are damage over time, not part of the hit: 20% of successful attacks add 10 damage over
		// 40 ticks, limited to five stacks. The target's HP is unknown here, so the long-run rate applies.
		assertEquals(without.getAverageHit(), with.getAverageHit(), 1e-9);
		double acc = without.getAccuracy();
		double stacks = 0.2 * acc / 3 * 40;
		double p = Math.exp(-stacks);
		double capped = 0;
		double below = 0;
		for (int n = 0; n < 5; n++)
		{
			capped += n * p;
			below += p;
			p *= stacks / (n + 1);
		}
		capped += 5 * (1 - below);
		double perTick = 0.2 * acc / 3 * 10 * capped / stacks;
		assertEquals(without.getDps() + perTick / 0.6, with.getDps(), 1e-9);
		assertTrue(with.getMaxHitDetail().contains("burn"));
	}

	/** Percentages are whole-number steps: a level or base hit that lands exactly on one is never a fraction short. */
	@Test
	public void percentageBoostsLandOnExactWholeNumbers()
	{
		// Strength boosted to exactly 100 under a 15% prayer is 115, +3 aggressive +8 = 126.
		// max = floor((126 * (137 + 64) + 320) / 640) = 40; an effective 114 would give 39.
		Gear sword = weapon(1, "test sword", "slash sword", 4, "chop,slash,aggressive");
		sword.setMeleeStr(137);
		java.util.Map<com.bestgearsetup.data.Combat, com.bestgearsetup.data.OffensivePrayer> prayers =
			new java.util.EnumMap<>(com.bestgearsetup.data.Combat.class);
		prayers.put(com.bestgearsetup.data.Combat.MELEE, new com.bestgearsetup.data.OffensivePrayer("ultimate strength", 0, 15, 31, 70));
		Context melee = new Context(monster(1, 0), MAXED, false, 99, 100, 99, 99, prayers, false);
		assertEquals(40, Calc.calculate(meleeLoadout(sword, "chop,slash,aggressive"), melee).getMaxHit());

		// Magic damage: base and total percentage pairs whose product is a whole number.
		int[][] cases = {{25, 16, 29}, {45, 40, 63}, {50, 16, 58}, {50, 82, 91}, {24, 10, 26}};
		for (int[] c : cases)
		{
			Gear staff = weapon(1381, "staff of fire", "staff", 5, "spell,magic,magic");
			staff.setMagicStr(c[1]);
			Spell spell = new Spell();
			spell.setName("test spell");
			spell.setSpellbook("standard");
			spell.setMaxHit(c[0]);
			Outfit cast = new Outfit();
			cast.set(Slot.WEAPON, staff);
			cast.setStyle(Style.parse("spell,magic,magic"));
			cast.setSpell(spell);
			Context ctx = TestFactories.combatContext(monster(1, 0), MAXED, false, false, null);
			assertEquals(c[0] + " at " + c[1] + "%", c[2], Calc.calculate(cast, ctx).getMaxHit());
		}
	}
}
