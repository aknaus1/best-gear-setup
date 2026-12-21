package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;

/** Equipment requirements for dragonfire, independent of ordinary defence bonuses. */
public final class Dragonfire {
    private static final Names.NameList METAL_DRAGON = Names.list("metal dragons"),
        CHROMATIC_DRAGON = Names.list("chromatic dragons"), PROTECTIVE_SHIELDS = Names.list("protective shields");

    private Dragonfire(){}

    static String name(Monster monster){ return monster.getLowerName(); }

    static boolean isProtectiveShield(Gear item){
        return item != null && PROTECTIVE_SHIELDS.matches(item.getLowerCombatName());
    }

    static boolean wyvern(Monster monster){ return name(monster).contains("wyvern"); }

    static boolean metal(Monster monster){
        return METAL_DRAGON.matches(name(monster)) || name(monster).startsWith("drake");
    }

    /** Whether this encounter requires dragonfire or wyvern breath protection. */
    public static boolean applies(Monster monster){
        String n = name(monster);
        return !n.contains("baby") && (wyvern(monster) || metal(monster)
            || n.contains("brutal") && n.contains("dragon") || CHROMATIC_DRAGON.matches(n)
            || n.startsWith("vorkath") || n.startsWith("king black dragon") || n.startsWith("galvek")
            || n.startsWith("elvarg"));
    }

    /** Whether an antifire potion protects against this encounter's breath; wyverns' icy breath ignores it. */
    public static boolean takesPotion(Monster monster){ return applies(monster) && !wyvern(monster); }

    /** Whether a metal dragon: it stays out of melee range and breathes from a distance (Wiki: Steel dragon). */
    public static boolean keepsDistance(Monster monster){ return METAL_DRAGON.matches(name(monster)); }

    /**
     * Whether the breath does no damage at all (Wiki: Dragonfire's damage tables): a super antifire, or an antifire
     * with a fire shield or, against all but metal dragons, with Protect from Magic. An antifire alone lets 35 through.
     */
    public static boolean blocksBreath(Monster monster, Outfit loadout, Antifire antifire, boolean protectMagic){
        return takesPotion(monster) && (antifire == Antifire.SUPER
            || antifire == Antifire.REGULAR && (fireShield(shield(loadout)) || protectMagic && !metal(monster)));
    }

    /** The shield a one-handed weapon leaves on, or null. */
    private static Gear shield(Outfit loadout){
        return loadout.getWeapon() == null || loadout.getWeapon().isTwoHanded() ? null : loadout.get(Slot.SHIELD);
    }

    /** Whether the shield is a dragonfire shield (not elemental or mind). */
    private static boolean fireShield(Gear item){
        return isProtectiveShield(item) && !item.getLowerCombatName().equals("elemental shield")
            && !item.getLowerCombatName().equals("mind shield");
    }

    /**
     * Whether a worn fire shield cuts the breath without an antifire (to 5 from chromatic and metal dragons, more from
     * bosses; Wiki: Dragonfire). Not against wyverns, whose shields {@link #protects} covers.
     */
    static boolean cutsBreath(Monster monster, Outfit loadout){ return cutsBreath(monster, shield(loadout)); }

    static boolean cutsBreath(Monster monster, Gear item){ return takesPotion(monster) && fireShield(item); }

    /** Meets normal protection requirements where {@link #applies} holds; boss chip damage and avoidable specials may remain. */
    static boolean protects(Monster monster, Outfit loadout, Limits settings, Levels levels){
        return protects(monster, shield(loadout), settings, levels);
    }

    /** As above, wearing this shield (null for none, or behind a two-handed weapon). */
    static boolean protects(Monster monster, Gear item, Limits settings, Levels levels){
        if(wyvern(monster))
            return isProtectiveShield(item) && !item.getLowerCombatName().startsWith("anti-dragon shield");
        boolean shield = fireShield(item), magic = settings.isProtectMagic() && levels.getPrayer() >= 37;
        boolean potion = settings.getAntifire() != Antifire.NONE;
        boolean superPotion = settings.getAntifire() == Antifire.SUPER;
        String n = name(monster);
        if(n.startsWith("vorkath") || n.startsWith("king black dragon"))
            return potion && shield || superPotion && magic;
        if(n.startsWith("galvek") || n.startsWith("elvarg")) return potion && shield;
        return superPotion || potion && (shield || magic && !metal(monster));
    }
}
