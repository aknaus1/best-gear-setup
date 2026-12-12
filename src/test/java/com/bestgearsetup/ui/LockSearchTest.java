package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

public class LockSearchTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	private static final Game DATA = load();

	private static Game load()
	{
		try
		{
			return WikiData.get(RuneLiteAPI.GSON).gameData(RuneLiteAPI.GSON);
		}
		catch (IOException e)
		{
			throw new UncheckedIOException(e);
		}
	}

	@Test
	public void anyItemCanBeLockedFromTheGearView() throws Exception
	{
		List<Gear> locked = new ArrayList<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public Game getGameData()
			{
				return DATA;
			}

			@Override
			public boolean owns(Gear item)
			{
				return false;
			}

			@Override
			public Map<Slot, Lock> getLocks()
			{
				return new EnumMap<>(Slot.class);
			}

			@Override
			public void lockItem(Gear item)
			{
				locked.add(item);
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			ConstraintsPanel panel = new ConstraintsPanel(plugin, null, null);
			IconTextField search = (IconTextField) named(panel, "lockSearch");
			Container suggestions = (Container) named(panel, "lockSuggestions");
			search.setText("lightbear");
			JButton any = button(suggestions, "Lightbearer");
			assertNotNull("Any slot finds the ring", any);
			assertEquals("Lightbearer (Ring)", any.getText());

			assertFalse("Gear cards start collapsed", named(panel, "locksContent").isVisible());
			panel.startLockSearch(Slot.RING);
			assertTrue("A lock search opens its card", named(panel, "locksContent").isVisible());
			assertEquals("Ring", ((JComboBox<?>) named(panel, "lockSlot")).getSelectedItem());
			search.setText("lightbear");
			JButton ring = button(suggestions, "Lightbearer");
			assertEquals("The slot is implied once it is chosen", "Lightbearer", ring.getText());
			ring.doClick();
			assertEquals(1, locked.size());
			assertEquals(Slot.RING, locked.get(0).getSlot());
			assertEquals("The text stays for the next pick", "lightbear", search.getText());

			panel.startLockSearch(Slot.HEAD);
			search.setText("lightbear");
			assertEquals("A ring isn't offered for the head slot", 0, suggestions.getComponentCount());
		});
	}

	@Test
	public void lockingAnExcludedItemRestoresIt()
	{
		Gear lightbearer = DATA.searchItems("lightbearer", 1, Slot.RING).get(0);
		Map<String, Object> writes = new HashMap<>();
		Set<Integer> excluded = new LinkedHashSet<>(Collections.singleton(lightbearer.getId()));
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public Set<Integer> getExcluded()
			{
				return new LinkedHashSet<>(excluded);
			}

			@Override
			public Map<Slot, Lock> getLocks()
			{
				return new EnumMap<>(Slot.class);
			}

			@Override
			public void setConfig(String key, Object value)
			{
				writes.put(key, value);
			}
		};
		plugin.lockItem(lightbearer);
		assertEquals("", writes.get("excluded"));
		assertEquals(Lock.format(Collections.singletonMap(Slot.RING, Lock.item(lightbearer.getId()))),
			writes.get("locks"));
	}

	@Test
	public void exclusionOptionsStillDistinguishOneItemFromItsFamily() throws Exception
	{
		Gear bow = DATA.getItem(Slot.WEAPON, 21012);
		BestGearSetupPlugin plugin = org.mockito.Mockito.mock(BestGearSetupPlugin.class);
		org.mockito.Mockito.when(plugin.getGameData()).thenReturn(DATA);
		org.mockito.Mockito.when(plugin.getOwnedItems()).thenReturn(org.mockito.Mockito.mock(com.bestgearsetup.account.OwnedItems.class));
		SwingUtilities.invokeAndWait(() ->
		{
			for (Component c : ItemMenus.create(bow, Slot.WEAPON, false, plugin).getComponents())
			{
				JMenuItem entry = (JMenuItem) c;
				if (entry.getText().startsWith("Exclude "))
					entry.doClick(0);
			}
		});
		List<Integer> family = new ArrayList<>();
		DATA.variantFamily(bow).forEach(item -> family.add(item.getId()));
		assertTrue(family.contains(25918));
		org.mockito.Mockito.verify(plugin).setExcluded(family, true);
		org.mockito.Mockito.verify(plugin).setExcluded(bow.getId(), true);
	}

	@Test
	public void everySlotMenuOffersAnotherItem()
	{
		List<Slot> chosen = new ArrayList<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public void chooseLockItem(Slot slot)
			{
				chosen.add(slot);
			}
		};
		// An empty, unlocked ring slot: before this, it could only be kept empty or filled.
		JPopupMenu menu = ItemMenus.create(null, Slot.RING, false, plugin);
		JMenuItem another = null;
		for (Component c : menu.getComponents())
		{
			if (c instanceof JMenuItem && ((JMenuItem) c).getText().equals("Lock ring to another item..."))
			{
				another = (JMenuItem) c;
			}
		}
		assertNotNull(another);
		another.doClick();
		assertEquals(Collections.singletonList(Slot.RING), chosen);
		assertTrue(DATA.searchItems("lightbearer", 8, Slot.HEAD).isEmpty());
	}

	private static Component named(Container root, String name)
	{
		for (Component c : root.getComponents())
		{
			if (name.equals(c.getName()))
			{
				return c;
			}
			if (c instanceof Container)
			{
				Component found = named((Container) c, name);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	private static JButton button(Container root, String prefix)
	{
		for (Component c : root.getComponents())
		{
			if (c instanceof JButton && ((JButton) c).getText().startsWith(prefix))
			{
				return (JButton) c;
			}
			if (c instanceof Container)
			{
				JButton found = button((Container) c, prefix);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}
}
