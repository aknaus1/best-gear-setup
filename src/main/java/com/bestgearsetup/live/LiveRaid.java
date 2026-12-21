package com.bestgearsetup.live;

import com.bestgearsetup.calc.Scaling;
import com.bestgearsetup.data.*;
import java.util.*;
import net.runelite.api.Client;
import static net.runelite.api.gameval.VarbitID.*;

/** Raid scaling read once from the matching live raid; never written to planning configuration. */
public final class LiveRaid {
    public final Map<String, Object> values = new HashMap<>();
    public int maxCombat;
    public boolean raidDetected;

    /** The values a search reads, compared by value. */
    public List<Object> key(){ return Arrays.asList(values, maxCombat); }

    static Monster target(Summary summary){
        Monster target = new Monster();
        target.setId(summary.getId()); target.setName(summary.getName());
        List<Monster.Attribute> attrs = new ArrayList<>();
        for(String name : summary.getAttributes()){
            var attribute = new Monster.Attribute(); attribute.setName(name); attrs.add(attribute);
        }
        target.setAttributes(attrs);
        return target;
    }

    public static LiveRaid read(Client client, Summary summary){
        var live = new LiveRaid();
        var raid = Scaling.raid(target(summary));
        int size = 0;
        if(raid == Scaling.Raid.COX && client.getVarbitValue(RAIDS_CLIENT_INDUNGEON) == 1){
            size = client.getVarbitValue(RAIDS_CLIENT_PARTYSIZE_SCALED);
            if(size < 1){ size = client.getVarbitValue(RAIDS_CLIENT_PARTYSIZE); }
            live.values.put("coxChallengeMode", client.getVarbitValue(RAIDS_CHALLENGE_MODE) == 1);
            live.maxCombat = client.getVarbitValue(RAIDS_CLIENT_HIGHESTCOMBAT);
        } else if(raid == Scaling.Raid.TOA && client.getVarbitValue(TOA_CLIENT_PARTYSTATUS) > 0){
            for(int id : new int[]{TOA_CLIENT_P0, TOA_CLIENT_P1, TOA_CLIENT_P2, TOA_CLIENT_P3,
                TOA_CLIENT_P4, TOA_CLIENT_P5, TOA_CLIENT_P6, TOA_CLIENT_P7}){ size += client.getVarbitValue(id) > 0 ? 1 : 0; }
            live.values.put("toaRaidLevel", Math.max(0, Math.min(600, client.getVarbitValue(TOA_CLIENT_RAID_LEVEL))));
            String name = summary.getName().toLowerCase(Locale.ROOT);
            int path = name.contains("zebak") ? TOA_CLIENT_CRONDIS_LEVEL : name.contains("kephri") ? TOA_CLIENT_SCABARAS_LEVEL
                : name.contains("akkha") ? TOA_CLIENT_HET_LEVEL : name.contains("ba-ba") ? TOA_CLIENT_APMEKEN_LEVEL : -1;
            if(path >= 0){ live.values.put("toaPathLevel", Math.max(0, Math.min(6, client.getVarbitValue(path)))); }
        } else if((raid == Scaling.Raid.TOB || raid == Scaling.Raid.TOB_ENTRY)
            && client.getVarbitValue(TOB_CLIENT_PARTYSTATUS) > 0){
            for(int id : new int[]{TOB_CLIENT_P0, TOB_CLIENT_P1, TOB_CLIENT_P2, TOB_CLIENT_P3, TOB_CLIENT_P4}){
                size += client.getVarbitValue(id) > 0 ? 1 : 0;
            }
        }
        if(size >= 1 && size <= 100){
            live.values.put("raidPartySize", size); live.raidDetected = true;
        } else {
            live.values.keySet().removeIf(key -> key.startsWith("toa") || key.equals("coxChallengeMode"));
            live.maxCombat = 0;
        }
        return live;
    }
}
