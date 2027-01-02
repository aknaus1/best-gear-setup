package com.bestgearsetup.supplies;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.SearchResults;
import com.bestgearsetup.bank.BankLayouts;
import com.bestgearsetup.calc.Antifire;
import com.bestgearsetup.calc.Style;
import com.bestgearsetup.calc.Dps;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.Levels;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.calc.SpecialPlan;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.OffensivePrayer;
import com.bestgearsetup.data.Potion;
import com.bestgearsetup.data.Slot;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

public class SuppliesTest
{
	private static final Map<Combat, OffensivePrayer> PIETY = Collections.singletonMap(Combat.MELEE,
		new OffensivePrayer("Piety", 20, 23, 70, 70));

	@Test
	public void pietyAndAProtectionPrayerDrainAPointASecondWithoutPrayerBonus()
	{
		// Drain 24 + 12 against a resistance of 60: a point every 60 / 36 ticks, one a second.
		Setup setup = setup(5, 0);
		assertEquals(20, Supplies.prayerPerKill(setup, results(100, PIETY)), 1e-9);
		// +30 prayer bonus doubles the resistance, halving the drain.
		assertEquals(10, Supplies.prayerPerKill(setup(5, 30), results(100, PIETY)), 1e-9);
		// Without an offensive prayer only the protection prayer drains (12 of 36).
		assertEquals(20 / 3.0, Supplies.prayerPerKill(setup, results(100, Collections.emptyMap())), 1e-9);
		// A target whose advice needs no overhead drains only the offensive prayer (24 of 36).
		SearchResults zalcano = results(100, PIETY);
		zalcano.getMonster().setName("zalcano");
		assertEquals(40 / 3.0, Supplies.prayerPerKill(setup, zalcano), 1e-9);
		// So does a target without advice: its attacks can't be read, or no prayer helps against them.
		SearchResults unknown = results(100, PIETY);
		unknown.getMonster().setName("no such monster");
		assertEquals(40 / 3.0, Supplies.prayerPerKill(setup, unknown), 1e-9);
	}

	@Test
	public void drainEffectsFollowTheWikiPrayerTable()
	{
		// Deadeye drains 12, half of Rigour's 24; with Vorkath's overhead (12) a ranged kill drains 24 or 36.
		Setup ranged = new Setup(Combat.RANGED, new Outfit(), setup(5, 0).getDps(), 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null);
		assertEquals(40 / 3.0, Supplies.prayerPerKill(ranged, results(100, Collections.singletonMap(Combat.RANGED,
			new OffensivePrayer("Deadeye", 18, 18, 62, 1)))), 1e-9);
		assertEquals(20, Supplies.prayerPerKill(ranged, results(100, Collections.singletonMap(Combat.RANGED,
			new OffensivePrayer("Rigour", 20, 23, 74, 70)))), 1e-9);
		// Below Protect from Magic's level 37 the overhead doesn't drain.
		SearchResults low = results(100, Collections.emptyMap(), new Levels(99, 99, 99, 99, 99, 36, 99, 99));
		assertEquals(0, Supplies.prayerPerKill(ranged, low), 1e-9);
	}

	@Test
	public void sanfewSerumsRestoreTheirOwnAmount()
	{
		// Sanfew: 4 + 99 * 3 / 10 = 33 a dose, so 302 points need 10 doses; at level 40 it's 16, under a super's 18.
		List<Supplies.Supply> sanfew = new java.util.ArrayList<>();
		Supplies.addRestores(sanfew, 401, 99, id -> id == ItemID.SANFEW_SALVE_4_DOSE);
		assertEquals(Supplies.SANFEW, sanfew.get(0).getName());
		assertEquals(3, sanfew.get(0).getCount());
		List<Supplies.Supply> low = new java.util.ArrayList<>();
		Supplies.addRestores(low, 40 + 17 * 16, 40, id -> id == ItemID.SANFEW_SALVE_4_DOSE);
		assertEquals(5, low.get(0).getCount());
	}

	@Test
	public void aSpecKeepingTheWornWeaponCountsOnlyItsExtraItems()
	{
		Gear sword = new Gear();
		sword.setId(1);
		sword.setSlot(Slot.WEAPON);
		Gear shield = new Gear();
		shield.setId(2);
		shield.setSlot(Slot.SHIELD);
		Outfit worn = new Outfit();
		worn.set(Slot.WEAPON, sword);
		Dps dps = setup(5, 0).getDps();
		// The same weapon with an added off-hand takes one slot; another weapon with it takes two.
		SpecialPlan same = new SpecialPlan(sword, shield, null, null, null, null, null, dps, dps, null, 2, 0, 0);
		SpecialPlan other = new SpecialPlan(new Gear(), shield, null, null, null, null, null, dps, dps, null, 2, 0, 0);
		assertEquals(1, Supplies.usedSlots(new Setup(Combat.MELEE, worn, dps, 0, 0,
			Collections.emptySet(), Collections.emptySet(), same, null), Collections.emptyList()));
		assertEquals(2, Supplies.usedSlots(new Setup(Combat.MELEE, worn, dps, 0, 0,
			Collections.emptySet(), Collections.emptySet(), other, null), Collections.emptyList()));
	}

	@Test
	public void restoresCoverTheDrainBeyondTheStartingPoints()
	{
		List<Supplies.Supply> none = new java.util.ArrayList<>();
		Supplies.addRestores(none, 99, 99, id -> false);
		assertTrue("Starting points cover the trip", none.isEmpty());
		List<Supplies.Supply> prayer = new java.util.ArrayList<>();
		// 401 points beyond 99 need 302: prayer potions restore 31 a dose, so 10 doses in 3 bottles.
		Supplies.addRestores(prayer, 401, 99, id -> false);
		assertEquals("Prayer potion", prayer.get(0).getName());
		assertEquals(3, prayer.get(0).getCount());
		assertEquals(ItemID._4DOSEPRAYERRESTORE, (int) prayer.get(0).getIds().get(0));
		List<Supplies.Supply> restores = new java.util.ArrayList<>();
		// Super restores restore 32 a dose: still 10 doses, led by the owned super restore.
		Supplies.addRestores(restores, 401, 99, id -> id == ItemID._4DOSE2RESTORE);
		assertEquals(Supplies.SUPER_RESTORE, restores.get(0).getName());
		assertEquals(ItemID._4DOSE2RESTORE, (int) restores.get(0).getIds().get(0));
		assertTrue(restores.get(0).getIds().contains(ItemID._4DOSEPRAYERRESTORE));
	}

	@Test
	public void boostBottlesLastTheTrip()
	{
		Potion superCombat = new Potion();
		superCombat.setId(ItemID._4DOSE2COMBAT);
		superCombat.setName("Super combat potion");
		superCombat.setBaseIncrease(5);
		superCombat.setPercentageIncrease(15);
		// +19 at 99: re-sipped once 10 levels have drained, every 9.5 minutes, so an hour is 7 doses in 2 bottles.
		assertEquals(2, Supplies.boostBottles(superCombat, 99, 3600));
		assertEquals(1, Supplies.boostBottles(superCombat, 99, 60));
		// A wild pie holds two bites (+4 Ranged at 10, a bite every 2.5 minutes): 24 bites in 12 pies.
		Potion pie = new Potion();
		pie.setId(7208);
		pie.setName("wild pie");
		pie.setBaseIncrease(4);
		assertEquals(12, Supplies.boostBottles(pie, 10, 3600));
	}

	@Test
	public void nightmareZonePotionsStayInTheirZone()
	{
		Potion nmz = new Potion();
		nmz.setId(11722);
		nmz.setName("super ranging");
		nmz.setSkill("ranged");
		nmz.setBaseIncrease(5);
		nmz.setPercentageIncrease(15);
		nmz.setAttributes(Collections.singletonList("nmz"));
		List<Potion> potions = Collections.singletonList(nmz);
		assertTrue(Supplies.plan(setup(5, 0), results(100, PIETY), potions, 1, false, id -> false, Antifire.NONE, id -> false).isEmpty());
		SearchResults zone = results(100, PIETY);
		zone.getMonster().setName("count draynor (nightmare zone)");
		assertEquals("1 Super Ranging", Supplies.summary(Supplies.plan(setup(5, 0), zone, potions, 1, false, id -> false, Antifire.NONE, id -> false)));
		// The bank layout and highlights use the same rule, so they show no bottle the Supplies line leaves out.
		assertFalse(Supplies.takes(nmz, results(100, PIETY).getMonster()));
		assertTrue(Supplies.takes(nmz, zone.getMonster()));
	}

	@Test
	public void planListsBoostsThenRestoresForTheKills()
	{
		Potion superCombat = new Potion();
		superCombat.setId(ItemID._4DOSE2COMBAT);
		superCombat.setName("super combat potion");
		superCombat.setSkill("strength");
		superCombat.setBaseIncrease(5);
		superCombat.setPercentageIncrease(15);
		// 20 seconds a kill at a point a second: 10 kills drain 200, 101 beyond 99, 4 doses of prayer potion.
		List<Supplies.Supply> supplies = Supplies.plan(setup(5, 0), results(100, PIETY),
			Collections.singletonList(superCombat), 10, false, id -> false, Antifire.NONE, id -> false);
		assertEquals("1 Super Combat Potion, 1 Prayer potion", Supplies.summary(supplies));
	}

	@Test
	public void aTwoHandedSpecWeaponReservesNoSlotForTheWornShield()
	{
		Gear shield = new Gear();
		shield.setId(11283);
		shield.setSlot(Slot.SHIELD);
		Gear claws = new Gear();
		claws.setId(13652);
		claws.setSlot(Slot.WEAPON);
		claws.setTwoHanded(true);
		Setup worn = setup(5, 0);
		worn.getLoadout().set(Slot.WEAPON, new Gear());
		worn.getLoadout().set(Slot.SHIELD, shield);
		Dps dps = worn.getDps();
		Setup setup = new Setup(Combat.MELEE, worn.getLoadout(), dps, 0, 0, Collections.emptySet(), Collections.emptySet(),
			new SpecialPlan(claws, null, null, null, null, null, null, dps, dps, null, 2, 0, 0), null);
		List<Supplies.Supply> supplies = Collections.singletonList(
			new Supplies.Supply("Shark", Collections.singletonList(ItemID.SHARK), 27));
		// Food fills every slot after the spec weapon, and the layout leaves no gap for the shield.
		assertEquals(28, Supplies.usedSlots(setup, supplies));
		Map<Integer, Integer> cells = BankLayouts.cellsFor(setup, Collections.emptyList(), supplies);
		assertEquals(Integer.valueOf(4), cells.get(13652));
		assertEquals(Integer.valueOf(5), cells.get(ItemID.SHARK));
	}

	@Test
	public void oneRunFightsIgnoreKillsPerTrip()
	{
		SearchResults vorkath = results(100, PIETY);
		assertEquals(10, Supplies.kills(vorkath.getMonster(), 10));
		for (String name : Arrays.asList("tztok-jad", "tzkal-zuk (normal)", "jal-nib", "sol heredit", "javelin colossus",
			"minotaur (fortis colosseum)", "jaguar warrior", "crystalline hunllef", "corrupted hunllef", "tztok-jad-rek",
			"yt-hurkot (level 108)"))
		{
			Monster monster = new Monster();
			monster.setName(name);
			assertEquals(name, 1, Supplies.kills(monster, 10));
		}
		// City TzHaar and Player-owned house monsters are fought on ordinary trips.
		for (String name : Arrays.asList("tzhaar-ket (level 149)", "tok-xil (construction)", "minotaur (level 27)"))
		{
			Monster monster = new Monster();
			monster.setName(name);
			assertEquals(name, 10, Supplies.kills(monster, 10));
		}
		// A Jad trip plans restores for one kill however many kills per trip are set.
		SearchResults jad = results(100, PIETY);
		jad.getMonster().setName("tztok-jad");
		assertEquals(Supplies.summary(Supplies.plan(setup(5, 0), jad, Collections.emptyList(), 1, false, id -> false, Antifire.NONE, id -> false)),
			Supplies.summary(Supplies.plan(setup(5, 0), jad, Collections.emptyList(), 50, false, id -> false, Antifire.NONE, id -> false)));
		assertFalse(Supplies.summary(Supplies.plan(setup(5, 0), vorkath, Collections.emptyList(), 1, false, id -> false, Antifire.NONE, id -> false))
			.equals(Supplies.summary(Supplies.plan(setup(5, 0), vorkath, Collections.emptyList(), 50, false, id -> false, Antifire.NONE, id -> false))));
	}

	@Test
	public void foodFillsTheSlotsTheBottlesLeave()
	{
		// One restore bottle leaves 27 slots: sharks when no listed food is owned.
		List<Supplies.Supply> supplies = Supplies.plan(setup(5, 0), results(100, PIETY),
			Collections.emptyList(), 10, true, id -> false, Antifire.NONE, id -> false);
		assertEquals("1 Prayer potion, 27 Shark", Supplies.summary(supplies));
		// The best owned food leads, the next owned foods follow as its alternatives.
		supplies = new ArrayList<>();
		Supplies.addFood(supplies, 10, id -> id == ItemID.MANTARAY || id == ItemID.LOBSTER || id == ItemID.SHARK, true);
		assertEquals("Manta ray", supplies.get(0).getName());
		assertEquals(Arrays.asList(ItemID.MANTARAY, ItemID.SHARK, ItemID.LOBSTER), supplies.get(0).getIds());
		assertEquals(10, supplies.get(0).getCount());
	}

	@Test
	public void cookedHunterMeatsFillTripSlotsAndShareBankAlternatives()
	{
		for (int meat : List.of(ItemID.ANTELOPEMOON_COOKED, ItemID.DASHINGKEBBIT_COOKED,
			ItemID.ANTELOPESUN_COOKED, ItemID.FENNECFOX_COOKED, ItemID.KYATT_COOKED,
			ItemID.GRAAHK_COOKED, ItemID.BARBKEBBIT_COOKED, ItemID.LARUPIA_COOKED, ItemID.WILDKEBBIT_COOKED))
		{
			assertTrue("Cooked Hunter meat " + meat, Supplies.isFood(meat));
			var food = new ArrayList<Supplies.Supply>();
			Supplies.addFood(food, 3, id -> id == meat, false);
			assertEquals(List.of(meat), food.get(0).getIds());
		}
		assertFalse(Supplies.isFood(ItemID.HUNTING_ANTELOPEMOON_MEAT));
		assertFalse(Supplies.isFood(ItemID.BURNT_ANTELOPE));

		var owned = Set.of(ItemID.ANTELOPESUN_COOKED, ItemID.SHARK, ItemID.FENNECFOX_COOKED);
		var supplies = new ArrayList<Supplies.Supply>();
		Supplies.addFood(supplies, 4, owned::contains, false);
		assertEquals("4 Cooked sunlight antelope", Supplies.summary(supplies));
		assertEquals(List.of(ItemID.ANTELOPESUN_COOKED, ItemID.SHARK, ItemID.FENNECFOX_COOKED), supplies.get(0).getIds());
		var cells = BankLayouts.cellsFor(setup(5, 0), List.of(), supplies);
		for (int id : owned) assertEquals(Integer.valueOf(4), cells.get(id));
	}

	@Test
	public void mixedFoodAddsOwnedKarambwansAndBrewsBesideSuperRestores()
	{
		IntPredicate owns = id -> id == ItemID.ANGLERFISH || id == ItemID.TBWT_COOKED_KARAMBWAN
			|| id == ItemID._4DOSEPOTIONOFSARADOMIN;
		List<Supplies.Supply> supplies = new ArrayList<>();
		supplies.add(new Supplies.Supply(Supplies.SUPER_RESTORE, Collections.singletonList(ItemID._4DOSE2RESTORE), 3));
		Supplies.addFood(supplies, 20, owns, true);
		assertEquals("3 Super restore, 12 Anglerfish, 5 Cooked karambwan, 3 Saradomin brew", Supplies.summary(supplies));
		assertEquals("The packed karambwans need their own bank cell", List.of(ItemID.ANGLERFISH), supplies.get(1).getIds());
		// Without a super restore no brew is packed, and three free slots hold the main food alone.
		List<Supplies.Supply> noRestore = new ArrayList<>();
		Supplies.addFood(noRestore, 3, owns, true);
		assertEquals("3 Anglerfish", Supplies.summary(noRestore));
		assertEquals(List.of(ItemID.ANGLERFISH, ItemID.TBWT_COOKED_KARAMBWAN), noRestore.get(0).getIds());
	}

	@Test
	public void karambwansRemainAvailableAlongsideAllThreeOtherFoodsWhenComboEatingIsUnneeded()
	{
		List<Supplies.Supply> supplies = new ArrayList<>();
		Supplies.addFood(supplies, 28, id -> true, false);
		assertEquals("28 Anglerfish", Supplies.summary(supplies));
		List<Integer> foods = supplies.get(0).getIds();
		assertEquals(5, foods.size());
		assertEquals(ItemID.TBWT_COOKED_KARAMBWAN, (int) foods.get(4));
	}

	@Test
	public void foodOnlyAgainstTargetsThatHurtAndKarambwansOnlyAgainstHardHitters()
	{
		IntPredicate owns = id -> id == ItemID.SHARK || id == ItemID.TBWT_COOKED_KARAMBWAN;
		assertEquals("A non-boss hitting 0 needs no food", "", food("test monster", false, 0, "crush", owns));
		assertEquals("A boss hitting 0 has missing data", "28 Shark", food("test monster", true, 0, "crush", owns));
		assertEquals("Without overhead advice its hits get through", "28 Shark", food("test monster", false, 19, "crush", owns));
		assertEquals("21 Shark, 7 Cooked karambwan", food("test monster", false, 20, "crush", owns));
		// Fire protection blocks dragonfire, so a 50 breath alone isn't a hard hit.
		assertEquals("28 Shark", food("test monster", false, 50, "dragonfire", owns));
		// A target whose advice says it doesn't attack needs none, whatever its data says.
		assertEquals("", food("portal (pest control) (purple, intermediate/veteran (shielded))", false, 30, "crush", owns));
	}

	@Test
	public void onlyEmergencyFoodWhenProtectionBlocksEveryAttackOfAnOrdinaryTarget()
	{
		IntPredicate owns = id -> id == ItemID.SHARK;
		assertEquals(Supplies.EMERGENCY_FOOD + " Shark", food("chicken (normal)", false, 19, "crush", owns));
		// A melee-only chicken's advice is Protect from Melee, which blocks all of an ordinary monster's damage.
		assertFalse(packsFood("chicken (normal)", false, Combat.MELEE, Antifire.NONE, owns, "crush", 19));
		// Magical melee is blocked by Protect from Melee too (Wiki: Magical melee).
		assertFalse(packsFood("banshee", false, Combat.MELEE, Antifire.NONE, owns, "magical melee", 8));
		// A boss can hit through prayer, a typeless hit ignores it, and a magic attack beside it isn't blocked.
		assertTrue(packsFood("chicken (normal)", true, Combat.MELEE, Antifire.NONE, owns, "crush", 19));
		assertTrue(packsFood("chicken (normal)", false, Combat.MELEE, Antifire.NONE, owns, "typeless", 19));
		assertTrue(packsFood("chicken (normal)", false, Combat.MELEE, Antifire.NONE, owns, "crush", 19, "magic", 5));
		// Without the Prayer level for the overhead, the hits get through.
		SearchResults low = target("chicken (normal)", false, "crush", 19);
		SearchResults lowPrayer = new SearchResults(low.getMonster(), 100, Collections.emptyMap(), Collections.emptyList(),
			PIETY, Collections.emptyMap(), false, Collections.emptyList(), false, false, Collections.emptyList(), null, null,
			0, 99, 99, Levels.builder().prayer(42).build(), Collections.emptySet(), Antifire.NONE, Collections.emptyList(), null, null);
		assertTrue(Supplies.summary(Supplies.plan(setup(5, 0), lowPrayer, Collections.emptyList(), 1, true, owns,
			Antifire.NONE, id -> false)).contains("28 Shark"));
	}

	@Test
	public void aMetalDragonFoughtFromRangeNeedsNoFoodBehindASuperAntifire()
	{
		IntPredicate owns = id -> id == ItemID.SHARK;
		String steel = "steel dragon (level 246)";
		// At range its claws never reach; a super antifire takes its breath to 0 (Wiki: Dragonfire).
		assertFalse(packsFood(steel, false, Combat.RANGED, Antifire.SUPER, owns, "slash", 22, "dragonfire", 50));
		// An antifire alone lets 35 through without a shield.
		assertTrue(packsFood(steel, false, Combat.RANGED, Antifire.REGULAR, owns, "slash", 22, "dragonfire", 50));
		// Up close, Protect from Melee blocks the claws.
		assertFalse(packsFood(steel, false, Combat.MELEE, Antifire.SUPER, owns, "slash", 22, "dragonfire", 50));
	}

	/** Whether a trip against {@code name}, with these attacks as name and max hit pairs, fills the inventory with food. */
	private static boolean packsFood(String name, boolean boss, Combat cls, Antifire antifire, IntPredicate owns,
		Object... attacks)
	{
		SearchResults results = target(name, boss, attacks);
		Setup melee = setup(5, 0);
		Setup setup = new Setup(cls, melee.getLoadout(), melee.getDps(), 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null);
		return Supplies.plan(setup, results, Collections.emptyList(), 1, true, owns, antifire, id -> false).stream()
			.anyMatch(s -> s.getName().equals("Shark") && s.getCount() > Supplies.EMERGENCY_FOOD);
	}

	private static SearchResults target(String name, boolean boss, Object... attacks)
	{
		SearchResults results = results(100, PIETY);
		Monster monster = results.getMonster();
		monster.setName(name);
		monster.setBoss(boss);
		Map<String, Monster.MonsterAttack> styles = new java.util.HashMap<>();
		for (int i = 0; i < attacks.length; i += 2)
		{
			Monster.MonsterAttack hit = new Monster.MonsterAttack();
			hit.setMaxHit((int) attacks[i + 1]);
			hit.setTypeless("typeless".equals(attacks[i]));
			styles.put((String) attacks[i], hit);
		}
		monster.setAttackStyles(styles);
		return results;
	}

	private static String food(String name, boolean boss, int maxHit, String attack, IntPredicate owns)
	{
		// A dragon also claws, for 5 here.
		SearchResults results = "dragonfire".equals(attack) ? target(name, boss, attack, maxHit, "slash", 5)
			: target(name, boss, attack, maxHit);
		return Supplies.summary(Supplies.plan(setup(5, 0), results, Collections.emptyList(), 1, true, owns,
			Antifire.NONE, id -> false));
	}

	@Test
	public void aDragonAddsTheAntifireItsBreathNeedsForTheTrip()
	{
		// Vorkath at 5 DPS: 20 seconds a kill. A dose of antifire lasts 6 minutes, of super antifire 3.
		assertEquals(1, antifire(1, Antifire.REGULAR).getCount());
		assertEquals(ItemID._4DOSE1ANTIDRAGON, (int) antifire(1, Antifire.REGULAR).getIds().get(0));
		assertTrue("The extended potion is an alternative",
			antifire(1, Antifire.REGULAR).getIds().contains(ItemID._4DOSE2ANTIDRAGON));
		// 100 kills, 2,000 seconds: 6 doses of antifire in 2 bottles, 12 of super antifire in 3.
		assertEquals(2, antifire(100, Antifire.REGULAR).getCount());
		assertEquals(3, antifire(100, Antifire.SUPER).getCount());
		assertEquals(ItemID._4DOSE3ANTIDRAGON, (int) antifire(100, Antifire.SUPER).getIds().get(0));
		assertEquals(null, antifire(1, Antifire.NONE));
		// A wyvern's icy breath ignores antifire.
		SearchResults wyvern = results(100, PIETY);
		wyvern.getMonster().setName("skeletal wyvern");
		assertTrue(Supplies.plan(setup(5, 0), wyvern, Collections.emptyList(), 1, false, id -> false, Antifire.REGULAR, id -> false)
			.stream().noneMatch(s -> s.getName().contains("ntifire")));
	}

	private static Supplies.Supply antifire(int kills, Antifire potion)
	{
		return Supplies.plan(setup(5, 0), results(100, PIETY), Collections.emptyList(), kills, false, id -> false, potion, id -> false)
			.stream().filter(s -> s.getName().contains("ntifire")).findFirst().orElse(null);
	}

	@Test
	public void aTargetThatPoisonsOrEnvenomsAddsACure()
	{
		SearchResults venom = results(100, PIETY);
		venom.getMonster().setPoisons("venom");
		List<Supplies.Supply> supplies = Supplies.plan(setup(5, 0), venom, Collections.emptyList(), 1, false, id -> false, Antifire.NONE, id -> false);
		assertEquals("Anti-venom+", supplies.get(supplies.size() - 1).getName());
		assertEquals(ItemID.ANTIVENOM_4, (int) supplies.get(supplies.size() - 1).getIds().get(0));
		SearchResults poison = results(100, PIETY);
		poison.getMonster().setPoisons("poison");
		supplies = Supplies.plan(setup(5, 0), poison, Collections.emptyList(), 1, false, id -> false, Antifire.NONE, id -> false);
		assertEquals("1 Superantipoison", Supplies.summary(supplies));
		assertTrue(Supplies.plan(setup(5, 0), results(100, PIETY), Collections.emptyList(), 1, false, id -> false, Antifire.NONE, id -> false).isEmpty());
		// A serpentine helm makes the wearer immune to both.
		Setup helmed = setup(5, 0);
		Gear helm = new Gear();
		helm.setName("Serpentine helm");
		helm.setSlot(Slot.HEAD);
		helmed.getLoadout().set(Slot.HEAD, helm);
		assertTrue(Supplies.plan(helmed, venom, Collections.emptyList(), 1, false, id -> false, Antifire.NONE, id -> false).isEmpty());
		// The side panel shows the same bottle beside the boosts.
		assertEquals("Anti-venom+", Supplies.cure(setup(5, 0), venom.getMonster(), id -> false).getName());
		// Extended anti-venom+ counts against both, after the bottle each names.
		List<Integer> venomIds = Supplies.cure(setup(5, 0), venom.getMonster(), id -> false).getIds();
		assertTrue(venomIds.indexOf(ItemID.EXTENDED_ANTIVENOM_1) > venomIds.indexOf(ItemID.ANTIVENOM_1));
		assertTrue(venomIds.indexOf(ItemID.EXTENDED_ANTIVENOM_4) < venomIds.indexOf(ItemID.ANTIVENOM4));
		assertTrue(Supplies.cure(setup(5, 0), poison.getMonster(), id -> false).getIds().contains(ItemID.EXTENDED_ANTIVENOM_2));
		assertEquals("Superantipoison", Supplies.cure(setup(5, 0), poison.getMonster(), id -> false).getName());
		assertNull(Supplies.cure(helmed, venom.getMonster(), id -> false));
		assertNull(Supplies.cure(setup(5, 0), results(100, PIETY).getMonster(), id -> false));
		// Excluding a bottle brings the next one instead, and excluding them all brings none.
		Supplies.Supply plain = Supplies.cure(setup(5, 0), venom.getMonster(), id -> id == ItemID.ANTIVENOM_4);
		assertEquals("Anti-venom", plain.getName());
		assertFalse(plain.getIds().contains(ItemID.ANTIVENOM_1));
		assertEquals("Antidote++", Supplies.cure(setup(5, 0), poison.getMonster(),
			id -> id == ItemID._4DOSE2ANTIPOISON).getName());
		assertNull(Supplies.cure(setup(5, 0), venom.getMonster(),
			id -> id == ItemID.ANTIVENOM_4 || id == ItemID.ANTIVENOM4));
	}

	private static Setup setup(double dps, int prayerBonus)
	{
		Outfit loadout = new Outfit();
		Gear item = new Gear();
		item.setName("test amulet");
		item.setPrayerBonus(prayerBonus);
		loadout.set(Slot.NECK, item);
		return new Setup(Combat.MELEE, loadout, new Dps(dps, 10, 1, 4, 5, null), 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null);
	}

	private static SearchResults results(int hp, Map<Combat, OffensivePrayer> prayers)
	{
		return results(hp, prayers, Levels.maxed());
	}

	@Test
	public void anExcludedOverheadNeitherDrainsNorBlocks()
	{
		Setup setup = setup(5, 0);
		assertTrue(Supplies.needsOverhead(setup, results(100, PIETY)));
		SearchResults excluded = results(100, PIETY, Levels.maxed(), Collections.singleton("protect from magic"));
		assertFalse(Supplies.needsOverhead(setup, excluded));
		// A melee-only chicken needs only emergency food behind Protect from Melee, and all of it without.
		IntPredicate owns = id -> id == ItemID.SHARK;
		SearchResults chicken = target("chicken (normal)", false, "crush", 19);
		SearchResults unprotected = new SearchResults(chicken.getMonster(), 100, Collections.emptyMap(),
			Collections.emptyList(), PIETY, Collections.emptyMap(), false, Collections.emptyList(), false, false,
			Collections.emptyList(), null, null, 0, 99, 99, Levels.maxed(), Collections.singleton("protect from melee"), Antifire.NONE, Collections.emptyList(), null, null);
		assertTrue(Supplies.summary(Supplies.plan(setup, unprotected, Collections.emptyList(), 1, true, owns,
			Antifire.NONE, id -> false)).contains("28 Shark"));
	}

	private static SearchResults results(int hp, Map<Combat, OffensivePrayer> prayers, Levels levels)
	{
		return results(hp, prayers, levels, Collections.emptySet());
	}

	private static SearchResults results(int hp, Map<Combat, OffensivePrayer> prayers, Levels levels,
		Set<String> excludedPrayers)
	{
		Monster monster = new Monster();
		// Vorkath's advice is Protect from Magic for every setup.
		monster.setName("vorkath (post-quest)");
		monster.setHitpoints(hp);
		return new SearchResults(monster, hp, Collections.<Style.Type, List<Setup>>emptyMap(),
			Collections.emptyList(), prayers, Collections.emptyMap(), false, Collections.emptyList(), false, false,
			Collections.emptyList(), null, null, 0, 99, 99, levels, excludedPrayers, Antifire.NONE, Collections.emptyList(), null, null);
	}
}
