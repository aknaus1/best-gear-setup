package com.bestgearsetup.data;

import java.util.*;
import lombok.Getter;

/**
 * The bundled variants of one monster ("abyssal sire (phase 1)", "abyssal sire (phase 2)"...), searched as
 * a single entry. Variants share the name left after removing their trailing parenthesised versions.
 */
public final class MonsterGroup {
    /** Lower-case base name shared by every variant. */
    @Getter private final String name;
    /** Variants in natural version order ("delve 2" before "delve 10"). */
    @Getter private final List<Summary> variants;
    /** The variant selected when the group is picked: a normal boss, then a normal variant when possible. */
    @Getter private final Summary primary;

    MonsterGroup(String name, List<Summary> bundleOrder){
        this.name = name;
        if(bundleOrder.size() == 1){
            primary = bundleOrder.get(0);
            variants = List.of(primary);
            return;
        }
        // Prefer normal before special and bosses within each tier. Keep bundle order on ties.
        Summary best = bundleOrder.get(0);
        int bestRank = 4;
        for(Summary variant : bundleOrder){
            int rank = (specialVersion(variant.getName()) ? 2 : 0) + (variant.isBoss() ? 0 : 1);
            if(rank < bestRank){
                best = variant;
                bestRank = rank;
                if(rank == 0) break;
            }
        }
        primary = best;
        List<Summary> sorted = new ArrayList<>(bundleOrder);
        sorted.sort(Comparator.comparing(this::sortKey, MonsterGroup::compareNatural));
        this.variants = Collections.unmodifiableList(sorted);
    }

    /** Versions from temporary game modes or arenas are not the default encounter. */
    static boolean specialVersion(String name){
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("(echo)") || lower.contains("(deadman)")
            || lower.contains("(nightmare zone)") || lower.contains("(pvm arena)");
    }

    /** A group of one, for a target that is not in the bundled list. */
    static MonsterGroup single(Summary monster){
        return new MonsterGroup(baseName(monster.getName()), Collections.singletonList(monster));
    }

    public String getDisplayName(){ return Game.titleCase(name); }

    public boolean isBoss(){ return variants.stream().anyMatch(Summary::isBoss); }

    public boolean contains(Summary monster){ return variants.contains(monster); }

    public int getMinCombatLevel(){ return variants.stream().mapToInt(Summary::getCombatLevel).min().orElse(0); }

    public int getMaxCombatLevel(){ return variants.stream().mapToInt(Summary::getCombatLevel).max().orElse(0); }

    /** "Phase 3 (stage 1)", "Delve 1, NPC 14708"; "Standard" for the variant without a version. */
    public String versionLabel(Summary variant){
        String label = sortKey(variant);
        return label.isEmpty() ? "Standard" : label;
    }

    private String sortKey(Summary variant){
        String full = variant.getName();
        String rest = full.startsWith(name) ? full.substring(name.length()).trim() : full;
        List<String> parts = new ArrayList<>();
        for(String part : versions(rest))
            parts.add(part.startsWith("npc ") ? "NPC" + part.substring(3)
                : Character.toUpperCase(part.charAt(0)) + part.substring(1));
        return String.join(", ", parts);
    }

    /**
     * The name without its trailing parenthesised versions: "doom of mokhaiotl (delve 1) (npc 14708)" and
     * "abyssal sire (phase 3 (stage 1))" become "doom of mokhaiotl" and "abyssal sire".
     */
    static String baseName(String name){
        String base = name.trim();
        while(base.endsWith(")")){
            int open = matchingOpen(base);
            if(open <= 0) break;
            base = base.substring(0, open).trim();
        }
        return base.isEmpty() ? name.trim() : base;
    }

    /** Top-level parenthesised groups, without their outer parentheses. */
    private static List<String> versions(String suffix){
        List<String> out = new ArrayList<>();
        int depth = 0, start = -1;
        for(int i = 0; i < suffix.length(); i++){
            char c = suffix.charAt(i);
            if(c == '(' && depth++ == 0)
                start = i + 1;
            else if(c == ')' && depth > 0 && --depth == 0 && i > start)
                out.add(suffix.substring(start, i).trim());
        }
        out.removeIf(String::isEmpty);
        return out;
    }

    private static int matchingOpen(String s){
        int depth = 0;
        for(int i = s.length() - 1; i >= 0; i--){
            char c = s.charAt(i);
            if(c == ')')
                depth++;
            else if(c == '(' && --depth == 0)
                return i;
        }
        return -1;
    }

    /** Case-insensitive order that compares digit runs by value. */
    static int compareNatural(String a, String b){
        String x = a.toLowerCase(Locale.ROOT), y = b.toLowerCase(Locale.ROOT);
        int i = 0, j = 0;
        while(i < x.length() && j < y.length()){
            char cx = x.charAt(i);
            char cy = y.charAt(j);
            if(Character.isDigit(cx) && Character.isDigit(cy)){
                int ei = i, ej = j;
                while(ei < x.length() && Character.isDigit(x.charAt(ei))) ei++;
                while(ej < y.length() && Character.isDigit(y.charAt(ej))) ej++;
                String nx = x.substring(i, ei).replaceFirst("^0+(?=.)", "");
                String ny = y.substring(j, ej).replaceFirst("^0+(?=.)", "");
                int cmp = nx.length() != ny.length() ? Integer.compare(nx.length(), ny.length()) : nx.compareTo(ny);
                if(cmp != 0) return cmp;
                i = ei;
                j = ej;
            } else {
                if(cx != cy) return Character.compare(cx, cy);
                i++;
                j++;
            }
        }
        return Integer.compare(x.length() - i, y.length() - j);
    }

    @Override public String toString(){ return getDisplayName(); }
}
