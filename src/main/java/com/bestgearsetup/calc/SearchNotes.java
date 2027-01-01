package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import static com.bestgearsetup.calc.Scaling.*;
import static com.bestgearsetup.calc.Mitigation.note;
import static com.bestgearsetup.calc.Dragonfire.*;

/** Explanations for a single-target search. The planner only needs the underlying mechanics. */
public final class SearchNotes {

private SearchNotes(){}

/** One-line summary of the applied scaling, or null for non-raid targets. */
public static String scaling(Monster base,Monster scaled,Settings s){
	Raid raid=raid(base);
	if(raid==Raid.NONE) return Rules.toa(base) ? note("unscaled puzzle") : null;
	int party=s.getPartySize(), hp=base.getHitpoints(), scaledHp=scaled.getHitpoints();
	switch(raid){
		case COX:
			return String.format(note("cox scaling"),
				clamp(party,1,100),clamp(s.getPartyMaxCombat(),3,126),s.getPartyMaxHitpoints(),
				s.isCoxChallengeMode() ? ", Challenge Mode" : "",hp,scaledHp,
				base.getDefenceLevel(),scaled.getDefenceLevel());
		case TOB:
		case TOB_ENTRY:
			boolean entry=raid==Raid.TOB_ENTRY;
			if(hp<=0) return null;
			return String.format(note("tob scaling"),
				entry ? "entry-mode " : "",party,
				entry ? "1-5" : "below 3 counts as 3",
				hp,scaledHp);
		case TOA:
			return String.format(note("toa scaling"),
				clamp(s.getToaRaidLevel(),0,600),clamp(s.getToaPathLevel(),0,6),clamp(party,1,8),
				hp,scaledHp,
				scaled.getToaRaidLevel()>0 ? ", defence roll x"+(250+scaled.getToaRaidLevel())+"/250" : "");
		case TFA:
			return String.format(note("tfa scaling"),clamp(party,1,8),
				party<2 ? " (a solo counts as 2)" : "",hp,scaledHp);
		default: return null;
	}
}

/** Summary of the active protection assumptions for the lookup. */
public static String dragonfire(Monster monster,Limits settings){
	if(!applies(monster)) return null;
	String base=note("fire requirement")+(settings.getAntifire()==Antifire.NONE
		? note("excluded fire") : settings.getAntifire().toString())
		+ (settings.isProtectMagic() ? note("pray magic") : ". ");
	String n=name(monster);
	String key=wyvern(monster) ? "wyvern" : n.startsWith("vorkath") ? "vorkath"
		: n.startsWith("king black dragon") ? "king black dragon"
		: n.startsWith("galvek") || n.startsWith("elvarg") ? "quest dragon" : null;
	if(key!=null) return base+note(key);
	return (base+(metal(monster) ? note("metal fire") : "")
		+ (n.contains("brutal") ? note("brutal fire") : "")).trim();
}

/** A summary for the search notes, or null when the standard state is selected. */
public static String phase(Monster monster){
	Phase phase=monster.getPhase();
	if(phase==Phase.STANDARD)
		return Rules.yamaTankDependent(monster) ? note("yama target") : null;
	if(!EncounterPhases.applies(monster,phase))
		return "Boss phase \""+phase+"\" does not apply to this target and is ignored.";
	return note(phase.name());
}
}
