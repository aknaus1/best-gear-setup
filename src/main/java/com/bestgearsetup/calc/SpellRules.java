package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;

/** Which spells a search may cast, elemental spell scaling and equipment compatibility, independent of API max-hit snapshots. */
public final class SpellRules {
    /** Spells that need one of their staves wielded to be cast at all, so no other weapon casts them by hand. */
    private static final Names.NameList STAFF_BOUND_SPELLS = Names.list("staff-bound spells");
    private static final String[] ELEMENTS = {"water", "earth", "fire"};
    private static final String[] STANDARD_TIERS = {"strike", "bolt", "blast", "wave", "surge"};
    private static final String[] ANCIENT_TIERS = {"rush", "burst", "blitz", "barrage"};
    /** Per standard tier: the Magic levels that raise the maximum, then the four maxima. */
    private static final int[][] ELEMENTAL_MAXIMA = {
        {5, 9, 13, 2, 4, 6, 8},
        {23, 29, 35, 9, 10, 11, 12},
        {47, 53, 59, 13, 14, 15, 16},
        {65, 70, 75, 17, 18, 19, 20},
        {85, 90, 95, 21, 22, 23, 24},
    };

    private SpellRules(){}

    static String element(Spell spell){
        String name = spell == null ? "" : spell.getLowerName();
        if(name.startsWith("wind ")) return "air";
        for(String element : ELEMENTS)
            if(name.startsWith(element) && name.startsWith(" ", element.length())) return element;
        return "";
    }

    static int maxHit(Outfit l, Context ctx){
        Spell spell = l.getSpell();
        String name = Mitigation.spell(l);
        int magic = ctx.getMagic();
        if(name.equals("magic dart"))
            return Mitigation.lower(l.getWeapon()).startsWith("slayer's staff (e)") && ctx.isOnTask()
                ? 13 + magic / 6 : 10 + magic / 10;
        return baseMax(spell, magic);
    }

    /** A spell's maximum before equipment: elemental spells scale with the Magic level, others are fixed. */
    static int baseMax(Spell spell, int magic){
        String name = spell.getLowerName();
        if(element(spell).isEmpty()) return spell.getMaxHit();
        int tier = Arrays.asList(STANDARD_TIERS).indexOf(name.substring(name.indexOf(' ') + 1));
        if(tier < 0) return spell.getMaxHit();
        var row = ELEMENTAL_MAXIMA[tier];
        int index = 0;
        while(index < 3 && magic >= row[index]) index++;
        return row[3 + index];
    }

    /**
     * Whether {@code strong} makes {@code weak} pointless for this search: the same element or ancient school one
     * tier up, so every weakness, tome, amulet and sceptre effect applies to both and only the maximum differs.
     * Tier-only effects keep a weaker spell: chaos gauntlets (bolts), the twinflame staff's second hit (bolt, blast
     * and wave, never surge) and, with several targets, the multi-target burst over the single-target blitz.
     */
    static boolean outclasses(Spell strong, Spell weak, int magic, boolean twinflame, boolean chaosGauntlets, boolean area){
        String a = strong.getLowerName(), b = weak.getLowerName();
        int cutA = a.lastIndexOf(' '), cutB = b.lastIndexOf(' ');
        if(cutA < 0 || cutA != cutB || !a.regionMatches(0, b, 0, cutA) || strong.getSpellbook() == null
            || !strong.getSpellbook().equalsIgnoreCase(weak.getSpellbook()) || strong.getAttackSpeed() > weak.getAttackSpeed())
            return false;
        String[] tiers = element(strong).isEmpty() ? ANCIENT_TIERS : STANDARD_TIERS;
        int tierA = tier(tiers, a, cutA), tierB = tier(tiers, b, cutB);
        if(tierB < 0 || tierA <= tierB) return false;
        if(tiers == ANCIENT_TIERS){
            // Burst and barrage hit every grouped target.
            return strong.getMaxHit() >= weak.getMaxHit() && (!area || tierA % 2 == 1 || tierB % 2 == 0);
        }
        return baseMax(strong, magic) >= baseMax(weak, magic) + (tierB == 1 && chaosGauntlets ? 3 : 0)
            && !(twinflame && tierA == 4 && tierB > 0);
    }

    private static int tier(String[] tiers, String name, int cut){
        for(int i = 0; i < tiers.length; i++)
            if(name.startsWith(tiers[i], cut + 1) && name.length() == cut + 1 + tiers[i].length()) return i;
        return -1;
    }

    /** Whether the spell needs one of its own staves wielded to be cast at all. */
    public static boolean staffBound(Spell spell){ return STAFF_BOUND_SPELLS.matches(spell.getLowerName()); }

    /** Spells that pass every non-weapon gate and the spell filter, in data order. */
    public static List<Spell> autocastSpells(Game data, int magic, Monster monster, Limits settings){
        List<Spell> out = new ArrayList<>();
        for(Spell spell : data.getSpells()){
            String name = spell.getName().toLowerCase(Locale.ROOT);
            String book = spell.getSpellbook() == null ? "" : spell.getSpellbook().toLowerCase(Locale.ROOT);
            if(spell.getMaxHit() > 0 && spell.getLevel() <= magic && settings.getSpellbooks().contains(book)
                && (!name.contains("demonbane") || monster.hasAttribute("demon"))
                && (!name.equals("crumble undead") || monster.hasAttribute("undead")) && settings.getSpellFilter().allows(spell))
                out.add(spell);
        }
        return out;
    }
}
