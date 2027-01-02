package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.Options;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.account.OwnedItems;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.Phase;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.GameDataLoader;
import com.bestgearsetup.data.Summary;
import com.bestgearsetup.data.Slot;
import java.awt.Component;
import java.awt.Image;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.ImageIcon;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.Test;

public class MonsterSearchTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	private final List<Summary> searched = new ArrayList<>();
	private final Map<String, Object> saved = new HashMap<>();
	private boolean shopAccess;

	private final BestGearSetupPlugin plugin = new BestGearSetupPlugin()
	{
		@Override public boolean hasShopAccess() { return shopAccess; }
		@Override public void clearGearSearch() {}
		@Override public void searchExtension(String target) {}
		@Override public void extensionSelected(boolean on) {}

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
		public void findBestSetup(Summary summary)
		{
			searched.add(summary);
		}

		@Override
		public void setConfig(String key, Object value)
		{
			saved.put(key, value);
		}
	};

	private static Summary summary(String name, int level, boolean boss)
	{
		Summary m = new Summary();
		m.setName(name);
		m.setCombatLevel(level);
		m.setBoss(boss);
		return m;
	}

	private static void click(java.awt.Component row)
	{
		row.dispatchEvent(new MouseEvent(row, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
	}

	@Test
	public void wholeRaidSearchEnablesOnlyItsScalingSettings() throws Exception
	{
		Summary goblin = summary("goblin", 2, false);
		Game data = new Game(List.of(goblin), Map.of(), List.of(), List.of(), Map.of(), Map.of());
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null);
			panel.onDataLoaded(data);
			panel.host("Fights", new JPanel(), new JPanel(), List.of("Tombs of Amascut",
				"Chambers of Xeric", "Theatre of Blood", "The Fractured Archive"), Map.of());
			for (String raid : List.of("toa", "cox", "tob", "tfa"))
			{
				panel.searchField.setText(raid);
				click(panel.suggestions.getComponent(0));
				assertTrue(raid, Sidebar.named(panel, "raidPartySize").isEnabled());
				assertEquals(raid.equals("toa"), Sidebar.named(panel, "toaRaidLevel").isEnabled());
				assertEquals(raid.equals("toa"), Sidebar.named(panel, "toaPathLevel").isEnabled());
				assertEquals(raid.equals("cox"), Sidebar.named(panel, "coxChallengeMode").isEnabled());
				assertFalse(Sidebar.named(panel, "autoRaid").isEnabled());
			}
			panel.selectMonster(goblin, false);
			assertFalse(Sidebar.named(panel, "raidPartySize").isEnabled());
		});
	}

	/** A raid matches from the start of its words, and loses first place (and Enter) to a monster matching more closely. */
	@Test
	public void raidsMatchAtWordStartsAndLoseEnterToACloserMonster() throws Exception
	{
		Summary moon = summary("blood moon", 255, true);
		Summary sire = summary("abyssal sire", 350, true);
		Game data = new Game(List.of(moon, sire), Map.of(), List.of(), List.of(), Map.of(), Map.of());
		List<String> raids = List.of("Tombs of Amascut", "Chambers of Xeric", "Theatre of Blood");
		List<String> opened = new ArrayList<>();
		BestGearSetupPlugin host = new BestGearSetupPlugin()
		{
			@Override public void clearGearSearch() {}
			@Override public void searchExtension(String target) { opened.add(target); }
			@Override public void extensionSelected(boolean on) {}
			@Override public net.runelite.client.config.ConfigDescriptor getConfigDescriptor() { return com.bestgearsetup.ConfigItemsForTests.descriptor(); }
			@Override public OwnedItems getOwnedItems() { return com.bestgearsetup.ConfigItemsForTests.emptyOwnedItems(); }
			@Override public Map<Slot, Lock> getLocks() { return Collections.emptyMap(); }
			@Override public Set<Integer> getExcluded() { return Collections.emptySet(); }
			@Override public void findBestSetup(Summary summary) { searched.add(summary); }
			@Override public void setConfig(String key, Object value) {}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(host, new Options() {}, null, null, null);
			panel.onDataLoaded(data);
			panel.host("Fights", new JPanel(), new JPanel(), raids, Map.of());
			for (String typed : List.of("theatre", "tob", "tombs", "chambers", "cox", "theatre of b", "of blood", "Blood Th"))
			{
				panel.searchField.setText(typed);
				assertTrue(typed, panel.matches(10).get(0) instanceof String);
			}
			panel.searchField.setText("lood");
			assertFalse("not from inside a word", panel.matches(10).contains("Theatre of Blood"));
			for (String typed : List.of("-", "!!!"))
			{
				panel.searchField.setText(typed);
				assertTrue("punctuation alone finds no raid: " + typed, panel.matches(10).stream().noneMatch(m -> m instanceof String));
			}
			panel.searchField.setText("a");
			List<Object> matches = panel.matches(10);
			assertFalse(matches.get(0) instanceof String);
			assertEquals("Tombs of Amascut", matches.get(matches.size() - 1));
			assertFalse(matches.contains("Chambers of Xeric"));
			panel.searchField.setText("blood");
			assertEquals(2, panel.suggestions.getComponentCount());
			text(panel.searchField).postActionEvent();
			assertEquals(List.of(moon), searched);
			assertTrue(opened.isEmpty());
		});
	}

	@Test
	public void bloodOpensBloodMoonFromTheFullCatalog() throws Exception
	{
		Game data = new GameDataLoader(RuneLiteAPI.GSON).loadGameData();
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null);
			panel.onDataLoaded(data);
			panel.searchField.setText("blood");
			assertEquals("Blood Moon", panel.matches(10).get(0).toString());
			text(panel.searchField).postActionEvent();
			assertEquals("Blood Moon", searched.get(0).getDisplayName());
			panel.searchField.setText("blood blamish snail");
			text(panel.searchField).postActionEvent();
			assertEquals("Blood Blamish Snail", panel.searchField.getText());
		});
	}

	@Test
	public void gearSourceCheckboxesFitInConsecutiveCompactRows() throws Exception
	{
		shopAccess = true;
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null);
			panel.modeBox.setSelectedItem(SearchMode.UNLIMITED);
			for (int width : new int[]{225, 242})
			{
				panel.setSize(width, 320);
				layout(panel);
				layout(panel);
				int next = panel.modeBox.getY() + panel.modeBox.getHeight();
				for (JCheckBox box : List.of(panel.noGeBox, panel.tradeableBox, panel.bankHighlights))
				{
					assertTrue(box.isVisible());
					assertEquals(panel.modeBox.getParent(), box.getParent());
					assertEquals(panel.modeBox.getX(), box.getX());
					assertEquals(next, box.getY());
					assertEquals(0, box.getMargin().top + box.getMargin().bottom);
					assertTrue(box.getWidth() >= box.getPreferredSize().width);
					assertTrue(box.getHeight() >= box.getPreferredSize().height);
					next += box.getHeight();
				}
			}
		});
	}

	@Test
	public void tabFollowsVisibleMonsterAndGearSourceControlsInBothDirections() throws Exception
	{
		// Swing's layout comparator needs a parent Window, even when never shown.
		org.junit.Assume.assumeFalse(java.awt.GraphicsEnvironment.isHeadless());
		Summary first = summary("abyssal sire (phase 1)", 350, true);
		Summary second = summary("abyssal sire (phase 2)", 350, true);
		Game data = new Game(List.of(first, second), Map.of(), List.of(), List.of(), Map.of(), Map.of());
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null)
			{
				@Override public boolean isShowing() { return true; }
			};
			panel.onDataLoaded(data);
			panel.selectMonster(first, false);
			var window = new javax.swing.JWindow();
			try
			{
				window.add(panel);
				window.pack();
				panel.setSize(242, 800);
				panel.setFocusCycleRoot(true);
				var search = text(panel.searchField);
				var assumptions = Sidebar.named(panel, "fightEditorButton");
				panel.modeBox.setSelectedItem(SearchMode.UNLIMITED);
				assertTabOrder(panel, search, panel.versionBox, panel.phaseBox, panel.modeBox, panel.tradeableBox, panel.bankHighlights, assumptions);

				shopAccess = true;
				panel.updateNoGe();
				assertTabOrder(panel, panel.modeBox, panel.noGeBox, panel.tradeableBox, panel.bankHighlights, assumptions);
				panel.noGeBox.doClick();
				assertTabOrder(panel, panel.modeBox, panel.noGeBox, panel.bankHighlights, assumptions);
				panel.noGeBox.doClick();

				panel.modeBox.setSelectedItem(SearchMode.BUDGET);
				panel.useGpButton.setEnabled(true);
				assertTabOrder(panel, panel.modeBox, panel.noGeBox, panel.bankHighlights, panel.budgetField, panel.useGpButton, assumptions);
				panel.useGpButton.setEnabled(false);
				assertTabOrder(panel, panel.budgetField, assumptions);

				panel.clearSearch();
				for (SearchMode mode : List.of(SearchMode.OWNED_ONLY, SearchMode.INVENTORY_ONLY))
				{
					panel.modeBox.setSelectedItem(mode);
					assertTabOrder(panel, search, panel.modeBox, panel.bankHighlights, assumptions);
				}
			}
			finally
			{
				window.dispose();
			}
		});
	}

	private static void assertTabOrder(Sidebar panel, Component... controls)
	{
		layout(panel);
		var traversal = new javax.swing.LayoutFocusTraversalPolicy();
		for (int i = 1; i < controls.length; i++)
		{
			Component from = controls[i - 1];
			Component to = controls[i];
			assertEquals("Tab", to, traversal.getComponentAfter(panel, from));
			assertEquals("Shift+Tab", from, traversal.getComponentBefore(panel, to));
		}
	}

	private static javax.swing.JTextField text(java.awt.Container in)
	{
		for (java.awt.Component c : in.getComponents())
		{
			javax.swing.JTextField found = c instanceof javax.swing.JTextField ? (javax.swing.JTextField) c
				: c instanceof java.awt.Container ? text((java.awt.Container) c) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	@Test
	public void bankHighlightsSyncWithSettingsAndKeepTheSelectedSetup() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			String key = Options.BANK_GEAR;
			saved.put(key, false);
			Sidebar panel = new Sidebar(plugin, new Options()
			{
				@Override public boolean highlightBankGear() { return (boolean) saved.get(key); }
			}, null, null, null);
			Summary target = summary("abyssal sire", 350, true);
			panel.onDataLoaded(new Game(List.of(target), Map.of(), List.of(), List.of(), Map.of(), Map.of()));
			panel.selectMonster(target, false);
			JLabel result = new JLabel("Current setup");
			panel.resultsPanel.add(result);
			JCheckBox setting = (JCheckBox) Sidebar.named(panel, key);
			assertFalse(panel.bankHighlights.isSelected());
			assertTrue(panel.bankHighlights.isFocusable());
			panel.bankHighlights.doClick();
			assertEquals(Map.of(key, true), saved);
			panel.syncFromConfig();
			assertTrue(setting.isSelected());
			setting.doClick();
			panel.syncFromConfig();
			assertFalse(panel.bankHighlights.isSelected());
			assertEquals(Map.of(key, false), saved);
			assertEquals(target, panel.selected);
			assertEquals(panel.resultsPanel, result.getParent());
			assertTrue(searched.isEmpty());
		});
	}

	@Test
	public void clearingSearchResetsTargetResultsAndAllowsANewSearch() throws Exception
	{
		Summary target = summary("abyssal sire", 350, true);
		Game data = new Game(Collections.singletonList(target), Collections.emptyMap(),
			Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null);
			assertFalse("nothing to start on until the data is loaded", panel.startCard.isVisible());
			panel.onDataLoaded(data);
			assertTrue("the start card stands in for results", panel.startCard.isVisible());
			assertFalse(Sidebar.named(panel, "target").isVisible());
			panel.selectMonster(target, false);
			assertFalse("a target takes the start card's place", panel.startCard.isVisible());
			assertTrue(Sidebar.named(panel, "target").isVisible());
			panel.onDataLoaded(data);
			assertTrue("a data reload keeps the target", Sidebar.named(panel, "target").isVisible());
			assertFalse(panel.startCard.isVisible());
			JPanel results = panel.resultsPanel;
			results.add(new javax.swing.JLabel("Previous setup"));
			panel.clearSearch();
			assertEquals("", ((IconTextField) panel.searchField).getText());
			assertEquals(0, results.getComponentCount());
			assertEquals(0, ((JPanel) panel.suggestions).getComponentCount());
			assertEquals(null, panel.selected);
			assertFalse(((javax.swing.JButton) panel.findButton).isEnabled());
			assertFalse(((javax.swing.JButton) panel.wikiButton).isEnabled());
			assertTrue("clearing brings the start card back", panel.startCard.isVisible());
			assertFalse(Sidebar.named(panel, "target").isVisible());
			panel.selectMonster(target, true);
			assertTrue(((javax.swing.JButton) panel.findButton).isEnabled());
			assertEquals(Collections.singletonList(target), searched);
		});
	}

	/** The matches open over what is below the search: nothing under it moves. */
	@Test
	public void theSuggestionsCoverThePanelInsteadOfPushingItDown() throws Exception
	{
		Game data = new Game(Arrays.asList(summary("goblin", 2, false), summary("goblin guard", 42, false)), Collections.emptyMap(),
			Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null);
			panel.onDataLoaded(data);
			panel.setSize(242, 800);
			layout(panel);
			int before = SwingUtilities.convertPoint(panel.statusLabel, 0, 0, panel).y;
			panel.searchField.setText("gob");
			layout(panel);
			assertEquals(2, panel.suggestions.getComponentCount());
			assertTrue(panel.suggestions.getHeight() > 0);
			assertEquals(before, SwingUtilities.convertPoint(panel.statusLabel, 0, 0, panel).y);
			int under = SwingUtilities.convertPoint(panel.searchField, 0, panel.searchField.getHeight(), panel).y;
			assertEquals(under, SwingUtilities.convertPoint(panel.suggestions, 0, 0, panel).y);
			panel.searchField.setText("zzz");
			layout(panel);
			assertEquals("nor does the no-matches hint", before, SwingUtilities.convertPoint(panel.statusLabel, 0, 0, panel).y);
			// Esc closes whichever is open, and is left to the game once nothing is.
			javax.swing.Action escape = panel.getActionMap().get("endTour");
			assertTrue(escape.isEnabled());
			escape.actionPerformed(null);
			assertFalse(PanelInternals.named(panel, "noMatches").isVisible());
			panel.searchField.setText("gob");
			escape.actionPerformed(null);
			assertEquals(0, panel.suggestions.getComponentCount());
			assertFalse(escape.isEnabled());
			// A press on a match or in the search box keeps them open; one anywhere else in the panel closes them,
			// as does the keyboard leaving the search box.
			@SuppressWarnings("unchecked")
			javax.swing.JLayer<javax.swing.JPanel> layer = (javax.swing.JLayer<javax.swing.JPanel>) java.util.Arrays
				.stream(panel.getComponents()).filter(c -> c instanceof javax.swing.JLayer).findFirst().get();
			assertEquals(java.awt.AWTEvent.MOUSE_EVENT_MASK | java.awt.AWTEvent.FOCUS_EVENT_MASK, layer.getLayerEventMask());
			panel.searchField.setText("gob");
			layer.getUI().eventDispatched(press(panel.suggestions.getComponent(0)), layer);
			layer.getUI().eventDispatched(press(panel.searchField), layer);
			assertEquals(2, panel.suggestions.getComponentCount());
			layer.getUI().eventDispatched(press(panel.statusLabel), layer);
			assertEquals(0, panel.suggestions.getComponentCount());
			panel.searchField.setText("gob");
			layer.getUI().eventDispatched(new java.awt.event.FocusEvent(panel.searchField, java.awt.event.FocusEvent.FOCUS_LOST), layer);
			assertEquals(0, panel.suggestions.getComponentCount());
			panel.searchField.setText("zzz");
			layer.getUI().eventDispatched(press(PanelInternals.named(panel, "noMatches")), layer);
			assertTrue(PanelInternals.named(panel, "noMatches").isVisible());
			layer.getUI().eventDispatched(press(panel.statusLabel), layer);
			assertFalse(PanelInternals.named(panel, "noMatches").isVisible());
		});
	}

	private static java.awt.event.MouseEvent press(java.awt.Component on)
	{
		return new java.awt.event.MouseEvent(on, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false);
	}

	/** A match and a Version entry start with the monster's picture, which arrives once it is drawn. */
	@Test
	public void matchesAndVersionsShowTheMonstersPicture() throws Exception
	{
		Summary phase1 = summary("abyssal sire (phase 1)", 350, true);
		Summary phase2 = summary("abyssal sire (phase 2)", 350, true);
		Summary goblin = summary("goblin", 2, false);
		Game data = new Game(Arrays.asList(phase1, phase2, goblin), Collections.emptyMap(),
			Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		Image picture = new BufferedImage(MonsterIcons.WIDTH, MonsterIcons.HEIGHT, BufferedImage.TYPE_INT_ARGB);
		Map<Summary, Image> drawn = new HashMap<>();
		Map<Summary, Runnable> waiting = new HashMap<>();
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options() {}, null, null, null);
			panel.setIcons((monster, onReady) ->
			{
				if (!drawn.containsKey(monster) && onReady != null)
				{
					waiting.put(monster, onReady);
				}
				return drawn.get(monster);
			});
			panel.onDataLoaded(data);
			panel.searchField.setText("gob");
			JLabel shown = (JLabel) ((JPanel) panel.suggestions.getComponent(0)).getComponent(0);
			assertEquals("picture", shown.getName());
			assertEquals("room is kept for it", MonsterIcons.WIDTH, shown.getIcon().getIconWidth());
			drawn.put(goblin, picture);
			waiting.get(goblin).run();
			assertEquals(picture, ((ImageIcon) shown.getIcon()).getImage());

			drawn.put(phase1, picture);
			panel.selectMonster(phase1, false);
			JLabel entry = (JLabel) panel.versionBox.getRenderer()
				.getListCellRendererComponent(new JList<>(), phase1, 0, false, false);
			assertEquals(picture, ((ImageIcon) entry.getIcon()).getImage());
			entry = (JLabel) panel.versionBox.getRenderer()
				.getListCellRendererComponent(new JList<>(), phase2, 1, false, false);
			assertEquals("an undrawn entry lines up with the others", MonsterIcons.WIDTH, entry.getIcon().getIconWidth());
			entry = (JLabel) panel.versionBox.getRenderer()
				.getListCellRendererComponent(new JList<>(), phase2, -1, false, false);
			assertEquals("the picked one keeps no empty room", null, entry.getIcon());

			// An extension's search item shows the monster it names, and an extension is handed a picture it asks for.
			panel.host("Fights", new JPanel(), new JPanel(), Collections.singletonList("Sire raid"),
				Collections.singletonMap("Sire raid", "Abyssal Sire (phase 1)"));
			panel.searchField.setText("sire raid");
			shown = (JLabel) ((JPanel) panel.suggestions.getComponent(0)).getComponent(0);
			assertEquals(picture, ((ImageIcon) shown.getIcon()).getImage());
			List<Image> handed = new ArrayList<>();
			panel.picture("Abyssal Sire (phase 2)", handed::add);
			assertTrue(handed.isEmpty());
			drawn.put(phase2, picture);
			waiting.get(phase2).run();
			assertEquals(Collections.singletonList(picture), handed);
			panel.picture("abyssal sire (phase 2)", handed::add);
			assertEquals(2, handed.size());
		});
	}

	/** Lays a panel out as a window would, there being none to validate it. */
	private static void layout(java.awt.Container root)
	{
		each(root, java.awt.Container::invalidate);
		each(root, java.awt.Container::doLayout);
	}

	private static void each(java.awt.Container root, java.util.function.Consumer<java.awt.Container> action)
	{
		action.accept(root);
		for (java.awt.Component child : root.getComponents())
		{
			if (child instanceof java.awt.Container)
			{
				each((java.awt.Container) child, action);
			}
		}
	}

	@Test
	public void phasesCollapseIntoOneSuggestionWithAVersionPicker() throws Exception
	{
		Summary phase1 = summary("abyssal sire (phase 1)", 350, true);
		Summary phase2 = summary("abyssal sire (phase 2)", 350, true);
		Summary goblin = summary("goblin", 2, false);
		Summary wizard = summary("dark wizard", 7, false);
		Game data = new Game(Arrays.asList(phase1, phase2, goblin, wizard), Collections.emptyMap(),
			Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options()
			{
				@Override
				public boolean bossesOnly()
				{
					return Boolean.TRUE.equals(saved.get(Options.BOSSES_KEY));
				}
			}, null, null, null);
			panel.onDataLoaded(data);
			IconTextField search = panel.searchField;
			JPanel suggestions = panel.suggestions;
			JPanel versionRow = panel.versionRow;
			JComboBox<Object> versions = panel.versionBox;
			JCheckBox bosses = (JCheckBox) Sidebar.named(panel, Options.BOSSES_KEY);
			assertFalse("All monsters is the default", panel.filterBadge.isVisible());

			search.setText("abyssal sire");
			assertEquals(1, suggestions.getComponentCount());
			click(suggestions.getComponent(0));
			assertEquals(Collections.singletonList(phase1), searched);
			assertEquals("Abyssal Sire", search.getText());
			assertTrue(versionRow.isVisible());
			assertEquals(2, versions.getItemCount());
			assertEquals(phase1, versions.getSelectedItem());
			assertTrue(versions.isFocusable());

			versions.setSelectedItem(phase2);
			assertEquals(Arrays.asList(phase1, phase2), searched);
			assertEquals("Abyssal Sire", search.getText());

			// Single-version monsters have nothing to pick.
			// Stand in for a native popup so the overlap check also runs headless.
			versions.setUI(new javax.swing.plaf.basic.BasicComboBoxUI()
			{
				private boolean open;
				@Override public void setPopupVisible(JComboBox<?> box, boolean visible) { open = visible; }
				@Override public boolean isPopupVisible(JComboBox<?> box) { return open; }
			});
			versions.showPopup();
			assertTrue(versions.isPopupVisible());
			versions.setSelectedItem(phase1);
			assertTrue("Moving through versions must leave the popup open", versions.isPopupVisible());
			search.setText("goblin");
			assertFalse(versions.isPopupVisible());
			click(suggestions.getComponent(0));
			assertFalse(versionRow.isVisible());
			assertEquals("Goblin", search.getText());

			search.setText("r");
			assertEquals(2, suggestions.getComponentCount());
			bosses.doClick();
			panel.refreshSearchFilter();
			assertTrue(panel.filterBadge.isVisible());
			assertEquals(true, saved.get(Options.BOSSES_KEY));
			assertEquals("Only the boss matches", 1, suggestions.getComponentCount());
			panel.filterBadge.doClick();
			assertFalse(panel.filterBadge.isVisible());
			assertEquals(false, saved.get(Options.BOSSES_KEY));
			assertEquals(2, suggestions.getComponentCount());
		});
	}

	@Test
	public void rightClickedVariantShowsItsSiblings() throws Exception
	{
		Summary phase1 = summary("abyssal sire (phase 1)", 350, true);
		Summary phase2 = summary("abyssal sire (phase 2)", 350, true);
		Game data = new Game(Arrays.asList(phase1, phase2), Collections.emptyMap(),
			Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, new Options()
			{
				@Override
				public boolean bossesOnly()
				{
					return true;
				}
			}, null, null, null);
			panel.onDataLoaded(data);
			assertTrue(panel.filterBadge.isVisible());
			IconTextField search = panel.searchField;
			search.setText("previous target");
			panel.selectMonster(phase2, false);
			JComboBox<Object> versions = panel.versionBox;
			assertTrue(((JPanel) panel.versionRow).isVisible());
			assertEquals(phase2, versions.getSelectedItem());
			assertEquals("Abyssal Sire", search.getText());
			assertEquals(0, ((JPanel) panel.suggestions).getComponentCount());
			assertTrue("Selecting without running must not search", searched.isEmpty());

			search.setText("another target");
			panel.selectMonster(phase1, true);
			assertEquals("Abyssal Sire", search.getText());
			assertEquals(phase1, versions.getSelectedItem());
			assertEquals(Collections.singletonList(phase1), searched);
		});
	}

	@Test
	public void bossPhasesFollowTheSelectedVersion() throws Exception
	{
		Summary yama = summary("yama (normal)", 1238, true);
		Summary enraged = summary("yama (phase 3)", 1238, true);
		Summary wolf = summary("wolf", 25, false);
		yama.setAttributes(Collections.singletonList("demon"));
		Game data = new Game(Arrays.asList(yama, enraged, wolf), Collections.emptyMap(),
			Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap());
		Options config = new Options()
		{
			@Override
			public Phase encounterPhase()
			{
				return Phase.YAMA_MELEE_TANK;
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			Sidebar panel = new Sidebar(plugin, config, null, null, null);
			panel.onDataLoaded(data);
			JPanel phaseRow = panel.phaseRow;
			JComboBox<Phase> phases = panel.phaseBox;
			assertFalse(phaseRow.isVisible());

			panel.selectMonster(yama, false);
			assertTrue(phaseRow.isVisible());
			assertEquals(2, phases.getItemCount());
			assertEquals(Phase.YAMA_MELEE_TANK, phases.getSelectedItem());

			// Yama's enraged phase ignores the tank's style, so there is nothing to pick.
			JComboBox<Object> versions = panel.versionBox;
			versions.setSelectedItem(enraged);
			assertFalse(phaseRow.isVisible());

			panel.selectMonster(wolf, false);
			assertFalse(phaseRow.isVisible());
			assertEquals(Phase.STANDARD, phases.getSelectedItem());
			assertFalse("Showing another target keeps the saved phase", saved.containsKey(Options.PHASE_KEY));

			panel.selectMonster(yama, false);
			phases.setSelectedItem(Phase.STANDARD);
			assertEquals(Phase.STANDARD, saved.get(Options.PHASE_KEY));
		});
	}
}
