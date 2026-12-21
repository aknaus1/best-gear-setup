package com.bestgearsetup.ui;

import com.google.gson.*;
import static com.bestgearsetup.ui.Theme.*;

/** Clipboard import and export for the Custom theme editor. */
final class ThemeTransfer {
    private ThemeTransfer(){}

    /**
     * Why {@code json} can't be imported as a theme, or null if it can. Keys this version doesn't know are ignored,
     * but it must have one it knows (the comment only as Export writes it), so other JSON can't pass for a theme.
     */
    static String check(String json){
        var parsed = parse(json);
        String problem = "That isn't a theme: paste the text Export copies.";
        for(var entry : (parsed == null ? new JsonObject() : parsed).entrySet()){
            if(CLASSIC.data().has(entry.getKey())
                && (!entry.getKey().equals("_comment") || entry.getValue().toString().contains("Best Gear Setup theme"))){
                String wrong = problem(entry.getKey(), entry.getValue());
                if(wrong != null) return wrong;
                problem = null;
            }
        }
        return problem;
    }

    /** The theme as JSON, listing only what differs from Classic, one key per line. */
    static String export(Theme theme){
        var out = new StringBuilder("{\n  \"_comment\": \"Best Gear Setup theme, based on Classic\"");
        for(var entry : CLASSIC.data().entrySet()){
            String key = entry.getKey();
            var value = theme.value(key);
            if(!key.equals("_comment") && (theme == CLASSIC || !value.equals(entry.getValue()))){
                // The value as JSON, so a label's quotes and backslashes are escaped
                out.append(",\n  \"").append(key).append("\": ").append(value);
            }
        }
        return out.append("\n}\n").toString();
    }
}
