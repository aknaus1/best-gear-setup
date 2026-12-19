package com.bestgearsetup.data;

import com.google.common.base.Suppliers;
import com.google.gson.*;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import java.util.function.Supplier;
import net.runelite.client.game.ItemVariationMapping;

/** Ownership identities are separate from RuneLite's resale and broad cosmetic families. */
public final class OwnershipRules
{
	/** RuneLite's injected Gson: plugins may not create their own (Plugin Hub disallowed API). */
	private static volatile Gson gson;
	/** Entries whose variants are charge counts or other providers of the same earned imbue. */
	private static final Names.NameList CHARGE_STATES = Names.list("ownership charge states");
	/** Earned imbues and upgrades, which buying the tradable base doesn't give. */
	private static final Names.NameList EARNED = Names.list("earned upgrades");
	/** Exact ids of earned versions whose base is bought, such as raid ornaments. */
	private static final Names.NameList EARNED_IDS = Names.list("earned item ids");
	private static final Supplier<Rules> RULES = Suppliers.memoize(Rules::new);

	/** Built once from the bundled catalogue, on first use rather than at class load, so it can use the client's Gson. */
	private static final class Rules
	{
		private final Map<Integer, Integer> states = new HashMap<>();
		private final Set<Integer> equipmentFamilies = new HashSet<>();
		private final Set<Integer> earned = new HashSet<>();
		private final Map<Integer, Integer> bases = new HashMap<>();

		Rules()
		{
			try
			{
				// The cached catalogue the plugin also loads: no second parse, monster list or deep copy.
				Game data = catalogue().getEquipment();
				for (Gear item : data.allItems())
				{
					equipmentFamilies.add(ItemVariationMapping.map(item.getId()));
					for (int variant : item.getVariants())
					{
						equipmentFamilies.add(ItemVariationMapping.map(variant));
					}
					if (CHARGE_STATES.matches(item.getName()))
					{
						states.put(item.getId(), item.getId());
						for (int variant : item.getVariants())
						{
							states.put(variant, item.getId());
						}
					}
					if (EARNED.matches(item.getName()))
					{
						earned.add(item.getId());
						earned.addAll(item.getVariants());
					}
				}
			}
			catch (IOException e)
			{
				throw new UncheckedIOException(e);
			}
			// Reviewed charge states sharing their base's identity; ornament blowpipes keep their own.
			for (JsonElement row : Names.rows("ownership charge groups"))
			{
				JsonArray ids = row.getAsJsonArray();
				int base = ids.get(0).getAsInt();
				for (JsonElement id : ids)
				{
					states.put(id.getAsInt(), base);
				}
			}
			for (JsonElement row : Names.rows("earned upgrade bases"))
			{
				JsonArray ids = row.getAsJsonArray();
				bases.put(ids.get(0).getAsInt(), ids.get(1).getAsInt());
			}
		}
	}

	private OwnershipRules()
	{
	}

	/** Give the rules the client's Gson; the plugin calls this before anything can query them. */
	public static void init(Gson clientGson)
	{
		gson = clientGson;
	}

	/** Build the rules on a background thread before UI or client-thread code first queries them. */
	public static void load()
	{
		RULES.get();
	}

	/** The cached catalogue the plugin also loads: no second parse, monster list or deep copy. */
	private static WikiData catalogue() throws IOException
	{
		WikiData loaded = WikiData.loaded();
		if (loaded != null)
		{
			return loaded;
		}
		Gson client = gson;
		if (client == null)
		{
			throw new IllegalStateException("OwnershipRules.init must be given the client's Gson first");
		}
		return WikiData.get(client);
	}

	/** Only reviewed charge states and identical earned tiers share ownership; unknown gear stays exact. */
	public static boolean equivalent(int first, int second)
	{
		return first == second || identity(first) == identity(second);
	}

	/** Acquisition identity for gear; non-equipment such as potion doses keeps its RuneLite family. */
	static int identity(int id)
	{
		if (DiaryRewards.isReward(id))
		{
			return id;
		}
		Integer state = RULES.get().states.get(id);
		if (state != null)
		{
			return state;
		}
		int base = ItemVariationMapping.map(id);
		return RULES.get().equipmentFamilies.contains(base) ? id : base;
	}

	/**
	 * The earned item an earned upgrade is made from with bought parts (the dragon defender for an Avernic defender),
	 * or 0 if owning nothing short of the upgrade itself makes it obtainable.
	 */
	public static int upgradeBase(int id)
	{
		return RULES.get().bases.getOrDefault(id, 0);
	}

	/** Earned imbues cannot be acquired just by buying the tradable base in a budget search. */
	public static boolean requiresOwnership(int id)
	{
		return DiaryRewards.isReward(id) || RULES.get().earned.contains(id) || EARNED_IDS.matches(String.valueOf(id));
	}
}
