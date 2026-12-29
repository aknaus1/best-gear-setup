package com.bestgearsetup.supplies;

import com.bestgearsetup.SearchResults;
import com.bestgearsetup.account.BoostAccess;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.calc.Overheads.Overhead;
import com.bestgearsetup.data.*;
import com.google.gson.*;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.stream.*;
import lombok.Value;
import static java.lang.Math.*;
import static net.runelite.api.gameval.ItemID.*;

/**
 * What a trip to a target outside the raids carries besides its gear, for the Kills per trip setting: each boost's
 * bottles, the prayer restores its kills need, an antipoison or antivenom against a target that poisons or envenoms,
 * and (Fill inventory with food) food in the inventory slots left over. A kill lasts the target's hitpoints over the setup's DPS, as the TTK
 * line shows. Prayer is the setup's offensive prayer and the target's recommended overhead ({@link Overheads}), kept on
 * throughout; a target without advice needs none.
 */
public final class Supplies {

static final String SUPER_RESTORE="Super restore", SANFEW="Sanfew serum";
private static final Map<String,Integer> DRAIN_EFFECTS=Names.exact("prayer drain");
/** Doses per item of boosts that aren't four-dose bottles. */
private static final Map<String,Integer> BOOST_DOSES=Names.exact("boost doses");
/** One-bite foods as [name, item id], best heal first. */
private static final JsonArray FOODS=Names.rows("trip foods");
/** Wave and challenge fights (Fight Caves, Inferno, Colosseum, Gauntlet), where one run is the trip. */
private static final Names.NameList ONE_RUN=Names.list("one-run fights");
public static final int INVENTORY_SLOTS=28;
/** A max hit from which karambwans are mixed in for combo eating: one hit can outdo a shark's 20 healing. */
static final int COMBO_MAX_HIT=20;
/** Food packed in case of a mistake when protection blocks every attack, instead of filling the inventory. */
static final int EMERGENCY_FOOD=3;
/** Attack styles a protection from melee blocks, magical and ranged melee included (Wiki). */
private static final Set<String> MELEE_STYLES=Set.of("crush","slash","stab","melee","magical melee",
	"ranged melee");
/** Most other owned foods the bank layout offers besides the combo food. */
static final int ALTERNATIVES=3;

private Supplies(){}

/** One kind of carried supply: its bank ids (its own first, then alternatives) and how many to bring. */
@Value
public static class Supply {
	String name;
	List<Integer> ids;
	int count;
}

/** Whether {@code monster} is fought in a wave or challenge run, which Kills per trip doesn't repeat. */
public static boolean oneRun(Monster monster){return monster!=null && ONE_RUN.matches(monster.getLowerName());}

/** The Kills per trip setting for {@code monster}: 1 for a {@link #oneRun} fight. */
public static int kills(Monster monster,int setting){return oneRun(monster) ? 1 : setting;}

/** Seconds one kill takes: the target's hitpoints over the setup's DPS; infinite without fixed HP or damage. */
public static double killSeconds(Setup setup,SearchResults results){
	double dps=setup.getDps()==null ? 0 : setup.getDps().getPrimaryDps();
	int hp=results.getStartingHitpoints();
	return dps>0 && hp>0 ? hp/dps : Double.POSITIVE_INFINITY;
}

/**
 * Prayer points one kill drains. Every tick the active prayers' drain effects add up toward a resistance of
 * {@code 2 × prayer bonus + 60}, and each time it is reached a point is lost (Wiki: Prayer); 0 when the kill
 * never ends.
 */
public static double prayerPerKill(Setup setup,SearchResults results){
	var offensive=results.getPrayers()==null ? null : results.getPrayers().get(setup.getCombatClass());
	// Protection prayer contributes 12 alongside the offensive prayer (Wiki: Prayer).
	int drain=(needsOverhead(setup,results) ? 12 : 0)
		+ (offensive==null ? 0 : DRAIN_EFFECTS.getOrDefault(offensive.getName().toLowerCase(Locale.ROOT),0));
	int bonus=0;
	for(Slot slot : Slot.values()){
		var item=setup.getLoadout().get(slot);
		if(item!=null) bonus+=item.getPrayerBonus();
	}
	double seconds=killSeconds(setup,results);
	// A prayer point lasts 60 ticks per unit of drain effect before any prayer bonus.
	return Double.isFinite(seconds) ? seconds*drain/((2.0*bonus+60)*0.6) : 0;
}

/**
 * Whether a protection prayer drains during the kill: only when the target's advice names one the Prayer level
 * allows. A target that needs none, or that praying doesn't help against or has no advice, drains none. A switching
 * fight keeps one on at a time.
 */
static boolean needsOverhead(Setup setup,SearchResults results){
	var advice=results.overhead(setup.getCombatClass());
	if(advice==null) return false;
	Levels levels=results.getLevels()==null ? Levels.maxed() : results.getLevels();
	return advice.getPrayer()!=null && advice.getPrayer().getLevel()<=levels.getPrayer();
}

/** Whether a trip to {@code monster} withdraws this boost: never raid supplies, NMZ potions only in Nightmare Zone. */
public static boolean takes(Potion potion,Monster monster){
	return !potion.isRaidSupply() && (!potion.getAttributes().contains("nmz")
		|| monster.getLowerName().contains("(nightmare zone"));
}

/**
 * The supplies {@code kills} kills need: each boost's bottles, the {@code antifire} a dragon's breath needs
 * ({@link Antifire#NONE} when fire protection isn't required), prayer restores, a bottle of cure against a target
 * that poisons, a God Wars trip's god items the setup doesn't wear ({@link GodWarsProtection}), then with
 * {@code food} food in the free slots. Empty for raid targets, whose supplies come from the raid.
 *
 * @param excluded whether an item id is on the Excluded items list, which drops that cure for the next
 */
public static List<Supply> plan(Setup setup,SearchResults results,List<Potion> potions,int kills,
	boolean food,IntPredicate owns,Antifire antifire,IntPredicate excluded){
	var out=new ArrayList<Supply>();
	Monster target=setup==null ? null : results.getMonster();
	if(target==null || Scaling.raid(target)!=Scaling.Raid.NONE) return out;
	Levels levels=results.getLevels()==null ? Levels.maxed() : results.getLevels();
	kills=kills(target,kills);
	double seconds=killSeconds(setup,results)*kills;
	for(Potion potion : potions)
		if(takes(potion,target))
			out.add(new Supply(Game.titleCase(potion.getName()),new ArrayList<>(BoostAccess.itemIds(potion)),
				boostBottles(potion,level(levels,potion.getSkill()),seconds)));
	// A dose of antifire lasts 6 minutes, of super antifire 3 (Wiki); the extended potion is its alternative.
	if(antifire!=Antifire.NONE && Dragonfire.takesPotion(target)){
		int duration=antifire==Antifire.SUPER ? 180 : 360;
		int doses=Double.isFinite(seconds) ? max(1,(int) ceil(seconds/duration)) : 1;
		out.add(new Supply(antifire.toString(),doses(antifire.getItemId(),antifire.getExtendedId()),(doses+3)/4));
	}
	addRestores(out,prayerPerKill(setup,results)*kills,levels.getPrayer(),owns);
	Supply cure=cure(setup,target,excluded);
	if(cure!=null) out.add(cure);
	var godItems=new ArrayList<Gear>();
	for(var need : results.getGodItems()){
		Supply godItem=need.supply(setup,godItems);
		if(godItem!=null) out.add(godItem);
	}
	if(food)
		addFood(out,foodSlots(target,results.overhead(setup.getCombatClass()),setup,antifire,levels,
			INVENTORY_SLOTS-usedSlots(setup,out)),owns,maxHit(target)>=COMBO_MAX_HIT);
	return out;
}

/**
 * The bottle of cure a trip brings against a target that poisons or envenoms, or null: anti-venom+ also cures
 * poison, and a superantipoison is the usual bottle against poison alone. An excluded bottle (by its 4-dose id)
 * gives way to the next, which any later bottle still stands in for. Raids hand out their own supplies, and a
 * serpentine helm makes the wearer immune to both.
 */
public static Supply cure(Setup setup,Monster monster,IntPredicate excluded){
	if(setup==null || monster==null || Scaling.raid(monster)!=Scaling.Raid.NONE
		|| StatusEffects.serpentineHelm(setup.getLoadout()))
		return null;
	// Anti-venom+, then extended anti-venom+.
	var antivenom=doses(ANTIVENOM_4,EXTENDED_ANTIVENOM_4);
	var bottles=new LinkedHashMap<String,List<Integer>>();
	if("venom".equals(monster.getPoisons())){
		bottles.put("Anti-venom+",antivenom);
		bottles.put("Anti-venom",doses(ANTIVENOM4));
	} else if("poison".equals(monster.getPoisons())){
		bottles.put("Superantipoison",doses(_4DOSE2ANTIPOISON));
		bottles.put("Antidote++",doses(ANTIDOTE__4));
		bottles.put("Anti-venom+",antivenom);
	}
	String name=null;
	var ids=new ArrayList<Integer>();
	for(var bottle : bottles.entrySet()){
		if(!excluded.test(bottle.getValue().get(0))){
			if(name==null) name=bottle.getKey();
			ids.addAll(bottle.getValue());
		}
	}
	return name==null ? null : new Supply(name,ids,1);
}

/** The highest max hit of the target's attacks besides dragonfire, which fire protection blocks; -1 without data. */
static int maxHit(Monster monster){
	var attacks=monster.getAttackStyles();
	return attacks==null ? -1 : attacks.entrySet().stream().filter(a -> !a.getKey().equals("dragonfire"))
		.mapToInt(a -> a.getValue().getMaxHit()).max().orElse(-1);
}

/**
 * Food slots of the {@code free} ones: none against a target that can't hurt you (its advice says it doesn't attack,
 * or every attack hits 0), {@link #EMERGENCY_FOOD} when your protection blocks it: an ordinary target (not a boss)
 * each of whose attacks hits 0 or is blocked: a
 * melee, magic or ranged attack by the one overhead its advice keeps up (it blocks all of an ordinary monster's
 * damage, Wiki: Protect from Melee; magical and ranged melee count as melee, magical ranged as ranged), dragonfire by
 * full fire protection ({@link Dragonfire#blocksBreath}), and a metal dragon's melee by standing at range.
 * A boss, a typeless or unknown attack, a switching fight or missing data fills them all.
 */
static int foodSlots(Monster monster,Overheads.Advice advice,Setup setup,Antifire antifire,Levels levels,
	int free){
	if(advice!=null && advice.getNote().startsWith("It doesn't attack")) return 0;
	var attacks=monster.getAttackStyles();
	if(monster.isBoss() || attacks==null || attacks.isEmpty()) return free;
	Overhead prayer=advice==null || advice.isSwitching() || advice.getPrayer()==null
		|| advice.getPrayer().getLevel()>levels.getPrayer() ? null : advice.getPrayer();
	boolean distant=setup.getCombatClass()!=Combat.MELEE && Dragonfire.keepsDistance(monster), hits=false;
	for(var attack : attacks.entrySet()){
		var hit=attack.getValue();
		if(hit.getMaxHit()<=0) continue;
		if(hit.isTypeless()) return free;
		hits=true;
		String style=attack.getKey();
		if(style.equals("dragonfire")){
			if(!Dragonfire.blocksBreath(monster,setup.getLoadout(),antifire,prayer==Overhead.MAGIC)) return free;
			continue;
		}
		Overhead blocker=MELEE_STYLES.contains(style) ? Overhead.MELEE : style.equals("magic") ? Overhead.MAGIC
			: style.equals("ranged") || style.equals("magical ranged") ? Overhead.MISSILES : null;
		if(blocker==null || blocker!=prayer && !(blocker==Overhead.MELEE && distant)) return free;
	}
	return hits ? min(free,EMERGENCY_FOOD) : 0;
}

/**
 * Items of a boost for {@code seconds} of combat. A dose is drunk again once half its boost has drained, a level a
 * minute, the first after half a minute on average; a divine dose counts as an ordinary one. Each item holds four
 * doses unless {@code name-lists.json} ("boost doses") says otherwise: two for a wild pie, one for a butterfly jar. A heart is
 * carried once.
 */
static int boostBottles(Potion potion,int level,double seconds){
	String name=potion.getName().toLowerCase(Locale.ROOT);
	int boost=potion.boost(level)-level;
	if(name.contains("heart") || boost<=0 || !Double.isFinite(seconds)) return 1;
	int doses=max(1,(int) ceil(seconds/((boost/2+0.5)*60)));
	int perItem=BOOST_DOSES.getOrDefault(name,4);
	return (doses+perItem-1)/perItem;
}

private static int level(Levels levels,String skill){
	switch(skill==null ? "" : skill.toLowerCase(Locale.ROOT)){
		case "attack": return levels.getAttack();
		case "strength": return levels.getStrength();
		case "defence": return levels.getDefence();
		case "ranged": return levels.getRanged();
		default: return levels.getMagic();
	}
}

/**
 * Restore bottles for the {@code points} beyond the full {@code level} the trip starts with: super restores
 * ({@code 8 + level / 4} a dose) when the player owns them, else Sanfew serums ({@code 4 + level × 3 / 10}) when
 * owned, otherwise prayer potions ({@code 7 + level / 4}) (Wiki). The other restores follow as bank alternatives.
 */
static void addRestores(List<Supply> out,double points,int level,IntPredicate owns){
	var restores=BoostAccess.doseIds(_4DOSE2RESTORE);
	var sanfews=BoostAccess.doseIds(SANFEW_SALVE_4_DOSE);
	var prayers=BoostAccess.doseIds(_4DOSEPRAYERRESTORE);
	boolean superRestore=restores.stream().anyMatch(owns::test);
	boolean sanfew=!superRestore && sanfews.stream().anyMatch(owns::test);
	int perDose=superRestore ? 8+level/4 : sanfew ? 4+level*3/10 : 7+level/4;
	int doses=(int) ceil((points-level)/perDose);
	if(doses<=0) return;
	List<Integer> ids=new ArrayList<>(superRestore ? restores : sanfew ? sanfews : prayers);
	ids.addAll(superRestore ? sanfews : restores);
	ids.addAll(superRestore || sanfew ? prayers : sanfews);
	out.add(new Supply(superRestore ? SUPER_RESTORE : sanfew ? SANFEW : "Prayer potion",ids,(doses+3)/4));
}

private static List<Integer> doses(int... fourDoses){
	var ids=new ArrayList<Integer>();
	for(int fourDose : fourDoses) ids.addAll(BoostAccess.doseIds(fourDose));
	return ids;
}

/** Slots taken before food: a spec switch's items, a rune pouch and spell items beyond its three, and each bottle. */
public static int usedSlots(Setup setup,List<Supply> supplies){
	int used=supplies.stream().mapToInt(Supply::getCount).sum(), spellItems=Runes.required(setup).size();
	if(spellItems>0) used+=1+max(0,spellItems-3);
	return used+switches(setup).size();
}

/** Special attack items in bank order. Loaded darts occupy no inventory slot. */
public static List<Gear> switches(Setup setup){
	var spec=setup.getSpecial();
	if(spec==null) return List.of();
	return Stream.of(spec.getWeapon()==setup.getLoadout().getWeapon() ? null : spec.getWeapon(),
		spec.getOffhand(),spec.getAmmo()).filter(Objects::nonNull).collect(Collectors.toList());
}

/**
 * Food for {@code free} slots: the best one-bite food the player owns (sharks if none), with up to
 * {@link #ALTERNATIVES} other owned foods plus any unpacked karambwans as alternatives. With four or more free,
 * up to one in four slots each of owned cooked karambwans, eaten in the same tick ({@code combo}: only
 * against a target hitting {@link #COMBO_MAX_HIT} or more), and owned Saradomin brews, at most one per super restore
 * bottle, which restores the stats a brew drains.
 */
public static void addFood(List<Supply> out,int free,IntPredicate owns,boolean combo){
	if(free<=0) return;
	String main="Shark";
	int cooked=TBWT_COOKED_KARAMBWAN;
	var ids=new ArrayList<Integer>();
	for(var entry : FOODS){
		var row=entry.getAsJsonArray();
		int id=row.get(1).getAsInt();
		if(id==cooked || !owns.test(id) || ids.size()>ALTERNATIVES) continue;
		if(ids.isEmpty()) main=row.get(0).getAsString();
		ids.add(id);
	}
	if(ids.isEmpty()) ids.add(SHARK);
	int share=free/4;
	boolean hasCombo=owns.test(cooked);
	int combos=combo && hasCombo ? share : 0;
	if(hasCombo && combos==0) ids.add(cooked);
	int restores=0;
	for(var s : out)
		if(s.name.equals(SUPER_RESTORE) || s.name.equals(SANFEW)) restores+=s.count;
	var brewIds=BoostAccess.doseIds(_4DOSEPOTIONOFSARADOMIN);
	int brews=share>0 && brewIds.stream().anyMatch(owns::test) ? min(share,restores) : 0;
	out.add(new Supply(main,ids,free-combos-brews));
	if(combos>0) out.add(new Supply("Cooked karambwan",List.of(cooked),combos));
	if(brews>0) out.add(new Supply("Saradomin brew",brewIds,brews));
}

/** Whether {@code id} is one of the trip's one-bite foods. */
public static boolean isFood(int id){
	for(var row : FOODS)
		if(row.getAsJsonArray().get(1).getAsInt()==id) return true;
	return false;
}

/** The supplies by count and name, e.g. "2 Super combat potion, 3 Super restore". */
public static String summary(List<Supply> supplies){
	return supplies.stream().map(s -> s.count+" "+s.name).collect(Collectors.joining(", "));
}
}
