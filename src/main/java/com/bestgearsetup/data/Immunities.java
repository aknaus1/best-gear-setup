package com.bestgearsetup.data;

import com.google.gson.*;
import java.util.*;
import lombok.Value;

/**
 * Poison, venom, freeze and burn immunities from a bundled snapshot of the OSRS Wiki's monster
 * infoboxes (tools/wiki_status_immunities.py), consulted by NPC id, then by the variant's
 * base name. Target flags supplement the snapshot and serve as a fallback when no Wiki entry exists.
 */
public final class Immunities {
    /** Burn severities a target can resist: a burn is blocked when its severity is at most the immunity. */
    public static final int BURN_NONE = 0, BURN_WEAK = 1, BURN_NORMAL = 2, BURN_STRONG = 3;

    private static final String RESOURCE = "/com/bestgearsetup/status-immunities.json";
    private static volatile Map<String, int[]> byId;
    private static volatile Map<String, int[]> byName;

    private Immunities(){}

    @Value
    public static class Immunity {
        boolean poisonImmune, venomImmune;
        /** Venom applied to this target becomes poison. */
        boolean venomBecomesPoison;
        /** Freeze resistance in percent, or -1 when unknown. */
        int freezeResistance;
        /** Highest burn severity this target ignores (0 = none). */
        int burnImmunity;
    }

    /** The last target looked up and its answer: a search asks about the same target for every setup it scores. */
    private static volatile Lookup last;

    @Value
    private static class Lookup {
        Monster monster;
        int id;
        String name;
        boolean poison, venom;
        Immunity immunity;
    }

    public static Immunity of(Monster m){
        Lookup l = last;
        if(l != null && l.monster == m && l.id == m.getId() && l.name.equals(m.getName())
            && l.poison == m.isImmunePoison() && l.venom == m.isImmuneVenom()) return l.immunity;
        var immunity = lookUp(m);
        last = new Lookup(m, m.getId(), m.getName(), m.isImmunePoison(), m.isImmuneVenom(), immunity);
        return immunity;
    }

    private static Immunity lookUp(Monster m){
        load();
        var record = byId.get(Integer.toString(m.getId()));
        if(record == null){
            String name = m.getName().toLowerCase(Locale.ROOT);
            int bracket = name.indexOf(" (");
            record = byName.get(bracket > 0 ? name.substring(0, bracket) : name);
        }
        if(record == null)
            return new Immunity(m.isImmunePoison(), m.isImmuneVenom(), m.isImmuneVenom() && !m.isImmunePoison(),
                -1, BURN_NONE);
        boolean poison = record[0] >= 100 || m.isImmunePoison(), venomPoisons = record[1] == -2;
        boolean venom = venomPoisons || record[1] >= 100 || m.isImmuneVenom();
        return new Immunity(poison, venom, venom && !poison, record[2], Math.max(0, record[3]));
    }

    private static void load(){
        if(byId != null) return;
        synchronized(Immunities.class){
            if(byId != null) return;
            Map<String, int[]> ids = new HashMap<>();
            Map<String, int[]> names = new HashMap<>();
            try {
                var root = Names.load(RESOURCE);
                read(root.getAsJsonObject("ids"), ids);
                read(root.getAsJsonObject("names"), names);
            } catch(Exception ex){
                // Fall back to the target's flags alone.
                ids.clear();
                names.clear();
            }
            byName = Collections.unmodifiableMap(names);
            byId = Collections.unmodifiableMap(ids);
        }
    }

    private static void read(JsonObject object, Map<String, int[]> out){
        if(object == null) return;
        for(var e : object.entrySet()){
            var a = e.getValue().getAsJsonArray();
            var values = new int[4];
            for(int i = 0; i < 4 && i < a.size(); i++) values[i] = a.get(i).getAsInt();
            out.put(e.getKey(), values);
        }
    }
}
