package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.Map;
import static com.bestgearsetup.calc.Mitigation.*;

/** Tile reach and encounter restrictions, separate from damage and accuracy. */
public final class AttackReach {
    /** Base range by weapon subcategory and name. */
    private static final Map<String, Names.NameTable> REACH = Names.tables("attack reach");
    private static final Names.NameList FLYING = Names.list("flying monsters");
    private static final int[] FLYING_IDS = ids("flying"), AVIANSIES = ids("aviansies");

    private AttackReach(){}

    /** Effective fighting distance. Zuk Auto covers the shield's corner positions. */
    public static int distance(Monster monster, int requested){
        if(isZuk(monster)){
            // Five-tile attacks cannot reach Zuk. Auto uses nine tiles for shield corner coverage.
            return requested <= 0 ? 9 : Math.max(6, requested);
        }
        if(isAbyssalPortal(monster)){
            // The portal sits deeper in the room: only seven-tile attacks reach it.
            return Math.max(7, requested);
        }
        if(isVespula(monster) && requested <= 0){
            // Vespula flies over the far side of the room; Auto fights from the portal's reach.
            return 7;
        }
        String name = monster.getLowerName();
        boolean zulrah = monster.getId() >= 2042 && monster.getId() <= 2044 || name.startsWith("zulrah");
        return Math.max(zulrah || isOlmHead(monster) ? 2 : 1, requested);
    }

    /** Olm's head is a separate target; restrictions must not apply to either hand. */
    public static boolean isOlmHead(Monster monster){
        String name = monster.getLowerName();
        return monster.getId() == 7551 || monster.getId() == 7554
            || name.startsWith("great olm") && name.contains("head");
    }

    /** The Inferno's final boss, excluding the wave's other NPCs. */
    public static boolean isZuk(Monster monster){ return monster.getId() == 7706 || named(monster, "tzkal-zuk"); }

    /** Chambers of Xeric's Vespula, excluding the abyssal portal that ends the encounter. */
    public static boolean isVespula(Monster monster){
        return monster.getId() >= 7530 && monster.getId() <= 7532 || named(monster, "vespula");
    }

    /** Vespula's abyssal portal in the Chambers of Xeric. */
    public static boolean isAbyssalPortal(Monster monster){
        return monster.getId() == 7533 || named(monster, "abyssal portal");
    }

    /** Slayer krakens only; Sailing krakens and the boss's tentacles have different damage rules. */
    public static boolean isKraken(Monster monster){
        return monster.getId() == 492 || monster.getId() == 494
            || named(monster, "kraken") || named(monster, "cave kraken");
    }

    /** Encounters where even a halberd cannot attack with melee. */
    public static boolean isMeleeBlocked(Monster monster){
        return isZuk(monster) || isKraken(monster)
            || monster.getId() == 5535 || named(monster, "enormous tentacle");
    }

    private static boolean flying(Monster monster){
        return monster.hasAttribute("flying") || in(FLYING_IDS, monster)
            || FLYING.matches(monster.getLowerName().replace('\u2019', '\''));
    }

    private static boolean named(Monster monster, String target){
        return versionOf(monster.getLowerName().replace('\u2019', '\''), target);
    }

    /** Melee legality independent of the selected tile distance or missing monster tags. */
    public static boolean meleeAllowed(Monster monster, Gear weapon){
        boolean salamander = weapon.getSubcategory().equals("salamander");
        if(in(AVIANSIES, monster) || named(monster, "aviansie") || named(monster, "reanimated aviansie"))
            return salamander;
        return !isMeleeBlocked(monster) && (!isOlmHead(monster) || weapon.getSubcategory().equals("polearm"))
            && (!flying(monster) || weapon.getSubcategory().equals("polearm") || salamander);
    }

    /** Explain the encounter rule alongside the calculated results. */
    public static String restrictionNote(Monster monster){
        String key = isOlmHead(monster) ? "olm head" : olmPreferredClass(monster) != null ? "olm hand"
            : isZuk(monster) ? "zuk" : isAbyssalPortal(monster) ? "abyssal portal" : isVespula(monster) ? "vespula"
            : isKraken(monster) ? "kraken" : isMeleeBlocked(monster) ? "melee blocked" : flying(monster) ? "flying"
            : named(monster, "zebak") || monster.getId() == 11730 ? "zebak" : null;
        return key == null ? encounterNote(monster) : note(key);
    }

    /** Whether this weapon style can attack from the selected distance in this encounter. */
    public static boolean canReach(Monster monster, Gear weapon, Style style, int requested){
        if(style.isMelee() && !meleeAllowed(monster, weapon)) return false;
        int distance = distance(monster, requested), range = range(weapon, style);
        // Unknown equipment can still be used adjacent to ordinary monsters. Never assume it can safespot.
        return range >= distance || range == 0 && distance == 1;
    }

    /**
     * Maximum tile distance for a normal attack with this style; 0 means unknown.
     * Longrange adds two tiles, capped at ten. Ranges follow the OSRS Wiki weapon combat tables.
     */
    public static int range(Gear weapon, Style style){
        if(weapon.getSubcategory().equals("salamander")) return 1;
        if(style.isMelee()) return weapon.getSubcategory().equals("polearm") ? 2 : 1;
        if(style.isAutocast()) return 10;
        int base = baseRange(weapon);
        return base == 0 ? 0 : Math.min(10, base + (style.getStance().equals("longrange") ? 2 : 0));
    }

    static int baseRange(Gear weapon){
        String name = weapon.getLowerCombatName().replace("corrupted ", ""), subcategory = weapon.getSubcategory();
        if(subcategory.equals("thrown") && weapon.getId() == 28919 && name.startsWith("tonalztics of ralos")){
            // The uncharged Tonalztics shares the charged item's name.
            return 6;
        }
        var ranges = REACH.get(subcategory);
        return ranges == null ? 0 : ranges.get(name, 0);
    }
}
