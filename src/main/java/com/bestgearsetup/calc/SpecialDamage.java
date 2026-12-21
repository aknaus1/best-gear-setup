package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import static com.bestgearsetup.calc.Effects.*;
import static com.bestgearsetup.calc.Mitigation.*;
import static java.lang.Math.*;

/**
 * Expected damage of one special attack, from its accuracy and min/max roll. Hit structures follow each
 * weapon's Wiki page; encounter mitigation is applied to each hitsplat.
 */
final class SpecialDamage {
    private SpecialDamage(){}

    static Dps melee(SpecialAttack s, Outfit l, Context ctx, Rule rule, double acc,
        long min, long max, long attack, long defence, int speed){
        Monster m = ctx.getMonster();
        double average = single(rule, l, ctx, acc, min, max);
        int shown = maximum(rule, l, ctx, max);
        double accuracy = acc, interval = speed;
        switch(s.getKind()){
            case MULTI:
                average *= s.getHits();
                shown *= s.getHits();
                break;
            case ABYSSAL_DAGGER:
                // The second hit always lands when the first does.
                average = acc * 2 * average(rule, l, ctx, min, max) + (1 - acc) * rule.missDamage();
                shown *= 2;
                break;
            case DRAGON_CLAWS:
            case BURNING_CLAWS: {
                boolean dragon = s.getKind() == SpecialAttack.Kind.DRAGON_CLAWS;
                var claws = claws(rule, acc, max, dragon);
                average = claws[0];
                shown = (int) claws[1];
                accuracy = 1 - pow(1 - acc, dragon ? 4 : 3);
                if(!dragon)
                    average += burningClawDot(acc) * StatusEffects.burnFactor(l, ctx, Immunities.BURN_NORMAL);
                break;
            }
            case CRIMSON_KISTEN:
                average = 0;
                for(int hits = 1; hits <= 4; hits++){
                    int ways = hits == 4 ? 1 : hits == 2 ? 6 : 4;
                    double chance = ways * pow(acc, hits) * pow(1 - acc, 4 - hits);
                    average += chance * average(rule, l, ctx,
                        max * (50 + 20 * hits) / 100, max * (90 + 20 * hits) / 100);
                }
                shown = maximum(rule, l, ctx, max * 170 / 100);
                accuracy = 1 - pow(1 - acc, 4);
                break;
            case HALBERD:
                if(m.getSize() > 1){
                    double second = Rules.accuracy(m, l, HitChance.single(attack * 3 / 4, defence));
                    average += single(rule, l, ctx, second, min, max);
                    shown *= 2;
                }
                break;
            case SARADOMIN_SWORD: {
                if(EncounterImmunities.classAllowed(m, Combat.MAGIC)){
                    // A guaranteed 1-16 magic hit follows a successful melee hit.
                    double magic = 0;
                    for(int hit = 1; hit <= 16; hit++) magic += rule.mean(hit);
                    average += acc * magic / 16;
                    shown += rule.maximum(16);
                }
                break;
            }
            case GRANITE_HAMMER:
                average = acc * HitDamage.averageTransformed(rule, min, max, h -> damage(l, ctx, h) + 5)
                    + (1 - acc) * rule.meanInaccurate(5);
                shown = rule.maximum(damage(l, ctx, max) + 5);
                break;
            case SUNSPEAR:
                average = acc * rule.mean(max(1, damage(l, ctx, max)));
                break;
            case VOIDWAKER: {
                Rule magic = rule(m, l, Combat.MAGIC);
                average = average(magic, l, ctx, min, max);
                shown = maximum(magic, l, ctx, max);
                accuracy = 1;
                break;
            }
            case BLOOD_MOON: {
                // Dual macuahuitl: the second half lands only after the first; the set shortens the attack.
                long first = max / 2, second = max - first;
                average = single(rule, l, ctx, acc, min, max(min, first))
                    + acc * single(rule, l, ctx, acc, min, max(min, second));
                shown = maximum(rule, l, ctx, first) + maximum(rule, l, ctx, second);
                interval = speed - (1 - (1 - acc) * (1 - acc));
                break;
            }
            default:
                break;
        }
        if(s.getName().equals("Arkan blade"))
            average += 10 * acc * StatusEffects.burnFactor(l, ctx, Immunities.BURN_STRONG);
        return finish(s, average, shown, accuracy, speed, interval, rule, null);
    }

    static Dps ranged(SpecialAttack s, Outfit l, Context ctx, Rule rule, double acc,
        long min, long max, long attack, int defBonus, int speed){
        Monster m = ctx.getMonster();
        double average;
        int shown;
        double accuracy = acc;
        String extra = null;
        switch(s.getKind()){
            case DARK_BOW: {
                // Each arrow deals at least the minimum even on a miss, and at most 48.
                long low = min;
                double hit = acc * HitDamage.averageTransformed(rule, min, max,
                    h -> max(low, min(48, damage(l, ctx, h)))) + (1 - acc) * rule.meanInaccurate(min);
                average = 2 * hit;
                shown = 2 * rule.maximum(max(min, min(48, max)));
                break;
            }
            case TONALZTICS: {
                // The second throw uses the Defence lowered by a successful first throw.
                Monster lowered = Specials.builder().tonalztics(1).build().apply(m);
                long defence = Rules.defenceRoll(lowered, lowered.getDefenceLevel(), defBonus);
                double afterHit = Rules.accuracy(m, l, HitChance.single(attack, defence));
                double first = single(rule, l, ctx, acc, min, max);
                average = first + acc * single(rule, l, ctx, afterHit, min, max) + (1 - acc) * first;
                shown = 2 * maximum(rule, l, ctx, max);
                break;
            }
            default: {
                double hit = single(rule, l, ctx, acc, min, max);
                int hitMax = maximum(rule, l, ctx, max);
                if(l.getWeapon().getSubcategory().equals("crossbow") && Weapons.firesAmmoSlot(l.getWeapon())){
                    var bolts = Bolts.calculate(l, ctx, rule, acc, min, max);
                    if(bolts != null){
                        hit = bolts.getAverage();
                        hitMax = bolts.getMaximum();
                        accuracy = bolts.getAccuracy();
                        extra = bolts.getDetail();
                    }
                }
                average = s.getHits() * hit;
                shown = s.getHits() * hitMax;
                break;
            }
        }
        if(s.getName().equals("Scorching bow")){
            // Scorching shackles burn demons for 5 whether or not the arrow lands.
            average += 5 * StatusEffects.burnFactor(l, ctx, Immunities.BURN_NORMAL);
        }
        return finish(s, average, shown, accuracy, speed, speed, rule, extra);
    }

    private static Dps finish(SpecialAttack s, double average, int shown, double accuracy, int speed,
        double interval, Rule rule, String extra){
        String detail = join(join(s.describe(), extra), rule.detail);
        var r = Calc.result(average, shown, accuracy, speed, detail);
        double next = interval + s.getExtraTicks();
        return next == speed ? r : r.withExpectedSpeed(next);
    }

    /**
     * What a claws special does when one of its accuracy rolls is the first to succeed: it rolls a total
     * between {@code quarters / 4} of the max hit and that plus the max hit ({@code + extra}), then splits the
     * total into hitsplats. Later rolls start lower, so a late success deals less.
     */
    /** Expected damage and maximum of a claws special, with encounter rules per splat. Returns {mean, maximum}. */
    static double[] claws(Rule rule, double acc, long max, boolean dragon){
        double total = 0;
        long best = 0;
        // Chance that every accuracy roll so far has missed.
        double miss = 1;
        for(int left = dragon ? 4 : 3; left > 0; left--){
            double chance = miss * acc;
            miss *= 1 - acc;
            long low = max * left / 4, high = low + max - (dragon ? 1 : 0);
            if(high < low) continue;
            double weight = chance / (high - low + 1);
            for(long t = low; t <= high; t++){
                double mean = 0;
                long top = 0;
                if(dragon){
                    // Slice and Dice halves each remaining roll in turn. The last splat gains 1.
                    long hit = t;
                    for(int i = left; i > 0; i--){
                        hit = i == 1 ? hit + 1 : hit / 2;
                        mean += rule.mean(hit);
                        top += rule.maximum(hit);
                    }
                } else {
                    // Burning barrage always has two equal splats, then a third:
                    // 25/25/50, 50/50/0 moving 2 to the third, or 0/0/100 moving 2 from it.
                    long pair = left == 3 ? t / 4 : left == 2 ? max(0, t / 2 - 1) : 1;
                    long last = left == 3 ? t / 2 : left == 2 ? 2 : max(0, t - 2);
                    mean = 2 * rule.mean(pair) + rule.mean(last);
                    top = 2L * rule.maximum(pair) + rule.maximum(last);
                }
                total += weight * mean;
                best = max(best, top);
            }
        }
        // Every roll missed. Dragon claws: about 2/3 of the time two 1-damage splats. Burning claws: 40% one
        // 1-damage splat, 40% two. These splats are inaccurate.
        double missSplats = dragon ? 2.0 / 3 * 2 : 0.4 + 0.4 * 2;
        total += miss * missSplats * rule.meanInaccurate(1);
        return new double[]{total, best};
    }

    /**
     * Expected burn damage of Burning barrage: each of the three splats burns for 10 with a chance of 15%, 30% or
     * 45%, by the roll that succeeded (Wiki "Burning claws"). By linearity that is 30 x the chance, less 1 damage
     * when the first two burns overlap (both burn: the chance squared), as the Wiki DPS calculator's authors observed.
     */
    static double burningClawDot(double acc){
        double total = 0, miss = 1;
        for(int roll = 1; roll <= 3; roll++){
            double chance = 0.15 * roll;
            total += miss * acc * (30 * chance - chance * chance);
            miss *= 1 - acc;
        }
        return total;
    }

    /** Staves whose specials cast a built-in spell even when the staff normally autocasts. */
    static boolean builtInSpell(Gear weapon){
        String n = lower(weapon);
        return n.startsWith("accursed sceptre") || n.startsWith("volatile nightmare staff")
            || n.startsWith("eldritch nightmare staff") || n.equals("zorya's tome");
    }

    /** Built-in spec max hits of the nightmare staves; other staves use their powered formula. */
    static int builtInMax(Gear weapon, int magic){
        String n = lower(weapon);
        int cap = n.startsWith("volatile nightmare staff") ? 58 : n.startsWith("eldritch nightmare staff") ? 44 : 0;
        return cap == 0 ? Weapons.poweredStaffMaxHit(weapon, magic) : max(1, min(cap, (99 + cap * magic) / 99));
    }
}
