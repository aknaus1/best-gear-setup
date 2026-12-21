package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import java.awt.*;
import java.util.*;
import java.util.function.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.config.*;
import net.runelite.client.ui.FontManager;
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
    private final Map<String, Function<Options, Object>> settings = new LinkedHashMap<>();
    private final Map<String, JComponent> controls = new HashMap<>();
    /** Each control's shown value, and how it shows a saved one. */
    private final Map<String, Supplier<Object>> reads = new HashMap<>();
    private final Map<String, Consumer<Object>> shows = new HashMap<>();
    /** Each dimmed row's own hover, to put back when it applies again. */
    private final Map<String, String> tips = new HashMap<>();
    private final Map<String, JPanel> rows = new HashMap<>();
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
    JPanel add(String key){
        Function<Options, Object> getter = ConfigSettings.getter(key);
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
            row = PanelParts.left(box);
            row.setOpaque(false);
        } else if(type instanceof Class && ((Class<?>) type).isEnum()){
            JComboBox<Object> choice = new JComboBox<>(((Class<?>) type).getEnumConstants());
            Controls.field(choice);
            choice.addActionListener(e -> save(item, choice.getSelectedItem()));
            read = choice::getSelectedItem;
            show = choice::setSelectedItem;
            control = choice;
            row = captioned(item, choice);
        } else if(type == String.class){
            var field = new JTextField();
            Controls.field(field);
            Sidebar.onCommit(field, () -> {
                if(!field.getText().equals(getter.apply(config))) save(item, field.getText());
            });
            read = field::getText;
            show = value -> field.setText((String) value);
            control = field;
            row = captioned(item, field);
        } else if(type == Color.class){
            var swatch = new ColorJButton("", Color.BLACK);
            swatch.setFocusable(false);
            swatch.setFont(FontManager.getRunescapeSmallFont());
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
        settings.put(key, getter);
        controls.put(key, control);
        reads.put(key, read);
        shows.put(key, show);
        rows.put(key, row);
        return row;
    }

    /**
     * Dims a row that doesn't apply to this search, and its hover says why ({@code reason}); null brings it back with its
     * own hover. Dimmed rows stay in view, so options never come and go, and they don't count as changed.
     */
    void dim(String key, String reason){
        var control = control(key);
        if(!tips.containsKey(key)) tips.put(key, control.getToolTipText());
        enable(rows.get(key), reason == null);
        control.setToolTipText(reason == null ? tips.get(key) : reason);
        rows.get(key).setToolTipText(reason);
    }

    private static void enable(Component c, boolean on){
        c.setEnabled(on);
        if(c instanceof Container)
            for(Component child : ((Container) c).getComponents()) enable(child, on);
    }

    JComponent control(String key){
        var control = controls.get(key);
        if(control == null) throw new IllegalStateException("Missing setting " + key);
        return control;
    }

    boolean selected(String key){ return ((JCheckBox) control(key)).isSelected(); }

    /**
     * Count enabled settings changed from their defaults, including rows hidden by a search or a collapsed card.
     * The target disables settings it forces or doesn't use.
     */
    int changed(Container within){
        return (int) settings.keySet().stream().filter(key -> control(key).isEnabled()
            && SwingUtilities.isDescendingFrom(rows.get(key), within)
            && !Objects.equals(reads.get(key).get(), settings.get(key).apply(DEFAULTS))).count();
    }

    /** The saved values under {@code within} that differ from their defaults, whatever the target shows or forces. */
    String state(Container within){
        ArrayList<String> changed = new ArrayList<>();
        settings.forEach((key, getter) -> {
            Object value = getter.apply(config);
            if(SwingUtilities.isDescendingFrom(rows.get(key), within) && !Objects.equals(value, getter.apply(DEFAULTS)))
                changed.add(key + "=" + value);
        });
        return Integer.toString(changed.hashCode(), 36);
    }

    /** Show the saved values without saving them again. */
    void refresh(){
        syncing = true;
        try {
            settings.forEach((key, getter) -> shows.get(key).accept(getter.apply(config)));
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

    /** A caption above a full-width control. */
    private static JPanel captioned(ConfigItem item, JComponent control){
        JPanel row = PanelParts.clearPanel(new BorderLayout(4, 2));
        JLabel label = Controls.caption(item.name());
        label.setLabelFor(control);
        row.add(label, BorderLayout.NORTH);
        row.add(control);
        return spaced(row);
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
        return spaced(row);
    }

    /** Check boxes carry their own padding; other rows get a matching gap above. */
    private static JPanel spaced(JPanel row){
        JPanel wrap = PanelParts.left(row);
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(3, 0, 1, 0));
        return wrap;
    }
}
