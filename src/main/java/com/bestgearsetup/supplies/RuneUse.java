package com.bestgearsetup.supplies;

import com.bestgearsetup.calc.*;
import java.util.*;
import lombok.Getter;

/** Expected base runes consumed per kill by attack and support spells. */
@Getter public final class RuneUse {
    private static final RuneUse EMPTY = new RuneUse(Collections.emptyMap(), Collections.emptyMap(), 0, 0);

    private final Map<Integer, Double> attack;
    private final Map<Integer, Double> support;
    private final double castsPerKill, secondsPerKill;

    private RuneUse(Map<Integer, Double> attack, Map<Integer, Double> support, double castsPerKill,
        double secondsPerKill){
        this.attack = sorted(attack);
        this.support = sorted(support);
        this.castsPerKill = castsPerKill;
        this.secondsPerKill = secondsPerKill;
    }

    /** Estimate rune use from total DPS and full monster hitpoints. */
    public static RuneUse of(Setup setup, int monsterHitpoints, int baseMagic, int boostedMagic){
        if(setup == null || setup.getLoadout() == null || setup.getDps() == null
            || setup.getDps().getDps() <= 0 || monsterHitpoints <= 0) return EMPTY;
        double seconds = monsterHitpoints / setup.getDps().getDps();
        if(!Double.isFinite(seconds)) return EMPTY;
        Outfit loadout = setup.getLoadout();
        var supplied = Runes.supplied(loadout);
        var special = setup.getSpecial();
        Dps ordinary = special == null ? setup.getDps() : special.getOrdinary();
        double interval = ordinary.getExpectedSpeedTicks() * 0.6;
        double specSeconds = special == null ? 0
            : special.getSpecsPerKill() * special.getSpec().getExpectedSpeedTicks() * 0.6;
        double casts = loadout.getSpell() == null || interval <= 0 ? 0
            : Math.max(0, seconds - specSeconds) / interval;
        Map<Integer, Double> attack = new HashMap<>();
        if(casts > 0){
            double usedFraction = 1 - Runes.runeSaveChance(loadout);
            Runes.perCast(loadout.getSpell().getName()).forEach((rune, count) -> {
                if(!supplied.contains(rune)) attack.put(rune, casts * count * usedFraction);
            });
        }
        Map<Integer, Double> support = new HashMap<>();
        if(setup.getSupportSpells() != null){
            for(var spell : setup.getSupportSpells()){
                double duration = Runes.supportDurationSeconds(spell, loadout, baseMagic, boostedMagic);
                if(duration <= 0) continue;
                Runes.supportPerCast(spell, setup.getThrall()).forEach((rune, count) -> {
                    if(!supplied.contains(rune))
                        support.merge(rune, count * seconds / duration, Double::sum);
                });
            }
        }
        return new RuneUse(attack, support, casts, seconds);
    }

    private static Map<Integer, Double> sorted(Map<Integer, Double> counts){
        List<Map.Entry<Integer, Double>> entries = new ArrayList<>(counts.entrySet());
        entries.removeIf(entry -> entry.getValue() <= 0 || !Double.isFinite(entry.getValue()));
        entries.sort(Comparator.<Map.Entry<Integer, Double>>comparingDouble(Map.Entry::getValue).reversed()
            .thenComparingInt(entry -> Runes.RUNES.indexOf(entry.getKey())));
        Map<Integer, Double> ordered = new LinkedHashMap<>();
        for(var entry : entries) ordered.put(entry.getKey(), entry.getValue());
        return Collections.unmodifiableMap(ordered);
    }

    public boolean isEmpty(){ return attack.isEmpty() && support.isEmpty(); }

    /** Short name for a base rune id in the results view. */
    public static String runeName(int runeId){ return Runes.runeName(runeId); }
}
