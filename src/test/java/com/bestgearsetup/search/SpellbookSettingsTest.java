package com.bestgearsetup.search;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.Assumptions;
import com.bestgearsetup.Options;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public class SpellbookSettingsTest
{
	@Test
	public void searchUsesTheSnapshotSpellbookExclusions()
	{
		Options defaults = new Options() {};
		assertEquals(Set.of("standard", "ancient", "arceuus"), SearchRunner.buildSettings(defaults).getSpellbooks());
		Options partial = Assumptions.capture(defaults, Map.of(Options.EXCLUDED_SPELLBOOKS_KEY, " Ancient, arceuus "));
		assertEquals(Set.of("standard"), SearchRunner.buildSettings(partial).getSpellbooks());
		Options all = Assumptions.capture(partial, Map.of(Options.EXCLUDED_SPELLBOOKS_KEY, "standard,ancient,arceuus"));
		assertTrue(SearchRunner.buildSettings(all).getSpellbooks().isEmpty());
	}
}
