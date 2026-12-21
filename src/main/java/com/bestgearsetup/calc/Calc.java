package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;
import java.util.function.LongUnaryOperator;
import static com.bestgearsetup.data.Slot.*;
import static java.lang.Math.*;
import static com.bestgearsetup.calc.Effects.*;
import static com.bestgearsetup.calc.Rules.*;
import static com.bestgearsetup.calc.Weapons.*;
import static com.bestgearsetup.calc.Mitigation.*;
import static com.bestgearsetup.data.Combat.*;

/**
 * Expected-DPS calculator following the OSRS Wiki combat formulas. Covers the common gear
 * effects (void, slayer helmet, salve, obsidian, inquisitor, crystal, dragon hunter, arclight,
 * keris, twisted bow, scythe, fang, Tumeken's shadow) and supported encounter hit caps and
 * immunities. Thralls are added separately. "Only special attacks" scores each weapon's special attack
 * instead (see {@link SpecialAttack}); specs mixed into a kill are blended by {@link SpecialRotation}.
 * Overkill is not modelled.
 */
public final class Calc {
    private static final double SECONDS_PER_TICK = 0.6;
    /** Slot.values() copies the array on every call, and bonuses are summed for every setup scored. */
    private static final Slot[] SLOTS = Slot.values();

    private Calc(){}

    /** Gauss-Legendre nodes and weights on [0, 1]; exact for cubic 1/DPS between breakpoints. */
    private static final double[] NODES = {0.5 - sqrt(0.15), 0.5, 0.5 + sqrt(0.15)};
    private static final double[] WEIGHTS = {5 / 18.0, 8 / 18.0, 5 / 18.0};

    /**
     * Expected DPS for the fight. When the attack depends on the target's remaining HP (ruby bolts,
     * the Sun keris in ToA, Vardorvis's Defence), kill time is integrated from the selected HP down to
     * zero, and DPS is that HP divided by the time. Accuracy and max hit describe the starting state.
     */
    public static Dps calculate(Outfit loadout, Context ctx){
        var start = snapshot(loadout, ctx);
        if(ctx.getModifiers().isSpecialAttack()){
            // Score one activation at the selected HP, including any follow-up attacks.
            return start;
        }
        int startHp = ctx.getModifiers().targetHp(ctx.getMonster());
        var breaks = hpBreakpoints(loadout, ctx);
        if(breaks == null || start.getPrimaryDps() <= 0 || startHp <= 1)
            return StatusEffects.apply(loadout, ctx, start);
        double seconds = 0;
        int upper = startHp;
        for(int b = 0; b <= breaks.length; b++){
            int lower = b < breaks.length ? max(0, min(upper, breaks[b])) : 0;
            if(upper <= lower) continue;
            for(int i = 0; i < NODES.length; i++){
                // Remaining HP is at least 1 while the target is alive.
                int hp = max(1, (int) ceil(lower + (upper - lower) * NODES[i]));
                Dps at = hp == startHp ? start : snapshot(loadout, ctx.atTargetHp(hp));
                if(at.getPrimaryDps() <= 0) return StatusEffects.apply(loadout, ctx, start);
                seconds += WEIGHTS[i] * (upper - lower) / at.getPrimaryDps();
            }
            upper = lower;
        }
        return StatusEffects.apply(loadout, ctx, start.withWholeFight(startHp / seconds / start.getPrimaryDps(), startHp));
    }

    /**
     * HP values below which the attack changes, ordered downwards, or null when it does not depend on
     * the target's HP. An empty array still integrates smoothly varying stats.
     */
    static int[] hpBreakpoints(Outfit l, Context ctx){
        Monster m = ctx.getMonster();
        if(oneHit(m) || gemstoneCrab(m)) return null;
        String weapon = lower(l.getWeapon()), ammo = lower(l.get(AMMO));
        boolean ruby = classOf(l.getStyle()) == RANGED
            && l.getWeapon() != null && l.getWeapon().getSubcategory().equals("crossbow")
            && firesAmmoSlot(l.getWeapon()) && ammo.startsWith("ruby ");
        boolean sun = weapon.equals("keris partisan of the sun") && l.getStyle().isMelee() && toa(m);
        boolean vardorvis = ctx.getHealthStates() != null && named(m, "vardorvis");
        if(!ruby && !sun && !vardorvis) return null;
        if(ruby && sun) return new int[]{500, m.getHitpoints() / 4};
        // Ruby damage stops at its cap from 500 HP; the Sun keris gains accuracy below a quarter of max HP.
        return ruby ? new int[]{500} : sun ? new int[]{m.getHitpoints() / 4} : new int[0];
    }

    static Dps snapshot(Outfit loadout, Context ctx){
        Monster m = ctx.getMonster();
        Gear weapon = loadout.getWeapon();
        Style style = loadout.getStyle();
        if(weapon == null || style == null || !EncounterImmunities.attackAllowed(m, loadout)
            || !AttackReach.canReach(m, weapon, style, ctx.getTargetDistance())) return Dps.ZERO;
        Bonuses b = Bonuses.of(loadout);
        // Special-attack mode scores only the spec, so weapons without a damaging spec deal nothing.
        SpecialAttack spec = ctx.getModifiers().isSpecialAttack() ? SpecialAttack.of(loadout, ctx) : null;
        if(ctx.getModifiers().isSpecialAttack() && spec == null) return Dps.ZERO;
        Dps r;
        switch(classOf(style)){
            case RANGED:
                r = ranged(loadout, weapon, style, b, ctx, spec);
                break;
            case MAGIC:
                r = magic(loadout, weapon, style, b, ctx, spec);
                break;
            default:
                r = melee(loadout, weapon, style, b, ctx, spec);
                break;
        }
        if(oneHit(m) && r.getMaxHit() > 0){
            int hp = ctx.getModifiers().targetHp(m);
            int speed = ratWeapon(weapon) ? 1 : r.getAttackSpeedTicks();
            r = result(hp, hp, 1, speed, "Target dies in one successful attack");
        } else if(named(m, "respiratory system") && demonbane(loadout)){
            int hp = m.getHitpoints();
            r = result(hp * r.getAccuracy(), hp, r.getAccuracy(), r.getAttackSpeedTicks(), "Demonbane one-hit kill");
        } else if(titanElemental(m) && classOf(style) == MAGIC){
            // Royal Titans elementals: accuracy from the Magic attack bonus alone; successful hits are maximum.
            double accuracy = min(1.0, max(0, b.magic) / 100.0 + 0.3);
            if(hasVoid(loadout, "void mage helm")) accuracy = min(1.0, accuracy * 1.45);
            r = result(r.getMaxHit() * accuracy, r.getMaxHit(), accuracy, r.getAttackSpeedTicks(),
                "Bonus-based accuracy; guaranteed maximum damage");
        } else if(alwaysMax(m, classOf(style)) || flareMax(m, loadout) || araxyteMax(m, loadout)){
            r = result(r.getMaxHit(), r.getMaxHit(), 1, r.getAttackSpeedTicks(), "Guaranteed maximum damage");
        }
        if(spec != null && spec.getKind() == SpecialAttack.Kind.ZORYA && !oneHit(m)){
            // Finish each burst before spending more energy. Each follow-up rolls independently
            // with the opener's bonuses and mitigation. A miss on the opener costs only its own interval.
            double shots = 3 * r.getAccuracy();
            int cap = r.getMaxHit();
            r = result(r.getAverageHit() * (1 + shots), 4 * cap, r.getAccuracy(), r.getAttackSpeedTicks(),
                join("up to 4 x " + cap, r.getMaxHitDetail())).withExpectedSpeed(r.getAttackSpeedTicks() + 2 * shots);
        }
        if(tormentedBonus(m, loadout)) r = r.withExpectedSpeed(max(1, r.getExpectedSpeedTicks() - 1));
        if(r.getDps() > 0 && SupportSpell.thrall(loadout, ctx))
            r = r.withExtraDps(ctx.getThrall().getDps());
        return r;
    }

    // ---------------------------------------------------------------- melee

    private static Dps melee(Outfit l, Gear weapon, Style style, Bonuses b, Context ctx, SpecialAttack spec){
        Monster m = ctx.getMonster();
        String stance = style.getStance();
        int attStance = stance.equals("accurate") ? 3 : stance.equals("controlled") ? 1 : 0;
        int strStance = stance.equals("aggressive") ? 3 : stance.equals("controlled") ? 1 : 0;

        int effAtt = effective(ctx, MELEE, ctx.getAttack(), false, attStance + 8);
        int effStr = effective(ctx, MELEE, ctx.getStrength(), true, strStance + 8);
        String wName = lower(weapon);
        int stacks = max(0, min(5, ctx.getModifiers().getSoulreaperStacks()));
        if(wName.startsWith("soulreaper axe") && spec == null)
            effStr += ctx.getStrength() * stacks * 6 / 100;
        if(hasVoid(l, "void melee helm")){
            effAtt = effAtt * 11 / 10;
            effStr = effStr * 11 / 10;
        }

        int attBonus, defBonus;
        switch(style.getType()){
            case STAB:
                attBonus = b.stab;
                defBonus = m.getDefStab();
                break;
            case SLASH:
                attBonus = b.slash;
                defBonus = m.getDefSlash();
                break;
            default:
                attBonus = b.crush;
                defBonus = m.getDefCrush();
                break;
        }
        int defLevel = m.getDefenceLevel();
        if(spec != null && spec.getDefence() != null){
            // Many specs roll against a fixed defence style regardless of the selected stance.
            defBonus = specDefenceBonus(m, spec.getDefence());
            if(spec.getDefence().equals("magic") && !defenceBasedMagic(m)) defLevel = m.getMagicLevel();
        }

        long attRoll = (long) effAtt * (attBonus + 64), maxHit = baseHit(effStr, b.meleeStr), baseMax = maxHit;
        if(named(l, AMMO, "crystal blessing")) maxHit = maxHit * (40 + crystalPieces(l)) / 40;

        int tier = targetBonus(l, m, ctx, false, false);
        attRoll = applyBonus(attRoll, tier, ctx, 7, 6);
        maxHit = applyBonus(maxHit, tier, ctx, 7, 6);

        if(tzhaar(wName) && named(l, HEAD, "obsidian helmet") && named(l, BODY, "obsidian platebody")
            && named(l, LEGS, "obsidian platelegs")){
            attRoll = attRoll * 11 / 10;
            maxHit += baseMax / 10;
        }
        if(wName.startsWith("dragon hunter lance") && m.hasAttribute("dragon")){
            attRoll = attRoll * 6 / 5;
            maxHit = maxHit * 6 / 5;
        }
        if(m.hasAttribute("demon")){
            int bonus = wName.startsWith("arclight") || wName.startsWith("emberlight") ? 70
                : wName.startsWith("silverlight") || wName.startsWith("darklight") ? 60
                : wName.startsWith("burning claws") || wName.startsWith("bone claws") ? 5 : 0;
            bonus = demonBonus(m, bonus);
            attRoll = attRoll * (100 + bonus) / 100;
            maxHit = maxHit * (100 + bonus) / 100;
        }
        if(wName.startsWith("keris") && m.hasAttribute("kalphite")){
            if(wName.contains("breaching")) attRoll = attRoll * 133 / 100;
            maxHit = maxHit * (wName.contains("amascut") ? 115 : 133) / 100;
        }
        if(wName.equals("keris partisan of the sun") && toa(m)
            && ctx.getModifiers().targetHp(m) < m.getHitpoints() / 4)
            attRoll = attRoll * 5 / 4;
        if(vampyre(ctx)){
            if(wName.startsWith("blisterwood flail") || wName.startsWith("blisterwood sickle"))
                attRoll = attRoll * 105 / 100;
            else if(wName.startsWith("hallowed flail") || wName.equals("sunspear"))
                attRoll = attRoll * 125 / 100;
            if(named(l, RING, "efaritay's aid") && EncounterImmunities.silver(l))
                attRoll = attRoll * 23 / 20;
        }
        if(wName.startsWith("dragon hunter wand") && m.hasAttribute("dragon")){
            attRoll = attRoll * 7 / 4;
            maxHit = maxHit * 7 / 5;
        }
        if(wildernessWeapon(l, ctx)){
            attRoll = attRoll * 3 / 2;
            maxHit = maxHit * 3 / 2;
        }
        if(wName.equals("leaf-bladed battleaxe") && leafy(m)) maxHit = maxHit * 47 / 40;
        if(m.hasAttribute("golem") && wName.equals("barronite mace")) maxHit = maxHit * 23 / 20;
        if(m.hasAttribute("golem") && wName.equals("granite hammer")){
            attRoll = attRoll * 13 / 10;
            maxHit = maxHit * 13 / 10;
        }
        if(wName.equals("colossal blade")) maxHit += min(10, max(1, m.getSize()) * 2);
        if(ratWeapon(weapon) && m.hasAttribute("rat")) maxHit += 10;
        if(style.getType() == Style.Type.CRUSH){
            int pieces = pieces(l, "inquisitor's great helm", 1, "inquisitor's hauberk", 2, "inquisitor's plateskirt", 2);
            attRoll = attRoll * (1000 + pieces * 5) / 1000;
            maxHit = maxHit * (1000 + pieces * 5) / 1000;
        }
        long specMin = 0;
        if(spec != null){
            attRoll = spec.scaleAccuracy(attRoll);
            specMin = spec.minimum(maxHit);
            maxHit = spec.scaleMax(maxHit);
            switch(spec.getKind()){
                case VOIDWAKER:
                    specMin = maxHit / 2;
                    maxHit += specMin;
                    break;
                case BLOOD_MOON:
                    specMin = maxHit / 4;
                    maxHit += specMin;
                    break;
                case SOULREAPER:
                    specMin = maxHit * 6 * stacks / 100;
                    maxHit = maxHit * (100 + 6 * stacks) / 100;
                    break;
                case FANG:
                    specMin = maxHit * 3 / 20;
                    break;
                default:
                    break;
            }
        }

        if(maxHit <= 0) return Dps.ZERO;
        long defRoll = defenceRoll(m, defLevel, defBonus);
        boolean fang = wName.startsWith("osmumten's fang");
        double accuracy = HitChance.single(attRoll, defRoll);
        if(fang && style.getType() == Style.Type.STAB)
            accuracy = toa(m) ? 1 - (1 - accuracy) * (1 - accuracy) : HitChance.twoAttackRolls(attRoll, defRoll);
        accuracy = accuracy(m, l, accuracy);
        int speed = attackSpeed(weapon, style);
        Rule rule = rule(m, l);
        long minimum = named(m, "respiratory system") ? maxHit / 2 : 0;
        if(spec != null)
            return SpecialDamage.melee(spec, l, ctx, rule, spec.isGuaranteed() ? 1 : accuracy, minimum + specMin, maxHit,
                attRoll, defRoll, speed);

        double avgDamage;
        int displayMax = (int) maxHit;
        String detail = null;
        boolean scythe = wName.contains("scythe of vitur");
        if(scythe){
            // Up to three hits at 100%, 50% and 25% damage depending on target size.
            int hits = m.getSize() >= 3 ? 3 : m.getSize() == 2 ? 2 : 1;
            avgDamage = 0;
            displayMax = 0;
            var sb = new StringBuilder();
            for(int i = 0; i < hits; i++){
                avgDamage += single(rule, l, ctx, accuracy, i == 0 ? minimum : 0, maxHit >> i);
                int hitMax = maximum(rule, l, ctx, maxHit >> i);
                displayMax += hitMax;
                sb.append(i == 0 ? "" : " + ").append(hitMax);
            }
            detail = hits > 1 ? sb.toString() : null;
        } else if(obligatorRolls(weapon, style, m) > 1){
            int rolls = obligatorRolls(weapon, style, m), bonus = obligatorSizeBonus(m);
            boolean effect = rolledEffect(l, ctx);
            LongUnaryOperator hit = h -> effect ? damage(l, ctx, h * (100 + bonus) / 100) : h * (100 + bonus) / 100;
            avgDamage = accuracy * HitDamage.bestOf(rule, maxHit, rolls, hit) + (1 - accuracy) * rule.missDamage();
            displayMax = maximum(rule, l, ctx, maxHit * (100 + bonus) / 100);
            detail = "Best of " + rolls + " damage rolls" + (bonus > 0 ? ", +" + bonus + "% on a big target" : "");
        } else {
            avgDamage = single(rule, l, ctx, accuracy, minimum, maxHit);
            displayMax = maximum(rule, l, ctx, maxHit);
            if(fang){
                // Rolls between 15% and 85% of the max hit: same mean, lower max.
                displayMax = (int) (maxHit - maxHit * 15 / 100);
                detail = (maxHit * 15 / 100) + "-" + displayMax;
                long fangMin = maxHit * 15 / 100 + (minimum > 0 ? displayMax / 2 : 0);
                avgDamage = accuracy * average(rule, l, ctx, fangMin, displayMax);
                displayMax = maximum(rule, l, ctx, displayMax);
            }
        }
        if(twoHit(weapon) || wName.equals("dual macuahuitl")){
            long first = maxHit / 2, second = maxHit - first;
            double secondAccuracy = wName.equals("dual macuahuitl") ? accuracy * accuracy : accuracy;
            avgDamage = single(rule, l, ctx, accuracy, 0, first) + secondAccuracy * average(rule, l, ctx, 0, second)
                + (1 - secondAccuracy) * rule.missDamage();
            displayMax = maximum(rule, l, ctx, first) + maximum(rule, l, ctx, second);
            detail = maximum(rule, l, ctx, first) + " + " + maximum(rule, l, ctx, second);
        }
        if(wName.startsWith("keris") && m.hasAttribute("kalphite")){
            avgDamage = (50 * avgDamage + accuracy * HitDamage.average(rule, 0, maxHit,
                h -> damage(l, ctx, h * 3))) / 51;
            displayMax = maximum(rule, l, ctx, maxHit * 3);
            detail = "1/51 triple-damage roll";
        }
        if(wName.equals("gadderhammer") && m.hasAttribute("shade")){
            avgDamage = accuracy * (0.95 * HitDamage.average(rule, 0, maxHit,
                h -> damage(l, ctx, h * 5 / 4)) + 0.05 * HitDamage.average(rule, 0, maxHit,
                h -> damage(l, ctx, h * 2)));
            displayMax = maximum(rule, l, ctx, maxHit * 2);
        }
        if(verac(l)){
            avgDamage = 0.75 * avgDamage + 0.25 * average(rule, l, ctx, 1, maxHit + 1);
            displayMax = maximum(rule, l, ctx, maxHit + 1);
            accuracy = 0.75 * accuracy + 0.25;
            detail = "25% defence-bypassing roll";
        }
        detail = join(detail, rule.detail);
        var r = result(avgDamage, displayMax, accuracy, speed, detail);
        if(bloodMoon(l)){
            // Bloodrager rolls 0..99 and triggers at <=32: exactly 33%, not one third.
            // The second hit requires the first to land; either proc saves only one tick.
            double procChance = 0.33 * accuracy + 0.33 * 0.67 * accuracy * accuracy;
            r = r.withExpectedSpeed(speed - procChance);
        }
        if(ctx.getAoeTargets() > 1 && r.getDps() > 0){
            if(wName.equals("hallowfell")){
                // Two distinct secondary enemies, each at half max; no repeated hits on large enemies.
                int targets = min(3, ctx.getAoeTargets());
                double cleave = accuracy * average(rule, l, ctx, 0, maxHit / 2);
                r = r.withAreaDamage(cleave * (targets - 1), 0, targets);
            } else if(scythe){
                int primaryHits = max(1, min(3, m.getSize()));
                int extraTargets = min(ctx.getAoeTargets() - 1, 3 - primaryHits);
                double extra = 0;
                for(int i = primaryHits; i < primaryHits + extraTargets; i++)
                    extra += accuracy * average(rule, l, ctx, 0, maxHit >> i);
                if(extraTargets > 0) r = r.withAreaDamage(extra, 0, 1 + extraTargets);
            }
        }
        return r;
    }

    // ---------------------------------------------------------------- ranged

    private static Dps ranged(Outfit l, Gear weapon, Style style, Bonuses b, Context ctx, SpecialAttack spec){
        Monster m = ctx.getMonster();
        String stance = style.getStance();
        int stanceBonus = stance.equals("accurate") ? 3 : 0;

        // The eclipse atlatl and Hunter's spear hit with the (visible, potion-boosted) Strength level and melee strength bonus;
        // ranged prayers and the void ranger helm still boost it. Accuracy is ordinary ranged accuracy.
        boolean atlatl = scalesWithStrength(weapon);
        int effAcc = effective(ctx, RANGED, ctx.getRanged(), false, stanceBonus + 8);
        int effStr = effective(ctx, RANGED, atlatl ? ctx.getStrength() : ctx.getRanged(), true, stanceBonus + 8);
        if(hasVoid(l, "void ranger helm")){
            effAcc = effAcc * 11 / 10;
            effStr = isEliteVoid(l) ? effStr * 1125 / 1000 : effStr * 11 / 10;
        }

        long attRoll = (long) effAcc * (b.ranged + 64);
        long maxHit = baseHit(effStr, atlatl ? b.meleeStr : b.rangedStr);
        String wName = lower(weapon);
        boolean crystal = wName.startsWith("bow of faerdhinen") || wName.startsWith("crystal bow")
            && !wName.contains("basic") && !wName.contains("attuned") && !wName.contains("perfected");
        if(crystal){
            int pieces = crystalPieces(l);
            attRoll = attRoll * (100 + pieces * 5) / 100;
            maxHit = maxHit * (1000 + pieces * 25) / 1000;
        }
        attRoll = applyBonus(attRoll, targetBonus(l, m, ctx, true, true), ctx, 23, 20);
        // Unimbued salves and helmets still raise the atlatl's Strength-based damage; the imbued helmet's 15% is
        // additive with the other ranged damage bonuses, after the twisted bow's scaling.
        int tier = targetBonus(l, m, ctx, !atlatl, !atlatl);
        boolean taskDamage = tier == BONUS_TASK && !atlatl;
        if(!taskDamage) maxHit = applyBonus(maxHit, tier, ctx, 7, 6);
        if(wName.startsWith("twisted bow")){
            if(taskDamage){
                maxHit = maxHit * 23 / 20;
                taskDamage = false;
            }
            int magic = min(m.hasAttribute("xerician") ? 350 : 250,
                max(m.getMagicLevel(), m.getMagicAttackBonus()));
            int t = 3 * magic / 10;
            int accPct = max(0, min(140, 140 + (3 * magic - 10) / 100 - (t - 100) * (t - 100) / 100));
            int dmgPct = max(0, min(250, 250 + (3 * magic - 14) / 100 - (t - 140) * (t - 140) / 100));
            attRoll = attRoll * accPct / 100;
            if(wardenP2(m)) attRoll = attRoll * accPct / 100;
            maxHit = maxHit * dmgPct / 100;
        }
        int extraDamage = taskDamage ? 15 : 0;
        if(wName.startsWith("dragon hunter crossbow") && m.hasAttribute("dragon")){
            attRoll = attRoll * 13 / 10;
            extraDamage += 25;
        }
        if(wName.startsWith("scorching bow") && m.hasAttribute("demon")){
            int bonus = demonBonus(m, 30);
            attRoll = attRoll * (100 + bonus) / 100;
            extraDamage += bonus;
        }
        if(wildernessWeapon(l, ctx)){
            attRoll = attRoll * 3 / 2;
            extraDamage += 50;
        }
        maxHit = maxHit * (100 + extraDamage) / 100;
        if(wName.equals("ogre bow") || wName.equals("comp ogre bow")) maxHit = arrowFormula(l, ctx);
        if(wName.equals("holy water")){
            maxHit = baseHit(ctx.getRanged() + 10L, weapon.getRangedStr());
            maxHit = maxHit * (100 + demonBonus(m, 60)) / 100;
            if(named(m, "nezikchened")) maxHit += 5;
        }
        if(ratWeapon(weapon) && m.hasAttribute("rat")) maxHit += 10;
        if(wName.startsWith("tonalztics of ralos")) maxHit = maxHit * 3 / 4;
        long specMin = 0;
        if(spec != null){
            switch(spec.getKind()){
                case ARROW_FORMULA:
                    // The bows' specials ignore every other damage bonus.
                    maxHit = arrowFormula(l, ctx);
                    break;
                case WEBWEAVER:
                    maxHit -= maxHit * 6 / 10;
                    break;
                case DARK_BOW: {
                    boolean dragonArrows = lower(l.get(AMMO)).startsWith("dragon arrow");
                    specMin = dragonArrows ? 8 : 5;
                    maxHit = maxHit * (dragonArrows ? 15 : 13) / 10;
                    break;
                }
                default:
                    specMin = spec.minimum(maxHit);
                    maxHit = spec.scaleMax(maxHit);
                    break;
            }
        }

        String sub = weapon.getSubcategory();
        int defBonus = sub.equals("salamander") ? (m.getDefLightOrStandard() + m.getDefRanged() + m.getDefHeavyOrStandard()) / 3
            : sub.equals("crossbow") || sub.equals("chinchompa") ? m.getDefHeavyOrStandard()
            : sub.equals("thrown") ? m.getDefLightOrStandard() : m.getDefRanged();
        if(sub.equals("chinchompa")){
            int distance = AttackReach.distance(m, ctx.getTargetDistance());
            int band = distance <= 3 ? 0 : distance <= 6 ? 1 : 2;
            int preferred = stance.equals("accurate") ? 0 : stance.equals("rapid") ? 1 : 2;
            int percent = preferred == band ? 100 : preferred == 1 || band == 1 ? 75 : 50;
            attRoll = attRoll * percent / 100;
        }
        if(spec != null) attRoll = spec.scaleAccuracy(attRoll);
        if(maxHit <= 0) return Dps.ZERO;
        if(phase(m, Phase.ROYAL_TITANS_OUT_OF_MELEE)){
            // Ranged attacks are six times as accurate while the titan is out of melee range.
            attRoll *= 6;
        }
        long defRoll = defenceRoll(m, m.getDefenceLevel(), defBonus);
        double accuracy = HitChance.single(attRoll, defRoll);
        accuracy = accuracy(m, l, accuracy);
        int speed = attackSpeed(weapon, style);
        var bounds = bounds(m, attRoll, defRoll, maxHit);
        long minimum = bounds[0];
        maxHit = bounds[1];
        Rule rule = rule(m, l);
        if(spec != null)
            return SpecialDamage.ranged(spec, l, ctx, rule, spec.isGuaranteed() ? 1 : accuracy,
                max(minimum, specMin), maxHit, attRoll, defBonus, speed);
        double avgDamage = accuracy * average(rule, l, ctx, minimum, maxHit);
        long rawMax = maxHit;
        maxHit = maximum(rule, l, ctx, maxHit);
        String detail = rule.detail;
        if(wName.startsWith("dark bow") || wName.startsWith("tonalztics of ralos") && !wName.contains("uncharged")){
            avgDamage *= 2;
            detail = join(maxHit + " + " + maxHit, detail);
            maxHit *= 2;
        }
        if(karil(l)){
            avgDamage += accuracy * 0.25 * HitDamage.average(rule, 0, rawMax, h -> h / 2);
            maxHit += rule.maximum(rawMax / 2);
            detail = "25% second hitsplat at half the first damage";
        }
        if(sub.equals("crossbow") && firesAmmoSlot(weapon)){
            var bolts = Bolts.calculate(l, ctx, rule, accuracy, minimum, rawMax);
            if(bolts != null){
                avgDamage = bolts.getAverage();
                maxHit = bolts.getMaximum();
                accuracy = bolts.getAccuracy();
                detail = join(bolts.getDetail(), detail);
            }
        }
        var r = result(avgDamage, (int) maxHit, accuracy, speed, detail);
        if(ctx.getAoeTargets() > 1 && r.getDps() > 0){
            if(sub.equals("chinchompa")){
                int targets = min(wName.startsWith("black chinchompa") ? 12 : 11, ctx.getAoeTargets());
                r = r.withAreaDamage(avgDamage * (targets - 1), 0, targets);
            } else if(wName.startsWith("venator bow") && !wName.contains("uncharged")){
                double bounce = accuracy * average(rule, l, ctx, 0, rawMax * 2 / 3);
                int targets = min(3, ctx.getAoeTargets());
                r = r.withAreaDamage(2 * bounce, targets == 2 ? bounce : 0, targets,
                    targets == 2 ? rule.maximum(rawMax * 2 / 3) : 0);
            }
        }
        return r;
    }

    // ---------------------------------------------------------------- magic

    private static Dps magic(Outfit l, Gear weapon, Style style, Bonuses b, Context ctx, SpecialAttack spec){
        Monster m = ctx.getMonster();
        if(spec != null && style.isAutocast() && SpecialDamage.builtInSpell(weapon)){
            // These staves' specials cast their own built-in spell, as a powered staff on its accurate stance.
            l = l.copy();
            l.setSpell(null);
            l.setStyle(Style.parse("accurate,magic,accurate"));
            style = l.getStyle();
        }
        int baseMax, speed = weapon.getAttackSpeed(), stanceBonus = 0;
        if(weapon.getSubcategory().equals("salamander")){
            baseMax = salamanderMaxHit(weapon, ctx.getMagic());
        } else if(style.isAutocast()){
            if(l.getSpell() == null) return Dps.ZERO;
            baseMax = SpellRules.maxHit(l, ctx);
            speed = castSpeed(l);
        } else {
            baseMax = spec != null ? SpecialDamage.builtInMax(weapon, ctx.getMagic())
                : poweredStaffMaxHit(weapon, ctx.getMagic());
            if(baseMax <= 0) return Dps.ZERO;
            stanceBonus = style.getStance().equals("accurate") ? 2 : 0;
        }
        String wName = lower(weapon);
        if(spec != null && spec.getName().equals("Eye of Ayak")){
            // Eye of Ayak's special raises the base damage and attacks every five ticks.
            baseMax = (int) spec.scaleMax(baseMax);
            speed = 5;
        }
        String spell = spell(l), element = SpellRules.element(l.getSpell());
        boolean standard = l.getSpell() != null && "standard".equalsIgnoreCase(l.getSpell().getSpellbook());
        boolean ancient = l.getSpell() != null && "ancient".equalsIgnoreCase(l.getSpell().getSpellbook());
        if(standard && spell.endsWith(" bolt") && named(l, HANDS, "chaos gauntlets")) baseMax += 3;
        if(!element.isEmpty() && (named(l, NECK, "elemental amulet") || named(l, NECK, "amulet of " + element)))
            baseMax += 2;
        if(SupportSpell.charge(l, ctx)) baseMax += 10;
        if(ctx.getModifiers().getUnlocks().contains(element)) baseMax += 2;

        var prayer = ctx.getPrayer(MAGIC);
        double dmgPct = prayer == null ? 0 : prayer.getDamagePercent();
        int effMagic = effective(ctx, MAGIC, ctx.getMagic(), false, stanceBonus + 9);
        boolean voidMage = hasVoid(l, "void mage helm");
        if(voidMage){
            effMagic = effMagic * 29 / 20;
            if(isEliteVoid(l)) dmgPct += 5;
        }

        int magicBonus = b.magic;
        double gearDmg = b.magicStr;
        if(ancient)
            gearDmg += pieces(l, "virtus mask", 3, "virtus robe top", 3, "virtus robe bottom", 3);
        if(isShadow(weapon) && !style.isAutocast()){
            int factor = toa(m) ? 4 : 3;
            magicBonus *= factor;
            gearDmg = min(100, gearDmg * factor);
        }
        dmgPct += gearDmg;

        long attRoll = (long) effMagic * (magicBonus + 64), baseRoll = attRoll;
        int additiveAccuracy = 0;
        boolean smoke = standard && (wName.startsWith("smoke battlestaff") || wName.startsWith("mystic smoke staff"));
        if(smoke){
            dmgPct += 10;
            additiveAccuracy += 10;
        }
        // Salve and avarice are additive percentages for Magic; the imbued helmet still multiplies afterwards.
        int tier = targetBonus(l, m, ctx, true, true);
        int additive = tier == BONUS_AVARICE ? ctx.getModifiers().isForinthrySurge() ? 35 : 20
            : tier == BONUS_SALVE ? 15 : tier == BONUS_SALVE_E ? 20 : 0;
        additiveAccuracy += additive;
        dmgPct += additive;
        if(vampyre(ctx) && named(l, RING, "efaritay's aid") && EncounterImmunities.silver(l))
            additiveAccuracy += 15;
        attRoll = attRoll * (100 + additiveAccuracy) / 100;
        long maxHit = (long) floor(baseMax * (1 + dmgPct / 100));
        if(tier == BONUS_TASK){
            attRoll = attRoll * 23 / 20;
            maxHit = maxHit * 23 / 20;
        }
        if(m.hasAttribute("dragon") && wName.startsWith("dragon hunter wand")){
            attRoll = attRoll * 7 / 4;
            maxHit = maxHit * 7 / 5;
        }
        boolean demonbane = SupportSpell.demonbane(l, ctx);
        if(demonbane){
            int bonus = ctx.getModifiers().isMarkOfDarkness() ? 40 : 20;
            if(wName.startsWith("purging staff")) bonus *= 2;
            attRoll = attRoll * (100 + demonBonus(m, bonus)) / 100;
        }
        if(wildernessWeapon(l, ctx)){
            attRoll = attRoll * 3 / 2;
            maxHit = maxHit * 3 / 2;
        }
        if(standard && named(l, SHIELD, "tome of water")
            && !lower(l.get(SHIELD)).contains("empty") && element.equals("water"))
            attRoll = attRoll * 6 / 5;
        if(spec != null){
            attRoll = spec.scaleAccuracy(attRoll);
            if(!spec.getName().equals("Eye of Ayak")) maxHit = spec.scaleMax(maxHit);
        }
        if(!element.isEmpty() && element.equalsIgnoreCase(m.getWeaknessType())){
            attRoll += baseRoll * max(0, m.getWeakness()) / 100;
            maxHit += (long) baseMax * max(0, m.getWeakness()) / 100;
        }
        long minimum = ctx.getModifiers().isSunfireRunes() && element.equals("fire") ? maxHit / 10 : 0;
        String shield = lower(l.get(SHIELD));
        if(standard && !shield.contains("empty") && !shield.contains("uncharged")
            && (element.equals("fire") || element.equals("water") || element.equals("earth"))
            && shield.startsWith("tome of " + element)){
            maxHit = maxHit * 11 / 10;
            minimum = minimum * 11 / 10;
        }
        if(wName.equals("dawnbringer")) maxHit = max(2, maxHit / 2);
        int defenceLevel = defenceBasedMagic(m) ? m.getDefenceLevel() : m.getMagicLevel();
        if(maxHit <= 0) return Dps.ZERO;
        long defRoll = defenceRoll(m, defenceLevel, m.getDefMagic());
        double accuracy = magicAccuracy(l, attRoll, defRoll);
        if(wName.startsWith("ice ancient sceptre") && spell.startsWith("ice "))
            accuracy = iceSceptreAccuracy(m, l, attRoll, defRoll, accuracy, spell, speed);
        accuracy = accuracy(m, l, accuracy);
        var bounds = bounds(m, attRoll, defRoll, maxHit);
        if(wardenP2(m) || named(m, "respiratory system")){
            minimum = bounds[0];
            maxHit = bounds[1];
        }
        Rule rule = rule(m, l);
        if(spec != null){
            boolean dawnbringer = spec.getKind() == SpecialAttack.Kind.DAWNBRINGER;
            // Dawnbringer's special always hits for 75-150, ignoring bonuses.
            long low = dawnbringer ? 75 : minimum;
            long high = dawnbringer ? 150 : maxHit;
            double hit = spec.isGuaranteed() ? 1 : accuracy;
            return result(single(rule, l, ctx, hit, low, high),
                maximum(rule, l, ctx, high), hit, speed, join(spec.describe(), rule.detail));
        }
        double average = accuracy * average(rule, l, ctx, minimum, maxHit);
        int displayMax = maximum(rule, l, ctx, maxHit);
        if(wName.startsWith("sanguinesti staff") || wName.startsWith("holy sanguinesti staff")){
            average = 0.8 * average + 0.2 * accuracy * HitDamage.average(rule, minimum, maxHit, h -> h + 8);
            displayMax = rule.maximum(maxHit + 8);
        }
        if(ahrim(l)){
            average = 0.75 * average + 0.25 * accuracy * HitDamage.average(rule, minimum, maxHit, h -> h * 13 / 10);
            displayMax = rule.maximum(maxHit * 13 / 10);
        }
        if(SupportSpell.markOfDarkness(l, ctx)){
            int percent = wName.startsWith("purging staff") ? 50 : 25;
            average = accuracy * HitDamage.average(rule, minimum, maxHit,
                h -> h + h * percent / 100 * demonVulnerability(m) / 100);
            displayMax = rule.maximum(maxHit + maxHit * percent / 100 * demonVulnerability(m) / 100);
        }
        if(wName.startsWith("twinflame staff") && standard
            && (spell.endsWith(" bolt") || spell.endsWith(" blast") || spell.endsWith(" wave"))){
            average += accuracy * HitDamage.averageTransformed(rule, minimum, maxHit, h -> max(1, h) * 4 / 10);
            displayMax += rule.maximum(maxHit * 4 / 10);
        }
        var r = result(average, displayMax, accuracy, speed, rule.detail);
        if(style.isAutocast() && ancient
            && (spell.endsWith(" burst") || spell.endsWith(" barrage")) && ctx.getAoeTargets() > 1 && r.getDps() > 0){
            int targets = min(9, ctx.getAoeTargets());
            r = r.withAreaDamage(average * (targets - 1), 0, targets);
        }
        return r;
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Ice ancient sceptre: ice spells gain 10% accuracy against freezable targets that are not frozen.
     * A landed cast freezes for the spell's duration (+10% from the sceptre, less any freeze resistance),
     * then five ticks of immunity; casts in that window get no bonus, and every cast after it does until
     * one lands. Returns the mean accuracy over that cycle.
     */
    private static double iceSceptreAccuracy(Monster m, Outfit l, long attRoll, long defRoll, double accuracy,
        String spell, int speed){
        var immunity = Immunities.of(m);
        int resistance = immunity.getFreezeResistance();
        boolean freezable = resistance >= 0 ? resistance < 100 : !m.hasAttribute("boss");
        if(!freezable) return accuracy;
        double bonus = magicAccuracy(l, attRoll * 11 / 10, defRoll);
        if(bonus <= 0) return accuracy;
        int freeze = spell.endsWith("rush") ? 8 : spell.endsWith("burst") ? 17 : spell.endsWith("blitz") ? 26 : 35;
        freeze = freeze * (100 - max(0, resistance)) / 100;
        int unbonused = max(0, (int) ceil((freeze + 5.0) / speed) - 1);
        double bonusCasts = 1 / bonus, share = bonusCasts / (bonusCasts + unbonused);
        return share * bonus + (1 - share) * accuracy;
    }

    private static int specDefenceBonus(Monster m, String defence){
        switch(defence){
            case "stab": return m.getDefStab();
            case "slash": return m.getDefSlash();
            case "crush": return m.getDefCrush();
            case "ranged": return m.getDefRanged();
            default: return m.getDefMagic();
        }
    }

    /** Magic accuracy with confliction gauntlets and a brimstone ring, which ignores 10% of the defence on a quarter of attacks. */
    private static double magicAccuracy(Outfit l, long attack, long defence){
        boolean confliction = named(l, HANDS, "confliction gauntlets") && !l.getWeapon().isTwoHanded();
        double accuracy = magicAccuracy(attack, defence, confliction);
        return named(l, RING, "brimstone ring")
            ? 0.75 * accuracy + 0.25 * magicAccuracy(attack, defence * 9 / 10, confliction) : accuracy;
    }

    /** Magic accuracy; with one-handed confliction gauntlets, the attack after a miss rolls accuracy twice. */
    private static double magicAccuracy(long attack, long defence, boolean confliction){
        double single = HitChance.single(attack, defence);
        return confliction ? HitChance.withRetryAfterMiss(single, HitChance.twoAttackRolls(attack, defence)) : single;
    }

    static Dps result(double avgDamage, int maxHit, double accuracy, int speed, String detail){
        if(speed <= 0 || maxHit <= 0) return new Dps(0, max(0, maxHit), accuracy, speed, 0, detail);
        return new Dps(avgDamage / (speed * SECONDS_PER_TICK), maxHit, accuracy, speed, avgDamage, detail);
    }

    private static long baseHit(long effective, int strength){ return (effective * (strength + 64) + 320) / 640; }

    /** Ammunition-only max hit of the ogre bows and the magic shortbow, magic longbow and Seercull specials. */
    private static long arrowFormula(Outfit l, Context ctx){
        return baseHit(ctx.getRanged() + 10L, l.get(AMMO) == null ? 0 : l.get(AMMO).getRangedStr());
    }

    /** An effective level: the boosted level under the class prayer's percentage, floored, plus stance and class constants. */
    private static int effective(Context ctx, Combat cls, int level, boolean damage, int add){
        var prayer = ctx.getPrayer(cls);
        double percent = prayer == null ? 0 : damage ? prayer.getDamagePercent() : prayer.getAccuracyPercent();
        return (int) floor(level * (1 + percent / 100)) + add;
    }

    private static final int BONUS_NONE = 0, BONUS_AVARICE = 1, BONUS_SALVE = 2, BONUS_SALVE_E = 3, BONUS_TASK = 4;

    /**
     * Which target bonus applies: the amulet of avarice against revenants, a salve amulet against the undead or the
     * Slayer helmet on task. They never stack and salve takes priority over the helmet. Ranged and Magic only benefit
     * from imbued salves and helmets.
     */
    private static int targetBonus(Outfit l, Monster m, Context ctx, boolean imbuedSalve, boolean imbuedHelm){
        if(named(l, NECK, "amulet of avarice") && m.getLowerName().startsWith("revenant")) return BONUS_AVARICE;
        String salve = lower(l.get(NECK));
        salve = salve.startsWith("salve amulet") ? salve.substring(12).replace(" ", "") : null;
        if(m.hasAttribute("undead") && salve != null && (!imbuedSalve || salve.equals("(i)") || salve.equals("(ei)")))
            return salve.equals("(e)") || salve.equals("(ei)") ? BONUS_SALVE_E : BONUS_SALVE;
        Gear head = l.get(HEAD);
        return ctx.isOnTask() && isSlayerHelm(head) && (!imbuedHelm || lower(head).contains("(i)")) ? BONUS_TASK : BONUS_NONE;
    }

    /** Scales a roll by a target bonus; the Slayer helmet's factor is the class's (7/6 melee, 23/20 imbued). */
    private static long applyBonus(long roll, int tier, Context ctx, long helmNum, long helmDen){
        switch(tier){
            case BONUS_AVARICE: return roll * (ctx.getModifiers().isForinthrySurge() ? 27 : 24) / 20;
            case BONUS_SALVE: return roll * 7 / 6;
            case BONUS_SALVE_E: return roll * 6 / 5;
            case BONUS_TASK: return roll * helmNum / helmDen;
            default: return roll;
        }
    }

    static boolean isSlayerHelm(Gear head){
        String n = lower(head);
        return n.startsWith("slayer helmet") || n.startsWith("black mask")
            || (n.endsWith("slayer helmet") || n.endsWith("slayer helmet (i)"));
    }

    private static boolean hasVoid(Outfit l, String helm){
        String body = lower(l.get(BODY)), legs = lower(l.get(LEGS));
        return named(l, HEAD, helm) && lower(l.get(HANDS)).startsWith("void knight gloves")
            && (body.startsWith("void knight top") || body.startsWith("elite void top"))
            && (legs.startsWith("void knight robe") || legs.startsWith("elite void robe"));
    }

    private static boolean isEliteVoid(Outfit l){
        return lower(l.get(BODY)).startsWith("elite void top") && lower(l.get(LEGS)).startsWith("elite void robe");
    }

    /**
     * Summed equipment bonuses. Ranged stats of the ammo slot only count when the weapon fires it.
     */
    static final class Bonuses {
        static final Set<String> QUIVERS = Set.of("dizana's quiver", "blessed dizana's quiver", "dizana's max cape");

        int stab, slash, crush, ranged, magic, meleeStr, rangedStr;
        double magicStr;

        static Bonuses of(Outfit l){
            Bonuses b = new Bonuses();
            Gear weapon = l.getWeapon();
            boolean firesAmmo = firesAmmoSlot(weapon);
            for(Slot slot : SLOTS){
                Gear item = l.get(slot);
                if(item == null) continue;
                b.stab += item.getStabBonus();
                b.slash += item.getSlashBonus();
                b.crush += item.getCrushBonus();
                b.magic += item.getMagicBonus();
                b.meleeStr += item.getMeleeStr();
                b.magicStr += item.getMagicStr();
                if(slot != AMMO || firesAmmo){
                    b.ranged += item.getRangedBonus();
                    b.rangedStr += item.getRangedStr();
                }
            }
            Gear loaded = l.getLoadedAmmo();
            if(loaded != null && loadsAmmo(weapon)) b.rangedStr += loaded.getRangedStr();
            // A charged Dizana's quiver adds +10 ranged accuracy and +1 ranged strength to fired arrows and bolts.
            Gear ammo = l.get(AMMO);
            if(firesAmmo && ammo != null && weapon.getAmmunition().contains(ammo.getCombatId())
                && QUIVERS.contains(lower(l.get(CAPE)))){
                b.ranged += 10;
                b.rangedStr += 1;
            }
            if(lower(weapon).contains("bulwark")){
                int defence = 0;
                for(Slot slot : SLOTS){
                    Gear item = l.get(slot);
                    if(item != null)
                        defence += item.getStabDef() + item.getSlashDef() + item.getCrushDef() + item.getRangedDef();
                }
                b.meleeStr += max(0, (defence - 800) / 12 - 38);
            }
            return b;
        }
    }

    /** The crystal armour bonus's weight: helm 1, body 3, legs 2. */
    private static int crystalPieces(Outfit l){
        return pieces(l, "crystal helm", 1, "crystal body", 3, "crystal legs", 2);
    }

    /** Weight of the worn pieces of a head, body and legs set. */
    private static int pieces(Outfit l, String head, int h, String body, int b, String legs, int g){
        return (named(l, HEAD, head) ? h : 0) + (named(l, BODY, body) ? b : 0) + (named(l, LEGS, legs) ? g : 0);
    }
}
