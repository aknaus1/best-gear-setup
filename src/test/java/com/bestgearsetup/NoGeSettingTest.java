package com.bestgearsetup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.ShopStock;
import java.util.Collections;
import org.junit.Test;

/** No GE is off by default, needs Field Guide, and only searches that buy (budget, best in slot) use its stock. */
public class NoGeSettingTest
{
	private static final ShopStock STOCK = ShopStock.of(Collections.singletonMap(1127, 65_000L), Collections.emptyMap());

	private static Options config(SearchMode mode, boolean noGe)
	{
		return new Options()
		{
			@Override public SearchMode mode() { return mode; }
			@Override public boolean noGe() { return noGe; }
		};
	}

	@Test
	public void offByDefault()
	{
		assertFalse(new Options() {}.noGe());
		assertNull(BestGearSetupPlugin.shopStock(new Options() {}, STOCK));
	}

	@Test
	public void onlySearchesThatBuyUseShopStock()
	{
		assertNotNull(BestGearSetupPlugin.shopStock(config(SearchMode.BUDGET, true), STOCK));
		assertNotNull(BestGearSetupPlugin.shopStock(config(SearchMode.UNLIMITED, true), STOCK));
		assertNull(BestGearSetupPlugin.shopStock(config(SearchMode.OWNED_ONLY, true), STOCK));
		assertNull(BestGearSetupPlugin.shopStock(config(SearchMode.INVENTORY_ONLY, true), STOCK));
		assertNull(BestGearSetupPlugin.shopStock(config(SearchMode.BUDGET, false), STOCK));
		assertNull("Without Field Guide, No GE is off", BestGearSetupPlugin.shopStock(config(SearchMode.BUDGET, true), null));
	}
}
