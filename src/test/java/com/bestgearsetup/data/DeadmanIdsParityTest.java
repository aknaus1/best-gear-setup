package com.bestgearsetup.data;

import static org.junit.Assert.assertEquals;
import java.util.Arrays;
import java.util.List;
import net.runelite.api.gameval.ItemID;
import org.junit.Test;

/** The Deadman item ids moved into name-lists.json must be exactly the ItemID constants the switch listed. */
public class DeadmanIdsParityTest
{
	private static final List<Integer> MAIN_GAME = Arrays.asList(ItemID.DEADMAN_AGS, ItemID.DEADMAN_VOIDWAKER,
		ItemID.DEADMAN_NIGHTMARE_STAFF_VOLATILE, ItemID.DEADMAN_DARKBOW, ItemID.DEADMAN_MA2_ZAMORAK_CAPE,
		ItemID.DEADMAN_MA2_GUTHIX_CAPE, ItemID.DEADMAN_MA2_SARADOMIN_CAPE);
	private static final List<Integer> BLIGHTED = Arrays.asList(ItemID.DEADMAN_BLIGHTED_VOIDWAKER,
		ItemID.DEADMAN_BLIGHTED_DRAGON_CLAWS, ItemID.DEADMAN_BLIGHTED_AGS, ItemID.DEADMAN_BLIGHTED_TWISTED_BOW,
		ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR, ItemID.DEADMAN_BLIGHTED_SCYTHE_OF_VITUR_UNCHARGED,
		ItemID.DEADMAN_BLIGHTED_TUMEKENS_SHADOW, ItemID.DEADMAN_BLIGHTED_DARK_BOW,
		ItemID.DEADMAN_BLIGHTED_VOLATILE_STAFF);

	@Test
	public void listsHoldExactlyTheLegacyIds()
	{
		assertEquals(MAIN_GAME, Names.ids(strings("main-game deadman item ids"), new java.util.ArrayList<>()));
		assertEquals(BLIGHTED, Names.ids(strings("blighted deadman item ids"), new java.util.ArrayList<>()));
	}

	@Test
	public void classifiesLikeTheLegacySwitch()
	{
		for (int id : MAIN_GAME)
		{
			assertEquals(false, gear(id, "Armadyl godsword (deadman)").isDmmEquipment());
		}
		for (int id : BLIGHTED)
		{
			assertEquals(true, gear(id, "Blighted weapon").isDmmEquipment());
		}
		assertEquals(false, gear(ItemID.DEADMAN_BLIGHTED_DARK_BOW + 100000, "Blighted weapon").isDmmEquipment());
		assertEquals(true, gear(1, "Statius's warhammer (deadman)").isDmmEquipment());
	}

	private static List<String> strings(String key)
	{
		List<String> out = new java.util.ArrayList<>();
		Names.rows(key).forEach(e -> out.add(e.getAsString()));
		return out;
	}

	private static Gear gear(int id, String name)
	{
		Gear g = new Gear();
		g.setId(id);
		g.setName(name);
		return g;
	}
}
