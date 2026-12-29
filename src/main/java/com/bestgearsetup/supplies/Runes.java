package com.bestgearsetup.supplies;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import java.util.*;
import java.util.regex.*;
import static java.util.Collections.*;
import static net.runelite.api.gameval.ItemID.*;

/**
 * The rune types a setup's combat and support spells consume, less any the equipped staff or tome
 * supplies, plus the Book of the dead a thrall needs.
 */
public final class Runes {

/** The base runes, in the order results list them, and their short names. */
static final List<Integer> RUNES=List.of(AIRRUNE,WATERRUNE,EARTHRUNE,FIRERUNE,MINDRUNE,CHAOSRUNE,DEATHRUNE,
	BLOODRUNE,SOULRUNE,WRATHRUNE,COSMICRUNE);
private static final List<String> RUNE_NAMES=List.of("air","water","earth","fire","mind","chaos","death",
	"blood","soul","wrath","cosmic");
private static final Map<String,Map<Integer,Integer>> SPELLS=load("spell runes",true),
	SUPPORT=load("support spell runes",true), ELEMENTS=load("staff runes",false);
/** Spellbook icons of the combat spells. */
private static final Map<String,Integer> SPRITES=Names.exact("spell sprites");
/** Rune pouches, best first; the bank can't see the runes inside them. */
public static final List<Integer> POUCHES=List.of(DIVINE_RUNE_POUCH,DIVINE_RUNE_POUCH_TROUVER,
	BH_RUNE_POUCH,BH_RUNE_POUCH_TROUVER);
private static final Map<Integer,List<Integer>> SUBSTITUTES=Map.of(
	AIRRUNE,List.of(MISTRUNE,DUSTRUNE,SMOKERUNE),
	WATERRUNE,List.of(MISTRUNE,MUDRUNE,STEAMRUNE),
	EARTHRUNE,List.of(DUSTRUNE,MUDRUNE,LAVARUNE),
	FIRERUNE,List.of(SUNFIRERUNE,SMOKERUNE,STEAMRUNE,LAVARUNE),
	SOULRUNE,List.of(AETHERRUNE),COSMICRUNE,List.of(AETHERRUNE));
// "air battlestaff", "mystic dust staff", "staff of fire"; sceptres and other staves supply nothing.
private static final Pattern ELEMENTAL=Pattern.compile("(?:mystic )?(\\w+) (?:battle)?staff\\b.*"),
	BASIC=Pattern.compile("staff of (\\w+)"),
	TOME=Pattern.compile("tome of (\\w+)");

private Runes(){}

/** Staff rows list rune names. Spell rows alternate each rune name with its quantity. */
private static Map<String,Map<Integer,Integer>> load(String key,boolean quantities){
	var rows=new HashMap<String,Map<Integer,Integer>>();
	for(var entry : Names.rows(key)){
		var row=entry.getAsJsonArray();
		var cost=new LinkedHashMap<Integer,Integer>();
		for(int i=1; i<row.size(); i+=quantities ? 2 : 1){
			int id=RUNES.get(RUNE_NAMES.indexOf(row.get(i).getAsString()));
			cost.put(id,quantities ? row.get(i+1).getAsInt() : 1);
		}
		rows.put(row.get(0).getAsString(),unmodifiableMap(cost));
	}
	return rows;
}

/** The spellbook icon for a combat spell, or -1 when unknown. */
public static int sprite(String spell){
	return spell==null ? -1 : SPRITES.getOrDefault(spell.toLowerCase(Locale.ROOT),-1);
}

/** Rune quantities for one cast of a combat spell, in spellbook order. */
static Map<Integer,Integer> perCast(String spell){
	return spell==null ? emptyMap()
		: SPELLS.getOrDefault(spell.toLowerCase(Locale.ROOT),emptyMap());
}

/** Rune quantities for one support spell cast; a missing thrall tier means greater. */
static Map<Integer,Integer> supportPerCast(SupportSpell spell,Thrall tier){
	String name=spell==SupportSpell.THRALL ? (tier==null ? Thrall.GREATER : tier).name()+" thrall"
		: String.valueOf(spell);
	return SUPPORT.getOrDefault(name.toLowerCase(Locale.ROOT).replace('_',' '),emptyMap());
}

/** Duration in seconds of one support spell cast, without Master Combat Achievements rewards. */
static double supportDurationSeconds(SupportSpell spell,Outfit kit,int baseMagic,int boostedMagic){
	switch(spell){
		case MARK_OF_DARKNESS:
			return 0.6*3*baseMagic*(weaponName(kit).startsWith("purging staff") ? 5 : 1);
		case CHARGE: return 420.0;
		case THRALL: return 0.6*boostedMagic;
		default: throw new IllegalArgumentException("Unknown support spell: "+spell);
	}
}

/** Expected fraction of attack casts whose runes are saved by the weapon. */
static double runeSaveChance(Outfit kit){
	switch(weaponName(kit)){
		case "kodai wand": return 0.15;
		case "staff of the dead":
		case "toxic staff of the dead":
		case "staff of light":
		case "staff of balance": return 1.0/7;
		default: return 0.0;
	}
}

/** A short base-rune name used in estimates; unknown ids remain generic. */
static String runeName(int id){
	int index=RUNES.indexOf(id);
	return index<0 ? "rune" : RUNE_NAMES.get(index);
}

/** Item ids to bring for the setup's spells: the attack spell's runes first, then its support spells'. */
public static List<Integer> required(Setup setup){
	return setup==null ? emptyList()
		: required(setup.getLoadout(),setup.getSupportSpells(),setup.getThrall());
}

static List<Integer> required(Outfit kit,Set<SupportSpell> support,Thrall tier){
	if(kit==null) return emptyList();
	var items=new LinkedHashSet<Integer>();
	if(kit.getSpell()!=null) items.addAll(perCast(kit.getSpell().getName()).keySet());
	for(var spell : support){
		items.addAll(supportPerCast(spell,tier).keySet());
		if(spell==SupportSpell.THRALL) items.add(BOOK_OF_THE_DEAD);
	}
	items.removeAll(supplied(kit));
	return new ArrayList<>(items);
}

/** Combination, sunfire and aether runes that can be cast in place of {@code rune}. */
public static List<Integer> substitutes(int rune){return SUBSTITUTES.getOrDefault(rune,emptyList());}

/** Elemental runes the equipped staff or tome provides without limit. */
static Set<Integer> supplied(Outfit kit){
	var runes=new HashSet<Integer>();
	String weapon=weaponName(kit);
	if(weapon.startsWith("kodai wand")){
		runes.add(WATERRUNE);
	} else if(weapon.startsWith("twinflame staff")){
		runes.add(WATERRUNE);
		runes.add(FIRERUNE);
	} else {
		addElements(runes,BASIC.matcher(weapon));
		addElements(runes,ELEMENTAL.matcher(weapon));
	}
	// Only a charged tome matches; "tome of fire (empty)" supplies nothing.
	addElements(runes,TOME.matcher(name(kit.get(Slot.SHIELD))));
	return runes;
}

private static void addElements(Set<Integer> runes,Matcher matcher){
	if(matcher.matches())
		runes.addAll(ELEMENTS.getOrDefault(matcher.group(1),emptyMap()).keySet());
}

private static String weaponName(Outfit kit){return kit==null ? "" : name(kit.getWeapon());}

private static String name(Gear item){return item==null ? "" : item.getName().toLowerCase(Locale.ROOT);}
}
