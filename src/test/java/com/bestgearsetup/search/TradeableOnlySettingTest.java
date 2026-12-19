package com.bestgearsetup.search;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.Options;
import com.bestgearsetup.calc.SearchMode;
import org.junit.Test;

/** Tradeable only is off by default, applies to Best in slot alone and never to its comparison. */
public class TradeableOnlySettingTest
{
	private static Options config(SearchMode mode)
	{
		return new Options()
		{
			@Override public SearchMode mode() { return mode; }
			@Override public boolean tradeableOnly() { return true; }
		};
	}

	@Test
	public void appliesOnlyToBestInSlot()
	{
		assertFalse(new Options() {}.tradeableOnly());
		assertTrue(SearchRunner.buildSettings(config(SearchMode.UNLIMITED)).isTradeableOnly());
		for (SearchMode mode : new SearchMode[]{SearchMode.BUDGET, SearchMode.OWNED_ONLY, SearchMode.INVENTORY_ONLY})
			assertFalse(mode.name(), SearchRunner.buildSettings(config(mode)).isTradeableOnly());
	}

	@Test
	public void comparisonIsPlainBestInSlot()
	{
		Options plain = SearchRunner.bestInSlot(config(SearchMode.UNLIMITED));
		assertFalse(plain.tradeableOnly());
		assertFalse(SearchRunner.buildSettings(plain).isTradeableOnly());
	}
}
