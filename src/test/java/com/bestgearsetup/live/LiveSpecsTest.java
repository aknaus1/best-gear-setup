package com.bestgearsetup.live;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.bestgearsetup.Options;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.IndexedObjectSet;
import net.runelite.api.NPC;
import net.runelite.api.ScriptID;
import net.runelite.api.WorldView;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.specialcounter.SpecialCounterUpdate;
import net.runelite.client.plugins.specialcounter.SpecialWeapon;
import org.junit.Test;

public class LiveSpecsTest
{
	@Test public void weaponTableMatchesTheSpecialAttackCounter()
	{
		// Party updates map by name, and own specs by item: both must stay in step with the Special Attack Counter.
		for (SpecWeapon weapon : SpecWeapon.values())
		{
			SpecialWeapon counter = SpecialWeapon.valueOf(weapon.name());
			for (int item : counter.getItemID())
			{
				assertSame(weapon, SpecWeapon.byItem(item));
			}
			for (int distance = 1; distance <= 10; distance++)
			{
				assertEquals(weapon.name(), counter.getHitDelay(distance), weapon.hitDelay(distance));
			}
			assertEquals(weapon.name(), counter.isDamage(), weapon.damage);
		}
		assertArrayEquals(new int[]{ItemID.BGS, ItemID.BGSG}, SpecialWeapon.BANDOS_GODSWORD.getItemID());
		assertNull(SpecWeapon.byName("DARKLIGHT"));
	}

	@Test public void landedAmountsFollowEachSetting()
	{
		assertEquals(1, SpecWeapon.DRAGON_WARHAMMER.amount(45, null));
		assertEquals(0, SpecWeapon.DRAGON_WARHAMMER.amount(0, null));
		assertEquals(37, SpecWeapon.BANDOS_GODSWORD.amount(37, null));
		assertEquals(2, SpecWeapon.TONALZTICS_OF_RALOS.amount(2, null));
	}

	@Test public void catalogueVariantsMatchTheLiveNpcName()
	{
		assertTrue(LiveSpecs.sameTarget("verzik vitur", "verzik vitur (phase 2)"));
		assertTrue(LiveSpecs.sameTarget("xarpus", "xarpus"));
		assertFalse(LiveSpecs.sameTarget("verzik", "verzik vitur (phase 2)"));
	}

	@Test public void aMissDrainsTenOnlyWithinTektonsSixForms()
	{
		NPC npc = mock(NPC.class);
		assertEquals(5, NpcID.RAIDS_TEKTON_HAMMERING - NpcID.RAIDS_TEKTON_WAITING);
		for (int form = -1; form <= 6; form++)
		{
			when(npc.getId()).thenReturn(NpcID.RAIDS_TEKTON_WAITING + form);
			assertEquals(form >= 0 && form < 6 ? 10 : 0, SpecWeapon.BANDOS_GODSWORD.amount(0, npc));
		}
	}

	@Test public void mazeDiscardsPartyDrainsAndIgnoresLateHitsOnInactiveForms()
	{
		int[][] forms = {
			{NpcID.TOB_SOTETSEG_COMBAT_STORY, NpcID.TOB_SOTETSEG_NONCOMBAT_STORY},
			{NpcID.TOB_SOTETSEG_COMBAT, NpcID.TOB_SOTETSEG_NONCOMBAT},
			{NpcID.TOB_SOTETSEG_COMBAT_HARD, NpcID.TOB_SOTETSEG_NONCOMBAT_HARD}
		};
		for (int[] mode : forms)
		{
			NPC boss = mock(NPC.class);
			when(boss.getIndex()).thenReturn(7);
			when(boss.getName()).thenReturn("Sotetseg");
			when(boss.getId()).thenReturn(mode[0]);
			Options config = mock(Options.class);
			when(config.autoSpecs()).thenReturn(true);
			List<String> changes = new ArrayList<>();
			LiveSpecs specs = new LiveSpecs(clientWith(boss), mock(ClientThread.class), config, changes::add);
			specs.partySpec(7, "BANDOS_GODSWORD", 34);
			specs.onScriptPostFired(new ScriptPostFired(ScriptID.BANKMAIN_FINISHBUILDING));
			assertEquals(34, specs.drains(7).get("specBgsDamage"));
			when(boss.getId()).thenReturn(mode[1]);
			specs.onScriptPostFired(new ScriptPostFired(ScriptID.TOB_HUD_SOTETSEG_FADE));
			specs.onScriptPostFired(new ScriptPostFired(ScriptID.TOB_HUD_SOTETSEG_FADE));
			specs.partySpec(7, "BANDOS_GODSWORD", 12);
			assertEquals(List.of("sotetseg", "sotetseg"), changes);
			assertTrue(specs.drains(7).isEmpty());
			assertEquals(0, specs.overrides("Sotetseg (hard mode)").get("specBgsDamage"));
			when(boss.getId()).thenReturn(mode[0]);
			specs.partySpec(7, "BANDOS_GODSWORD", 9);
			assertEquals(9, specs.drains(7).get("specBgsDamage"));
			specs.onNpcDespawned(new NpcDespawned(boss));
			assertTrue(specs.overrides("Sotetseg").isEmpty());
		}
	}

	@SuppressWarnings("unchecked")
	private static Client clientWith(NPC boss)
	{
		IndexedObjectSet<NPC> npcs = mock(IndexedObjectSet.class);
		when(npcs.byIndex(7)).thenReturn(boss);
		WorldView view = mock(WorldView.class);
		when(view.npcs()).thenReturn((IndexedObjectSet) npcs);
		Client client = mock(Client.class);
		when(client.getTopLevelWorldView()).thenReturn(view);
		when(client.getWorld()).thenReturn(330);
		return client;
	}

	@Test public void partySpecsOverrideSearchesOfTheTargetUntilItDies()
	{
		NPC boss = mock(NPC.class);
		when(boss.getIndex()).thenReturn(7);
		when(boss.getName()).thenReturn("Verzik Vitur");
		Client client = clientWith(boss);
		ClientThread thread = mock(ClientThread.class);
		doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; }).when(thread).invoke(any(Runnable.class));
		PartyService party = mock(PartyService.class);
		PartyMember local = mock(PartyMember.class);
		when(local.getMemberId()).thenReturn(1L);
		when(party.getLocalMember()).thenReturn(local);
		Options config = mock(Options.class);
		when(config.autoSpecs()).thenReturn(true);
		List<String> changes = new ArrayList<>();

		LiveSpecs specs = new LiveSpecs(client, thread, config, changes::add);
		PartySpecs bridge = new PartySpecs(client, thread, party, specs);
		bridge.onSpecialCounterUpdate(update(SpecialWeapon.BANDOS_GODSWORD, 40, 2));
		bridge.onSpecialCounterUpdate(update(SpecialWeapon.DRAGON_WARHAMMER, 31, 2));
		bridge.onSpecialCounterUpdate(update(SpecialWeapon.DRAGON_WARHAMMER, 0, 2));
		// Unmodelled weapons and the player's own echoed updates are ignored.
		bridge.onSpecialCounterUpdate(update(SpecialWeapon.DARKLIGHT, 1, 2));
		bridge.onSpecialCounterUpdate(update(SpecialWeapon.DRAGON_WARHAMMER, 31, 1));
		specs.onScriptPostFired(new ScriptPostFired(ScriptID.TOB_HUD_SOTETSEG_FADE));
		Map<String, Object> values = specs.overrides("verzik vitur (phase 2)");
		assertSame(values, specs.drains(7));
		assertTrue(specs.drains(8).isEmpty());
		assertThrows(UnsupportedOperationException.class, values::clear);
		assertEquals(1, values.get("specDwh"));
		assertEquals(40, values.get("specBgsDamage"));
		assertEquals(0, values.get("specElderMaul"));
		assertTrue(specs.overrides("xarpus").isEmpty());
		assertEquals(Arrays.asList("verzik vitur", "verzik vitur", "verzik vitur"), changes);

		NpcDespawned died = mock(NpcDespawned.class);
		when(died.getNpc()).thenReturn(boss);
		specs.onNpcDespawned(died);
		assertTrue(specs.overrides("verzik vitur (phase 2)").isEmpty());
		assertTrue(specs.drains(7).isEmpty());
		assertEquals(4, changes.size());
		bridge.onSpecialCounterUpdate(update(SpecialWeapon.DRAGON_WARHAMMER, 45, 2));
		assertEquals(0, specs.drains(7).get("specBgsDamage"));
		assertEquals(40, values.get("specBgsDamage"));
		specs.onRuneScapeProfileChanged(new RuneScapeProfileChanged("old", "new"));
		assertTrue(specs.drains(7).isEmpty());
	}

	private static SpecialCounterUpdate update(SpecialWeapon weapon, int hit, long member)
	{
		SpecialCounterUpdate update = new SpecialCounterUpdate(7, weapon, hit, 330, 99);
		update.setMemberId(member);
		return update;
	}
}
