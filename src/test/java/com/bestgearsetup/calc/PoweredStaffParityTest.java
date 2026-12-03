package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

/** The powered staff penalties moved into name-lists.json must give exactly the original max hits. */
public class PoweredStaffParityTest
{
	@Test
	public void maxHitsMatchTheOriginalChain() throws Exception
	{
		Game data = WikiData.get(RuneLiteAPI.GSON).gameData(RuneLiteAPI.GSON);
		int staves = 0;
		for (Gear weapon : data.getItems(Slot.WEAPON))
		{
			for (int magic = 1; magic <= 130; magic++)
			{
				assertEquals(weapon.getName() + " at " + magic, poweredStaffMaxHit(weapon, magic),
					Weapons.poweredStaffMaxHit(weapon, magic));
			}
			staves += poweredStaffMaxHit(weapon, 99) > 0 ? 1 : 0;
		}
		assertTrue("powered staves compared", staves > 20);
	}

	/** Verbatim copy of Weapons.poweredStaffMaxHit before the move. */
	static int poweredStaffMaxHit(Gear weapon, int magic)
	{
		String name = Mitigation.lower(weapon);
		int third = magic / 3;
		if (name.contains("uncharged"))
		{
			return -1;
		}
		if (name.startsWith("thammaron's sceptre"))
		{
			return Math.max(1, third - 8);
		}
		if (name.startsWith("accursed sceptre"))
		{
			return Math.max(1, third - 6);
		}
		if (name.equals("starter staff"))
		{
			return 8;
		}
		if (name.startsWith("crystal staff") || name.startsWith("corrupted staff"))
		{
			return name.contains("perfected") ? 39 : name.contains("attuned") ? 31 : name.contains("basic") ? 23 : -1;
		}
		if (name.startsWith("tumeken's shadow"))
		{
			return third + 1;
		}
		if (name.startsWith("sanguinesti staff") || name.startsWith("holy sanguinesti staff"))
		{
			return third;
		}
		if (name.startsWith("trident of the swamp") || name.equals("dawnbringer"))
		{
			return Math.max(1, third - 2);
		}
		if (name.startsWith("trident of the seas"))
		{
			return Math.max(1, third - 5);
		}
		if (name.startsWith("eye of ayak"))
		{
			return Math.max(1, third - 6);
		}
		if (name.startsWith("warped sceptre"))
		{
			return (8 * magic + 96) / 37;
		}
		if (name.startsWith("bone staff"))
		{
			return Math.max(1, third - 5) + 10;
		}
		if (name.startsWith("zorya's tome"))
		{
			// Wiki "Zorya's tome", Maximum hit: floor(Magic / 3) - 9, so 24 at 99 Magic.
			return Math.max(1, third - 9);
		}
		return -1;
	}
}
