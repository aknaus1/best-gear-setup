package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.bestgearsetup.ui.SidebarSection.Accordion;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.*;
import java.util.regex.*;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.ComboPopup;
import net.runelite.client.game.*;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.*;
import okhttp3.HttpUrl;
import static com.bestgearsetup.ui.Controls.*;
import static com.bestgearsetup.ui.SidebarControls.*;
import static com.bestgearsetup.ui.PanelParts.*;
import static com.bestgearsetup.Options.*;
import static com.bestgearsetup.ui.Theme.*;
import static java.awt.BorderLayout.*;

public class Sidebar extends PluginPanel {
    /** The shown results' view, whose trip supplies follow supply-only settings. */
    ResultView resultView;
    /** The shown results' warnings, recoloured with the theme; null when there are none. */
    private JLabel warnings;
    /** The style tab picked for the current target, kept across recalculations; null opens on the best style. */
    Style.Type pickedStyle;
    private static final Pattern BOLD = Pattern.compile("<b>([^<]*)</b>");
    private static final int MAX_SUGGESTIONS = 10;
    /** CSS width for wrapped labels; the RuneScape font renders wider than Swing's CSS px estimate. */
    static final int HTML_WIDTH = 160;
    private static final String WIKI_URL = "https://oldschool.runescape.wiki/";
    private static final Color ERROR_COLOR = new Color(0xFF6B6B);
    private final BestGearSetupPlugin plugin;
    private final Options config;
    private final ItemManager itemManager;

    final IconTextField searchField = new IconTextField();
    final JToggleButton bossesButton = new JToggleButton("Bosses"), allButton = new JToggleButton("All monsters");
    final JPanel suggestions = new JPanel();
    final JComboBox<Object> versionBox = new JComboBox<>();
    final JPanel versionRow = darkPanel(new BorderLayout(0, 2));
    final JComboBox<Phase> phaseBox = new JComboBox<>();
    final JPanel phaseRow = darkPanel(new BorderLayout(0, 2));
    private final JLabel monsterLabel = small("", Color.WHITE), level = caption(""), portrait = new JLabel();
    /**
     * The target's card: its name and level beside the Wiki link, with its picture unless the Version picker shows
     * it. Hidden until something is targeted.
     */
    private final JPanel targetRow = darkPanel(new BorderLayout());
    /** What to do first, in place of results while nothing is targeted. */
    final JPanel startCard = darkPanel(new BorderLayout());
    final JButton wikiButton = new JButton("Wiki");
    final JComboBox<SearchMode> modeBox = new JComboBox<>(SearchMode.values());
    final JTextField budgetField = new JTextField();
    final JCheckBox noGeBox = new JCheckBox("No GE (shop items only)");
    final JCheckBox tradeableBox = new JCheckBox("Tradeable only");
    final JButton useGpButton = new JButton("Use my GP");
    final JPanel budgetRow = darkPanel(new BorderLayout(4, 0));
    private final CardLayout views = new CardLayout();
    /** In the same order as their buttons. Each editor owns its back button and accordion. */
    private final Map<String, EditorButton> editors = new LinkedHashMap<>();
    /** Another plugin's panel, hosted as one more editor; its button and heading show only while it is (see {@link #host}). */
    private final JPanel extension = darkPanel(new BorderLayout()), extensionCard = darkPanel(new BorderLayout());
    private final JLabel assumptions = caption("");
    private final JButton filterBadge = new JButton("Bosses");
    private JButton editorOrigin;
    /** The state each editor card's changes were in when last seen, by card. */
    private final Map<String, String> seen = new HashMap<>();
    private final JLabel budgetError = small("", ERROR_COLOR), noMatches = small("", ERROR_COLOR);
    final JButton findButton = new JButton("Search again");
    final JLabel statusLabel = new JLabel();
    private final JProgressBar progress = new JProgressBar(0, 100);
    /** Holds the bar with its top gap; hidden whenever no search is running. */
    final JPanel progressRow = left(progress);
    private final JLabel bankHint = caption("");
    /** The views (results and the editors), under the tour so a step can open any of them. */
    final JPanel cards = darkPanel(views);
    /** The Getting started tour, over the views. */
    final Tour tour;
    /** The Assumptions card an extension's settings show in, by title: made once each, as an accordion keeps its cards. */
    private final Map<String, SidebarSection> extensionCards = new HashMap<>();
    final JPanel resultsPanel = new JPanel();
    private final ConstraintsPanel constraints;
    private final FightOptionsPanel fight;
    private final SettingsPanel settingsPanel;
    private final SpriteCache sprites;
    private final SkillIconManager skillIcons;

    private Game data;
    Summary selected;
    /** The searched group of {@link #selected}; its variants fill the version list. */
    private MonsterGroup selectedGroup;
    /** The hosted extension's own search items, listed ahead of the monsters. */
    private List<String> extensionTargets = List.of();
    /** The bundled monster whose picture stands for each of them that has one. */
    private Map<String, String> targetPictures = Map.of();
    /** A monster's picture ({@link MonsterIcons#get}); none without the game client. */
    private BiFunction<Summary, Runnable, Image> icons = (monster, onReady) -> null;
    /** Where a picture that isn't drawn yet goes, so every row's text starts at the same place. */
    private static final Icon NO_PICTURE = new ImageIcon(
        new BufferedImage(MonsterIcons.WIDTH, MonsterIcons.HEIGHT, BufferedImage.TYPE_INT_ARGB));
    /** Repaints the Version picker and, while open, its list, whose entries would otherwise wait for the pointer. */
    private final Runnable repaintVersions = () -> {
        versionBox.repaint();
        Object popup = versionBox.isPopupVisible() ? versionBox.getUI().getAccessibleChild(versionBox, 0) : null;
        if(popup instanceof ComboPopup) ((ComboPopup) popup).getList().repaint();
    };
    /** The one of them searched in place of a monster, or null. */
    private String extensionTarget;
    private boolean syncing;
    /** Whether the status line shows an error, so a theme change keeps it red. */
    private boolean statusError;

    public Sidebar(BestGearSetupPlugin plugin, Options config, ItemManager itemManager,
        SpriteManager spriteManager, SkillIconManager skillIconManager){
        super(false);
        this.plugin = plugin;
        this.config = config;
        var descriptor = plugin.getConfigDescriptor();
        this.fight = new FightOptionsPanel(plugin, config, descriptor.getItems());
        this.settingsPanel = new SettingsPanel(plugin, config, descriptor);
        this.itemManager = itemManager;
        this.sprites = new SpriteCache(spriteManager);
        this.skillIcons = skillIconManager;
        this.constraints = new ConstraintsPanel(plugin, itemManager, spriteManager == null ? null : sprites);
        setLayout(new BorderLayout());
        setBorder(new EmptyBorder(8, 8, 8, 8));
        setBackground(ColorScheme.DARK_GRAY_COLOR);

        var content = new JPanel();
        column(content);

        JPanel titleRow = darkPanel(new BorderLayout());
        titleRow.add(heading("Best Gear Setup"));
        badge(filterBadge);
        filterBadge.setToolTipText("Bosses only; click to search all monsters");
        filterBadge.addActionListener(e -> allButton.doClick());
        tour = new Tour(this, plugin);
        var help = button("?", "Getting started guide", () -> showGuide(!tour.isVisible()));
        help.setName("guideButton");
        ghost(help);
        titleRow.add(pair(filterBadge, help), EAST);
        content.add(left(titleRow));
        content.add(spacer(6));

        // Esc ends the tour, or else closes the open matches, while the sidebar has the keyboard; otherwise it is left to the game.
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke("ESCAPE"), "endTour");
        getActionMap().put("endTour", new AbstractAction(){
            @Override public boolean isEnabled(){
                return tour.isVisible() || suggestions.getComponentCount() > 0 || noMatches.isVisible();
            }

            @Override public void actionPerformed(ActionEvent e){
                if(tour.isVisible()) showGuide(false);
                else closeMatches();
            }
        });
        var layer = new JLayer<>(cards);
        layer.setGlassPane(tour);
        add(layer);

        var filterGroup = new ButtonGroup();
        for(var button : new JToggleButton[]{bossesButton, allButton}){
            button.addActionListener(e -> {
                save(BOSSES_ONLY_KEY, bossesButton.isSelected());
                updateSuggestions();
            });
            filterGroup.add(button);
        }
        // The search filter is a persistent plugin preference; these buttons are never shown and only hold its state.

        search(searchField, PANEL_WIDTH - 16, "Search monsters...", this::updateSuggestions);
        searchField.setName("search");
        searchField.setEnabled(false);
        searchField.addActionListener(e -> {
            // Enter picks the first match listed.
            var matches = matches(1);
            Object first = matches.isEmpty() ? null : matches.get(0);
            if(first instanceof String){
                selectTarget((String) first);
            } else if(first != null){
                var group = (MonsterGroup) first;
                select(group, group.getPrimary(), true);
            }
        });
        JPanel searchRow = left(searchField);
        content.add(searchRow);

        // The matches float over what is below the search, so typing doesn't move the panel.
        var matches = new JPanel();
        column(matches);
        suggestions.setName("suggestions");
        suggestions.setLayout(new BoxLayout(suggestions, BoxLayout.Y_AXIS));
        suggestions.setBackground(WELL);
        matches.add(left(suggestions));
        noMatches.setName("noMatches");
        onClick(noMatches, () -> {
            // The hint offers All monsters when only the Bosses filter hides the matches.
            if(hiddenByFilter()) allButton.doClick();
        });
        noMatches.setVisible(false);
        noMatches.setBorder(new EmptyBorder(2, 0, 4, 0));
        matches.add(left(noMatches));
        content.add(spacer(6));

        versionRow.setName("version");
        content.add(choiceRow(versionRow, versionBox, "Version", "Boss phase or monster variant to search against"));
        versionBox.setRenderer(new DefaultListCellRenderer(){
            @Override public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                boolean isSelected, boolean cellHasFocus){
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                Image picture = value instanceof Summary ? icons.apply((Summary) value, repaintVersions) : null;
                // In the list every entry keeps the picture's room; the picked one without a picture doesn't.
                setIcon(picture != null ? new ImageIcon(picture) : index < 0 ? null : NO_PICTURE);
                if(value instanceof Summary && selectedGroup != null){
                    Summary variant = (Summary) value;
                    setText(selectedGroup.versionLabel(variant) + " (lvl " + variant.getCombatLevel() + ")");
                }
                return this;
            }
        });
        versionBox.addActionListener(e -> {
            Object variant = versionBox.getSelectedItem();
            if(syncing || variant == null) return;
            boolean full = variant instanceof String;
            if(full != extension.isVisible()) full(full);
            if(!full && !variant.equals(selected)) select(selectedGroup, (Summary) variant, true);
        });

        phaseRow.setBorder(new EmptyBorder(3, 0, 0, 0));
        content.add(choiceRow(phaseRow, phaseBox, "Boss phase", "Temporary state of the named boss"));
        phaseBox.addActionListener(e -> {
            if(phaseBox.getSelectedItem() != null) save(PHASE_KEY, phaseBox.getSelectedItem());
        });
        content.add(spacer(6));

        JPanel target = framed(new BorderLayout(6, 0));
        target.setBorder(new EmptyBorder(4, 6, 4, 4));
        JPanel names = clearPanel(new GridLayout(0, 1));
        names.add(monsterLabel);
        names.add(level);
        target.add(names);
        target.add(portrait, WEST);
        wikiButton.setEnabled(false);
        wikiButton.setFocusable(false);
        wikiButton.setToolTipText("Select a monster to open its Wiki page");
        wikiButton.addActionListener(e -> {
            if(selected != null)
                LinkBrowser.browse(HttpUrl.get(WIKI_URL).newBuilder().addPathSegments("w/Special:Lookup")
                    .addQueryParameter("type", "npc").addQueryParameter("id", String.valueOf(selected.getId()))
                    .addQueryParameter("name", selectedGroup == null ? selected.getDisplayName() : selectedGroup.getDisplayName())
                    .addQueryParameter("utm_source", "runelite").build().toString());
        });
        wiki(wikiButton);
        label(wikiButton, "wikiLabel");
        target.add(wikiButton, EAST);
        targetRow.setName("target");
        targetRow.setAlignmentX(LEFT_ALIGNMENT);
        targetRow.setBorder(new EmptyBorder(0, 0, 6, 0));
        targetRow.add(target);
        targetRow.setVisible(false);
        content.add(targetRow);

        var settings = new JPanel();
        column(settings);
        modeBox.setFocusable(false);
        modeBox.setName("mode");
        field(modeBox);
        JLabel modeLabel = captionFor("Gear source", modeBox);
        modeLabel.setBorder(new EmptyBorder(0, 0, 2, 0));
        settings.add(left(modeLabel));
        modeBox.setAlignmentX(LEFT_ALIGNMENT);
        modeBox.addActionListener(e -> {
            updateBudgetEnabled();
            save(MODE_KEY, modeBox.getSelectedItem());
        });
        settings.add(modeBox);

        // No GE applies only where the search buys: budget and best in slot.
        settings.add(filter(noGeBox, NO_GE_KEY, "Buy only what shops sell you, at your price"));
        // Best in slot only: the other modes already buy only tradeables, keeping owned untradeables.
        tradeableBox.setName(TRADEABLE_ONLY_KEY);
        settings.add(filter(tradeableBox, TRADEABLE_ONLY_KEY, "Only gear you own or can buy"));

        budgetRow.setBorder(new EmptyBorder(4, 0, 0, 0));
        budgetRow.setAlignmentX(LEFT_ALIGNMENT);
        budgetRow.add(captionFor("Budget", budgetField), WEST);
        budgetField.setToolTipText("e.g. 750k, 50m, 1.2b");
        field(budgetField);
        placeholder(budgetField, "e.g. 50m");
        onCommit(budgetField, this::commitBudget);
        budgetRow.add(budgetField);
        secondary(useGpButton);
        label(useGpButton, "gpLabel");
        useGpButton.setMargin(new Insets(1, 6, 1, 6));
        useGpButton.setFocusable(false);
        useGpButton.addActionListener(e -> {
            // As if the player typed their coins, rounded down to what the field shows so it never exceeds them.
            budgetField.setText(String.valueOf(Budget.floorShown(plugin.getOwnedItems().coins())));
            commitBudget();
        });
        budgetRow.add(useGpButton, EAST);
        settings.add(budgetRow);

        content.add(left(settings));
        budgetError.setName("budgetError");
        budgetError.setVisible(false);
        content.add(left(budgetError));
        content.add(spacer(6));

        findButton.setEnabled(false);
        findButton.setName("findButton");
        // Picking a target or changing a setting already searches; this catches up with new gear, levels and prices.
        findButton.setToolTipText("Search again. GE prices cached for five minutes.");
        findButton.setFocusable(false);
        primary(findButton);
        label(findButton, "searchLabel");
        findButton.addActionListener(e -> {
            if(modeBox.getSelectedItem() == SearchMode.BUDGET){ commitBudget(); }
            if(selected != null){
                pickedStyle = null;
                plugin.findBestSetup(selected);
            }
        });
        var clear = button("Clear search", "Clear target, results, highlights and bank layout", plugin::clearGearSearch);
        clear.setName("clearSearch");
        secondary(clear);
        label(clear, "clearLabel");
        clear.setFocusable(false);
        content.add(left(pair(findButton, clear)));
        content.add(spacer(4));
        // Spare width is shared equally on top of each label's own width, so Assumptions fits at 225px.
        JPanel actions = darkPanel(new GridBagLayout());
        var cell = new GridBagConstraints();
        cell.weightx = 1;
        cell.fill = GridBagConstraints.HORIZONTAL;
        content.add(left(actions));
        content.add(spacer(4));
        assumptions.setName("assumptionsSummary");
        content.add(left(assumptions));

        content.add(left(bankHint));

        statusLabel.setFont(FontManager.getRunescapeSmallFont());
        ownColours(statusLabel);
        setStatus("Loading bundled Wiki data...", false);
        content.add(left(statusLabel));
        progress.setName("searchProgress");
        progress.setStringPainted(true);
        progress.setFont(FontManager.getRunescapeSmallFont());
        themed(progress, "progress");
        progress.setBackground(WELL);
        progress.setBorder(new EmptyBorder(0, 0, 0, 0));
        progress.setPreferredSize(new Dimension(0, 14));
        progressRow.setVisible(false);
        progressRow.setBorder(new EmptyBorder(4, 0, 0, 0));
        content.add(progressRow);
        content.add(spacer(6));

        buildStartCard();
        content.add(startCard);
        resultsPanel.setName("results");
        column(resultsPanel);
        content.add(left(resultsPanel));
        extension.setName("extension");
        extension.setVisible(false);
        content.add(left(extension));
        extensionCard.setName("extensionCard");
        fight.add(left(extensionCard), 3);

        var results = scroll(new Floated(content, searchRow, matches));
        results.setName("resultsScroll");
        cards.add(results, "results");
        addEditor("fight", "Fight assumptions", fight, fight.accordion, "assumptionsLabel",
            "Fight conditions, trip, raids and preparation");
        addEditor("gear", "Rules", constraints, constraints.accordion, "rulesLabel",
            "Locks, exclusions, prayers, spells, owned items");
        addEditor("settings", "Settings", settingsPanel, settingsPanel.accordion, "settingsLabel",
            "Search, styles, equipment, boosts and highlights");
        for(var button : editors.values()){
            actions.add(button, cell);
            cell.insets = new Insets(0, 4, 0, 0);
        }

        syncFromConfig();
        restyle(this);
    }

    private JCheckBox filter(JCheckBox box, String key, String hint){
        smallCheckBox(box);
        box.setFocusable(false);
        box.setAlignmentX(LEFT_ALIGNMENT);
        box.setToolTipText(hint);
        box.addActionListener(e -> {
            if(box == noGeBox) updateNoGe();
            save(key, box.isSelected());
        });
        return box;
    }

    /** Saves a choice the player made; a choice shown from the saved settings isn't saved again. */
    private void save(String key, Object value){
        if(!syncing) plugin.setConfig(key, value);
    }

    /** Load the seen changes saved in the current RuneLite profile: on startup, a profile switch and a new target. */
    public void reloadSeenChanges(){ setSeenChanges(plugin.seenChanges()); }

    /** Restore which changes each editor card last showed, as saved under {@link Options#SEEN_KEY}. */
    public void setSeenChanges(String saved){
        seen.clear();
        for(String entry : saved == null ? new String[0] : saved.split(",")){
            var parts = entry.split(":", 2);
            if(parts.length == 2){ seen.put(parts[0], parts[1]); }
        }
        markEditors();
    }

    /**
     * Mark each editor's button while a card in it holds changes not yet seen; its hover counts every option changed
     * from its default or rule set.
     */
    private void markEditors(){
        editors.values().forEach(EditorButton::mark);
    }

    /** An editor's button, with a dot in the theme's accent at its right while the editor holds unseen changes. */
    static final class EditorButton extends JButton {
        private final Accordion accordion;
        private final JButton back = new JButton();
        private final String tip, what;
        boolean marked;

        EditorButton(Accordion accordion, String key, String label, String tip){
            this.accordion = accordion;
            this.tip = tip;
            what = key.equals("gear") ? "set" : "changed";
            setName(key + (key.equals("settings") ? "Button" : "EditorButton"));
            Controls.label(this, label);
            setToolTipText(tip);
            secondary(this);
            setMargin(new Insets(3, 0, 3, 0));
        }

        void mark(){ mark(accordion.changed(), accordion.unseen(), what); }

        void mark(int count, boolean unseen, String what){
            marked = unseen;
            String summary = count > 0 ? count + " " + what : null;
            setToolTipText(summary == null ? tip : tip + "; " + summary);
            getAccessibleContext().setAccessibleDescription(summary);
            repaint();
        }

        @Override protected void paintComponent(Graphics g){
            super.paintComponent(g);
            if(marked) dot(g, this);
        }
    }

    static JButton button(String text, String tip, Runnable action){
        var button = new JButton(text);
        button.setToolTipText(tip);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** Label a control with a caption that also exposes its target to accessibility tools. */
    private static JLabel captionFor(String title, JComponent control){
        JLabel label = caption(title);
        label.setLabelFor(control);
        return label;
    }

    /** A chevron follows the open state of the content below its heading. */
    static JButton disclosure(String text, JComponent content, JComponent parent){
        content.setVisible(false);
        var toggle = new JButton(text);
        ghost(toggle);
        toggle.setIcon(Chevron.fold(false));
        toggle.setIconTextGap(6);
        toggle.addActionListener(e -> {
            content.setVisible(!content.isVisible());
            toggle.setIcon(Chevron.fold(content.isVisible()));
            parent.revalidate();
        });
        return toggle;
    }

    /** Keep the width of a row without painting over its card. */
    static JPanel transparent(Component c){
        JPanel row = left(c);
        row.setOpaque(false);
        return row;
    }

    static JPanel padded(Component c, int top, int bottom){
        JPanel row = transparent(c);
        row.setBorder(new EmptyBorder(top, 0, bottom, 0));
        return row;
    }

    /** A caption above a full-width control. */
    static JPanel captioned(String title, JComponent control, int top, int bottom){
        JPanel row = clearPanel(new BorderLayout(4, 2));
        row.add(captionFor(title, control), NORTH);
        row.add(control);
        return padded(row, top, bottom);
    }

    /** Finish a rebuilt list after its rows have been added. */
    static void redraw(JPanel list){
        restyle(list);
        list.revalidate();
        list.repaint();
    }

    /** Two controls side by side, the second at its own width. */
    static JPanel pair(Component wide, Component right){
        JPanel pair = clearPanel(new BorderLayout(4, 0));
        pair.add(wide);
        pair.add(right, EAST);
        return pair;
    }

    /** A title in the bold white font. */
    static JLabel heading(String text){
        var label = new JLabel(text);
        label.setFont(FontManager.getRunescapeBoldFont());
        label.setForeground(Color.WHITE);
        return label;
    }

    /** A captioned drop-down, hidden until the target offers a choice. */
    private static JPanel choiceRow(JPanel row, JComboBox<?> box, String caption, String tooltip){
        box.setFocusable(false);
        field(box);
        box.setToolTipText(tooltip);
        row.add(captionFor(caption, box), NORTH);
        row.add(box);
        row.setVisible(false);
        return left(row);
    }

    /** Adds an editor card under this title. */
    private void addEditor(String key, String title, JComponent body, Accordion sections, String label, String tip){
        var button = new EditorButton(sections, key, label, tip);
        editors.put(key, button);
        button.addActionListener(e -> {
            editorOrigin = button;
            openEditor(key);
        });
        sections.seen = seen;
        sections.onChange = button::mark;
        sections.onSeen = () -> {
            plugin.setConfig(SEEN_KEY, seen.entrySet().stream().map(e -> e.getKey() + ":" + e.getValue())
                .collect(Collectors.joining(",")));
            markEditors();
        };

        JPanel editor = darkPanel(new BorderLayout(0, 6));
        editor.setName(key + "Editor");
        var back = button.back;
        back.setName(key + "Back");
        secondary(back);
        label(back, "backLabel");
        builtFont(back, plain(FontManager.getRunescapeFont()));
        back.setHorizontalAlignment(SwingConstants.LEFT);
        back.setIcon(new Chevron(Chevron.LEFT, "accent"));
        back.setIconTextGap(6);
        back.addActionListener(e -> {
            openEditor("results");
            if(editorOrigin != null){ editorOrigin.requestFocusInWindow(); }
        });
        JPanel header = darkPanel(new BorderLayout());
        header.add(back, NORTH);
        JLabel heading = heading(title);
        heading.setBorder(new EmptyBorder(4, 0, 0, 0));
        header.add(heading, SOUTH);
        editor.add(header, NORTH);
        editor.add(scroll(body));
        cards.add(editor, key);
    }

    /**
     * Hold another plugin's section, shown in place of the results while its Version entry is picked (see
     * {@link #offer}) or one of its own search items is searched, and show its settings as an Assumptions card under
     * this title; nulls remove them, detached so their plugin can take them back. {@code pictures} names the bundled
     * monster whose picture a search item gets.
     */
    public void host(String title, JComponent section, JComponent settings, List<String> targets, Map<String, String> pictures){
        extension.removeAll();
        extensionCard.removeAll();
        extensionCards.values().forEach(card -> card.getContent().removeAll());
        extensionTargets = targets;
        targetPictures = pictures;
        if(suggestions.getComponentCount() > 0 || noMatches.isVisible()) updateSuggestions();
        if(section != null){
            extension.add(section);
        } else {
            offer(null);
            if(extensionTarget != null) plugin.clearGearSearch();
        }
        if(settings != null){
            SidebarSection card = extensionCards.computeIfAbsent(title, t -> fight.accordion.create("extension", t));
            card.getContent().add(settings);
            extensionCard.add(card);
        }
        restyleExtension();
    }

    /**
     * Put the hosted section's entry first in the Version picker of the searched target, picked, or take it out
     * (null). An entry already there stays as the user left it.
     */
    public void offer(String entry){
        boolean has = versionBox.getItemCount() > 0 && versionBox.getItemAt(0) instanceof String;
        if(selectedGroup == null || has == (entry != null)) return;
        if(has){
            versionBox.setSelectedItem(selected);
            versionBox.removeItemAt(0);
        } else {
            versionBox.insertItemAt(entry, 0);
            versionBox.setSelectedIndex(0);
        }
        versionRow.setVisible(versionBox.getItemCount() > 1);
    }

    /** Show the hosted section in place of the results, or the results again. */
    private void full(boolean on){
        extension.setVisible(on);
        resultsPanel.setVisible(!on);
        // The section says its own target's status, and plans every phase.
        statusLabel.setVisible(!on);
        phaseRow.setVisible(!on && phaseBox.getItemCount() > 1);
        plugin.extensionSelected(on);
    }

    /** Theme the hosted components again, after their plugin changed them. */
    public void restyleExtension(){
        restyle(extension);
        restyle(extensionCard);
        revalidate();
        repaint();
    }

    /** A view's body at the top of a vertical scroll pane that keeps it to the sidebar's width. */
    private static JScrollPane scroll(JComponent body){
        JPanel view = new SidebarContent();
        view.setBackground(ColorScheme.DARK_GRAY_COLOR);
        view.add(body, NORTH);
        var scroll = new JScrollPane(view);
        scrollBar(scroll);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }

    void openEditor(String key){
        views.show(cards, key);
        editors.forEach((name, button) -> button.accordion.setOpen(name.equals(key)));
        var editor = editors.get(key);
        if(editor != null){ editor.back.requestFocusInWindow(); }
        revalidate();
        repaint();
        guideDone(key);
    }

    /** Open the Gear view at its lock search, limited to this slot (null for any). */
    public void showLockSearch(Slot slot){
        editorOrigin = editors.get("gear");
        openEditor("gear");
        constraints.startLockSearch(slot);
    }

    /** Start the Getting started tour, or end it; ending it marks it seen, so it never starts itself again. */
    public void showGuide(boolean show){ tour.setShown(show); }

    /** The player did the current step's action (picked a target, opened the bank layout or a view): move on. */
    public void guideDone(String action){ tour.done(action); }

    /** The controls the tour flashes, or null while it's closed. */
    public String guideTarget(){ return tour.target(); }

    /** Guide text with the panel's buttons named by the words the theme puts on them, in one pass so they can't chain. */
    static String labelled(String text){
        return BOLD.matcher(text).replaceAll(match -> {
            String usual = match.group(1);
            String words = Theme.LABELS.stream().filter(key -> Theme.CLASSIC.get(key).equals(usual)).findFirst()
                .map(key -> text(key).replace("&", "&amp;")).orElse(usual);
            return Matcher.quoteReplacement("<b>" + words + "</b>");
        });
    }

    /** The first component under {@code root} with this name. */
    static Component named(Container root, String name){
        for(Component child : root.getComponents()){
            Component found = name.equals(child.getName()) ? child : child instanceof Container
                ? named((Container) child, name) : null;
            if(found != null) return found;
        }
        return null;
    }

    /** Show the effective search assumptions without placing another editor above results. */
    public void showAssumptions(String summary, String detail){
        assumptions.setText(summary);
        assumptions.setToolTipText(detail);
    }

    // ------------------------------------------------------------ state updates (Swing thread)

    public void onDataLoaded(Game data){
        boolean first = this.data == null;
        this.data = data;
        searchField.setEnabled(true);
        constraints.refresh();
        if(first) setStatus("", false);
        startCard.setVisible(!targetRow.isVisible());
    }

    /** A panel in the theme's card frame, quieter than a box: the card's fill and rim. */
    private static JPanel framed(LayoutManager layout){
        var panel = new JPanel(layout){
            @Override protected void paintComponent(Graphics g){
                Controls.paintFrame(g, getWidth(), getHeight(), color("card"), color("cardRim"));
            }
        };
        panel.setOpaque(false);
        return panel;
    }

    /** The start card: the plugin's icon, what it finds, and the two ways to pick a monster. */
    private void buildStartCard(){
        JPanel card = framed(null);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(12, 10, 12, 10));
        var icon = new JLabel(new ImageIcon(createNavIcon().getScaledInstance(32, 32, Image.SCALE_REPLICATE)));
        var title = heading("Find your best setup");
        JLabel about = caption(PanelParts.html(
            "<center>Gear, prayers and supplies for any monster, from what you own or can afford.</center>",
            HTML_WIDTH - 26));
        for(JLabel label : new JLabel[]{icon, title, about}){
            label.setAlignmentX(CENTER_ALIGNMENT);
            label.setHorizontalAlignment(SwingConstants.CENTER);
        }
        card.add(icon);
        card.add(Box.createVerticalStrut(8));
        card.add(title);
        card.add(Box.createVerticalStrut(3));
        card.add(about);
        card.add(Box.createVerticalStrut(10));
        String[] steps = {"Search for a monster above", "Or right-click one in game and pick <b>Best setup</b>"};
        for(int i = 0; i < steps.length; i++){
            JLabel step = small(PanelParts.html(steps[i], HTML_WIDTH - 44), Color.WHITE);
            step.setIcon(new Step(i + 1));
            step.setIconTextGap(7);
            step.setVerticalTextPosition(SwingConstants.TOP);
            JPanel row = clearPanel(new BorderLayout());
            row.setBorder(new EmptyBorder(i == 0 ? 0 : 6, 2, 0, 0));
            row.add(step);
            card.add(row);
        }
        startCard.setName("start");
        startCard.setAlignmentX(LEFT_ALIGNMENT);
        startCard.add(card);
        startCard.setVisible(false);
    }

    /**
     * Show what is targeted in its card: a monster, with its picture and level, or an extension's item by name. With
     * neither, the card gives way to the start card once the data is loaded.
     */
    private void showTarget(Summary monster, String item){
        monsterLabel.setText(monster != null ? monster.getDisplayName() : item);
        monsterLabel.setToolTipText(monsterLabel.getText());
        level.setText(monster != null ? "Level " + monster.getCombatLevel() : "");
        level.setVisible(monster != null);
        level.setToolTipText(monster == null ? null : String.join(", ", monster.getAttributes()));
        portrait.setIcon(null);
        // The Version picker already shows the picked variant's picture.
        if(monster != null && !versionRow.isVisible())
            picture(monster, drawn -> {
                if(monster.equals(selected)){ portrait.setIcon(new ImageIcon(drawn)); }
            });
        targetRow.setVisible(monsterLabel.getText() != null);
        startCard.setVisible(!targetRow.isVisible() && data != null);
    }

    public void showError(String message){
        progressRow.setVisible(false);
        setStatus(escape(message), true);
        findButton.setEnabled(selected != null && data != null);
    }

    /** A neutral status message, e.g. while the data is still loading. */
    public void showStatus(String message){ setStatus(escape(message), false); }

    private void setStatus(String body, boolean error){
        statusError = error;
        statusLabel.setForeground(error ? ERROR_COLOR : color("muted"));
        statusLabel.setText(html(body));
    }

    /** The bundled data could not be read: show the error with a Retry button. */
    public void showLoadError(String message){
        showError(message);
        if(data == null){
            var retry = new JButton("Retry");
            secondary(retry);
            retry.addActionListener(e -> {
                resultsPanel.removeAll();
                resultView = null;
                setStatus("Loading bundled Wiki data...", false);
                plugin.reloadGameData();
            });
            resultsPanel.removeAll();
            resultView = null;
            resultsPanel.add(left(retry));
            restyle(resultsPanel);
            resultsPanel.revalidate();
        }
    }

    public void showSearch(String text){ searchField.setText(text); }

    /** Leave a hosted raid or version, keeping any ordinary monster selected for the next search. */
    public void resetExtension(){
        if(extensionTarget != null) clearSearch();
        offer(null);
    }

    /** Reset the current target and recommendations after the plugin cancels outstanding work. */
    public void clearSearch(){
        leaveTarget();
        selected = null;
        showVersions(null, null);
        searchField.setText("");
        closeMatches();
        showTarget(null, null);
        wikiButton.setEnabled(false);
        findButton.setEnabled(false);
        fight.setTarget(null);
        reloadSeenChanges();
        clearResults("");
        revalidate();
        repaint();
    }

    public void selectMonster(Summary monster, boolean run){
        select(data == null ? null : data.groupOf(monster, bossesButton.isSelected()), monster, run);
    }

    /** Select one variant of a searched group; the group's other variants are offered as versions. */
    private void select(MonsterGroup group, Summary monster, boolean run){
        leaveTarget();
        searchField.setText(group == null ? monster.getDisplayName() : group.getDisplayName());
        showVersions(group, monster);
        if(!monster.equals(selected)){ pickedStyle = null; }
        selected = monster;
        wikiButton.setEnabled(true);
        wikiButton.setToolTipText("Wiki page: " + monster.getDisplayName());
        fight.setTarget(monster);
        reloadSeenChanges();
        closeMatches();
        showTarget(monster, null);
        showAssumptions("Task: " + config.taskMode(), "Slayer task is matched automatically; override in Assumptions.");
        findButton.setEnabled(true);
        guideDone("target");
        if(run) plugin.findBestSetup(monster);
    }

    /** Search one of the extension's own items: its section shows in place of a result, with no monster targeted. */
    private void selectTarget(String target){
        if(!extensionTargets.contains(target)) return;
        plugin.clearGearSearch();
        extensionTarget = target;
        fight.setRaid(target);
        searchField.setText(target);
        closeMatches();
        showTarget(null, target);
        guideDone("target");
        plugin.searchExtension(target);
        full(true);
    }

    private void closeMatches(){
        suggestions.removeAll();
        outlineList(suggestions);
        suggestions.revalidate();
        noMatches.setVisible(false);
    }

    /** Back to the results from an extension's item, before a monster is selected or the search is cleared. */
    private void leaveTarget(){
        if(extensionTarget != null){
            extensionTarget = null;
            full(false);
            plugin.searchExtension(null);
        }
    }

    /**
     * The typed text's matches in listed order: the extension's search items and up to this many monster groups. An
     * item matches from the start of its name, of its initials (so Chambers of Xeric is also found as cox) or, for
     * each typed word, of one of its words. Items go ahead of the monsters unless the first monster matches more
     * closely (exact, then from the start), so typing blood picks Blood Moon over Theatre of Blood.
     */
    List<Object> matches(int limit){
        String query = searchField.getText().trim().toLowerCase(Locale.ROOT);
        List<MonsterGroup> monsters = data == null ? List.of() : data.searchMonsterGroups(query,
            limit, bossesButton.isSelected());
        if(query.isEmpty() || extensionTargets.isEmpty()) return new ArrayList<>(monsters);
        int best = 3;
        if(!monsters.isEmpty()){
            var group = monsters.get(0);
            best = rank(group.getName(), query);
            for(var variant : group.getVariants()) best = Math.min(best, rank(variant.getName(), query));
        }
        var first = new ArrayList<Object>();
        var after = new ArrayList<Object>();
        for(String target : extensionTargets){
            String name = target.toLowerCase(Locale.ROOT);
            int rank = name.replaceAll("\\s*(\\S)\\S*", "$1").startsWith(query) ? 1 : rank(name, query);
            if(rank == 2 && !(query.matches(".*\\w.*") && Arrays.stream(query.split("\\W+")).allMatch(word ->
                Arrays.stream(name.split("\\W+")).anyMatch(part -> part.startsWith(word))))) continue;
            (rank <= best ? first : after).add(target);
        }
        first.addAll(monsters);
        first.addAll(after);
        return first;
    }

    /** 0 for an exact name, 1 for one starting with the text, 2 otherwise. */
    private static int rank(String name, String query){
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals(query) ? 0 : lower.startsWith(query) ? 1 : 2;
    }

    private void showVersions(MonsterGroup group, Summary monster){
        boolean previous = syncing;
        syncing = true;
        try {
            if(group != selectedGroup){
                selectedGroup = group;
                versionBox.setModel(group == null ? new DefaultComboBoxModel<>()
                    : new DefaultComboBoxModel<>(group.getVariants().toArray()));
                if(extension.isVisible()) full(false);
            }
            if(!extension.isVisible()) versionBox.setSelectedItem(monster);
            versionRow.setVisible(versionBox.getItemCount() > 1);
            showPhases(monster);
        } finally {
            syncing = previous;
        }
    }

    /**
     * Offer the temporary boss states that apply to the target. The saved phase is shown when it applies;
     * otherwise Standard is shown and the saved choice is kept for the boss it names. Called while syncing.
     */
    private void showPhases(Summary monster){
        var phases = new DefaultComboBoxModel<Phase>();
        phases.addElement(Phase.STANDARD);
        if(monster != null){
            Monster target = FightOptionsPanel.targetOf(monster);
            for(Phase phase : Phase.values()){
                if(phase != Phase.STANDARD && EncounterPhases.applies(target, phase))
                    phases.addElement(phase);
            }
        }
        phaseBox.setModel(phases);
        Phase saved = config.encounterPhase();
        phaseBox.setSelectedItem(phases.getIndexOf(saved) >= 0 ? saved : Phase.STANDARD);
        phaseRow.setVisible(phases.getSize() > 1 && !extension.isVisible());
    }

    /**
     * A search started. The previous results and the bank layout stay as they are until the new results
     * replace them, so the sidebar doesn't empty and an open gear layout isn't dropped while searching.
     */
    public void showSearching(Summary monster){
        showStatus("Searching setups for " + monster.getDisplayName() + "...");
        progress.setValue(0);
        progressRow.setVisible(true);
    }

    /** Advance the running search's bar; updates from different search threads may arrive out of order. */
    public void showProgress(int percent){ progress.setValue(Math.max(progress.getValue(), percent)); }

    /** Clear recommendations when the search or account they belong to is no longer current. */
    public void clearResults(String message){
        progressRow.setVisible(false);
        showAssumptions("", null);
        plugin.setBankHighlightedSetup(null);
        showStatus(message);
        resultsPanel.removeAll();
        resultView = null;
        redraw(resultsPanel);
    }

    /** One line per lock the search couldn't apply; locked slots are otherwise marked in the equipment grid. */
    private static List<String> blockedLocks(SearchResults found){
        return found.getLocks().stream().filter(LockStatus::isBlocking)
            .map(lock -> lock.getSlot().getDisplayName() + " lock can't be used: "
                + lock.getProblem() + ". Remove it under Gear.")
            .collect(Collectors.toList());
    }

    /** Shows the current setup's supplies again after Kills per trip or food filling changed, without searching. */
    public void refreshSupplies(){
        if(resultView != null) resultView.refreshSupplies();
    }

    /** The shown results' Best in slot comparison: each style's setups in a plain Best in slot search. */
    public void showBestInSlot(Map<Style.Type, List<Setup>> best, Function<Style.Type, Optimizer> calculators){
        if(resultView != null)
            resultView.compareWith(best, noGeBox.isVisible() && noGeBox.isSelected(), calculators);
    }

    /** Replace the previous results; the new best setup takes over the bank layout in place. */
    public void showResults(SearchResults found){
        progressRow.setVisible(false);
        boolean empty = found.isEmpty();
        if(empty) plugin.setBankHighlightedSetup(null);
        resultsPanel.removeAll();

        String status = empty ? "No usable setup found." : targetSummary(found);
        var locks = blockedLocks(found);
        if(!locks.isEmpty()){
            String message = locks.size() == 1 ? escape(locks.get(0)) : "Multiple locks cannot be used. See Search details.";
            status += empty ? " " + message : "<br><font color='#FF6B6B'>" + message + "</font>";
        } else if(empty){
            status += config.mode() == SearchMode.OWNED_ONLY && !plugin.getOwnedItems().isBankKnown()
                ? " Open your bank once so the plugin can see what you own."
                : config.mode() == SearchMode.INVENTORY_ONLY
                ? " Only your inventory and worn equipment are used; withdraw gear or change the mode."
                : " Check locks, excluded items"
                + (config.excludedSpellbooks().isEmpty() && SpellFilter.parse(config.blockedSpells(),
                    config.forcedSpells()).isEmpty()
                    ? "" : ", spell rules") + " and style / experience filters.";
        }
        String levels = found.isAssumedLevels() ? "Not logged in: assuming 99 in all combat stats."
            : found.isRememberedLevels() ? "Not logged in: using the levels last seen on this account." : "";
        var issues = new ArrayList<>(new LinkedHashSet<>(found.getWarnings()));
        if(!levels.isEmpty()){
            if(empty) issues.add(levels);
            else status += "<br>" + levels;
        }
        setStatus(status, empty);

        warnings = null;
        if(!empty && !issues.isEmpty()){
            warnings = small(issues.size() == 1 ? lines(issues) : html(issues.size() + " warnings. See Search details."),
                color("warning"));
            warnings.setName("assumptionWarnings");
            resultsPanel.add(left(warnings));
            resultsPanel.add(spacer(4));
        }
        resultView = null;
        if(!empty){
            var picks = new SetupPicks(plugin, found.getMonster());
            resultView = new ResultView(found, plugin, itemManager, sprites, skillIcons, config.ammoCount(),
                pickedStyle != null ? pickedStyle : picks.latest, picks.weapons, (style, id) -> {
                    pickedStyle = style;
                    if(id != null) picks.save(style, id);
                });
            resultsPanel.add(left(resultView));
        }
        // This search's own details; how the plugin works belongs to the guide and hover text.
        var detailLines = new ArrayList<String>();
        if(locks.size() > 1) detailLines.addAll(locks);
        if(empty || issues.size() > 1) detailLines.addAll(issues);
        detailLines.addAll(found.getNotes());
        if(!detailLines.isEmpty()){
            JPanel details = darkPanel(new BorderLayout());
            JLabel notes = small(lines(detailLines), empty ? ERROR_COLOR : ColorScheme.LIGHT_GRAY_COLOR);
            notes.setName("searchDetails");
            var toggle = disclosure("Search details", notes, resultsPanel);
            toggle.setFocusable(false);
            details.add(toggle, NORTH);
            details.add(notes);
            resultsPanel.add(left(details));
        }
        redraw(resultsPanel);
    }

    /** Wrapped text, one escaped line each. */
    private static String lines(List<String> lines){
        return html(lines.stream().map(PanelParts::escape).collect(Collectors.joining("<br>")));
    }

    /** Raid party scaling, when the target has any, and the Defence the setups were ranked against. */
    private static String targetSummary(SearchResults found){
        int defence = found.getMonster().getDefenceLevel();
        String line = "Defence: <b>" + defence + "</b>"
            + (defence == found.getBaseDefence() ? "" : " (" + found.getBaseDefence() + " before drains)");
        return found.getRaidScaling() == null ? line : escape(found.getRaidScaling()) + "<br>" + line;
    }

    /** Owned items or their recorded storage locations changed. */
    public void onManualOwnedChanged(){
        updateOwnedStatus();
        constraints.refreshOwned();
    }

    public void updateOwnedStatus(){
        // Only the missing bank needs a standing prompt.
        var owned = plugin.getOwnedItems();
        boolean known = owned.isBankKnown();
        bankHint.setText(known ? "" : html(owned.isStorageConnected()
            ? "Other storage connected. Open your bank once to include bank items."
            : "Open your bank once to use your owned items."));
        bankHint.setVisible(!known);
        boolean any = owned.anyKnown();
        useGpButton.setEnabled(any);
        useGpButton.setToolTipText(!any ? "No items seen yet; log in first"
            : known ? "Set the budget to your coins and platinum tokens" : "Bank coins count once you open your bank");
        // Equipped markers are read when painted, so equipping an item updates the shown setup.
        resultsPanel.repaint();
    }

    /** Shows the panel in the current {@link Theme}: buttons are re-styled and the result boxes rebuilt. */
    public void applyTheme(){
        restyle(this);
        tour.relabel();
        statusLabel.setForeground(statusError ? ERROR_COLOR : color("muted"));
        if(warnings != null) warnings.setForeground(color("warning"));
        refreshSupplies();
        revalidate();
        repaint();
    }

    public void syncFromConfig(){
        syncing = true;
        try {
            modeBox.setSelectedItem(config.mode());
            (config.bossesOnly() ? bossesButton : allButton).setSelected(true);
            filterBadge.setVisible(config.bossesOnly());
            showPhases(selected);
            budgetField.setText(config.budget());
            noGeBox.setSelected(config.noGe());
            tradeableBox.setSelected(config.tradeableOnly());
            fight.refresh();
            settingsPanel.refresh();
            updateBudgetEnabled();
            constraints.refresh();
            searchField.setToolTipText(config.bossesOnly() ? "Searching bosses only" : "Search all monsters");
        } finally {
            syncing = false;
        }
    }

    private void updateBudgetEnabled(){
        boolean budget = modeBox.getSelectedItem() == SearchMode.BUDGET;
        budgetField.setEnabled(budget);
        budgetRow.setVisible(budget);
        updateNoGe();
    }

    /**
     * No GE shows only where the search buys and while Field Guide, which knows the shops this account can buy from
     * and at what price, is on and has answered.
     */
    public void updateNoGe(){
        var mode = (SearchMode) modeBox.getSelectedItem();
        noGeBox.setVisible(plugin.hasShopAccess() && !mode.isHeldOnly());
        // No GE already limits Best in slot to what shops sell.
        tradeableBox.setVisible(mode == SearchMode.UNLIMITED && !(noGeBox.isVisible() && noGeBox.isSelected()));
        noGeBox.revalidate();
    }

    /** Apply a changed persistent search filter without rerunning the equipment calculation. */
    public void refreshSearchFilter(){
        syncFromConfig();
        updateSuggestions();
    }

    private void commitBudget(){
        String text = budgetField.getText();
        long gp = Budget.parse(text);
        if(gp < 0){
            budgetField.setText(config.budget());
            budgetError.setText(html("\"" + escape(text.trim()) + "\" isn't an amount. Use gp, or k / m / b such as"
                + " 750k, 50m or 1.2b. Kept " + escape(config.budget()) + "."));
            budgetError.setVisible(true);
            revalidate();
            return;
        }
        if(budgetError.isVisible()){
            budgetError.setVisible(false);
            revalidate();
        }
        String normalised = Budget.format(gp);
        budgetField.setText(normalised);
        if(!normalised.equals(config.budget())) plugin.setConfig(BUDGET_KEY, normalised);
    }

    private void updateSuggestions(){
        suggestions.removeAll();
        String query = searchField.getText();
        var matches = matches(MAX_SUGGESTIONS);
        for(Object match : matches){
            // One of the extension's own search items, or a monster group.
            String target = match instanceof String ? (String) match : null;
            suggestions.add(target != null ? matchRow(named(targetPictures.get(target)), target, color("boss"),
                () -> selectTarget(target)) : suggestionRow((MonsterGroup) match));
        }
        boolean none = data != null && matches.isEmpty() && !query.trim().isEmpty();
        if(none){
            boolean hiddenByFilter = hiddenByFilter();
            noMatches.setText(html(noMatchesMessage(hiddenByFilter, selected == null ? null : selected.getDisplayName())));
            noMatches.setToolTipText(hiddenByFilter ? "Click to search all monsters" : null);
        }
        noMatches.setVisible(none);
        outlineList(suggestions);
        redraw(suggestions);
        revalidate();
    }

    /** Whether only the Bosses filter hides the typed text's matches. */
    private boolean hiddenByFilter(){
        return bossesButton.isSelected() && data != null && !data.searchMonsterGroups(searchField.getText(), 1, false).isEmpty();
    }

    static String noMatchesMessage(boolean hiddenByFilter, String target){
        String message = hiddenByFilter ? "No bosses match. <u>Search all monsters</u> instead."
            : "No matching monsters.";
        return target == null ? message : message + " Still targeting <b>" + escape(target) + "</b>.";
    }

    /** Draws the monsters' pictures for the search and the Version picker. */
    public void setIcons(BiFunction<Summary, Runnable, Image> icons){ this.icons = icons; }

    /** Hand an extension the picture of the bundled monster of this name, now or once it is drawn. */
    public void picture(String monster, Consumer<Image> to){ picture(named(monster), to); }

    private void picture(Summary monster, Consumer<Image> to){
        Image drawn = icons.apply(monster, () -> to.accept(icons.apply(monster, null)));
        if(drawn != null) to.accept(drawn);
    }

    private Summary named(String monster){
        return data == null || monster == null ? null
            : data.getMonsters().stream().filter(m -> m.getName().equalsIgnoreCase(monster)).findFirst().orElse(null);
    }

    /** A monster's picture for the start of a row, empty until it is drawn or for good if it has none. */
    private JLabel picture(Summary monster){
        var label = new JLabel(NO_PICTURE);
        label.setName("picture");
        picture(monster, drawn -> label.setIcon(new ImageIcon(drawn)));
        return label;
    }

    /** A search match: the pictured monster's picture, then the name in this colour; clicking it picks it. */
    private JPanel matchRow(Summary pictured, String name, Color color, Runnable pick){
        var row = new JPanel(new BorderLayout(6, 0));
        row.setBackground(WELL);
        row.setBorder(new EmptyBorder(3, 6, 3, 6));
        row.add(picture(pictured), WEST);
        row.add(small(html(escape(name)), color));
        onClick(row, pick);
        hover(row, () -> color("rowHover"), () -> color("well"));
        return row;
    }

    private JPanel suggestionRow(MonsterGroup group){
        JPanel row = matchRow(group.getPrimary(), group.getDisplayName(), group.isBoss() ? color("boss") : Color.WHITE,
            () -> select(group, group.getPrimary(), true));
        int min = group.getMinCombatLevel(), max = group.getMaxCombatLevel();
        row.add(caption(min == max ? String.valueOf(min) : min + "-" + max), EAST);
        int versions = group.getVariants().size();
        if(versions > 1) row.setToolTipText(versions + " versions; pick one after selecting");
        return row;
    }

    // ------------------------------------------------------------ helpers

    /** A view's body with a list floating over it under one of its rows, covering what is below instead of pushing it down. */
    private static final class Floated extends JPanel {
        private final JComponent body, anchor, list;

        private Floated(JComponent body, JComponent anchor, JComponent list){
            super(null);
            this.body = body;
            this.anchor = anchor;
            this.list = list;
            setOpaque(false);
            add(list);
            add(body);
        }

        /** The list overlaps the body, so the body can't be painted as if nothing covered it. */
        @Override public boolean isOptimizedDrawingEnabled(){ return false; }

        /** The body's size, or enough to show all of the list where the body ends sooner. */
        @Override public Dimension getPreferredSize(){
            Dimension size = body.getPreferredSize();
            int listed = list.getPreferredSize().height;
            return new Dimension(size.width, listed == 0 ? size.height
                : Math.max(size.height, anchor.getY() + anchor.getHeight() + listed));
        }

        @Override public void doLayout(){
            body.setBounds(0, 0, getWidth(), getHeight());
            body.doLayout();
            list.setBounds(anchor.getX(), anchor.getY() + anchor.getHeight(), anchor.getWidth(), list.getPreferredSize().height);
        }
    }

    /** Keep wide controls from expanding the view beyond the sidebar's visible width. */
    private static final class SidebarContent extends JPanel implements Scrollable {
        private SidebarContent(){ super(new BorderLayout()); }

        @Override public Dimension getPreferredScrollableViewportSize(){ return getPreferredSize(); }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction){ return 16; }

        @Override public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction){
            return Math.max(16, visibleRect.height - 16);
        }

        @Override public boolean getScrollableTracksViewportWidth(){ return true; }

        @Override public boolean getScrollableTracksViewportHeight(){ return false; }
    }

    /** Runs {@code commit} when Enter is pressed in the field or it loses the keyboard. */
    static void onCommit(JTextField field, Runnable commit){
        field.addActionListener(e -> commit.run());
        field.addFocusListener(new FocusAdapter(){
            @Override public void focusLost(FocusEvent e){ commit.run(); }
        });
    }

    /** A check box in the small white font, on whatever holds it. */
    static void smallCheckBox(JCheckBox box){
        checkBox(box);
        box.setOpaque(false);
        box.setForeground(Color.WHITE);
        box.setFont(FontManager.getRunescapeSmallFont());
    }

    private static JPanel spacer(int height){ return strut(darkPanel(new FlowLayout()), height); }

    static String html(String body){ return PanelParts.html(body, HTML_WIDTH); }

    /** A small crossed-swords icon for the sidebar. */
    public static BufferedImage createNavIcon(){
        return ImageUtil.loadImageResource(Sidebar.class, "/com/bestgearsetup/nav-icon.png");
    }
}
