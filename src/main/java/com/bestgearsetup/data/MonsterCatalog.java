package com.bestgearsetup.data;

import com.google.common.collect.Iterables;
import java.util.*;
import lombok.Getter;

/** The monster picker and NPC indexes for one immutable game snapshot. */
public class MonsterCatalog {

@Getter private final List<Summary> monsters;
private final Map<Integer,Summary> monstersById=new HashMap<>();
/** Variants grouped by base name, in bundle order of each group's first variant. */
private final List<MonsterGroup> groups=new ArrayList<>();
/** The same groups holding only their boss variants. */
private final List<MonsterGroup> bossGroups=new ArrayList<>();

MonsterCatalog(List<Summary> source){
	monsters=Collections.unmodifiableList(new ArrayList<>(source));
	var byBase=new LinkedHashMap<String,List<Summary>>();
	var bossesByBase=new LinkedHashMap<String,List<Summary>>();
	for(Summary m : this.monsters){
		for(int id : m.getIds()) monstersById.putIfAbsent(id,m);
		String base=MonsterGroup.baseName(m.getName());
		byBase.computeIfAbsent(base,k -> new ArrayList<>()).add(m);
		if(m.isBoss())
			bossesByBase.computeIfAbsent(base,k -> new ArrayList<>()).add(m);
	}
	byBase.forEach((base,variants) -> groups.add(new MonsterGroup(base,variants)));
	bossesByBase.forEach((base,variants) -> bossGroups.add(new MonsterGroup(base,variants)));
}

/**
 * Find the monster variant for an in-game NPC: exact NPC id first, then name and level fallbacks.
 * Normal variants take precedence over special versions at every fallback tier.
 */
public Summary matchNpc(int npcId,String npcName,int combatLevel){
	Summary byId=monstersById.get(npcId);
	if(byId!=null) return byId;
	if(npcName==null) return null;
	String name=npcName.toLowerCase(Locale.ROOT).trim();
	String prefix=name+" (";
	Summary best=null;
	int bestRank=Integer.MAX_VALUE;
	for(Summary m : monsters){
		String n=m.getName();
		boolean exact=n.equals(name);
		if(!exact && !n.startsWith(prefix)) continue;
		// Prefer a normal version, then a matching level, then an exact name. Keep bundle order on ties.
		int rank=(MonsterGroup.specialVersion(n) ? 4 : 0)+(m.getCombatLevel()==combatLevel ? 0 : 2)+(exact ? 0 : 1);
		if(rank<bestRank){
			best=m;
			bestRank=rank;
		}
	}
	return best;
}

/**
 * Case-insensitive substring search over monster groups, matching the base name or any variant's full
 * name; exact and prefix matches rank first.
 *
 * @param bossesOnly search only bosses, each group holding only its boss variants
 */
public List<MonsterGroup> searchMonsterGroups(String query,int limit,boolean bossesOnly){
	String q=query==null ? "" : query.toLowerCase(Locale.ROOT).trim();
	if(q.isEmpty()) return new ArrayList<>();
	// Exact, prefix and substring matches.
	List<List<MonsterGroup>> ranked=Arrays.asList(new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
	for(var group : bossesOnly ? bossGroups : groups){
		int rank=group.matchRank(q);
		if(rank<ranked.size()) ranked.get(rank).add(group);
	}
	// Prefer a boss among equally close prefixes (Blood Moon before Blood Blamish Snail).
	ranked.get(1).sort(Comparator.comparing(MonsterGroup::isBoss).reversed());
	return ranked.stream().flatMap(List::stream).limit(limit).collect(java.util.stream.Collectors.toList());
}

/**
 * The group a variant belongs to, restricted to bosses when asked and the variant is one; a target outside
 * the bundled list forms a group of its own.
 */
public MonsterGroup groupOf(Summary monster,boolean bossesOnly){
	for(var group : bossesOnly ? Iterables.concat(bossGroups,groups) : groups)
		if(group.contains(monster)) return group;
	return MonsterGroup.single(monster);
}
}
