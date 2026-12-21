package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import java.awt.font.TextAttribute;
import java.util.*;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.config.*;
import net.runelite.client.ui.components.IconTextField;

/**
 * The plugin's persistent preferences, grouped into the sections RuneLite's configuration page uses and
 * saved to the same keys, so a change in either place shows in both.
 */
class SettingsPanel extends JPanel {
    /** Wide enough for the largest maximum shown here (100,000 ammo). */
    private static final int SPINNER_COLUMNS = 6;

    private final SettingRows settingRows;
    private final ThemeEditor themeEditor;
    private final IconTextField search = new IconTextField();
    private final JLabel noMatches = new JLabel("No matching settings");
    private final Map<JComponent, String> searchableRows = new LinkedHashMap<>();
    private final Map<SidebarSection, Boolean> expandedBeforeSearch = new LinkedHashMap<>();
    private boolean searching;
    /** Each card's heading counts its changed settings; the total marks the Settings button. */
    final SidebarSection.Accordion accordion = new SidebarSection.Accordion(false);

    SettingsPanel(BestGearSetupPlugin plugin, Options config, ConfigDescriptor descriptor){
        PanelParts.column(this);
        search.setName("settingsSearch");
        search.getAccessibleContext().setAccessibleName("Search settings");
        add(PanelParts.left(search));
        settingRows = new SettingRows(plugin, config, descriptor.getItems(), SPINNER_COLUMNS, this::summarise);
        List<ConfigItemDescriptor> shown = descriptor.getItems().stream().filter(item -> !item.getItem().hidden())
            .sorted(Comparator.comparingInt(ConfigItemDescriptor::position)).collect(Collectors.toList());

        for(var item : shown){
            if(item.getItem().section().isEmpty()) add(searchableRow(item, ""));
        }
        // One section open at a time, as in the Fight editor, keeps the list short enough to scan.
        List<ConfigSectionDescriptor> sections = descriptor.getSections().stream()
            .sorted(Comparator.comparingInt(ConfigSectionDescriptor::position)).collect(Collectors.toList());
        SidebarSection first = null;
        for(var section : sections){
            var group = accordion.create(section.key(), section.name());
            group.setToolTip(section.getSection().description());
            for(var item : shown){
                if(item.getItem().section().equals(section.key()))
                    group.getContent().add(searchableRow(item, section.name()));
            }
            if(group.getContent().getComponentCount() > 0){
                add(PanelParts.left(group));
                expandedBeforeSearch.put(group, false);
                first = first == null ? group : first;
            }
        }
        var custom = accordion.create("themeEditor", "Custom theme");
        custom.setToolTip("Make, export and import your own theme");
        themeEditor = new ThemeEditor(plugin, config);
        custom.getContent().add(themeEditor);
        searchableRows.put(themeEditor, "custom theme make export import your own theme");
        expandedBeforeSearch.put(custom, false);
        add(PanelParts.left(custom));
        noMatches.setName("settingsNoMatches");
        noMatches.setVisible(false);
        add(noMatches);
        if(first != null) first.setExpanded(true);

        // Underlined with a hand cursor, so the quiet text reads as a link before it is hovered.
        JButton runeLite = new JButton("Open in RuneLite settings");
        runeLite.setName("openRuneLiteSettings");
        Controls.ghost(runeLite);
        runeLite.setFont(runeLite.getFont().deriveFont(Map.of(TextAttribute.UNDERLINE,
            TextAttribute.UNDERLINE_ON)));
        PanelParts.hand(runeLite);
        runeLite.setToolTipText("Same settings on RuneLite's config page, with reset");
        runeLite.addActionListener(e -> plugin.openConfiguration());
        JPanel link = PanelParts.left(runeLite);
        link.setBorder(new EmptyBorder(6, 0, 0, 0));
        add(link);
        Controls.search(search, 0, "Search settings", this::filter);
        refresh();
    }

    private JPanel searchableRow(ConfigItemDescriptor item, String section){
        JPanel row = settingRows.add(item.key());
        searchableRows.put(row, (item.name() + " " + item.getItem().description() + " " + section)
            .toLowerCase(Locale.ROOT));
        return row;
    }

    private void filter(){
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        boolean filtering = !query.isEmpty();
        if(!searching && !filtering) return;
        if(!searching)
            expandedBeforeSearch.replaceAll((group, expanded) -> group.getContent().isVisible());
        searching = filtering;
        accordion.setFiltering(true);
        var words = query.split("\\s+");
        searchableRows.forEach((row, text) -> row.setVisible(Arrays.stream(words).allMatch(text::contains)));
        expandedBeforeSearch.forEach((group, expanded) -> {
            boolean matches = Arrays.stream(group.getContent().getComponents()).anyMatch(java.awt.Component::isVisible);
            group.setVisible(matches);
            group.setExpanded(filtering ? matches : expanded);
        });
        accordion.setFiltering(filtering);
        noMatches.setVisible(filtering && searchableRows.keySet().stream().noneMatch(JComponent::isVisible));
        revalidate();
        repaint();
    }

    /** Show the saved values; called when configuration changes anywhere. */
    void refresh(){
        settingRows.refresh();
        themeEditor.refresh();
        summarise();
    }

    private void summarise(){ accordion.summarise(settingRows); }
}
