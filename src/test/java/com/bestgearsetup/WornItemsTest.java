package com.bestgearsetup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.account.AccountInternals;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.OwnershipRules;
import com.google.gson.Gson;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

public class WornItemsTest
{
	/** Main code gets the client's Gson in startUp; tests use the same instance. */
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	private static BestGearSetupPlugin wearing(int... ids) throws Exception
	{
		return plugin(equippedNow(ids));
	}

	private static OwnedItems equippedNow(int... ids) throws Exception
	{
		OwnedItems owned = new OwnedItems(null, null);
		Set<Integer> equipped = new HashSet<>();
		for (int id : ids)
		{
			equipped.add(id);
		}
		AccountInternals.setEquipped(owned, equipped);
		// Held in the bank only: owned but not worn.
		AccountInternals.setBank(owned, Collections.singletonMap(4151, 1L));
		return owned;
	}

	private static BestGearSetupPlugin plugin(OwnedItems owned) throws Exception
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		plugin.ownedItems = owned;
		return plugin;
	}

	private static Gear item(int id, Integer... variants)
	{
		Gear item = new Gear();
		item.setId(id);
		item.setVariants(Arrays.asList(variants));
		return item;
	}

	@Test
	public void wornItemsAndTheirChargeStatesCountAsEquipped() throws Exception
	{
		BestGearSetupPlugin plugin = wearing(1704);
		assertTrue(plugin.wears(item(1704)));
		// An amulet of glory (4) is equipped when the uncharged glory is worn.
		assertTrue(plugin.wears(item(1712, 1704, 1712)));
	}

	@Test
	public void itemsOnlyInTheBankAreNotEquipped() throws Exception
	{
		BestGearSetupPlugin plugin = wearing(1704);
		assertFalse(plugin.wears(item(4151)));
		assertFalse(wearing().wears(item(1704)));
	}

	@Test
	public void rememberedEquipmentIsNotEquippedWhileLoggedOut() throws Exception
	{
		// Equipment saved from an earlier session still counts as owned, but nothing is equipped until the
		// live worn container is seen.
		OwnedItems owned = new OwnedItems(null, null);
		Map<Integer, Long> remembered = new HashMap<>();
		remembered.put(1704, 1L);
		AccountInternals.setWorn(owned, remembered);
		assertFalse(plugin(owned).wears(item(1704)));
	}

	@Test
	public void loggingOutClearsEquippedItems() throws Exception
	{
		OwnedItems owned = equippedNow(1704);
		BestGearSetupPlugin plugin = plugin(owned);
		assertTrue(plugin.wears(item(1704)));
		owned.clearEquipped();
		assertFalse(plugin.wears(item(1704)));
	}

}
