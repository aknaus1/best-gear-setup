package com.bestgearsetup.data;

import java.util.*;
import java.util.stream.Collectors;
import lombok.Data;
import net.runelite.api.gameval.ItemID;

/**
 * A piece of equipment or a weapon from the bundled data. Weapons carry the extra
 * weapon-only fields (speed, styles, ammunition); armour leaves them at their defaults.
 */
@Data
public class Gear implements Cloneable {

/** Historical Leagues rewards, by name; Gson skips static fields. */
private static final Names.NameList LEAGUE_EQUIPMENT=Names.list("league equipment");
/** Deadman item ids that are main-game cosmetics, and blighted Deadman weapons named without the suffix. */
private static final Names.NameList MAIN_GAME_DEADMAN=Names.list("main-game deadman item ids");
private static final Names.NameList BLIGHTED_DEADMAN=Names.list("blighted deadman item ids");

static final Map<String,Integer> HILTS=Names.exact("defender hilts");
private static final Set<Integer> KITS=new HashSet<>();
static {
	Names.rows("kitted items").forEach(id -> KITS.add(id.getAsInt()));
}

/** A decorated version, including those listed separately in the snapshot. */
public boolean isKitted(){return KITS.contains(id);}

/** Account items relevant to the unrestricted comparison, even in carried-only mode. */
public static Set<Integer> decorations(Set<Integer> owned){
	var ids=new HashSet<>(KITS);
	ids.addAll(HILTS.values());
	ids.retainAll(owned);
	return ids;
}

/** The matching Ghommal hilt for this defender, or null. */
public Integer hilt(){return HILTS.get(String.valueOf(id));}

private int id;
private transient Integer grams;

private static final class Weights {
	static final com.google.gson.JsonObject DATA=Names.load("/com/bestgearsetup/weights.json");
}

/** Equipped grams by actual item id, including negative weights. */
public int getGrams(){
	if(grams==null){
		var value=Weights.DATA.get(String.valueOf(id));
		grams=value==null ? 0 : value.getAsInt();
	}
	return grams;
}

private String name;
/** Original snapshot identity for stat-identical cosmetics whose display name has a prefix. */
private String combatName;
/** Snapshot id of the item a stat-identical cosmetic copies, so it casts the same spells; null for snapshot items. */
private Integer combatId;
/** Fixed acquisition price used by offline tests; the plugin prices items from RuneLite at search time. */
private long price;
private boolean tradeable, members;

/** Item ids folded into this entry (ornament kits, charges, recolours). */
private List<Integer> variants;

/** Filled in by {@link Game} from the slot the item was listed under. */
private transient Slot slot;
/** Derived from the names and id; cleared by their setters. Transient keeps them out of Gson and equals. */
private transient String lowerCombatName;
@lombok.Setter(lombok.AccessLevel.NONE)
private transient String familyName;
private transient Boolean dmmEquipment;
/** A cosmetic copy of earned gear (dragon defender (t), ornamented Void): its ornament kit alone doesn't buy it. */
private transient boolean earnedCosmetic;

private int stabBonus, slashBonus, crushBonus, rangedBonus, magicBonus, meleeStr, rangedStr;
/** Magic damage bonus in percent. */
private double magicStr;
private int prayerBonus;

private int stabDef, slashDef, crushDef, rangedDef, magicDef;

private int attackReq=1, strengthReq=1, defenceReq=1, rangedReq=1, magicReq=1, prayerReq=1;
private int hitpointsReq=1, slayerReq=1;
/** Combined combat level gate (e.g. black masks), separate from individual skill levels. */
private int combatReq;

// Weapon-only fields
private boolean twoHanded;
private String subcategory;
private int attackSpeed;
private List<String> styles;
private List<Integer> ammunition;

/** A catalogue copy owns its mutable lists. Their elements and the cached names and DMM flag are immutable. */
Gear copy(){
	try {
		Gear copy=(Gear) super.clone();
		if(styles!=null) copy.styles=new ArrayList<>(styles);
		if(ammunition!=null) copy.ammunition=new ArrayList<>(ammunition);
		if(variants!=null) copy.variants=new ArrayList<>(variants);
		return copy;
	} catch(CloneNotSupportedException e){
		throw new AssertionError(e);
	}
}

public List<String> getStyles(){return styles==null ? Collections.emptyList() : styles;}

public List<Integer> getVariants(){return variants==null ? Collections.emptyList() : variants;}

/** Every folded id, starting with this item's own id. */
Set<Integer> allIds(){
	var ids=new LinkedHashSet<Integer>();
	ids.add(id);
	ids.addAll(getVariants());
	return ids;
}

/** Catalogue folding alone is not evidence that a cosmetic or earned upgrade is owned. */
public List<Integer> getOwnershipVariants(){
	return getVariants().stream().filter(variant -> variant==id || OwnershipRules.equivalent(id,variant)
		&& ItemCosts.equivalent(id,variant)).collect(Collectors.toList());
}

public List<Integer> getAmmunition(){return ammunition==null ? Collections.emptyList() : ammunition;}

public String getSubcategory(){return subcategory==null ? "" : subcategory;}

public String getName(){return name==null ? "" : name;}

public void setName(String name){
	this.name=name;
	familyName=null;
	lowerCombatName=null;
	dmmEquipment=null;
}

/** A slot's item menus compare many of the same names on each search. */
public String getFamilyName(){
	if(familyName==null) familyName=Game.familyName(getName());
	return familyName;
}

public void setCombatName(String combatName){
	this.combatName=combatName;
	lowerCombatName=null;
}

public void setId(int id){
	this.id=id;
	grams=null;
	dmmEquipment=null;
}

/** {@link #getCombatName()} in lower case; the search matches it for every candidate it scores. */
public String getLowerCombatName(){
	String lower=lowerCombatName;
	if(lower==null) lowerCombatName=lower=getCombatName().toLowerCase(Locale.ROOT);
	return lower;
}

/** Spell lists name snapshot ids, so a folded cosmetic shown separately checks them as its original. */
public int getCombatId(){return combatId==null ? id : combatId;}

/** Combat effects keep the original snapshot identity when a folded cosmetic is shown separately. */
public String getCombatName(){return combatName==null ? getName() : combatName;}

/** Deadman variants, including corrupted weapons whose API names omit the DMM suffix. */
public boolean isDmmEquipment(){
	Boolean dmm=dmmEquipment;
	if(dmm==null) dmmEquipment=dmm=dmmEquipmentUncached();
	return dmm;
}

private String lowerName(){return getName().toLowerCase(Locale.ROOT);}

private boolean dmmEquipmentUncached(){
	// Armageddon reward cosmetics are named "(Deadman)" but usable on main-game worlds.
	String key=String.valueOf(id);
	if(MAIN_GAME_DEADMAN.matches(key)) return false;
	String lower=lowerName();
	return lower.contains("(dmm)") || lower.contains("(deadman)") || BLIGHTED_DEADMAN.matches(key);
}

/** Bounty Hunter variants, including the untagged blighted Vesta's longsword. */
public boolean isBountyHunterEquipment(){
	String lower=lowerName();
	return lower.contains("(bh)") || lower.contains("(bounty hunter)")
		|| lower.equals("vesta's blighted longsword")
		|| id==ItemID.BH_VESTAS_LONGSWORD || id==ItemID.BH_VESTAS_LONGSWORD_INACTIVE;
}

/** Historical Leagues rewards; a separate DMM variant keeps its existing access category. */
public boolean isLeagueEquipment(){
	return !isDmmEquipment() && LEAGUE_EQUIPMENT.matches(lowerName());
}

/** Explicitly labelled beta equipment. */
public boolean isBetaEquipment(){
	String lower=lowerName();
	return lower.contains("(beta)") || lower.startsWith("beta ");
}

@Override public String toString(){return name;}
}
