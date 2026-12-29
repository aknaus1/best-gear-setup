package com.bestgearsetup.data;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.*;
import lombok.*;

/**
 * Monster stats from the bundled OSRS Wiki snapshot (tools/wiki_monsters.py), in the plugin's monster
 * schema. Nothing is downloaded at runtime. Variants are keyed by name because several share an NPC id.
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class Monsters {

private static volatile Monsters instance;

@Getter private final List<Summary> summaries;
private final Map<String,Monster> byName;
/** Snapshot date (yyyy-mm-dd). */
@Getter private final String retrieved;

/** The snapshot as written by the tool. */
private static final class Snapshot {
	private String retrievedUtc;
	private List<Entry> monsters;
}

/** A monster record, which also lists every NPC id of the variant. */
private static final class Entry extends Monster {
	private List<Integer> ids;
}

public static Monsters get(Gson gson) throws IOException {
	var loaded=instance;
	return loaded==null ? load(gson) : loaded;
}

private static synchronized Monsters load(Gson gson) throws IOException {
	if(instance!=null) return instance;
	instance=WikiData.read(gson,"/com/bestgearsetup/wiki-monsters.json.gz",Snapshot.class,"monster",root -> {
		var summaries=new ArrayList<Summary>();
		var byName=new HashMap<String,Monster>();
		for(Entry monster : root.monsters){
			var summary=new Summary();
			summary.setId(monster.getId());
			summary.setName(monster.getName());
			summary.setCombatLevel(monster.getCombatLevel());
			summary.setBoss(monster.isBoss());
			summary.setIds(monster.ids);
			var attributes=new ArrayList<String>();
			if(monster.getAttributes()!=null) monster.getAttributes().forEach(a -> attributes.add(a.getName()));
			summary.setAttributes(attributes);
			summaries.add(summary);
			byName.put(monster.getName(),monster);
		}
		return new Monsters(Collections.unmodifiableList(summaries),byName,WikiData.date(root.retrievedUtc));
	});
	return instance;
}

/** A copy of the variant's stats, or null when the name is not in the snapshot. */
public Monster monster(String name){
	Monster m=byName.get(name);
	return m==null ? null : m.copy();
}
}
