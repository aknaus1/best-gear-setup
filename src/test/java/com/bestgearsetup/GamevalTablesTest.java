package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.supplies.Runes;
import com.google.gson.JsonElement;
import java.util.*;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

/**
 * The id tables bundled in name-lists.json, checked against RuneLite's gameval constants so a renumbered id in a
 * future client fails here instead of silently showing the wrong icon or splitting an item's ownership.
 */
public class GamevalTablesTest
{
	private final Map<String, Integer> sprites = new HashMap<>();
	private final List<List<Integer>> groups = new ArrayList<>();

	private void sprite(String spell, int id)
	{
		sprites.put(spell, id);
	}

	private void group(int... ids)
	{
		List<Integer> row = new ArrayList<>();
		for (int id : ids)
		{
			row.add(id);
		}
		groups.add(row);
	}

	private void expected()
	{
		sprite("wind strike", SpriteID.Magicon.WIND_STRIKE);
		sprite("water strike", SpriteID.Magicon.WATER_STRIKE);
		sprite("earth strike", SpriteID.Magicon.EARTH_STRIKE);
		sprite("fire strike", SpriteID.Magicon.FIRE_STRIKE);
		sprite("wind bolt", SpriteID.Magicon.WIND_BOLT);
		sprite("water bolt", SpriteID.Magicon.WATER_BOLT);
		sprite("earth bolt", SpriteID.Magicon.EARTH_BOLT);
		sprite("fire bolt", SpriteID.Magicon.FIRE_BOLT);
		sprite("wind blast", SpriteID.Magicon.WIND_BLAST);
		sprite("water blast", SpriteID.Magicon.WATER_BLAST);
		sprite("earth blast", SpriteID.Magicon.EARTH_BLAST);
		sprite("fire blast", SpriteID.Magicon.FIRE_BLAST);
		sprite("wind wave", SpriteID.Magicon.WIND_WAVE);
		sprite("water wave", SpriteID.Magicon.WATER_WAVE);
		sprite("earth wave", SpriteID.Magicon.EARTH_WAVE);
		sprite("fire wave", SpriteID.Magicon.FIRE_WAVE);
		sprite("wind surge", SpriteID.Magicon2.WIND_SURGE);
		sprite("water surge", SpriteID.Magicon2.WATER_SURGE);
		sprite("earth surge", SpriteID.Magicon2.EARTH_SURGE);
		sprite("fire surge", SpriteID.Magicon2.FIRE_SURGE);
		sprite("crumble undead", SpriteID.Magicon.CRUMBLE_UNDEAD);
		sprite("iban blast", SpriteID.Magicon.IBAN_BLAST);
		sprite("magic dart", SpriteID.Magicon2.MAGIC_DART);
		sprite("saradomin strike", SpriteID.Magicon.SARADOMIN_STRIKE);
		sprite("claws of guthix", SpriteID.Magicon.CLAWS_OF_GUTHIX);
		sprite("flames of zamorak", SpriteID.Magicon.FLAMES_OF_ZAMORAK);
		sprite("smoke rush", SpriteID.Magicon2.SMOKE_RUSH);
		sprite("shadow rush", SpriteID.Magicon2.SHADOW_RUSH);
		sprite("blood rush", SpriteID.Magicon2.BLOOD_RUSH);
		sprite("ice rush", SpriteID.Magicon2.ICE_RUSH);
		sprite("smoke burst", SpriteID.Magicon2.SMOKE_BURST);
		sprite("shadow burst", SpriteID.Magicon2.SHADOW_BURST);
		sprite("blood burst", SpriteID.Magicon2.BLOOD_BURST);
		sprite("ice burst", SpriteID.Magicon2.ICE_BURST);
		sprite("smoke blitz", SpriteID.Magicon2.SMOKE_BLITZ);
		sprite("shadow blitz", SpriteID.Magicon2.SHADOW_BLITZ);
		sprite("blood blitz", SpriteID.Magicon2.BLOOD_BLITZ);
		sprite("ice blitz", SpriteID.Magicon2.ICE_BLITZ);
		sprite("smoke barrage", SpriteID.Magicon2.SMOKE_BARRAGE);
		sprite("shadow barrage", SpriteID.Magicon2.SHADOW_BARRAGE);
		sprite("blood barrage", SpriteID.Magicon2.BLOOD_BARRAGE);
		sprite("ice barrage", SpriteID.Magicon2.ICE_BARRAGE);
		sprite("ghostly grasp", SpriteID.MagicNecroOn.GHOSTLY_GRASP);
		sprite("skeletal grasp", SpriteID.MagicNecroOn.SKELETAL_GRASP);
		sprite("undead grasp", SpriteID.MagicNecroOn.UNDEAD_GRASP);
		sprite("inferior demonbane", SpriteID.MagicNecroOn.INFERIOR_DEMONBANE);
		sprite("superior demonbane", SpriteID.MagicNecroOn.SUPERIOR_DEMONBANE);
		sprite("dark demonbane", SpriteID.MagicNecroOn.DARK_DEMONBANE);
		group(ItemID.AMULET_OF_GLORY, ItemID.AMULET_OF_GLORY_1, ItemID.AMULET_OF_GLORY_2, ItemID.AMULET_OF_GLORY_3, ItemID.AMULET_OF_GLORY_4, ItemID.AMULET_OF_GLORY_5, ItemID.AMULET_OF_GLORY_6);
		group(ItemID.TRAIL_AMULET_OF_GLORY, ItemID.TRAIL_AMULET_OF_GLORY_1, ItemID.TRAIL_AMULET_OF_GLORY_2, ItemID.TRAIL_AMULET_OF_GLORY_3, ItemID.TRAIL_AMULET_OF_GLORY_4, ItemID.TRAIL_AMULET_OF_GLORY_5, ItemID.TRAIL_AMULET_OF_GLORY_6);
		group(ItemID.RING_OF_WEALTH, ItemID.RING_OF_WEALTH_5, ItemID.RING_OF_WEALTH_4, ItemID.RING_OF_WEALTH_3, ItemID.RING_OF_WEALTH_2, ItemID.RING_OF_WEALTH_1);
		group(ItemID.RING_OF_WEALTH_I, ItemID.RING_OF_WEALTH_I5, ItemID.RING_OF_WEALTH_I4, ItemID.RING_OF_WEALTH_I3, ItemID.RING_OF_WEALTH_I2, ItemID.RING_OF_WEALTH_I1);
		group(ItemID.TOTS_UNCHARGED, ItemID.TOTS_CHARGED);
		group(ItemID.TOXIC_TOTS_UNCHARGED, ItemID.TOXIC_TOTS_CHARGED);
		group(ItemID.TOTS_I_UNCHARGED, ItemID.TOTS_I_CHARGED);
		group(ItemID.TOXIC_TOTS_I_UNCHARGED, ItemID.TOXIC_TOTS_I_CHARGED);
		group(ItemID.TOXIC_BLOWPIPE, ItemID.TOXIC_BLOWPIPE_LOADED);
		group(ItemID.TOXIC_SOTD, ItemID.TOXIC_SOTD_CHARGED);
		group(ItemID.SERPENTINE_HELM, ItemID.SERPENTINE_HELM_CHARGED);
		group(ItemID.SERPENTINE_HELM_CYAN, ItemID.SERPENTINE_HELM_CHARGED_CYAN);
		group(ItemID.SERPENTINE_HELM_RED, ItemID.SERPENTINE_HELM_CHARGED_RED);
		group(ItemID.SANGUINESTI_STAFF_UNCHARGED, ItemID.SANGUINESTI_STAFF);
		group(ItemID.SANGUINESTI_STAFF_UNCHARGED_OR, ItemID.SANGUINESTI_STAFF_OR);
		group(ItemID.SCYTHE_OF_VITUR_UNCHARGED, ItemID.SCYTHE_OF_VITUR);
		group(ItemID.SCYTHE_OF_VITUR_UNCHARGED_OR, ItemID.SCYTHE_OF_VITUR_OR);
		group(ItemID.SCYTHE_OF_VITUR_UNCHARGED_BL, ItemID.SCYTHE_OF_VITUR_BL);
		group(ItemID.TUMEKENS_SHADOW_UNCHARGED, ItemID.TUMEKENS_SHADOW);
		group(ItemID.TOXIC_BLOWPIPE_ORNAMENT, ItemID.TOXIC_BLOWPIPE_LOADED_ORNAMENT);
		group(ItemID.WILD_CAVE_CHAINMACE_UNCHARGED, ItemID.WILD_CAVE_CHAINMACE_CHARGED);
		group(ItemID.WILD_CAVE_BOW_UNCHARGED, ItemID.WILD_CAVE_BOW_CHARGED);
		group(ItemID.WILD_CAVE_SCEPTRE_UNCHARGED, ItemID.WILD_CAVE_SCEPTRE_CHARGED);
		group(ItemID.WILD_CAVE_WEBWEAVER_UNCHARGED, ItemID.WILD_CAVE_WEBWEAVER_CHARGED);
		group(ItemID.WILD_CAVE_URSINE_UNCHARGED, ItemID.WILD_CAVE_URSINE_CHARGED);
		group(ItemID.WILD_CAVE_ACCURSED_UNCHARGED, ItemID.WILD_CAVE_ACCURSED_CHARGED);
		group(ItemID.WILD_CAVE_ACCURSED_UNCHARGED_RECOL, ItemID.WILD_CAVE_ACCURSED_CHARGED_RECOL);
		group(ItemID.WILD_CAVE_SCEPTRE_UNCHARGED_RECOL, ItemID.WILD_CAVE_SCEPTRE_CHARGED_RECOL);
		group(ItemID.TOME_OF_FIRE_UNCHARGED, ItemID.TOME_OF_FIRE);
		group(ItemID.TOME_OF_WATER_UNCHARGED, ItemID.TOME_OF_WATER);
		group(ItemID.TOME_OF_EARTH_UNCHARGED, ItemID.TOME_OF_EARTH);
	}

	@Test
	public void potionTablesMatchFourDoseIds()
	{
		assertEquals(Map.of(
			String.valueOf(ItemID._4DOSE2COMBAT), ItemID._4DOSEDIVINECOMBAT,
			String.valueOf(ItemID._4DOSE2ATTACK), ItemID._4DOSEDIVINEATTACK,
			String.valueOf(ItemID._4DOSE2STRENGTH), ItemID._4DOSEDIVINESTRENGTH,
			String.valueOf(ItemID._4DOSERANGERSPOTION), ItemID._4DOSEDIVINERANGE,
			String.valueOf(ItemID._4DOSE1MAGIC), ItemID._4DOSEDIVINEMAGIC,
			String.valueOf(ItemID._4DOSEBATTLEMAGE), ItemID._4DOSEDIVINEBATTLEMAGE,
			String.valueOf(ItemID._4DOSEBASTION), ItemID._4DOSEDIVINEBASTION), Names.exact("divine potions"));
		assertEquals(Map.of(
			ItemID._4DOSE2ATTACK, List.of(ItemID._4DOSE2COMBAT),
			ItemID._4DOSE2STRENGTH, List.of(ItemID._4DOSE2COMBAT),
			ItemID._4DOSE2COMBAT, List.of(ItemID._4DOSE2ATTACK, ItemID._4DOSE2STRENGTH),
			ItemID._4DOSE1ATTACK, List.of(ItemID._4DOSECOMBAT),
			ItemID.STRENGTH4, List.of(ItemID._4DOSECOMBAT),
			ItemID._4DOSECOMBAT, List.of(ItemID._4DOSE1ATTACK, ItemID.STRENGTH4)), Names.relatedIds("same boost"));
	}

	@Test
	public void unlockFlagsAndDiaryRewardsMatchGamevalIds()
	{
		assertEquals(Map.of(
			"rigour", VarbitID.PRAYER_RIGOUR_UNLOCKED,
			"augury", VarbitID.PRAYER_AUGURY_UNLOCKED,
			"deadeye", VarbitID.PRAYER_DEADEYE_UNLOCKED,
			"mystic vigour", VarbitID.PRAYER_MYSTIC_VIGOUR_UNLOCKED,
			"zeal", VarbitID.PRAYER_ZEAL_UNLOCKED,
			"air", VarbitID.TFA_MOTE_AIR_UNLOCKED,
			"water", VarbitID.TFA_MOTE_WATER_UNLOCKED,
			"earth", VarbitID.TFA_MOTE_EARTH_UNLOCKED,
			"fire", VarbitID.TFA_MOTE_FIRE_UNLOCKED), Names.exact("unlock flags"));
		List<Integer> rewards = new ArrayList<>();
		Names.rows("elite diary rewards").forEach(id -> rewards.add(id.getAsInt()));
		assertEquals(List.of(ItemID.ZEAH_BLESSING_ELITE, ItemID.ATJUN_GLOVES_ELITE,
			ItemID.VARROCK_ARMOUR_ELITE, ItemID.WILDERNESS_SWORD_ELITE, ItemID.MORYTANIA_LEGS_ELITE,
			ItemID.FALADOR_SHIELD_ELITE, ItemID.ARDY_CAPE_ELITE, ItemID.LUMBRIDGE_RING_ELITE,
			ItemID.FREMENNIK_BOOTS_ELITE, ItemID.DESERT_AMULET_ELITE, ItemID.SEERS_HEADBAND_ELITE,
			ItemID.WESTERN_BANNER_ELITE), rewards);
	}

	@Test
	public void spellSpritesMatchTheGamevalIds()
	{
		expected();
		assertEquals(sprites, Names.exact("spell sprites"));
		sprites.forEach((spell, id) -> assertEquals(spell, (int) id, Runes.sprite(spell)));
		assertEquals(-1, Runes.sprite("not a spell"));
	}

	@Test
	public void ownershipChargeGroupsMatchTheGamevalIds()
	{
		expected();
		List<List<Integer>> bundled = new ArrayList<>();
		for (JsonElement row : Names.rows("ownership charge groups"))
		{
			List<Integer> ids = new ArrayList<>();
			row.getAsJsonArray().forEach(id -> ids.add(id.getAsInt()));
			bundled.add(ids);
		}
		assertEquals(groups, bundled);
	}
}
