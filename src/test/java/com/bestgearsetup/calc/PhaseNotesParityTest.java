package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.Phase;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.Test;

/** The phase notes moved into phase-notes.json must read exactly as the original switch did. */
public class PhaseNotesParityTest
{
	@Test
	public void notesMatchTheOriginalSwitch()
	{
		JsonObject notes = Names.load("/com/bestgearsetup/phase-notes.json");
		for (Phase phase : Phase.values())
		{
			JsonElement note = notes.get(phase.name());
			assertEquals(phase.name(), legacy(phase), note == null ? null : note.getAsString());
		}
	}

	/** Verbatim copy of EncounterPhases.describe's switch before the move. */
	private static String legacy(Phase phase)
	{
		switch (phase)
		{
			case HUEYCOATL_PILLAR:
				return "Hueycoatl pillar: each hit deals 30% more damage after the tail caps.";
			case ROYAL_TITANS_OUT_OF_MELEE:
				return "Royal Titans out of melee range: ranged attack rolls are multiplied by 6.";
			case ABYSSAL_SIRE_TRANSITION:
				return "Abyssal Sire transition: each hit is halved.";
			case MOKHAIOTL_SHIELDED:
				return "Mokhaiotl shielded: only demonbane attacks deal damage; they always hit.";
			case MOKHAIOTL_BURROWING:
				return "Mokhaiotl burrowing: every attack hits.";
			case TD_UNSHIELDED:
				return "Tormented Demon unshielded: always hit, no fire-shield reduction, heavy-hitting attacks gain damage.";
			case TD_DEFENCELESS:
				return "Tormented Demon defenceless: attacks always hit but the fire shield still reduces damage.";
			case YAMA_MELEE_TANK:
				return "Yama: your partner tanks with Melee, so his Magic defence is -30.";
			default:
				return null;
		}
	}
}
