package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;
import lombok.Value;

/** How one slot lock affected a search, in plain words, for the results view. */
@Value
public class LockStatus {
    Slot slot;
    Lock lock;
    /** The locked item; null for empty and fill locks, or an id missing from the bundled data. */
    Gear item;
    /** Why the lock could not be honoured, or null when it was applied. */
    String problem;
    /** What the lock does to the search, or null when it only fixes the slot. */
    String effect;

    public boolean isBlocking(){ return problem != null; }

    /** Check every lock against the search the optimizer was built for. */
    public static List<LockStatus> check(Game data, Optimizer optimizer, Map<Slot, Lock> locks){
        List<LockStatus> out = new ArrayList<>();
        for(var e : locks.entrySet()) out.add(check(data, optimizer, e.getKey(), e.getValue()));
        return out;
    }

    private static LockStatus check(Game data, Optimizer optimizer, Slot slot, Lock lock){
        String slotName = slot.getDisplayName().toLowerCase(Locale.ROOT);
        Gear locked = lock.getKind() == Lock.Kind.ITEM ? data.getItem(slot, lock.getItemId()) : null;
        String unprotected = optimizer.getAccess().protectionLockReason(slot, locked);
        if(unprotected != null)
            return new LockStatus(slot, lock, locked, unprotected, "No setup can be found while this lock is set.");
        switch(lock.getKind()){
            case EMPTY:
                return new LockStatus(slot, lock, null, null, slot == Slot.AMMO
                    ? "Weapons firing ammunition are excluded." : null);
            case FILL:
                return new LockStatus(slot, lock, null, null, slot == Slot.SHIELD
                    ? "Best defence or prayer item; no two-handed weapons."
                        : "Always filled with the best defence or prayer item.");
            default:
                break;
        }
        Gear item = locked;
        String blocked = slot == Slot.WEAPON ? "No setup can be found while this lock is set."
            : slot == Slot.AMMO ? "Ammo slot empty: weapons firing ammunition are excluded."
            : "The " + slotName + " slot is left empty.";
        if(item == null) return new LockStatus(slot, lock, null, "it's not in the bundled data", blocked);
        String problem = slot == Slot.WEAPON ? optimizer.weaponLockReason(item) : optimizer.getAccess().unusableReason(item);
        if(problem != null) return new LockStatus(slot, lock, item, problem, blocked);
        String name = Game.titleCase(item.getName());
        switch(slot){
            case WEAPON: return new LockStatus(slot, lock, item, null, "Only " + name + " is searched.");
            case SHIELD: return new LockStatus(slot, lock, item, null, "Two-handed weapons are excluded.");
            case AMMO:
                return new LockStatus(slot, lock, item, null, "Ammo weapons must fire " + name + ".");
            default: return new LockStatus(slot, lock, item, null, null);
        }
    }
}
