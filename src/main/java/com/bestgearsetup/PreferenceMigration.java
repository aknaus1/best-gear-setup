package com.bestgearsetup;

import java.util.*;
import net.runelite.client.config.ConfigManager;

/** One-time migration also handles defaults RuneLite writes before plugin startup. */
final class PreferenceMigration {
    static final String MARKER = "compactSettingsMigrated";
    private PreferenceMigration(){}

    /**
     * The one inventory toggle became three under new keys, so only an install from before still stores the old one:
     * all three take its value, over the defaults RuneLite has written by now, and it is dropped. Each profile has
     * its own.
     */
    static void inventoryHighlights(ConfigManager config){
        String old = config.getConfiguration(Options.GROUP, Options.OLD_HIGHLIGHT_INVENTORY_KEY);
        if(old != null){
            for(String key : new String[]{Options.HIGHLIGHT_INVENTORY_GEAR_KEY, Options.HIGHLIGHT_INVENTORY_SPEC_KEY,
                Options.HIGHLIGHT_INVENTORY_OTHER_KEY})
                config.setConfiguration(Options.GROUP, key, Boolean.parseBoolean(old));
            config.unsetConfiguration(Options.GROUP, Options.OLD_HIGHLIGHT_INVENTORY_KEY);
        }
    }

    static Map<String, Object> plan(Map<String, String> old){
        Map<String, Object> changes = new LinkedHashMap<>();
        // Players updating from before the guide, whose settings were already migrated, know the panel: only a fresh
        // install opens it, and it stays unseen until closed.
        if(old.get(Options.GUIDE_KEY) == null){ changes.put(Options.GUIDE_KEY, "true".equals(old.get(MARKER))); }
        if("true".equals(old.get(MARKER))) return changes;
        // Legacy false was the default, not evidence that the user intended a permanent override.
        if("true".equals(old.get(Options.ON_TASK_KEY)) && (old.get("taskMode") == null || "AUTO".equals(old.get("taskMode")))){
            changes.put("taskMode", AutoState.ON);
        }
        for(var input : new String[][]{{"raidPartySize","1"},{"toaRaidLevel","0"},{"toaPathLevel","0"},{"coxChallengeMode","false"}})
            if(old.get(input[0]) != null && !input[1].equals(old.get(input[0]))){ changes.put("autoRaid", false); break; }
        changes.put(MARKER, true);
        return changes;
    }
}
