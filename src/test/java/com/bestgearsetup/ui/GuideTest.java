package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.Options;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.Slot;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** The Getting started guide outlines real controls, moves on when the player acts, and is seen only once closed. */
public class GuideTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	private static Sidebar panel(List<String> writes, String... pluginsOn)
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public boolean pluginOn(String name)
			{
				return java.util.Arrays.asList(pluginsOn).contains(name);
			}

			@Override
			public void setConfig(String key, Object value)
			{
				writes.add(key + "=" + value);
			}

			@Override
			public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{
				return com.bestgearsetup.ConfigItemsForTests.descriptor();
			}

			@Override
			public OwnedItems getOwnedItems()
			{
				return com.bestgearsetup.ConfigItemsForTests.emptyOwnedItems();
			}

			@Override
			public Map<Slot, Lock> getLocks()
			{
				return Collections.emptyMap();
			}

			@Override
			public Set<Integer> getExcluded()
			{
				return Collections.emptySet();
			}
		};
		return new Sidebar(plugin, new Options() {}, null, null, null);
	}

	@Test
	public void everyStepTargetIsARealControl() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(new ArrayList<>());
			for (JsonElement step : Names.load("/com/bestgearsetup/guide.json").getAsJsonArray("steps"))
			{
				JsonObject entry = step.getAsJsonObject();
				assertNotNull(entry.get("title"));
				assertNotNull(entry.get("text"));
				// The bank's button is in game and the style tabs come with results; everything else is built with the panel.
				for (String name : entry.has("target") ? entry.get("target").getAsString().split(" ") : new String[0])
				{
					if (!Set.of("bankButton", "styleTabs").contains(name))
					{
						assertNotNull("flashed control " + name, Sidebar.named(panel, name));
					}
				}
				if (entry.has("done"))
				{
					assertTrue(Set.of("target", "bank", "fight", "gear", "settings", "results").contains(entry.get("done").getAsString()));
				}
			}
		});
	}

	@Test
	public void pagesThroughStepsAndIsSeenOnceClosed() throws Exception
	{
		List<String> writes = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(writes);
			assertFalse("hidden unless the plugin opens it", panel.tour.isVisible());
			assertNull(panel.guideTarget());
			panel.showGuide(false);
			panel.guideDone("target");
			assertTrue("closing or acting on a hidden guide writes nothing", writes.isEmpty());

			panel.showGuide(true);
			assertTrue(panel.tour.isVisible());
			assertEquals("the first step offers a way out", "Skip tour", panel.tour.back.getText());
			// With no data loaded and no results, only the version, result and style tab steps are passed over.
			int steps = 1;
			while (panel.tour.next.getText().equals("Next"))
			{
				panel.tour.next.doClick();
				steps++;
			}
			assertTrue("walks through the whole panel", steps >= 20);
			assertEquals("Back", panel.tour.back.getText());
			assertTrue(writes.isEmpty());

			panel.tour.next.doClick();
			assertFalse(panel.tour.isVisible());
			assertNull("no outline once closed", panel.guideTarget());
			assertEquals(Collections.singletonList(Options.GUIDE_KEY + "=true"), writes);
		});
	}

	@Test
	public void movesOnOnlyForTheCurrentStepsAction() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(new ArrayList<>());
			panel.showGuide(true);
			assertNull("the welcome outlines nothing", panel.guideTarget());
			while (!"search suggestions".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
			panel.guideDone("bank");
			assertEquals("another step's action is ignored", "search suggestions", panel.guideTarget());
			panel.guideDone("target");
			assertEquals("picking a target moves on, past the version list it has none of", "mode", panel.guideTarget());
			while (!"settingsButton".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
			((javax.swing.JButton) Sidebar.named(panel, "settingsButton")).doClick();
			assertEquals("opening Settings moves on to a section inside it", "optionsSection", panel.guideTarget());
			while (!"settingsBack".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
			((javax.swing.JButton) Sidebar.named(panel, "settingsBack")).doClick();
			assertEquals("going back moves on", "fightEditorButton", panel.guideTarget());
			while (!"bankButton".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
			panel.guideDone("target");
			assertEquals("bankButton", panel.guideTarget());
			panel.guideDone("bank");
			assertFalse("opening the gear layout moves on", "bankButton".equals(panel.guideTarget()));
		});
	}

	@Test
	public void opensTheViewAndSectionAStepPointsAt() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(new ArrayList<>());
			panel.showGuide(true);
			while (!"settingsButton".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
			panel.tour.next.doClick();
			assertEquals("optionsSection", panel.guideTarget());
			assertTrue("Next without clicking Settings opens it", Sidebar.named(panel, "settingsEditor").isVisible());
			assertTrue("and the section the step is about", Sidebar.named(panel, "optionsContent").isVisible());
			panel.tour.back.doClick();
			assertTrue("Back returns to the results", Sidebar.named(panel, "resultsScroll").isVisible());
			assertEquals("settingsButton", panel.guideTarget());
		});
	}

	@Test
	public void resultStepsWaitForARunningSearch() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(new ArrayList<>());
			panel.showGuide(true);
			while (!"mode".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
			com.bestgearsetup.data.Summary boss = new com.bestgearsetup.data.Summary();
			boss.setName("Vorkath");
			panel.showSearching(boss);
			panel.tour.next.doClick();
			assertEquals("the result is on its way, so its step shows", "results", panel.guideTarget());
			panel.tour.next.doClick();
			assertEquals("styleTabs", panel.guideTarget());
		});
	}

	@Test
	public void skipTourAndEscEndIt() throws Exception
	{
		List<String> writes = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(writes);
			javax.swing.Action esc = panel.getActionMap().get("endTour");
			assertFalse("Esc is left alone while the tour is closed", esc.isEnabled());
			panel.showGuide(true);
			panel.tour.back.doClick();
			assertFalse("Skip tour ends it", panel.tour.isVisible());
			assertEquals(Collections.singletonList(Options.GUIDE_KEY + "=true"), writes);

			panel.showGuide(true);
			panel.tour.next.doClick();
			panel.tour.back.doClick();
			assertTrue("Back on a later step steps back", panel.tour.isVisible());
			assertTrue(esc.isEnabled());
			esc.actionPerformed(null);
			assertFalse("Esc ends it", panel.tour.isVisible());
		});
	}

	@Test
	public void aPluginStepLinksToItsPageAndIsPassedOverWhileThePluginIsOn() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar without = panel(new ArrayList<>());
			without.showGuide(true);
			assertFalse("the welcome has no link", without.tour.link.isVisible());
			without.tour.next.doClick();
			without.tour.next.doClick();
			assertTrue("without Dude, Where's My Stuff?, a step recommends it", without.tour.link.isVisible());
			assertEquals("Get Dude, Where's My Stuff?", without.tour.link.getText());
			without.tour.next.doClick();
			assertFalse("the next step has no link", without.tour.link.isVisible());
			assertEquals("search suggestions", without.guideTarget());

			Sidebar with = panel(new ArrayList<>(), "Dude, Where's My Stuff?");
			with.showGuide(true);
			with.tour.next.doClick();
			with.tour.next.doClick();
			assertEquals("with it on, the step is passed over", "search suggestions", with.guideTarget());
			assertFalse(with.tour.link.isVisible());
			with.tour.back.doClick();
			assertFalse("going back passes over it too", with.tour.link.isVisible());
			assertNull("back on Open your bank", with.guideTarget());
		});
	}

	@Test
	public void theFieldGuideStepShowsOnlyWhileFieldGuideIsOff() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			for (boolean on : new boolean[]{false, true})
			{
				Sidebar panel = on ? panel(new ArrayList<>(), "Field Guide") : panel(new ArrayList<>());
				panel.showGuide(true);
				while (!"findButton".equals(panel.guideTarget())) { panel.tour.next.doClick(); }
				panel.tour.next.doClick();
				assertEquals(on ? "guideButton" : null, panel.guideTarget());
				assertEquals("its Plugin Hub page is offered while it's off", !on, panel.tour.link.isVisible());
				if (!on) { assertEquals("Get Field Guide", panel.tour.link.getText()); }
			}
		});
	}
}
