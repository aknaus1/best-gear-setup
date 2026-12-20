package com.bestgearsetup.calc;

import com.bestgearsetup.data.Combat;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class TargetSearchTest
{
	@Test
	public void tabsKeepOtherLimitsAndUseFreshOptimizersForSwaps()
	{
		Limits limits = Limits.builder().mode(SearchMode.BUDGET).budget(45000).build();
		List<Optimizer> created = new ArrayList<>();
		List<Limits> inputs = new ArrayList<>();
		TargetSearch search = new TargetSearch(limits, tab ->
		{
			inputs.add(tab);
			Optimizer optimizer = mock(Optimizer.class);
			created.add(optimizer);
			return optimizer;
		});
		BooleanSupplier cancelled = () -> false;
		DoubleConsumer progress = ignored -> { };
		Combat[] classes = {Combat.MELEE, Combat.MELEE, Combat.MELEE, Combat.RANGED, Combat.MAGIC, Combat.RANGED};
		for (Style.Type type : Style.Type.values())
		{
			search.search(type, cancelled, progress);
			verify(created.get(type.ordinal())).optimize(classes[type.ordinal()], cancelled, progress);
			assertEquals(limits.toBuilder().styles(EnumSet.of(type)).build(), inputs.get(type.ordinal()));
		}
		assertNotSame(created.get(0), search.optimizer(Style.Type.STAB));
		assertEquals(EnumSet.allOf(Style.Type.class), limits.getStyles());
	}
}
