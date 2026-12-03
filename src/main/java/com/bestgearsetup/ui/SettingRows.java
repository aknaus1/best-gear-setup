package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.util.*;
import java.util.function.Function;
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
final class SettingRows
{
	/** Every setting at its declared default. */
	private static final Options DEFAULTS = new Options() { };
	private final BestGearSetupPlugin plugin;
	private final Options config;
	private final Map<String, ConfigItemDescriptor> descriptors = new HashMap<>();
	/** One width for every spinner in a panel, so the column lines up whatever each one's maximum is. */
	private final int spinnerColumns;
	/** Runs after a change is saved, e.g. to show or hide dependent rows. */
	private final Runnable onChange;
	private final Map<String, Function<Options, Object>> settings = new LinkedHashMap<>();
	private final Map<String, JComponent> controls = new HashMap<>();
	/** Each dimmed row's own hover, to put back when it applies again. */
	private final Map<String, String> tips = new HashMap<>();
	private final Map<String, JPanel> rows = new HashMap<>();
	private boolean syncing;

	SettingRows(BestGearSetupPlugin plugin, Options config, Collection<ConfigItemDescriptor> items,
		int spinnerColumns, Runnable onChange)
	{
		this.plugin = plugin;
		this.config = config;
		this.spinnerColumns = spinnerColumns;
		this.onChange = onChange;
		for (ConfigItemDescriptor descriptor : items)
		{
			descriptors.put(descriptor.key(), descriptor);
		}
	}

	/** Build the row editing this setting, named {@code key + "Row"}; its control is named after the key. */
	JPanel add(String key)
	{
		Function<Options, Object> getter = ConfigSettings.getter(key);
		ConfigItemDescriptor descriptor = descriptors.get(key);
		if (descriptor == null)
		{
			throw new IllegalStateException("Missing setting " + key);
		}
		ConfigItem item = descriptor.getItem();
		Object type = descriptor.getType();
		JComponent control;
		JPanel row;
		if (type == boolean.class)
		{
			JCheckBox box = new JCheckBox(item.name());
			Controls.checkBox(box);
			box.setOpaque(false);
			box.setForeground(Color.WHITE);
			box.setFont(FontManager.getRunescapeSmallFont());
			box.addActionListener(e -> save(item, box.isSelected()));
			control = box;
			row = Sidebar.left(box);
			row.setOpaque(false);
		}
		else if (type instanceof Class && ((Class<?>) type).isEnum())
		{
			JComboBox<Object> choice = new JComboBox<>(((Class<?>) type).getEnumConstants());
			Controls.field(choice);
			choice.addActionListener(e -> save(item, choice.getSelectedItem()));
			control = choice;
			row = captioned(item, choice);
		}
		else if (type == String.class)
		{
			JTextField field = new JTextField();
			Controls.field(field);
			Runnable commit = () ->
			{
				if (!field.getText().equals(getter.apply(config)))
				{
					save(item, field.getText());
				}
			};
			field.addActionListener(e -> commit.run());
			field.addFocusListener(new FocusAdapter()
			{
				@Override
				public void focusLost(FocusEvent e)
				{
					commit.run();
				}
			});
			control = field;
			row = captioned(item, field);
		}
		else if (type == Color.class)
		{
			ColorJButton swatch = new ColorJButton("", Color.BLACK);
			swatch.setFocusable(false);
			swatch.setFont(FontManager.getRunescapeSmallFont());
			swatch.addActionListener(e -> plugin.pickColor(swatch, swatch.getColor(), item.name(),
				color -> showColor(swatch, color), color -> save(item, color)));
			control = swatch;
			row = inline(item, descriptor, swatch);
		}
		else
		{
			boolean decimal = type == double.class;
			Range range = descriptor.getRange();
			int min = range == null ? 0 : range.min();
			int max = range == null ? Integer.MAX_VALUE : range.max();
			JSpinner spinner = new JSpinner(decimal ? new SpinnerNumberModel(0.0, min, max, 0.1)
				: new SpinnerNumberModel(min, min, max, 1));
			spinner.setEditor(new JSpinner.NumberEditor(spinner, decimal ? "0.0#" : "#"));
			((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setColumns(spinnerColumns);
			Controls.field(spinner);
			spinner.addChangeListener(e -> save(item, decimal ? spinner.getValue()
				: (Object) ((Number) spinner.getValue()).intValue()));
			control = spinner;
			row = inline(item, descriptor, spinner);
		}
		control.setName(item.keyName());
		control.setToolTipText(item.description());
		row.setName(key + "Row");
		settings.put(key, getter);
		controls.put(key, control);
		rows.put(key, row);
		return row;
	}

	JPanel row(String key)
	{
		return rows.get(key);
	}

	/**
	 * Dims a row that doesn't apply to this search, and its hover says why ({@code reason}); null brings it back with its
	 * own hover. Dimmed rows stay in view, so options never come and go, and they don't count as changed.
	 */
	void dim(String key, String reason)
	{
		JComponent control = control(key);
		if (!tips.containsKey(key))
			tips.put(key, control.getToolTipText());
		enable(rows.get(key), reason == null);
		control.setToolTipText(reason == null ? tips.get(key) : reason);
		rows.get(key).setToolTipText(reason);
	}

	private static void enable(Component c, boolean on)
	{
		c.setEnabled(on);
		if (c instanceof Container)
			for (Component child : ((Container) c).getComponents())
				enable(child, on);
	}

	JComponent control(String key)
	{
		JComponent control = controls.get(key);
		if (control == null)
		{
			throw new IllegalStateException("Missing setting " + key);
		}
		return control;
	}

	boolean selected(String key)
	{
		return ((JCheckBox) control(key)).isSelected();
	}

	/**
	 * How many rows under {@code within} show a value other than the setting's default. Rows hidden or dimmed for this target
	 * and controls the target forces (disabled) don't count; a collapsed card's rows do.
	 */
	int changed(Container within)
	{
		int count = 0;
		for (Map.Entry<String, Function<Options, Object>> entry : settings.entrySet())
		{
			JComponent control = control(entry.getKey());
			JPanel row = rows.get(entry.getKey());
			count += row.isVisible() && control.isEnabled() && SwingUtilities.isDescendingFrom(row, within)
				&& !Objects.equals(shown(control), entry.getValue().apply(DEFAULTS)) ? 1 : 0;
		}
		return count;
	}

	/** The saved values under {@code within} that differ from their defaults, whatever the target shows or forces. */
	String state(Container within)
	{
		ArrayList<String> changed = new ArrayList<>();
		settings.forEach((key, getter) ->
		{
			Object value = getter.apply(config);
			if (SwingUtilities.isDescendingFrom(rows.get(key), within) && !Objects.equals(value, getter.apply(DEFAULTS)))
			{
				changed.add(key + "=" + value);
			}
		});
		return Integer.toString(changed.hashCode(), 36);
	}

	private static Object shown(JComponent control)
	{
		return control instanceof JCheckBox ? (Object) ((JCheckBox) control).isSelected()
			: control instanceof JComboBox ? ((JComboBox<?>) control).getSelectedItem()
			: control instanceof JTextField ? ((JTextField) control).getText()
			: control instanceof ColorJButton ? ((ColorJButton) control).getColor()
			: ((JSpinner) control).getValue();
	}

	/** Show the saved values without saving them again. */
	void refresh()
	{
		syncing = true;
		try
		{
			for (Map.Entry<String, Function<Options, Object>> entry : settings.entrySet())
			{
				Object value = entry.getValue().apply(config);
				JComponent control = control(entry.getKey());
				if (control instanceof JCheckBox)
				{
					((JCheckBox) control).setSelected((boolean) value);
				}
				else if (control instanceof JComboBox)
				{
					((JComboBox<?>) control).setSelectedItem(value);
				}
				else if (control instanceof JTextField)
				{
					((JTextField) control).setText((String) value);
				}
				else if (control instanceof ColorJButton)
				{
					showColor((ColorJButton) control, (Color) value);
				}
				else
				{
					((JSpinner) control).setValue(value);
				}
			}
		}
		finally
		{
			syncing = false;
		}
	}

	private void save(ConfigItem item, Object value)
	{
		if (!syncing)
		{
			plugin.setConfig(item.keyName(), value);
			onChange.run();
		}
	}

	private static void showColor(ColorJButton swatch, Color color)
	{
		swatch.setColor(color);
		swatch.setText("#" + ColorUtil.colorToHexCode(color).toUpperCase(Locale.ROOT));
	}

	/** A caption above a full-width control. */
	private static JPanel captioned(ConfigItem item, JComponent control)
	{
		JPanel row = new JPanel(new BorderLayout(4, 2));
		row.setOpaque(false);
		JLabel label = Controls.caption(item.name());
		label.setLabelFor(control);
		row.add(label, BorderLayout.NORTH);
		row.add(control, BorderLayout.CENTER);
		return spaced(row);
	}

	/** A label beside a compact control such as a spinner or color swatch. */
	private static JPanel inline(ConfigItem item, ConfigItemDescriptor descriptor, JComponent control)
	{
		JPanel row = new JPanel(new BorderLayout(4, 0));
		row.setOpaque(false);
		Units units = descriptor.getUnits();
		JLabel label = new JLabel(units == null ? item.name() : item.name() + " (" + units.value().trim() + ")");
		label.setLabelFor(control);
		Sidebar.setSmall(label, Color.WHITE);
		label.setToolTipText(item.description());
		row.add(label, BorderLayout.CENTER);
		row.add(control, BorderLayout.EAST);
		return spaced(row);
	}

	/** Check boxes carry their own padding; other rows get a matching gap above. */
	private static JPanel spaced(JPanel row)
	{
		JPanel wrap = Sidebar.left(row);
		wrap.setOpaque(false);
		wrap.setBorder(new EmptyBorder(3, 0, 1, 0));
		return wrap;
	}
}
