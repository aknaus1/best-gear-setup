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
    public static Dps calculate(Outfit kit, Context ctx){
        var start = snapshot(kit, ctx);
        if(ctx.getModifiers().isSpecialAttack()){
            // Score one activation at the selected HP, including any follow-up attacks.
            return start;
        }
        int health = ctx.getTargetHitpoints();
        var breaks = hpBreakpoints(kit, ctx);
        if(breaks == null || start.getPrimaryDps() <= 0 || health <= 1)
            return StatusEffects.apply(kit, ctx, start);
        double seconds = 0;
        int upper = health;
        for(int b = 0; b <= breaks.length; b++){
            int lower = b < breaks.length ? max(0, min(upper, breaks[b])) : 0;
            if(upper <= lower) continue;
            for(int i = 0; i < NODES.length; i++){
                // Remaining HP is at least 1 while the target is alive.
                int hp = max(1, (int) ceil(lower + (upper - lower) * NODES[i]));
                Dps at = hp == health ? start : snapshot(kit, ctx.atTargetHp(hp));
                if(at.getPrimaryDps() <= 0) return StatusEffects.apply(kit, ctx, start);
                seconds += WEIGHTS[i] * (upper - lower) / at.getPrimaryDps();
            }
            upper = lower;
        }
        return StatusEffects.apply(kit, ctx, start.withWholeFight(health / seconds / start.getPrimaryDps(), health));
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

    static Dps snapshot(Outfit kit, Context ctx){
        Monster m = ctx.getMonster();
        Gear weapon = kit.getWeapon();
        Style style = kit.getStyle();
        if(weapon == null || style == null || !EncounterImmunities.attackAllowed(m, kit)
            || !AttackReach.canReach(m, weapon, style, ctx.getTargetDistance())) return Dps.ZERO;
        // Special-attack mode scores only the spec, so weapons without a damaging spec deal nothing.
        SpecialAttack spec = ctx.getModifiers().isSpecialAttack() ? SpecialAttack.of(kit, ctx) : null;
        if(ctx.getModifiers().isSpecialAttack() && spec == null) return Dps.ZERO;
        Bonuses b = Bonuses.of(kit);
        Combat cls = classOf(style);
        Dps r = cls == RANGED ? ranged(kit, weapon, style, b, ctx, spec)
            : cls == MAGIC ? magic(kit, weapon, style, b, ctx, spec)
            : melee(kit, weapon, style, b, ctx, spec);
        int peak = r.getMaxHit(), ticks = r.getAttackSpeedTicks();
        if(oneHit(m) && peak > 0){
            int hp = ctx.getTargetHitpoints();
            int speed = ratWeapon(weapon) ? 1 : ticks;
            r = result(hp, hp, 1, speed, "Target dies in one successful attack");
        } else if(named(m, "respiratory system") && demonbane(kit)){
            int hp = m.getHitpoints();
            r = result(hp * r.getAccuracy(), hp, r.getAccuracy(), ticks, "Demonbane one-hit kill");
        } else if(titanElemental(m) && cls == MAGIC){
            // Royal Titans elementals: accuracy from the Magic attack bonus alone; successful hits are maximum.
            double accuracy = min(1.0, max(0, b.magic) / 100.0 + 0.3);
            if(hasVoid(kit, "void mage helm")) accuracy = min(1.0, accuracy * 1.45);
            r = result(peak * accuracy, peak, accuracy, ticks,
                "Bonus-based accuracy; guaranteed maximum damage");
        } else if(alwaysMax(m, cls) || flareMax(m, kit) || araxyteMax(m, kit)){
            r = result(peak, peak, 1, ticks, "Guaranteed maximum damage");
        }
        if(spec != null && spec.getKind() == SpecialAttack.Kind.ZORYA && !oneHit(m)){
            // Finish each burst before spending more energy. Each follow-up rolls independently
            // with the opener's bonuses and mitigation. A miss on the opener costs only its own interval.
            double shots = 3 * r.getAccuracy();
            int cap = r.getMaxHit();
            r = result(r.getAverageHit() * (1 + shots), 4 * cap, r.getAccuracy(), r.getAttackSpeedTicks(),
                join("up to 4 x " + cap, r.getMaxHitDetail())).withExpectedSpeed(r.getAttackSpeedTicks() + 2 * shots);
        }
        if(tormentedBonus(m, kit)) r = r.withExpectedSpeed(max(1, r.getExpectedSpeedTicks() - 1));
        if(r.getDps() > 0 && SupportSpell.thrall(kit, ctx))
            r = r.withExtraDps(ctx.getThrall().getDps());
        return r;
    }

    // ---------------------------------------------------------------- melee

    private static Dps melee(Outfit l, Gear weapon, Style style, Bonuses b, Context ctx, SpecialAttack spec){
        Monster m = ctx.getMonster();
        String stance = style.getStance();
        int aim = stance.equals("accurate") ? 3 : stance.equals("controlled") ? 1 : 0;
        int force = stance.equals("aggressive") ? 3 : stance.equals("controlled") ? 1 : 0;

        int precision = effective(ctx, MELEE, ctx.getAttack(), false, aim + 8);
        int power = effective(ctx, MELEE, ctx.getStrength(), true, force + 8);
        String name = lower(weapon);
        int stacks = max(0, min(5, ctx.getModifiers().getSoulreaperStacks()));
        if(name.startsWith("soulreaper axe") && spec == null)
            power += ctx.getStrength() * stacks * 6 / 100;
        if(hasVoid(l, "void melee helm")){
            precision = precision * 11 / 10;
            power = power * 11 / 10;
        }

        Style.Type type = style.getType();
        int attBonus = type == Style.Type.STAB ? b.stab : type == Style.Type.SLASH ? b.slash : b.crush;
        int defBonus = type == Style.Type.STAB ? m.getDefStab() : type == Style.Type.SLASH ? m.getDefSlash() : m.getDefCrush();
        int defLevel = m.getDefenceLevel();
        if(spec != null && spec.getDefence() != null){
            // Many specs roll against a fixed defence style regardless of the selected stance.
            defBonus = specDefenceBonus(m, spec.getDefence());
            if(spec.getDefence().equals("magic") && !defenceBasedMagic(m)) defLevel = m.getMagicLevel();
        }

        long attack = (long) precision * (attBonus + 64), peak = baseHit(power, b.meleeStr), base = peak;
        if(named(l, AMMO, "crystal blessing")) peak = peak * (40 + crystalPieces(l)) / 40;

        int tier = targetBonus(l, m, ctx, false, false);
        attack = applyBonus(attack, tier, ctx, 7, 6);
        peak = applyBonus(peak, tier, ctx, 7, 6);

        if(tzhaar(name) && named(l, HEAD, "obsidian helmet") && named(l, BODY, "obsidian platebody")
            && named(l, LEGS, "obsidian platelegs")){
            attack = attack * 11 / 10;
            peak += base / 10;
        }
        if(name.startsWith("dragon hunter lance") && m.hasAttribute("dragon")){
            attack = attack * 6 / 5;
            peak = peak * 6 / 5;
        }
        if(m.hasAttribute("demon")){
            int bonus = name.startsWith("arclight") || name.startsWith("emberlight") ? 70
                : name.startsWith("silverlight") || name.startsWith("darklight") ? 60
                : name.startsWith("burning claws") || name.startsWith("bone claws") ? 5 : 0;
            bonus = demonBonus(m, bonus);
            attack = attack * (100 + bonus) / 100;
            peak = peak * (100 + bonus) / 100;
        }
        boolean keris = name.startsWith("keris") && m.hasAttribute("kalphite");
        if(keris){
            if(name.contains("breaching")) attack = attack * 133 / 100;
            peak = peak * (name.contains("amascut") ? 115 : 133) / 100;
        }
        if(name.equals("keris partisan of the sun") && toa(m)
            && ctx.getModifiers().targetHp(m) < m.getHitpoints() / 4)
            attack = attack * 5 / 4;
        if(vampyre(ctx)){
            if(name.startsWith("blisterwood flail") || name.startsWith("blisterwood sickle"))
                attack = attack * 105 / 100;
            else if(name.startsWith("hallowed flail") || name.equals("sunspear"))
                attack = attack * 125 / 100;
            if(named(l, RING, "efaritay's aid") && EncounterImmunities.silver(l))
                attack = attack * 23 / 20;
        }
        if(name.startsWith("dragon hunter wand") && m.hasAttribute("dragon")){
            attack = attack * 7 / 4;
            peak = peak * 7 / 5;
        }
        if(wildernessWeapon(l, ctx)){
            attack = attack * 3 / 2;
            peak = peak * 3 / 2;
        }
        if(name.equals("leaf-bladed battleaxe") && leafy(m)) peak = peak * 47 / 40;
        if(m.hasAttribute("golem") && name.equals("barronite mace")) peak = peak * 23 / 20;
        if(m.hasAttribute("golem") && name.equals("granite hammer")){
            attack = attack * 13 / 10;
            peak = peak * 13 / 10;
        }
        if(name.equals("colossal blade")) peak += min(10, max(1, m.getSize()) * 2);
        if(ratWeapon(weapon) && m.hasAttribute("rat")) peak += 10;
        if(type == Style.Type.CRUSH){
            int pieces = pieces(l, "inquisitor's great helm", 1, "inquisitor's hauberk", 2, "inquisitor's plateskirt", 2);
            attack = attack * (1000 + pieces * 5) / 1000;
            peak = peak * (1000 + pieces * 5) / 1000;
        }
        long floor = 0;
        if(spec != null){
            attack = spec.scaleAccuracy(attack);
            floor = spec.minimum(peak);
            peak = spec.scaleMax(peak);
            switch(spec.getKind()){
                case VOIDWAKER:
                    floor = peak / 2;
                    peak += floor;
                    break;
                case BLOOD_MOON:
                    floor = peak / 4;
                    peak += floor;
                    break;
                case SOULREAPER:
                    floor = peak * 6 * stacks / 100;
                    peak = peak * (100 + 6 * stacks) / 100;
                    break;
                case FANG:
                    floor = peak * 3 / 20;
                    break;
                default:
                    break;
            }
        }

        if(peak <= 0) return Dps.ZERO;
        long defence = defenceRoll(m, defLevel, defBonus);
        boolean fang = name.startsWith("osmumten's fang");
        double accuracy = HitChance.single(attack, defence);
        if(fang && type == Style.Type.STAB)
            accuracy = toa(m) ? 1 - (1 - accuracy) * (1 - accuracy) : HitChance.twoAttackRolls(attack, defence);
        accuracy = accuracy(m, l, accuracy);
        int speed = attackSpeed(weapon, style);
        Rule rule = rule(m, l);
        long minimum = named(m, "respiratory system") ? peak / 2 : 0;
        if(spec != null)
            return SpecialDamage.melee(spec, l, ctx, rule, spec.isGuaranteed() ? 1 : accuracy, minimum + floor, peak,
                attack, defence, speed);

        double mean;
        int shown;
        String detail = null;
        int scythe = name.contains("scythe of vitur") ? max(1, min(3, m.getSize())) : 0;
        int rolls;
        if(scythe > 0){
            // Up to three hits at 100%, 50% and 25% damage depending on target size.
            mean = 0;
            shown = 0;
            var sb = new StringBuilder();
            for(int i = 0; i < scythe; i++){
                mean += single(rule, l, ctx, accuracy, i == 0 ? minimum : 0, peak >> i);
                int hitMax = maximum(rule, l, ctx, peak >> i);
                shown += hitMax;
                sb.append(i == 0 ? "" : " + ").append(hitMax);
            }
            detail = scythe > 1 ? sb.toString() : null;
        } else if((rolls = obligatorRolls(weapon, style, m)) > 1){
            int bonus = obligatorSizeBonus(m);
            boolean effect = rolledEffect(l, ctx);
            LongUnaryOperator hit = h -> effect ? damage(l, ctx, h * (100 + bonus) / 100) : h * (100 + bonus) / 100;
            mean = accuracy * HitDamage.bestOf(rule, peak, rolls, hit) + (1 - accuracy) * rule.missDamage();
            shown = maximum(rule, l, ctx, peak * (100 + bonus) / 100);
            detail = "Best of " + rolls + " damage rolls" + (bonus > 0 ? ", +" + bonus + "% on a big target" : "");
        } else if(fang){
            // Rolls between 15% and 85% of the max hit: same mean, lower max.
            long margin = peak * 15 / 100;
            shown = (int) (peak - margin);
            detail = margin + "-" + shown;
            long low = margin + (minimum > 0 ? shown / 2 : 0);
            mean = accuracy * average(rule, l, ctx, low, shown);
            shown = maximum(rule, l, ctx, shown);
        } else {
            mean = single(rule, l, ctx, accuracy, minimum, peak);
            shown = maximum(rule, l, ctx, peak);
        }
        if(twoHit(weapon) || name.equals("dual macuahuitl")){
            long first = peak / 2, second = peak - first;
            double secondAccuracy = name.equals("dual macuahuitl") ? accuracy * accuracy : accuracy;
            mean = single(rule, l, ctx, accuracy, 0, first) + secondAccuracy * average(rule, l, ctx, 0, second)
                + (1 - secondAccuracy) * rule.missDamage();
            int left = maximum(rule, l, ctx, first), right = maximum(rule, l, ctx, second);
            shown = left + right;
            detail = left + " + " + right;
        }
        if(keris){
            mean = (50 * mean + accuracy * HitDamage.average(rule, 0, peak,
                h -> damage(l, ctx, h * 3))) / 51;
            shown = maximum(rule, l, ctx, peak * 3);
            detail = "1/51 triple-damage roll";
        }
        if(name.equals("gadderhammer") && m.hasAttribute("shade")){
            mean = accuracy * (0.95 * HitDamage.average(rule, 0, peak,
                h -> damage(l, ctx, h * 5 / 4)) + 0.05 * HitDamage.average(rule, 0, peak,
                h -> damage(l, ctx, h * 2)));
            shown = maximum(rule, l, ctx, peak * 2);
        }
        if(verac(l)){
            mean = 0.75 * mean + 0.25 * average(rule, l, ctx, 1, peak + 1);
            shown = maximum(rule, l, ctx, peak + 1);
            accuracy = 0.75 * accuracy + 0.25;
            detail = "25% defence-bypassing roll";
        }
        detail = join(detail, rule.detail);
        var r = result(mean, shown, accuracy, speed, detail);
        if(bloodMoon(l)){
            // Bloodrager rolls 0..99 and triggers at <=32: exactly 33%, not one third.
            // The second hit requires the first to land; either proc saves only one tick.
            double procChance = 0.33 * accuracy + 0.33 * 0.67 * accuracy * accuracy;
            r = r.withExpectedSpeed(speed - procChance);
        }
        if(ctx.getAoeTargets() > 1 && r.getDps() > 0){
            if(name.equals("hallowfell")){
                // Two distinct secondary enemies, each at half max; no repeated hits on large enemies.
                int targets = min(3, ctx.getAoeTargets());
                double cleave = accuracy * average(rule, l, ctx, 0, peak / 2);
                r = r.withAreaDamage(cleave * (targets - 1), 0, targets);
            } else if(scythe > 0){
                int additional = min(ctx.getAoeTargets() - 1, 3 - scythe);
                double extra = 0;
                for(int i = scythe; i < scythe + additional; i++)
                    extra += accuracy * average(rule, l, ctx, 0, peak >> i);
                if(additional > 0) r = r.withAreaDamage(extra, 0, 1 + additional);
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
        int precision = effective(ctx, RANGED, ctx.getRanged(), false, stanceBonus + 8);
        int power = effective(ctx, RANGED, atlatl ? ctx.getStrength() : ctx.getRanged(), true, stanceBonus + 8);
        if(hasVoid(l, "void ranger helm")){
            precision = precision * 11 / 10;
            power = isEliteVoid(l) ? power * 1125 / 1000 : power * 11 / 10;
        }

        long attack = (long) precision * (b.ranged + 64);
        long peak = baseHit(power, atlatl ? b.meleeStr : b.rangedStr);
        String name = lower(weapon);
        boolean crystal = name.startsWith("bow of faerdhinen") || name.startsWith("crystal bow")
            && !name.contains("basic") && !name.contains("attuned") && !name.contains("perfected");
        if(crystal){
            int pieces = crystalPieces(l);
            attack = attack * (100 + pieces * 5) / 100;
            peak = peak * (1000 + pieces * 25) / 1000;
        }
        int tier = targetBonus(l, m, ctx, true, true);
        attack = applyBonus(attack, tier, ctx, 23, 20);
        // Unimbued salves and helmets still raise the atlatl's Strength-based damage; the imbued helmet's 15% is
        // additive with the other ranged damage bonuses, after the twisted bow's scaling.
        if(atlatl) tier = targetBonus(l, m, ctx, false, false);
        boolean taskDamage = tier == BONUS_TASK && !atlatl;
        if(!taskDamage) peak = applyBonus(peak, tier, ctx, 7, 6);
        if(name.startsWith("twisted bow")){
            if(taskDamage){
                peak = peak * 23 / 20;
                taskDamage = false;
            }
            int magic = min(m.hasAttribute("xerician") ? 350 : 250,
                max(m.getMagicLevel(), m.getMagicAttackBonus()));
            int t = 3 * magic / 10;
            int accPct = max(0, min(140, 140 + (3 * magic - 10) / 100 - (t - 100) * (t - 100) / 100));
            int damagePercent = max(0, min(250, 250 + (3 * magic - 14) / 100 - (t - 140) * (t - 140) / 100));
            attack = attack * accPct / 100;
            if(wardenP2(m)) attack = attack * accPct / 100;
            peak = peak * damagePercent / 100;
        }
        int extraDamage = taskDamage ? 15 : 0;
        if(name.startsWith("dragon hunter crossbow") && m.hasAttribute("dragon")){
            attack = attack * 13 / 10;
            extraDamage += 25;
        }
        if(name.startsWith("scorching bow") && m.hasAttribute("demon")){
            int bonus = demonBonus(m, 30);
            attack = attack * (100 + bonus) / 100;
            extraDamage += bonus;
        }
        if(wildernessWeapon(l, ctx)){
            attack = attack * 3 / 2;
            extraDamage += 50;
        }
        peak = peak * (100 + extraDamage) / 100;
        if(name.equals("ogre bow") || name.equals("comp ogre bow")) peak = arrowFormula(l, ctx);
        if(name.equals("holy water")){
            peak = baseHit(ctx.getRanged() + 10L, weapon.getRangedStr());
            peak = peak * (100 + demonBonus(m, 60)) / 100;
            if(named(m, "nezikchened")) peak += 5;
        }
        if(ratWeapon(weapon) && m.hasAttribute("rat")) peak += 10;
        if(name.startsWith("tonalztics of ralos")) peak = peak * 3 / 4;
        long floor = 0;
        if(spec != null){
            switch(spec.getKind()){
                case ARROW_FORMULA:
                    // The bows' specials ignore every other damage bonus.
                    peak = arrowFormula(l, ctx);
                    break;
                case WEBWEAVER:
                    peak -= peak * 6 / 10;
                    break;
                case DARK_BOW: {
                    boolean dragonArrows = lower(l.get(AMMO)).startsWith("dragon arrow");
                    floor = dragonArrows ? 8 : 5;
                    peak = peak * (dragonArrows ? 15 : 13) / 10;
                    break;
                }
                default:
                    floor = spec.minimum(peak);
                    peak = spec.scaleMax(peak);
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
            attack = attack * percent / 100;
        }
        if(spec != null) attack = spec.scaleAccuracy(attack);
        if(peak <= 0) return Dps.ZERO;
        if(phase(m, Phase.ROYAL_TITANS_OUT_OF_MELEE)){
            // Ranged attacks are six times as accurate while the titan is out of melee range.
            attack *= 6;
        }
        long defence = defenceRoll(m, m.getDefenceLevel(), defBonus);
        double accuracy = accuracy(m, l, HitChance.single(attack, defence));
        int speed = attackSpeed(weapon, style);
        var bounds = bounds(m, attack, defence, 0, peak);
        long minimum = bounds[0];
        peak = bounds[1];
        Rule rule = rule(m, l);
        if(spec != null)
            return SpecialDamage.ranged(spec, l, ctx, rule, spec.isGuaranteed() ? 1 : accuracy,
                max(minimum, floor), peak, attack, defBonus, speed);
        double mean = accuracy * average(rule, l, ctx, minimum, peak);
        long raw = peak;
        peak = maximum(rule, l, ctx, peak);
        String detail = rule.detail;
        if(name.startsWith("dark bow") || name.startsWith("tonalztics of ralos") && !name.contains("uncharged")){
            mean *= 2;
            detail = join(peak + " + " + peak, detail);
            peak *= 2;
        }
        if(karil(l)){
            mean += accuracy * 0.25 * HitDamage.average(rule, 0, raw, h -> h / 2);
            peak += rule.maximum(raw / 2);
            detail = "25% second hitsplat at half the first damage";
        }
        if(sub.equals("crossbow") && firesAmmoSlot(weapon)){
            var bolts = Bolts.calculate(l, ctx, rule, accuracy, minimum, raw);
            if(bolts != null){
                mean = bolts.getAverage();
                peak = bolts.getMaximum();
                accuracy = bolts.getAccuracy();
                detail = join(bolts.getDetail(), detail);
            }
        }
        var r = result(mean, (int) peak, accuracy, speed, detail);
        if(ctx.getAoeTargets() > 1 && r.getDps() > 0){
            if(sub.equals("chinchompa")){
                int targets = min(name.startsWith("black chinchompa") ? 12 : 11, ctx.getAoeTargets());
                r = r.withAreaDamage(mean * (targets - 1), 0, targets);
            } else if(name.startsWith("venator bow") && !name.contains("uncharged")){
                double bounce = accuracy * average(rule, l, ctx, 0, raw * 2 / 3);
                int targets = min(3, ctx.getAoeTargets());
                r = r.withAreaDamage(2 * bounce, targets == 2 ? bounce : 0, targets,
                    targets == 2 ? rule.maximum(raw * 2 / 3) : 0);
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
        int base, speed = weapon.getAttackSpeed(), stanceBonus = 0;
        if(weapon.getSubcategory().equals("salamander")){
            base = salamanderMaxHit(weapon, ctx.getMagic());
        } else if(style.isAutocast()){
            if(l.getSpell() == null) return Dps.ZERO;
            base = SpellRules.maxHit(l, ctx);
            speed = castSpeed(l);
        } else {
            base = spec != null ? SpecialDamage.builtInMax(weapon, ctx.getMagic())
                : poweredStaffMaxHit(weapon, ctx.getMagic());
            if(base <= 0) return Dps.ZERO;
            stanceBonus = style.getStance().equals("accurate") ? 2 : 0;
        }
        String name = lower(weapon);
        boolean ayak = spec != null && spec.getName().equals("Eye of Ayak");
        if(ayak){
            // Eye of Ayak's special raises the base damage and attacks every five ticks.
            base = (int) spec.scaleMax(base);
            speed = 5;
        }
        String spell = spell(l), element = SpellRules.element(l.getSpell());
        String book = l.getSpell() == null ? null : l.getSpell().getSpellbook();
        boolean standard = "standard".equalsIgnoreCase(book), ancient = "ancient".equalsIgnoreCase(book);
        if(standard && spell.endsWith(" bolt") && named(l, HANDS, "chaos gauntlets")) base += 3;
        if(!element.isEmpty() && (named(l, NECK, "elemental amulet") || named(l, NECK, "amulet of " + element)))
            base += 2;
        if(SupportSpell.charge(l, ctx)) base += 10;
        if(ctx.getModifiers().getUnlocks().contains(element)) base += 2;

        var prayer = ctx.getPrayer(MAGIC);
        double damagePercent = prayer == null ? 0 : prayer.getDamagePercent();
        int level = effective(ctx, MAGIC, ctx.getMagic(), false, stanceBonus + 9);
        if(hasVoid(l, "void mage helm")){
            level = level * 29 / 20;
            if(isEliteVoid(l)) damagePercent += 5;
        }

        int magicBonus = b.magic;
        double gear = b.magicStr;
        if(ancient)
            gear += pieces(l, "virtus mask", 3, "virtus robe top", 3, "virtus robe bottom", 3);
        if(isShadow(weapon) && !style.isAutocast()){
            int factor = toa(m) ? 4 : 3;
            magicBonus *= factor;
            gear = min(100, gear * factor);
        }
        damagePercent += gear;

        long attack = (long) level * (magicBonus + 64), baseRoll = attack;
        int aim = 0;
        boolean smoke = standard && (name.startsWith("smoke battlestaff") || name.startsWith("mystic smoke staff"));
        if(smoke){
            damagePercent += 10;
            aim += 10;
        }
        // Salve and avarice are additive percentages for Magic; the imbued helmet still multiplies afterwards.
        int tier = targetBonus(l, m, ctx, true, true);
        int additive = tier == BONUS_AVARICE ? ctx.getModifiers().isForinthrySurge() ? 35 : 20
            : tier == BONUS_SALVE ? 15 : tier == BONUS_SALVE_E ? 20 : 0;
        aim += additive;
        damagePercent += additive;
        if(vampyre(ctx) && named(l, RING, "efaritay's aid") && EncounterImmunities.silver(l))
            aim += 15;
        attack = attack * (100 + aim) / 100;
        long peak = (long) floor(base * (1 + damagePercent / 100));
        if(tier == BONUS_TASK){
            attack = attack * 23 / 20;
            peak = peak * 23 / 20;
        }
        if(m.hasAttribute("dragon") && name.startsWith("dragon hunter wand")){
            attack = attack * 7 / 4;
            peak = peak * 7 / 5;
        }
        if(SupportSpell.demonbane(l, ctx)){
            int bonus = ctx.getModifiers().isMarkOfDarkness() ? 40 : 20;
            if(name.startsWith("purging staff")) bonus *= 2;
            attack = attack * (100 + demonBonus(m, bonus)) / 100;
        }
        if(wildernessWeapon(l, ctx)){
            attack = attack * 3 / 2;
            peak = peak * 3 / 2;
        }
        if(standard && named(l, SHIELD, "tome of water")
            && !lower(l.get(SHIELD)).contains("empty") && element.equals("water"))
            attack = attack * 6 / 5;
        if(spec != null){
            attack = spec.scaleAccuracy(attack);
            if(!ayak) peak = spec.scaleMax(peak);
        }
        if(!element.isEmpty() && element.equalsIgnoreCase(m.getWeaknessType())){
            int weakness = max(0, m.getWeakness());
            attack += baseRoll * weakness / 100;
            peak += (long) base * weakness / 100;
        }
        long minimum = ctx.getModifiers().isSunfireRunes() && element.equals("fire") ? peak / 10 : 0;
        String shield = lower(l.get(SHIELD));
        if(standard && !shield.contains("empty") && !shield.contains("uncharged")
            && (element.equals("fire") || element.equals("water") || element.equals("earth"))
            && shield.startsWith("tome of " + element)){
            peak = peak * 11 / 10;
            minimum = minimum * 11 / 10;
        }
        if(name.equals("dawnbringer")) peak = max(2, peak / 2);
        int defenceLevel = defenceBasedMagic(m) ? m.getDefenceLevel() : m.getMagicLevel();
        if(peak <= 0) return Dps.ZERO;
        long defence = defenceRoll(m, defenceLevel, m.getDefMagic());
        double accuracy = magicAccuracy(l, attack, defence);
        if(name.startsWith("ice ancient sceptre") && spell.startsWith("ice "))
            accuracy = iceSceptreAccuracy(m, l, attack, defence, accuracy, spell, speed);
        accuracy = accuracy(m, l, accuracy);
        var bounds = bounds(m, attack, defence, minimum, peak);
        minimum = bounds[0];
        peak = bounds[1];
        Rule rule = rule(m, l);
        if(spec != null){
            boolean dawnbringer = spec.getKind() == SpecialAttack.Kind.DAWNBRINGER;
            // Dawnbringer's special always hits for 75-150, ignoring bonuses.
            long low = dawnbringer ? 75 : minimum;
            long high = dawnbringer ? 150 : peak;
            double hit = spec.isGuaranteed() ? 1 : accuracy;
            return result(single(rule, l, ctx, hit, low, high),
                maximum(rule, l, ctx, high), hit, speed, join(spec.describe(), rule.detail));
        }
        double average = accuracy * average(rule, l, ctx, minimum, peak);
        int shown = maximum(rule, l, ctx, peak);
        if(name.startsWith("sanguinesti staff") || name.startsWith("holy sanguinesti staff")){
            average = 0.8 * average + 0.2 * accuracy * HitDamage.average(rule, minimum, peak, h -> h + 8);
            shown = rule.maximum(peak + 8);
        }
        if(ahrim(l)){
            average = 0.75 * average + 0.25 * accuracy * HitDamage.average(rule, minimum, peak, h -> h * 13 / 10);
            shown = rule.maximum(peak * 13 / 10);
        }
        if(SupportSpell.markOfDarkness(l, ctx)){
            int percent = name.startsWith("purging staff") ? 50 : 25;
            average = accuracy * HitDamage.average(rule, minimum, peak,
                h -> h + h * percent / 100 * demonVulnerability(m) / 100);
            shown = rule.maximum(peak + peak * percent / 100 * demonVulnerability(m) / 100);
        }
        if(name.startsWith("twinflame staff") && standard
            && (spell.endsWith(" bolt") || spell.endsWith(" blast") || spell.endsWith(" wave"))){
            average += accuracy * HitDamage.averageTransformed(rule, minimum, peak, h -> max(1, h) * 4 / 10);
            shown += rule.maximum(peak * 4 / 10);
        }
        var r = result(average, shown, accuracy, speed, rule.detail);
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
    private static double iceSceptreAccuracy(Monster m, Outfit l, long attack, long defence, double accuracy,
        String spell, int speed){
        var immunity = Immunities.of(m);
        int resistance = immunity.getFreezeResistance();
        boolean freezable = resistance >= 0 ? resistance < 100 : !m.hasAttribute("boss");
        if(!freezable) return accuracy;
        double bonus = magicAccuracy(l, attack * 11 / 10, defence);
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

    static Dps result(double mean, int peak, double accuracy, int speed, String detail){
        if(speed <= 0 || peak <= 0) return new Dps(0, max(0, peak), accuracy, speed, 0, detail);
        return new Dps(mean / (speed * SECONDS_PER_TICK), peak, accuracy, speed, mean, detail);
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
