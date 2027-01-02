package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import com.bestgearsetup.data.Monsters;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.ToLongFunction;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** Slayer monsters with mandatory protective equipment: every returned setup must wear it, on or off task. */
public class SlayerEquipmentTest
{
	private static final Gson GSON = RuneLiteAPI.GSON;
	private static final ToLongFunction<Gear> PRICE = item -> 100_000L;
	private static final Limits DEFAULTS = Limits.builder().build();
	private static Game data;
	private static Monsters monsters;

	@BeforeClass
	public static void load() throws Exception
	{
		data = WikiData.get(GSON).gameData(GSON);
		monsters = Monsters.get(GSON);
	}

	private static Monster bundled(String name)
	{
		Monster m = monsters.monster(name);
		assertNotNull(name, m);
		return m;
	}

	private static Monster named(String name)
	{
		Monster m = TestData.monster(1, 0);
		m.setName(name);
		return m;
	}

	private static Gear item(Slot slot, String name)
	{
		for (Gear item : data.getItems(slot))
		{
			if (item.getName().equalsIgnoreCase(name))
			{
				return item;
			}
		}
		throw new AssertionError(name + " is not in the bundled data");
	}

	private static Outfit wearing(Gear... items)
	{
		Outfit l = new Outfit();
		l.set(Slot.WEAPON, item(Slot.WEAPON, "abyssal whip"));
		for (Gear i : items)
		{
			l.set(i.getSlot(), i);
		}
		return l;
	}

	@Test
	public void eachTargetAcceptsOnlyItsProtection()
	{
		Gear slayerHelm = item(Slot.HEAD, "slayer helmet (i)");
		Object[][] cases = {
			{"dust devil (smoke dungeon)", item(Slot.HEAD, "facemask")},
			{"choke devil", item(Slot.HEAD, "facemask")},
			{"thermonuclear smoke devil", item(Slot.HEAD, "facemask")},
			{"banshee", item(Slot.HEAD, "earmuffs")},
			{"twisted banshee", item(Slot.HEAD, "earmuffs")},
			{"screaming banshee", item(Slot.HEAD, "earmuffs")},
			{"aberrant spectre", item(Slot.HEAD, "nose peg")},
			{"repugnant spectre", item(Slot.HEAD, "nose peg")},
			{"sourhog", item(Slot.HEAD, "reinforced goggles")},
			{"basilisk knight", item(Slot.SHIELD, "mirror shield")},
			{"cockathrice", item(Slot.SHIELD, "v's shield")},
			{"basilisk youngling", item(Slot.SHIELD, "mirror shield")},
			{"harpie bug swarm", item(Slot.SHIELD, "lit bug lantern")},
			{"hydra", item(Slot.FEET, "boots of stone")},
			{"alchemical hydra (fire)", item(Slot.FEET, "granite boots")},
			{"drake", item(Slot.FEET, "boots of brimstone")},
		};
		for (Object[] c : cases)
		{
			Monster target = bundled((String) c[0]);
			Gear protection = (Gear) c[1];
			assertTrue(target.getName(), SlayerEquipment.applies(target, DEFAULTS));
			assertFalse(target.getName() + " unprotected", SlayerEquipment.allowed(target, DEFAULTS, wearing()));
			assertTrue(target.getName() + " with " + protection.getName(),
				SlayerEquipment.allowed(target, DEFAULTS, wearing(protection)));
			if (protection.getSlot() == Slot.HEAD)
			{
				assertTrue(target.getName() + " with a slayer helmet", SlayerEquipment.allowed(target, DEFAULTS,
					wearing(slayerHelm)));
			}
		}
		// The quest's sourhog is fought before slayer helmets gain the goggles' protection.
		Monster questHog = bundled("sourhog (a porcine of interest)");
		assertFalse(SlayerEquipment.allowed(questHog, DEFAULTS, wearing()));
		assertFalse(SlayerEquipment.allowed(questHog, DEFAULTS, wearing(slayerHelm)));
		assertTrue(SlayerEquipment.allowed(questHog, DEFAULTS, wearing(item(Slot.HEAD, "reinforced goggles"))));
		// Each head item covers only its own monsters: earmuffs don't stop dust devils.
		assertFalse(SlayerEquipment.allowed(bundled("choke devil"), DEFAULTS, wearing(item(Slot.HEAD, "earmuffs"))));
		// The Wiki names only the mirror shield for younglings.
		assertFalse(SlayerEquipment.allowed(bundled("basilisk youngling"), DEFAULTS, wearing(item(Slot.SHIELD, "v's shield"))));
	}

	@Test
	public void unrelatedVariantsAndRecommendationsAreNotEnforced()
	{
		for (String name : new String[]{"moonlight cockatrice", "wall beast (beast)",
			"wyrm (attacking)", "killerwatt", "fever spider", "cave horror", "vorkath (post-quest)", "zulrah (serpentine)"})
		{
			assertFalse(name, SlayerEquipment.applies(named(name), DEFAULTS));
		}
		assertTrue(SlayerEquipment.notes(named("wall beast (beast)"), DEFAULTS).get(0).contains("start the fight"));
		assertTrue(SlayerEquipment.notes(named("wyrm (attacking)"), DEFAULTS).get(0).contains("Wyrmscraig"));
	}

	@Test
	public void eliteKourendDiaryWaivesOnlyTheKaruulmBoots()
	{
		Limits diary = DEFAULTS.toBuilder().kourendEliteDiary(true).build();
		Monster hydra = bundled("hydra");
		assertTrue(SlayerEquipment.inKaruulm(hydra));
		assertFalse(SlayerEquipment.applies(hydra, diary));
		assertTrue(SlayerEquipment.allowed(hydra, diary, wearing()));
		assertTrue(SlayerEquipment.notes(hydra, diary).get(0).contains("Diary complete"));
		assertTrue(SlayerEquipment.applies(bundled("banshee"), diary));
	}

	@Test
	public void karuulmWyrmsRequireBootsUnlessEliteDiaryIsComplete()
	{
		Limits karuulm = DEFAULTS.toBuilder().karuulmDungeon(true).build();
		Limits elite = karuulm.toBuilder().kourendEliteDiary(true).build();
		for (String name : new String[]{"wyrm (attacking)", "wyrm (idle)", "shadow wyrm"})
		{
			Monster wyrm = named(name);
			assertTrue(SlayerEquipment.inKaruulm(wyrm, karuulm));
			assertTrue(SlayerEquipment.applies(wyrm, karuulm));
			assertFalse(SlayerEquipment.allowed(wyrm, karuulm, wearing()));
			Gear ordinaryBoots = item(Slot.FEET, "primordial boots");
			assertFalse(SlayerEquipment.allowed(wyrm, karuulm, wearing(ordinaryBoots)));
			assertNotNull(SlayerEquipment.lockConflict(wyrm, karuulm, Slot.FEET, ordinaryBoots));
			for (String boots : new String[]{"boots of stone", "boots of brimstone", "granite boots"})
			{
				Gear protection = item(Slot.FEET, boots);
				assertTrue(SlayerEquipment.isRequired(wyrm, karuulm, protection));
				assertTrue(SlayerEquipment.allowed(wyrm, karuulm, wearing(protection)));
			}
			assertTrue(SlayerEquipment.notes(wyrm, karuulm).get(0).contains("Required equipment"));
			assertFalse(SlayerEquipment.notes(wyrm, karuulm).stream().anyMatch(n -> n.contains("not enforced")));
			assertFalse(SlayerEquipment.applies(wyrm, elite));
			assertTrue(SlayerEquipment.allowed(wyrm, elite, wearing(ordinaryBoots)));
			assertTrue(SlayerEquipment.notes(wyrm, elite).get(0).contains("Diary complete"));
			assertFalse(SlayerEquipment.applies(wyrm, DEFAULTS));
			assertTrue(SlayerEquipment.allowed(wyrm, DEFAULTS, wearing(ordinaryBoots)));
		}
		assertFalse(SlayerEquipment.applies(named("wyrmling"), karuulm));
	}

	@Test
	public void karuulmWyrmSearchesEnforceBootsForEveryModeAndCombatStyle()
	{
		Monster wyrm = bundled("wyrm (attacking)");
		Set<Integer> owned = new HashSet<>(Arrays.asList(4587, 1704, 23037));
		for (SearchMode mode : SearchMode.values())
		{
			Limits settings = Limits.builder().mode(mode).budget(10_000_000L)
				.resultsPerClass(2).karuulmDungeon(true)
				.spellbooks(Collections.singleton("standard")).build();
			for (boolean onTask : new boolean[]{false, true})
			{
				Context ctx = TestFactories.combatContext(wyrm, Levels.maxed(), onTask, true, TestData.piety());
				Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(data, ctx, settings, owned::contains, PRICE);
				int found = 0;
				for (Combat cls : Combat.values())
				{
					List<Setup> results = optimizer.optimize(cls, () -> false, done -> { });
					if (!mode.isHeldOnly()) { assertFalse(mode + " " + cls, results.isEmpty()); }
					for (Setup result : results)
					{
						found++;
						assertTrue(mode + " " + cls + " task=" + onTask,
							SlayerEquipment.allowed(wyrm, settings, result.getLoadout()));
					}
				}
				assertTrue(mode + " task=" + onTask, found > 0);
			}
		}
		Limits noBoots = Limits.builder().mode(SearchMode.OWNED_ONLY)
			.karuulmDungeon(true).spellbooks(Collections.singleton("standard")).build();
		Context ctx = TestFactories.combatContext(wyrm, Levels.maxed(), false, true, TestData.piety());
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, ctx, noBoots, id -> id == 4587 || id == 1704, PRICE)
			.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
	}

	private Optimizer shellbane(String version, Limits limits, Integer... gear)
	{
		Context ctx = TestFactories.combatContext(bundled("shellbane gryphon (" + version + ")"),
			Levels.maxed(), true, true, TestData.piety());
		return Optimizers.of(data, ctx, limits, Set.of(gear)::contains, PRICE);
	}

	@Test
	public void shellbaneCountsOnlyWornGearIncludingAtTheExactThreshold()
	{
		Limits owned = Limits.builder().mode(SearchMode.OWNED_ONLY).killSpecials(true).build();
		for (String version : List.of("quest", "post-quest"))
		{
			// Anchor and shell alone are exactly 40 kg. A carried dagger cannot replace the anchor.
			Optimizer optimizer = shellbane(version, owned, 10887, 31398, 1215, 89, 6570);
			List<Setup> results = optimizer.optimize(Combat.MELEE, () -> false, done -> { });
			assertEquals(1, results.size());
			Setup setup = results.get(0);
			Outfit kit = setup.getLoadout();
			assertEquals(10887, kit.getWeapon().getId());
			assertEquals(31398, kit.get(Slot.CAPE).getId());
			assertEquals(40000, kit.grams());
			assertTrue(setup.getSpecial() == null || setup.getSpecial().getWeapon() == kit.getWeapon());
			assertTrue(optimizer.swaps(setup, Slot.WEAPON, 5, "dragon dagger").isEmpty());
			assertTrue(optimizer.swaps(setup, Slot.CAPE, 5, "fire cape").isEmpty());
			Outfit light = kit.copy();
			light.set(Slot.FEET, item(Slot.FEET, "boots of lightness"));
			light.setLoadedAmmo(kit.getWeapon());
			assertEquals(35465, light.grams());
			assertTrue(shellbane(version, owned, 10887, 4567, 6570)
				.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		}
		assertEquals(0, SlayerEquipment.minimum(bundled("gryphon")));
		assertEquals(0, SlayerEquipment.minimum(bundled("dire gryphon")));
	}

	@Test
	public void shellbaneKeepsHeavyArmourThroughSearchFillAndPruning()
	{
		// The higher-strength Bandos chestplate is too light. Granite has no melee damage bonus.
		for (FillMode fill : FillMode.values())
		{
			Limits owned = Limits.builder().mode(SearchMode.OWNED_ONLY).fillMode(fill).build();
			Optimizer optimizer = shellbane("post-quest", owned, 4151, 31398, 11832, 10564, 11834);
			Setup setup = optimizer.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
			assertEquals(10564, setup.getLoadout().get(Slot.BODY).getId());
			assertEquals(41132, setup.getLoadout().grams());
			assertTrue(optimizer.swaps(setup, Slot.BODY, 5, "bandos chestplate").isEmpty());
			assertTrue(shellbane("post-quest", owned, 4151, 31398, 11832, 11834)
				.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		}
	}

	@Test
	public void shellbaneUsesTheCapeSlotEvenWhenAmmoRecoveryIsEnabled()
	{
		Limits owned = Limits.builder().mode(SearchMode.OWNED_ONLY).build();
		Optimizer optimizer = shellbane("quest", owned, 9185, 9143, 22109, 31398, 4567);
		Setup setup = optimizer.optimize(Combat.RANGED, () -> false, done -> { }).get(0);
		assertEquals(31398, setup.getLoadout().get(Slot.CAPE).getId());
		assertEquals(47751, setup.getLoadout().grams());
	}

	@Test
	public void shellbaneCanBuyTheLastGramsWithinBudget()
	{
		// Whip, shell, granite body and granite shield total 39,935 g. A blessing tips the balance.
		Limits limits = Limits.builder().mode(SearchMode.BUDGET).budget(100_000L)
			.locks(java.util.Map.of(Slot.WEAPON, Lock.item(4151), Slot.BODY, Lock.item(10564),
				Slot.SHIELD, Lock.item(3122), Slot.CAPE, Lock.item(31398))).build();
		Integer[] gear = {4151, 31398, 10564, 3122};
		assertTrue(shellbane("quest", limits.toBuilder().budget(99_999L).build(), gear)
			.optimize(Combat.MELEE, () -> false, done -> { }).isEmpty());
		Setup bought = shellbane("quest", limits, gear).optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertEquals(100_000L, bought.getBuyCost());
		assertTrue(bought.getLoadout().grams() >= 40000);
		Limits owned = limits.toBuilder().mode(SearchMode.OWNED_ONLY).build();
		Setup blessed = shellbane("quest", owned, 4151, 31398, 10564, 3122, 20220)
			.optimize(Combat.MELEE, () -> false, done -> { }).get(0);
		assertEquals(40445, blessed.getLoadout().grams());
		assertEquals(20220, blessed.getLoadout().get(Slot.AMMO).getId());
	}

	@Test
	public void shellbaneSearchesAllStylesInTheFullCatalogue()
	{
		Limits limits = Limits.builder().mode(SearchMode.UNLIMITED).killSpecials(true)
			.spellbooks(Collections.singleton("standard")).build();
		Optimizer optimizer = shellbane("post-quest", limits);
		for (Combat cls : Combat.values())
		{
			List<Setup> results = optimizer.optimize(cls, () -> false, done -> { });
			assertFalse(cls.toString(), results.isEmpty());
			for (Setup setup : results)
			{
				assertTrue(setup.getLoadout().grams() >= 40000);
				assertEquals(31398, setup.getLoadout().get(Slot.CAPE).getId());
			}
		}
	}

	@Test
	public void twoHandedWeaponsCannotHoldARequiredShield()
	{
		Monster knight = bundled("basilisk knight");
		Outfit l = wearing(item(Slot.SHIELD, "mirror shield"));
		assertTrue(SlayerEquipment.allowed(knight, DEFAULTS, l));
		Gear twoHanded = TestData.weapon(1, "test greatsword", "2h sword", 6, "chop,slash,accurate");
		twoHanded.setTwoHanded(true);
		l.set(Slot.WEAPON, twoHanded);
		assertFalse(SlayerEquipment.allowed(knight, DEFAULTS, l));
	}

	@Test
	public void everySearchModeStyleAndAoeResultWearsProtectionOffTask()
	{
		Set<Integer> owned = new HashSet<>(Arrays.asList(4587, 1704, 4164));
		Monster dustDevil = bundled("dust devil (smoke dungeon)");
		for (SearchMode mode : SearchMode.values())
		{
			for (int targets : new int[]{1, 9})
			{
				Limits settings = Limits.builder().mode(mode).budget(10_000_000L)
					.resultsPerClass(3)
					.spellbooks(new HashSet<>(Arrays.asList("standard", "ancient"))).build();
				Context ctx = TestFactories.combatContext(dustDevil, Levels.maxed(), false, true, TestData.piety())
					.withFightOptions(targets, 0);
				Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(data, ctx, settings, owned::contains, PRICE);
				int found = 0;
				for (Combat cls : Combat.values())
				{
					for (Setup r : optimizer.optimize(cls, () -> false, done -> { }))
					{
						found++;
						assertTrue(mode + " " + cls + " x" + targets, SlayerEquipment.allowed(dustDevil, settings, r.getLoadout()));
					}
				}
				assertTrue(mode + " x" + targets + " found no setup", found > 0);
			}
		}
	}

	@Test
	public void searchesAgainstEachSlotRuleWearTheRequiredItem()
	{
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED)
			.resultsPerClass(5).spellbooks(Collections.singleton("standard")).build();
		for (String name : new String[]{"banshee", "aberrant spectre", "sourhog", "sourhog (a porcine of interest)",
			"basilisk knight", "harpie bug swarm", "hydra"})
		{
			Monster target = bundled(name);
			Context ctx = TestFactories.combatContext(target, Levels.maxed(), false, true, TestData.piety());
			Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(data, ctx, settings, id -> false, PRICE);
			int found = 0;
			for (Combat cls : Combat.values())
			{
				for (Setup r : optimizer.optimize(cls, () -> false, done -> { }))
				{
					found++;
					assertTrue(name + " " + cls + " " + r.getLoadout().getWeapon().getName(),
						SlayerEquipment.allowed(target, settings, r.getLoadout()));
					assertFalse(name.equals("basilisk knight") && r.getLoadout().getWeapon().isTwoHanded());
				}
			}
			assertTrue(name + " found no setup", found > 0);
		}
	}

	@Test
	public void ownedOnlyWithoutProtectionFindsNothingAndOnTaskUsesASlayerHelmet()
	{
		Monster dustDevil = bundled("dust devil (smoke dungeon)");
		Limits owned = Limits.builder().mode(SearchMode.OWNED_ONLY)
			.spellbooks(Collections.singleton("standard")).build();
		Context offTask = TestFactories.combatContext(dustDevil, Levels.maxed(), false, true, TestData.piety());
		Set<Integer> noMask = new HashSet<>(Arrays.asList(4587, 1704));
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, offTask, owned, noMask::contains, PRICE).optimize(Combat.MELEE, () -> false, done -> { })
			.isEmpty());

		Context onTask = TestFactories.combatContext(dustDevil, Levels.maxed(), true, true, TestData.piety());
		Limits unlimited = owned.toBuilder().mode(SearchMode.UNLIMITED).build();
		Gear head = com.bestgearsetup.calc.Optimizers.of(data, onTask, unlimited, id -> false, PRICE).optimize(Combat.MELEE, () -> false, done -> { })
			.get(0).getLoadout().get(Slot.HEAD);
		assertTrue(head.getName().toLowerCase(Locale.ROOT).contains("slayer helmet"));
	}

	@Test
	public void locksWithoutTheRequiredItemAreReportedAsBlocking()
	{
		Object[][] cases = {
			{"dust devil (smoke dungeon)", Slot.HEAD, "eclipse moon helm", "facemask"},
			{"basilisk knight", Slot.SHIELD, "dragon defender", "mirror shield"},
			{"hydra", Slot.FEET, "primordial boots", "boots of stone"},
			{"shellbane gryphon (quest)", Slot.CAPE, "fire cape", "tortugan shield"},
		};
		for (Object[] c : cases)
		{
			Monster target = bundled((String) c[0]);
			Slot slot = (Slot) c[1];
			Gear wrong = item(slot, (String) c[2]);
			Gear right = item(slot, (String) c[3]);
			Context ctx = TestFactories.combatContext(target, Levels.maxed(), false, true, TestData.piety());
			for (Lock lock : new Lock[]{Lock.item(wrong.getId()), Lock.empty(), Lock.fill()})
			{
				Limits settings = Limits.builder().mode(SearchMode.UNLIMITED)
					.spellbooks(Collections.singleton("standard")).locks(Collections.singletonMap(slot, lock)).build();
				Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(data, ctx, settings, id -> false, PRICE);
				assertTrue(target.getName() + " " + lock, optimizer.optimize(Combat.RANGED, () -> false, done -> { }).isEmpty());
				List<LockStatus> status = LockStatus.check(data, optimizer, settings.getLocks());
				assertTrue(status.get(0).isBlocking());
				assertTrue(status.get(0).getProblem().contains("requires"));
			}
			Limits good = Limits.builder().mode(SearchMode.UNLIMITED)
				.spellbooks(Collections.singleton("standard"))
				.locks(Collections.singletonMap(slot, Lock.item(right.getId()))).build();
			Optimizer optimizer = com.bestgearsetup.calc.Optimizers.of(data, ctx, good, id -> false, PRICE);
			assertFalse(LockStatus.check(data, optimizer, good.getLocks()).get(0).isBlocking());
			assertEquals(right, optimizer.optimize(Combat.RANGED, () -> false, done -> { }).get(0).getLoadout().get(slot));
		}
	}
}
