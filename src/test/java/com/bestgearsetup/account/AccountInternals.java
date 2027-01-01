package com.bestgearsetup.account;

import java.util.Map;
import java.util.Set;

/** Account state that tests outside this package set or read. */
public final class AccountInternals
{
	public static final int STORED_POLL_TICKS = StoredItemsBridge.POLL_TICKS;

	private AccountInternals()
	{
	}

	public static void setBank(OwnedItems owned, Map<Integer, Long> bank)
	{
		owned.bank = bank;
	}

	public static void setPotionStorage(OwnedItems owned, Map<Integer, Long> quantities)
	{
		owned.setPotionStorage(quantities);
	}

	public static void setInventory(OwnedItems owned, Map<Integer, Long> inventory)
	{
		owned.inventory = inventory;
	}

	public static void setWorn(OwnedItems owned, Map<Integer, Long> worn)
	{
		owned.worn = worn;
	}

	public static void setEquipped(OwnedItems owned, Set<Integer> equipped)
	{
		owned.equipped = equipped;
	}

	public static long coins(Map<Integer, Long> quantities)
	{
		return OwnedItems.coins(quantities);
	}
}
