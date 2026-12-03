package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import com.google.gson.*;

/** Describes how the selected temporary boss phase changes the calculation. */
public final class EncounterPhases
{
	/** The note for each phase that applies, by Phase name. */
	private static final JsonObject NOTES = Names.load("/com/bestgearsetup/phase-notes.json");

	private EncounterPhases()
	{
	}

	public static boolean applies(Monster monster, Phase phase)
	{
		return Rules.phaseApplies(monster, phase);
	}

	/**
	 * Apply phase-dependent target stats. Yama's Magic defence bonus is +60 while his primary target uses
	 * Magic and -30 while they use Melee (Wiki), except in his enraged phase. Only magic attacks read it, so
	 * when the player is his target a magic setup always faces +60; -30 applies only when a partner tanks
	 * with Melee while the player casts.
	 */
	public static void applyStats(Monster monster)
	{
		if (Rules.yamaTankDependent(monster))
		{
			monster.setDefMagic(monster.getPhase() == Phase.YAMA_MELEE_TANK ? -30 : 60);
		}
	}

	/** A summary for the search notes, or null when the standard state is selected. */
	public static String describe(Monster monster)
	{
		Phase phase = monster.getPhase();
		if (phase == Phase.STANDARD)
		{
			return Rules.yamaTankDependent(monster)
				? "Yama: you are his target, so magic setups face +60 Magic defence (\"Partner tanks with Melee\": -30)."
				: null;
		}
		if (!applies(monster, phase))
		{
			return "Boss phase \"" + phase + "\" does not apply to this target and is ignored.";
		}
		JsonElement note = NOTES.get(phase.name());
		return note == null ? null : note.getAsString();
	}
}
