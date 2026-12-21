package com.bestgearsetup.supplies;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.google.gson.*;
import java.util.*;
import java.util.regex.*;
import static java.util.Collections.*;
import static net.runelite.api.gameval.ItemID.*;

/**
 * The rune types a setup's combat and support spells consume, less any the equipped staff or tome
 * supplies, plus the Book of the dead a thrall needs.
 */
public final class Runes {
    private static final int AIR = AIRRUNE, WATER = WATERRUNE, EARTH = EARTHRUNE,
        FIRE = FIRERUNE, SOUL = SOULRUNE, COSMIC = COSMICRUNE;
    /** The base runes, in the order results list them, and their short names. */
    static final List<Integer> RUNES = List.of(AIR, WATER, EARTH, FIRE, MINDRUNE, CHAOSRUNE, DEATHRUNE,
        BLOODRUNE, SOUL, WRATHRUNE, COSMIC);
    private static final List<String> RUNE_NAMES = List.of("air", "water", "earth", "fire", "mind", "chaos", "death",
        "blood", "soul", "wrath", "cosmic");
    private static final Map<String, Map<Integer, Integer>> SPELLS = new HashMap<>();
    /** Spellbook icons of the combat spells. */
    private static final Map<String, Integer> SPRITES = Names.exact("spell sprites");
    /** Rune pouches, best first; the bank can't see the runes inside them. */
    public static final List<Integer> POUCHES = List.of(DIVINE_RUNE_POUCH, DIVINE_RUNE_POUCH_TROUVER,
        BH_RUNE_POUCH, BH_RUNE_POUCH_TROUVER);
    private static final Map<String, Map<Integer, Integer>> SUPPORT = new HashMap<>();
    private static final Map<Integer, List<Integer>> SUBSTITUTES = Map.of(
        AIR, List.of(MISTRUNE, DUSTRUNE, SMOKERUNE),
        WATER, List.of(MISTRUNE, MUDRUNE, STEAMRUNE),
        EARTH, List.of(DUSTRUNE, MUDRUNE, LAVARUNE),
        FIRE, List.of(SUNFIRERUNE, SMOKERUNE, STEAMRUNE, LAVARUNE),
        SOUL, List.of(AETHERRUNE), COSMIC, List.of(AETHERRUNE));
    private static final Map<String, List<Integer>> STAFF_ELEMENTS = new HashMap<>();
    // "air battlestaff", "mystic dust staff", "staff of fire"; sceptres and other staves supply nothing.
    private static final Pattern ELEMENTAL_STAFF = Pattern.compile("(?:mystic )?(\\w+) (?:battle)?staff\\b.*");
    private static final Pattern BASIC_STAFF = Pattern.compile("staff of (\\w+)");
    private static final Pattern TOME = Pattern.compile("tome of (\\w+)");

    static {
        for(var row : Names.rows("spell runes"))
            SPELLS.put(row.getAsJsonArray().get(0).getAsString(), cost(row.getAsJsonArray()));
        for(var row : Names.rows("support spell runes"))
            SUPPORT.put(row.getAsJsonArray().get(0).getAsString(), cost(row.getAsJsonArray()));
        for(var row : Names.rows("staff runes")){
            List<Integer> runes = new ArrayList<>();
            for(int i = 1; i < row.getAsJsonArray().size(); i++)
                runes.add(rune(row.getAsJsonArray().get(i).getAsString()));
            STAFF_ELEMENTS.put(row.getAsJsonArray().get(0).getAsString(), runes);
        }
    }

    private Runes(){}

    /** Rune ids and counts from a bundled row of [spell, rune, count, rune, count...], in order. */
    private static Map<Integer, Integer> cost(JsonArray row){
        Map<Integer, Integer> cost = new LinkedHashMap<>();
        for(int i = 1; i < row.size(); i += 2)
            cost.put(rune(row.get(i).getAsString()), row.get(i + 1).getAsInt());
        return unmodifiableMap(cost);
    }

    private static int rune(String name){ return RUNES.get(RUNE_NAMES.indexOf(name)); }

    /** The spellbook icon for a combat spell, or -1 when unknown. */
    public static int sprite(String spellName){
        return spellName == null ? -1 : SPRITES.getOrDefault(spellName.toLowerCase(Locale.ROOT), -1);
    }

    /** Rune quantities for one cast of a combat spell, in spellbook order. */
    static Map<Integer, Integer> perCast(String spellName){
        return spellName == null ? emptyMap()
            : SPELLS.getOrDefault(spellName.toLowerCase(Locale.ROOT), emptyMap());
    }

    /** Rune quantities for one support spell cast; a missing thrall tier means greater. */
    static Map<Integer, Integer> supportPerCast(SupportSpell spell, Thrall tier){
        String name = spell == SupportSpell.THRALL ? (tier == null ? Thrall.GREATER : tier).name() + " thrall"
            : String.valueOf(spell);
        return SUPPORT.getOrDefault(name.toLowerCase(Locale.ROOT).replace('_', ' '), emptyMap());
    }

    /** Duration in seconds of one support spell cast, without Master Combat Achievements rewards. */
    static double supportDurationSeconds(SupportSpell spell, Outfit loadout, int baseMagic, int boostedMagic){
        switch(spell){
            case MARK_OF_DARKNESS:
                return 0.6 * 3 * baseMagic * (name(loadout == null ? null : loadout.get(Slot.WEAPON))
                    .startsWith("purging staff") ? 5 : 1);
            case CHARGE: return 420.0;
            case THRALL: return 0.6 * boostedMagic;
            default: throw new IllegalArgumentException("Unknown support spell: " + spell);
        }
    }

    /** Expected fraction of attack casts whose runes are saved by the weapon. */
    static double runeSaveChance(Outfit loadout){
        String weapon = name(loadout == null ? null : loadout.get(Slot.WEAPON));
        switch(weapon){
            case "kodai wand": return 0.15;
            case "staff of the dead":
            case "toxic staff of the dead":
            case "staff of light":
            case "staff of balance": return 1.0 / 7;
            default: return 0.0;
        }
    }

    /** A short base-rune name used in estimates; unknown ids remain generic. */
    static String runeName(int runeId){
        int index = RUNES.indexOf(runeId);
        return index < 0 ? "rune" : RUNE_NAMES.get(index);
    }

    /** Item ids to bring for the setup's spells: the attack spell's runes first, then its support spells'. */
    public static List<Integer> required(Setup setup){
        return setup == null ? emptyList()
            : required(setup.getLoadout(), setup.getSupportSpells(), setup.getThrall());
    }

    static List<Integer> required(Outfit loadout, Set<SupportSpell> support, Thrall tier){
        if(loadout == null) return emptyList();
        Set<Integer> items = new LinkedHashSet<>();
        if(loadout.getSpell() != null) items.addAll(perCast(loadout.getSpell().getName()).keySet());
        for(var spell : support){
            items.addAll(supportPerCast(spell, tier).keySet());
            if(spell == SupportSpell.THRALL) items.add(BOOK_OF_THE_DEAD);
        }
        items.removeAll(supplied(loadout));
        return new ArrayList<>(items);
    }

    /** Combination, sunfire and aether runes that can be cast in place of {@code rune}. */
    public static List<Integer> substitutes(int rune){ return SUBSTITUTES.getOrDefault(rune, emptyList()); }

    /** Elemental runes the equipped staff or tome provides without limit. */
    static Set<Integer> supplied(Outfit loadout){
        Set<Integer> runes = new HashSet<>();
        String weapon = name(loadout.get(Slot.WEAPON));
        if(weapon.startsWith("kodai wand")){
            runes.add(WATER);
        } else if(weapon.startsWith("twinflame staff")){
            runes.add(WATER);
            runes.add(FIRE);
        } else {
            addElements(runes, BASIC_STAFF.matcher(weapon));
            addElements(runes, ELEMENTAL_STAFF.matcher(weapon));
        }
        // Only a charged tome matches; "tome of fire (empty)" supplies nothing.
        addElements(runes, TOME.matcher(name(loadout.get(Slot.SHIELD))));
        return runes;
    }

    private static void addElements(Set<Integer> runes, Matcher matcher){
        if(matcher.matches())
            runes.addAll(STAFF_ELEMENTS.getOrDefault(matcher.group(1), emptyList()));
    }

    private static String name(Gear item){ return item == null ? "" : item.getName().toLowerCase(Locale.ROOT); }
}
