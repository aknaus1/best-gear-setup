package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.calc.TestFactories;
import com.bestgearsetup.calc.Context;
import com.bestgearsetup.calc.Optimizer;
import com.bestgearsetup.calc.Limits;
import com.bestgearsetup.calc.Levels;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.ItemCosts;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import com.bestgearsetup.data.Monsters;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.runelite.api.gameval.ItemID;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

/** Ordinary glories must not turn into trimmed recommendations through ownership expansion. */
public class GloryOwnershipTest
{
	@Test
	public void ownedOnlyRecommendsOrdinaryGloryWhenOnlyOrdinaryGloryIsHeld() throws Exception
	{
		Gson gson = RuneLiteAPI.GSON;
		Game data = WikiData.get(gson).gameData(gson);
		Monster monster = Monsters.get(gson).monster(data.matchNpc(265, null, 0).getName());
		Context context = TestFactories.combatContext(monster, Levels.maxed(), false, false, null);
		Set<Integer> owned = OwnedItems.expand(new HashSet<>(Arrays.asList(
			ItemID.DRAGON_SCIMITAR, ItemID.AMULET_OF_GLORY_4)));
		Limits settings = Limits.builder().mode(SearchMode.OWNED_ONLY)
			.spellbooks(Collections.emptySet()).build();
		List<Setup> results = com.bestgearsetup.calc.Optimizers.of(data, context, settings, owned::contains, Gear::getPrice)
			.optimize(Combat.MELEE, () -> false, done -> { });
		assertFalse(results.isEmpty());
		for (Setup result : results)
		{
			assertEquals(ItemID.AMULET_OF_GLORY, result.getLoadout().get(Slot.NECK).getId());
			assertEquals(0, result.getBuyCost());
		}
	}

	@Test
	public void trimmedGloryUsesTrimmedAcquisitionPrice()
	{
		Gear trimmed = new Gear();
		trimmed.setId(ItemID.TRAIL_AMULET_OF_GLORY_4);
		trimmed.setTradeable(true);
		assertEquals(50_000, ItemCosts.price(trimmed,
			id -> id == ItemID.TRAIL_AMULET_OF_GLORY ? 50_000 : 10_000, id -> true));
		assertEquals(ItemCosts.UNKNOWN, ItemCosts.price(trimmed,
			id -> id == ItemID.AMULET_OF_GLORY ? 10_000 : 0, id -> true));
	}
}
