package com.bestgearsetup.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A fixed shop stock for tests, as Field Guide might report it for an account that meets every requirement: a
 * 2026-11-26 Wiki storeline snapshot of equipment shops ({"coins": {id: price}, "other": {id: [currency, price]}}).
 */
public final class SampleShops
{
	private static final ShopStock STOCK = load();

	private SampleShops()
	{
	}

	public static ShopStock get()
	{
		return STOCK;
	}

	private static ShopStock load()
	{
		JsonObject root = Names.load("/com/bestgearsetup/shop-stock-sample.json");
		Map<Integer, Long> coins = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("coins").entrySet())
		{
			coins.put(Integer.parseInt(e.getKey()), e.getValue().getAsLong());
		}
		Map<Integer, String> other = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("other").entrySet())
		{
			other.put(Integer.parseInt(e.getKey()), String.format(Locale.ROOT, "%,d %s",
				e.getValue().getAsJsonArray().get(1).getAsLong(), e.getValue().getAsJsonArray().get(0).getAsString()));
		}
		return ShopStock.of(coins, other);
	}
}
