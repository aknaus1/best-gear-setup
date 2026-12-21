package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.Arrays;
import lombok.*;

/**
 * A candidate setup: one item per slot, the chosen attack style, and optionally a spell
 * (autocast) or darts loaded into a blowpipe. Mutable for the optimiser's hot loop; use
 * {@link #copy()} before storing.
 */
public class Outfit {
    private static final int SLOT_COUNT = Slot.values().length;
    private final Gear[] items = new Gear[SLOT_COUNT];

    @Getter @Setter
    private Style style;

    @Getter @Setter
    private Spell spell;

    /** Darts loaded into a blowpipe-type weapon (they do not occupy the ammo slot). */
    @Getter @Setter
    private Gear loadedAmmo;

    public Gear get(Slot slot){ return items[slot.ordinal()]; }

    public void set(Slot slot, Gear item){ items[slot.ordinal()] = item; }

    public Gear getWeapon(){ return items[Slot.WEAPON.ordinal()]; }

    public Outfit copy(){
        Outfit l = new Outfit();
        System.arraycopy(items, 0, l.items, 0, items.length);
        l.style = style;
        l.spell = spell;
        l.loadedAmmo = loadedAmmo;
        return l;
    }

    @Override public boolean equals(Object o){
        if(!(o instanceof Outfit)) return false;
        Outfit other = (Outfit) o;
        return Arrays.equals(items, other.items) && java.util.Objects.equals(style, other.style)
            && spell == other.spell && loadedAmmo == other.loadedAmmo;
    }

    @Override public int hashCode(){
        // Item ids distinguish catalogue gear without hashing every bonus and variant. Equals still checks the full items.
        int hash = 1;
        for(Gear item : items) hash = 31 * hash + (item == null ? 0 : item.getId());
        return hash;
    }
}
