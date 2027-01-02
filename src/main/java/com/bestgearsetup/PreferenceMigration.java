package com.bestgearsetup;

import static com.bestgearsetup.Options.*;
import java.util.*;
import java.util.function.UnaryOperator;
import net.runelite.client.config.ConfigManager;

/** One-time migration also handles defaults RuneLite writes before plugin startup. */
final class PreferenceMigration {

static final String MARKER="compactSettingsMigrated";
private PreferenceMigration(){}

/**
 * The one inventory toggle became three under new keys, so only an install from before still stores the old one:
 * all three take its value, over the defaults RuneLite has written by now, and it is dropped. Each profile has
 * its own.
 */
static void inventoryHighlights(ConfigManager config){
	String old=config.getConfiguration(GROUP,OLD_INV);
	if(old!=null){
		for(var key : List.of(INV_GEAR,INV_SPEC,INV_OTHER))
			config.setConfiguration(GROUP,key,Boolean.parseBoolean(old));
		config.unsetConfiguration(GROUP,OLD_INV);
	}
}

static Map<String,Object> plan(UnaryOperator<String> old){
	var changes=new LinkedHashMap<String,Object>();
	// Players updating from before the guide, whose settings were already migrated, know the panel: only a fresh
	// install opens it, and it stays unseen until closed.
	boolean migrated="true".equals(old.apply(MARKER));
	if(old.apply(GUIDE_KEY)==null) changes.put(GUIDE_KEY,migrated);
	if(migrated) return changes;
	// Legacy false was the default, not evidence that the user intended a permanent override.
	var mode=old.apply("taskMode");
	if("true".equals(old.apply(ON_TASK_KEY)) && (mode==null || "AUTO".equals(mode))){
		changes.put("taskMode",AutoState.ON);
	}
	Map.of("raidPartySize","1","toaRaidLevel","0","toaPathLevel","0","coxChallengeMode","false").forEach((key,normal) -> {
		var value=old.apply(key);
		if(value!=null && !value.equals(normal)) changes.put("autoRaid",false);
	});
	changes.put(MARKER,true);
	return changes;
}
}
