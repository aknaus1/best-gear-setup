package com.bestgearsetup.supplies;

import com.bestgearsetup.calc.*;
import java.util.*;
import lombok.*;

/** Expected base runes consumed per kill by attack and support spells. */
@Getter @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class RuneUse {
    private static final RuneUse EMPTY = new RuneUse(sorted(Collections.emptyMap()), sorted(Collections.emptyMap()), 0, 0);

    private final Map<Integer, Double> attack, support;
    private final double castsPerKill, secondsPerKill;

    /** Estimate rune use from total DPS and full monster hitpoints. */
    public static RuneUse of(Setup setup, int hp, int baseMagic, int boostedMagic){
        if(setup == null || setup.getLoadout() == null || setup.getDps() == null
            || setup.getDps().getDps() <= 0 || hp <= 0) return EMPTY;
        double seconds = hp / setup.getDps().getDps();
        if(!Double.isFinite(seconds)) return EMPTY;
        Outfit kit = setup.getLoadout();
        var supplied = Runes.supplied(kit);
        var special = setup.getSpecial();
        Dps ordinary = special == null ? setup.getDps() : special.getOrdinary();
        double interval = ordinary.getExpectedSpeedTicks() * 0.6;
        double specSeconds = special == null ? 0
            : special.getSpecsPerKill() * special.getSpec().getExpectedSpeedTicks() * 0.6;
        double casts = kit.getSpell() == null || interval <= 0 ? 0
            : Math.max(0, seconds - specSeconds) / interval;
        Map<Integer, Double> attack = new HashMap<>();
        if(casts > 0){
            double usedFraction = 1 - Runes.runeSaveChance(kit);
            Runes.perCast(kit.getSpell().getName()).forEach((rune, count) -> {
                if(!supplied.contains(rune)) attack.put(rune, casts * count * usedFraction);
            });
        }
        Map<Integer, Double> support = new HashMap<>();
        if(setup.getSupportSpells() != null){
            for(var spell : setup.getSupportSpells()){
                double duration = Runes.supportDurationSeconds(spell, kit, baseMagic, boostedMagic);
                if(duration <= 0) continue;
                Runes.supportPerCast(spell, setup.getThrall()).forEach((rune, count) -> {
                    if(!supplied.contains(rune))
                        support.merge(rune, count * seconds / duration, Double::sum);
                });
            }
        }
        return new RuneUse(sorted(attack), sorted(support), casts, seconds);
    }

    private static Map<Integer, Double> sorted(Map<Integer, Double> counts){
        var entries = new ArrayList<>(counts.entrySet());
        entries.removeIf(entry -> entry.getValue() <= 0 || !Double.isFinite(entry.getValue()));
        entries.sort(Comparator.<Map.Entry<Integer, Double>>comparingDouble(Map.Entry::getValue).reversed()
            .thenComparingInt(entry -> Runes.RUNES.indexOf(entry.getKey())));
        Map<Integer, Double> ordered = new LinkedHashMap<>();
        for(var entry : entries) ordered.put(entry.getKey(), entry.getValue());
        return Collections.unmodifiableMap(ordered);
    }

    public boolean isEmpty(){ return attack.isEmpty() && support.isEmpty(); }

    /** Short name for a base rune id in the results view. */
    public static String runeName(int id){ return Runes.runeName(id); }
}
