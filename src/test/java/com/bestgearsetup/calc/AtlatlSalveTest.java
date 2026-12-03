package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

/** Salve damage and ownership rules for Strength-scaling ranged attacks against undead. */
public class AtlatlSalveTest
{
	private static Game data;
	private static final Context CONTEXT = TestFactories.combatContext(TestData.monster(30, 0, "undead"),
		new Levels(82, 87, 80, 81, 76, 76, 87, 68), true, false, null);
	private static final Limits SETTINGS = Limits.builder()
		.mode(SearchMode.OWNED_ONLY)
		
		.styles(Collections.singleton(Style.Type.ATLATL))
		.spellbooks(Collections.singleton("standard"))
		.build();

	@BeforeClass
	public static void load() throws Exception
	{
		Gson gson = RuneLiteAPI.GSON;
		data = WikiData.get(gson).gameData(gson);
	}

	@Test
	public void enchantedSalvesShareAtlatlDamageButOnlyImbuedGrantsAccuracy()
	{
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, data.getItem(Slot.WEAPON, 29000));
		loadout.set(Slot.AMMO, data.getItem(Slot.AMMO, 28991));
		loadout.setStyle(Style.parse("rapid,ranged,rapid"));
		Dps baseline = Calc.calculate(loadout, CONTEXT);
		loadout.set(Slot.NECK, data.getItem(Slot.NECK, 10588));
		Dps regular = Calc.calculate(loadout, CONTEXT);
		loadout.set(Slot.NECK, data.getItem(Slot.NECK, 12018));
		Dps imbued = Calc.calculate(loadout, CONTEXT);

		assertEquals(baseline.getMaxHit() * 6 / 5, regular.getMaxHit());
		assertEquals(baseline.getAccuracy(), regular.getAccuracy(), 1e-12);
		assertEquals(regular.getMaxHit(), imbued.getMaxHit());
		assertTrue(imbued.getAccuracy() > regular.getAccuracy());
		assertTrue(imbued.getDps() > regular.getDps());
	}

	@Test
	public void ownedOnlySelectsImbuedWhenAvailableAndRegularOtherwise()
	{
		Set<Integer> owned = new HashSet<>(Arrays.asList(29000, 28991, 10588));
		Setup regular = com.bestgearsetup.calc.Optimizers.of(data, CONTEXT, SETTINGS, owned::contains, item -> 0)
			.optimize(Combat.RANGED, () -> false, done -> { }).get(0);
		assertEquals(10588, regular.getLoadout().get(Slot.NECK).getId());

		owned.add(12018);
		Setup imbued = com.bestgearsetup.calc.Optimizers.of(data, CONTEXT, SETTINGS, owned::contains, item -> 0)
			.optimize(Combat.RANGED, () -> false, done -> { }).get(0);
		assertEquals(12018, imbued.getLoadout().get(Slot.NECK).getId());
		assertTrue(imbued.getDps().getDps() > regular.getDps().getDps());
	}
}
