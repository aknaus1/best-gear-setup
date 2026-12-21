package com.bestgearsetup.data;

import lombok.Data;

/**
 * An offensive prayer entry from the bundled data. {@code boost} is the accuracy
 * (or level) boost in percent; {@code strengthBoost} is the damage boost for ranged and magic.
 */
@Data
public class Prayer {
    private String name, prayerbook;
    private double boost, strengthBoost;
    private int prayerLevel = 1, defenceLevel = 1;

    @Override public String toString(){ return Game.titleCase(name == null ? "" : name); }
}
