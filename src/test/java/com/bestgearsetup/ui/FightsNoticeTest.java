package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.Options;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.data.Slot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** The Fights popup shows once per login to players without that plugin, and can be turned off for good. */
public class FightsNoticeTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	/** A panel whose plugin has Fights {@code installed} or not, is logged in or out by {@code in}, and records writes. */
	private static Sidebar panel(List<String> writes, boolean[] installed, boolean[] in)
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public boolean pluginInstalled(String name)
			{
				return installed[0] && "Best Gear Setup: Fights".equals(name);
			}

			@Override
			public boolean loggedIn()
			{
				return in[0];
			}

			@Override
			public boolean flag(String key)
			{
				return writes.contains(key + "=true");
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
		return new Sidebar(plugin, new Options() {}, null, null, new net.runelite.client.game.SkillIconManager());
	}

	private static void click(Sidebar panel, String name)
	{
		((JButton) Sidebar.named(panel, name)).doClick();
	}

	@Test
	public void showsOncePerLoginAndClosingWritesNothing() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			List<String> writes = new ArrayList<>();
			boolean[] in = {false};
			Sidebar panel = panel(writes, new boolean[1], in);
			assertFalse("hidden until the panel is used", panel.fightsNotice.isVisible());
			panel.onActivate();
			assertFalse("not while logged out", panel.fightsNotice.isVisible());
			in[0] = true;
			panel.onActivate();
			assertTrue("the first use after login", panel.fightsNotice.isVisible());
			click(panel, "fightsNoticeClose");
			assertFalse(panel.fightsNotice.isVisible());
			panel.onActivate();
			panel.offerFights(true);
			assertFalse("once per login", panel.fightsNotice.isVisible());
			assertTrue("closing stores nothing", writes.isEmpty());
			panel.offerFights(false);
			panel.offerFights(true);
			assertTrue("again after the next login", panel.fightsNotice.isVisible());
			click(panel, "fightsNoticeDone");
			assertFalse("Got it closes it", panel.fightsNotice.isVisible());
			assertTrue("and stores nothing", writes.isEmpty());
			panel.offerFights(false);
			panel.offerFights(true);
			assertTrue(panel.fightsNotice.isVisible());
			panel.offerFights(false);
			assertFalse("logging out takes it down", panel.fightsNotice.isVisible());
		});
	}

	@Test
	public void aLookupOpeningThePanelPassesItOverForThatLogin() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(new ArrayList<>(), new boolean[1], new boolean[]{true});
			panel.passFights();
			panel.onActivate();
			assertFalse("not over the result asked for", panel.fightsNotice.isVisible());
			panel.offerFights(false);
			panel.offerFights(true);
			assertTrue("due again after the next login", panel.fightsNotice.isVisible());
			panel.passFights();
			assertFalse("an open one makes way", panel.fightsNotice.isVisible());
		});
	}

	@Test
	public void neverAgainIsStoredAndKept() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			List<String> writes = new ArrayList<>();
			Sidebar panel = panel(writes, new boolean[1], new boolean[]{true});
			panel.onActivate();
			click(panel, "fightsNoticeNever");
			assertFalse(panel.fightsNotice.isVisible());
			assertEquals(List.of(Options.FIGHTS_NOTICE_KEY + "=true"), writes);
			panel.offerFights(false);
			panel.offerFights(true);
			assertFalse("stays off after the next login", panel.fightsNotice.isVisible());
		});
	}

	@Test
	public void notShownWithFightsInstalled() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			boolean[] installed = {true};
			Sidebar panel = panel(new ArrayList<>(), installed, new boolean[]{true});
			panel.onActivate();
			assertFalse(panel.fightsNotice.isVisible());
			installed[0] = false;
			panel.onActivate();
			assertTrue("offered once it's gone", panel.fightsNotice.isVisible());
			installed[0] = true;
			panel.onActivate();
			assertFalse("installing it takes the notice down", panel.fightsNotice.isVisible());
		});
	}

	@Test
	public void passedOverWhileTheTourIsOpen() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = panel(new ArrayList<>(), new boolean[1], new boolean[]{true});
			panel.showGuide(true);
			panel.onActivate();
			assertFalse("not under the tour", panel.fightsNotice.isVisible());
			panel.showGuide(false);
			panel.onActivate();
			assertFalse("nor later in that login, mid-use", panel.fightsNotice.isVisible());
			panel.offerFights(false);
			panel.offerFights(true);
			assertTrue("the next login offers it", panel.fightsNotice.isVisible());
		});
	}
}
