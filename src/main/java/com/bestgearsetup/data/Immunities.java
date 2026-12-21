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
public static final int BURN_NONE=0, BURN_WEAK=1, BURN_NORMAL=2, BURN_STRONG=3;

private static final String RESOURCE="/com/bestgearsetup/status-immunities.json";
/** Publish both indexes together on the first cache miss, even if the resource is unavailable. */
private static final class Index {
    static final Map<String,int[]> ids=new HashMap<>(), names=new HashMap<>();

    static {
        try {
            var data = Names.load(RESOURCE);
            read(data.getAsJsonObject("ids"), ids);
            read(data.getAsJsonObject("names"), names);
        } catch(Exception ex){
            // Fall back to the target's flags alone.
            ids.clear();
            names.clear();
        }
    }
}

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
    var record = Index.ids.get(Integer.toString(m.getId()));
    if(record == null){
        String name = m.getLowerName();
        int bracket = name.indexOf(" (");
        record = Index.names.get(bracket > 0 ? name.substring(0,bracket) : name);
    }
    boolean poison = m.isImmunePoison() || record != null && record[0] >= 100;
    boolean venom = m.isImmuneVenom() || record != null && (record[1] == -2 || record[1] >= 100);
    return new Immunity(poison, venom, venom && !poison, record == null ? -1 : record[2],
        record == null ? BURN_NONE : Math.max(0, record[3]));
}

private static void read(JsonObject object, Map<String,int[]> out){
    if(object == null) return;
    for(var e : object.entrySet()){
        var a = e.getValue().getAsJsonArray();
        var values = new int[4];
        for(int i = 0; i < 4 && i < a.size(); i++) values[i] = a.get(i).getAsInt();
        out.put(e.getKey(), values);
    }
}
}
