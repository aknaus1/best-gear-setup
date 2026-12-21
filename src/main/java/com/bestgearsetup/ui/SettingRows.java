package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import net.runelite.client.config.*;
import net.runelite.client.ui.components.ColorJButton;
import net.runelite.client.util.ColorUtil;

/**
 * Editor rows for config items. Names, descriptions, types, ranges and units come from the
 * {@link ConfigItem} annotations through RuneLite's config descriptor, so they are declared only once;
 * values are read through each setting's getter in {@link ConfigSettings}. Rows are transparent, so they take
 * the colour of the panel or card that holds them.
 */
final class SettingRows {
    /** Every setting at its declared default. */
    private static final Options DEFAULTS = new Options(){ };
    private final BestGearSetupPlugin plugin;
    private final Options config;
    private final Map<String, ConfigItemDescriptor> descriptors = new HashMap<>();
    /** One width for every spinner in a panel, so the column lines up whatever each one's maximum is. */
    private final int spinnerColumns;
    /** Runs after a change is saved, e.g. to show or hide dependent rows. */
    private final Runnable onChange;
    private final Map<String, Row> rows = new LinkedHashMap<>();

    /** Section order is also the order used by the stored hash of seen changes. */
    private final Map<SidebarSection, List<Row>> groups = new HashMap<>();

    /** A setting and its editor. The declared default is constant for the life of the panel. */
    @lombok.RequiredArgsConstructor
    private static class Row {
        final String key;
        final Function<Options, Object> getter;
        final Object initial;
        final JPanel panel;
        final JComponent control;
        final Supplier<Object> read;
        final Consumer<Object> show;
        final String tip;
    }

    private boolean syncing;

    SettingRows(BestGearSetupPlugin plugin, Options config, Collection<ConfigItemDescriptor> items,
        int spinnerColumns, Runnable onChange){
        this.plugin = plugin;
        this.config = config;
        this.spinnerColumns = spinnerColumns;
        this.onChange = onChange;
        items.forEach(descriptor -> descriptors.put(descriptor.key(), descriptor));
    }

    /** Build the row editing this setting, named {@code key + "Row"}; its control is named after the key. */
    JPanel add(String key, SidebarSection section){
        var getter = ConfigSettings.getter(key);
        var descriptor = descriptors.get(key);
        if(descriptor == null) throw new IllegalStateException("Missing setting " + key);
        var item = descriptor.getItem();
        Object type = descriptor.getType();
        JComponent control;
        JPanel row;
        Supplier<Object> read;
        Consumer<Object> show;
        if(type == boolean.class){
            var box = new JCheckBox(item.name());
            Sidebar.smallCheckBox(box);
            box.addActionListener(e -> save(item, box.isSelected()));
            read = box::isSelected;
            show = value -> box.setSelected((boolean) value);
            control = box;
            row = Sidebar.transparent(box);
        } else if(type instanceof Class && ((Class<?>) type).isEnum()){
            var choice = new JComboBox<>(((Class<?>) type).getEnumConstants());
            Controls.field(choice);
            choice.addActionListener(e -> save(item, choice.getSelectedItem()));
            read = choice::getSelectedItem;
            show = choice::setSelectedItem;
            control = choice;
            row = Sidebar.captioned(item.name(), choice, 3, 1);
        } else if(type == String.class){
            var field = new JTextField();
            Controls.field(field);
            Sidebar.onCommit(field, () -> {
                if(!field.getText().equals(getter.apply(config))) save(item, field.getText());
            });
            read = field::getText;
            show = value -> field.setText((String) value);
            control = field;
            row = Sidebar.captioned(item.name(), field, 3, 1);
        } else if(type == Color.class){
            var swatch = ThemeEditor.swatch();
            swatch.addActionListener(e -> plugin.pickColor(swatch, swatch.getColor(), item.name(),
                color -> showColor(swatch, color), color -> save(item, color)));
            read = swatch::getColor;
            show = value -> showColor(swatch, (Color) value);
            control = swatch;
            row = inline(item, descriptor, swatch);
        } else {
            boolean decimal = type == double.class;
            Range range = descriptor.getRange();
            int min = range == null ? 0 : range.min();
            int max = range == null ? Integer.MAX_VALUE : range.max();
            var spinner = new JSpinner(decimal ? new SpinnerNumberModel(0.0, min, max, 0.1)
                : new SpinnerNumberModel(min, min, max, 1));
            spinner.setEditor(new JSpinner.NumberEditor(spinner, decimal ? "0.0#" : "#"));
            ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setColumns(spinnerColumns);
            Controls.field(spinner);
            spinner.addChangeListener(e -> save(item, decimal ? spinner.getValue()
                : (Object) ((Number) spinner.getValue()).intValue()));
            read = spinner::getValue;
            show = spinner::setValue;
            control = spinner;
            row = inline(item, descriptor, spinner);
        }
        control.setName(item.keyName());
        control.setToolTipText(item.description());
        row.setName(key + "Row");
        var setting = new Row(key, getter, getter.apply(DEFAULTS), row, control, read, show, item.description());
        rows.put(key, setting);
        if(section != null) groups.computeIfAbsent(section, k -> new ArrayList<>()).add(setting);
        return row;
    }

    /**
     * Dims a row that doesn't apply to this search, and its hover says why ({@code reason}); null brings it back with its
     * own hover. Dimmed rows stay in view, so options never come and go, and they don't count as changed.
     */
    void dim(String key, String reason){
        Row row = row(key);
        enable(row.panel, reason == null);
        row.control.setToolTipText(reason == null ? row.tip : reason);
        row.panel.setToolTipText(reason);
    }

    private static void enable(Component c, boolean on){
        c.setEnabled(on);
        if(c instanceof Container)
            for(Component child : ((Container) c).getComponents()) enable(child, on);
    }

    private Row row(String key){
        Row row = rows.get(key);
        if(row == null) throw new IllegalStateException("Missing setting " + key);
        return row;
    }

    JComponent control(String key){ return row(key).control; }

    boolean selected(String key){ return ((JCheckBox) control(key)).isSelected(); }

    /**
     * Count the enabled controls that differ from their defaults, even while hidden by search. The seen marker
     * uses the saved values instead, including disabled ones. Match List.hashCode without creating a list.
     */
    void summarise(SidebarSection section){
        int count = 0, hash = 1;
        for(Row row : groups.getOrDefault(section, List.of())){
            if(row.control.isEnabled() && !Objects.equals(row.read.get(), row.initial)) count++;
            Object value = row.getter.apply(config);
            if(!Objects.equals(value, row.initial)) hash = 31 * hash + (row.key + "=" + value).hashCode();
        }
        section.setSummary(count, Integer.toString(hash, 36));
    }

    /** Show the saved values without saving them again. */
    void refresh(){
        syncing = true;
        try {
            rows.values().forEach(row -> row.show.accept(row.getter.apply(config)));
        } finally {
            syncing = false;
        }
    }

    private void save(ConfigItem item, Object value){
        if(!syncing){
            plugin.setConfig(item.keyName(), value);
            onChange.run();
        }
    }

    private static void showColor(ColorJButton swatch, Color color){
        swatch.setColor(color);
        swatch.setText("#" + ColorUtil.colorToHexCode(color).toUpperCase(Locale.ROOT));
    }

    /** A label beside a compact control such as a spinner or color swatch. */
    private static JPanel inline(ConfigItem item, ConfigItemDescriptor descriptor, JComponent control){
        JPanel row = PanelParts.clearPanel(new BorderLayout(2, 0));
        Units units = descriptor.getUnits();
        JLabel label = PanelParts.small(units == null ? item.name() : item.name() + " ("
            + units.value().trim() + ")", Color.WHITE);
        label.setLabelFor(control);
        label.setToolTipText(item.description());
        row.add(label);
        row.add(control, BorderLayout.EAST);
        return Sidebar.padded(row, 3, 1);
    }
}
