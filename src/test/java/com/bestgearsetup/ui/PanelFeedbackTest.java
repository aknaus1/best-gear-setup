package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.Options;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.calc.LockStatus;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.WikiData;
import java.awt.Component;
import java.awt.Container;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

/** Rejected input and empty searches explain themselves; estimate-changing assumptions sit beside the results. */
public class PanelFeedbackTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	private static BestGearSetupPlugin plugin()
	{
		return new BestGearSetupPlugin()
		{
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

			@Override
			public void setConfig(String key, Object value)
			{
			}
		};
	}

	@Test
	public void invalidBudgetIsExplainedAndTheSavedBudgetKept() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Options config = new Options()
			{
			};
			Sidebar panel = new Sidebar(plugin(), config, null, null, null);
			JTextField budget = panel.budgetField;
			JLabel error = (JLabel) named(panel, "budgetError");
			assertFalse(error.isVisible());
			budget.setText("nonsense");
			budget.postActionEvent();
			assertEquals(config.budget(), budget.getText());
			assertTrue(error.isVisible());
			assertTrue(error.getText().contains("nonsense"));
			assertTrue(error.getText().contains("750k"));
			budget.setText(config.budget());
			budget.postActionEvent();
			assertFalse(error.isVisible());
		});
	}

	@Test
	public void editorButtonsAreMarkedWhileTheirOptionsDifferFromDefaults() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar plain = new Sidebar(plugin(), new Options() { }, null, null, null);
			for (String name : new String[]{"fightEditorButton", "gearEditorButton", "settingsButton"})
			{
				assertFalse(name + " starts unmarked", ((Sidebar.EditorButton) named(plain, name)).marked);
			}
			BestGearSetupPlugin locked = new BestGearSetupPlugin()
			{
				@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
				{
					return com.bestgearsetup.ConfigItemsForTests.descriptor();
				}
				@Override public OwnedItems getOwnedItems() { return com.bestgearsetup.ConfigItemsForTests.emptyOwnedItems(); }
				@Override public Map<Slot, Lock> getLocks() { return Collections.singletonMap(Slot.HEAD, Lock.empty()); }
				@Override public Set<Integer> getExcluded() { return Collections.emptySet(); }
				@Override public void setConfig(String key, Object value) { }
			};
			Sidebar panel = new Sidebar(locked, new Options()
			{
				@Override public int specDwh() { return 2; }
				@Override public boolean aoe() { return true; }
				@Override public boolean styleStab() { return false; }
				// Raid scaling is hidden for a target outside raids, so a changed party size isn't counted.
				@Override public int raidPartySize() { return 5; }
			}, null, null, null);
			Sidebar.EditorButton fight = (Sidebar.EditorButton) named(panel, "fightEditorButton");
			assertTrue(fight.marked);
			assertTrue(fight.getToolTipText(), fight.getToolTipText().endsWith("; 2 changed"));
			assertEquals("Fight conditions (1)", ((javax.swing.JButton) named(panel, "fightConditionsToggle")).getText());
			assertEquals("Pre-fight preparation (1)", ((javax.swing.JButton) named(panel, "preparationToggle")).getText());
			Sidebar.EditorButton rules = (Sidebar.EditorButton) named(panel, "gearEditorButton");
			assertTrue(rules.marked);
			assertTrue(rules.getToolTipText(), rules.getToolTipText().endsWith("; 1 set"));
			Sidebar.EditorButton settings = (Sidebar.EditorButton) named(panel, "settingsButton");
			assertTrue(settings.getToolTipText(), settings.getToolTipText().endsWith("; 1 changed"));
			assertEquals("Attack styles (1)", ((javax.swing.JButton) named(panel, "optionsToggle")).getText());
		});
	}

	@Test
	public void noGeShowsOnlyWhileFieldGuideAnswersAndTheSearchBuys() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			boolean[] fieldGuide = {false};
			BestGearSetupPlugin plugin = new BestGearSetupPlugin()
			{
				@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
				{
					return com.bestgearsetup.ConfigItemsForTests.descriptor();
				}
				@Override public OwnedItems getOwnedItems() { return com.bestgearsetup.ConfigItemsForTests.emptyOwnedItems(); }
				@Override public Map<Slot, Lock> getLocks() { return Collections.emptyMap(); }
				@Override public Set<Integer> getExcluded() { return Collections.emptySet(); }
				@Override public boolean hasShopAccess() { return fieldGuide[0]; }
				@Override public void setConfig(String key, Object value) { }
			};
			Sidebar panel = new Sidebar(plugin, new Options()
			{
				@Override public SearchMode mode() { return SearchMode.BUDGET; }
			}, null, null, null);
			panel.syncFromConfig();
			assertFalse("Without Field Guide there is no No GE", panel.noGeBox.isVisible());
			fieldGuide[0] = true;
			panel.updateNoGe();
			assertTrue(panel.noGeBox.isVisible());
			panel.modeBox.setSelectedItem(SearchMode.OWNED_ONLY);
			panel.updateNoGe();
			assertFalse("Held-only searches buy nothing", panel.noGeBox.isVisible());
		});
	}

	@Test
	public void cardDotsClearOnceSeenAndReturnWithNewChanges() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Map<String, Object> saved = new java.util.HashMap<>();
			BestGearSetupPlugin plugin = new BestGearSetupPlugin()
			{
				@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
				{
					return com.bestgearsetup.ConfigItemsForTests.descriptor();
				}
				@Override public OwnedItems getOwnedItems() { return com.bestgearsetup.ConfigItemsForTests.emptyOwnedItems(); }
				@Override public Map<Slot, Lock> getLocks() { return Collections.emptyMap(); }
				@Override public Set<Integer> getExcluded() { return Collections.emptySet(); }
				@Override public void setConfig(String key, Object value) { saved.put(key, value); }
				@Override public String seenChanges() { return (String) saved.get(Options.SEEN_KEY); }
			};
			Options changed = new Options()
			{
				@Override public int specDwh() { return 2; }
				@Override public boolean aoe() { return true; }
			};
			Sidebar panel = new Sidebar(plugin, changed, null, null, null);
			Sidebar.EditorButton fight = (Sidebar.EditorButton) named(panel, "fightEditorButton");
			javax.swing.JButton conditions = (javax.swing.JButton) named(panel, "fightConditionsToggle");
			assertTrue(fight.marked);
			assertTrue("A card open before its editor is shown isn't seen", ((SidebarSection) conditions.getParent()).unseen());
			fight.doClick();
			assertTrue("Pre-fight preparation is still unseen", fight.marked);
			assertFalse(((SidebarSection) conditions.getParent()).unseen());
			((javax.swing.JButton) named(panel, "preparationToggle")).doClick();
			assertFalse("Every changed card has been seen", fight.marked);
			assertTrue("The count stays on the hover", fight.getToolTipText().endsWith("; 2 changed"));
			assertNull("Nothing else was saved", saved.get(Options.GUIDE_KEY));

			String seen = (String) saved.get(Options.SEEN_KEY);
			Sidebar next = new Sidebar(plugin, changed, null, null, null);
			next.setSeenChanges(seen);
			assertFalse("Seen changes stay seen next time", ((Sidebar.EditorButton) named(next, "fightEditorButton")).marked);
			Sidebar later = new Sidebar(plugin, new Options()
			{
				@Override public int specDwh() { return 3; }
				@Override public boolean aoe() { return true; }
			}, null, null, null);
			later.setSeenChanges(seen);
			assertTrue("A new change marks it again", ((Sidebar.EditorButton) named(later, "fightEditorButton")).marked);
			assertFalse(((SidebarSection) named(later, "fightConditionsSection")).unseen());
			assertTrue(((SidebarSection) named(later, "preparationSection")).unseen());

			// A RuneLite profile that has seen nothing: its own seen state replaces the other profile's.
			saved.remove(Options.SEEN_KEY);
			next.reloadSeenChanges();
			assertTrue("Another profile's seen state doesn't carry over",
				((Sidebar.EditorButton) named(next, "fightEditorButton")).marked);
			saved.put(Options.SEEN_KEY, seen);
			next.reloadSeenChanges();
			assertFalse(((Sidebar.EditorButton) named(next, "fightEditorButton")).marked);
		});
	}

	@Test
	public void emptySearchesSayWhyAndWhichTargetIsKept() throws Exception
	{
		Game data = WikiData.get(RuneLiteAPI.GSON).gameData(RuneLiteAPI.GSON);
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin(), new Options()
			{
				@Override
				public boolean bossesOnly()
				{
					return true;
				}
			}, null, null, null);
			panel.onDataLoaded(data);
			IconTextField search = panel.searchField;
			JLabel hint = (JLabel) named(panel, "noMatches");
			search.setText("zzzz-no-monster");
			assertTrue(hint.isVisible());
			assertTrue(hint.getText().contains("No matching monsters"));
			search.setText("dust devil");
			assertTrue("Bosses filter hides dust devils", hint.isVisible());
			assertTrue(hint.getText().contains("Search all monsters"));
			search.setText("vorkath");
			assertFalse(hint.isVisible());
		});
		assertTrue(Sidebar.noMatchesMessage(false, "Vorkath").contains("Still targeting <b>Vorkath</b>"));
	}

	@Test
	public void emptySearchCollapsesWarningsAndKeepsTheErrorRed() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin(), new Options()
			{
			}, null, null, null);
			panel.showResults(com.bestgearsetup.TestResults.of(new Monster(), 100, Collections.emptyMap(), Collections.emptyList(),
				Collections.emptyMap(), Collections.emptyMap(), false, Collections.emptyList(), false, false,
				Collections.singletonList("Ranged potion picked by name: Smelling Salts - only usable in the Tombs of Amascut.")));
			assertNull(named(panel, "assumptionWarnings"));
			assertEquals(new java.awt.Color(0xFF6B6B), panel.statusLabel.getForeground());
			JLabel warnings = (JLabel) named(panel, "searchDetails");
			assertFalse(warnings.isVisible());
			assertTrue(warnings.getText().contains("Smelling Salts"));
		});
	}

	@Test
	public void locksAreNotListedAboveResultsButABlockedLockIsExplained() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin(), new Options()
			{
			}, null, null, null);
			LockStatus used = new LockStatus(Slot.FEET, Lock.item(1), null, null, null);
			LockStatus blocked = new LockStatus(Slot.HEAD, Lock.item(2), null, "its requirements are too high", null);
			panel.showResults(com.bestgearsetup.TestResults.of(new Monster(), 100, Collections.emptyMap(), Collections.emptyList(),
				Collections.emptyMap(), Collections.emptyMap(), false, Arrays.asList(used, blocked), false, false,
				Collections.emptyList()));
			assertTrue("No lock rows above the results", named(panel, "lockFEET") == null && named(panel, "lockHEAD") == null);
			String status = panel.statusLabel.getText();
			assertTrue(status, status.contains("Head lock can't be used: its requirements are too high. Remove it under Gear."));
			assertFalse(status, status.contains("Feet lock"));
		});
	}

	@Test
	public void startingASearchKeepsThePreviousResultsAndBankLayout() throws Exception
	{
		java.util.List<Object> highlights = new java.util.ArrayList<>();
		BestGearSetupPlugin recording = new BestGearSetupPlugin()
		{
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

			@Override
			public void setConfig(String key, Object value)
			{
			}

			@Override
			public void setBankHighlightedSetup(com.bestgearsetup.calc.Setup setup)
			{
				highlights.add(setup);
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(recording, new Options()
			{
			}, null, null, null);
			panel.showResults(com.bestgearsetup.TestResults.of(new Monster(), 100, Collections.emptyMap(), Collections.emptyList(),
				Collections.emptyMap(), Collections.emptyMap(), false, Collections.emptyList(), false, false,
				Collections.singletonList("Earlier search warning")));
			highlights.clear();
			com.bestgearsetup.data.Summary next = new com.bestgearsetup.data.Summary();
			next.setName("Vorkath");
			panel.showSearching(next);
			assertNotNull("Previous results stay until the new ones arrive", named(panel, "searchDetails"));
			assertTrue("The bank layout isn't dropped while searching", highlights.isEmpty());
			assertTrue(panel.statusLabel.getText().contains("Searching setups for"));
			// Clearing forgets the shown view, so a supplies-only setting change can't bring its bank layout back.
			panel.resultView = new ResultView(com.bestgearsetup.TestResults.of(new Monster(), 100, Collections.emptyMap(),
				Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), false), null, null, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
			panel.clearResults("Account changed");
			highlights.clear();
			panel.refreshSupplies();
			assertTrue(panel.resultView == null && highlights.isEmpty());
		});
	}

	@Test
	public void anotherTargetOrFindBestSetupForgetsThePickedStyle() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin(), new Options()
			{
			}, null, null, null);
			com.bestgearsetup.data.Summary vorkath = new com.bestgearsetup.data.Summary();
			vorkath.setName("Vorkath");
			vorkath.setId(1);
			panel.selectMonster(vorkath, false);
			panel.pickedStyle = com.bestgearsetup.calc.Style.Type.STAB;
			panel.selectMonster(vorkath, false);
			assertEquals("The same target keeps it", com.bestgearsetup.calc.Style.Type.STAB, panel.pickedStyle);
			com.bestgearsetup.data.Summary zulrah = new com.bestgearsetup.data.Summary();
			zulrah.setName("Zulrah");
			zulrah.setId(2);
			panel.selectMonster(zulrah, false);
			assertNull(panel.pickedStyle);
			panel.pickedStyle = com.bestgearsetup.calc.Style.Type.STAB;
			panel.findButton.doClick();
			assertNull(panel.pickedStyle);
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
