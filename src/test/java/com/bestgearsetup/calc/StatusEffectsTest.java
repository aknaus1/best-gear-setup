package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Spell;
import com.bestgearsetup.data.Immunities;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

/** Poison, venom and burn mechanics from the OSRS Wiki status-effect pages. */
public class StatusEffectsTest
{
	private static final double EPS = 1e-9;

	private static StatusEffects.Sources sources(double poison, int severity, double venom, double burn)
	{
		return new StatusEffects.Sources(poison, severity, venom, burn, 1, Collections.emptyList());
	}

	private static Monster target(int id, String name, int hp)
	{
		Monster m = monster(100, 50);
		m.setId(id);
		m.setName(name);
		m.setHitpoints(hp);
		return m;
	}

	private static Outfit loadout(Gear weapon, String style)
	{
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, weapon);
		l.setStyle(Style.parse(style));
		return l;
	}

	private static Context context(Monster m, CombatModifiers modifiers)
	{
		return TestFactories.combatContext(m, Levels.maxed(), false, false, null).withModifiers(modifiers);
	}

	@Test
	public void venomMatchesTheWikiDamageTable()
	{
		double[] totals = {0, 6, 14, 24, 36, 50, 66, 84, 104, 124};
		for (int n = 0; n < totals.length; n++)
		{
			assertEquals(totals[n], StatusEffects.Fight.venomCumulative(n), EPS);
		}
	}

	@Test
	public void unrefreshedPoisonTotalsMatchTheWiki()
	{
		// Severity 30 (p++ melee) 105, ranged (p) severity 6 deals 7, emerald bolts 75 or 87 with the Zaryte.
		int[][] cases = {{30, 105}, {20, 50}, {6, 7}, {25, 75}, {27, 87}, {26, 81}};
		for (int[] c : cases)
		{
			StatusEffects.Fight fight = new StatusEffects.Fight(sources(1e-15, c[0], 0, 0), 4);
			assertEquals("severity " + c[0], c[1], fight.poisonCumulative(200), 1e-6);
		}
		assertEquals(6, StatusEffects.Fight.poisonHit(30));
		assertEquals(5, StatusEffects.Fight.poisonHit(22));
	}

	@Test
	public void frequentReapplicationKeepsPoisonAtItsStartingDamage()
	{
		StatusEffects.Fight fight = new StatusEffects.Fight(sources(1, 30, 0, 0), 4);
		assertEquals(6.0 / 30, fight.steadyPerTick(), EPS);
		assertEquals(60, fight.poisonCumulative(10), EPS);
	}

	@Test
	public void killTimeIncludesDamageOverTimeButShortKillsGainLittle()
	{
		StatusEffects.Fight fight = new StatusEffects.Fight(sources(0, 0, 1, 0), 4);
		double longKill = fight.killTime(0.5, 20_000);
		double rate = 20_000 / longKill;
		// Long fights approach the 20-per-30-ticks venom cap.
		assertTrue(rate > 0.5 + 20.0 / 30 - 0.02);
		// 10 HP at 0.5 per tick takes 20 ticks; the first 6-damage venom hit lands within 30 ticks.
		double shortKill = fight.killTime(0.5, 10);
		assertTrue(shortKill > 13 && shortKill < 20);
		assertTrue(fight.damage(0) == 0);
	}

	/** Check the final bisection interval directly, including attacks that land partway through a tick. */
	@Test
	public void killTimeBracketsTheFirstLethalInstant()
	{
		double direct = 1.75;
		for (double speed : new double[]{3, 3.5, 3.75, 4})
		{
			StatusEffects.Fight fight = new StatusEffects.Fight(sources(0.2, 26, 0.1, 0.15), speed);
			for (int hp = 10; hp < 300; hp++)
			{
				double tick = fight.killTime(direct, hp);
				double earlier = tick - 0.001;
				assertTrue(direct * tick + fight.damage(tick) >= hp);
				assertTrue(direct * earlier + fight.damage(earlier) < hp);
			}
		}
	}

	/** More direct damage never takes longer to kill, so a stronger bonus never scores lower in the gear search. */
	@Test
	public void moreDamageNeverKillsSlower()
	{
		for (int hp : new int[]{20, 225, 1000})
		{
			for (StatusEffects.Sources s : Arrays.asList(sources(0, 0, 1, 0), sources(0.3, 20, 0, 0), sources(0.2, 10, 0.5, 0.3)))
			{
				StatusEffects.Fight fight = new StatusEffects.Fight(s, 4);
				double last = Double.POSITIVE_INFINITY;
				for (double direct = 0.05; direct < 20; direct *= 1.003)
				{
					double ticks = fight.killTime(direct, hp);
					assertTrue(hp + " HP at " + direct + ": " + ticks + " > " + last, ticks <= last);
					last = ticks;
				}
			}
		}
	}

	@Test
	public void bundledImmunitiesOverrideMissingMonsterFlags()
	{
		Immunities.Immunity vorkath = Immunities.of(target(8061, "vorkath", 750));
		assertTrue(vorkath.isPoisonImmune());
		assertTrue(vorkath.isVenomImmune());
		Immunities.Immunity rex = Immunities.of(target(2267, "dagannoth rex", 255));
		assertFalse(rex.isPoisonImmune());
		assertTrue(rex.isVenomBecomesPoison());
		Immunities.Immunity demon = Immunities.of(target(415, "abyssal demon (standard)", 150));
		assertFalse(demon.isVenomImmune());
		assertEquals(Immunities.BURN_NORMAL, Immunities.of(target(5862, "cerberus", 600)).getBurnImmunity());
		assertEquals(Immunities.BURN_STRONG, Immunities.of(target(7706, "tzkal-zuk", 1200)).getBurnImmunity());
		// Unknown ids fall back to the variant's base name.
		assertTrue(Immunities.of(target(999_999, "vorkath (test variant)", 750)).isVenomImmune());
	}

	@Test
	public void venomChancesFollowTheSerpentineHelmRules()
	{
		Monster demon = target(415, "abyssal demon (standard)", 150);
		Gear whip = weapon(4151, "abyssal whip", "whip", 4, "lash,slash,controlled");
		Outfit l = loadout(whip, "lash,slash,controlled");
		Context ctx = context(demon, CombatModifiers.NONE);
		StatusEffects.Sources ordinary = StatusEffects.sources(l, ctx, 0.8);
		assertFalse(ordinary.any());
		assertTrue(ordinary.getNotes().isEmpty());
		assertEquals(0, ordinary.getPoisonSeverity());
		l.set(Slot.HEAD, item(12931, "serpentine helm", Slot.HEAD));
		assertEquals(0.8 / 6, StatusEffects.sources(l, ctx, 0.8).getVenomChance(), EPS);
		Outfit dagger = loadout(weapon(1215, "dragon dagger", "stab sword", 4, "lunge,stab,aggressive"), "lunge,stab,aggressive");
		dagger.set(Slot.HEAD, item(12931, "serpentine helm", Slot.HEAD));
		Context poisoned = context(demon, CombatModifiers.builder().weaponPoison(WeaponPoison.POISON_PLUS_PLUS).build());
		assertEquals(0.4, StatusEffects.sources(dagger, poisoned, 0.8).getVenomChance(), EPS);
		Gear pipe = weapon(12926, "toxic blowpipe", "thrown", 3, "rapid,ranged,rapid");
		Outfit blowpipe = loadout(pipe, "rapid,ranged,rapid");
		assertEquals(0.25 * 0.7, StatusEffects.sources(blowpipe, ctx, 0.7).getVenomChance(), EPS);
		blowpipe.set(Slot.HEAD, item(12931, "serpentine helm", Slot.HEAD));
		assertEquals(0.7, StatusEffects.sources(blowpipe, ctx, 0.7).getVenomChance(), EPS);
	}

	@Test
	public void poisonSourcesUseTheirChanceAndSeverity()
	{
		Monster demon = target(415, "abyssal demon (standard)", 150);
		Context ctx = context(demon, CombatModifiers.builder().weaponPoison(WeaponPoison.POISON_PLUS_PLUS).build());
		StatusEffects.Sources dagger = StatusEffects.sources(
			loadout(weapon(1215, "dragon dagger", "stab sword", 4, "lunge,stab,aggressive"), "lunge,stab,aggressive"), ctx, 0.8);
		assertEquals(0.2, dagger.getPoisonChance(), EPS);
		assertEquals(30, dagger.getPoisonSeverity());
		// Poisoned ranged ammunition: 1/8 per successful hit, severity lowered by 14.
		Gear bow = weapon(861, "magic shortbow", "bow", 4, "rapid,ranged,rapid");
		bow.setAmmunition(Arrays.asList(892));
		Outfit ranged = loadout(bow, "rapid,ranged,rapid");
		ranged.set(Slot.AMMO, item(892, "rune arrow", Slot.AMMO));
		StatusEffects.Sources arrows = StatusEffects.sources(ranged, ctx, 0.8);
		assertEquals(0.1, arrows.getPoisonChance(), EPS);
		assertEquals(16, arrows.getPoisonSeverity());
		// Emerald bolts: 55% of successful hits, severity 25 (27 with the Zaryte crossbow), never lowered.
		Gear zcb = weapon(26374, "zaryte crossbow", "crossbow", 5, "rapid,ranged,rapid");
		zcb.setAmmunition(Arrays.asList(9241));
		Outfit bolts = loadout(zcb, "rapid,ranged,rapid");
		bolts.set(Slot.AMMO, item(9241, "emerald bolts (e)", Slot.AMMO));
		StatusEffects.Sources emerald = StatusEffects.sources(bolts, context(demon, CombatModifiers.NONE), 0.5);
		assertEquals(0.275, emerald.getPoisonChance(), EPS);
		assertEquals(27, emerald.getPoisonSeverity());
		// Smoke Barrage with an ancient sceptre: 1/8, severity 22.
		Gear sceptre = weapon(28264, "smoke ancient sceptre", "staff", 4, "spell,magic,magic");
		Outfit smoke = loadout(sceptre, "spell,magic,magic");
		Spell barrage = new Spell();
		barrage.setName("smoke barrage");
		barrage.setSpellbook("ancient");
		smoke.setSpell(barrage);
		StatusEffects.Sources magic = StatusEffects.sources(smoke, context(demon, CombatModifiers.NONE), 0.8);
		assertEquals(0.1, magic.getPoisonChance(), EPS);
		assertEquals(22, magic.getPoisonSeverity());
	}

	@Test
	public void immuneTargetsTakeNoPoisonOrVenomAndVenomBecomesPoisonWhereListed()
	{
		Gear pipe = weapon(12926, "toxic blowpipe", "thrown", 3, "rapid,ranged,rapid");
		Outfit blowpipe = loadout(pipe, "rapid,ranged,rapid");
		assertFalse(StatusEffects.sources(blowpipe, context(target(8061, "vorkath", 750), CombatModifiers.NONE), 0.7).any());
		StatusEffects.Sources rex = StatusEffects.sources(blowpipe,
			context(target(2267, "dagannoth rex", 255), CombatModifiers.NONE), 0.8);
		assertEquals(0, rex.getVenomChance(), EPS);
		assertEquals(0.2, rex.getPoisonChance(), EPS);
		assertEquals(26, rex.getPoisonSeverity());
	}

	@Test
	public void burnsRespectSeverityImmunityAndRangedImmunity()
	{
		Outfit atlatl = loadout(weapon(29000, "eclipse atlatl", "bow", 4, "rapid,ranged,rapid"), "rapid,ranged,rapid");
		atlatl.set(Slot.HEAD, item(29010, "eclipse moon helm", Slot.HEAD));
		atlatl.set(Slot.BODY, item(29004, "eclipse moon chestplate", Slot.BODY));
		atlatl.set(Slot.LEGS, item(29007, "eclipse moon tassets", Slot.LEGS));
		// Cerberus resists normal burns only; the Eclipse burn is strong.
		assertTrue(StatusEffects.sources(atlatl, context(target(5862, "cerberus", 600), CombatModifiers.NONE), 0.8).any());
		assertFalse(StatusEffects.sources(atlatl, context(target(7706, "tzkal-zuk", 1200), CombatModifiers.NONE), 0.8).any());
		Monster tekton = target(7540, "tekton (normal)", 300);
		assertEquals(0, StatusEffects.burnFactor(atlatl, context(tekton, CombatModifiers.NONE), Immunities.BURN_STRONG), EPS);
		// Burning claws' special burn is normal severity, so Cerberus takes none of it.
		assertEquals(0, StatusEffects.burnFactor(atlatl, context(target(5862, "cerberus", 600), CombatModifiers.NONE),
			Immunities.BURN_NORMAL), EPS);
	}

	@Test
	public void venomRaisesWholeFightDpsOnSusceptibleTargetsOnly()
	{
		Gear pipe = weapon(12926, "toxic blowpipe", "thrown", 3, "rapid,ranged,rapid");
		pipe.setRangedBonus(30);
		pipe.setRangedStr(40);
		Outfit l = loadout(pipe, "rapid,ranged,rapid");
		l.set(Slot.HEAD, item(12931, "serpentine helm", Slot.HEAD));
		Monster demon = target(415, "abyssal demon (standard)", 150);
		Dps withVenom = Calc.calculate(l, context(demon, CombatModifiers.NONE));
		Dps direct = Calc.snapshot(l, context(demon, CombatModifiers.NONE));
		assertTrue(withVenom.getDps() > direct.getDps());
		assertTrue(withVenom.getMaxHitDetail().contains("venom"));
		Monster vorkath = target(8061, "vorkath", 750);
		assertEquals(Calc.snapshot(l, context(vorkath, CombatModifiers.NONE)).getDps(),
			Calc.calculate(l, context(vorkath, CombatModifiers.NONE)).getDps(), EPS);
	}

	@Test
	public void iceAncientSceptreGainsAccuracyOnlyAgainstFreezableTargets()
	{
		Gear sceptre = weapon(28262, "ice ancient sceptre", "staff", 4, "spell,magic,magic");
		sceptre.setMagicBonus(20);
		Outfit l = loadout(sceptre, "spell,magic,magic");
		Spell barrage = new Spell();
		barrage.setName("ice barrage");
		barrage.setSpellbook("ancient");
		barrage.setMaxHit(30);
		barrage.setLevel(94);
		l.setSpell(barrage);
		Monster ordinary = target(415, "abyssal demon (standard)", 150);
		double plain = Calc.snapshot(l.copy(), context(ordinary, CombatModifiers.NONE)).getAccuracy();
		Gear other = weapon(27624, "ancient sceptre", "staff", 4, "spell,magic,magic");
		other.setMagicBonus(20);
		Outfit baseline = l.copy();
		baseline.set(Slot.WEAPON, other);
		assertTrue(plain > Calc.snapshot(baseline, context(ordinary, CombatModifiers.NONE)).getAccuracy());
		Monster boss = target(8061, "vorkath", 750);
		boss.setAttributes(Collections.singletonList(attribute("boss")));
		assertEquals(Calc.snapshot(baseline, context(boss, CombatModifiers.NONE)).getAccuracy(),
			Calc.snapshot(l, context(boss, CombatModifiers.NONE)).getAccuracy(), EPS);
	}

	private static Monster.Attribute attribute(String name)
	{
		Monster.Attribute a = new Monster.Attribute();
		a.setName(name);
		return a;
	}
}
