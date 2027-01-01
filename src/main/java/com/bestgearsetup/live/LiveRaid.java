package com.bestgearsetup.live;

import com.bestgearsetup.calc.Scaling;
import com.bestgearsetup.data.*;
import java.util.*;
import net.runelite.api.Client;
import static net.runelite.api.gameval.VarbitID.*;

/** Raid scaling read once from the matching live raid; never written to planning configuration. */
public final class LiveRaid {

public final Map<String,Object> values=new HashMap<>();
public int maxCombat;
public boolean raidDetected;

/** The values a search reads, compared by value. */
public List<Object> key(){return Arrays.asList(values,maxCombat);}

public static LiveRaid read(Client client,Summary summary){
	var live=new LiveRaid();
	var raid=Scaling.raid(summary.asMonster());
	int size=0;
	if(raid==Scaling.Raid.COX && client.getVarbitValue(RAIDS_CLIENT_INDUNGEON)==1){
		size=client.getVarbitValue(RAIDS_CLIENT_PARTYSIZE_SCALED);
		if(size<1) size=client.getVarbitValue(RAIDS_CLIENT_PARTYSIZE);
		live.values.put("coxChallengeMode",client.getVarbitValue(RAIDS_CHALLENGE_MODE)==1);
		live.maxCombat=client.getVarbitValue(RAIDS_CLIENT_HIGHESTCOMBAT);
	} else if(raid==Scaling.Raid.TOA && client.getVarbitValue(TOA_CLIENT_PARTYSTATUS)>0){
		size=party(client,TOA_CLIENT_P0,TOA_CLIENT_P7);
		live.values.put("toaRaidLevel",Math.max(0,Math.min(600,client.getVarbitValue(TOA_CLIENT_RAID_LEVEL))));
		String name=summary.getName().toLowerCase(Locale.ROOT);
		int path=name.contains("zebak") ? TOA_CLIENT_CRONDIS_LEVEL : name.contains("kephri") ? TOA_CLIENT_SCABARAS_LEVEL
			: name.contains("akkha") ? TOA_CLIENT_HET_LEVEL : name.contains("ba-ba") ? TOA_CLIENT_APMEKEN_LEVEL : -1;
		if(path>=0) live.values.put("toaPathLevel",Math.max(0,Math.min(6,client.getVarbitValue(path))));
	} else if((raid==Scaling.Raid.TOB || raid==Scaling.Raid.TOB_ENTRY)
		&& client.getVarbitValue(TOB_CLIENT_PARTYSTATUS)>0){
		size=party(client,TOB_CLIENT_P0,TOB_CLIENT_P4);
	}
	if(size<1||size>100)return new LiveRaid();
	live.values.put("raidPartySize",size);
	live.raidDetected=true;
	return live;
}

// Both raids store consecutive party slots. Empty slots can occur anywhere.
private static int party(Client client,int first,int last){
	int size=0;
	for(int id=first;id<=last;id++)if(client.getVarbitValue(id)>0)size++;
	return size;
}
}
