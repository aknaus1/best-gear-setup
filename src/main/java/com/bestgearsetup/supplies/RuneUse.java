package com.bestgearsetup.supplies;

import com.bestgearsetup.calc.*;
import java.util.*;
import lombok.*;

/** Expected base runes consumed per kill by attack and support spells. */
@Getter @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class RuneUse {

private static final RuneUse EMPTY=new RuneUse(Collections.emptyMap(),Collections.emptyMap(),0,0);

private final Map<Integer,Double> attack, support;
private final double castsPerKill, secondsPerKill;

/** Estimate rune use from total DPS and full monster hitpoints. */
public static RuneUse of(Setup setup,int hp,int baseMagic,int boostedMagic){
	if(setup==null || hp<=0) return EMPTY;
	var kit=setup.getLoadout();
	var dps=setup.getDps();
	if(kit==null || dps==null || dps.getDps()<=0) return EMPTY;
	double seconds=hp/dps.getDps();
	if(!Double.isFinite(seconds)) return EMPTY;
	var supplied=Runes.supplied(kit);
	var special=setup.getSpecial();
	Dps ordinary=special==null ? dps : special.getOrdinary();
	double interval=ordinary.getExpectedSpeedTicks()*0.6;
	double specSeconds=special==null ? 0
		: special.getSpecsPerKill()*special.getSpec().getExpectedSpeedTicks()*0.6;
	double casts=kit.getSpell()==null || interval<=0 ? 0
		: Math.max(0,seconds-specSeconds)/interval;
	var attack=new HashMap<Integer,Double>();
	if(casts>0){
		double usedFraction=1-Runes.runeSaveChance(kit);
		Runes.perCast(kit.getSpell().getName()).forEach((rune,count) ->
			attack.put(rune,casts*count*usedFraction));
	}
	var support=new HashMap<Integer,Double>();
	if(setup.getSupportSpells()!=null){
		for(var spell : setup.getSupportSpells()){
			double duration=Runes.supportDurationSeconds(spell,kit,baseMagic,boostedMagic);
			if(duration<=0) continue;
			Runes.supportPerCast(spell,setup.getThrall()).forEach((rune,count) ->
				support.merge(rune,count*seconds/duration,Double::sum));
		}
	}
	return new RuneUse(sorted(attack,supplied),sorted(support,supplied),casts,seconds);
}

private static Map<Integer,Double> sorted(Map<Integer,Double> counts,Set<Integer> supplied){
	counts.keySet().removeAll(supplied);
	counts.values().removeIf(n -> n<=0 || !Double.isFinite(n));
	var ids=new ArrayList<>(counts.keySet());
	ids.sort(Comparator.<Integer>comparingDouble(counts::get).reversed().thenComparingInt(Runes.RUNES::indexOf));
	var ordered=new LinkedHashMap<Integer,Double>();
	for(int id : ids) ordered.put(id,counts.get(id));
	return Collections.unmodifiableMap(ordered);
}

public boolean isEmpty(){return attack.isEmpty() && support.isEmpty();}

/** Short name for a base rune id in the results view. */
public static String runeName(int id){return Runes.runeName(id);}
}
