package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.MonsterGroup;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import com.bestgearsetup.data.Monsters;
import com.google.gson.Gson;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** Variants catalogued as separate entries, such as "dragon hunter crossbow (b)", can be excluded together. */
public class ExclusionFamilyTest
{
	private static final Gson GSON = RuneLiteAPI.GSON;
	private static Game data;
	private static Gear crossbow;
	private static Gear crossbowB;

	@BeforeClass
	public static void load() throws Exception
	{
		data = WikiData.get(GSON).gameData(GSON);
		crossbow = data.getItem(Slot.WEAPON, 21012);
		crossbowB = data.getItem(Slot.WEAPON, 25918);
		assertNotNull(crossbow);
		assertNotNull(crossbowB);
	}

	@Test
	public void familyNamesDropTrailingVariantSuffixes()
	{
		assertEquals("dragon hunter crossbow", Game.familyName("Dragon hunter crossbow (b)"));
		assertEquals("dragon hunter crossbow", Game.familyName("dragon hunter crossbow"));
		assertEquals("dharok's helm", Game.familyName("dharok's helm (100) (or)"));
		assertEquals("osmumten's fang", Game.familyName("osmumten's fang"));
	}

	@Test
	public void crossbowFamilyHoldsBothEntriesWhicheverIsExcluded()
	{
		Set<Integer> family = ids(data.variantFamily(crossbow));
		assertTrue(family.contains(crossbow.getId()));
		assertTrue(family.contains(crossbowB.getId()));
		assertEquals(family, ids(data.variantFamily(crossbowB)));
		for (int id : family)
		{
			assertEquals(Slot.WEAPON, data.getItem(Slot.WEAPON, id).getSlot());
		}
	}

	@Test
	public void excludingTheFamilyRemovesTheEquivalentCrossbowFromVorkathResults() throws Exception
	{
		List<MonsterGroup> groups = data.searchMonsterGroups("vorkath", 1, true);
		assertFalse(groups.isEmpty());
		Monster vorkath = Monsters.get(GSON).monster(groups.get(0).getPrimary().getName());
		Context ctx = TestFactories.combatContext(vorkath, Levels.maxed(), false, true, TestData.piety());
		Limits base = Limits.builder().mode(SearchMode.UNLIMITED)
			.resultsPerClass(40).antifire(Antifire.SUPER).protectMagic(false).spellbooks(Collections.emptySet()).build();

		Optimizer onlyBase = com.bestgearsetup.calc.Optimizers.of(data, ctx, base.toBuilder().excluded(Collections.singleton(crossbow.getId()))
			.build(), id -> id == crossbowB.getId(), item -> 1L);
		assertNull(onlyBase.getAccess().unusableReason(crossbowB));

		Set<Integer> family = ids(data.variantFamily(crossbow));
		Optimizer whole = com.bestgearsetup.calc.Optimizers.of(data, ctx, base.toBuilder().excluded(family).build(), id -> id == crossbowB.getId(), item -> 1L);
		assertEquals("you excluded it", whole.getAccess().unusableReason(crossbowB));
		for (Setup r : whole.optimize(Combat.RANGED, () -> false, done -> { }))
		{
			assertFalse(r.getLoadout().getWeapon().getName(), family.contains(r.getLoadout().getWeapon().getId()));
		}
	}

	private static Set<Integer> ids(List<Gear> items)
	{
		return items.stream().map(Gear::getId).collect(Collectors.toCollection(HashSet::new));
	}
}
