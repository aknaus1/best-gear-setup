package com.bestgearsetup.calc;

import com.bestgearsetup.data.Slot;
import java.util.*;
import lombok.Value;

/**
 * A user constraint on one equipment slot: a specific item, always empty, or always filled with
 * the fill-mode item (prayer / defence) even when that costs DPS.
 */
@Value
public class Lock {
    public enum Kind {
        ITEM, EMPTY, FILL
    }

    Kind kind;
    /** Item id for {@link Kind#ITEM}, otherwise 0. */
    int itemId;

    public static Lock item(int id){ return new Lock(Kind.ITEM, id); }

    public static Lock empty(){ return new Lock(Kind.EMPTY, 0); }

    public static Lock fill(){ return new Lock(Kind.FILL, 0); }

    /** Serialise as "WEAPON:4151,SHIELD:empty,BODY:fill". */
    public static String format(Map<Slot, Lock> locks){
        var out = new StringJoiner(",");
        locks.forEach((slot, l) -> out.add(slot.name() + ":"
            + (l.kind == Kind.ITEM ? String.valueOf(l.itemId) : l.kind.name().toLowerCase())));
        return out.toString();
    }

    public static Map<Slot, Lock> parse(String text){
        Map<Slot, Lock> out = new EnumMap<>(Slot.class);
        if(text == null || text.trim().isEmpty()) return out;
        for(String part : text.split(",")){
            var kv = part.trim().split(":");
            if(kv.length != 2) continue;
            try {
                Slot slot = Slot.valueOf(kv[0].trim());
                String v = kv[1].trim();
                out.put(slot, v.equalsIgnoreCase("empty") ? empty() : v.equalsIgnoreCase("fill") ? fill()
                    : item(Integer.parseInt(v)));
            } catch(IllegalArgumentException ignored){
                // skip malformed entries (NumberFormatException is an IllegalArgumentException)
            }
        }
        return out;
    }
}
