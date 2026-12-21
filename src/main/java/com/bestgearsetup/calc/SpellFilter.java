package com.bestgearsetup.calc;

import com.bestgearsetup.data.Spell;
import java.util.*;
import lombok.*;

/** Immutable blocked and forced autocast spell names, in their stored order. */
@Getter @EqualsAndHashCode
public final class SpellFilter {

public static final SpellFilter NONE=new SpellFilter(new LinkedHashSet<>(), new LinkedHashSet<>());

private final Set<String> blocked, forced;

/** Take ownership of the two fresh, normalized sets. Only this class constructs filters. */
private SpellFilter(Set<String> blocked, Set<String> forced){
    this.blocked = Collections.unmodifiableSet(blocked);
    this.forced = Collections.unmodifiableSet(forced);
}

public static SpellFilter of(Collection<String> blocked, Collection<String> forced){
    var blockedNames = names(blocked);
    var forcedNames = names(forced);
    forcedNames.removeAll(blockedNames);
    return blockedNames.isEmpty() && forcedNames.isEmpty() ? NONE : new SpellFilter(blockedNames, forcedNames);
}

public static SpellFilter parse(String blockedCsv, String forcedCsv){ return of(split(blockedCsv), split(forcedCsv)); }

public static String format(Collection<String> names){ return names == null ? "" : String.join(",", names); }

public boolean allows(Spell spell){
    if(spell == null) return true;
    String name = spell.getLowerName();
    return !blocked.contains(name) && (forced.isEmpty() || forced.contains(name));
}

public boolean isEmpty(){ return blocked.isEmpty() && forced.isEmpty(); }

public SpellFilter withRule(String name, SpellRule rule){
    name = normalize(name);
    if(name.isEmpty()) return this;
    Objects.requireNonNull(rule, "rule");
    boolean block=rule == SpellRule.BLOCK, force=rule == SpellRule.FORCE;
    if(blocked.contains(name) == block && forced.contains(name) == force) return this;
    var nextBlocked = new LinkedHashSet<>(blocked);
    var nextForced = new LinkedHashSet<>(forced);
    if(block) nextBlocked.add(name);
    else nextBlocked.remove(name);
    if(force) nextForced.add(name);
    else nextForced.remove(name);
    return nextBlocked.isEmpty() && nextForced.isEmpty() ? NONE : new SpellFilter(nextBlocked, nextForced);
}

@Override public String toString(){ return "SpellFilter{blocked=" + blocked + ", forced=" + forced + '}'; }

private static Set<String> names(Collection<String> source){
    Set<String> normalized = new LinkedHashSet<>();
    if(source == null) return normalized;
    for(String name : source){
        String value = normalize(name);
        if(!value.isEmpty()) normalized.add(value);
    }
    return normalized;
}

private static Collection<String> split(String csv){
    return csv == null ? Collections.emptyList() : Arrays.asList(csv.split(","));
}

private static String normalize(String name){ return name == null ? "" : name.trim().toLowerCase(Locale.ROOT); }
}
