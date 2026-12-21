package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.google.gson.*;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.ActionListener;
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
    /** The colours worth listing for each painter, each option's label and the text to check; see theme-editor.json. */
    private static final JsonObject GROUPS = Theme.EDITOR;
    private static final Random RANDOM = new Random();
    private static final int UNDO_STEPS = 30;
    /** Text with less contrast than this against the middle of its fill is flagged; no built-in theme is. */
    private static final double READABLE = 3;

    private final BestGearSetupPlugin plugin;
    private final Options config;
    private final JComboBox<Theme> base = new JComboBox<>();
    private final Map<String, JComboBox<String>> painters = new LinkedHashMap<>();
    private final JCheckBox everyUse = new JCheckBox("Change every use of a colour");
    private final JPanel colours = new JPanel();
    private final Map<String, ColorJButton> swatches = new LinkedHashMap<>();
    /** Each button label's field, by theme key, under the Button labels heading. */
    private final Map<String, JTextField> labels = new LinkedHashMap<>();
    private final JPanel labelRows = new JPanel();
    /** The colour groups shown open; all start closed. */
    private final Set<String> open = new HashSet<>();
    private final JLabel contrast = new JLabel(), status = new JLabel(" ");
    private final JButton undo = button("Undo", "Go back to the theme before the last change", this::undo);
    /** The theme and Custom as they were before each change, newest first. */
    private final Deque<String[]> history = new ArrayDeque<>();
    /** The theme and Custom the editor last saved; any others, such as another profile's, start the history again. */
    private String written;
    /** The panel's theme at the last refresh. */
    private Theme shownTheme;
    private String shownKeys = "";
    private boolean syncing;

    ThemeEditor(BestGearSetupPlugin plugin, Options config){
        this.plugin = plugin;
        this.config = config;
        clearColumn(this);
        add(spaced(caption(html("Edits the Custom theme. Export copies it as text to share; Import reads one "
            + "from the clipboard.", 170))));

        for(Theme theme : Theme.values()){
            if(theme != Theme.CUSTOM) base.addItem(theme);
        }
        field(base);
        JButton start = button("Start from", "Replace Custom with a copy of this theme",
            () -> save(keepLabels(ThemeTransfer.export((Theme) base.getSelectedItem())),
                "Started from " + base.getSelectedItem()));
        secondary(start);
        add(spaced(beside(base, start)));

        for(var option : Theme.CHOICES.entrySet()){
            String key = option.getKey();
            JComboBox<String> choice = new JComboBox<>(strings(option.getValue().getAsJsonArray()).toArray(new String[0]));
            field(choice);
            choice.setRenderer(new DefaultListCellRenderer(){
                @Override
                public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
                    boolean focused){
                    return super.getListCellRendererComponent(list, label(String.valueOf(value)), index, selected, focused);
                }
            });
            choice.addActionListener(e -> {
                if(!syncing) set(Collections.singletonList(key), (String) choice.getSelectedItem());
            });
            painters.put(key, choice);
            add(captioned(GROUPS.getAsJsonObject("names").get(key).getAsString(), choice));
        }

        add(spaced(caption("Preview")));
        add(spaced(samples()));
        smallCheckBox(everyUse);
        everyUse.setFocusable(false);
        everyUse.setToolTipText("Also recolour every part that has the picked colour");
        add(spaced(everyUse));
        clearColumn(colours);
        add(spaced(colours));
        add(spaced(contrast));
        addLabels();

        JPanel actions = clearPanel(new GridLayout(2, 2, 4, 4));
        for(JButton action : new JButton[]{button("Export", "Copy the Custom theme to the clipboard", this::exportTheme),
            button("Import", "Use a theme copied to the clipboard", this::importTheme),
            button("Surprise me", "A random theme in new colours", this::surprise),
            button("Reset", "Make Custom the same as Classic", () -> save("", "Custom is Classic again"))}){
            secondary(action);
            action.setMargin(new Insets(3, 0, 3, 0));
            actions.add(action);
        }
        add(spaced(actions));
        setSmall(status, ColorScheme.LIGHT_GRAY_COLOR);
        ghost(undo);
        add(spaced(beside(status, undo)));
        refresh();
    }

    /** Shows the theme being edited, rebuilding the colour list only when its painters or open groups change. */
    void refresh(){
        syncing = true;
        try {
            Theme from = source();
            if(config.theme() != shownTheme){
                // Start from follows the panel's theme, but a theme picked in it stays picked while the panel is on Custom
                shownTheme = config.theme();
                if(shownTheme != Theme.CUSTOM) base.setSelectedItem(shownTheme);
                if(from == Theme.CUSTOM && shownTheme != Theme.CUSTOM)
                    say("The panel shows " + shownTheme + "; a change here switches it to Custom");
            }
            painters.forEach((key, choice) -> choice.setSelectedItem(from.get(key)));
            // Each colour listed once, under the first group that uses it
            Map<String, List<String>> keys = new LinkedHashMap<>();
            Set<String> listed = new HashSet<>();
            for(String group : new String[]{"panel", "cards", "results", "details", from.get("primary"),
                from.get("secondary"), from.get("wiki")}){
                for(String key : strings(GROUPS.getAsJsonArray(group))){
                    if(listed.add(key))
                        keys.computeIfAbsent(group, g -> new ArrayList<>()).add(key);
                }
            }
            if(!(keys + "" + open).equals(shownKeys)){
                shownKeys = keys + "" + open;
                rebuildColours(keys);
            }
            swatches.forEach((key, swatch) -> show(swatch, from.get(key)));
            labels.forEach((key, field) -> {
                if(!field.isFocusOwner()) field.setText(from.get(key));
            });
            String hard = hardToRead(from, keys.keySet());
            setSmall(contrast, color("warning"));
            contrast.setText(html("Hard to read: " + hard, 170));
            contrast.setVisible(hard != null);
            if(written != null && !written.equals(state())){
                history.clear();
                written = null;
            }
            undo.setVisible(!history.isEmpty());
        } finally {
            syncing = false;
        }
    }

    /** The panel's theme and Custom, to tell the editor's own changes from another profile's. */
    private String state(){ return config.theme() + config.customTheme(); }

    /** Custom, or the panel's theme until Custom is first saved: what the editor shows and changes start from. */
    private Theme source(){
        return config.theme() != Theme.CUSTOM && config.customTheme().isEmpty() ? config.theme() : Theme.CUSTOM;
    }

    private void rebuildColours(Map<String, List<String>> groups){
        colours.removeAll();
        swatches.clear();
        var names = GROUPS.getAsJsonObject("names");
        groups.forEach((group, keys) -> {
            boolean shown = open.contains(group);
            colours.add(spaced(heading(names.has(group) ? names.get(group).getAsString() : label(group) + " painter", shown,
                (shown ? "Hide" : "Show") + " these colours", e -> {
                    if(!open.remove(group)) open.add(group);
                    refresh();
                })));
            if(shown) keys.forEach(this::addColour);
        });
        restyle(colours);
        colours.revalidate();
    }

    private void addColour(String key){
        String label = label(key);
        var swatch = new ColorJButton("", Color.BLACK);
        swatch.setFocusable(false);
        swatch.setFont(FontManager.getRunescapeSmallFont());
        swatch.setPreferredSize(new Dimension(84, 18));
        swatch.setToolTipText("Pick the " + label.toLowerCase(Locale.ROOT));
        swatch.addActionListener(e -> {
            List<String> keys = everyUse.isSelected() ? uses(key) : Collections.singletonList(key);
            plugin.pickColor(swatch, swatch.getColor(), label, color -> preview(swatch, keys, color),
                color -> picked(keys, hex(color)));
        });
        swatches.put(key, swatch);
        var name = new JLabel(label);
        setSmall(name, Color.WHITE);
        colours.add(spaced(beside(name, swatch)));
    }

    /** Every key with the same colour as {@code key}, found as the picker opens so the picked colour can't add more. */
    private List<String> uses(String key){
        Theme from = source();
        List<String> keys = new ArrayList<>();
        for(String other : Theme.CLASSIC.data().keySet()){
            if(!Theme.LABELS.contains(other) && from.get(other).equalsIgnoreCase(from.get(key)))
                keys.add(other);
        }
        return keys;
    }

    /** Shows a colour being picked on the panel in Custom before it is saved, without rebuilding the results. */
    private void preview(ColorJButton swatch, List<String> keys, Color color){
        swatch.setColor(color);
        setCustom(with(keys, hex(color)).toString());
        use(Theme.CUSTOM);
        repaintPanel();
    }

    /** Saves the colour the picker closed on; closing it on the colour it opened with changes nothing. */
    private void picked(List<String> keys, String value){
        // Changes are measured from the saved theme, which a preview replaced
        setCustom(config.customTheme());
        if(keys.stream().anyMatch(key -> !source().get(key).equalsIgnoreCase(value))){
            set(keys, value);
            return;
        }
        use(config.theme());
        repaintPanel();
        refresh();
    }

    private void repaintPanel(){
        Container sidebar = SwingUtilities.getAncestorOfClass(Sidebar.class, this);
        Container root = sidebar == null ? this : sidebar;
        restyle(root);
        root.repaint();
    }

    private void set(List<String> keys, String value){
        save(with(keys, value).toString(), keys.size() > 1 ? "Changed " + keys.size() + " colours" : null);
    }

    /** The theme being edited with {@code keys} set to {@code value}, as Custom. */
    private JsonObject with(List<String> keys, String value){
        Theme from = source();
        return custom(key -> keys.contains(key) ? value : from.get(key));
    }

    /** A Custom theme giving each key the value {@code value} names, listing only those that differ from Classic. */
    private static JsonObject custom(UnaryOperator<String> value){
        var next = new JsonObject();
        for(var entry : Theme.CLASSIC.data().entrySet()){
            String key = entry.getKey(), current = value.apply(key);
            if(!key.equals("_comment") && !current.equals(entry.getValue().getAsString()))
                next.addProperty(key, current);
        }
        return next;
    }

    /** Saves Custom and shows it, keeping what it replaces for Undo; the configuration change repaints the panel. */
    private void save(String json, String message){
        if(!json.equals(config.customTheme()) || config.theme() != Theme.CUSTOM){
            history.push(new String[]{config.theme().name(), config.customTheme()});
            if(history.size() > UNDO_STEPS) history.removeLast();
        }
        setCustom(json);
        plugin.setConfig(Options.CUSTOM_THEME_KEY, json);
        if(config.theme() != Theme.CUSTOM) plugin.setConfig(Options.THEME_KEY, Theme.CUSTOM);
        written = state();
        say(message);
        refresh();
    }

    private void undo(){
        var last = history.pop();
        setCustom(last[1]);
        plugin.setConfig(Options.CUSTOM_THEME_KEY, last[1]);
        plugin.setConfig(Options.THEME_KEY, Theme.valueOf(last[0]));
        written = state();
        refresh();
        say("Undone");
    }

    /** What Export copies: the theme the editor shows. */
    String exported(){ return ThemeTransfer.export(source()); }

    private void exportTheme(){
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(exported()), null);
        } catch(IllegalStateException e){
            // Another program has the clipboard open.
            say("The clipboard is busy: try Export again");
            return;
        }
        say("Copied " + source());
    }

    private void importTheme(){
        String text;
        try {
            text = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
        } catch(Exception e){
            say("The clipboard has no text to import");
            return;
        }
        String problem = ThemeTransfer.check(text);
        if(problem != null){
            say(problem);
            return;
        }
        setCustom(text);
        save(ThemeTransfer.export(Theme.CUSTOM), "Imported into Custom");
    }

    /**
     * Custom as a random built-in theme with its colours turned around the colour wheel. Result colours and the Wiki
     * banner keep theirs, so blue still means DPS, green owned and the banner the game's.
     */
    private void surprise(){
        Theme from = Theme.values()[RANDOM.nextInt(Theme.values().length - 1)];
        float turn = .15f + RANDOM.nextFloat() * .7f;
        // Labels are words, not colours: the player's stay
        Set<String> kept = new HashSet<>(Theme.LABELS);
        for(String group : new String[]{"results", "ribbon"})
            kept.addAll(strings(GROUPS.getAsJsonArray(group)));
        JsonObject next = custom(key -> {
            String value = Theme.LABELS.contains(key) ? source().get(key) : from.get(key);
            if(value.startsWith("#") && !kept.contains(key)){
                Color color = Color.decode(value);
                var hsb = Color.RGBtoHSB(color.getRed(), color.getGreen(), color.getBlue(), null);
                value = hex(Color.getHSBColor((hsb[0] + turn) % 1, hsb[1], hsb[2]));
            }
            return value;
        });
        save(next.toString(), "Surprise: " + from + ", recoloured");
    }

    /**
     * The least readable text in the listed groups, as "Metal text (2.1:1)", or null when all of it is readable. Text
     * is measured against the middle of its fill, which for painted buttons is a gradient between two colours.
     */
    static String hardToRead(Theme theme, Collection<String> groups){
        String worst = null;
        double least = READABLE;
        var checks = GROUPS.getAsJsonObject("contrast");
        for(String group : groups){
            for(var check : checks.has(group) ? checks.getAsJsonArray(group) : new JsonArray()){
                var keys = check.getAsJsonArray();
                var fill = new int[3];
                for(int i = 1; i < keys.size(); i++){
                    Color part = Color.decode(theme.get(keys.get(i).getAsString()));
                    fill[0] += part.getRed();
                    fill[1] += part.getGreen();
                    fill[2] += part.getBlue();
                }
                int parts = keys.size() - 1;
                double text = luminance(Color.decode(theme.get(keys.get(0).getAsString())));
                double back = luminance(new Color(fill[0] / parts, fill[1] / parts, fill[2] / parts));
                double ratio = Math.max(text, back) / Math.min(text, back);
                if(ratio < least){
                    least = ratio;
                    worst = label(keys.get(0).getAsString()) + String.format(" (%.1f:1)", ratio);
                }
            }
        }
        return worst;
    }

    /** Relative luminance plus the 0.05 flare of the WCAG contrast ratio. */
    private static double luminance(Color color){
        var rgb = color.getRGBColorComponents(null);
        double[] weights = {.2126, .7152, .0722};
        double sum = .05;
        for(int i = 0; i < 3; i++)
            sum += weights[i] * (rgb[i] <= .03928 ? rgb[i] / 12.92 : Math.pow((rgb[i] + .055) / 1.055, 2.4));
        return sum;
    }

    /** The main, ordinary and Wiki buttons and the result boxes, which Settings hides, in the panel's theme. */
    private static JPanel samples(){
        JPanel samples = clearPanel(new BorderLayout(0, 4));
        var main = new JButton("Main button");
        primary(main);
        samples.add(main, BorderLayout.NORTH);
        JPanel boxes = clearPanel(new GridLayout(1, 0, 3, 0));
        boxes.add(box("DPS", "dpsEdge", "text"));
        boxes.add(box("Spec", "specEdge", "text"));
        boxes.add(box("Owned", "costEdge", "owned"));
        boxes.add(box("Style", "styleEdge", "text"));
        samples.add(boxes, BorderLayout.CENTER);
        var button = new JButton("Button");
        secondary(button);
        var wiki = new JButton("Wiki");
        SidebarControls.wiki(wiki);
        samples.add(beside(button, wiki), BorderLayout.SOUTH);
        return samples;
    }

    /** A result box in the theme's frame and box fill, with its edge and text colours read at each paint. */
    private static JLabel box(String text, String edge, String colour){
        var box = new JLabel(text, SwingConstants.CENTER){
            @Override protected void paintComponent(Graphics g){
                paintFrame(g, getWidth(), getHeight(), color("boxFill"), color(edge));
                super.paintComponent(g);
            }

            @Override public Color getForeground(){ return color(colour); }
        };
        box.setFont(FontManager.getRunescapeSmallFont());
        box.setBorder(new EmptyBorder(4, 0, 4, 0));
        return box;
    }

    /** The Button labels heading and, opened, a field for each label under the usual words it replaces. */
    private void addLabels(){
        clearColumn(labelRows);
        labelRows.setVisible(false);
        add(spaced(heading("Button labels", false, "Change the words on the panel's buttons", e -> {
            labelRows.setVisible(!labelRows.isVisible());
            ((JButton) e.getSource()).setIcon(Chevron.fold(labelRows.isVisible()));
            revalidate();
        })));
        for(String key : Theme.LABELS){
            String usual = Theme.CLASSIC.get(key);
            var field = new JTextField();
            field(field);
            field.setToolTipText("Leave empty for " + usual);
            onCommit(field, () -> relabel(key, field));
            labels.put(key, field);
            labelRows.add(captioned(usual, field));
        }
        add(spaced(labelRows));
    }

    /** Saves a button's words from its field; empty puts back the usual words, and a label that can't be used is refused. */
    private void relabel(String key, JTextField field){
        String text = field.getText().trim();
        String value = text.isEmpty() ? Theme.CLASSIC.get(key) : text;
        String problem = problem(key, new JsonPrimitive(value));
        if(problem != null)
            say(problem);
        else if(!value.equals(source().get(key)))
            set(Collections.singletonList(key), value);
        field.setText(source().get(key));
    }

    /** {@code json} with the labels the editor shows, so a new look keeps the player's words. */
    private String keepLabels(String json){
        var next = parse(json);
        for(String key : Theme.LABELS) next.addProperty(key, source().get(key));
        return next.toString();
    }

    /** "cardEdge" as "Card edge". */
    static String label(String key){
        String words = key.replaceAll("([a-z])([A-Z])", "$1 $2").toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    /** Shows a message under the buttons, wrapped beside Undo. */
    private void say(String message){ status.setText(message == null ? " " : html(message, 130)); }

    private static void show(ColorJButton swatch, String hex){
        swatch.setColor(Color.decode(hex));
        swatch.setText(hex.toUpperCase(Locale.ROOT));
    }

    private static JButton button(String text, String tip, Runnable action){
        var button = new JButton(text);
        button.setToolTipText(tip);
        button.addActionListener(e -> action.run());
        return button;
    }

    /** A heading with a chevron, open while {@code shown}, that shows or hides what it heads. */
    private static JButton heading(String text, boolean shown, String tip, ActionListener toggle){
        var heading = new JButton(text);
        ghost(heading);
        heading.setIcon(Chevron.fold(shown));
        heading.setIconTextGap(6);
        heading.setToolTipText(tip);
        heading.addActionListener(toggle);
        return heading;
    }

    /** {@code main} filling a row with {@code side} at its right. */
    private static JPanel beside(JComponent main, JComponent side){
        JPanel row = clearPanel(new BorderLayout(4, 0));
        row.add(main, BorderLayout.CENTER);
        row.add(side, BorderLayout.EAST);
        return row;
    }

    /** A spaced row of {@code control} under its caption. */
    private static JPanel captioned(String caption, JComponent control){
        JPanel row = clearPanel(new BorderLayout(4, 2));
        row.add(caption(caption), BorderLayout.NORTH);
        row.add(control, BorderLayout.CENTER);
        return spaced(row);
    }

    private static JPanel spaced(JComponent row){
        JPanel spaced = left(row);
        spaced.setOpaque(false);
        spaced.setBorder(new EmptyBorder(0, 0, 6, 0));
        return spaced;
    }
}
