package com.bestgearsetup.data;

import java.util.*;

/**
 * Equipment the player's account can buy from shops, as the Field Guide plugin reports it: the cheapest coin price
 * they qualify for (shop and row requirements met, diary and quest discounts applied), or the other currency it is
 * sold for when no open coin shop has it. An item counts as stocked when its own id or a catalogued variant is.
 */
public final class ShopStock
{
	private final Map<Integer, Long> coins;
	/** "375 Tokkul" by item id, for items no coin shop stocks. */
	private final Map<Integer, String> other;

	private ShopStock(Map<Integer, Long> coins, Map<Integer, String> other)
	{
		this.coins = coins;
		this.other = other;
	}

	public static ShopStock of(Map<Integer, Long> coins, Map<Integer, String> other)
	{
		return new ShopStock(new HashMap<>(coins), new HashMap<>(other));
	}

	/**
	 * Field Guide's "shopAccess" message: {"version": 1, "coins": {id: price}, "other": {id: "90,000 Tokkul"}}.
	 * Null for its "stopped" message, another version or anything malformed. The maps come from another plugin, so
	 * every entry is type-checked.
	 */
	public static ShopStock fromFieldGuide(Map<String, Object> data)
	{
		if (data == null || !Integer.valueOf(1).equals(data.get("version")) || data.containsKey("stopped")
			|| !(data.get("coins") instanceof Map) || !(data.get("other") instanceof Map))
		{
			return null;
		}
		Map<Integer, Long> coins = new HashMap<>();
		for (Map.Entry<?, ?> e : ((Map<?, ?>) data.get("coins")).entrySet())
		{
			if (!(e.getKey() instanceof Integer) || !(e.getValue() instanceof Integer))
			{
				return null;
			}
			coins.put((Integer) e.getKey(), (long) (Integer) e.getValue());
		}
		Map<Integer, String> other = new HashMap<>();
		for (Map.Entry<?, ?> e : ((Map<?, ?>) data.get("other")).entrySet())
		{
			if (!(e.getKey() instanceof Integer) || !(e.getValue() instanceof String))
			{
				return null;
			}
			other.put((Integer) e.getKey(), (String) e.getValue());
		}
		return new ShopStock(coins, other);
	}

	@Override
	public boolean equals(Object o)
	{
		return o instanceof ShopStock && coins.equals(((ShopStock) o).coins) && other.equals(((ShopStock) o).other);
	}

	@Override
	public int hashCode()
	{
		return coins.hashCode() * 31 + other.hashCode();
	}

	public boolean stocks(Gear item)
	{
		return price(item) >= 0;
	}

	/** Cheapest coin price; 0 when only other currencies buy it, -1 when no shop stocks it. */
	public long price(Gear item)
	{
		long best = -1;
		for (int id : ids(item))
		{
			Long coin = coins.get(id);
			if (coin != null && (best < 0 || coin < best))
			{
				best = coin;
			}
		}
		return best >= 0 ? best : otherPrice(item) != null ? 0 : -1;
	}

	/** What a stocked item no coin shop sells costs instead, e.g. "375 Tokkul"; null otherwise. */
	public String otherPrice(Gear item)
	{
		String found = null;
		for (int id : ids(item))
		{
			if (coins.containsKey(id))
			{
				return null;
			}
			found = found != null ? found : other.get(id);
		}
		return found;
	}

	private static Set<Integer> ids(Gear item)
	{
		Set<Integer> ids = new LinkedHashSet<>();
		ids.add(item.getId());
		ids.addAll(item.getVariants());
		return ids;
	}
}
