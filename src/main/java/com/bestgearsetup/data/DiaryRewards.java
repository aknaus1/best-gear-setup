package com.bestgearsetup.data;

import java.util.*;
import net.runelite.client.game.ItemVariationMapping;
import static net.runelite.api.gameval.ItemID.*;

/** Diary tiers share RuneLite variation families, but each tier needs its own unlock. */
public final class DiaryRewards {
    private static final Set<Integer> FAMILIES = new HashSet<>();

    static {
        for(int id : Arrays.asList(ZEAH_BLESSING_ELITE, ATJUN_GLOVES_ELITE,
            VARROCK_ARMOUR_ELITE, WILDERNESS_SWORD_ELITE, MORYTANIA_LEGS_ELITE,
            FALADOR_SHIELD_ELITE, ARDY_CAPE_ELITE, LUMBRIDGE_RING_ELITE,
            FREMENNIK_BOOTS_ELITE, DESERT_AMULET_ELITE, SEERS_HEADBAND_ELITE,
            WESTERN_BANNER_ELITE))
            FAMILIES.add(ItemVariationMapping.map(id));
    }

    private DiaryRewards(){}

    /** Whether ownership of this exact tier is required as evidence of the account's unlock. */
    public static boolean isReward(int id){ return FAMILIES.contains(ItemVariationMapping.map(id)); }
}
