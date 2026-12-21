package com.bestgearsetup.calc;

import com.bestgearsetup.data.Game;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Value;

/**
 * One weapon combat style, parsed from the catalogue's "name,type,stance" strings,
 * e.g. "flick,slash,accurate", "rapid,ranged,rapid", "spell,magic,magic".
 */
@Value
public class Style {
    public enum Type {
        /** ATLATL is never parsed from a style string; see {@link Weapons#tabType}. */
        STAB, SLASH, CRUSH, RANGED, MAGIC, ATLATL
    }

    /**
     * Parsed styles by catalogue string. Reuse immutable styles across weapons and calls, including
     * the outfits used to look up special attack scores.
     */
    private static final Map<String, Style> PARSED = new ConcurrentHashMap<>();

    /** Casting a spell by hand, which any weapon can do, including one that can't autocast that spell. */
    public static final Style MANUAL_CAST = parse("manual cast,magic,magic");

    String name;
    Type type;
    /** accurate, aggressive, controlled, defensive, rapid, longrange or magic (autocast). */
    String stance;

    public static Style parse(String raw){ return raw == null ? null : PARSED.computeIfAbsent(raw, Style::parseUncached); }

    private static Style parseUncached(String raw){
        var parts = raw.toLowerCase(Locale.ROOT).split(",");
        if(parts.length < 3) return null;
        String type = parts[1].trim();
        if(!type.matches("stab|slash|crush|ranged|magic")) return null;
        return new Style(parts[0].trim(), Type.valueOf(type.toUpperCase(Locale.ROOT)), parts[2].trim());
    }

    public boolean isMelee(){ return type == Type.STAB || type == Type.SLASH || type == Type.CRUSH; }

    /** Cast with a spell (autocast or by hand), as opposed to a powered staff's built-in attack. */
    public boolean isAutocast(){ return type == Type.MAGIC && "magic".equals(stance); }

    public boolean isManualCast(){ return this == MANUAL_CAST; }

    @Override public String toString(){
        return Game.titleCase(name) + " (" + Game.titleCase(type.name().toLowerCase(Locale.ROOT))
            + ", " + Game.titleCase(stance) + ")";
    }
}
