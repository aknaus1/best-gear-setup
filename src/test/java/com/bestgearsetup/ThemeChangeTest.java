package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.ui.Sidebar;
import com.bestgearsetup.ui.Theme;
import javax.swing.SwingUtilities;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import org.junit.After;
import org.junit.Test;

public class ThemeChangeTest
{
	private Theme chosen = Theme.CLASSIC;

	@After
	public void backToClassic()
	{
		Theme.use(Theme.CLASSIC);
	}

	@Test
	public void changingTheSettingOrTheProfileRepaintsThePanelInTheChosenTheme() throws Exception
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{
				return ConfigItemsForTests.descriptor();
			}

			@Override
			public OwnedItems getOwnedItems()
			{
				return ConfigItemsForTests.emptyOwnedItems();
			}
		};
		plugin.config = new Options()
		{
			@Override
			public Theme theme()
			{
				return chosen;
			}
		};
		Sidebar[] panels = new Sidebar[1];
		SwingUtilities.invokeAndWait(() -> panels[0] = new Sidebar(plugin, plugin.config, null, null, null));
		plugin.panel = panels[0];

		chosen = Theme.FORGED;
		ConfigChanged changed = new ConfigChanged();
		changed.setGroup(Options.GROUP);
		changed.setKey(Options.THEME_KEY);
		plugin.onConfigChanged(changed);
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals("Forged", painter(panels[0]));

		chosen = Theme.CLASSIC;
		plugin.onProfileChanged(new ProfileChanged());
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals("a profile switch follows the new profile's theme", "MetalButtonUI", painter(panels[0]));
	}

	@Test
	public void savingTheThemeAndCustomThemeTogetherReThemesOnce() throws Exception
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{
				return ConfigItemsForTests.descriptor();
			}

			@Override
			public OwnedItems getOwnedItems()
			{
				return ConfigItemsForTests.emptyOwnedItems();
			}
		};
		plugin.config = new Options() {};
		int[] applied = {0};
		Sidebar[] panels = new Sidebar[1];
		SwingUtilities.invokeAndWait(() -> panels[0] = new Sidebar(plugin, plugin.config, null, null, null)
		{
			@Override
			public void applyTheme()
			{
				applied[0]++;
				super.applyTheme();
			}
		});
		plugin.panel = panels[0];
		// As the Custom theme editor saves: both keys from one event on the Swing thread.
		SwingUtilities.invokeAndWait(() ->
		{
			for (String key : new String[]{Options.CUSTOM_THEME_KEY, Options.THEME_KEY})
			{
				ConfigChanged changed = new ConfigChanged();
				changed.setGroup(Options.GROUP);
				changed.setKey(key);
				plugin.onConfigChanged(changed);
			}
		});
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(1, applied[0]);
		// The next change still applies.
		ConfigChanged again = new ConfigChanged();
		again.setGroup(Options.GROUP);
		again.setKey(Options.THEME_KEY);
		plugin.onConfigChanged(again);
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals(2, applied[0]);
	}

	@Test
	public void aProfileSwitchKeepsEachProfilesSeenChanges() throws Exception
	{
		java.util.Map<String, Object>[] profile = new java.util.Map[]{new java.util.HashMap<>()};
		int[] specDwh = {2};
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{
				return ConfigItemsForTests.descriptor();
			}

			@Override
			public OwnedItems getOwnedItems()
			{
				return ConfigItemsForTests.emptyOwnedItems();
			}

			@Override
			public void setConfig(String key, Object value)
			{
				profile[0].put(key, value);
			}

			@Override
			public String seenChanges()
			{
				return (String) profile[0].get(Options.SEEN_KEY);
			}
		};
		plugin.config = new Options()
		{
			@Override
			public int specDwh()
			{
				return specDwh[0];
			}

			@Override
			public boolean aoe()
			{
				return true;
			}
		};
		Sidebar[] panels = new Sidebar[1];
		SwingUtilities.invokeAndWait(() ->
		{
			panels[0] = new Sidebar(plugin, plugin.config, null, null, null);
			// Profile A sees both changed cards, then leaves only Pre-fight preparation open.
			button(panels[0], "fightEditorButton").doClick();
			button(panels[0], "preparationToggle").doClick();
			button(panels[0], "fightConditionsToggle").doClick();
		});
		plugin.panel = panels[0];
		String seenInA = (String) profile[0].get(Options.SEEN_KEY);
		assertTrue(seenInA, seenInA.contains("fightConditions:") && seenInA.contains("preparation:"));

		// Profile B changed the open card differently, so the switch shows it unseen and saves what's seen.
		profile[0] = new java.util.HashMap<>();
		specDwh[0] = 3;
		plugin.onProfileChanged(new ProfileChanged());
		SwingUtilities.invokeAndWait(() -> { });
		SwingUtilities.invokeAndWait(() -> { });
		String seenInB = (String) profile[0].get(Options.SEEN_KEY);
		assertFalse("Profile A's seen cards don't carry into B: " + seenInB,
			seenInB != null && seenInB.contains("fightConditions:"));
	}

	private static javax.swing.JButton button(java.awt.Container root, String name)
	{
		for (java.awt.Component child : root.getComponents())
		{
			if (child instanceof javax.swing.JButton && name.equals(child.getName()))
			{
				return (javax.swing.JButton) child;
			}
			if (child instanceof java.awt.Container)
			{
				javax.swing.JButton found = button((java.awt.Container) child, name);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** The look delegate of the Search again button. */
	private static String painter(java.awt.Container root)
	{
		for (java.awt.Component child : root.getComponents())
		{
			if (child instanceof javax.swing.JButton && "Search again".equals(((javax.swing.JButton) child).getText()))
			{
				return ((javax.swing.JButton) child).getUI().getClass().getSimpleName();
			}
			if (child instanceof java.awt.Container)
			{
				String found = painter((java.awt.Container) child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}
}
