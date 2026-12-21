package com.bestgearsetup.supplies;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import java.util.*;
import lombok.Value;

/**
 * God Wars Dungeon protection: a god's followers attack unless one item devoted to that god is worn, so a trip to
 * a general wears or carries the god items its Wiki Strategies page recommends bringing (Wiki: God Wars Dungeon,
 * the generals' Strategies pages). gwd-protection.json holds each stronghold's targets, the gods it needs and each god's items.
 * A setup already wearing one (or carrying one for its special) covers that god; otherwise the trip carries one to
 * wear on the way in. The gear search itself never trades DPS for a god item.
 */
public final class GodWarsProtection {
    private GodWarsProtection(){}

    /** One god a trip needs and the items that can cover it, owned first then cheapest; none when no item can. */
    @Value
    public static class Need {
        String god;
        List<Gear> items;
        Names.NameList names;

        private boolean isItem(Gear item){ return item != null && names.matches(item.getName()); }

        /** Whether the setup already has a {@code god} item: worn (a shield behind a two-handed weapon isn't) or carried for its special. */
        public boolean covered(Setup setup){
            Outfit worn = setup.getLoadout();
            Gear weapon = worn.getWeapon();
            for(Slot slot : Slot.values())
                if(!(slot == Slot.SHIELD && weapon != null && weapon.isTwoHanded()) && isItem(worn.get(slot)))
                    return true;
            var special = setup.getSpecial();
            return special != null && (isItem(special.getWeapon()) || isItem(special.getOffhand()));
        }

        /**
         * The item a setup not covering this god carries, with up to {@link Supplies#ALTERNATIVES} others the bank may
         * show in its place; null when none can or it is covered, by the setup or an item {@code carried} for an earlier
         * god (a staff of light is both Saradomin's and Zamorak's). The item carried is added to {@code carried}.
         */
        public Supplies.Supply supply(Setup setup, List<Gear> carried){
            if(items.isEmpty() || covered(setup) || carried.stream().anyMatch(this::isItem)) return null;
            carried.add(items.get(0));
            List<Integer> ids = new ArrayList<>();
            for(Gear item : items.subList(0, Math.min(items.size(), 1 + Supplies.ALTERNATIVES)))
                ids.add(item.getId());
            return new Supplies.Supply(Game.titleCase(items.get(0).getName()) + " (" + Game.titleCase(god) + " item)",
                ids, 1);
        }
    }
}
