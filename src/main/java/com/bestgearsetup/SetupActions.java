package com.bestgearsetup;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.bestgearsetup.supplies.Supplies;
import java.util.*;

/** Reads and edits available to the common equipment view. */
public interface SetupActions {
    // Data for the displayed setup, including live ownership in equipment markers.
    Game getGameData();
    boolean isManual(int id);
    Set<Integer> getExcluded();
    boolean owns(Gear item);
    boolean wears(Gear item);
    Set<String> itemLocations(Gear item);
    long heldQuantity(Gear item);
    long price(Gear item);
    String shopCurrency(Gear item);
    boolean shopPriced(Gear item);

    /** Schedule a what-if recalculation outside Swing. */
    void offThread(Runnable work, Runnable dropped);

    /** The single-setup bank view follows the selection. A fight owns its whole layout separately. */
    void setBankHighlightedSetup(Setup setup, List<Potion> potions, List<Supplies.Supply> supplies);
    boolean isSunfireRunes();
    int getKillsPerTrip();
    List<Supplies.Supply> tripSupplies(Setup setup, SearchResults results, List<Potion> potions);

    // The adapter owns persistence and any cross-plugin requests.
    void setSpellRule(String name, SpellRule rule);
    void setLock(Slot slot, Lock lock);
    void chooseLockItem(Slot slot);
    void setExcluded(int itemId, boolean excluded);
    void setExcluded(Collection<Integer> itemIds, boolean excluded);
    void setPrayerExcluded(String name, boolean excluded);
    void setManualOwned(int itemId, boolean owned);
    boolean fieldGuideActive();
    void lookUpInFieldGuide(int itemId);
    void setConfig(String key, Object value);
}
