package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;

/** Describes how the selected temporary boss phase changes the calculation. */
public final class EncounterPhases {
    private EncounterPhases(){}

    public static boolean applies(Monster monster, Phase phase){ return Rules.phaseApplies(monster, phase); }

    /**
     * Apply phase-dependent target stats. Yama's Magic defence bonus is +60 while his primary target uses
     * Magic and -30 while they use Melee (Wiki), except in his enraged phase. Only magic attacks read it, so
     * when the player is his target a magic setup always faces +60; -30 applies only when a partner tanks
     * with Melee while the player casts.
     */
    public static void applyStats(Monster monster){
        if(Rules.yamaTankDependent(monster))
            monster.setDefMagic(monster.getPhase() == Phase.YAMA_MELEE_TANK ? -30 : 60);
    }
}
