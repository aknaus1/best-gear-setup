package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import com.google.gson.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.*;

/**
 * The overhead protection prayer against a monster, looked up by name in {@code encounter-prayers.json}: game-mode
 * versions (Deadman, PvM Arena, Echo) by their own Wiki attack styles, then checked Wiki strategies, then every other
 * monster's Wiki attack styles. A melee setup can have its own entry, as it stands in
 * melee range. Static reference per target; monsters whose attacks can't be read get no advice.
 */
public final class Overheads {
    /** Rules in priority order; "prefix:" names match a name start, others the name or one of its versions. */
    private static final JsonArray RULES = Names.load("/com/bestgearsetup/encounter-prayers.json").getAsJsonArray("rules");

    private Overheads(){}

    /** Overhead protection prayers with their Prayer level requirements. */
    @Getter @RequiredArgsConstructor
    public enum Overhead {
        MISSILES("Missiles", 40), MAGIC("Magic", 37), MELEE("Melee", 43);

        private final String shortName;
        private final int level;

        @Override public String toString(){ return "Protect from " + shortName; }
    }

    /**
     * One recommendation: the prayer to start on (null for none), every prayer the fight switches between, why, and
     * the advised overheads left out because they are excluded.
     */
    @Value
    public static class Advice {
        Overhead prayer;
        /** Every overhead used in the fight in priority order, including {@link #prayer}; empty when none is. */
        List<Overhead> switches;
        String note;
        List<Overhead> excluded;

        public boolean isSwitching(){ return switches.size() > 1; }

        /** Short form for the result view, such as "Protect from Magic" or "Switch: Magic / Missiles". */
        public String summary(){
            if(isSwitching())
                return "Switch: " + switches.stream().map(Overhead::getShortName).collect(Collectors.joining(" / "));
            return prayer != null ? prayer.toString() : excluded.isEmpty() ? "None needed" : "No overhead";
        }

        /** This advice without the overheads named in {@code names} (lower-case prayer names). */
        public Advice without(Set<String> names){
            List<Overhead> kept = new ArrayList<>();
            List<Overhead> dropped = new ArrayList<>(excluded);
            for(var o : switches)
                (names.contains(o.toString().toLowerCase(Locale.ROOT)) ? dropped : kept).add(o);
            return dropped.size() == excluded.size() ? this
                : new Advice(kept.isEmpty() ? null : kept.get(0), Collections.unmodifiableList(kept), note, dropped);
        }
    }

    /** The first rule naming this target, with a melee setup's own advice when it has one; null when none does. */
    public static Advice recommend(Monster monster, Combat cls){
        String n = monster.getLowerName();
        for(var element : RULES){
            var rule = element.getAsJsonObject();
            if(!names(rule, n)) continue;
            // A rule without a note lists a form that has no advice.
            if(!rule.has("note")) return null;
            JsonObject chosen = cls == Combat.MELEE && rule.has("melee") ? rule.getAsJsonObject("melee") : rule;
            List<Overhead> prayers = new ArrayList<>();
            if(chosen.has("prayers"))
                chosen.getAsJsonArray("prayers").forEach(p -> prayers.add(Overhead.valueOf(p.getAsString())));
            return new Advice(prayers.isEmpty() ? null : prayers.get(0), Collections.unmodifiableList(prayers),
                chosen.get("note").getAsString(), Collections.emptyList());
        }
        return null;
    }

    private static boolean names(JsonObject rule, String name){
        for(var element : rule.getAsJsonArray("names")){
            String base = element.getAsString();
            if(base.startsWith("prefix:") ? name.startsWith(base.substring(7))
                : name.equals(base) || name.startsWith(base + " ("))
                return true;
        }
        return false;
    }
}
