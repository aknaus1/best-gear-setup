package com.bestgearsetup.calc;

import com.bestgearsetup.data.Monster;
import lombok.*;
import static java.lang.Math.*;

/**
 * Stat-draining special attacks landed before the fight, applied in the following order
 * (vulnerability, elder maul, dragon warhammer, emberlight, arclight, tonalztics, seercull,
 * eye of ayak, bandos godsword). Counts are successful hits; the godsword, seercull and ayak
 * values are total damage dealt, since they drain by the damage.
 */
@Value
@Builder
@With
public class Specials {
    public static final Specials NONE = Specials.builder().build();

    /** Vulnerability (-10% Defence) or, with the tome of water, -15%. */
    boolean vulnerability, tomeOfWater;
    int elderMaul, dragonWarhammer, emberlight, arclight, tonalztics;
    /** Damage dealt with seercull specials: drains Magic level. */
    int seercullDamage;
    /** Damage dealt with eye of ayak specials: drains magic defence. */
    int ayakDamage;
    /** Damage dealt with bandos godsword specials: drains Defence, then Strength, Attack, Magic. */
    int bandosGodswordDamage;

    /** These drains plus one more landed special that dealt the given damage. */
    public Specials landed(SpecialAttack.Drain drain, int damage){
        switch(drain){
            case DRAGON_WARHAMMER: return withDragonWarhammer(dragonWarhammer + 1);
            case ELDER_MAUL: return withElderMaul(elderMaul + 1);
            case ARCLIGHT: return withArclight(arclight + 1);
            case EMBERLIGHT: return withEmberlight(emberlight + 1);
            case TONALZTICS: return withTonalztics(tonalztics + 1);
            case BANDOS_GODSWORD: return withBandosGodswordDamage(bandosGodswordDamage + damage);
            case SEERCULL: return withSeercullDamage(seercullDamage + damage);
            case EYE_OF_AYAK: return withAyakDamage(ayakDamage + damage);
            default: return this;
        }
    }

    /** Emberlight and arclight hits: each drains its share of the base level plus one. */
    private int lights(int level, boolean demon){
        return max(0, emberlight) * (level * (demon ? 15 : 5) / 100 + 1)
            + max(0, arclight) * (level * (demon ? 10 : 5) / 100 + 1);
    }

    public boolean isAny(){
        return vulnerability || elderMaul > 0 || dragonWarhammer > 0 || emberlight > 0 || arclight > 0
            || tonalztics > 0 || seercullDamage > 0 || ayakDamage > 0 || bandosGodswordDamage > 0;
    }

    /**
     * A copy of the monster with these drains applied. Defence never drops below the monster's
     * defence floor. Wiki effects:
     * dragon warhammer -30% current Defence, elder maul -35% (both multiplicative);
 * arclight -5% + 1 of base Attack/Strength/Defence (10% + 1 vs demons), emberlight 5% + 1 (15% vs demons),
     * both additive; tonalztics -1/8 of the target's Magic level from Defence per hit.
     */
    public Monster apply(Monster base){
        Monster m = base.copy();
        if(!isAny() || base.hasAttribute("absorption") && !Rules.toa(base)) return m;
        boolean demon = base.hasAttribute("demon");
        int floor = max(0, Rules.defenceFloor(base)), def = base.getDefenceLevel();

        if(vulnerability) def = max(floor, def * (tomeOfWater ? 85 : 90) / 100);
        for(int i = 0; i < elderMaul; i++) def = max(floor, def - def * 35 / 100);
        for(int i = 0; i < dragonWarhammer; i++) def = max(floor, def - def * 30 / 100);
        def -= lights(base.getDefenceLevel(), demon) + max(0, tonalztics) * (base.getMagicLevel() / 8);
        int att = base.getAttackLevel() - lights(base.getAttackLevel(), demon);
        int str = base.getStrengthLevel() - lights(base.getStrengthLevel(), demon);
        def = max(floor, def);

        int magic = max(0, base.getMagicLevel() - seercullDamage);
        int magicDef = base.getDefMagic() > 0 ? max(0, base.getDefMagic() - ayakDamage) : base.getDefMagic();

        // Bandos godsword: Defence first, then Strength, (Prayer, not tracked), Attack, Magic.
        int bgs = bandosGodswordDamage, d = min(bgs, max(0, def - floor));
        def -= d;
        bgs = def > 0 ? 0 : bgs - d;
        int s = min(bgs, max(0, str));
        str -= s;
        bgs -= s;
        int a = min(bgs, max(0, att));
        att -= a;
        bgs -= a;
        magic = max(0, magic - bgs);

        m.setDefenceLevel(def);
        m.setDefenceFloor(floor);
        m.setAttackLevel(max(0, att));
        m.setStrengthLevel(max(0, str));
        m.setMagicLevel(magic);
        m.setDefMagic(max(-64, magicDef));
        return m;
    }
}
