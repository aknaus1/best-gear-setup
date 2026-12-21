package com.bestgearsetup.data;

import com.google.common.collect.Iterables;
import java.util.*;
import java.util.stream.Stream;
import lombok.Getter;

/** The monster picker and NPC indexes for one immutable game snapshot. */
public class MonsterCatalog {
    @Getter private final List<Summary> monsters;
    private final Map<Integer, Summary> monstersById = new HashMap<>();
    /** Variants grouped by base name, in bundle order of each group's first variant. */
    private final List<MonsterGroup> groups = new ArrayList<>();
    /** The same groups holding only their boss variants. */
    private final List<MonsterGroup> bossGroups = new ArrayList<>();

    MonsterCatalog(List<Summary> source){
        monsters = Collections.unmodifiableList(new ArrayList<>(source));
        Map<String, List<Summary>> byBase = new LinkedHashMap<>();
        Map<String, List<Summary>> bossesByBase = new LinkedHashMap<>();
        for(Summary m : this.monsters){
            for(int id : m.getIds()) monstersById.putIfAbsent(id, m);
            String base = MonsterGroup.baseName(m.getName());
            byBase.computeIfAbsent(base, k -> new ArrayList<>()).add(m);
            if(m.isBoss())
                bossesByBase.computeIfAbsent(base, k -> new ArrayList<>()).add(m);
        }
        byBase.forEach((base, variants) -> groups.add(new MonsterGroup(base, variants)));
        bossesByBase.forEach((base, variants) -> bossGroups.add(new MonsterGroup(base, variants)));
    }

    /**
     * Find the monster variant for an in-game NPC: exact NPC id first, then name and level fallbacks.
     * Normal variants take precedence over special versions at every fallback tier.
     */
    public Summary matchNpc(int npcId, String npcName, int combatLevel){
        Summary byId = monstersById.get(npcId);
        if(byId != null) return byId;
        if(npcName == null) return null;
        String name = npcName.toLowerCase(Locale.ROOT).trim();
        var normal = new Summary[4];
        var special = new Summary[4];
        for(Summary m : monsters){
            String n = m.getName();
            int tier;
            if(n.equals(name))
                tier = m.getCombatLevel() == combatLevel ? 0 : 2;
            else if(n.startsWith(name + " ("))
                tier = m.getCombatLevel() == combatLevel ? 1 : 3;
            else
                continue;
            Summary[] candidates = MonsterGroup.specialVersion(n) ? special : normal;
            if(candidates[tier] == null) candidates[tier] = m;
        }
        return Stream.of(normal, special).flatMap(Arrays::stream).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * Case-insensitive substring search over monster groups, matching the base name or any variant's full
     * name; exact and prefix matches rank first.
     *
     * @param bossesOnly search only bosses, each group holding only its boss variants
     */
    public List<MonsterGroup> searchMonsterGroups(String query, int limit, boolean bossesOnly){
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        if(q.isEmpty()) return new ArrayList<>();
        // Exact, prefix and substring matches.
        List<List<MonsterGroup>> ranked = Arrays.asList(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for(var group : bossesOnly ? bossGroups : groups){
            int rank = matchRank(group.getName(), q);
            for(Summary variant : group.getVariants())
                rank = Math.min(rank, matchRank(variant.getName(), q));
            if(rank < ranked.size()) ranked.get(rank).add(group);
        }
        List<MonsterGroup> out = new ArrayList<>();
        ranked.forEach(out::addAll);
        return out.size() > limit ? new ArrayList<>(out.subList(0, limit)) : out;
    }

    /** 0 for an exact match, 1 for a prefix, 2 for a substring, 3 for none. */
    private static int matchRank(String name, String q){
        return name.equals(q) ? 0 : name.startsWith(q) ? 1 : name.contains(q) ? 2 : 3;
    }

    /**
     * The group a variant belongs to, restricted to bosses when asked and the variant is one; a target outside
     * the bundled list forms a group of its own.
     */
    public MonsterGroup groupOf(Summary monster, boolean bossesOnly){
        for(var group : bossesOnly ? Iterables.concat(bossGroups, groups) : groups)
            if(group.contains(monster)) return group;
        return MonsterGroup.single(monster);
    }
}
