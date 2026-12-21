package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import static com.bestgearsetup.calc.Scaling.*;
import static com.bestgearsetup.calc.Dragonfire.*;

/** Explanations for a single-target search. The planner only needs the underlying mechanics. */
public final class SearchNotes {
    private SearchNotes(){}

    /** One-line summary of the applied scaling, or null for non-raid targets. */
    public static String scaling(Monster base, Monster scaled, Settings s){
        switch(raid(base)){
            case COX:
                return String.format("CoX scaling: party %d, highest combat %d, highest HP %d%s; HP %d -> %d, Defence %d -> %d.",
                    clamp(s.getPartySize(), 1, 100), clamp(s.getPartyMaxCombat(), 3, 126), s.getPartyMaxHitpoints(),
                    s.isCoxChallengeMode() ? ", Challenge Mode" : "", base.getHitpoints(), scaled.getHitpoints(),
                    base.getDefenceLevel(), scaled.getDefenceLevel());
            case TOB:
            case TOB_ENTRY:
                if(base.getHitpoints() <= 0) return null;
                return String.format("ToB %sHP scaling: party %d (%s); HP %d -> %d.",
                    raid(base) == Raid.TOB_ENTRY ? "entry-mode " : "", s.getPartySize(),
                    raid(base) == Raid.TOB_ENTRY ? "1-5" : "below 3 counts as 3",
                    base.getHitpoints(), scaled.getHitpoints());
            case TOA:
                return String.format("ToA scaling: raid level %d, path level %d, party %d; HP %d -> %d%s.",
                    clamp(s.getToaRaidLevel(), 0, 600), clamp(s.getToaPathLevel(), 0, 6), clamp(s.getPartySize(), 1, 8),
                    base.getHitpoints(), scaled.getHitpoints(),
                    scaled.getToaRaidLevel() > 0 ? ", defence roll x" + (250 + scaled.getToaRaidLevel()) + "/250" : "");
            case TFA:
                return String.format("TFA HP scaling: party %d%s; HP %d -> %d.", clamp(s.getPartySize(), 1, 8),
                    s.getPartySize() < 2 ? " (a solo counts as 2)" : "", base.getHitpoints(), scaled.getHitpoints());
            default:
                if(Rules.toa(base)) return "ToA: this puzzle-room target uses its unscaled stats.";
                return null;
        }
    }

    /** Summary of the active protection assumptions for the lookup. */
    public static String dragonfire(Monster monster, Limits settings){
        if(!applies(monster)) return null;
        String base = "Fire protection required: " + (settings.getAntifire() == Antifire.NONE
            ? "no antifire (excluded in Rules)" : settings.getAntifire().toString())
            + (settings.isProtectMagic() ? " + Protect from Magic (requires 37 Prayer). " : ". ");
        String n = name(monster);
        String key = wyvern(monster) ? "wyvern" : n.startsWith("vorkath") ? "vorkath"
            : n.startsWith("king black dragon") ? "king black dragon"
            : n.startsWith("galvek") || n.startsWith("elvarg") ? "quest dragon" : null;
        if(key != null) return base + Mitigation.note(key);
        return (base + (metal(monster) ? "Metal dragons and drakes ignore Protect from Magic. " : "")
            + (n.contains("brutal") ? "Brutal dragons also have a separate magic attack." : "")).trim();
    }

    /** A summary for the search notes, or null when the standard state is selected. */
    public static String phase(Monster monster){
        Phase phase = monster.getPhase();
        if(phase == Phase.STANDARD)
            return Rules.yamaTankDependent(monster) ? Mitigation.note("yama target") : null;
        if(!EncounterPhases.applies(monster, phase))
            return "Boss phase \"" + phase + "\" does not apply to this target and is ignored.";
        return Mitigation.note(phase.name());
    }
}
