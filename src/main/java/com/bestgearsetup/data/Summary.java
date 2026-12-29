package com.bestgearsetup.data;

import java.util.*;
import java.util.stream.Collectors;
import lombok.Data;

/**
 * Entry in the bundled monster list. The id is an in-game NPC id.
 */
@Data
public class Summary {

private int id;
private String name;
private int combatLevel;
private boolean boss;
private List<String> attributes;
/** Every NPC id of this variant; a single-id entry may list only {@link #id}. */
private List<Integer> ids;

public List<Integer> getIds(){return ids==null || ids.isEmpty() ? Collections.singletonList(id) : ids;}

public List<String> getAttributes(){return attributes==null ? Collections.emptyList() : attributes;}

public String getName(){return name==null ? "" : name;}

/** The id, name and tags the encounter rules read, without loading the variant's full stats. */
public Monster asMonster(){
	var target=new Monster();
	target.setId(getId());
	target.setName(getName());
	target.setAttributes(getAttributes().stream().map(name -> {
		var attribute=new Monster.Attribute();
		attribute.setName(name);
		return attribute;
	}).collect(Collectors.toList()));
	return target;
}

/** Name with each word capitalised, for display. */
public String getDisplayName(){return Game.titleCase(getName());}

@Override public String toString(){return getDisplayName()+" (lvl "+combatLevel+")";}
}
