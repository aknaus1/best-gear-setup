package com.bestgearsetup.ui;

import com.bestgearsetup.data.Names;
import com.google.gson.*;
import java.awt.Color;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import static net.runelite.client.ui.ColorScheme.*;

/**
 * The panel's look, chosen with the Theme setting. Each theme is a bundled JSON file,
 * {@code /com/bestgearsetup/themes/<name>.json}, naming a painter for each kind of button, a frame for cards and
 * boxes, and their colours; any key a theme leaves out is read from Classic. Custom is the player's own, saved in
 * the hidden Custom theme setting and edited, exported and imported in Settings; it can also change the words on the
 * main buttons.
 */
public enum Theme {
    CLASSIC, FORGED, EDGE, RUNITE, DRAGON, ANCIENT, MIDNIGHT, CRYSTAL, WOODCUT, INFERNO, ARCANE, SARADOMIN, ZAMORAK,
    GUTHIX, ARMADYL, BANDOS, BARROWS, RETRO, DESERT, VOID, FROST, VENOM, GILDED, CUSTOM;

    /** The Custom theme editor's data: each non-colour key's allowed values, labels and colour groups. */
    static final JsonObject EDITOR = Names.load("/com/bestgearsetup/theme-editor.json");
    static final JsonObject CHOICES = EDITOR.getAsJsonObject("choices");
    /** The buttons whose words Custom can change, with the most characters each has room for. */
    private static final JsonObject ROOM = EDITOR.getAsJsonObject("labels");
    /** Their keys; Classic's values are the usual words. */
    static final List<String> LABELS = new ArrayList<>(ROOM.keySet());
    /** Longer than any real theme, short enough that a pasted mistake can't fill the config. */
    private static final int MAX_JSON = 20_000;

    /** Volatile, as is each theme's state: the bank overlay reads colours on the client thread. */
    private static volatile Theme current = CLASSIC;

    /** Colours read so far; replaced, not cleared, after its data, so a reader on another thread never caches a stale one. */
    private volatile Map<String, Color> colors = new ConcurrentHashMap<>();
    private volatile JsonObject data;
    private volatile Map<String, String> styles = new ConcurrentHashMap<>();
    private static final Pattern TOKEN = Pattern.compile("@(\\w+)");

    static Theme current(){ return current; }

    /** Switches the look; painted parts follow at their next repaint, styled ones through {@link Controls#restyle}. */
    public static void use(Theme theme){ current = theme == null ? CLASSIC : theme; }

    /** Loads the saved Custom theme, keeping only known keys with valid values so painting can't fail on it. */
    public static void setCustom(String json){
        var parsed = parse(json);
        if(parsed != null)
            parsed.entrySet().removeIf(e -> !CLASSIC.data().has(e.getKey()) || problem(e.getKey(), e.getValue()) != null);
        CUSTOM.data = parsed == null ? new JsonObject() : parsed;
        CUSTOM.colors = new ConcurrentHashMap<>();
        CUSTOM.styles = new ConcurrentHashMap<>();
    }

    /**
     * Expand each bundled style once per theme. Only the template may contain FlatLaf syntax.
     * The named colours come from the client or from the validated theme palette.
     */
    static String flat(String key){
        Theme theme = current;
        return theme.styles.computeIfAbsent(key, k -> {
            String template = EDITOR.getAsJsonObject("flatLaf").get(k).getAsString();
            return TOKEN.matcher(template).replaceAll(m -> theme.styleColor(m.group(1)));
        });
    }

    private String styleColor(String key){
        switch(key){
            case "darkGray": return Controls.hex(DARK_GRAY_COLOR);
            case "darkHover": return Controls.hex(DARK_GRAY_HOVER_COLOR);
            case "lightGray": return Controls.hex(LIGHT_GRAY_COLOR);
            case "outline": return Controls.hex(Controls.OUTLINE);
            case "disabled": return Controls.hex(Controls.DISABLED_TEXT);
            default: return get(key);
        }
    }

    /** The painter or frame this theme names for {@code key}, e.g. "flat" for "primary". */
    static String style(String key){ return current.get(key); }

    /** The words this theme puts on a button, e.g. "Search again" for "searchLabel". */
    public static String text(String key){ return current.get(key); }

    public static Color color(String key){
        Theme theme = current;
        return theme.colors.computeIfAbsent(key,
            k -> Color.decode(theme.get(k)));
    }

    JsonObject data(){
        if(data == null)
            data = this == CUSTOM ? new JsonObject()
                : Names.load("/com/bestgearsetup/themes/" + name().toLowerCase(Locale.ROOT) + ".json");
        return data;
    }

    /** This theme's value for {@code key}, or Classic's when it leaves the key out. */
    String get(String key){ return value(key).getAsString(); }

    /** What's wrong with one known key's value, or null. */
    static String problem(String key, JsonElement value){
        if(key.equals("_comment")) return null;
        String text = value != null && value.isJsonPrimitive() ? value.getAsString() : "";
        if(LABELS.contains(key)){
            // No "<", so a label can't turn a button into HTML
            int room = ROOM.get(key).getAsInt();
            return text.matches("[^<\\p{Cntrl}]{1," + room + "}") && !text.trim().isEmpty() ? null
                : "The " + CLASSIC.get(key) + " label must be 1 to " + room + " characters, without <";
        }
        String kind = CLASSIC.data().has(key) ? CLASSIC.data().get(key).getAsString() : "";
        if(kind.startsWith("#"))
            return text.matches("#[0-9A-Fa-f]{6}") ? null : key + " must be a colour like #DC8A00";
        var allowed = CHOICES.getAsJsonArray(key);
        if(allowed == null || allowed.contains(new JsonPrimitive(text))) return null;
        return key + " must be one of " + String.join(", ", strings(allowed));
    }

    /** The array's strings, in order. */
    static List<String> strings(JsonArray array){
        List<String> strings = new ArrayList<>();
        array.forEach(value -> strings.add(value.getAsString()));
        return strings;
    }

    static JsonObject parse(String json){
        if(json == null || json.length() > MAX_JSON) return null;
        try {
            var parsed = new JsonParser().parse(json);
            return parsed.isJsonObject() ? parsed.getAsJsonObject() : null;
        } catch(JsonParseException | IllegalStateException e){
            return null;
        }
    }

    JsonElement value(String key){
        var value = data().get(key);
        if(value != null) return value;
        if(this == CLASSIC) throw new IllegalArgumentException("Unknown theme key " + key);
        return CLASSIC.value(key);
    }

    @Override public String toString(){ return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT); }
}
