package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.WikiData;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

public class OptimizerProgressTest
{
	private static Game data;
	private static Context context;

	@BeforeClass
	public static void load() throws Exception
	{
		data = WikiData.get(RuneLiteAPI.GSON).gameData(RuneLiteAPI.GSON);
		context = TestFactories.combatContext(TestData.monster(100, 20), Levels.maxed(), false, true, null);
	}

	private static List<Double> progress()
	{
		Limits settings = Limits.builder().mode(SearchMode.UNLIMITED)
			.spellbooks(Collections.emptySet()).build();
		List<Double> seen = new ArrayList<>();
		List<Setup> results = com.bestgearsetup.calc.Optimizers.of(data, context, settings, id -> false, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, seen::add);
		assertFalse(results.isEmpty());
		return seen;
	}

	@Test
	public void progressRisesToCompletion()
	{
		List<Double> seen = progress();
		assertTrue("reports more than start and end", seen.size() > 2);
		assertEquals("starts at zero", 0, seen.get(0), 0);
		for (int i = 1; i < seen.size(); i++)
		{
			assertTrue("never falls", seen.get(i) >= seen.get(i - 1));
		}
		assertEquals("ends complete", 1, seen.get(seen.size() - 1), 1e-9);
	}

	@Test
	public void aClassTheTargetIgnoresIsCompleteAtOnce()
	{
		List<Double> seen = new ArrayList<>();
		// Dusk takes melee damage only.
		Monster dusk = TestData.monster(100, 20);
		dusk.setId(7851);
		Context meleeOnly = TestFactories.combatContext(dusk, Levels.maxed(), false, true, null);
		assertTrue(com.bestgearsetup.calc.Optimizers.of(data, meleeOnly, Limits.builder().build(), id -> false, Gear::getPrice)
			.optimize(Combat.RANGED, () -> false, seen::add).isEmpty());
		assertEquals(Collections.singletonList(1.0), seen);
	}
}
