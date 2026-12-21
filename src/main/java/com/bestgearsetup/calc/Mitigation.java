package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import com.google.gson.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import static com.bestgearsetup.data.Combat.*;

/** Per-hit encounter mitigation, applied after player damage bonuses and before thralls. */
final class Mitigation {
    private static final JsonObject IDS = Names.load("/com/bestgearsetup/monster-ids.json");
    private static final JsonObject NOTES = Names.load("/com/bestgearsetup/encounter-notes.json");
    private static final int[] TOTEMS = ids("nightmare totems"), VERZIK_P1 = ids("verzik phase 1");
    private static final Names.NameList DEMONBANE_MELEE = Names.list("demonbane melee weapons");
    private static final Names.NameList ABYSSAL_WEAPONS = Names.list("abyssal weapons");
    private static final Rule NONE = scaled(1, 1, false, null),
        THIRD = scaled(1, 3, false, "divide 3"),
        HALF = scaled(1, 2, false, "divide 2"),
        QUARTER = scaled(1, 4, false, "divide 4"),
        KRAKEN = scaled(1, 7, true, "kraken divide"),
        TEKTON = scaled(1, 5, true, "tekton divide"),
        TD_SHIELD = scaled(4, 5, true, "fire shield"),
        ZULRAH = new Rule(1, 1, false, 50, 45, true, note("zulrah reroll"), 0, false, 1, 1),
        SEREN = capped(2, 22, false, "seren cap"),
        VERZIK_MELEE = capped(10, 0, false, "verzik melee cap"),
        VERZIK_OTHER = capped(3, 0, false, "verzik other cap"),
        SILVER_CAP = capped(0, 10, false, "silver cap"),
        TOTEM = scaled(2, 1, false, "totem"),
        SIRE_TRANSITION = scaled(1, 2, false, "sire transition"),
        HUEY_OTHER = capped(4, 0, false, "tail cap"),
        HUEY_EARTH = capped(9, 0, false, "tail earth cap"), HUEY_CRUSH = capped(9, 0, true, "tail crush cap");

    private Mitigation(){}

    /** Every hit multiplied by a fraction and rounded down. */
    private static Rule scaled(int numerator, int divisor, boolean positiveMinimum, String detail){
        return new Rule(numerator, divisor, positiveMinimum, -1, 0, false, note(detail), 0, false, 1, 1);
    }

    /** Every hit limited by a random cap from offset to offset + limit. */
    private static Rule capped(int limit, int offset, boolean outputMinimum, String detail){
        return new Rule(1, 1, false, limit, offset, false, note(detail), 0, outputMinimum, 1, 1);
    }

    static Combat olmPreferredClass(Monster monster){
        if(AttackReach.isOlmHead(monster)) return RANGED;
        int id = monster.getId();
        String name = monster.getLowerName();
        boolean olm = name.startsWith("great olm");
        if(id == 7550 || id == 7553 || olm && name.contains("mage hand")) return MAGIC;
        if(id == 7552 || id == 7555 || olm && name.contains("melee hand")) return MELEE;
        return null;
    }

    static int divisor(Monster monster, Combat combatClass){
        Combat preferred = olmPreferredClass(monster);
        if(preferred != null && preferred != combatClass) return 3;
        return combatClass == RANGED && AttackReach.isKraken(monster) ? 7 : 1;
    }

    /** The NPC ids listed under this name in monster-ids.json, sorted for {@link #in}. */
    static int[] ids(String key){
        var ids = ints(IDS.getAsJsonArray(key));
        Arrays.sort(ids);
        return ids;
    }

    static int[] ints(JsonArray values){
        var out = new int[values.size()];
        for(int i = 0; i < out.length; i++) out[i] = values.get(i).getAsInt();
        return out;
    }

    static boolean in(int[] ids, Monster monster){ return Arrays.binarySearch(ids, monster.getId()) >= 0; }

    static boolean named(Monster monster, String target){ return versionOf(monster.getLowerName(), target); }

    /** The name equals the base or is the base followed by a parenthesised version, without building strings. */
    static boolean versionOf(String name, String base){
        return name.startsWith(base) && (name.length() == base.length() || name.startsWith(" (", base.length()));
    }

    static boolean tekton(Monster monster){
        int id = monster.getId();
        return id == 7540 || id >= 7543 && id <= 7545 || named(monster, "tekton");
    }

    static boolean crystal(Monster monster){ return monster.getId() == 7568 || named(monster, "glowing crystal"); }

    static boolean guardian(Monster monster){ return monster.getId() >= 7569 && monster.getId() <= 7572; }

    static boolean zulrah(Monster monster){
        return monster.getId() >= 2042 && monster.getId() <= 2044 || named(monster, "zulrah");
    }

    static boolean seren(Monster monster){
        return monster.getId() >= 8917 && monster.getId() <= 8920 || named(monster, "fragment of seren");
    }

    static boolean iceDemon(Monster monster){
        return monster.getId() == 7584 || monster.getId() == 7585 || named(monster, "ice demon");
    }

    static boolean corp(Monster monster){ return monster.getId() == 319 || named(monster, "corporeal beast"); }

    static boolean gemstoneCrab(Monster monster){ return monster.getId() == 14779 || named(monster, "gemstone crab"); }

    static boolean hueyTail(Monster monster){
        return monster.getId() == 14014 || named(monster, "the hueycoatl") && monster.getLowerName().contains("tail");
    }

    /** Leaf-bladed, broad or Magic Dart attacks only: leafy, kurask and turoth. */
    static boolean leafy(Monster monster){
        return monster.hasAttribute("leafy") || named(monster, "kurask") || named(monster, "turoth");
    }

    static boolean verzikP1(Monster monster){
        return in(VERZIK_P1, monster) || named(monster, "verzik vitur") && monster.getLowerName().contains("(phase 1)");
    }

    static boolean tormented(Monster monster){
        return monster.getId() >= 13599 && monster.getId() <= 13606 || named(monster, "tormented demon");
    }

    /** An "(unshielded)" variant, or the Boss phase option on the spawn variants the Wiki lists. */
    static boolean unshielded(Monster monster){
        return tormented(monster) && (monster.getLowerName().contains("(unshielded)")
            || Rules.phase(monster, Phase.TD_UNSHIELDED));
    }

    static boolean demonbane(Outfit loadout){
        String weapon = lower(loadout.getWeapon());
        if(loadout.getStyle().getType() == Style.Type.MAGIC) return spell(loadout).contains("demonbane");
        if(loadout.getStyle().getType() == Style.Type.RANGED) return weapon.startsWith("scorching bow");
        return DEMONBANE_MELEE.matches(weapon);
    }

    static boolean abyssal(Outfit loadout){
        String weapon = lower(loadout.getWeapon());
        return loadout.getStyle().isMelee() && ABYSSAL_WEAPONS.matches(weapon);
    }

    static String lower(Gear item){
        if(item == null) return "";
        String name = item.getLowerCombatName();
        return name.startsWith("corrupted ") && item.isDmmEquipment() ? name.substring(10) : name;
    }

    /** Two detail notes joined by "; ", skipping a missing one. */
    static String join(String first, String second){
        return first == null ? second : second == null ? first : first + "; " + second;
    }

    static String spell(Outfit loadout){ return loadout.getSpell() == null ? "" : loadout.getSpell().getLowerName(); }

    static Rule rule(Monster monster, Outfit loadout){
        return rule(monster, loadout, Weapons.classOf(loadout.getStyle()));
    }

    /** Mitigation for a hit of the given class, such as Voidwaker's magical special attack. */
    static Rule rule(Monster monster, Outfit loadout, Combat cls){
        Rule base = baseRule(monster, loadout, cls);
        int armour = monster.getFlatArmour() == null ? monster.getId() == 13011 ? -2
            : monster.getId() == 13013 ? -5 : monster.getId() == 13012
            ? monster.getLowerName().contains("clone") ? 4 : 6 : Rules.eclipseClone(monster)
            ? 4 : 0 : monster.getFlatArmour();
        if(cls == MAGIC) armour = 0;
        boolean pillar = Rules.phase(monster, Phase.HUEYCOATL_PILLAR);
        if(armour == 0 && !pillar) return base;
        int flat = armour;
        // Distinct keys for each armour value with and without the pillar buff.
        return base.derived.computeIfAbsent(flat * 2 + (pillar ? 1 : 0), key -> {
            String detail = base.detail;
            if(pillar) detail = join(detail, "Pillar: damage x1.3 per hit");
            if(flat != 0) detail = join(detail, "Flat armour: " + flat + " per hit");
            return new Rule(base.numerator, base.divisor, base.positiveMinimum, base.limit, base.offset,
                base.reroll, detail, flat, base.outputMinimum, pillar ? 13 : 1, pillar ? 10 : 1);
        });
    }

    private static Rule baseRule(Monster monster, Outfit loadout, Combat cls){
        String weapon = lower(loadout.getWeapon());
        if(hueyTail(monster)){
            var bonuses = Calc.Bonuses.of(loadout);
            boolean crush = loadout.getStyle().getType() == Style.Type.CRUSH
                && bonuses.crush > bonuses.stab && bonuses.crush > bonuses.slash;
            return crush ? HUEY_CRUSH : SpellRules.element(loadout.getSpell()).equals("earth") ? HUEY_EARTH : HUEY_OTHER;
        }
        if(cls == MAGIC && (in(TOTEMS, monster) || named(monster, "nightmare totem")
            || named(monster, "phosani's nightmare totem"))) return TOTEM;
        if(zulrah(monster)) return ZULRAH;
        if(seren(monster)) return SEREN;
        if(verzikP1(monster) && !weapon.equals("dawnbringer"))
            return cls == MELEE ? VERZIK_MELEE : VERZIK_OTHER;
        if(tekton(monster) && cls == MAGIC) return TEKTON;
        if(crystal(monster) && cls == MAGIC) return THIRD;
        if(iceDemon(monster)
            && !(cls == MAGIC && spell(loadout).startsWith("fire ")) && !demonbane(loadout))
            return THIRD;
        if(tormented(monster) && !unshielded(monster) && !demonbane(loadout) && !abyssal(loadout))
            return TD_SHIELD;
        if(Rules.phase(monster, Phase.ABYSSAL_SIRE_TRANSITION)) return SIRE_TRANSITION;
        if(corp(monster)){
            boolean stab = loadout.getStyle().getType() == Style.Type.STAB;
            boolean suitable = cls == MAGIC || stab && (weapon.startsWith("osmumten's fang")
                || loadout.getWeapon().getSubcategory().equals("polearm")
                || weapon.contains("spear") && !weapon.startsWith("blue moon spear"));
            return suitable ? NONE : HALF;
        }
        if(named(monster, "slagilith") && !loadout.getWeapon().getSubcategory().equals("pickaxe")) return THIRD;
        if(named(monster, "zogre") || named(monster, "skogre") || named(monster, "slash bash")){
            if(spell(loadout).equals("crumble undead")) return HALF;
            return cls == RANGED && weapon.equals("comp ogre bow")
                && lower(loadout.get(Slot.AMMO)).contains(" brutal") ? NONE : QUARTER;
        }
        if(monster.hasAttribute("vampyre (t2)") && !EncounterImmunities.vampyrebane(loadout, false))
            return lower(loadout.get(Slot.RING)).equals("efaritay's aid") ? HALF : SILVER_CAP;
        int divisor = divisor(monster, cls);
        return divisor == 7 ? KRAKEN : divisor == 3 ? THIRD : NONE;
    }

    static Rule unmitigated(){ return NONE; }

    static String encounterNote(Monster monster){
        return note(zulrah(monster) ? "zulrah" : seren(monster) ? "seren" : verzikP1(monster) ? "verzik p1"
            : tekton(monster) ? "tekton" : crystal(monster) ? "vasa crystal" : iceDemon(monster) ? "ice demon"
            : tormented(monster) ? unshielded(monster) ? "tormented demon unshielded" : "tormented demon"
            : corp(monster) ? "corp" : guardian(monster) ? "cox guardian" : Rules.voidFlare(monster) ? "void flare"
            : monster.hasAttribute("leafy") ? "leafy"
            : monster.hasAttribute("vampyre (t2)") || monster.hasAttribute("vampyre (t3)") ? "vampyre" : null);
    }

    /** The encounter-notes.json note under this key (a Phase name or an encounter), or null without one. */
    static String note(String key){
        JsonElement note = key == null ? null : NOTES.get(key);
        return note == null ? null : note.getAsString();
    }

    /**
     * A uniform raw hit is transformed before its mean is calculated: division, then a random cap or
     * reroll, then a phase multiplier, then flat armour. Prefix sums keep searches fast.
     */
    static final class Rule {
        private final int numerator, divisor;
        private final boolean positiveMinimum;
        private final int limit, offset;
        private final boolean reroll;
        private final int flatArmour;
        private final boolean outputMinimum;
        private final int postNumerator, postDivisor;
        private final Map<Integer, Rule> derived = new ConcurrentHashMap<>();
        final String detail;
        private final double[] sums = new double[513];

        private Rule(int numerator, int divisor, boolean positiveMinimum, int limit, int offset,
            boolean reroll, String detail, int flatArmour, boolean outputMinimum, int postNumerator, int postDivisor){
            this.numerator = numerator;
            this.divisor = divisor;
            this.positiveMinimum = positiveMinimum;
            this.limit = limit;
            this.offset = offset;
            this.reroll = reroll;
            this.flatArmour = flatArmour;
            this.outputMinimum = outputMinimum;
            this.postNumerator = postNumerator;
            this.postDivisor = postDivisor;
            this.detail = detail;
            for(int hit = 0; hit < sums.length - 1; hit++) sums[hit + 1] = sums[hit] + mean(hit);
        }

        private long scaled(long hit){
            return positiveMinimum && hit > 0 ? Math.max(1, hit * numerator / divisor) : hit * numerator / divisor;
        }

        /** Phase multiplier and armour for one capped outcome. Flat armour applies per outcome, not to a mean. */
        private double finish(long hit, boolean armour){
            long value = hit * postNumerator / postDivisor;
            return outputMinimum ? Math.max(1, value) : Math.max(0, value - (armour ? flatArmour : 0));
        }

        /** Mean for an inaccurate hitsplat that still deals damage: flat armour only reduces accurate hits. */
        double meanInaccurate(long raw){ return mean(raw, false); }

        double mean(long raw){ return mean(raw, true); }

        private double mean(long raw, boolean armour){
            long hit = scaled(raw);
            if(limit < 0 || reroll && hit <= limit) return finish(hit, armour);
            double sum = 0;
            if(reroll){
                for(long rerolled = offset; rerolled <= limit; rerolled++)
                    sum += finish(rerolled, armour);
                return sum / (limit - offset + 1.0);
            }
            if(!outputMinimum && flatArmour == 0 && postNumerator == postDivisor) return cappedMean(hit);
            for(long cap = offset; cap <= offset + limit; cap++)
                sum += finish(Math.min(hit, cap), armour);
            return sum / (limit + 1.0);
        }

        /** Closed form of min(hit, cap) averaged over a uniform cap in [offset, offset + limit]. */
        private double cappedMean(long hit){
            long upper = offset + limit;
            if(hit >= upper) return (offset + upper) / 2.0;
            if(hit <= offset) return hit;
            long smaller = hit - offset;
            return (smaller * (offset + hit - 1) / 2.0 + (upper - hit + 1) * hit) / (limit + 1.0);
        }

        int maximum(long raw){
            long hit = scaled(raw);
            long capped = limit < 0 ? hit : Math.min(hit, reroll ? limit : offset + limit);
            return (int) finish(capped, true);
        }

        double missDamage(){ return outputMinimum ? finish(1, true) : 0; }

        double average(long minimum, long maximum){
            if(this == NONE) return (minimum + maximum) / 2.0;
            if(minimum >= 0 && maximum < sums.length - 1)
                return (sums[(int) maximum + 1] - sums[(int) minimum]) / (maximum - minimum + 1.0);
            double sum = 0;
            for(long hit = minimum; hit <= maximum; hit++) sum += mean(hit);
            return sum / (maximum - minimum + 1.0);
        }
    }

}
