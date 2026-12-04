package com.bestgearsetup.account;

import com.bestgearsetup.calc.Antifire;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.Potion;
import java.util.*;
import java.util.function.Predicate;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemVariationMapping;

/**
 * Which stat boosts (potions, hearts) a search may assume when the potion choice is "best".
 * Owned items only uses boosts the player owns (Inventory + equipped only, those carried); Owned + budget adds anything tradeable (boosts are
 * not counted against the budget); Best in slot assumes every boost. Any dose counts as owning a
 * potion, and a divine potion counts as its ordinary version. Raid supplies (overloads, smelling salts) are handed
 * out inside the raid, so they need no ownership. Excluded items leave any of them out.
 */
public final class BoostAccess
{
	/** Divine variants, keyed by the ordinary potion's 4-dose id in the bundled potion table. */
	private static final Map<Integer, Integer> DIVINE = Map.of(ItemID._4DOSE2COMBAT, ItemID._4DOSEDIVINECOMBAT,
		ItemID._4DOSE2ATTACK, ItemID._4DOSEDIVINEATTACK,
		ItemID._4DOSE2STRENGTH, ItemID._4DOSEDIVINESTRENGTH,
		ItemID._4DOSERANGERSPOTION, ItemID._4DOSEDIVINERANGE,
		ItemID._4DOSE1MAGIC, ItemID._4DOSEDIVINEMAGIC,
		ItemID._4DOSEBATTLEMAGE, ItemID._4DOSEDIVINEBATTLEMAGE,
		ItemID._4DOSEBASTION, ItemID._4DOSEDIVINEBASTION);
	/**
	 * Potions that give the same boost, keyed like {@link #DIVINE}: a (super) combat potion is an attack and a
	 * strength potion in one.
	 */
	private static final Map<Integer, List<Integer>> SAME_BOOST = Map.of(
		ItemID._4DOSE2ATTACK, List.of(ItemID._4DOSE2COMBAT),
		ItemID._4DOSE2STRENGTH, List.of(ItemID._4DOSE2COMBAT),
		ItemID._4DOSE2COMBAT, List.of(ItemID._4DOSE2ATTACK, ItemID._4DOSE2STRENGTH),
		ItemID._4DOSE1ATTACK, List.of(ItemID._4DOSECOMBAT),
		ItemID.STRENGTH4, List.of(ItemID._4DOSECOMBAT),
		ItemID._4DOSECOMBAT, List.of(ItemID._4DOSE1ATTACK, ItemID.STRENGTH4));
	/** Boosts that cannot be bought. */
	private static final Set<Integer> UNTRADEABLE = Set.of(ItemID.IMBUED_HEART, ItemID.SATURATED_HEART);

	private BoostAccess()
	{
	}

	/** @param owned owned item ids, expanded so that any dose of a potion includes its 4-dose id */
	public static Predicate<Potion> allowed(SearchMode mode, Set<Integer> owned)
	{
		switch (mode)
		{
			case OWNED_ONLY:
			case INVENTORY_ONLY:
				return p -> p.isRaidSupply() || owns(p, owned);
			case BUDGET:
				return p -> p.isRaidSupply() || !UNTRADEABLE.contains(p.getId()) || owns(p, owned);
			default:
				return p -> true;
		}
	}

	/**
	 * The strongest antifire not in {@code excluded}: owned (either version, extended or not) when the search only
	 * uses owned items, otherwise bought. With none owned an owned-items search still assumes the ordinary potion,
	 * as a dragon fight without one has no setup at all.
	 */
	public static Antifire antifire(SearchMode mode, Set<Integer> owned, Set<Integer> excluded)
	{
		boolean buys = mode == SearchMode.BUDGET || mode == SearchMode.UNLIMITED;
		for (Antifire potion : new Antifire[]{Antifire.SUPER, Antifire.REGULAR})
			if (!excluded.contains(potion.getItemId()) && (buys || owned.contains(potion.getItemId())
				|| owned.contains(potion.getExtendedId())))
				return potion;
		return excluded.contains(Antifire.REGULAR.getItemId()) ? Antifire.NONE : Antifire.REGULAR;
	}

	/**
	 * For finding the boost in the bank: the potion's 4-dose id first, then its other doses, its divine version and
	 * potions giving the same boost (super combat for super attack, and the reverse).
	 */
	public static Set<Integer> itemIds(Potion potion)
	{
		Set<Integer> ids = new LinkedHashSet<>();
		addDoses(ids, potion.getId());
		for (int same : SAME_BOOST.getOrDefault(potion.getId(), Collections.emptyList()))
		{
			addDoses(ids, same);
		}
		return ids;
	}

	/** The potion giving both boosts, e.g. super combat for super attack and super strength; null when none does. */
	public static Integer combined(int potion, int other)
	{
		List<Integer> covers = SAME_BOOST.getOrDefault(other, Collections.emptyList());
		for (int same : SAME_BOOST.getOrDefault(potion, Collections.emptyList()))
			if (covers.contains(same))
				return same;
		return null;
	}

	private static void addDoses(Set<Integer> ids, int potion)
	{
		addFamily(ids, potion);
		Integer divine = DIVINE.get(potion);
		if (divine != null)
		{
			addFamily(ids, divine);
		}
	}

	/** Every dose of a potion, the 4-dose first and then the others highest first. */
	public static List<Integer> doseIds(int fourDose)
	{
		Set<Integer> ids = new LinkedHashSet<>();
		addFamily(ids, fourDose);
		return new ArrayList<>(ids);
	}

	/** The 4-dose id, then the other doses highest first: their ids rise as the dose falls, (3) to (1). */
	private static void addFamily(Set<Integer> ids, int fourDose)
	{
		ids.add(fourDose);
		// RuneLite's variation order is unspecified.
		ids.addAll(new TreeSet<>(ItemVariationMapping.getVariations(ItemVariationMapping.map(fourDose))));
	}

	static boolean owns(Potion potion, Set<Integer> owned)
	{
		Integer divine = DIVINE.get(potion.getId());
		return owned.contains(potion.getId()) || divine != null && owned.contains(divine);
	}
}
