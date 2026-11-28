package com.bestgearsetup.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

/** No GE's shop stock, as Field Guide reports it: coin prices, other currencies and catalogued variants. */
public class ShopStockTest
{
	private static final ShopStock STOCK = ShopStock.fromFieldGuide(message(
		map(1, 500, 2, 300, 5, 40), map(3, "78,000 Tokkul", 4, "6 Castle wars ticket", 5, "1 Tokkul")));

	private static Map<Integer, Object> map(Object... pairs)
	{
		Map<Integer, Object> map = new HashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			map.put((Integer) pairs[i], pairs[i + 1]);
		}
		return map;
	}

	private static Map<String, Object> message(Map<Integer, Object> coins, Map<Integer, Object> other)
	{
		Map<String, Object> data = new HashMap<>();
		data.put("version", 1);
		data.put("known", true);
		data.put("coins", coins);
		data.put("other", other);
		return data;
	}

	private static Gear gear(int id, Integer... variants)
	{
		Gear item = new Gear();
		item.setId(id);
		item.setVariants(Arrays.asList(variants));
		return item;
	}

	@Test
	public void coinItemsCostTheirCheapestShopIncludingVariants()
	{
		assertEquals(500, STOCK.price(gear(1)));
		assertEquals(300, STOCK.price(gear(1, 1, 2)));
		assertTrue(STOCK.stocks(gear(9, 9, 2)));
		assertNull(STOCK.otherPrice(gear(1)));
	}

	@Test
	public void otherCurrencyItemsCostNoCoinsAndNameTheirCurrency()
	{
		assertTrue(STOCK.stocks(gear(3)));
		assertEquals(0, STOCK.price(gear(3)));
		assertEquals("78,000 Tokkul", STOCK.otherPrice(gear(3)));
		// A coin shop for any variant wins over another currency.
		assertEquals(300, STOCK.price(gear(4, 4, 2)));
		assertNull(STOCK.otherPrice(gear(4, 4, 2)));
		assertNull(STOCK.otherPrice(gear(5)));
	}

	@Test
	public void unstockedItemsAreNotSold()
	{
		assertFalse(STOCK.stocks(gear(7)));
		assertEquals(-1, STOCK.price(gear(7)));
		assertNull(STOCK.otherPrice(gear(7)));
	}

	@Test
	public void fieldGuidesStoppedOtherVersionsAndMalformedMessagesGiveNoStock()
	{
		assertNull(ShopStock.fromFieldGuide(null));
		Map<String, Object> stopped = new HashMap<>();
		stopped.put("version", 1);
		stopped.put("stopped", true);
		assertNull(ShopStock.fromFieldGuide(stopped));
		Map<String, Object> later = message(map(1, 500), map());
		later.put("version", 2);
		assertNull(ShopStock.fromFieldGuide(later));
		assertNull("A price that isn't an int", ShopStock.fromFieldGuide(message(map(1, "500"), map())));
		assertNull(ShopStock.fromFieldGuide(message(map(1, 500), map(2, 7))));
		assertEquals(ShopStock.of(Collections.singletonMap(1, 500L), Collections.emptyMap()),
			ShopStock.fromFieldGuide(message(map(1, 500), map())));
	}
}
