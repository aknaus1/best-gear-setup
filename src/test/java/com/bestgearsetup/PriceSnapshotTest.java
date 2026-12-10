package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.SampleShops;
import com.bestgearsetup.data.ShopStock;
import com.bestgearsetup.data.WikiData;
import java.util.Map;
import net.runelite.api.ItemComposition;
import net.runelite.client.game.ItemManager;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Before;
import org.junit.Test;

/** A search's prices are read from the client once and kept, so a re-search does not stall the client thread. */
public class PriceSnapshotTest
{
	private final BestGearSetupPlugin plugin = new BestGearSetupPlugin();
	private Game data;

	@Before
	public void setUp() throws Exception
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
		OwnershipRules.load();
		data = WikiData.get(RuneLiteAPI.GSON).gameData(RuneLiteAPI.GSON);
		plugin.itemManager = mock(ItemManager.class);
		when(plugin.itemManager.getItemComposition(anyInt())).thenReturn(mock(ItemComposition.class));
	}

	@Test
	public void secondSearchReadsNothingFromTheClient()
	{
		when(plugin.itemManager.getItemPrice(anyInt())).thenReturn(1000L);
		Map<Integer, Long> first = plugin.gePrices(data);
		clearInvocations(plugin.itemManager);
		assertSame(first, plugin.snapshotPrices(data, null));
		ShopStock shops = SampleShops.get();
		Map<Integer, Long> noGe = plugin.snapshotPrices(data, shops);
		verifyNoInteractions(plugin.itemManager);
		for (Gear item : data.allItems())
		{
			if (!shops.stocks(item))
			{
				assertEquals(first.get(item.getId()), noGe.get(item.getId()));
			}
		}
		assertEquals(Long.valueOf(shops.hashCode()), noGe.get(-1));
	}

	@Test
	public void pricesNotYetLoadedAreReadAgain()
	{
		Map<Integer, Long> unloaded = plugin.gePrices(data);
		when(plugin.itemManager.getItemPrice(anyInt())).thenReturn(1000L);
		Map<Integer, Long> loaded = plugin.gePrices(data);
		assertNotSame(unloaded, loaded);
		assertSame(loaded, plugin.gePrices(data));
	}
}
