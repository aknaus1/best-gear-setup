package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.google.gson.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.util.*;
import java.util.List;
import java.util.function.UnaryOperator;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.ColorJButton;
import static com.bestgearsetup.ui.Sidebar.*;
import static com.bestgearsetup.ui.Controls.*;
import static com.bestgearsetup.ui.PanelParts.*;
import static com.bestgearsetup.ui.Theme.*;

/**
 * The Custom theme's editor in Settings: start from any theme, choose painters and colours, and export or import
 * the theme as text through the clipboard. Until Custom is first saved the editor shows the panel's theme, so the
 * first change starts Custom from it; after that it shows and edits Custom. A preview stands in for the parts
 * Settings hides, Undo steps back through the session's changes, and text that is hard to read is flagged. Custom can
 * also change the words on the panel's main buttons.
 */
class ThemeEditor extends JPanel {

private static final Random RANDOM=new Random();

private final BestGearSetupPlugin plugin;
private final Options config;
private final JComboBox<Theme> base=new JComboBox<>();
private final Map<String,JComboBox<String>> painters=new LinkedHashMap<>();
private final JCheckBox everyUse=new JCheckBox("Change every use of a colour");
private final JPanel colors=new JPanel();
private final Map<String,ColorJButton> swatches=new LinkedHashMap<>();
/** Each button label's field, by theme key, under the Button labels heading. */
private final Map<String,JTextField> labels=new LinkedHashMap<>();
/** The colour groups shown open; all start closed. */
private final Set<String> open=new HashSet<>();
private final JLabel contrast=new JLabel(), status=new JLabel(" ");
private final JButton undo=button("Undo","Go back to the theme before the last change",this::undo);
/** The theme and Custom as they were before each change, newest first. */
private final Deque<String[]> history=new ArrayDeque<>();
/** The theme and Custom the editor last saved; any others, such as another profile's, start the history again. */
private String written;
/** The panel's theme at the last refresh. */
private Theme shownTheme;
private List<String> shownGroups;
private final List<String> contrastGroups=new ArrayList<>();
private boolean syncing;

ThemeEditor(BestGearSetupPlugin plugin,Options config){
	this.plugin=plugin;
	this.config=config;
	clearColumn(this);
	row(caption(html("Edits the Custom theme. Export copies it as text to share; Import reads one "
		+ "from the clipboard.",170)));

	for(var theme : Theme.values()) if(theme!=CUSTOM) base.addItem(theme);
	field(base);
	var start=button("Start from","Replace Custom with a copy of this theme",
		() -> save(keepLabels(ThemeTransfer.export((Theme) base.getSelectedItem())),
			"Started from "+base.getSelectedItem()));
	secondary(start);
	row(pair(base,start));

	for(var option : CHOICES.entrySet()){
		var key=option.getKey();
		var choice=new JComboBox<>(strings(option.getValue().getAsJsonArray()).toArray(String[]::new));
		field(choice);
		var renderer=new DefaultListCellRenderer();
		choice.setRenderer((list,value,index,selected,focused) -> renderer.getListCellRendererComponent(
			list,label(String.valueOf(value)),index,selected,focused));
		choice.addActionListener(e -> {
			if(!syncing) set(List.of(key),(String) choice.getSelectedItem());
		});
		painters.put(key,choice);
		add(captioned(nameOf(key),choice,0,6));
	}

	row(caption("Preview"));
	row(samples());
	smallCheckBox(everyUse);
	everyUse.setFocusable(false);
	everyUse.setToolTipText("Also recolour every part that has the picked colour");
	row(everyUse);
	clearColumn(colors);
	row(colors);
	row(contrast);
	addLabels();

	var actions=clearPanel(new GridLayout(2,2,4,4));
	for(JButton action : new JButton[]{button("Export","Copy the Custom theme to the clipboard",this::exportTheme),
		button("Import","Use a theme copied to the clipboard",this::importTheme),
		button("Surprise me","A random theme in new colours",this::surprise),
		button("Reset","Make Custom the same as Classic",() -> save("","Custom is Classic again"))}){
		secondary(action);
		action.setMargin(new Insets(3,0,3,0));
		actions.add(action);
	}
	row(actions);
	setSmall(status,ColorScheme.LIGHT_GRAY_COLOR);
	ghost(undo);
	row(pair(status,undo));
	refresh();
}

/** Shows the theme being edited, rebuilding the colour list only when its painters or open groups change. */
void refresh(){
	syncing=true;
	try {
		var from=source();
		if(config.theme()!=shownTheme){
			// Start from follows the panel's theme, but a theme picked in it stays picked while the panel is on Custom
			shownTheme=config.theme();
			if(shownTheme!=CUSTOM) base.setSelectedItem(shownTheme);
			if(from==CUSTOM && shownTheme!=CUSTOM)
				say("The panel shows "+shownTheme+"; a change here switches it to Custom");
		}
		painters.forEach((key,choice) -> choice.setSelectedItem(from.get(key)));
		var groups=List.of("panel","cards","results","details",from.get("primary"),from.get("secondary"),
			from.get("wiki"));
		if(!groups.equals(shownGroups)) rebuildColours(groups);
		swatches.forEach((key,chip) -> showColor(chip,Color.decode(from.get(key))));
		labels.forEach((key,field) -> {
			if(!field.isFocusOwner()) field.setText(from.get(key));
		});
		String hard=hardToRead(from,contrastGroups);
		setSmall(contrast,color("warning"));
		contrast.setText(html("Hard to read: "+hard,170));
		contrast.setVisible(hard!=null);
		if(written!=null && !written.equals(state())){
			history.clear();
			written=null;
		}
		undo.setVisible(!history.isEmpty());
	} finally {
		syncing=false;
	}
}

/** The panel's theme and Custom, to tell the editor's own changes from another profile's. */
private String state(){return config.theme()+config.customTheme();}

/** Custom, or the panel's theme until Custom is first saved: what the editor shows and changes start from. */
private Theme source(){
	return config.theme()!=CUSTOM && config.customTheme().isEmpty() ? config.theme() : CUSTOM;
}

/** A colour appears under the first group that uses it. Check contrast only in groups that contribute rows. */
private void rebuildColours(List<String> groups){
	shownGroups=groups;
	contrastGroups.clear();
	Set<String> listed=new HashSet<>();
	colors.removeAll();
	swatches.clear();
	for(String group : groups){
		var keys=strings(EDITOR.getAsJsonArray(group));
		keys.removeIf(key -> !listed.add(key));
		if(keys.isEmpty()) continue;
		contrastGroups.add(group);
		boolean shown=open.contains(group);
		colors.add(padded(heading(nameOf(group),shown,() -> {
			if(!open.remove(group)) open.add(group);
			shownGroups=null;
			refresh();
		}),0,6));
		if(shown) keys.forEach(this::addColour);
	}
	restyle(colors);
	colors.revalidate();
}

private static String nameOf(String key){
	var name=EDITOR.getAsJsonObject("names").get(key);
	return name==null ? label(key)+" painter" : name.getAsString();
}

static ColorJButton swatch(){
	var chip=new ColorJButton("",Color.BLACK);
	chip.setFocusable(false);
	chip.setFont(FontManager.getRunescapeSmallFont());
	return chip;
}

private void addColour(String key){
	String label=label(key);
	var chip=swatch();
	chip.setPreferredSize(new Dimension(84,18));
	chip.setToolTipText("Pick the "+label.toLowerCase(Locale.ROOT));
	chip.addActionListener(e -> {
		List<String> keys=everyUse.isSelected() ? uses(key) : List.of(key);
		plugin.pickColor(chip,chip.getColor(),label,color -> preview(chip,keys,color),
			color -> picked(keys,hex(color)));
	});
	swatches.put(key,chip);
	colors.add(padded(pair(small(label,Color.WHITE),chip),0,6));
}

/** Every key with the same colour as {@code key}, found as the picker opens so the picked colour can't add more. */
private List<String> uses(String key){
	var from=source();
	List<String> keys=new ArrayList<>();
	for(String other : CLASSIC.data().keySet()){
		if(!LABELS.contains(other) && from.get(other).equalsIgnoreCase(from.get(key)))
			keys.add(other);
	}
	return keys;
}

/** Shows a colour being picked on the panel in Custom before it is saved, without rebuilding the results. */
private void preview(ColorJButton chip,List<String> keys,Color color){
	chip.setColor(color);
	setCustom(with(keys,hex(color)).toString());
	use(CUSTOM);
	repaintPanel();
}

/** Saves the colour the picker closed on; closing it on the colour it opened with changes nothing. */
private void picked(List<String> keys,String value){
	// Changes are measured from the saved theme, which a preview replaced
	setCustom(config.customTheme());
	if(keys.stream().anyMatch(key -> !source().get(key).equalsIgnoreCase(value))){
		set(keys,value);
		return;
	}
	use(config.theme());
	repaintPanel();
	refresh();
}

private void repaintPanel(){
	var root=SwingUtilities.getAncestorOfClass(Sidebar.class,this);
	if(root==null) root=this;
	restyle(root);
	root.repaint();
}

private void set(List<String> keys,String value){
	save(with(keys,value).toString(),keys.size()>1 ? "Changed "+keys.size()+" colours" : null);
}

/** The theme being edited with {@code keys} set to {@code value}, as Custom. */
private JsonObject with(List<String> keys,String value){
	var from=source();
	return custom(key -> keys.contains(key) ? value : from.get(key));
}

/** A Custom theme giving each key the value {@code value} names, listing only those that differ from Classic. */
private static JsonObject custom(UnaryOperator<String> value){
	var next=new JsonObject();
	for(var entry : CLASSIC.data().entrySet()){
		String key=entry.getKey(), current=value.apply(key);
		if(!key.equals("_comment") && !current.equals(entry.getValue().getAsString()))
			next.addProperty(key,current);
	}
	return next;
}

/** Saves Custom and shows it, keeping what it replaces for Undo; the configuration change repaints the panel. */
private void save(String json,String message){
	if(!json.equals(config.customTheme()) || config.theme()!=CUSTOM){
		history.push(new String[]{config.theme().name(),config.customTheme()});
		// Thirty undo steps.
		if(history.size()>30) history.removeLast();
	}
	setCustom(json);
	plugin.setConfig(Options.CUSTOM_THEME_KEY,json);
	if(config.theme()!=CUSTOM) plugin.setConfig(Options.THEME_KEY,CUSTOM);
	written=state();
	say(message);
	refresh();
}

private void undo(){
	var last=history.pop();
	setCustom(last[1]);
	plugin.setConfig(Options.CUSTOM_THEME_KEY,last[1]);
	plugin.setConfig(Options.THEME_KEY,Theme.valueOf(last[0]));
	written=state();
	refresh();
	say("Undone");
}

/** What Export copies: the theme the editor shows. */
String exported(){return ThemeTransfer.export(source());}

private void exportTheme(){
	try {
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(exported()),null);
	} catch(IllegalStateException e){
		// Another program has the clipboard open.
		say("The clipboard is busy: try Export again");
		return;
	}
	say("Copied "+source());
}

private void importTheme(){
	String text;
	try {
		text=(String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
	} catch(Exception e){
		say("The clipboard has no text to import");
		return;
	}
	String problem=ThemeTransfer.check(text);
	if(problem!=null){
		say(problem);
		return;
	}
	setCustom(text);
	save(ThemeTransfer.export(CUSTOM),"Imported into Custom");
}

/**
 * Custom as a random built-in theme with its colours turned around the colour wheel. Result colours and the Wiki
 * banner keep theirs, so blue still means DPS, green owned and the banner the game's.
 */
private void surprise(){
	var choices=Theme.values();
	Theme from=choices[RANDOM.nextInt(choices.length-1)];
	float turn=.15f+RANDOM.nextFloat()*.7f;
	// Labels are words, not colours: the player's stay
	var kept=new HashSet<>(LABELS);
	for(String group : new String[]{"results","ribbon"})
		kept.addAll(strings(EDITOR.getAsJsonArray(group)));
	JsonObject next=custom(key -> {
		String value=LABELS.contains(key) ? source().get(key) : from.get(key);
		if(value.startsWith("#") && !kept.contains(key)){
			Color color=Color.decode(value);
			var hsb=Color.RGBtoHSB(color.getRed(),color.getGreen(),color.getBlue(),null);
			value=hex(Color.getHSBColor((hsb[0]+turn)%1,hsb[1],hsb[2]));
		}
		return value;
	});
	save(next.toString(),"Surprise: "+from+", recoloured");
}

/**
 * The least readable text in the listed groups, as "Metal text (2.1:1)", or null when all of it is readable. Text
 * is measured against the middle of its fill, which for painted buttons is a gradient between two colours.
 */
static String hardToRead(Theme theme,Collection<String> groups){
	String worst=null;
	// Text with less contrast than 3 against the middle of its fill is flagged; no built-in theme is.
	double least=3;
	var checks=EDITOR.getAsJsonObject("contrast");
	for(String group : groups){
		if(!checks.has(group)) continue;
		for(var check : checks.getAsJsonArray(group)){
			var keys=check.getAsJsonArray();
			var fill=new int[3];
			for(int i=1; i<keys.size(); i++){
				Color part=Color.decode(theme.get(keys.get(i).getAsString()));
				fill[0]+=part.getRed();
				fill[1]+=part.getGreen();
				fill[2]+=part.getBlue();
			}
			int parts=keys.size()-1;
			double text=luminance(Color.decode(theme.get(keys.get(0).getAsString())));
			double back=luminance(new Color(fill[0]/parts,fill[1]/parts,fill[2]/parts));
			double ratio=Math.max(text,back)/Math.min(text,back);
			if(ratio<least){
				least=ratio;
				worst=label(keys.get(0).getAsString())+String.format(" (%.1f:1)",ratio);
			}
		}
	}
	return worst;
}

/** Relative luminance plus the 0.05 flare of the WCAG contrast ratio. */
private static double luminance(Color color){
	var rgb=color.getRGBColorComponents(null);
	double[] weights={.2126,.7152,.0722};
	double sum=.05;
	for(int i=0; i<3; i++)
		sum+=weights[i]*(rgb[i]<=.03928 ? rgb[i]/12.92 : Math.pow((rgb[i]+.055)/1.055,2.4));
	return sum;
}

/** The main, ordinary and Wiki buttons and the result boxes, which Settings hides, in the panel's theme. */
private static JPanel samples(){
	var samples=clearPanel(new BorderLayout(0,4));
	var main=new JButton("Main button");
	primary(main);
	samples.add(main,BorderLayout.NORTH);
	var boxes=clearPanel(new GridLayout(1,0,3,0));
	boxes.add(box("DPS","dpsEdge","text"));
	boxes.add(box("Spec","specEdge","text"));
	boxes.add(box("Owned","costEdge","owned"));
	boxes.add(box("Style","styleEdge","text"));
	samples.add(boxes);
	var button=new JButton("Button");
	secondary(button);
	var wiki=new JButton("Wiki");
	SidebarControls.wiki(wiki);
	samples.add(pair(button,wiki),BorderLayout.SOUTH);
	return samples;
}

/** A result box in the theme's frame and box fill, with its edge and text colours read at each paint. */
private static JLabel box(String text,String edge,String colour){
	var box=new JLabel(text,SwingConstants.CENTER){
		@Override protected void paintComponent(Graphics g){
			paintFrame(g,getWidth(),getHeight(),color("boxFill"),color(edge));
			super.paintComponent(g);
		}

		@Override public Color getForeground(){return color(colour);}
	};
	box.setFont(FontManager.getRunescapeSmallFont());
	box.setBorder(new EmptyBorder(4,0,4,0));
	return box;
}

/** The Button labels heading and, opened, a field for each label under the usual words it replaces. */
private void addLabels(){
	var labelRows=new JPanel();
	clearColumn(labelRows);
	var toggle=disclosure("Button labels",labelRows,this);
	toggle.setToolTipText("Change the words on the panel's buttons");
	row(toggle);
	for(String key : LABELS){
		String usual=CLASSIC.get(key);
		var field=new JTextField();
		field(field);
		field.setToolTipText("Leave empty for "+usual);
		onCommit(field,() -> relabel(key,field));
		labels.put(key,field);
		labelRows.add(captioned(usual,field,0,6));
	}
	row(labelRows);
}

/** Saves a button's words from its field; empty puts back the usual words, and a label that can't be used is refused. */
private void relabel(String key,JTextField field){
	String text=field.getText().trim();
	String value=text.isEmpty() ? CLASSIC.get(key) : text;
	String problem=problem(key,new JsonPrimitive(value));
	if(problem!=null)
		say(problem);
	else if(!value.equals(source().get(key)))
		set(List.of(key),value);
	field.setText(source().get(key));
}

/** {@code json} with the labels the editor shows, so a new look keeps the player's words. */
private String keepLabels(String json){
	var next=parse(json);
	for(String key : LABELS) next.addProperty(key,source().get(key));
	return next.toString();
}

/** "cardEdge" as "Card edge". */
static String label(String key){
	String words=key.replaceAll("([a-z])([A-Z])","$1 $2").toLowerCase(Locale.ROOT);
	return Character.toUpperCase(words.charAt(0))+words.substring(1);
}

/** Shows a message under the buttons, wrapped beside Undo. */
private void say(String message){status.setText(message==null ? " " : html(message,130));}

static void showColor(ColorJButton chip,Color color){
	chip.setColor(color);
	chip.setText(hex(color));
}

/** A heading with a chevron, open while {@code shown}, that shows or hides what it heads. */
private static JButton heading(String text,boolean shown,Runnable toggle){
	var heading=button(text,(shown ? "Hide" : "Show")+" these colours",toggle);
	ghost(heading);
	heading.setIcon(Chevron.fold(shown));
	heading.setIconTextGap(6);
	return heading;
}

private void row(JComponent c){add(padded(c,0,6));}
}
