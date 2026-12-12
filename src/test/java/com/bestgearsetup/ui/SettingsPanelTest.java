package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.Options;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.ConfigItemsForTests;
import com.bestgearsetup.calc.CalcMode;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.ui.components.ColorJButton;
import net.runelite.client.ui.components.IconTextField;
import org.junit.Test;

public class SettingsPanelTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	private final Map<String, Object> writes = new HashMap<>();
	private final BestGearSetupPlugin plugin = new BestGearSetupPlugin()
	{
		@Override
		public void setConfig(String key, Object value)
		{
			writes.put(key, value);
		}
	};

	@Test
	public void everyVisibleSettingIsEditableInItsSection() throws Exception
	{
		ConfigDescriptor descriptor = ConfigItemsForTests.descriptor();
		SwingUtilities.invokeAndWait(() ->
		{
			SettingsPanel panel = new SettingsPanel(plugin, new Options() {}, descriptor);
			for (ConfigItemDescriptor item : descriptor.getItems())
			{
				Component control = named(panel, item.getItem().keyName());
				if (item.getItem().hidden())
				{
					assertEquals("Hidden settings stay out of Settings: " + item.key(), null, control);
					continue;
				}
				assertNotNull("No editor for " + item.key(), control);
				Component section = named(panel, item.getItem().section() + "Content");
				assertTrue(item.key() + " belongs in section " + item.getItem().section(),
					SwingUtilities.isDescendingFrom(control, section));
			}
			assertTrue("Saved values are shown without being saved again", writes.isEmpty());
		});
	}

	@Test
	public void searchFiltersEditableRowsAndRestoresTheOpenSection() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			SettingsPanel panel = new SettingsPanel(plugin, new Options() {}, ConfigItemsForTests.descriptor());
			IconTextField search = (IconTextField) named(panel, "settingsSearch");
			Component theme = named(panel, "themeEditorContent");
			((JButton) named(panel, "themeEditorToggle")).doClick();
			JCheckBox bosses = (JCheckBox) named(panel, Options.BOSSES_ONLY_KEY);
			Component ammo = named(panel, "ammoCountRow");
			Component searchSection = named(panel, "searchSection");

			search.setText("BOSSES lists");
			assertTrue(searchSection.isVisible());
			assertTrue(bosses.getParent().isVisible());
			assertFalse(ammo.isVisible());
			bosses.doClick();
			assertEquals(true, writes.get(Options.BOSSES_ONLY_KEY));

			search.setText("no such setting");
			assertFalse(searchSection.isVisible());
			assertTrue(named(panel, "settingsNoMatches").isVisible());
			search.setText("");
			assertTrue(searchSection.isVisible());
			assertFalse(named(panel, "settingsNoMatches").isVisible());
			assertTrue(theme.isVisible());
			assertTrue(ammo.isVisible());
		});
	}

	@Test
	public void matchingAnotherRowDoesNotAcknowledgeHiddenChanges() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Options config = new Options()
			{
				@Override public boolean highlightBankGear() { return false; }
			};
			SettingsPanel panel = new SettingsPanel(plugin, config, ConfigItemsForTests.descriptor());
			panel.accordion.setOpen(true);
			IconTextField search = (IconTextField) named(panel, "settingsSearch");
			SidebarSection display = (SidebarSection) named(panel, "displaySection");
			assertTrue(display.unseen());
			search.setText("theme");
			panel.refresh();
			assertTrue(display.getContent().isVisible());
			assertFalse(named(panel, "highlightBankGearRow").isVisible());
			assertEquals(1, panel.accordion.changed());
			assertTrue(display.unseen());
			search.setText("");
			assertTrue(display.unseen());
			((JButton) named(display, "displayToggle")).doClick();
			assertFalse(display.unseen());
		});
	}

	@Test
	public void editsSaveToTheSameKeysAsRuneLitesConfigPage() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			SettingsPanel panel = new SettingsPanel(plugin, new Options() {}, ConfigItemsForTests.descriptor());
			JCheckBox bosses = (JCheckBox) named(panel, Options.BOSSES_ONLY_KEY);
			assertFalse(bosses.isSelected());
			bosses.doClick();
			assertEquals(true, writes.get(Options.BOSSES_ONLY_KEY));

			((JComboBox<?>) named(panel, "calcMode")).setSelectedItem(CalcMode.MAX_HIT);
			assertEquals(CalcMode.MAX_HIT, writes.get("calcMode"));

			((JSpinner) named(panel, "ammoCount")).setValue(500);
			assertEquals(500, writes.get("ammoCount"));
			((JSpinner) named(panel, "fillMargin")).setValue(0.5);
			assertEquals(0.5, writes.get("fillMargin"));
		});
	}

	@Test
	public void refreshShowsChangesMadeElsewhere() throws Exception
	{
		boolean[] bossesOnly = {false};
		Options config = new Options()
		{
			@Override
			public boolean bossesOnly()
			{
				return bossesOnly[0];
			}

			@Override
			public Color bankHighlightColor()
			{
				return new Color(0x12AB34);
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			SettingsPanel panel = new SettingsPanel(plugin, config, ConfigItemsForTests.descriptor());
			ColorJButton swatch = (ColorJButton) named(panel, Options.BANK_HIGHLIGHT_COLOR_KEY);
			assertEquals(new Color(0x12AB34), swatch.getColor());
			assertEquals("#12AB34", swatch.getText());
			bossesOnly[0] = true;
			panel.refresh();
			assertTrue(((JCheckBox) named(panel, Options.BOSSES_ONLY_KEY)).isSelected());
			assertTrue(writes.isEmpty());
		});
	}

	@Test
	public void runeLitesConfigPageStaysReachable() throws Exception
	{
		int[] opened = {0};
		BestGearSetupPlugin opener = new BestGearSetupPlugin()
		{
			@Override
			public void openConfiguration()
			{
				opened[0]++;
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			SettingsPanel panel = new SettingsPanel(opener, new Options() {}, ConfigItemsForTests.descriptor());
			JButton link = (JButton) named(panel, "openRuneLiteSettings");
			// Underlined with a hand cursor, so it reads as a link.
			assertEquals(java.awt.font.TextAttribute.UNDERLINE_ON,
				link.getFont().getAttributes().get(java.awt.font.TextAttribute.UNDERLINE));
			assertEquals(java.awt.Cursor.HAND_CURSOR, link.getCursor().getType());
			link.doClick();
			assertEquals(1, opened[0]);
		});
	}

	private static Component named(Container container, String name)
	{
		for (Component child : container.getComponents())
		{
			if (name.equals(child.getName()))
			{
				return child;
			}
			if (child instanceof Container)
			{
				Component found = named((Container) child, name);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}
}
