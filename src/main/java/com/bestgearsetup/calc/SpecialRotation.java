package com.bestgearsetup.calc;

import lombok.*;
import static java.lang.Math.*;

/**
 * Special attacks spent during a kill. Energy regenerates 10% every 30 seconds (twice as fast with
 * lightbearer); a full bar adds the whole specs it holds at the start of the kill (its remainder is not
 * carried over). Weapon-switch timing and overkill are not modelled.
 *
 * <p>A damage special replaces one ordinary attack for the spec weapon's attack interval, and is used only
 * when it out-damages the ordinary attacks over that interval. A draining special (dragon warhammer,
 * Bandos godsword...) opens each kill instead, so its drain helps the rest of the fight: each opening spec
 * hits or misses at the target's current stats, and the kill finishes with ordinary attacks at the drained
 * stats. With regeneration only, the opening uses the energy regenerated over one kill.
 */
public final class SpecialRotation {
    /** Percent of special attack energy regenerated per second. */
    public static final double REGEN_PER_SECOND = 10.0 / 30;
    static final int FULL_ENERGY = 100;
    /** Iterations of the regenerated-opening fixed point (specs per kill depend on the kill time). */
    private static final int REGEN_ITERATIONS = 8;

    private SpecialRotation(){}

    /** Whole-kill damage rates with specs, and the specs used per kill. */
    @Value
    public static class Blend {
        Dps result;
        double specsPerKill;
    }

    /** The fight's ordinary attacks and special attack once some drains have landed. */
    public interface Fight {
        Dps ordinary(Specials drains);

        Dps spec(Specials drains);
    }

    /**
     * Blend ordinary attacks with damage specs over a kill of the target's HP, or null when the spec never helps.
     *
     * @param ordinary the setup's ordinary attacks over the whole fight
     * @param spec     one special attack, repeated at its interval
     * @param energy   energy each spec costs, in percent
     * @param regen    energy regenerated per second, in percent
     */
    public static Blend blend(Dps ordinary, Dps spec, int energy, int hp, SpecEnergy mode, double regen){
        double ordinaryDps = ordinary.getPrimaryDps(), rate = spec.getPrimaryDps();
        double interval = spec.interval();
        if(energy <= 0 || hp <= 0 || interval <= 0 || rate <= ordinaryDps) return null;
        // Share of fight time spent speccing on regenerated energy alone.
        double share = min(1, regen * interval / energy);
        double sustained = share * rate + (1 - share) * ordinaryDps;
        int opening = mode == SpecEnergy.FULL_BAR ? FULL_ENERGY / energy : 0;
        double damage = rate * interval;

        double seconds, specs;
        if(opening * damage >= hp){
            // The opening specs kill the target alone.
            seconds = hp / rate;
            specs = hp / damage;
        } else {
            double initial = opening * interval;
            seconds = initial + (hp - opening * damage) / sustained;
            specs = opening + share * (seconds - initial) / interval;
        }
        double spent = specs * interval;
        double dps = (spent * spec.getDps() + (seconds - spent) * ordinary.getDps()) / seconds;
        return new Blend(ordinary.withDamageRates(dps, hp / seconds), specs);
    }

    /**
     * Open each kill with draining specs and finish at the drained stats, or null when the target can't be
     * killed. The result keeps the undrained ordinary attack's max hit and accuracy.
     *
     * @param allMiss the worst case: every opening spec misses, costing its attack and draining nothing
     */
    public static Blend draining(Fight fight, SpecialAttack.Drain drain, int energy, int hp, SpecEnergy mode,
        double regen, boolean allMiss){
        var start = fight.ordinary(Specials.NONE);
        if(energy <= 0 || hp <= 0 || start.getPrimaryDps() <= 0) return null;
        int capacity = FULL_ENERGY / energy;
        double[] r;
        if(mode == SpecEnergy.FULL_BAR){
            r = new DrainKill(fight, drain, energy, regen, allMiss).path(capacity, Specials.NONE, hp);
        } else {
            // The regenerated energy banked over one kill opens the next; a fraction is a spec on some kills. A
            // bar holds only so many specs, so energy regenerated beyond it is spent during the kill instead.
            double interval = fight.spec(Specials.NONE).interval();
            r = new double[]{hp / start.getPrimaryDps(), 0};
            for(int i = 0; i < REGEN_ITERATIONS; i++){
                double regenerated = regen * r[0], opening = min(capacity, regenerated / energy);
                double excess = max(0, regenerated - capacity * energy);
                double excessRate = excess / max(interval, r[0] - capacity * interval);
                var kill = new DrainKill(fight, drain, energy, excessRate, allMiss);
                int whole = (int) opening;
                double fraction = opening - whole;
                r = kill.path(whole, Specials.NONE, hp);
                if(fraction > 0){
                    var more = kill.path(whole + 1, Specials.NONE, hp);
                    r[0] += fraction * (more[0] - r[0]);
                    r[1] += fraction * (more[1] - r[1]);
                }
            }
        }
        double seconds = r[0];
        if(!(seconds > 0) || Double.isInfinite(seconds)) return null;
        double primary = hp / seconds, total = primary * start.getDps() / start.getPrimaryDps();
        return new Blend(start.withDamageRates(total, primary), r[1]);
    }

    /** Expected kill time and specs used from a point in the opening. */
    @RequiredArgsConstructor
    private static final class DrainKill {
        private final Fight fight;
        private final SpecialAttack.Drain drain;
        private final int energy;
        /** Energy per second that can be spent after the opening specs. */
        private final double regen;
        private final boolean allMiss;

        /** {seconds, specs} with the given opening specs still to throw and HP left. */
        double[] path(int left, Specials drains, double hp){
            if(left <= 0) return remainder(drains, hp);
            var spec = fight.spec(drains);
            double seconds = spec.interval();
            double perSpec = spec.getPrimaryDps() * seconds, accuracy = max(0, min(1, spec.getAccuracy()));
            if(seconds <= 0 || perSpec <= 0 || accuracy <= 0) return remainder(drains, hp);
            // Each path owns its result. Add the opening attack directly to the remaining time and count.
            if(allMiss) return prepend(seconds, path(left - 1, drains, hp));
            double damage = perSpec / accuracy;
            var hit = damage >= hp ? new double[]{seconds * hp / damage, 1}
                : prepend(seconds, path(left - 1, drains.landed(drain, (int) round(damage)), hp - damage));
            if(accuracy >= 1) return hit;
            var miss = prepend(seconds, path(left - 1, drains, hp));
            hit[0] = accuracy * hit[0] + (1 - accuracy) * miss[0];
            hit[1] = accuracy * hit[1] + (1 - accuracy) * miss[1];
            return hit;
        }

        private static double[] prepend(double seconds, double[] rest){
            rest[0] += seconds;
            rest[1]++;
            return rest;
        }

        /**
         * The rest of the kill at the drained stats, speccing for damage on any energy regenerated meanwhile
         * (drains from those specs are not applied).
         */
        private double[] remainder(Specials drains, double hp){
            double ordinary = fight.ordinary(drains).getPrimaryDps();
            if(regen > 0){
                var spec = fight.spec(drains);
                double seconds = spec.interval();
                if(seconds > 0 && spec.getPrimaryDps() > ordinary){
                    double share = min(1, regen * seconds / energy);
                    double time = hp / (share * spec.getPrimaryDps() + (1 - share) * ordinary);
                    return new double[]{time, share * time / seconds};
                }
            }
            return new double[]{ordinary > 0 ? hp / ordinary : Double.POSITIVE_INFINITY, 0};
        }
    }
}
