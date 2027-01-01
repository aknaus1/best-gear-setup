package com.bestgearsetup.account;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.EnumComposition;
import net.runelite.api.EnumID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.ScriptID;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;

/**
 * Reads the player's potion storage (bank potion store). Potion storage is not an item container; it is stored in
 * varps and exposed through client enums/scripts, the same way RuneLite's banktags plugin reads it.
 */
@Slf4j
@Singleton
@RequiredArgsConstructor(onConstructor_ = @Inject)
public class PotionStorageReader {

	private final Client client;
	private final ItemManager itemManager;

	private Potion[] potions;
	private Set<Integer> potionStoreVars;
	/** Dirty until rebuilt from current varps. */
	private boolean dirty = true;
	/** A rebuild has completed at least once for the current session. */
	private boolean known;

	public synchronized void reset() {
		potions = null;
		potionStoreVars = null;
		dirty = true;
		known = false;
	}

	/** Mark dirty so the next read rebuilds from game state. */
	public synchronized void invalidate() {
		dirty = true;
	}

	@Subscribe
	public void onVarbitChanged(VarbitChanged varbitChanged) {
		if (varbitChanged == null) {
			return;
		}
		int id = varbitChanged.getVarpId();
		synchronized (this) {
			if ((potionStoreVars != null && potionStoreVars.contains(id))
				|| id == VarPlayerID.POTIONSTORE_BASE_VAR_1
				|| id == VarPlayerID.POTIONSTORE_BASE_VAR_2
				|| id == VarPlayerID.POTIONSTORE_BASE_VAR_3
				|| id == VarPlayerID.POTIONSTORE_BASE_VAR_4
				|| id == VarPlayerID.POTIONSTORE_BASE_VAR_5
				|| id == VarPlayerID.POTIONSTORE_BASE_VAR_6
				|| id == VarPlayerID.POTIONSTORE_VIALS) {
				dirty = true;
			}
		}
	}

	/** Rebuild if needed and return canonical item ids to withdrawable potion quantity. */
	public synchronized Map<Integer, Long> snapshot() {
		rebuildIfNeeded();
		if (!known || potions == null) {
			return Collections.emptyMap();
		}
		Map<Integer, Long> out = new HashMap<>();
		for (Potion potion : potions) {
			if (potion == null || potion.itemId <= 0 || potion.withdrawDoses <= 0 || potion.doses <= 0) {
				continue;
			}
			long qty = (long) potion.doses / (long) potion.withdrawDoses;
			if (qty <= 0) {
				continue;
			}
			int canonical = itemManager.canonicalize(potion.itemId);
			if (canonical <= 0) {
				canonical = potion.itemId;
			}
			out.merge(canonical, qty, Long::sum);
		}
		int vials = Math.max(0, client.getVarpValue(VarPlayerID.POTIONSTORE_VIALS));
		if (vials > 0) {
			int canonical = itemManager.canonicalize(ItemID.VIAL_EMPTY);
			if (canonical <= 0) {
				canonical = ItemID.VIAL_EMPTY;
			}
			out.merge(canonical, (long) vials, Long::sum);
		}
		return out;
	}

	public synchronized boolean isKnown() {
		rebuildIfNeeded();
		return known;
	}

	private void rebuildIfNeeded() {
		if (!dirty && known) {
			return;
		}
		try {
			rebuildPotions();
			dirty = false;
			known = true;
		} catch (RuntimeException ex) {
			// Client enums/scripts may be unavailable during startup/login transitions.
			log.debug("Unable to read potion storage", ex);
			dirty = false; // avoid spamming every tick; next varp change or manual invalidate will retry
		}
	}

	private void rebuildPotions() {
		EnumComposition potionStorePotions = client.getEnum(EnumID.POTIONSTORE_POTIONS);
		EnumComposition potionStoreUnfinishedPotions = client.getEnum(EnumID.POTIONSTORE_UNFINISHED_POTIONS);
		if (potionStorePotions == null || potionStoreUnfinishedPotions == null) {
			throw new IllegalStateException("Potion store enums unavailable");
		}

		int size = potionStorePotions.size() + potionStoreUnfinishedPotions.size();
		Potion[] next = new Potion[size];
		int potionsIdx = 0;
		for (EnumComposition e : new EnumComposition[]{potionStorePotions, potionStoreUnfinishedPotions}) {
			for (int potionEnumId : e.getIntVals()) {
				EnumComposition potionEnum = client.getEnum(potionEnumId);
				if (potionEnum == null) {
					++potionsIdx;
					continue;
				}
				client.runScript(ScriptID.POTIONSTORE_DOSES, potionEnumId);
				int[] intStack = client.getIntStack();
				int doses = (intStack != null && intStack.length > 0) ? intStack[0] : 0;
				client.runScript(ScriptID.POTIONSTORE_WITHDRAW_DOSES, potionEnumId);
				intStack = client.getIntStack();
				int withdrawDoses = (intStack != null && intStack.length > 0) ? intStack[0] : 0;

				if (doses > 0 && withdrawDoses > 0) {
					Potion p = new Potion();
					p.itemId = potionEnum.getIntValue(withdrawDoses);
					p.doses = doses;
					p.withdrawDoses = withdrawDoses;
					next[potionsIdx] = p;
				}
				++potionsIdx;
			}
		}
		potions = next;
		if (potionStoreVars == null) {
			potionStoreVars = new HashSet<>();
		}
	}

	private static final class Potion {
		private int itemId;
		private int doses;
		private int withdrawDoses;
	}
}
