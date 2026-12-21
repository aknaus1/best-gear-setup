package com.bestgearsetup.ui;

import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.calc.Style;
import com.bestgearsetup.data.Monster;
import java.util.*;

/** One weapon per style and monster variant. The last entry is the last setup explicitly picked. */
final class SetupPicks {
    private final BestGearSetupPlugin plugin;
    private final String key;
    final Map<Style.Type, Integer> weapons = new LinkedHashMap<>();
    Style.Type latest;

    SetupPicks(BestGearSetupPlugin plugin, Monster target){
        this.plugin = plugin;
        key = "setupPick_" + target.getId() + "_" + Integer.toHexString(target.getName().hashCode());
        String saved = plugin.setupPicks(key);
        if(saved == null) return;
        for(String entry : saved.split(",")){
            var pair = entry.split("=", 2);
            if(pair.length == 2){
                try {
                    var type = Style.Type.valueOf(pair[0]);
                    weapons.put(type, Integer.valueOf(pair[1]));
                    latest = type;
                } catch(IllegalArgumentException ignored){
                    // Skip an obsolete style or invalid item id.
                }
            }
        }
    }

    void save(Style.Type style, int id){
        latest = style;
        weapons.remove(style);
        weapons.put(style, id);
        var saved = new StringJoiner(",");
        weapons.forEach((type, weapon) -> saved.add(type + "=" + weapon));
        plugin.setConfig(key, saved.toString());
    }
}
