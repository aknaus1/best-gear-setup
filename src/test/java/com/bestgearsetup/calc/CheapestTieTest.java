package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.bench.SingleSearchBench;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import com.bestgearsetup.data.Monsters;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

/** Without a budget, gear tied on score is the cheapest, with the benchmark's fixed prices. */
public class CheapestTieTest
{
	private static Setup best(String monster, Combat cls) throws Exception
	{
		Game data = WikiData.get(RuneLiteAPI.GSON).gameData(RuneLiteAPI.GSON);
		Monster m = Monsters.get(RuneLiteAPI.GSON).monster(monster);
		Context ctx = TestFactories.combatContext(m, Levels.maxed(), false, true, null);
		Limits s = Limits.builder().mode(SearchMode.UNLIMITED).killSpecials(true)
			.spellbooks(new HashSet<>(Arrays.asList("standard", "arceuus", "ancient"))).build();
		List<Setup> list = com.bestgearsetup.calc.Optimizers.of(data, ctx, s, id -> false, SingleSearchBench::price).optimize(cls, () -> false, done -> { });
		return list.get(0);
	}

	@Test
	public void effectGearInAPlainSlotStillBoundsTheCheaperSearch() throws Exception
	{
		// The serpentine helm's venom kept every cheaper loadout below the bound when the bound dropped it; the
		// treads (max) add ranged strength short of the next max hit, so the cheaper (pr)(et) scores the same.
		Setup r = best("slagilith", Combat.RANGED);
		assertEquals("serpentine helm", r.getLoadout().get(Slot.HEAD).getName().toLowerCase());
		assertEquals("avernic treads (pr)(et)", r.getLoadout().get(Slot.FEET).getName().toLowerCase());
	}

	@Test
	public void effectGearAddingNothingDoesNotWinOnADearerFill() throws Exception
	{
		// Inquisitor's hauberk ties the plain body on score; its branch's dearer plain fill mustn't win. The Torva
		// platebody ties the fighter torso too and wins on its prayer bonus, not on price.
		Setup r = best("eclipse moon (clone)", Combat.MELEE);
		assertTrue(r.getLoadout().get(Slot.BODY).getName(), !r.getLoadout().get(Slot.BODY).getName().toLowerCase().startsWith("inquisitor"));
		assertTrue(String.valueOf(r.getBuyCost()), r.getBuyCost() <= 95_829_921L);
	}
}
