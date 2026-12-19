package com.bestgearsetup.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

public class GameDataLoaderTest
{
	@Test
	public void targetsWithoutFixedHealthAreSearchableAndMatchTheirNpcIds() throws Exception
	{
		GameDataLoader loader = new GameDataLoader(RuneLiteAPI.GSON);
		Game game = loader.loadGameData();
		Summary crab = game.searchMonsterGroups("Gemstone Crab", 1, true).get(0).getPrimary();
		assertEquals(crab, game.matchNpc(14779, null, 0));
		Monster target = loader.getMonster(crab);
		assertEquals(0, target.getHitpoints());
		assertEquals(1, target.getDefenceLevel());
		assertTrue(target.isImmuneThrall());
		Monster lava = loader.getMonster(game.matchNpc(7817, null, 0));
		assertEquals("lava beast", lava.getName());
		assertEquals("water", lava.getWeaknessType());
		Monster nylo = loader.getMonster(game.matchNpc(10845, null, 0));
		assertEquals("nylocas matomenos (entry mode verzik)", nylo.getName());
		assertTrue(nylo.hasAttribute("theatre of blood"));
		assertEquals(64, loader.getMonster(game.matchNpc(10820, null, 0)).getHitpoints());
	}

	@Test
	public void everythingComesFromTheBundledSnapshots() throws Exception
	{
		GameDataLoader loader = new GameDataLoader(RuneLiteAPI.GSON);
		Game data = loader.loadGameData();
		assertFalse(data.getMonsters().isEmpty());
		assertTrue(data.getItems(Slot.WEAPON).size() > 600);
		assertTrue(data.getSpells().size() > 40);
		assertFalse(data.getPrayers(Combat.MAGIC).isEmpty());
		assertFalse(data.getPotions("strength").isEmpty());
		Summary vorkath = data.matchNpc(8061, "Vorkath", 732);
		assertNotNull(vorkath);
		Monster first = loader.getMonster(vorkath);
		assertEquals(vorkath.getName(), first.getName());
		// Each lookup is a copy, so search-time adjustments never leak into the bundle.
		assertNotSame(first, loader.getMonster(vorkath));
		assertTrue(WikiData.get(RuneLiteAPI.GSON).getRetrieved().startsWith("20"));
		assertTrue(Monsters.get(RuneLiteAPI.GSON).getRetrieved().startsWith("20"));
	}
}
