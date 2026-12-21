package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;
import lombok.Value;
import static com.bestgearsetup.calc.Mitigation.*;
import static java.lang.Math.*;

/**
 * Damage over time from poison, venom and burns, integrated over the kill (OSRS Wiki Poison, Venom and
 * Burn pages). Poison and venom hit every 30 ticks on the target's own timer (random phase); poison
 * deals floor((severity + 4) / 5) and loses one severity per hit, and each landed hit may reset it;
 * venom starts at 6 and rises by 2 per hit to 20 and never resets. Burns deal 1 per stack every 4 ticks
 * for 10 hits, up to 5 stacks, and are mitigated as ranged damage. The kill time T solves
 * direct damage x T + expected damage over time by T = HP, so short kills gain little.
 */
public final class StatusEffects {
    private static final Names.NameList VENOM_HELMS = Names.list("venom helms");

    static final int POISON_INTERVAL = 30, BURN_INTERVAL = 4, BURN_HITS = 10, BURN_STACKS = 5;
    private static final double SECONDS_PER_TICK = 0.6;
    private static final int VENOM_AS_POISON = 26;
    private static final Names.NameList POISONABLE_MELEE = Names.list("poisonable melee weapons");
    private static final Names.NameList POISONABLE_AMMO = Names.list("poisonable ammunition");

    private StatusEffects(){}

    /** Chances per attack (already multiplied by accuracy), severities, and the burn mitigation factor. */
    @Value
    static class Sources {
        double poisonChance;
        int poisonSeverity;
        double venomChance, burnChance;
        /** Fraction of burn damage left after the target's ranged mitigation. */
        double burnFactor;
        List<String> notes;

        boolean any(){
            return poisonChance > 0 && poisonSeverity > 0 || venomChance > 0 || burnChance > 0 && burnFactor > 0;
        }
    }

    /** Whether a charged serpentine helm, or its recolour, is worn: immune to poison and venom (Wiki). */
    public static boolean serpentineHelm(Outfit l){
        String head = lower(l.get(Slot.HEAD));
        return VENOM_HELMS.matches(head) && !head.contains("uncharged");
    }

    /** Whether the weapon option poisons this weapon or its ammunition. */
    static boolean poisonable(Outfit l){
        Gear weapon = l.getWeapon();
        if(weapon == null) return false;
        String w = lower(weapon);
        if(l.getStyle().isMelee()) return POISONABLE_MELEE.matches(w);
        if(l.getStyle().getType() != Style.Type.RANGED) return false;
        if(Weapons.firesAmmoSlot(weapon)) return POISONABLE_AMMO.matches(lower(l.get(Slot.AMMO)));
        return weapon.getSubcategory().equals("thrown") && POISONABLE_AMMO.matches(w);
    }

    static Sources sources(Outfit l, Context ctx, double accuracy){
        Monster m = ctx.getMonster();
        List<String> notes = new ArrayList<>();
        Gear weapon = l.getWeapon();
        String w = lower(weapon);
        Combat cls = Weapons.classOf(l.getStyle());
        boolean serpentine = serpentineHelm(l);
        var option = ctx.getModifiers().getWeaponPoison();
        double poisonMiss = 1;
        int severity = 0;
        double venom = 0;
        boolean poisoned = option != WeaponPoison.NONE && poisonable(l);
        switch(cls){
            case MELEE:
                if(poisoned){
                    poisonMiss *= 1 - accuracy / 4;
                    severity = max(severity, option.getSeverity());
                }
                int own = w.startsWith("abyssal tentacle") ? 20 : w.equals("swamp lizard") ? 30 : 0;
                if(own > 0){
                    poisonMiss *= 1 - accuracy / 4;
                    severity = max(severity, own);
                }
                if(w.startsWith("toxic staff of the dead"))
                    venom = serpentine ? 1 : 0.25;
                else if(w.startsWith("noxious halberd"))
                    venom = serpentine ? 0.5 : 1 / 3.0;
                break;
            case RANGED:
                if(poisoned){
                    poisonMiss *= 1 - accuracy / 8;
                    severity = max(severity, option.getSeverity() - 14);
                }
                String ammo = lower(l.get(Slot.AMMO));
                if(weapon.getSubcategory().equals("crossbow") && Weapons.firesAmmoSlot(weapon)
                    && (ammo.equals("emerald bolts (e)") || ammo.equals("emerald dragon bolts (e)"))){
                    // Magical Poison: 55% of successful hits, not reduced like other ranged poison.
                    double chance = min(1, 0.55 * (ctx.getModifiers().isKandarinDiary() ? 1.1 : 1));
                    poisonMiss *= 1 - accuracy * chance;
                    severity = max(severity, w.startsWith("zaryte crossbow") ? 27 : 25);
                }
                if(w.startsWith("toxic blowpipe")) venom = serpentine ? 1 : 0.25;
                break;
            default: {
                String spell = spell(l);
                if(spell.startsWith("smoke ")){
                    int base = spell.endsWith("rush") || spell.endsWith("burst") ? 10 : 20;
                    // Every ancient sceptre raises Ancient Magicks effects by 10%.
                    poisonMiss *= 1 - accuracy / 8;
                    severity = max(severity, w.contains("ancient sceptre") ? base * 11 / 10 : base);
                }
                if(w.startsWith("trident of the swamp") || w.startsWith("toxic staff of the dead") && l.getSpell() != null)
                    venom = serpentine ? 1 : 0.25;
                break;
            }
        }
        if(serpentine && venom == 0){
            // Wiki: 1/6 with unpoisoned melee weapons, 1/2 with poisoned weapons; emerald bolts do not count.
            venom = poisoned ? 0.5 : cls == Combat.MELEE ? 1 / 6.0 : 0;
        }
        double venomChance = accuracy * venom;
        double poisonChance = severity > 0 ? 1 - poisonMiss : 0;

        var immunity = Immunities.of(m);
        if(venomChance > 0){
            if(!immunity.isVenomImmune()){
                // Venom replaces poison on the shared timer; earlier poison is ignored.
                poisonChance = 0;
                notes.add("venom");
            } else if(immunity.isVenomBecomesPoison()){
                poisonChance = 1 - (1 - poisonChance) * (1 - venomChance);
                severity = max(severity, VENOM_AS_POISON);
                venomChance = 0;
                notes.add("venom becomes poison");
            } else {
                venomChance = 0;
            }
        }
        if(poisonChance > 0){
            if(immunity.isPoisonImmune())
                poisonChance = 0;
            else if(!notes.contains("venom becomes poison"))
                notes.add("poison");
        }

        double burnChance = 0, burnFactor = 0;
        if(Weapons.isAtlatl(weapon) && cls == Combat.RANGED && Effects.named(l, Slot.HEAD, "eclipse moon helm")
            && Effects.named(l, Slot.BODY, "eclipse moon chestplate")
            && Effects.named(l, Slot.LEGS, "eclipse moon tassets")){
            // Eclipse set: 20% of successful atlatl attacks inflict a strong burn.
            burnFactor = burnFactor(l, ctx, Immunities.BURN_STRONG);
            if(burnFactor > 0){
                burnChance = 0.2 * accuracy;
                notes.add("burn");
            }
        }
        return new Sources(poisonChance, severity, venomChance, burnChance, burnFactor, notes);
    }

    /**
     * Fraction of burn damage a target takes: zero when it ignores the burn's severity or ranged damage,
     * otherwise its ranged mitigation applied to a 10-damage burn.
     */
    static double burnFactor(Outfit l, Context ctx, int severity){
        Monster m = ctx.getMonster();
        if(Rules.burnImmune(m) || Immunities.of(m).getBurnImmunity() >= severity
            || !EncounterImmunities.classAllowed(m, Combat.RANGED)) return 0;
        return rule(m, l, Combat.RANGED).mean(BURN_HITS) / BURN_HITS;
    }

    /** Add expected damage over time to a sustained-attack result. */
    static Dps apply(Outfit l, Context ctx, Dps r){
        Monster m = ctx.getMonster();
        if(ctx.getModifiers().isSpecialAttack() || r.getPrimaryDps() <= 0 || Rules.oneHit(m)) return r;
        Sources s = sources(l, ctx, r.getAccuracy());
        if(!s.any()) return r;
        double speed = max(1, r.getExpectedSpeedTicks()), direct = r.getPrimaryDps() * SECONDS_PER_TICK;
        Fight fight = new Fight(s, speed);
        boolean infinite = gemstoneCrab(m);
        int hp = ctx.getModifiers().targetHp(m);
        double extra;
        String when;
        if(infinite || hp <= 0){
            extra = fight.steadyPerTick();
            when = "sustained";
        } else {
            double ticks = fight.killTime(direct, hp);
            extra = hp / ticks - direct;
            when = String.format(Locale.ROOT, "over a %.0fs kill", ticks * SECONDS_PER_TICK);
        }
        if(extra <= 1e-9) return r;
        double extraDps = extra / SECONDS_PER_TICK;
        String note = String.format(Locale.ROOT, "%s +%.2f DPS %s", String.join(" + ", s.getNotes()), extraDps, when);
        return r.withExtraDps(extraDps).withDetail(join(r.getMaxHitDetail(), note));
    }

    /** Expected cumulative damage over time for one fight. */
    static final class Fight {
        private final Sources s;
        private final double speed, refresh, burnCap;
        private final List<Double> poisonCumulative = new ArrayList<>();
        private double refreshPrefix, noRefresh = 1;

        Fight(Sources s, double speed){
            this.s = s;
            this.speed = speed;
            // Chance that at least one attack between two poison hits lands a fresh application.
            this.refresh = 1 - pow(1 - s.getPoisonChance(), POISON_INTERVAL / speed);
            burnCap = burnCap();
            poisonCumulative.add(0.0);
        }

        /**
         * Ticks to kill with direct damage per tick plus damage over time. The search starts from a power of two, so
         * every kill halves the same intervals and more damage never takes longer, as the gear search assumes.
         */
        double killTime(double direct, int hp){
            double low = 0, high = pow(2, ceil(log(hp / direct) / log(2)));
            // At whole-tick attack speeds every elapsed time in phaseAverage advances on the same
            // tick boundary. Direct damage still changes between ticks, as can effects at fractional speeds.
            boolean whole = speed == floor(speed);
            double last = -1, extra = 0;
            for(int i = 0; i < 100 && high - low > 1e-3; i++){
                double mid = (low + high) / 2;
                if(!whole || floor(mid) != last){
                    last = floor(mid);
                    extra = damage(mid);
                }
                if(direct * mid + extra >= hp) high = mid;
                else low = mid;
            }
            return high;
        }

        /** Expected damage-over-time damage dealt by tick t (attacks at 0, speed, 2 speed, ...). */
        double damage(double t){
            double total = 0, venomWeight = s.getVenomChance();
            double poisonWeight = s.getPoisonSeverity() > 0 ? s.getPoisonChance() : 0;
            double burn = s.getBurnChance() * s.getBurnFactor() * burnCap;
            for(int i = 0; venomWeight > 1e-9 || poisonWeight > 1e-9 || burn > 0; i++){
                double elapsed = t - i * speed;
                if(elapsed < 0) break;
                if(venomWeight > 1e-9){
                    total += venomWeight * phaseAverage(elapsed, POISON_INTERVAL, Fight::venomCumulative);
                    venomWeight *= 1 - s.getVenomChance();
                }
                if(poisonWeight > 1e-9){
                    total += poisonWeight * phaseAverage(elapsed, POISON_INTERVAL, this::poisonCumulative);
                    poisonWeight *= 1 - s.getPoisonChance();
                }
                if(burn > 0)
                    total += burn * phaseAverage(elapsed, BURN_INTERVAL, n -> min(BURN_HITS, n));
            }
            return total;
        }

        /** Long-run damage per tick, for targets whose HP never falls. */
        double steadyPerTick(){
            double venom = s.getVenomChance() > 0 ? 20.0 / POISON_INTERVAL : 0;
            double poison = 0;
            if(s.getPoisonChance() > 0){
                // Each poison hit's expected damage once refreshes have reached their stationary pattern.
                double hit = 0;
                for(int k = 0; k <= s.getPoisonSeverity(); k++)
                    hit += refresh * pow(1 - refresh, k) * poisonHit(s.getPoisonSeverity() - k);
                poison = hit / POISON_INTERVAL;
            }
            return venom + poison + s.getBurnChance() / speed * BURN_HITS * s.getBurnFactor() * burnCap;
        }

        /** Share of burn damage left after the five-stack limit discards new burns. */
        private double burnCap(){
            double mean = s.getBurnChance() / speed * BURN_INTERVAL * BURN_HITS;
            if(mean <= 0) return 1;
            double p = exp(-mean), capped = 0, below = 0;
            for(int n = 0; n < BURN_STACKS; n++){
                capped += n * p;
                below += p;
                p *= mean / (n + 1);
            }
            capped += BURN_STACKS * (1 - below);
            return capped / mean;
        }

        /**
         * Average over the target's timer phase of a per-hit cumulative series: hits come at phase,
         * phase + interval, ... with the phase uniform over one interval.
         */
        private static double phaseAverage(double elapsed, int interval, java.util.function.IntToDoubleFunction cumulative){
            int e = (int) elapsed, whole = e / interval, rest = e % interval;
            return (rest * cumulative.applyAsDouble(whole + 1) + (interval - rest) * cumulative.applyAsDouble(whole))
                / interval;
        }

        /** Venom dealt by its first n hits: 6, 8, ... capped at 20. */
        static double venomCumulative(int n){
            int ramp = min(n, 8);
            double total = ramp * 6 + ramp * (ramp - 1);
            return total + max(0, n - 8) * 20.0;
        }

        /**
         * Poison dealt by its first n hits after the first application. Before hit j a fresh application
         * landed with chance r in each interval, resetting the severity.
         */
        double poisonCumulative(int n){
            int s0 = s.getPoisonSeverity();
            while(poisonCumulative.size() <= n){
                int j = poisonCumulative.size();
                // Hit j: severity s0 - m when the last reset was m intervals ago.
                double expected = refreshPrefix + noRefresh * poisonHit(s0 - (j - 1));
                poisonCumulative.add(poisonCumulative.get(j - 1) + expected);
                refreshPrefix += refresh * noRefresh * poisonHit(s0 - (j - 1));
                noRefresh *= 1 - refresh;
            }
            return poisonCumulative.get(n);
        }

        static int poisonHit(int severity){ return severity > 0 ? (severity + 4) / 5 : 0; }
    }
}
