package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.data.Budget;
import java.awt.*;
import java.text.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.text.NumberFormatter;
import net.runelite.client.config.*;
import static com.bestgearsetup.ui.ThemeEditor.showColor;

/**
 * Editor rows use RuneLite's types, ranges and units. Labels and tips come from the config descriptor
 * for visible settings and from the Assumptions cards for settings hidden from RuneLite's editor.
 * Values are read through each setting's getter in {@link ConfigSettings}. Rows are transparent, so they take
 * the colour of the panel or card that holds them.
 */
final class SettingRows {

/** Every setting at its declared default. */
private static final Options DEFAULTS=new Options(){ };
private final BestGearSetupPlugin plugin;
private final Options config;
private final Map<String,ConfigItemDescriptor> descriptors=new HashMap<>();
/** One width for every spinner in a panel, so the column lines up whatever each one's maximum is. */
private final int spinnerColumns;
/** Runs after a change is saved, e.g. to show or hide dependent rows. */
private final Runnable onChange;
private final Map<String,Row> rows=new LinkedHashMap<>();

/** Section order is also the order used by the stored hash of seen changes. */
private final Map<SidebarSection,List<Row>> groups=new HashMap<>();

/** A setting and its editor. The declared default is constant for the life of the panel. */
@lombok.RequiredArgsConstructor
private static class Row {
	final String key;
	final Function<Options,Object> getter;
	final Object initial;
	final JPanel panel;
	final JComponent control;
	final Supplier<Object> read;
	final Consumer<Object> show;
	final String tip;
}

private boolean syncing;

SettingRows(BestGearSetupPlugin plugin,Options config,Collection<ConfigItemDescriptor> items,
	int spinnerColumns,Runnable onChange){
	this.plugin=plugin;
	this.config=config;
	this.spinnerColumns=spinnerColumns;
	this.onChange=onChange;
	items.forEach(descriptor -> descriptors.put(descriptor.key(),descriptor));
}

/** Build the row editing this setting, named {@code key + "Row"}; its control is named after the key. */
JPanel add(String key,SidebarSection section){
	var item=descriptor(key).getItem();
	return add(key,section,item.name(),item.description());
}

private ConfigItemDescriptor descriptor(String key){
	var descriptor=descriptors.get(key);
	if(descriptor==null) throw new IllegalStateException("Missing setting "+key);
	return descriptor;
}

JPanel add(String key,SidebarSection section,String name,String tip){
	var getter=ConfigSettings.getter(key);
	var descriptor=descriptor(key);
	Object type=descriptor.getType();
	JComponent control;
	JPanel row;
	Supplier<Object> read;
	Consumer<Object> show;
	if(type==boolean.class){
		var box=new JCheckBox(name);
		Sidebar.smallCheckBox(box);
		box.addActionListener(e -> save(key,box.isSelected()));
		read=box::isSelected;
		show=value -> box.setSelected((boolean) value);
		control=box;
		row=Sidebar.transparent(box);
	} else if(type instanceof Class && ((Class<?>) type).isEnum()){
		var choice=new JComboBox<>(((Class<?>) type).getEnumConstants());
		Controls.field(choice);
		choice.addActionListener(e -> save(key,choice.getSelectedItem()));
		read=choice::getSelectedItem;
		show=choice::setSelectedItem;
		control=choice;
		row=Sidebar.captioned(name,choice,3,1);
	} else if(type==String.class){
		// Every text setting here is a GP amount. One that can't be read stays as typed, with the reason under it;
		// a cleared box goes back to the setting's default.
		var field=new JTextField();
		Controls.field(field);
		var error=PanelParts.small("Not an amount. Try 500k or 5m.",Sidebar.ERROR_COLOR);
		error.setVisible(false);
		Sidebar.onCommit(field,() -> {
			var text=field.getText().isBlank() ? (String) getter.apply(DEFAULTS) : field.getText().trim();
			error.setVisible(Budget.parse(text)<0);
			if(error.isVisible()) return;
			field.setText(text);
			if(!text.equals(getter.apply(config))) save(key,text);
		});
		read=field::getText;
		show=value -> {
			field.setText((String) value);
			error.setVisible(false);
		};
		control=field;
		row=Sidebar.captioned(name,field,3,1);
		row.add(error,BorderLayout.SOUTH);
	} else if(type==Color.class){
		var chip=ThemeEditor.swatch();
		chip.addActionListener(e -> plugin.pickColor(chip,chip.getColor(),name,
			color -> showColor(chip,color),color -> save(key,color)));
		read=chip::getColor;
		show=value -> showColor(chip,(Color) value);
		control=chip;
		row=inline(name,tip,descriptor,chip);
	} else {
		boolean decimal=type==double.class;
		var range=descriptor.getRange();
		int min=range==null ? 0 : range.min();
		int max=range==null ? Integer.MAX_VALUE : range.max();
		var pattern=decimal ? "0.0#" : "#";
		var spinner=new JSpinner(decimal ? new SpinnerNumberModel(0.0,min,max,0.1)
			: new SpinnerNumberModel(min,min,max,1));
		var editor=new JSpinner.NumberEditor(spinner,pattern);
		spinner.setEditor(editor);
		var text=editor.getTextField();
		text.setColumns(spinnerColumns);
		// Read to the end or not at all: the stock format takes the leading number of "1,000" or "50k" and saves that.
		// A whole-number box stops at a decimal point, and a number outside the row's range is no number either.
		var strict=new DecimalFormat(pattern){
			@Override public Number parse(String typed,ParsePosition at){
				var number=super.parse(typed,at);
				// Checked here: the editor narrows to an int before its own range check, and not-a-number passes neither bound.
				if(number==null || at.getIndex()<typed.length()
					|| !(number.doubleValue()>=min && number.doubleValue()<=max)) at.setIndex(0);
				return number;
			}
		};
		strict.setParseIntegerOnly(!decimal);
		((NumberFormatter) text.getFormatter()).setFormat(strict);
		Controls.field(spinner);
		spinner.addChangeListener(e -> save(key,decimal ? spinner.getValue()
			: (Object) ((Number) spinner.getValue()).intValue()));
		read=spinner::getValue;
		show=spinner::setValue;
		control=spinner;
		row=inline(name,tip,descriptor,spinner);
	}
	control.setName(key);
	control.setToolTipText(tip);
	row.setName(key+"Row");
	var setting=new Row(key,getter,getter.apply(DEFAULTS),row,control,read,show,tip);
	rows.put(key,setting);
	if(section!=null) groups.computeIfAbsent(section,k -> new ArrayList<>()).add(setting);
	return row;
}

/**
 * Dims a row that doesn't apply to this search, and its hover says why ({@code reason}); null brings it back with its
 * own hover. Dimmed rows stay in view, so options never come and go, and they don't count as changed.
 */
void dim(String key,String reason){
	Row row=row(key);
	enable(row.panel,reason==null);
	row.control.setToolTipText(reason==null ? row.tip : reason);
	row.panel.setToolTipText(reason);
}

private static void enable(Component c,boolean on){
	c.setEnabled(on);
	if(c instanceof Container)
		for(Component child : ((Container) c).getComponents()) enable(child,on);
}

private Row row(String key){
	Row row=rows.get(key);
	if(row==null) throw new IllegalStateException("Missing setting "+key);
	return row;
}

JComponent control(String key){return row(key).control;}

boolean selected(String key){return ((JCheckBox) control(key)).isSelected();}

/**
 * Count the enabled controls that differ from their defaults, even while hidden by search. The seen marker
 * uses the saved values instead, including disabled ones. Match List.hashCode without creating a list.
 */
void summarise(SidebarSection section){
	int count=0, hash=1;
	for(Row row : groups.getOrDefault(section,List.of())){
		if(row.control.isEnabled() && !Objects.equals(row.read.get(),row.initial)) count++;
		Object value=row.getter.apply(config);
		if(!Objects.equals(value,row.initial)) hash=31*hash+(row.key+"="+value).hashCode();
	}
	section.setSummary(count,Integer.toString(hash,36));
}

/** Show the saved values without saving them again. */
void refresh(){
	syncing=true;
	try {
		rows.values().forEach(row -> row.show.accept(row.getter.apply(config)));
	} finally {
		syncing=false;
	}
}

private void save(String key,Object value){
	if(!syncing){
		plugin.setConfig(key,value);
		onChange.run();
	}
}

/** A label beside a compact control such as a spinner or color chip. */
private static JPanel inline(String name,String tip,ConfigItemDescriptor descriptor,JComponent control){
	var row=PanelParts.clearPanel(new BorderLayout(2,0));
	var units=descriptor.getUnits();
	var label=PanelParts.small(units==null ? name : name+" ("
		+ units.value().trim()+")",Color.WHITE);
	label.setLabelFor(control);
	label.setToolTipText(tip);
	row.add(label);
	row.add(control,BorderLayout.EAST);
	return Sidebar.padded(row,3,1);
}
}
