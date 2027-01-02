package com.bestgearsetup.calc;

import static com.bestgearsetup.calc.TestData.item;
import static com.bestgearsetup.calc.TestData.monster;
import static com.bestgearsetup.calc.TestData.weapon;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Monsters;
import com.bestgearsetup.data.Phase;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Spell;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

/** Regression vectors and enumerated damage rolls independent of the calculator's averaging code. */
public class CombatMechanicsTest
{
	private static final double EPS = 1e-10;

	private static Outfit loadout(String name, String category, String style)
	{
		Gear w = weapon(40000, name, category, 5, style);
		w.setMeleeStr(100);
		w.setRangedStr(100);
		w.setStabBonus(100);
		w.setSlashBonus(100);
		w.setCrushBonus(100);
		w.setRangedBonus(100);
		w.setMagicBonus(100);
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, w);
		l.setStyle(Style.parse(style));
		return l;
	}

	private static Context context(Monster target)
	{
		return TestFactories.combatContext(target, Levels.maxed(), false, false, null);
	}

	private static void spell(Outfit l, String name, String book, int max)
	{
		Spell s = new Spell();
		s.setName(name);
		s.setSpellbook(book);
		s.setMaxHit(max);
		l.setSpell(s);
	}

	private static double mean(int min, int max, IntUnaryOperator transform)
	{
		long sum = 0;
		for (int roll = min; roll <= max; roll++)
		{
			sum += transform.applyAsInt(roll);
		}
		return sum / (max - min + 1.0);
	}

	private static void set(Outfit l, String head, String body, String legs)
	{
		l.set(Slot.HEAD, item(40001, head, Slot.HEAD));
		l.set(Slot.BODY, item(40002, body, Slot.BODY));
		l.set(Slot.LEGS, item(40003, legs, Slot.LEGS));
	}

	@Test
	public void fangOnlyRerollsStabAndUsesToaAccuracyRules()
	{
		Outfit fang = loadout("osmumten's fang", "stab sword", "slash,slash,aggressive");
		Monster m = monster(200, 100);
		Dps slash = Calc.calculate(fang, context(m));
		Outfit sword = loadout("ordinary sword", "slash sword", "slash,slash,aggressive");
		assertEquals(Calc.calculate(sword, context(m)).getAccuracy(), slash.getAccuracy(), EPS);
		assertEquals(24, slash.getMaxHit());
		assertEquals(slash.getAccuracy() * 14, slash.getAverageHit(), EPS);
		fang.setStyle(Style.parse("stab,stab,aggressive"));
		Dps outside = Calc.calculate(fang, context(m));
		assertTrue(outside.getAccuracy() > slash.getAccuracy());
		m.setId(11719);
		assertEquals(1 - Math.pow(1 - slash.getAccuracy(), 2), Calc.calculate(fang, context(m)).getAccuracy(), EPS);
	}

	@Test
	public void kerisCriticalRollIsTransformedBeforeBossCaps()
	{
		Monster m = monster(100, 20, "kalphite");
		Outfit l = loadout("keris", "dagger", "stab,stab,aggressive");
		Dps normal = Calc.calculate(l, context(m));
		assertEquals(111, normal.getMaxHit());
		double expected = (50 * mean(0, 37, h -> Math.max(1, h))
			+ mean(0, 37, h -> Math.max(1, h * 3))) / 51;
		assertEquals(normal.getAccuracy() * expected, normal.getAverageHit(), EPS);
		m.setId(2042);
		double capped = (50 * mean(0, 37, h -> Math.max(1, h))
			+ mean(0, 37, h -> h * 3 > 50 ? 0 : Math.max(1, h * 3))) / 51;
		int rerolls = 37 - 16;
		capped += rerolls * 47.5 / 38 / 51;
		// Use a reachable halberd category to isolate the damage transform.
		l.getWeapon().setSubcategory("polearm");
		assertEquals(normal.getAccuracy() * capped, Calc.calculate(l, context(m)).getAverageHit(), EPS);
	}

	@Test
	public void conditionalAndIndependentSecondHitsDifferAtLowAccuracy()
	{
		Monster m = monster(300, 100);
		Outfit dual = loadout("dual macuahuitl", "blunt", "pummel,crush,aggressive");
		Dps conditional = Calc.calculate(dual, context(m));
		Outfit sulphur = loadout("sulphur blades", "slash sword", "slash,slash,aggressive");
		Dps independent = Calc.calculate(sulphur, context(m));
		double hit = mean(0, 14, h -> Math.max(1, h));
		double a = conditional.getAccuracy();
		assertEquals((a + a * a) * hit, conditional.getAverageHit(), EPS);
		assertEquals(2 * a * hit, independent.getAverageHit(), EPS);
		assertEquals(28, conditional.getMaxHit());
		assertTrue(independent.getDps() > conditional.getDps());
	}

	@Test
	public void bloodMoonUsesMeanSpeedAndThrallsStayIndependent()
	{
		Outfit l = loadout("dual macuahuitl", "blunt", "pummel,crush,aggressive");
		set(l, "blood moon helm", "blood moon chestplate", "blood moon tassets");
		Context ctx = context(monster(100, 20));
		Dps r = Calc.calculate(l, ctx);
		double a = r.getAccuracy();
		// Each roll is 0..99; either roll at 32 or below triggers one tick of reduction.
		int successfulPairs = 0;
		for (int first = 0; first < 100; first++)
		{
			for (int second = 0; second < 100; second++)
			{
				if (Math.min(first, second) <= 32)
				{
					successfulPairs++;
				}
			}
		}
		assertEquals(5511, successfulPairs);
		double firstOnly = a * (1 - a);
		double bothHits = a * a;
		double procChance = firstOnly * 33 / 100 + bothHits * successfulPairs / 10000;
		assertEquals(5 - procChance, r.getExpectedSpeedTicks(), EPS);
		assertEquals(r.getAverageHit() / (r.getExpectedSpeedTicks() * 0.6), r.getDps(), EPS);
		Context thrall = new Context(ctx.getMonster(), ctx.getLevels(), false, 99, 99, 99, 99, null, true);
		assertEquals(r.getDps() + Thrall.GREATER.getDps(), Calc.calculate(l, thrall).getDps(), EPS);
		// Base Magic 60 casts a superior thrall; the attack itself uses the boosted levels passed in.
		Context superior = new Context(ctx.getMonster(), new Levels(99, 99, 99, 99, 60, 99, 99, 99),
			false, 99, 99, 99, 99, null, true);
		assertEquals(r.getDps() + Thrall.SUPERIOR.getDps(), Calc.calculate(l, superior).getDps(), EPS);
	}

	@Test
	public void veracProcBypassesDefenceButStillHasEncounterMitigation()
	{
		Monster m = monster(300, 100);
		m.setId(7550);
		Outfit l = loadout("verac's flail", "flail", "pound,crush,aggressive");
		Dps ordinary = Calc.calculate(l, context(m));
		set(l, "verac's helm", "verac's brassard", "verac's plateskirt");
		Dps proc = Calc.calculate(l, context(m));
		assertEquals(0.75 * ordinary.getAccuracy() + 0.25, proc.getAccuracy(), EPS);
		assertEquals(0.75 * ordinary.getAverageHit() + 0.25 * mean(1, 29, h -> h / 3), proc.getAverageHit(), EPS);
	}

	@Test
	public void dharokScalesRolledHitsAtSelectedHpBeforeMitigation()
	{
		Outfit l = loadout("dharok's greataxe", "axe", "hack,slash,aggressive");
		set(l, "dharok's helm", "dharok's platebody", "dharok's platelegs");
		Context ctx = context(monster(100, 20));
		Dps full = Calc.calculate(l, ctx);
		Dps low = Calc.calculate(l, ctx.withModifiers(CombatModifiers.builder().currentHitpoints(1).build()));
		assertEquals(55, low.getMaxHit());
		assertEquals(low.getAccuracy() * mean(0, 28, h -> Math.max(1, h * 19702 / 10000)), low.getAverageHit(), EPS);
		assertTrue(low.getDps() > full.getDps() * 1.9);
	}

	@Test
	public void karilsCrossbowRollsAgainstHeavyRangedDefence()
	{
		Monster m = monster(100, 20);
		m.setDefHeavy(500);
		Outfit karil = loadout("karil's crossbow", "crossbow", "rapid,ranged,rapid");
		Outfit rune = loadout("rune crossbow", "crossbow", "rapid,ranged,rapid");
		double heavy = Calc.calculate(rune, context(m)).getAccuracy();
		assertEquals(heavy, Calc.calculate(karil, context(m)).getAccuracy(), EPS);
		m.setDefHeavy(0);
		assertTrue(Calc.calculate(karil, context(m)).getAccuracy() > heavy);
	}

	@Test
	public void barrowsDamnedProcsRequireCompleteSetsAndNecklace()
	{
		Outfit karil = loadout("karil's crossbow", "crossbow", "rapid,ranged,rapid");
		Monster m = monster(100, 20);
		m.setDefHeavy(500);
		Dps base = Calc.calculate(karil, context(m));
		set(karil, "karil's coif", "karil's leathertop", "karil's leatherskirt");
		assertEquals(base.getDps(), Calc.calculate(karil, context(m)).getDps(), EPS);
		karil.set(Slot.NECK, item(40005, "amulet of the damned", Slot.NECK));
		Dps proc = Calc.calculate(karil, context(m));
		assertEquals(base.getAverageHit() + 0.25 * base.getAccuracy() * mean(0, 27, h -> Math.max(1, h / 2)),
			proc.getAverageHit(), EPS);
		assertEquals(40, proc.getMaxHit());
		Outfit ahrim = loadout("ahrim's staff", "staff", "spell,magic,magic");
		spell(ahrim, "fire surge", "standard", 24);
		set(ahrim, "ahrim's hood", "ahrim's robetop", "ahrim's robeskirt");
		ahrim.set(Slot.NECK, karil.get(Slot.NECK));
		Dps magic = Calc.calculate(ahrim, context(m));
		assertEquals(31, magic.getMaxHit());
		assertEquals(magic.getAccuracy() * (0.75 * mean(0, 24, h -> Math.max(1, h))
			+ 0.25 * mean(0, 24, h -> Math.max(1, h * 13 / 10))), magic.getAverageHit(), EPS);
	}

	@Test
	public void shadowCapsGearDamageAndUsesFourTimesStatsOnlyInsideToa()
	{
		Outfit l = loadout("tumeken's shadow", "powered staff", "accurate,magic,accurate");
		l.getWeapon().setTwoHanded(true);
		l.getWeapon().setMagicStr(20);
		Monster m = monster(100, 20);
		Dps outside = Calc.calculate(l, context(m));
		assertEquals(54, outside.getMaxHit());
		m.setId(11719);
		Dps inside = Calc.calculate(l, context(m));
		assertEquals(61, inside.getMaxHit());
		assertTrue(inside.getAccuracy() > outside.getAccuracy());
		l.getWeapon().setMagicStr(80);
		assertEquals(68, Calc.calculate(l, context(m)).getMaxHit());
	}

	@Test
	public void elementalWeaknessIsAdditiveToBaseRollAndMagicSalveDamage()
	{
		Outfit l = loadout("smoke battlestaff", "staff", "spell,magic,magic");
		l.getWeapon().setMagicStr(100);
		spell(l, "fire surge", "standard", 24);
		l.set(Slot.NECK, item(40006, "salve amulet(ei)", Slot.NECK));
		Monster m = monster(100, 20, "undead");
		m.setWeaknessType("fire");
		m.setWeakness(50);
		Dps r = Calc.calculate(l, context(m));
		assertEquals(67, r.getMaxHit()); // floor(24 * 2.30) + floor(24 * .50).
		l.set(Slot.SHIELD, item(40007, "tome of fire", Slot.SHIELD));
		assertEquals(73, Calc.calculate(l, context(m)).getMaxHit());
		spell(l, "water surge", "standard", 22);
		assertEquals(55, Calc.calculate(l, context(m)).getMaxHit()); // scales to fire-tier base 24.
	}

	@Test
	public void dynamicSpellsChaosGauntletsAndSunfireMinimumApplyInOrder()
	{
		Outfit l = loadout("ordinary staff", "staff", "spell,magic,magic");
		spell(l, "wind bolt", "standard", 9);
		l.set(Slot.HANDS, item(40006, "chaos gauntlets", Slot.HANDS));
		assertEquals(15, Calc.calculate(l, context(monster(100, 20))).getMaxHit());
		spell(l, "fire surge", "standard", 24);
		l.set(Slot.HANDS, null);
		l.set(Slot.SHIELD, item(40007, "tome of fire", Slot.SHIELD));
		Dps r = Calc.calculate(l, context(monster(100, 20))
			.withModifiers(CombatModifiers.builder().sunfireRunes(true).build()));
		assertEquals(26, r.getMaxHit());
		assertEquals(r.getAccuracy() * 14, r.getAverageHit(), EPS); // uniform 2..26.
	}

	@Test
	public void brimstoneAndMagicDefenceExceptionsChangeAccuracy()
	{
		Outfit l = loadout("trident of the seas", "powered staff", "accurate,magic,accurate");
		Monster m = monster(200, 20);
		m.setMagicLevel(1);
		m.setName("fragment of seren");
		Dps defenceBased = Calc.calculate(l, context(m));
		m.setName("ordinary monster");
		Dps magicBased = Calc.calculate(l, context(m));
		assertTrue(magicBased.getAccuracy() > defenceBased.getAccuracy());
		l.set(Slot.RING, item(40008, "brimstone ring", Slot.RING));
		assertTrue(Calc.calculate(l, context(m)).getAccuracy() > magicBased.getAccuracy());
	}

	@Test
	public void zoryasTomeScalesWithMagicLevel()
	{
		Gear tome = weapon(34725, "zorya's tome", "powered staff", 3, "accurate,magic,accurate");
		assertEquals(24, Weapons.poweredStaffMaxHit(tome, 99)); // floor(99 / 3) - 9.
		assertEquals(19, Weapons.poweredStaffMaxHit(tome, 85));
		assertEquals(18, Weapons.poweredStaffMaxHit(tome, 81));
	}

	@Test
	public void demonbaneHonoursVulnerabilityAndScorchingBow()
	{
		Monster m = monster(100, 20, "demon");
		m.setName("duke sucellus");
		Outfit l = loadout("emberlight", "slash sword", "slash,slash,aggressive");
		assertEquals(41, Calc.calculate(l, context(m)).getMaxHit()); // floor(28 * 1.49).
		l = loadout("scorching bow", "bow", "rapid,ranged,rapid");
		assertEquals(32, Calc.calculate(l, context(m)).getMaxHit()); // floor(27 * 1.21).
	}

	private static Monster archive(String name) throws Exception
	{
		return Monsters.get(RuneLiteAPI.GSON).monster(name).copy();
	}

	@Test
	public void emberlightOnXarthWithZeal() throws Exception
	{
		Outfit melee = loadout("emberlight", "slash sword", "lunge,stab,controlled");
		melee.getWeapon().setMeleeStr(86);
		var prayers = TestData.piety();
		prayers.put(Combat.MELEE, new com.bestgearsetup.data.OffensivePrayer("zeal", 25, 28, 84, 1));
		Context fight = new Context(archive("xarth"), Levels.maxed(), false, 118, 118, 99, 99, prayers, false);
		// Effective strength 160, base hit 38. Full demonbane would incorrectly give 64.
		assertEquals(59, Calc.calculate(melee, fight).getMaxHit());
	}

	@Test
	public void demonbaneScalesBeforeTruncatingTheRoll() throws Exception
	{
		Monster dread = archive("dreadnoth the jellied");
		Outfit melee = loadout("emberlight", "slash sword", "slash,slash,aggressive");
		melee.getWeapon().setMeleeStr(104); // Base 29. At 17.5% it reaches 34, at 17% only 33.
		Dps hit = Calc.calculate(melee, context(dread));
		assertEquals(34, hit.getMaxHit());
		assertEquals(HitChance.single(107L * 164 * 1175 / 1000, 134L * (dread.getDefSlash() + 64)),
			hit.getAccuracy(), EPS);
		Outfit bow = loadout("scorching bow", "bow", "rapid,ranged,rapid");
		assertEquals(29, Calc.calculate(bow, context(dread)).getMaxHit()); // 27 x 1.075
		for (String name : Arrays.asList("xarth", "ocellus (phase 1)", "ocellus (phase 3)"))
		{
			assertEquals(name, 45, Calc.calculate(melee, context(archive(name))).getMaxHit());
			assertEquals(name, 33, Calc.calculate(bow, context(archive(name))).getMaxHit());
		}
		assertEquals(29, Calc.calculate(melee, context(archive("ocellus (phase 2)"))).getMaxHit());
		Outfit staff = loadout("purging staff", "staff", "spell,magic,magic");
		spell(staff, "dark demonbane", "arceuus", 30);
		var marked = context(archive("xarth")).withModifiers(CombatModifiers.builder().markOfDarkness(true).build());
		Dps cast = Calc.calculate(staff, marked);
		assertEquals(42, cast.getMaxHit());
		assertEquals(mean(0, 30, roll -> Math.max(1, roll * 14 / 10)) * cast.getAccuracy(), cast.getAverageHit(), EPS);
		dread.setDemonbaneVulnerability(0);
		assertEquals(29, Calc.calculate(melee, context(dread)).getMaxHit());
	}

	@Test
	public void xarthDefendsWithDrainableDefenceAndBothGuardiansBlockAncients() throws Exception
	{
		Outfit staff = loadout("ancient staff", "staff", "spell,magic,magic");
		spell(staff, "ice barrage", "ancient", 30);
		Monster xarth = archive("xarth");
		Dps initial = Calc.calculate(staff, context(xarth));
		xarth.setMagicLevel(1);
		assertEquals(initial.getAccuracy(), Calc.calculate(staff, context(xarth)).getAccuracy(), EPS);
		xarth.setDefenceLevel(Rules.defenceFloor(xarth));
		assertEquals(102, xarth.getDefenceLevel());
		assertTrue(Calc.calculate(staff, context(xarth)).getAccuracy() > initial.getAccuracy());
		for (String form : Arrays.asList("flying", "grounded"))
		{
			Monster target = archive("archive guardian (" + form + ")");
			spell(staff, "ice barrage", "ancient", 30);
			for (Style style : Arrays.asList(Style.MANUAL_CAST, Style.parse("spell,magic,magic")))
			{
				staff.setStyle(style);
				assertEquals(0, Calc.calculate(staff, context(target)).getDps(), 0);
			}
			var data = TestData.gameData(Collections.singletonList(staff.getWeapon()), Collections.singletonList(staff.getSpell()));
			var settings = Limits.builder().spellbooks(Collections.singleton("ancient")).build();
			assertTrue(SpellRules.autocastSpells(data, 99, target, settings).isEmpty());
			assertFalse(SpellRules.autocastSpells(data, 99, xarth, settings).isEmpty());
			spell(staff, "fire surge", "standard", 24);
			assertEquals(43, Calc.calculate(staff, context(target)).getMaxHit());
		}
	}

	@Test
	public void borkLosesArmourAndOnlyMeleeAlwaysLandsWhileStunned() throws Exception
	{
		Monster bork = archive("bork");
		Outfit melee = loadout("sword", "slash sword", "slash,slash,aggressive");
		Outfit ranged = loadout("bow", "bow", "rapid,ranged,rapid");
		Outfit magic = loadout("trident of the seas", "powered staff", "accurate,magic,accurate");
		int extra = 0;
		for (Phase phase : Arrays.asList(Phase.STANDARD, Phase.BORK_75, Phase.BORK_50, Phase.BORK_25))
		{
			bork.setPhase(phase);
			assertEquals(20 - extra, Calc.calculate(melee, context(bork)).getMaxHit());
			assertEquals(19 - extra, Calc.calculate(ranged, context(bork)).getMaxHit());
			assertEquals(28 - extra, Calc.calculate(magic, context(bork)).getMaxHit());
			assertTrue(Calc.calculate(melee, context(bork)).getAccuracy() < 1);
			extra += 2;
		}
		bork.setPhase(Phase.BORK_STUNNED);
		assertTrue(EncounterPhases.applies(bork, Phase.BORK_STUNNED));
		Dps hit = Calc.calculate(melee, context(bork));
		assertEquals(1, hit.getAccuracy(), 0);
		assertEquals(28, hit.getMaxHit());
		assertTrue(hit.getAverageHit() < hit.getMaxHit());
		assertEquals(27, Calc.calculate(ranged, context(bork)).getMaxHit());
		assertTrue(Calc.calculate(ranged, context(bork)).getAccuracy() < 1);
		assertTrue(Calc.calculate(magic, context(bork)).getAccuracy() < 1);
	}

	@Test
	public void voidCreaturesUseDistinctMaxHitConditionsAndRawBonuses() throws Exception
	{
		Outfit melee = loadout("sword", "slash sword", "slash,slash,aggressive");
		Outfit ranged = loadout("bow", "bow", "rapid,ranged,rapid");
		Outfit magic = loadout("tumeken's shadow", "powered staff", "accurate,magic,accurate");
		for (Outfit kit : Arrays.asList(melee, ranged, magic))
		{
			assertMax(true, kit, "void rift");
			assertMax(kit == ranged, kit, "void siphon");
			assertMax(false, kit, "void augmenter");
		}
		magic.getWeapon().setMagicBonus(101);
		assertMax(true, magic, "void augmenter");
		magic.getWeapon().setSlashBonus(102);
		assertMax(false, magic, "void augmenter");
		// A lower Magic item wins because it keeps Magic ahead of Slash.
		Gear hybrid = item(40001, "hybrid", Slot.BODY);
		hybrid.setMagicBonus(10);
		hybrid.setSlashBonus(20);
		Gear robe = item(40002, "robe", Slot.BODY);
		robe.setMagicBonus(5);
		var data = TestData.gameData(Arrays.asList(magic.getWeapon(), hybrid, robe), Collections.emptyList());
		var search = Optimizers.of(data, context(archive("void augmenter")), Limits.builder().mode(SearchMode.UNLIMITED).build(),
			id -> false, Gear::getPrice);
		assertEquals(robe, search.optimize(Combat.MAGIC, () -> false, done -> { }).get(0).getLoadout().get(Slot.BODY));
	}

	private static void assertMax(boolean guaranteed, Outfit kit, String name) throws Exception
	{
		Dps hit = Calc.calculate(kit, context(archive(name)));
		assertTrue(name, hit.getMaxHit() > 0);
		assertEquals(name, guaranteed, hit.getAccuracy() == 1);
		assertEquals(name, guaranteed, hit.getAverageHit() == hit.getMaxHit());
	}

	@Test
	public void wildernessBuffIsExplicitAndSoulreaperAddsToPrayerStrength()
	{
		Monster m = monster(100, 20);
		Outfit l = loadout("ursine chainmace", "blunt", "pummel,crush,aggressive");
		Context ctx = context(m);
		assertEquals(28, Calc.calculate(l, ctx).getMaxHit());
		assertEquals(42, Calc.calculate(l, ctx.withModifiers(CombatModifiers.builder().wilderness(true).build())).getMaxHit());
		l.getWeapon().setName("soulreaper axe");
		assertEquals(36, Calc.calculate(l,
			ctx.withModifiers(CombatModifiers.builder().soulreaperStacks(5).build())).getMaxHit());
	}

	@Test
	public void ratWeaponsCannotDamageOtherMonstersAndScurriusRatsTakeOneTickAttacks()
	{
		Outfit l = loadout("bone mace", "blunt", "pummel,crush,aggressive");
		assertEquals(0, Calc.calculate(l, context(monster(100, 20))).getDps(), 0);
		Monster rat = monster(100, 20, "rat");
		rat.setId(7223);
		rat.setHitpoints(15);
		Dps r = Calc.calculate(l, context(rat));
		assertEquals(15, r.getMaxHit());
		assertEquals(25, r.getDps(), EPS);
		assertEquals(1, r.getAttackSpeedTicks());
	}

	@Test
	public void moonArmourAppliesPerHitAndDoesNotModifyMagic()
	{
		Monster m = monster(100, 20);
		m.setId(13012);
		Outfit l = loadout("sulphur blades", "slash sword", "slash,slash,aggressive");
		Dps eclipse = Calc.calculate(l, context(m));
		assertEquals(16, eclipse.getMaxHit());
		assertEquals(2 * eclipse.getAccuracy() * mean(0, 14, h -> Math.max(0, Math.max(1, h) - 6)), eclipse.getAverageHit(), EPS);
		m.setId(13013);
		Dps blue = Calc.calculate(l, context(m));
		assertEquals(38, blue.getMaxHit());
		assertEquals(2 * blue.getAccuracy() * mean(0, 14, h -> Math.max(1, h) + 5), blue.getAverageHit(), EPS);
		Outfit staff = loadout("trident of the seas", "powered staff", "accurate,magic,accurate");
		assertEquals(28, Calc.calculate(staff, context(m)).getMaxHit());
	}

	@Test
	public void scytheHitsTheEjectedCoreOnceAndTheStandingWardenThreeTimes() throws Exception
	{
		Outfit scythe = loadout("scythe of vitur", "scythe", "chop,slash,aggressive");
		var settings = Scaling.Settings.builder().toaRaidLevel(300).build();
		var monsters = Monsters.get(RuneLiteAPI.GSON);
		for (String warden : new String[]{"elidinis' warden", "tumeken's warden"})
		{
			Monster record = monsters.monster(warden + " (core-ejected)");
			Monster core = Scaling.apply(record, settings);
			assertEquals(1, core.getSize());
			assertEquals(5, record.getSize());
			assertEquals(5850, core.getHitpoints());
			Dps hit = Calc.calculate(scythe, context(core));
			// 110 effective strength, +100 melee strength. The first hit caps at 28.
			assertEquals(28, hit.getMaxHit());
			assertEquals(hit.getMaxHit(), hit.getAverageHit(), EPS);
			Monster standing = Scaling.apply(monsters.monster(warden + " (phase 3)"), settings);
			assertEquals(5, standing.getSize());
			assertEquals(28 + 14 + 7, Calc.calculate(scythe, context(standing)).getMaxHit());
		}
	}

	@Test
	public void wardenVariantNamesOverrideConflictingApiIds()
	{
		Monster m = monster(100, 20);
		m.setId(11755);
		m.setName("elidinis' warden (phase 3)");
		assertFalse(Rules.wardenCore(m));
		assertFalse(Rules.alwaysMax(m, Combat.MELEE));
		m.setId(11748);
		m.setName("tumeken's warden (phase 2)");
		assertTrue(Rules.wardenP2(m));
		Outfit l = loadout("magic shortbow", "bow", "rapid,ranged,rapid");
		Dps r = Calc.calculate(l, context(m));
		assertEquals(1, r.getAccuracy(), 0);
		assertEquals(11, r.getMaxHit());
		assertEquals(8.5, r.getAverageHit(), EPS); // attack 17548, defence 9156 -> range 6..11.
		m.setId(11759);
		m.setName("elidinis' warden (core-ejected)");
		assertTrue(Rules.wardenCore(m));
	}

	@Test
	public void optimizerFindsCompleteVeracSetDespiteItsZeroOffensiveStats()
	{
		Outfit l = loadout("verac's flail", "flail", "pound,crush,aggressive");
		set(l, "verac's helm", "verac's brassard", "verac's plateskirt");
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED).build();
		Setup r = com.bestgearsetup.calc.Optimizers.of(TestData.gameData(Arrays.asList(l.getWeapon(), l.get(Slot.HEAD), l.get(Slot.BODY),
			l.get(Slot.LEGS)), Collections.emptyList()), context(monster(300, 100)), settings, id -> false, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertEquals(l.get(Slot.HEAD), r.getLoadout().get(Slot.HEAD));
		assertEquals(l.get(Slot.BODY), r.getLoadout().get(Slot.BODY));
		assertEquals(l.get(Slot.LEGS), r.getLoadout().get(Slot.LEGS));
	}

	@Test
	public void outfitKeysCompareBonusesEvenWhenItemIdsMatch()
	{
		Outfit original = loadout("sword", "slash sword", "chop,slash,aggressive");
		Outfit other = loadout("sword", "slash sword", "chop,slash,aggressive");
		Set<Outfit> seen = new HashSet<>();
		seen.add(original);
		assertTrue(seen.contains(other));
		other.getWeapon().setMeleeStr(101);
		assertTrue(seen.add(other));
		assertTrue(seen.contains(original.copy()));
	}

	@Test
	public void trialChangesLeaveScoredOutfitsIntact()
	{
		Outfit trial = loadout("sword", "slash sword", "chop,slash,aggressive");
		Set<Outfit> scored = new HashSet<>();
		scored.add(trial.copy());
		trial.setStyle(Style.parse("stab,stab,accurate"));
		assertFalse(scored.contains(trial));
		trial.setStyle(Style.parse("chop,slash,aggressive"));
		assertTrue(scored.contains(trial));
		trial.set(Slot.SHIELD, item(301, "shield", Slot.SHIELD));
		assertFalse(scored.contains(trial));
	}

	@Test
	public void copiedMonsterRetainsWeaknessAndReplacedAttributesInvalidateCache()
	{
		Monster m = RuneLiteAPI.GSON.fromJson("{\"name\":\"target\",\"weaknessType\":\"air\",\"weakness\":50,"
			+ "\"flatArmour\":6,\"attributes\":[{\"name\":\"undead\"}]}", Monster.class);
		assertTrue(m.hasAttribute("undead"));
		Monster copy = m.copy();
		assertEquals("air", copy.getWeaknessType());
		assertEquals(50, copy.getWeakness());
		assertEquals(Integer.valueOf(6), copy.getFlatArmour());
		m.setAttributes(Collections.emptyList());
		assertFalse(m.hasAttribute("undead"));
		assertTrue(copy.hasAttribute("undead"));
	}
}
