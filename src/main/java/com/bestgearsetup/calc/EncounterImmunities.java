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

    static boolean attackAllowed(Monster monster, Outfit kit){
        var style = kit.getStyle();
        var item = kit.getWeapon();
        Combat cls = Weapons.classOf(style);
        if(!classAllowed(monster, cls)
            || style.isMelee() && !AttackReach.meleeAllowed(monster, item))
            return false;
        String weapon = lower(item), ammo = lower(kit.get(Slot.AMMO));
        boolean gauntlet = Rules.gauntlet(monster);
        for(Slot slot : SLOTS){
            if(kit.get(slot) != null && !Rules.equipmentAllowed(monster, gauntlet, kit.get(slot)))
                return false;
        }
        if(cls == RANGED && (weapon.equals("holy water") && !monster.hasAttribute("demon")
            || weapon.contains("(u)") || weapon.contains("uncharged"))) return false;
        if(Effects.ratWeapon(item) && !monster.hasAttribute("rat")) return false;
        if(Rules.phase(monster, Phase.MOKHAIOTL_SHIELDED) && !demonbane(kit)){
            // The shield blocks everything except demonbane attacks.
            return false;
        }
        if(named(monster, "fire warrior of lesarkus")
            && (cls != RANGED || !ammo.equals("ice arrows"))) return false;
        if(named(monster, "fareed") && (cls == MAGIC
            && !SpellRules.element(kit.getSpell()).equals("water") || cls == RANGED && !ammo.contains("arrow")))
            return false;
        if(guardian(monster) && !item.getSubcategory().equals("pickaxe")) return false;
        if(leafy(monster)){
            boolean leaf = cls == MELEE && weapon.startsWith("leaf-bladed ")
                || cls == MAGIC && spell(kit).equals("magic dart")
                || cls == RANGED && Weapons.firesAmmoSlot(item)
                && BROAD_AMMUNITION.matches(ammo);
            if(!leaf) return false;
        }
        if(monster.hasAttribute("vampyre (t3)") && !vampyrebane(kit, true)) return false;
        if(monster.hasAttribute("vampyre (t2)") && !vampyrebane(kit, false)
            && !lower(kit.get(Slot.RING)).equals("efaritay's aid") && !silver(kit)) return false;
        return true;
    }

    static boolean vampyrebane(Outfit kit, boolean tierThree){
        String weapon = lower(kit.getWeapon());
        if(kit.getStyle().getType() == Style.Type.RANGED && weapon.startsWith("blisterwood stake"))
            return true;
        return (!tierThree || kit.getStyle().isMelee()) && (VAMPYREBANE_MELEE.matches(weapon)
            || !tierThree && weapon.startsWith("rod of ivandis"));
    }

    static boolean silver(Outfit kit){
        Gear item = kit.getWeapon();
        String weapon = lower(item);
        if(kit.getStyle().getType() == Style.Type.RANGED)
            return weapon.startsWith("blisterwood stake")
                || Weapons.firesAmmoSlot(item) && lower(kit.get(Slot.AMMO)).startsWith("silver bolts");
        return kit.getStyle().isMelee() && SILVER_MELEE.matches(weapon);
    }
}
