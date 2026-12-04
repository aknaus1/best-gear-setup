package com.bestgearsetup.calc;

import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Slot;

/** Package-private calculator rules that tests outside this package (the parity tests) compare against. */
public final class CalcInternals
{
	private CalcInternals()
	{
	}

	public static int[] ids(String key) { return Mitigation.ids(key); }

	public static boolean in(int[] ids, Monster monster) { return Mitigation.in(ids, monster); }

	public static boolean named(Monster monster, String target) { return Mitigation.named(monster, target); }

	public static boolean versionOf(String name, String base) { return Mitigation.versionOf(name, base); }

	public static boolean tekton(Monster monster) { return Mitigation.tekton(monster); }

	public static boolean crystal(Monster monster) { return Mitigation.crystal(monster); }

	public static boolean guardian(Monster monster) { return Mitigation.guardian(monster); }

	public static boolean seren(Monster monster) { return Mitigation.seren(monster); }

	public static boolean iceDemon(Monster monster) { return Mitigation.iceDemon(monster); }

	public static boolean verzikP1(Monster monster) { return Mitigation.verzikP1(monster); }

	public static String lower(Gear item) { return Mitigation.lower(item); }

	public static boolean toa(Monster m) { return Rules.toa(m); }

	public static boolean burnImmune(Monster m) { return Rules.burnImmune(m); }

	public static int defenceFloor(Monster m) { return Rules.defenceFloor(m); }

	public static boolean defenceBasedMagic(Monster m) { return Rules.defenceBasedMagic(m); }

	public static boolean eclipseClone(Monster m) { return Rules.eclipseClone(m); }

	public static boolean tfaScaled(Monster m) { return Scaling.tfaScaled(m); }

	public static boolean toaScaled(Monster m) { return Scaling.toaScaled(m); }

	public static boolean bloodMoon(Outfit l) { return Effects.bloodMoon(l); }

	public static boolean classAllowed(Monster monster, Combat cls) { return EncounterImmunities.classAllowed(monster, cls); }

	public static int baseRange(Gear weapon) { return AttackReach.baseRange(weapon); }

	public static boolean isProtectiveShield(Gear item) { return Dragonfire.isProtectiveShield(item); }

	public static boolean isRequired(Monster monster, Limits settings, Gear item)
	{
		return SlayerEquipment.isRequired(monster, settings, item);
	}

	public static String lockConflict(Monster monster, Limits settings, Slot slot, Gear item)
	{
		return SlayerEquipment.lockConflict(monster, settings, slot, item);
	}

	public static Gear weapon(int id, String name, String subcategory, int speed, String... styles)
	{
		return TestData.weapon(id, name, subcategory, speed, styles);
	}

	public static Monster monster(int defence, int defBonus, String... attributes)
	{
		return TestData.monster(defence, defBonus, attributes);
	}
}
