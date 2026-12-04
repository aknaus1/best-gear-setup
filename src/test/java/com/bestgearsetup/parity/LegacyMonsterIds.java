package com.bestgearsetup.parity;

import static com.bestgearsetup.calc.CalcInternals.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Names;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Verbatim copies of the NPC id rules moved into monster-ids.json, kept so the parity test pins the JSON to them. */
final class LegacyMonsterIds
{
	private static final Names.NameList FLYING = Names.list("flying monsters");
	private static final Set<Integer> TOB_ENTRY_IDS = new HashSet<>(Arrays.asList(
		10814, 10815, 10816, 10817, 10818, 10819, 10820, 10821, 10812, 10774, 10775, 10776, 10777, 10778, 10779,
		10780, 10781, 10782, 10783, 10784, 10785, 10787, 10788, 10789, 10864, 10865, 10767, 10768, 10833, 10834,
		10835, 10837, 10841, 10842, 10843, 10844, 10845));

	private LegacyMonsterIds()
	{
	}

	// ---- Rules
	static boolean toa(Monster m)
	{
		int id = m.getId();
		return id >= 11789 && id <= 11799 || id >= 11778 && id <= 11780
			|| id == 11719 || id == 11721 || id >= 11724 && id <= 11726
			|| id == 11730 || id == 11732 || id == 11733 || id >= 11750 && id <= 11758
			|| id >= 11761 && id <= 11764 || m.hasAttribute("toa") || m.hasAttribute("tombs of amascut");
	}

	static boolean burnImmune(Monster m)
	{
		int id = m.getId();
		return tekton(m) || crystal(m) || named(m, "dusk")
			|| id == 7851 || id == 7854 || id == 7855 || id == 7882 || id == 7883 || id >= 7886 && id <= 7889
			|| id >= 2463 && id <= 2468 || id >= 2137 && id <= 2142;
	}

	static boolean defenceBasedMagic(Monster m)
	{
		int id = m.getId();
		return iceDemon(m) || seren(m)
			|| id >= 8369 && id <= 8374 || id >= 10830 && id <= 10835 || id >= 10847 && id <= 10852
			|| id == 11709 || id == 11712 || id == 9118 || named(m, "verzik vitur");
	}

	// ---- Mitigation
	static boolean verzikP1(Monster monster)
	{
		int id = monster.getId();
		return id >= 8369 && id <= 8371 || id >= 10830 && id <= 10832 || id >= 10847 && id <= 10849
			|| named(monster, "verzik vitur") && monster.getLowerName().contains("(phase 1)");
	}

	// ---- EncounterImmunities
	static boolean classAllowed(Monster monster, Combat cls)
	{
		int id = monster.getId();
		boolean dusk = id == 7851 || id == 7854 || id == 7855 || id == 7882 || id == 7883
			|| id >= 7886 && id <= 7889 || named(monster, "dusk");
		if (CalcInternals.eclipseClone(monster) || dusk || guardian(monster)
			|| id >= 2463 && id <= 2468 || id >= 2137 && id <= 2142)
		{
			return cls == Combat.MELEE;
		}
		if (tekton(monster) || crystal(monster))
		{
			// Crystals can take reduced Magic damage even where a broader "melee only" tag says otherwise.
			return cls != Combat.RANGED;
		}
		if (cls == Combat.MELEE && (AttackReach.isMeleeBlocked(monster)
			|| AttackReach.isVespula(monster) || AttackReach.isAbyssalPortal(monster)
			|| id == 12214 || id == 12215 || id == 12219 || named(monster, "the leviathan")))
		{
			return false;
		}
		if (cls == Combat.MELEE && monster.hasAttribute("melee immune")
			|| cls == Combat.RANGED && monster.hasAttribute("ranged immune")
			|| cls == Combat.MAGIC && monster.hasAttribute("magic immune"))
		{
			return false;
		}
		return (!monster.hasAttribute("melee only") || cls == Combat.MELEE)
			&& (!monster.hasAttribute("ranged only") || cls == Combat.RANGED)
			&& (!monster.hasAttribute("magic only") || cls == Combat.MAGIC);
	}

	// ---- AttackReach
	static boolean flying(Monster monster)
	{
		int id = monster.getId();
		return monster.hasAttribute("flying") || id >= 3162 && id <= 3165 || aviansieId(id)
			|| id == 7850 || id == 7852 || id == 7853 || id == 7884 || id == 7885
			|| id == 15623 || id == 15635 || FLYING.matches(monster.getLowerName().replace('’', '\''));
	}

	static boolean aviansieId(int id)
	{
		return id >= 3169 && id <= 3183 || id == 7037 || id == 12443 || id == 6492 || id == 15697;
	}

	// ---- Scaling
	static Scaling.Raid raid(Monster m)
	{
		if (m.hasAttribute("xerician"))
		{
			return Scaling.Raid.COX;
		}
		if (m.hasAttribute("the fractured archive"))
		{
			return CalcInternals.tfaScaled(m) ? Scaling.Raid.TFA : Scaling.Raid.NONE;
		}
		String name = m.getLowerName();
		int id = m.getId();
		if (m.hasAttribute("theatre of blood"))
		{
			// Names take priority: some ToB variant IDs are shared between modes.
			boolean entry = name.contains("entry") || name.contains("story")
				|| !name.contains("normal") && !name.contains("hard") && TOB_ENTRY_IDS.contains(id);
			return entry ? Scaling.Raid.TOB_ENTRY : Scaling.Raid.TOB;
		}
		return toaScaled(m) ? Scaling.Raid.TOA : Scaling.Raid.NONE;
	}

	/** Scaling.toaScaled on the legacy {@link #toa}. */
	private static boolean toaScaled(Monster m)
	{
		String name = m.getLowerName();
		int id = m.getId();
		if (!toa(m) && !(id >= 11719 && id <= 11764 || id >= 11778 && id <= 11797))
		{
			return false;
		}
		return Scaling.toaPath(m) || name.contains("warden") || name.startsWith("obelisk")
			|| id >= 11750 && id <= 11764 && !name.contains("baboon");
	}

	static boolean coxMagicIsDefensive(Monster m)
	{
		String name = m.getLowerName();
		int id = m.getId();
		return tekton(m) || olmHand(m) || id == 7533 || id == 7559
			|| id >= 7530 && id <= 7532 || id == 7538 || id == 7539 || name.startsWith("abyssal portal")
			|| name.startsWith("deathly ranger") || named(m, "vespula")
			|| name.startsWith("vespine soldier");
	}

	private static boolean olmHand(Monster m)
	{
		try
		{
			return (Boolean) NameRulesParityTest.call(Scaling.class, "olmHand", new Class<?>[]{Monster.class}, m);
		}
		catch (Exception e)
		{
			throw new IllegalStateException(e);
		}
	}
}
