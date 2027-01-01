package com.bestgearsetup.calc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.Phase;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.Test;

/** The notes moved into encounter-notes.json must read exactly as the original Java did. */
public class EncounterNotesParityTest
{
	/** Verbatim copies of the encounter, restriction, dragonfire, slayer and mitigation-rule notes before the move. */
	private static final Map<String, String> LEGACY = new LinkedHashMap<>();

	static
	{
		LEGACY.put("unscaled puzzle", "ToA: this puzzle-room target uses its unscaled stats.");
		LEGACY.put("cox scaling", "CoX scaling: party %d, highest combat %d, highest HP %d%s; HP %d -> %d, Defence %d -> %d.");
		LEGACY.put("tob scaling", "ToB %sHP scaling: party %d (%s); HP %d -> %d.");
		LEGACY.put("toa scaling", "ToA scaling: raid level %d, path level %d, party %d; HP %d -> %d%s.");
		LEGACY.put("tfa scaling", "TFA HP scaling: party %d%s; HP %d -> %d.");
		LEGACY.put("fire requirement", "Fire protection required: ");
		LEGACY.put("excluded fire", "no antifire (excluded in Rules)");
		LEGACY.put("pray magic", " + Protect from Magic (requires 37 Prayer). ");
		LEGACY.put("metal fire", "Metal dragons and drakes ignore Protect from Magic. ");
		LEGACY.put("brutal fire", "Brutal dragons also have a separate magic attack.");
		LEGACY.put("ammo unavailable", "none of its ammunition can be used");
		LEGACY.put("no spec", "it has no damaging special attack (Only special attacks is on)");
		LEGACY.put("no styles", "none of its attack styles are allowed by your style, experience or distance settings");
		LEGACY.put("shield locked", "it's two-handed and the shield slot is locked");
		LEGACY.put("one hand only", "it's two-handed and the search only allows one-handed weapons");
		LEGACY.put("two hands only", "it's one-handed and the search only allows two-handed weapons");
		LEGACY.put("no shop", "no shop stocks it (No GE)");
		LEGACY.put("unpriced", "it has no current Grand Exchange price");
		LEGACY.put("tradeable only", "you don't own it and it can't be bought (Tradeable only)");
		LEGACY.put("diary absent", "this diary tier isn't in your inventory or equipment");
		LEGACY.put("diary missing", "you don't own this diary tier");
		LEGACY.put("carried only", "it isn't in your inventory or equipment and the search uses carried items only");
		LEGACY.put("owned only", "you don't own it and the search uses owned items only");
		LEGACY.put("earned", "it must be earned and you don't own it");
		LEGACY.put("untradeable", "it's untradeable and you don't own it");
		LEGACY.put("blocked", "No setup can be found while this lock is set.");
		LEGACY.put("no ammo", "Weapons firing ammunition are excluded.");
		LEGACY.put("fill shield", "Best defence or prayer item; no two-handed weapons.");
		LEGACY.put("fill", "Always filled with the best defence or prayer item.");
		LEGACY.put("ammo blocked", "Ammo slot empty: weapons firing ammunition are excluded.");
		LEGACY.put("unknown item", "it's not in the bundled data");
		LEGACY.put("no two hand", "Two-handed weapons are excluded.");
		LEGACY.put("zulrah", "Zulrah: hits above 50 reroll to 45-50; the reroll is included in expected DPS.");
		LEGACY.put("seren", "Seren: each hit is limited by a random 22-24 cap.");
		LEGACY.put("verzik p1", "Verzik P1: random per-hit caps of 0-10 for melee and 0-3 otherwise; Dawnbringer bypasses them.");
		LEGACY.put("tekton", "Tekton: ranged immune; Magic damage divided by 5 with positive hits kept at 1.");
		LEGACY.put("vasa crystal", "Vasa crystal: ranged immune; Magic damage divided by 3.");
		LEGACY.put("ice demon", "Ice Demon: damage divided by 3 except fire spells and demonbane attacks.");
		LEGACY.put("tormented demon unshielded", "Tormented Demon: unshielded target; no fire-shield reduction.");
		LEGACY.put("tormented demon", "Tormented Demon: fire shield reduces damage by 20%; demonbane and abyssal attacks bypass it.");
		LEGACY.put("corp", "Corp: half damage except Magic and qualifying stab weapons.");
		LEGACY.put("cox guardian", "CoX guardian: only melee attacks with a pickaxe can deal damage.");
		LEGACY.put("void flare", "Void flare: magic and standard ranged hits are always maximum.");
		LEGACY.put("leafy", "Requires leaf-bladed melee, broad ammunition, or Magic Dart.");
		LEGACY.put("vampyre", "Vampyre weapon requirements apply; tier 2 silver hits cap at 10, or half damage with Efaritay's aid.");
		LEGACY.put("yama target", "Yama: you are his target, so magic setups face +60 Magic defence (\"Partner tanks with Melee\": -30).");
		LEGACY.put("olm head", "Olm head: melee requires a halberd; non-ranged damage is divided by 3. Assumes the final phase.");
		LEGACY.put("olm hand", "Olm hand: off-style damage is divided by 3; hand immunity and healing phases are not simulated.");
		LEGACY.put("zuk", "Zuk: melee excluded; Auto uses 9 tiles for shield corners. Line of sight is not checked.");
		LEGACY.put("abyssal portal", "Abyssal portal: melee excluded; only weapons that reach 7 tiles can attack it.");
		LEGACY.put("vespula", "Vespula: melee excluded; Auto assumes 7 tiles. Measure or set Distance if you fight closer.");
		LEGACY.put("kraken", "Kraken: melee excluded; ranged hits are divided by 7 (minimum 1 for a positive hit).");
		LEGACY.put("melee blocked", "This target cannot be attacked with melee, including halberds.");
		LEGACY.put("flying", "Flying target: melee reach and equipment restrictions apply; aviansies require salamanders for melee.");
		LEGACY.put("zebak", "Zebak: ordinary melee at 1 tile; halberds at 2 tiles; melee excluded farther away.");
		LEGACY.put("wyvern", "Wyverns need an icy breath shield; antifire and anti-dragon shields do not work. Icy breath can still hit 10; only the ancient wyvern shield prevents freezing.");
		LEGACY.put("vorkath", "Requires potion + fire shield, or super antifire + Protect from Magic. Standard fire can still hit 10 without super antifire + shield; avoidable specials remain.");
		LEGACY.put("king black dragon", "Requires antifire + shield or super antifire + Protect from Magic. Special breaths can still hit 10 with a shield, or 15 with super antifire + prayer.");
		LEGACY.put("quest dragon", "Requires antifire + fire shield; quest boss chip damage and special attacks may remain.");
		LEGACY.put("karuulm diary", "Karuulm Slayer Dungeon: no heat-protection boots needed (Elite Kourend & Kebos Diary complete).");
		LEGACY.put("wyrms", "Wyrms in the Karuulm Slayer Dungeon need boots of stone, boots of brimstone or granite boots (unless the Elite Kourend & Kebos Diary is complete); Wyrmscraig wyrms don't, so boots are not enforced.");
		LEGACY.put("wall beasts", "Wall beasts: a spiny helmet or slayer helmet is needed only to start the fight, so the head slot is not restricted.");
		LEGACY.put("divide 3", "Damage / 3, rounded per hit");
		LEGACY.put("divide 2", "Damage / 2, rounded per hit");
		LEGACY.put("divide 4", "Damage / 4, rounded per hit");
		LEGACY.put("kraken divide", "Ranged damage / 7; positive hits stay at least 1");
		LEGACY.put("tekton divide", "Magic damage / 5; positive hits stay at least 1");
		LEGACY.put("fire shield", "Fire shield: damage reduced by 20%");
		LEGACY.put("zulrah reroll", "Hits above 50 rerolled to 45-50");
		LEGACY.put("seren cap", "Each hit limited by a random 22-24 cap");
		LEGACY.put("verzik melee cap", "P1: each hit limited by a random 0-10 cap");
		LEGACY.put("verzik other cap", "P1: each hit limited by a random 0-3 cap");
		LEGACY.put("silver cap", "Silver weapon damage capped at 10");
		LEGACY.put("totem", "Nightmare totem: double Magic damage");
		LEGACY.put("sire transition", "Transition: damage / 2 per hit");
		LEGACY.put("tail cap", "Tail: random 0-4 damage cap");
		LEGACY.put("tail earth cap", "Tail: random 0-9 earth spell cap");
		LEGACY.put("tail crush cap", "Tail: random 0-9 crush cap, minimum 1 including misses");
	}

	@Test
	public void encounterNotesMatchTheOriginalJava()
	{
		JsonObject notes = Names.load("/com/bestgearsetup/encounter-notes.json");
		for (Map.Entry<String, String> e : LEGACY.entrySet())
		{
			assertEquals(e.getKey(), e.getValue(), Mitigation.note(e.getKey()));
		}
		for (String key : notes.keySet())
		{
			assertTrue(key, key.startsWith("_") || LEGACY.containsKey(key) || isPhase(key));
		}
	}

	private static boolean isPhase(String key)
	{
		for (Phase phase : Phase.values())
		{
			if (phase.name().equals(key))
			{
				return true;
			}
		}
		return false;
	}

	@Test
	public void notesMatchTheOriginalSwitch()
	{
		JsonObject notes = Names.load("/com/bestgearsetup/encounter-notes.json");
		for (Phase phase : Phase.values())
		{
			JsonElement note = notes.get(phase.name());
			assertEquals(phase.name(), legacy(phase), note == null ? null : note.getAsString());
		}
	}

	/** Original EncounterPhases descriptions and additions for Bork. */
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
			case BORK_75:
				return "Bork has 10 armour and 2 magic resistance.";
			case BORK_50:
				return "Bork has 12 armour and 4 magic resistance.";
			case BORK_25:
				return "Bork has 14 armour and 6 magic resistance.";
			case BORK_STUNNED:
				return "Bork has no armour and melee attacks always land during the early stun.";
			case YAMA_MELEE_TANK:
				return "Yama: your partner tanks with Melee, so his Magic defence is -30.";
			default:
				return null;
		}
	}
}
