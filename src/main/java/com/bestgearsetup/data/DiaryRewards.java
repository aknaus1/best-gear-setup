package com.bestgearsetup.data;

import java.util.*;
import net.runelite.client.game.ItemVariationMapping;

/** Diary tiers share RuneLite variation families, but each tier needs its own unlock. */
public final class DiaryRewards {

private static final Set<Integer> FAMILIES=new HashSet<>();

static {
	Names.rows("elite diary rewards").forEach(id -> FAMILIES.add(ItemVariationMapping.map(id.getAsInt())));
}

private DiaryRewards(){}

/** Whether ownership of this exact tier is required as evidence of the account's unlock. */
public static boolean isReward(int id){return FAMILIES.contains(ItemVariationMapping.map(id));}
}
