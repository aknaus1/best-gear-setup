package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.LayerUI;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.game.*;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.LinkBrowser;
import okhttp3.HttpUrl;

public class Sidebar extends PluginPanel
{
	/** The shown results' view, whose trip supplies follow supply-only settings. */
	ResultView resultView;
	/** The style tab picked for the current target, kept across recalculations; null opens on the best style. */
	Style.Type pickedStyle;
	private static final int MAX_SUGGESTIONS = 10;
	/** CSS width for wrapped labels; the RuneScape font renders wider than Swing's CSS px estimate. */
	private static final int HTML_WIDTH = 160;
	private static final String WIKI_URL = "https://oldschool.runescape.wiki/";
	private static final Color ERROR_COLOR = new Color(0xFF6B6B);
	/**
	 * The Getting started guide's steps: title, HTML text, the name of the control to outline (or bankButton for the
	 * bank's button) and the action that moves it on by itself: target, bank, or opening a view (fight, gear, settings,
	 * results).
	 */
	private static final JsonArray GUIDE = Names.load("/com/bestgearsetup/guide.json").getAsJsonArray("steps");

	private final BestGearSetupPlugin plugin;
	private final Options config;
	private final ItemManager itemManager;

	final IconTextField searchField = new IconTextField();
	final JToggleButton bossesButton = new JToggleButton("Bosses");
	final JToggleButton allButton = new JToggleButton("All monsters");
	final JPanel suggestions = new JPanel();
	final JComboBox<Summary> versionBox = new JComboBox<>();
	final JPanel versionRow = new JPanel(new BorderLayout(0, 2));
	final JComboBox<EncounterPhase> phaseBox = new JComboBox<>();
	final JPanel phaseRow = new JPanel(new BorderLayout(0, 2));
	private final JLabel monsterLabel = new JLabel();
	final JButton wikiButton = new JButton("Wiki");
	final JComboBox<SearchMode> modeBox = new JComboBox<>(SearchMode.values());
	final JTextField budgetField = new JTextField();
	final JCheckBox noGeBox = new JCheckBox("No GE (shop items only)");
	final JButton useGpButton = new JButton("Use my GP");
	final JPanel budgetRow = new JPanel(new BorderLayout(4, 0));
	private final CardLayout views = new CardLayout();
	private final EditorButton fightButton = new EditorButton("Assumptions", "Fight conditions, trip, raids and preparation");
	private final EditorButton gearButton = new EditorButton("Rules", "Locks, exclusions, prayers, spells, owned items");
	private final EditorButton settingsButton = new EditorButton("Settings", "Search, styles, equipment, boosts and highlights");
	private final JLabel assumptionsLabel = new JLabel();
	private final JButton filterBadge = new JButton("Bosses");
	private JButton editorOrigin;
	private final Map<String, JButton> editorBackButtons = new HashMap<>();
	/** The state each editor card's changes were in when last seen, by card. */
	private final Map<String, String> seen = new HashMap<>();
	private final JLabel budgetError = new JLabel();
	private final JLabel noMatches = new JLabel();
	final JButton findButton = new JButton("Search again");
	private final JButton clearSearchButton = new JButton("Clear search");
	final JLabel statusLabel = new JLabel();
	private final JProgressBar progressBar = new JProgressBar(0, 100);
	/** Holds the bar with its top gap; hidden whenever no search is running. */
	private final JPanel progressRow = left(progressBar);
	private final JLabel ownedLabel = new JLabel();
	/** The views (results and the editors), under the guide so a step can open any of them. */
	private final JPanel cards = new JPanel(views);
	/** The Getting started guide: a card above the views, painted like a result box with the theme's card edge. */
	private final JPanel guide = new JPanel(new BorderLayout(0, 4))
	{
		@Override
		protected void paintComponent(Graphics g)
		{
			Controls.paintFrame(g, getWidth(), getHeight(), Theme.color("boxFill"), Theme.color("cardEdge"));
		}
	};
	final JPanel guideRow = left(guide);
	private final JLabel guideTitle = new JLabel();
	private final JLabel guideText = new JLabel();
	private final JLabel guideCount = new JLabel();
	final JButton guideBack = new JButton("Back");
	final JButton guideNext = new JButton();
	private int guidePage;
	/** The current step's control name while the guide shows; read on the client thread for the bank button. */
	private volatile String guideTarget;
	private Component guideComponent;
	final JPanel resultsPanel = new JPanel();
	private final ConstraintsPanel constraints;
	private final FightOptionsPanel fightOptions;
	private final SettingsPanel settingsPanel;
	private final SpriteCache sprites;
	private final SkillIconManager skillIcons;

	private GameData data;
	Summary selected;
	/** The searched group of {@link #selected}; its variants fill the version list. */
	private MonsterGroup selectedGroup;
	private boolean syncing;
	/** Whether the status line shows an error, so a theme change keeps it red. */
	private boolean statusError;

	public Sidebar(BestGearSetupPlugin plugin, Options config, ItemManager itemManager,
		SpriteManager spriteManager, SkillIconManager skillIconManager)
	{
		super(false);
		this.plugin = plugin;
		this.config = config;
		ConfigDescriptor descriptor = plugin.getConfigDescriptor();
		this.fightOptions = new FightOptionsPanel(plugin, config, descriptor.getItems());
		this.settingsPanel = new SettingsPanel(plugin, config, descriptor);
		this.itemManager = itemManager;
		this.sprites = new SpriteCache(spriteManager);
		this.skillIcons = skillIconManager;
		this.constraints = new ConstraintsPanel(plugin, itemManager, spriteManager == null ? null : sprites);
		for (SidebarSection.Accordion editor : editors())
		{
			editor.seen = seen;
			editor.onChange = this::markEditors;
			editor.onSeen = () ->
			{
				plugin.setConfig(Options.SEEN_KEY, seen.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue())
					.collect(Collectors.joining(",")));
				markEditors();
			};
		}

		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(8, 8, 8, 8));
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		JPanel content = new JPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(ColorScheme.DARK_GRAY_COLOR);

		JLabel title = new JLabel("Best Gear Setup");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);
		JPanel titleRow = new JPanel(new BorderLayout());
		titleRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		titleRow.add(title, BorderLayout.CENTER);
		Controls.badge(filterBadge);
		filterBadge.setToolTipText("Bosses only; click to search all monsters");
		filterBadge.addActionListener(e -> allButton.doClick());
		JButton help = new JButton("?");
		help.setName("guideButton");
		Controls.ghost(help);
		help.setToolTipText("Getting started guide");
		help.addActionListener(e -> showGuide(!guideRow.isVisible()));
		JPanel badges = new JPanel(new BorderLayout(4, 0));
		badges.setOpaque(false);
		badges.add(filterBadge, BorderLayout.CENTER);
		badges.add(help, BorderLayout.EAST);
		titleRow.add(badges, BorderLayout.EAST);
		content.add(left(titleRow));
		content.add(spacer(6));

		guide.setName("guide");
		guide.setOpaque(false);
		guide.setBorder(new EmptyBorder(4, 7, 5, 7));
		guideTitle.setFont(FontManager.getRunescapeBoldFont());
		guideTitle.setForeground(Color.WHITE);
		JButton close = new JButton("Close");
		close.setName("guideClose");
		Controls.ghost(close);
		close.addActionListener(e -> showGuide(false));
		JPanel guideHead = new JPanel(new BorderLayout());
		guideHead.setOpaque(false);
		guideHead.add(guideTitle, BorderLayout.CENTER);
		guideHead.add(close, BorderLayout.EAST);
		guide.add(guideHead, BorderLayout.NORTH);
		setSmall(guideText, Color.WHITE);
		guide.add(guideText, BorderLayout.CENTER);
		guideBack.addActionListener(e -> showGuidePage(guidePage - 1));
		guideNext.addActionListener(e ->
		{
			if (guidePage + 1 < GUIDE.size()) { showGuidePage(guidePage + 1); }
			else { showGuide(false); }
		});
		JPanel guideNav = new JPanel(new BorderLayout(4, 0));
		guideNav.setOpaque(false);
		for (JButton button : new JButton[]{guideBack, guideNext})
		{
			Controls.secondary(button);
			button.setFocusable(false);
		}
		guideNav.add(guideBack, BorderLayout.WEST);
		setSmall(guideCount, ColorScheme.LIGHT_GRAY_COLOR);
		guideCount.setHorizontalAlignment(SwingConstants.CENTER);
		guideNav.add(guideCount, BorderLayout.CENTER);
		guideNav.add(guideNext, BorderLayout.EAST);
		guide.add(guideNav, BorderLayout.SOUTH);
		guideRow.setBorder(new EmptyBorder(0, 0, 6, 0));
		guideRow.setVisible(false);
		showGuidePage(0);
		sizeGuide();
		guideText.setVerticalAlignment(SwingConstants.TOP);
		add(guideRow, BorderLayout.NORTH);
		cards.setBackground(ColorScheme.DARK_GRAY_COLOR);
		// The layer paints the outline over the views, so it stays on top while an outlined button animates.
		add(new JLayer<>(cards, new LayerUI<JPanel>()
		{
			@Override
			public void paint(Graphics g, JComponent c)
			{
				super.paint(g, c);
				// Results are rebuilt by every search, so find the control again once it's gone.
				if (guideTarget != null && (guideComponent == null || !guideComponent.isShowing()))
				{
					guideComponent = named(cards, guideTarget);
				}
				if (guideComponent instanceof JComponent && guideComponent.isShowing())
				{
					Rectangle r = SwingUtilities.convertRectangle(guideComponent, ((JComponent) guideComponent).getVisibleRect(), c);
					if (!r.isEmpty())
					{
						Graphics2D g2 = (Graphics2D) g.create();
						g2.setColor(Theme.color("accent"));
						g2.setStroke(new BasicStroke(2));
						g2.drawRect(r.x + 1, r.y + 1, r.width - 2, r.height - 2);
						g2.dispose();
					}
				}
			}
		}), BorderLayout.CENTER);

		ButtonGroup filterGroup = new ButtonGroup();
		for (JToggleButton button : new JToggleButton[]{bossesButton, allButton})
		{
			button.addActionListener(e ->
			{
				if (!syncing)
				{
					plugin.setConfig(Options.BOSSES_ONLY_KEY, bossesButton.isSelected());
				}
				updateSuggestions();
			});
			filterGroup.add(button);
		}
		// The search filter is a persistent plugin preference; these buttons are never shown and only hold its state.

		Controls.search(searchField, PANEL_WIDTH - 16, "Search monsters...", this::updateSuggestions);
		searchField.setName("search");
		searchField.setEnabled(false);
		searchField.addActionListener(e ->
		{
			if (data != null)
			{
				List<MonsterGroup> matches = data.searchMonsterGroups(searchField.getText(), 1, bossesButton.isSelected());
				if (!matches.isEmpty())
				{
					select(matches.get(0), matches.get(0).getPrimary(), true);
				}
			}
		});
		content.add(left(searchField));

		suggestions.setLayout(new BoxLayout(suggestions, BoxLayout.Y_AXIS));
		suggestions.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		content.add(left(suggestions));
		noMatches.setName("noMatches");
		setSmall(noMatches, ERROR_COLOR);
		noMatches.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		noMatches.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				// The hint offers All monsters when only the Bosses filter hides the matches.
				if (bossesButton.isSelected() && data != null
					&& !data.searchMonsterGroups(searchField.getText(), 1, false).isEmpty())
				{
					allButton.doClick();
				}
			}
		});
		noMatches.setVisible(false);
		content.add(left(noMatches));
		content.add(spacer(6));

		versionRow.setName("version");
		content.add(choiceRow(versionRow, versionBox, "Version", "Boss phase or monster variant to search against"));
		versionBox.setRenderer(new DefaultListCellRenderer()
		{
			@Override
			public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index,
				boolean isSelected, boolean cellHasFocus)
			{
				super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
				if (value instanceof Summary && selectedGroup != null)
				{
					Summary variant = (Summary) value;
					setText(selectedGroup.versionLabel(variant) + " (lvl " + variant.getCombatLevel() + ")");
				}
				return this;
			}
		});
		versionBox.addActionListener(e ->
		{
			Summary variant = (Summary) versionBox.getSelectedItem();
			if (!syncing && variant != null && !variant.equals(selected))
			{
				select(selectedGroup, variant, true);
			}
		});

		phaseRow.setBorder(new EmptyBorder(3, 0, 0, 0));
		content.add(choiceRow(phaseRow, phaseBox, "Boss phase", "Temporary state of the named boss"));
		phaseBox.addActionListener(e ->
		{
			if (!syncing && phaseBox.getSelectedItem() != null)
			{
				plugin.setConfig(Options.PHASE_KEY, phaseBox.getSelectedItem());
			}
		});
		content.add(spacer(6));

		monsterLabel.setForeground(Color.WHITE);
		monsterLabel.setFont(FontManager.getRunescapeSmallFont());
		JPanel targetRow = new JPanel(new BorderLayout(2, 0));
		targetRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		targetRow.add(monsterLabel, BorderLayout.CENTER);
		wikiButton.setEnabled(false);
		wikiButton.setFocusable(false);
		wikiButton.setToolTipText("Select a monster to open its Wiki page");
		wikiButton.addActionListener(e ->
		{
			if (selected != null)
			{
				LinkBrowser.browse(HttpUrl.get(WIKI_URL).newBuilder()
					.addPathSegments("w/Special:Lookup")
					.addQueryParameter("type", "npc")
					.addQueryParameter("id", String.valueOf(selected.getId()))
					.addQueryParameter("name", selectedGroup == null ? selected.getDisplayName() : selectedGroup.getDisplayName())
					.addQueryParameter("utm_source", "runelite")
					.build().toString());
			}
		});
		Controls.wiki(wikiButton);
		Controls.label(wikiButton, "wikiLabel");
		targetRow.add(wikiButton, BorderLayout.EAST);
		content.add(left(targetRow));
		content.add(spacer(6));

		JPanel settings = new JPanel();
		settings.setLayout(new BoxLayout(settings, BoxLayout.Y_AXIS));
		settings.setBackground(ColorScheme.DARK_GRAY_COLOR);
		modeBox.setFocusable(false);
		modeBox.setName("mode");
		Controls.field(modeBox);
		JLabel modeLabel = Controls.caption("Gear source");
		modeLabel.setLabelFor(modeBox);
		modeLabel.setBorder(new EmptyBorder(0, 0, 2, 0));
		settings.add(left(modeLabel));
		modeBox.setAlignmentX(LEFT_ALIGNMENT);
		modeBox.addActionListener(e ->
		{
			updateBudgetEnabled();
			if (!syncing)
			{
				plugin.setConfig(Options.MODE_KEY, modeBox.getSelectedItem());
			}
		});
		settings.add(modeBox);

		// No GE applies only where the search buys: budget and best in slot.
		Controls.checkBox(noGeBox);
		noGeBox.setOpaque(false);
		noGeBox.setForeground(Color.WHITE);
		noGeBox.setFont(FontManager.getRunescapeSmallFont());
		noGeBox.setFocusable(false);
		noGeBox.setAlignmentX(LEFT_ALIGNMENT);
		noGeBox.setToolTipText("Buy only what shops sell you, at your price");
		noGeBox.addActionListener(e ->
		{
			if (!syncing)
			{
				plugin.setConfig(Options.NO_GE_KEY, noGeBox.isSelected());
			}
		});
		settings.add(noGeBox);

		budgetRow.setBackground(ColorScheme.DARK_GRAY_COLOR);
		budgetRow.setBorder(new EmptyBorder(4, 0, 0, 0));
		budgetRow.setAlignmentX(LEFT_ALIGNMENT);
		JLabel budgetLabel = Controls.caption("Budget");
		budgetLabel.setLabelFor(budgetField);
		budgetRow.add(budgetLabel, BorderLayout.WEST);
		budgetField.setToolTipText("e.g. 750k, 50m, 1.2b");
		Controls.field(budgetField);
		Controls.placeholder(budgetField, "e.g. 50m");
		budgetField.addActionListener(e -> commitBudget());
		budgetField.addFocusListener(new java.awt.event.FocusAdapter()
		{
			@Override
			public void focusLost(java.awt.event.FocusEvent e)
			{
				commitBudget();
			}
		});
		budgetRow.add(budgetField, BorderLayout.CENTER);
		Controls.secondary(useGpButton);
		Controls.label(useGpButton, "gpLabel");
		useGpButton.setMargin(new java.awt.Insets(1, 6, 1, 6));
		useGpButton.setFocusable(false);
		useGpButton.addActionListener(e ->
		{
			// As if the player typed their coins, rounded down to what the field shows so it never exceeds them.
			budgetField.setText(String.valueOf(Budget.floorShown(plugin.getOwnedItems().coins())));
			commitBudget();
		});
		budgetRow.add(useGpButton, BorderLayout.EAST);
		settings.add(budgetRow);

		content.add(left(settings));
		budgetError.setName("budgetError");
		setSmall(budgetError, ERROR_COLOR);
		budgetError.setVisible(false);
		content.add(left(budgetError));
		content.add(spacer(6));

		findButton.setEnabled(false);
		findButton.setName("findButton");
		// Picking a target or changing a setting already searches; this catches up with new gear, levels and prices.
		findButton.setToolTipText("Re-run with your current gear, levels and prices");
		findButton.setFocusable(false);
		Controls.primary(findButton);
		Controls.label(findButton, "searchLabel");
		findButton.addActionListener(e ->
		{
			if (modeBox.getSelectedItem() == SearchMode.BUDGET) { commitBudget(); }
			if (selected != null)
			{
				pickedStyle = null;
				plugin.findBestSetup(selected);
			}
		});
		clearSearchButton.setName("clearSearch");
		Controls.secondary(clearSearchButton);
		Controls.label(clearSearchButton, "clearLabel");
		clearSearchButton.setFocusable(false);
		clearSearchButton.setToolTipText("Clear target, results, highlights and bank layout");
		clearSearchButton.addActionListener(e -> plugin.clearGearSearch());
		JPanel searchActions = new JPanel(new BorderLayout(4, 0));
		searchActions.setOpaque(false);
		searchActions.add(findButton, BorderLayout.CENTER);
		searchActions.add(clearSearchButton, BorderLayout.EAST);
		content.add(left(searchActions));
		content.add(spacer(4));
		// Spare width is shared equally on top of each label's own width, so Assumptions fits at 225px.
		JPanel actions = new JPanel(new GridBagLayout());
		GridBagConstraints cell = new GridBagConstraints();
		cell.weightx = 1;
		cell.fill = GridBagConstraints.HORIZONTAL;
		actions.setBackground(ColorScheme.DARK_GRAY_COLOR);
		fightButton.setName("fightEditorButton");
		Controls.label(fightButton, "assumptionsLabel");
		Controls.label(gearButton, "rulesLabel");
		Controls.label(settingsButton, "settingsLabel");
		fightButton.addActionListener(e -> { editorOrigin = fightButton; openEditor("fight"); });
		gearButton.setName("gearEditorButton");
		gearButton.addActionListener(e -> { editorOrigin = gearButton; openEditor("gear"); });
		settingsButton.setName("settingsButton");
		settingsButton.addActionListener(e -> { editorOrigin = settingsButton; openEditor("settings"); });
		for (JButton action : new JButton[]{fightButton, gearButton, settingsButton})
		{
			Controls.secondary(action);
			action.setMargin(new java.awt.Insets(3, 0, 3, 0));
			actions.add(action, cell);
			cell.insets = new java.awt.Insets(0, 4, 0, 0);
		}
		content.add(left(actions));
		content.add(spacer(4));
		assumptionsLabel.setName("assumptionsSummary");
		setSmall(assumptionsLabel, ColorScheme.LIGHT_GRAY_COLOR);
		content.add(left(assumptionsLabel));

		ownedLabel.setFont(FontManager.getRunescapeSmallFont());
		ownedLabel.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		content.add(left(ownedLabel));

		statusLabel.setFont(FontManager.getRunescapeSmallFont());
		Controls.ownColours(statusLabel);
		setStatus("Loading bundled Wiki data...");
		content.add(left(statusLabel));
		progressBar.setName("searchProgress");
		progressBar.setStringPainted(true);
		progressBar.setFont(FontManager.getRunescapeSmallFont());
		Controls.themed(progressBar, "progress");
		progressBar.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		progressBar.setBorder(new EmptyBorder(0, 0, 0, 0));
		progressBar.setPreferredSize(new Dimension(0, 14));
		progressRow.setVisible(false);
		progressRow.setBorder(new EmptyBorder(4, 0, 0, 0));
		content.add(progressRow);
		content.add(spacer(6));

		resultsPanel.setName("results");
		resultsPanel.setLayout(new BoxLayout(resultsPanel, BoxLayout.Y_AXIS));
		resultsPanel.setBackground(ColorScheme.DARK_GRAY_COLOR);
		content.add(left(resultsPanel));

		JScrollPane results = scroll(content);
		results.setName("resultsScroll");
		cards.add(results, "results");
		addEditor("Fight assumptions", fightOptions, "fight");
		addEditor("Rules", constraints, "gear");
		addEditor("Settings", settingsPanel, "settings");

		syncFromConfig();
		Controls.restyle(this);
	}

	private List<SidebarSection.Accordion> editors()
	{
		return Arrays.asList(fightOptions.accordion, constraints.accordion, settingsPanel.accordion);
	}

	/** Restore which changes each editor card last showed, as saved under {@link Options#SEEN_KEY}. */
	public void setSeenChanges(String saved)
	{
		for (String entry : saved == null ? new String[0] : saved.split(","))
		{
			String[] parts = entry.split(":", 2);
			if (parts.length == 2) { seen.put(parts[0], parts[1]); }
		}
		markEditors();
	}

	/**
	 * Mark each editor's button while a card in it holds changes not yet seen; its hover counts every option changed
	 * from its default or rule set.
	 */
	private void markEditors()
	{
		fightButton.mark(fightOptions.accordion.changed(), fightOptions.accordion.unseen(), "changed");
		gearButton.mark(constraints.accordion.changed(), constraints.accordion.unseen(), "set");
		settingsButton.mark(settingsPanel.accordion.changed(), settingsPanel.accordion.unseen(), "changed");
	}

	/** An editor's button, with a dot in the theme's accent at its right while the editor holds unseen changes. */
	static final class EditorButton extends JButton
	{
		private final String tip;
		boolean marked;

		EditorButton(String text, String tip)
		{
			super(text);
			this.tip = tip;
			setToolTipText(tip);
		}

		void mark(int count, boolean unseen, String what)
		{
			marked = unseen;
			setToolTipText(count > 0 ? tip + "; " + count + " " + what : tip);
			getAccessibleContext().setAccessibleDescription(count > 0 ? count + " " + what : null);
			repaint();
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);
			if (marked)
			{
				Controls.dot(g, this);
			}
		}
	}

	/** A captioned drop-down, hidden until the target offers a choice. */
	private static JPanel choiceRow(JPanel row, JComboBox<?> box, String caption, String tooltip)
	{
		row.setBackground(ColorScheme.DARK_GRAY_COLOR);
		JLabel label = Controls.caption(caption);
		label.setLabelFor(box);
		box.setFocusable(false);
		Controls.field(box);
		box.setToolTipText(tooltip);
		row.add(label, BorderLayout.NORTH);
		row.add(box, BorderLayout.CENTER);
		row.setVisible(false);
		return left(row);
	}

	private void addEditor(String title, JPanel body, String key)
	{
		JPanel editor = new JPanel(new BorderLayout(0, 6));
		editor.setName(key + "Editor");
		editor.setBackground(ColorScheme.DARK_GRAY_COLOR);
		JButton back = new JButton();
		back.setName(key + "Back");
		Controls.secondary(back);
		Controls.label(back, "backLabel");
		back.setFont(Controls.plain(FontManager.getRunescapeFont()));
		back.setHorizontalAlignment(SwingConstants.LEFT);
		back.setIcon(new Controls.Chevron(Controls.Chevron.LEFT, "accent"));
		back.setIconTextGap(6);
		editorBackButtons.put(key, back);
		back.addActionListener(e ->
		{
			openEditor("results");
			if (editorOrigin != null) { editorOrigin.requestFocusInWindow(); }
		});
		JPanel header = new JPanel(new BorderLayout());
		header.setBackground(ColorScheme.DARK_GRAY_COLOR);
		header.add(back, BorderLayout.NORTH);
		JLabel heading = new JLabel(title);
		heading.setFont(FontManager.getRunescapeBoldFont());
		heading.setForeground(Color.WHITE);
		heading.setBorder(new EmptyBorder(4, 0, 0, 0));
		header.add(heading, BorderLayout.SOUTH);
		editor.add(header, BorderLayout.NORTH);
		editor.add(scroll(body), BorderLayout.CENTER);
		cards.add(editor, key);
	}

	/** A view's body at the top of a vertical scroll pane that keeps it to the sidebar's width. */
	private static JScrollPane scroll(JPanel body)
	{
		JPanel view = new SidebarContent();
		view.setBackground(ColorScheme.DARK_GRAY_COLOR);
		view.add(body, BorderLayout.NORTH);
		JScrollPane scroll = new JScrollPane(view);
		Controls.themed(scroll, "scroll");
		scroll.setBorder(null);
		scroll.getVerticalScrollBar().setUnitIncrement(16);
		scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		return scroll;
	}

	private void openEditor(String key)
	{
		views.show(cards, key);
		String[] keys = {"fight", "gear", "settings"};
		for (int i = 0; i < keys.length; i++)
		{
			editors().get(i).setOpen(keys[i].equals(key));
		}
		JButton back = editorBackButtons.get(key);
		if (back != null) { back.requestFocusInWindow(); }
		revalidate();
		repaint();
		guideDone(key);
	}

	/** Open the Gear view at its lock search, limited to this slot (null for any). */
	public void showLockSearch(Slot slot)
	{
		editorOrigin = gearButton;
		openEditor("gear");
		constraints.startLockSearch(slot);
	}

	/** Open the Getting started guide at its first step, or close it; closing it marks it seen, so it never opens itself again. */
	public void showGuide(boolean show)
	{
		if (!show && guideRow.isVisible()) { plugin.setConfig(Options.GUIDE_KEY, true); }
		guideRow.setVisible(show);
		showGuidePage(0);
		revalidate();
		repaint();
	}

	/** The player did the current step's action (picked a target, opened the bank layout or a view): move on. */
	public void guideDone(String action)
	{
		if (guideRow.isVisible() && action.equals(guideStep("done")) && guidePage + 1 < GUIDE.size())
		{
			showGuidePage(guidePage + 1);
		}
	}

	/** The control the guide outlines, or null while it's closed. */
	public String guideTarget()
	{
		return guideTarget;
	}

	private String guideStep(String field)
	{
		JsonElement value = GUIDE.get(guidePage).getAsJsonObject().get(field);
		return value == null ? null : value.getAsString();
	}

	/** Guide text with the panel's buttons named by the words the theme puts on them, in one pass so they can't chain. */
	static String labelled(String text)
	{
		java.util.regex.Matcher bold = java.util.regex.Pattern.compile("<b>([^<]*)</b>").matcher(text);
		StringBuffer out = new StringBuffer();
		while (bold.find())
		{
			String usual = bold.group(1);
			String words = Theme.LABELS.stream().filter(key -> Theme.CLASSIC.get(key).equals(usual)).findFirst()
				.map(key -> Theme.text(key).replace("&", "&amp;")).orElse(usual);
			bold.appendReplacement(out, java.util.regex.Matcher.quoteReplacement("<b>" + words + "</b>"));
		}
		return bold.appendTail(out).toString();
	}

	/** Gives the guide's text the tallest step's height, so Back and Next stay put while paging, whatever the labels. */
	private void sizeGuide()
	{
		guideText.setPreferredSize(null);
		int tallest = 0;
		for (JsonElement step : GUIDE)
		{
			guideText.setText(html(labelled(step.getAsJsonObject().get("text").getAsString()), HTML_WIDTH - 14));
			tallest = Math.max(tallest, guideText.getPreferredSize().height);
		}
		guideText.setPreferredSize(new Dimension(0, tallest));
		guideText.setText(html(labelled(guideStep("text")), HTML_WIDTH - 14));
	}

	private void showGuidePage(int page)
	{
		guidePage = page;
		guideTitle.setText(guideStep("title"));
		guideCount.setText((page + 1) + " / " + GUIDE.size());
		guideText.setText(html(labelled(guideStep("text")), HTML_WIDTH - 14));
		guideBack.setEnabled(page > 0);
		guideNext.setText(page + 1 < GUIDE.size() ? "Next" : "Done");
		guideTarget = guideRow.isVisible() ? guideStep("target") : null;
		guideComponent = guideTarget == null ? null : named(cards, guideTarget);
		if (guideComponent instanceof JComponent)
		{
			JComponent target = (JComponent) guideComponent;
			SwingUtilities.invokeLater(() -> target.scrollRectToVisible(new Rectangle(target.getSize())));
		}
		cards.repaint();
	}

	/** The first component under {@code root} with this name. */
	static Component named(Container root, String name)
	{
		for (Component child : root.getComponents())
		{
			Component found = name.equals(child.getName()) ? child : child instanceof Container ? named((Container) child, name) : null;
			if (found != null) { return found; }
		}
		return null;
	}

	/** Show the effective search assumptions without placing another editor above results. */
	public void showAssumptions(String summary, String detail)
	{
		assumptionsLabel.setText(summary);
		assumptionsLabel.setToolTipText(detail);
	}

	// ------------------------------------------------------------ state updates (Swing thread)

	public void onDataLoaded(GameData data)
	{
		boolean first = this.data == null;
		this.data = data;
		searchField.setEnabled(true);
		constraints.refresh();
		if (first)
		{
			setStatus("Search for a monster, or right-click one in game and pick <b>Best setup</b>.");
		}
	}

	public void showError(String message)
	{
		progressRow.setVisible(false);
		statusError = true;
		statusLabel.setForeground(ERROR_COLOR);
		statusLabel.setText(html(escape(message)));
		findButton.setEnabled(selected != null && data != null);
	}

	/** A neutral status message, e.g. while the data is still loading. */
	public void showStatus(String message)
	{
		setStatus(escape(message));
	}

	private void setStatus(String body)
	{
		statusError = false;
		statusLabel.setForeground(Theme.color("muted"));
		statusLabel.setText(html(body));
	}

	/** The bundled data could not be read: show the error with a Retry button. */
	public void showLoadError(String message)
	{
		showError(message);
		if (data == null)
		{
			JButton retry = new JButton("Retry");
			Controls.secondary(retry);
			retry.addActionListener(e ->
			{
				resultsPanel.removeAll();
				resultView = null;
				setStatus("Loading bundled Wiki data...");
				plugin.reloadGameData();
			});
			resultsPanel.removeAll();
			resultView = null;
			resultsPanel.add(left(retry));
			Controls.restyle(resultsPanel);
			resultsPanel.revalidate();
		}
	}

	public void showSearch(String text)
	{
		searchField.setText(text);
	}

	/** Reset the current target and recommendations after the plugin cancels outstanding work. */
	public void clearSearch()
	{
		selected = null;
		showVersions(null, null);
		searchField.setText("");
		suggestions.removeAll();
		Controls.outlineList(suggestions);
		noMatches.setVisible(false);
		monsterLabel.setText("");
		monsterLabel.setToolTipText(null);
		wikiButton.setEnabled(false);
		findButton.setEnabled(false);
		fightOptions.setTarget(null);
		clearResults("Search for a monster, or right-click one in game and pick Best setup.");
		revalidate();
		repaint();
	}

	public void selectMonster(Summary monster, boolean run)
	{
		select(data == null ? null : data.groupOf(monster, bossesButton.isSelected()), monster, run);
	}

	/** Select one variant of a searched group; the group's other variants are offered as versions. */
	private void select(MonsterGroup group, Summary monster, boolean run)
	{
		searchField.setText(group == null ? monster.getDisplayName() : group.getDisplayName());
		showVersions(group, monster);
		if (!monster.equals(selected)) { pickedStyle = null; }
		selected = monster;
		wikiButton.setEnabled(true);
		wikiButton.setToolTipText("Wiki page: " + monster.getDisplayName());
		fightOptions.setTarget(monster);
		suggestions.removeAll();
		Controls.outlineList(suggestions);
		suggestions.revalidate();
		noMatches.setVisible(false);
		monsterLabel.setText("<html><div style='width:120px'><b>" + escape(monster.getDisplayName())
			+ "</b> (lvl " + monster.getCombatLevel() + ")</div></html>");
		monsterLabel.setToolTipText(String.join(", ", monster.getAttributes()));
		showAssumptions("Task: " + config.taskMode(), "Slayer task is matched automatically; override in Assumptions.");
		findButton.setEnabled(true);
		guideDone("target");
		if (run)
		{
			plugin.findBestSetup(monster);
		}
	}

	private void showVersions(MonsterGroup group, Summary monster)
	{
		boolean previous = syncing;
		syncing = true;
		try
		{
			if (group != selectedGroup)
			{
				selectedGroup = group;
				versionBox.setModel(group == null ? new DefaultComboBoxModel<>()
					: new DefaultComboBoxModel<>(group.getVariants().toArray(new Summary[0])));
			}
			versionBox.setSelectedItem(monster);
			versionRow.setVisible(group != null && group.getVariants().size() > 1);
		}
		finally
		{
			syncing = previous;
		}
		showPhases(monster);
	}

	/**
	 * Offer the temporary boss states that apply to the target. The saved phase is shown when it applies;
	 * otherwise Standard is shown and the saved choice is kept for the boss it names.
	 */
	private void showPhases(Summary monster)
	{
		boolean previous = syncing;
		syncing = true;
		try
		{
			DefaultComboBoxModel<EncounterPhase> phases = new DefaultComboBoxModel<>();
			phases.addElement(EncounterPhase.STANDARD);
			if (monster != null)
			{
				Monster target = FightOptionsPanel.targetOf(monster);
				for (EncounterPhase phase : EncounterPhase.values())
				{
					if (phase != EncounterPhase.STANDARD && EncounterPhases.applies(target, phase))
					{
						phases.addElement(phase);
					}
				}
			}
			phaseBox.setModel(phases);
			EncounterPhase saved = config.encounterPhase();
			phaseBox.setSelectedItem(phases.getIndexOf(saved) >= 0 ? saved : EncounterPhase.STANDARD);
			phaseRow.setVisible(phases.getSize() > 1);
		}
		finally
		{
			syncing = previous;
		}
	}

	/**
	 * A search started. The previous results and the bank layout stay as they are until the new results
	 * replace them, so the sidebar doesn't empty and an open gear layout isn't dropped while searching.
	 */
	public void showSearching(Summary monster)
	{
		showStatus("Searching setups for " + monster.getDisplayName() + "...");
		progressBar.setValue(0);
		progressRow.setVisible(true);
	}

	/** Advance the running search's bar; updates from different search threads may arrive out of order. */
	public void showProgress(int percent)
	{
		progressBar.setValue(Math.max(progressBar.getValue(), percent));
	}

	/** Clear recommendations when the search or account they belong to is no longer current. */
	public void clearResults(String message)
	{
		progressRow.setVisible(false);
		assumptionsLabel.setText("");
		assumptionsLabel.setToolTipText(null);
		plugin.setBankHighlightedSetup(null);
		showStatus(message);
		resultsPanel.removeAll();
		resultView = null;
		Controls.restyle(resultsPanel);
		resultsPanel.revalidate();
		resultsPanel.repaint();
	}

	/** One line per lock the search couldn't apply; locked slots are otherwise marked in the equipment grid. */
	private static String blockedLocks(SearchResults found)
	{
		return found.getLocks().stream().filter(LockStatus::isBlocking)
			.map(lock -> escape(lock.getSlot().getDisplayName()) + " lock can't be used: " + escape(lock.getProblem())
				+ ". Remove it under Gear.")
			.collect(Collectors.joining("<br>"));
	}

	/** Shows the current setup's supplies again after Kills per trip or food filling changed, without searching. */
	public void refreshSupplies()
	{
		if (resultView != null)
			resultView.refreshSupplies();
	}

	/** The shown results' Best in slot comparison: each style's setups in a plain Best in slot search. */
	public void showBestInSlot(Map<Style.Type, List<Setup>> best)
	{
		if (resultView != null)
			resultView.compareWith(best, noGeBox.isVisible() && noGeBox.isSelected());
	}

	/** Replace the previous results; the new best setup takes over the bank layout in place. */
	public void showResults(SearchResults found)
	{
		progressRow.setVisible(false);
		if (found.isEmpty())
		{
			plugin.setBankHighlightedSetup(null);
		}
		resultsPanel.removeAll();

		StringBuilder status = new StringBuilder();
		if (found.isEmpty())
		{
			status.append("No usable setup found.");
			if (found.hasBlockingLock())
			{
				status.append("<br>").append(blockedLocks(found));
			}
			else if (config.mode() == SearchMode.OWNED_ONLY && !plugin.getOwnedItems().isBankKnown())
			{
				status.append(" Open your bank once so the plugin can see what you own.");
			}
			else if (config.mode() == SearchMode.INVENTORY_ONLY)
			{
				status.append(" Only your inventory and worn equipment are used; withdraw gear or change the mode.");
			}
			else
			{
				status.append(SpellFilter.parse(config.blockedSpells(), config.forcedSpells()).isEmpty()
					? " Check locks, excluded items and style / experience filters."
					: " Check locks, excluded items, spell rules and style / experience filters.");
			}
		}
		else
		{
			status.append(targetSummary(found));
			if (found.hasBlockingLock())
			{
				status.append("<br><font color='#FFD24D'>").append(blockedLocks(found)).append("</font>");
			}
		}
		if (found.isAssumedLevels())
		{
			status.append("<br>Not logged in: assuming 99 in all combat stats.");
		}
		else if (found.isRememberedLevels())
		{
			status.append("<br>Not logged in: using the levels last seen on this account.");
		}
		setStatus(status.toString());

		if (!found.getWarnings().isEmpty())
		{
			JLabel warnings = new JLabel(html(found.getWarnings().stream().map(Sidebar::escape)
				.collect(Collectors.joining("<br>"))));
			warnings.setName("assumptionWarnings");
			setSmall(warnings, Theme.color("warning"));
			resultsPanel.add(left(warnings));
			resultsPanel.add(spacer(4));
		}
		resultView = null;
		if (!found.isEmpty())
		{
			resultView = new ResultView(found, plugin, itemManager, sprites, skillIcons, config.ammoCount(), pickedStyle,
				style -> pickedStyle = style);
			resultsPanel.add(left(resultView));
		}
		List<String> detailLines = new ArrayList<>();
		if (plugin.getOwnedItems().isBankKnown())
		{
			detailLines.add(ownedSummary());
		}
		detailLines.addAll(found.getNotes());
		if (!detailLines.isEmpty())
		{
			JPanel details = new JPanel(new BorderLayout());
			details.setBackground(ColorScheme.DARK_GRAY_COLOR);
			JButton toggle = new JButton("Search details");
			toggle.setFocusable(false);
			Controls.ghost(toggle);
			toggle.setIcon(new Controls.Chevron(Controls.Chevron.RIGHT, (Color) null));
			toggle.setIconTextGap(6);
			JLabel notes = new JLabel(html(detailLines.stream().map(Sidebar::escape)
				.collect(Collectors.joining("<br>"))));
			notes.setName("searchDetails");
			setSmall(notes, ColorScheme.LIGHT_GRAY_COLOR);
			notes.setVisible(false);
			details.add(toggle, BorderLayout.NORTH);
			details.add(notes, BorderLayout.CENTER);
			toggle.addActionListener(e ->
			{
				notes.setVisible(!notes.isVisible());
				toggle.setIcon(new Controls.Chevron(notes.isVisible() ? Controls.Chevron.DOWN : Controls.Chevron.RIGHT, (Color) null));
				resultsPanel.revalidate();
			});
			resultsPanel.add(left(details));
		}
		Controls.restyle(resultsPanel);
		resultsPanel.revalidate();
		resultsPanel.repaint();
	}

	/** Raid party scaling, when the target has any, and the Defence the setups were ranked against. */
	private static String targetSummary(SearchResults found)
	{
		int defence = found.getMonster().getDefenceLevel();
		String line = "Defence: <b>" + defence + "</b>"
			+ (defence == found.getBaseDefence() ? "" : " (" + found.getBaseDefence() + " before drains)");
		return found.getRaidScaling() == null ? line : escape(found.getRaidScaling()) + "<br>" + line;
	}

	private String ownedSummary()
	{
		int manual = plugin.getOwnedItems().getManual().size();
		int locations = plugin.getOwnedItems().getStoredLocations().size();
		return "Owned items: " + plugin.getOwnedItems().count() + " tracked from bank, inventory and equipment"
			+ (locations == 0 ? "" : " and " + locations + " other storage locations")
			+ (manual == 0 ? "" : " + " + manual + " marked by hand") + "."
			+ (plugin.getOwnedItems().isStorageConnected() ? " Other storage supplied by Dude, Where's My Stuff?" : "");
	}

	/** Owned items or their recorded storage locations changed. */
	public void onManualOwnedChanged()
	{
		updateOwnedStatus();
		constraints.refreshOwned();
	}

	public void updateOwnedStatus()
	{
		// The tracked count is listed under Search details; only the missing bank needs a standing prompt.
		boolean known = plugin.getOwnedItems().isBankKnown();
		ownedLabel.setText(known ? "" : html(plugin.getOwnedItems().isStorageConnected()
			? "Other storage connected. Open your bank once to include bank items."
			: "Open your bank once to use your owned items."));
		ownedLabel.setVisible(!known);
		boolean any = plugin.getOwnedItems().anyKnown();
		useGpButton.setEnabled(any);
		useGpButton.setToolTipText(!any ? "No items seen yet; log in first"
			: known ? "Set the budget to your coins and platinum tokens" : "Bank coins count once you open your bank");
		// Equipped markers are read when painted, so equipping an item updates the shown setup.
		resultsPanel.repaint();
	}

	/** Shows the panel in the current {@link Theme}: buttons are re-styled and the result boxes rebuilt. */
	public void applyTheme()
	{
		Controls.restyle(this);
		sizeGuide();
		statusLabel.setForeground(statusError ? ERROR_COLOR : Theme.color("muted"));
		refreshSupplies();
		revalidate();
		repaint();
	}

	public void syncFromConfig()
	{
		syncing = true;
		try
		{
			modeBox.setSelectedItem(config.mode());
			(config.bossesOnly() ? bossesButton : allButton).setSelected(true);
			filterBadge.setVisible(config.bossesOnly());
			showPhases(selected);
			budgetField.setText(config.budget());
			noGeBox.setSelected(config.noGe());
			fightOptions.refresh();
			settingsPanel.refresh();
			updateBudgetEnabled();
			constraints.refresh();
			searchField.setToolTipText(config.bossesOnly() ? "Searching bosses only" : "Search all monsters");
		}
		finally
		{
			syncing = false;
		}
	}

	private void updateBudgetEnabled()
	{
		budgetField.setEnabled(modeBox.getSelectedItem() == SearchMode.BUDGET);
		budgetRow.setVisible(modeBox.getSelectedItem() == SearchMode.BUDGET);
		updateNoGe();
	}

	/**
	 * No GE shows only where the search buys and while Field Guide, which knows the shops this account can buy from
	 * and at what price, is on and has answered.
	 */
	public void updateNoGe()
	{
		noGeBox.setVisible(plugin.hasShopAccess() && !((SearchMode) modeBox.getSelectedItem()).isHeldOnly());
		noGeBox.revalidate();
	}

	/** Apply a changed persistent search filter without rerunning the equipment calculation. */
	public void refreshSearchFilter()
	{
		syncFromConfig();
		updateSuggestions();
	}

	private void commitBudget()
	{
		String text = budgetField.getText();
		long gp = Budget.parse(text);
		if (gp < 0)
		{
			budgetField.setText(config.budget());
			budgetError.setText(html("\"" + escape(text.trim()) + "\" isn't an amount. Use gp, or k / m / b such as"
				+ " 750k, 50m or 1.2b. Kept " + escape(config.budget()) + "."));
			budgetError.setVisible(true);
			revalidate();
			return;
		}
		if (budgetError.isVisible())
		{
			budgetError.setVisible(false);
			revalidate();
		}
		String normalised = Budget.format(gp);
		budgetField.setText(normalised);
		if (!normalised.equals(config.budget()))
		{
			plugin.setConfig(Options.BUDGET_KEY, normalised);
		}
	}

	private void updateSuggestions()
	{
		suggestions.removeAll();
		String query = searchField.getText();
		boolean none = false;
		if (data != null)
		{
			List<MonsterGroup> matches = data.searchMonsterGroups(query, MAX_SUGGESTIONS, bossesButton.isSelected());
			for (MonsterGroup group : matches)
			{
				suggestions.add(suggestionRow(group));
			}
			none = matches.isEmpty() && !query.trim().isEmpty();
		}
		if (none)
		{
			boolean hiddenByFilter = bossesButton.isSelected() && !data.searchMonsterGroups(query, 1, false).isEmpty();
			noMatches.setText(html(noMatchesMessage(hiddenByFilter, selected == null ? null : selected.getDisplayName())));
			noMatches.setToolTipText(hiddenByFilter ? "Click to search all monsters" : null);
		}
		noMatches.setVisible(none);
		Controls.outlineList(suggestions);
		Controls.restyle(suggestions);
		suggestions.revalidate();
		suggestions.repaint();
		revalidate();
	}

	static String noMatchesMessage(boolean hiddenByFilter, String target)
	{
		String message = hiddenByFilter ? "No bosses match. <u>Search all monsters</u> instead."
			: "No matching monsters.";
		return target == null ? message : message + " Still targeting <b>" + escape(target) + "</b>.";
	}

	private JPanel suggestionRow(MonsterGroup group)
	{
		JPanel row = new JPanel(new BorderLayout());
		row.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		row.setBorder(new EmptyBorder(3, 6, 3, 6));
		JLabel name = new JLabel(html(escape(group.getDisplayName())));
		name.setFont(FontManager.getRunescapeSmallFont());
		name.setForeground(group.isBoss() ? Theme.color("boss") : Color.WHITE);
		int min = group.getMinCombatLevel();
		int max = group.getMaxCombatLevel();
		JLabel level = new JLabel(min == max ? String.valueOf(min) : min + "-" + max);
		int versions = group.getVariants().size();
		if (versions > 1)
		{
			row.setToolTipText(versions + " versions; pick one after selecting");
		}
		level.setFont(FontManager.getRunescapeSmallFont());
		level.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		row.add(name, BorderLayout.CENTER);
		row.add(level, BorderLayout.EAST);
		row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		row.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				row.setBackground(Theme.color("rowHover"));
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				row.setBackground(Theme.color("well"));
			}

			@Override
			public void mouseClicked(MouseEvent e)
			{
				select(group, group.getPrimary(), true);
			}
		});
		return row;
	}

	// ------------------------------------------------------------ helpers

	/** Keep wide controls from expanding the view beyond the sidebar's visible width. */
	private static final class SidebarContent extends JPanel implements Scrollable
	{
		private SidebarContent()
		{
			super(new BorderLayout());
		}

		@Override
		public Dimension getPreferredScrollableViewportSize()
		{
			return getPreferredSize();
		}

		@Override
		public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
		{
			return 16;
		}

		@Override
		public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
		{
			return Math.max(16, visibleRect.height - 16);
		}

		@Override
		public boolean getScrollableTracksViewportWidth()
		{
			return true;
		}

		@Override
		public boolean getScrollableTracksViewportHeight()
		{
			return false;
		}
	}

	static JPanel left(java.awt.Component c)
	{
		JPanel p = new JPanel(new BorderLayout());
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.add(c, BorderLayout.CENTER);
		p.setMinimumSize(new Dimension(0, 0));
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	private static JPanel spacer(int height)
	{
		JPanel p = new JPanel();
		p.setBackground(ColorScheme.DARK_GRAY_COLOR);
		p.setPreferredSize(new Dimension(1, height));
		p.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
		p.setAlignmentX(LEFT_ALIGNMENT);
		return p;
	}

	static String html(String body)
	{
		return html(body, HTML_WIDTH);
	}

	static String html(String body, int width)
	{
		return "<html><body style='width:" + width + "px'>" + body + "</body></html>";
	}

	static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}

	/** Hover text stays under 10 words in total. */
	static final int TIP_WORDS = 9;

	/**
	 * A tooltip of HTML lines, most important first: the first always shows and later lines are left out once the
	 * total would pass {@link #TIP_WORDS}. Null or empty lines are skipped; null when nothing is left.
	 */
	static String tip(String... lines)
	{
		List<String> kept = new ArrayList<>();
		int words = 0;
		for (String line : lines)
		{
			if (line == null || line.isEmpty()) continue;
			int count = words(line);
			if (!kept.isEmpty() && words + count > TIP_WORDS) continue;
			kept.add(line);
			words += count;
		}
		if (kept.isEmpty()) return null;
		return kept.size() == 1 && !kept.get(0).contains("<") ? kept.get(0) : "<html>" + String.join("<br>", kept) + "</html>";
	}

	/** Words in hover text: tags are spaces; a word has a letter or digit. */
	static int words(String text)
	{
		int count = 0;
		for (String word : text.replaceAll("<[^>]*>|&[a-z]+;", " ").trim().split("\\s+"))
			if (word.chars().anyMatch(Character::isLetterOrDigit)) count++;
		return count;
	}

	/** A small crossed-swords icon for the sidebar. */
	public static BufferedImage createNavIcon()
	{
		BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(new Color(0xF7, 0x8B, 0x00));
		g.drawLine(3, 3, 12, 12);
		g.drawLine(12, 3, 3, 12);
		g.setColor(new Color(0xD8, 0xD8, 0xD8));
		g.drawLine(2, 10, 5, 13);
		g.drawLine(13, 10, 10, 13);
		g.dispose();
		return img;
	}

	static void setSmall(JLabel label, Color color)
	{
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(color);
		label.setBorder(BorderFactory.createEmptyBorder());
	}
}
