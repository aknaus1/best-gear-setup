package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import static com.bestgearsetup.calc.Mitigation.*;

/** Static encounter identity rules from the OSRS Wiki calculator; phases remain separate targets. */
final class Rules {
    private static final int[] TOA = ids("toa"),
        DUSK_AND_CYCLOPES = ids("dusk and cyclopes"),
        DEFENCE_MAGIC = ids("defence-based magic"),
        WARDEN_CORE = ids("warden core"),
        WARDEN_P2 = ids("warden p2"),
        ONE_HIT = ids("one hit"),
        MAX_MELEE = ids("always max melee"),
        MAX_RANGED = ids("always max ranged"), MAX_MAGIC = ids("always max magic");
    /** Defence drain floors of named bosses, tried after the name rules in {@link #defenceFloor}. */
    private static final Names.NameTable DEFENCE_FLOORS = Names.table("defence floors");
    private static final Names.NameList TFA_DRAIN_CAPPED = Names.list("tfa drain-capped bosses");

    private Rules(){}

    static boolean toa(Monster m){ return in(TOA, m) || m.hasAttribute("toa") || m.hasAttribute("tombs of amascut"); }

    /** NPC defence roll, including the Tombs of Amascut raid-level multiplier stored on scaled targets. */
    static long defenceRoll(Monster m, int level, int bonus){
        long roll = (long) (level + 9) * (bonus + 64);
        int raidLevel = m.getToaRaidLevel();
        return raidLevel > 0 ? roll * (250 + raidLevel) / 250 : roll;
    }

    /** Whether the selected temporary phase names this target. */
    static boolean phaseApplies(Monster m, Phase phase){
        switch(phase){
            case HUEYCOATL_PILLAR:
                // Head and tail receive the pillar damage buff; the body cannot.
                return named(m, "the hueycoatl") ? m.getLowerName().contains("(head)") || m.getLowerName().contains("(tail)")
                    : m.getId() == 14009 || m.getId() == 14010 || m.getId() == 14013 || m.getId() == 14014;
            case ROYAL_TITANS_OUT_OF_MELEE:
                return m.getId() == 12596 || m.getId() == 14147 || named(m, "branda the fire queen")
                    || named(m, "eldric the ice king");
            case ABYSSAL_SIRE_TRANSITION:
                return m.getId() == 5886 || m.getId() == 5889 || m.getId() == 5891
                    || named(m, "abyssal sire") && !m.getLowerName().contains("stage 2");
            case MOKHAIOTL_SHIELDED:
            case MOKHAIOTL_BURROWING: return named(m, "doom of mokhaiotl") || m.getId() == 14707;
            case TD_UNSHIELDED:
            case TD_DEFENCELESS:
                // Variants whose names already fix the shield state ignore the phase option.
                return tormented(m) && !m.getLowerName().contains("shielded)")
                    && !m.getLowerName().contains("100% accuracy");
            case YAMA_MELEE_TANK: return yamaTankDependent(m);
            default: return false;
        }
    }

    static boolean phase(Monster m, Phase phase){ return m.getPhase() == phase && phaseApplies(m, phase); }

    /** Yama's Magic defence depends on the tank's style except in his enraged final phase. */
    static boolean yamaTankDependent(Monster m){
        String name = m.getLowerName();
        return named(m, "yama") && !name.contains("enraged") && !name.contains("phase 3")
            && !name.contains("mage tank") && !name.contains("deadman");
    }

    static boolean titanElemental(Monster m){
        String name = m.getLowerName();
        return m.getId() == 14150 || m.getId() == 14151 || name.endsWith("elemental (royal titans)");
    }

    /** Targets immune to burns in the reference: Tekton, Dusk, Vasa's crystal and the Warriors' Guild cyclopes. */
    static boolean burnImmune(Monster m){ return tekton(m) || crystal(m) || duskOrCyclops(m); }

    /** Dusk and the Warriors' Guild cyclopes, which only melee can damage. */
    static boolean duskOrCyclops(Monster m){ return named(m, "dusk") || in(DUSK_AND_CYCLOPES, m); }

    static boolean gauntlet(Monster m){
        return m.hasAttribute("crystalline") || m.hasAttribute("corrupted")
            || m.getId() >= 9021 && m.getId() <= 9048;
    }

    static boolean equipmentAllowed(Monster m, Gear item){ return equipmentAllowed(m, gauntlet(m), item); }

    /** @param gauntlet {@link #gauntlet(Monster)}, worked out once when checking every slot of a setup */
    static boolean equipmentAllowed(Monster m, boolean gauntlet, Gear item){
        String name = lower(item);
        boolean activity = (name.startsWith("crystal ") || name.startsWith("corrupted "))
            && (name.contains("(basic)") || name.contains("(attuned)") || name.contains("(perfected)")
            || name.contains("(gauntlet)") || name.endsWith("sceptre") || name.equals("corrupted axe")
            || name.equals("corrupted harpoon") || name.equals("corrupted pickaxe"));
        if(gauntlet)
            return activity && name.startsWith(m.hasAttribute("corrupted") || m.getId() >= 9035 ? "corrupted " : "crystal ");
        return !activity && (!name.startsWith("dawnbringer") || verzikP1(m))
            && (!name.contains("(inside toa)") || toa(m)) && (!name.contains("(outside toa)") || !toa(m));
    }

    static int defenceFloor(Monster m){
        if(named(m, "vardorvis") || named(m, "verzik vitur")) return m.getDefenceLevel();
        String name = m.getLowerName();
        int floor = name.startsWith("sotetseg") ? 100 : name.contains("nightmare") && !name.contains("totem") ? 120
            : name.startsWith("akkha") && !name.contains("shadow") ? 70 : name.startsWith("ba-ba") ? 60
            : name.startsWith("kephri") || name.startsWith("obelisk") && toa(m) ? 60
            : name.startsWith("zebak") ? 50 : name.contains("warden") && name.contains("phase 3") ? 120
            // The Fractured Archive's bosses whose Defence can only be drained to 60% of its original value ("The
            // Fractured Archive - Out Today", 2026-10-21 hotfix): not the Dagon'hai, Dreadnoth, the Smorks or the adds,
            // nor Ocellus's second phase (the Blade), whose Defence can be drained to 0 (Wiki "Ocellus").
            : DEFENCE_FLOORS.get(name, m.hasAttribute("the fractured archive") && (TFA_DRAIN_CAPPED.matches(name)
            || named(m, "ocellus") && Scaling.tfaScaled(m)) ? m.getDefenceLevel() * 3 / 5 : 0);
        return Math.min(m.getDefenceLevel(), Math.max(floor, m.getDefenceFloor()));
    }

    static boolean wardenCore(Monster m){
        String name = m.getLowerName();
        if(name.contains("warden")){
            // A named variant takes priority over the NPC id.
            return name.contains("core");
        }
        return in(WARDEN_CORE, m);
    }

    static boolean wardenP2(Monster m){
        String name = m.getLowerName();
        if(name.contains("warden")) return name.contains("phase 2");
        return in(WARDEN_P2, m);
    }

    static long[] bounds(Monster m, long attack, long defence, long max){
        if(!wardenP2(m)) return new long[]{named(m, "respiratory system") ? max / 2 : 0, max};
        double modifier = Math.max(15, Math.min(40, 15 + Math.max(0, attack - defence / 3) * 25.0 / 42000));
        return new long[]{(long) (max * modifier / 100), (long) (max * (modifier + 20) / 100)};
    }

    static boolean defenceBasedMagic(Monster m){
        return iceDemon(m) || seren(m) || in(DEFENCE_MAGIC, m) || named(m, "verzik vitur");
    }

    static int demonVulnerability(Monster m){
        if(m.getDemonbaneVulnerability() != null) return Math.max(0, m.getDemonbaneVulnerability());
        if(named(m, "duke sucellus")) return 70;
        if(named(m, "yama")) return 120;
        if(m.getId() == 14179) return 200;
        return iceDemon(m) ? 115 : 100;
    }

    /** Yama's void flares (ids shared by the fire and shadow flares, matched by name for older data). */
    static boolean voidFlare(Monster m){ return m.getId() == 14179 || named(m, "void flare"); }

    /**
     * Void flares always take a maximum hit from magic and from standard ranged weapons (Wiki); melee and light or
     * heavy ranged attacks roll normally.
     */
    static boolean flareMax(Monster m, Outfit loadout){
        if(!voidFlare(m)) return false;
        Combat cls = Weapons.classOf(loadout.getStyle());
        // Standard ranged weapons: bows (the eclipse atlatl is one), and salamanders' ranged attack (Wiki: Ranged).
        // Crossbows, including Karil's, and chinchompas are heavy; thrown weapons are light.
        return cls == Combat.MAGIC || cls == Combat.RANGED && (loadout.getWeapon().getSubcategory().equals("bow")
            || loadout.getWeapon().getSubcategory().equals("salamander"));
    }

    static int demonBonus(Monster m, int percent){ return percent * demonVulnerability(m) / 100; }

    static boolean alwaysMax(Monster m, Combat cls){
        if(m.getId() == 14180) return true;
        switch(cls){
            case MELEE: return in(MAX_MELEE, m) || wardenCore(m);
            case RANGED: return in(MAX_RANGED, m);
            default: return in(MAX_MAGIC, m);
        }
    }

    static boolean oneHit(Monster m){ return in(ONE_HIT, m); }

    static double accuracy(Monster m, Outfit l, double normal){
        return alwaysMax(m, Weapons.classOf(l.getStyle())) || oneHit(m) || m.getId() == 5916 || wardenP2(m)
            || m.getLowerName().contains("(100% accuracy)")
            || phase(m, Phase.MOKHAIOTL_SHIELDED) || phase(m, Phase.MOKHAIOTL_BURROWING)
            || phase(m, Phase.TD_DEFENCELESS) || eclipseClone(m) && l.getStyle().isMelee()
            || unshielded(m) || verzikP1(m) && lower(l.getWeapon()).equals("dawnbringer") ? 1 : normal;
    }

    static boolean eclipseClone(Monster m){
        // By name: the clone shares no reliable NPC id across data sources.
        return named(m, "eclipse moon") && m.getLowerName().contains("clone");
    }

    static boolean araxyteMax(Monster m, Outfit l){
        if(!named(m, "acidic araxyte") && !named(m, "mirrorback araxyte")) return false;
        if(lower(l.getWeapon()).equals("noxious halberd")) return true;
        var b = Calc.Bonuses.of(l);
        return l.getStyle().getType() == Style.Type.CRUSH && b.crush > b.stab && b.crush > b.slash
            && b.crush >= b.magic && b.crush >= b.ranged
            || l.getStyle().getType() == Style.Type.RANGED && l.getWeapon().getSubcategory().equals("crossbow")
            && b.ranged > b.stab && b.ranged > b.slash && b.ranged > b.crush && b.ranged > b.magic;
    }

    static boolean tormentedBonus(Monster m, Outfit l){
        if(!unshielded(m)) return false;
        String category = l.getWeapon().getSubcategory();
        return l.getStyle().getType() == Style.Type.CRUSH
            || l.getStyle().getType() == Style.Type.MAGIC && l.getSpell() != null
            || l.getStyle().getType() == Style.Type.RANGED && (category.equals("chinchompa")
            || category.equals("crossbow"));
    }
}
