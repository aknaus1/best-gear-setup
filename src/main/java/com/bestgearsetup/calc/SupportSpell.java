package com.bestgearsetup.calc;

import com.bestgearsetup.data.Slot;
import java.util.*;

/** Spells cast before or beside the attack whose effect a setup's DPS assumes. */
public enum SupportSpell {
    /** Mark of Darkness, boosting demonbane spells against demons. */
    MARK_OF_DARKNESS,
    /** Charge, boosting a god spell cast with the matching god cape. */
    CHARGE,
    /** The strongest thrall the player can cast, added as flat DPS; last so its Book of the dead follows the runes. */
    THRALL;

    /** The support spells the calculator applies to this loadout in this context. */
    static Set<SupportSpell> assumed(Outfit kit, Context ctx){
        Set<SupportSpell> spells = EnumSet.noneOf(SupportSpell.class);
        if(markOfDarkness(kit, ctx)) spells.add(MARK_OF_DARKNESS);
        if(charge(kit, ctx)) spells.add(CHARGE);
        if(thrall(kit, ctx)) spells.add(THRALL);
        return spells;
    }

    /**
     * Thralls need the Magic level, a thrall type that can damage the target and can't be cast while autocasting a
     * non-Arceuus spell.
     */
    static boolean thrall(Outfit kit, Context ctx){
        var spell = kit.getSpell();
        return ctx.getThrall() != null && (spell == null || "arceuus".equalsIgnoreCase(spell.getSpellbook()))
            && ctx.thrallTarget();
    }

    static boolean demonbane(Outfit kit, Context ctx){
        return Mitigation.spell(kit).contains("demonbane") && ctx.getMonster().hasAttribute("demon");
    }

    static boolean markOfDarkness(Outfit kit, Context ctx){
        return ctx.getModifiers().isMarkOfDarkness() && demonbane(kit, ctx);
    }

    static boolean charge(Outfit kit, Context ctx){
        if(!ctx.getModifiers().isCharge()) return false;
        String spell = Mitigation.spell(kit);
        String god = spell.equals("saradomin strike") ? "saradomin" : spell.equals("claws of guthix") ? "guthix"
            : spell.equals("flames of zamorak") ? "zamorak" : "";
        String cape = Mitigation.lower(kit.get(Slot.CAPE));
        return !god.isEmpty() && cape.matches("(imbued )?" + god + "( max)? cape");
    }
}
