package com.bestgearsetup.data;

import com.google.gson.Gson;
import java.io.IOException;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.RequiredArgsConstructor;

/**
 * Game data from the bundled OSRS Wiki snapshots. Nothing is downloaded; the first call parses the
 * bundles, so call it off the client thread.
 */
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class GameDataLoader
{
	private final Gson gson;

	/** Monsters, equipment, spells, prayers and potions. */
	public GameData loadGameData() throws IOException
	{
		return WikiGameData.get(gson).gameData(gson);
	}

	/** Full stats for the selected variant, as a copy the caller may adjust. */
	public Monster getMonster(Summary summary) throws IOException
	{
		Monster monster = WikiMonsters.get(gson).monster(summary.getName());
		if (monster == null)
		{
			throw new IOException("No bundled Wiki data for " + summary.getName());
		}
		return monster;
	}
}
