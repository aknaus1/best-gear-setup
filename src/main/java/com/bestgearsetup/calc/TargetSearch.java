package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;
import java.util.function.*;
import lombok.RequiredArgsConstructor;

/**
 * Searches one target one style at a time. Callers supply the ownership and price policy and decide what to cache.
 * Every tab starts with a fresh optimizer, so the what-if view never shares a running search's mutable calculations.
 */
@RequiredArgsConstructor
public final class TargetSearch {
    private final Limits limits;
    private final Function<Limits, Optimizer> factory;

    /** One style tab, also used to make the view's independent recalculators. */
    public Optimizer optimizer(Style.Type type){
        return factory.apply(limits.toBuilder().styles(EnumSet.of(type)).build());
    }

    /** Search with the caller's cancellation check and progress callback. */
    public List<Setup> search(Style.Type type, BooleanSupplier cancelled, DoubleConsumer progress){
        return optimizer(type).optimize(Weapons.classOf(type), cancelled, progress);
    }

    /** The strongest allowed offensive prayer per combat class, retaining catalog order on ties. */
    public static Map<Combat, OffensivePrayer> prayers(Game data, Levels levels, Predicate<String> available){
        Map<Combat, OffensivePrayer> prayers = new EnumMap<>(Combat.class);
        for(Combat cls : Combat.values()){
            var p = best(data.getPrayers(cls), levels, available);
            if(p != null) prayers.put(cls, p);
        }
        return prayers;
    }

    /** The strongest prayer the levels and unlocks allow, or null if none applies. */
    public static OffensivePrayer best(List<OffensivePrayer> prayers, Levels levels, Predicate<String> available){
        OffensivePrayer best = null;
        double bestScore = 1;
        for(var p : prayers){
            if(p.getPrayerLevel() > levels.getPrayer() || p.getDefenceLevel() > levels.getDefence()
                || !available.test(p.getName())) continue;
            double score = (1 + p.getAccuracyPercent() / 100) * (1 + p.getDamagePercent() / 100);
            if(score > bestScore){
                bestScore = score;
                best = p;
            }
        }
        return best;
    }
}
