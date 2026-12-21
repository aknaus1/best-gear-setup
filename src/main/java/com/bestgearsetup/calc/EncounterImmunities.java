package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import static com.bestgearsetup.calc.Mitigation.*;
import static com.bestgearsetup.data.Combat.*;

/** Combat-class and equipment requirements shared by search filtering and direct DPS scoring. */
final class EncounterImmunities {
    private static final Names.NameList BROAD_AMMUNITION = Names.list("broad ammunition"),
        VAMPYREBANE_MELEE = Names.list("vampyrebane melee weapons"),
        SILVER_MELEE = Names.list("silver melee weapons");

    /** Slot.values() copies the array on every call, and every scored setup is checked. */
    private static final Slot[] SLOTS = Slot.values();

    private EncounterImmunities(){}

    static boolean classAllowed(Monster monster, Combat cls){
        int id = monster.getId();
        if(Rules.eclipseClone(monster) || Rules.duskOrCyclops(monster) || guardian(monster))
            return cls == MELEE;
        if(tekton(monster) || crystal(monster)){
            // Crystals can take reduced Magic damage even where a broader "melee only" tag says otherwise.
            return cls != RANGED;
        }
        if(cls == MELEE && (AttackReach.isMeleeBlocked(monster)
            || AttackReach.isVespula(monster) || AttackReach.isAbyssalPortal(monster)
            || id == 12214 || id == 12215 || id == 12219 || named(monster, "the leviathan"))) return false;
        if(cls == MELEE && monster.hasAttribute("melee immune")
            || cls == RANGED && monster.hasAttribute("ranged immune")
            || cls == MAGIC && monster.hasAttribute("magic immune")) return false;
        return (!monster.hasAttribute("melee only") || cls == MELEE)
            && (!monster.hasAttribute("ranged only") || cls == RANGED)
            && (!monster.hasAttribute("magic only") || cls == MAGIC);
    }

    static boolean attackAllowed(Monster monster, Outfit loadout){
        Combat cls = Weapons.classOf(loadout.getStyle());
        if(!classAllowed(monster, cls)
            || loadout.getStyle().isMelee() && !AttackReach.meleeAllowed(monster, loadout.getWeapon()))
            return false;
        String weapon = lower(loadout.getWeapon()), ammo = lower(loadout.get(Slot.AMMO));
        boolean gauntlet = Rules.gauntlet(monster);
        for(Slot slot : SLOTS){
            if(loadout.get(slot) != null && !Rules.equipmentAllowed(monster, gauntlet, loadout.get(slot)))
                return false;
        }
        if(cls == RANGED && (weapon.equals("holy water") && !monster.hasAttribute("demon")
            || weapon.contains("(u)") || weapon.contains("uncharged"))) return false;
        if(Effects.ratWeapon(loadout.getWeapon()) && !monster.hasAttribute("rat")) return false;
        if(Rules.phase(monster, Phase.MOKHAIOTL_SHIELDED) && !demonbane(loadout)){
            // The shield blocks everything except demonbane attacks.
            return false;
        }
        if(named(monster, "fire warrior of lesarkus")
            && (cls != RANGED || !ammo.equals("ice arrows"))) return false;
        if(named(monster, "fareed") && (cls == MAGIC
            && !SpellRules.element(loadout.getSpell()).equals("water") || cls == RANGED && !ammo.contains("arrow")))
            return false;
        if(guardian(monster) && !loadout.getWeapon().getSubcategory().equals("pickaxe")) return false;
        if(leafy(monster)){
            boolean leaf = cls == MELEE && weapon.startsWith("leaf-bladed ")
                || cls == MAGIC && spell(loadout).equals("magic dart")
                || cls == RANGED && Weapons.firesAmmoSlot(loadout.getWeapon())
                && BROAD_AMMUNITION.matches(ammo);
            if(!leaf) return false;
        }
        if(monster.hasAttribute("vampyre (t3)") && !vampyrebane(loadout, true)) return false;
        if(monster.hasAttribute("vampyre (t2)") && !vampyrebane(loadout, false)
            && !lower(loadout.get(Slot.RING)).equals("efaritay's aid") && !silver(loadout)) return false;
        return true;
    }

    static boolean vampyrebane(Outfit loadout, boolean tierThree){
        String weapon = lower(loadout.getWeapon());
        if(loadout.getStyle().getType() == Style.Type.RANGED && weapon.startsWith("blisterwood stake"))
            return true;
        return (!tierThree || loadout.getStyle().isMelee()) && (VAMPYREBANE_MELEE.matches(weapon)
            || !tierThree && weapon.startsWith("rod of ivandis"));
    }

    static boolean silver(Outfit loadout){
        if(loadout.getStyle().getType() == Style.Type.RANGED)
            return lower(loadout.getWeapon()).startsWith("blisterwood stake")
                || Weapons.firesAmmoSlot(loadout.getWeapon())
                && lower(loadout.get(Slot.AMMO)).startsWith("silver bolts");
        String weapon = lower(loadout.getWeapon());
        return loadout.getStyle().isMelee() && SILVER_MELEE.matches(weapon);
    }
}
