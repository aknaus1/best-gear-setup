package com.bestgearsetup.bank;

import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.data.Potion;
import com.bestgearsetup.supplies.Supplies.Supply;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Inspect planned bank cells without a client or bank widgets. */
public final class BankLayouts
{
	private BankLayouts()
	{
	}

	public static Map<Integer, Integer> cellsFor(Setup setup, List<Potion> potions, List<Supply> supplies)
	{
		return Collections.unmodifiableMap(BankView.layoutFor(setup, potions, BankView::itemIds, supplies).cells);
	}
}
