package com.bestgearsetup.live;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.bestgearsetup.data.Summary;
import java.util.HashMap;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;

public class LiveRaidTest
{
	private Client client(Map<Integer, Integer> bits)
	{
		Client client = mock(Client.class);
		when(client.getVarbitValue(anyInt())).thenAnswer(i -> bits.getOrDefault(i.<Integer>getArgument(0), 0));
		return client;
	}

	@Test public void nonRaidTargetsReadNothing()
	{
		Summary target = new Summary(); target.setName("turoth");
		LiveRaid live = LiveRaid.read(client(new HashMap<>()), target);
		assertFalse(live.raidDetected);
		assertTrue(live.values.isEmpty());
	}

	@Test public void countOccupiedPartySlotsIncludingTheLastSlotAfterGaps()
	{
		Summary target = new Summary();
		target.setName("Sotetseg (entry mode)");
		target.setAttributes(java.util.List.of("theatre of blood"));
		var tob = Map.of(VarbitID.TOB_CLIENT_PARTYSTATUS, 1, VarbitID.TOB_CLIENT_P0, 1, VarbitID.TOB_CLIENT_P4, 2);
		assertEquals(2, LiveRaid.read(client(tob), target).values.get("raidPartySize"));

		target.setName("Kephri");
		target.setAttributes(java.util.List.of("tombs of amascut"));
		var toa = Map.of(VarbitID.TOA_CLIENT_PARTYSTATUS, 1, VarbitID.TOA_CLIENT_P2, 1, VarbitID.TOA_CLIENT_P7, 2);
		assertEquals(2, LiveRaid.read(client(toa), target).values.get("raidPartySize"));
		var empty = Map.of(VarbitID.TOA_CLIENT_PARTYSTATUS, 1, VarbitID.TOA_CLIENT_RAID_LEVEL, 250);
		assertTrue(LiveRaid.read(client(empty), target).values.isEmpty());
	}

	@Test public void toaInputsRequireActivePartyAndFollowSelectedBossPath()
	{
		Summary target = new Summary(); target.setName("kephri");
		target.setAttributes(java.util.Collections.singletonList("tombs of amascut"));
		Map<Integer,Integer> bits = new HashMap<>();
		bits.put(VarbitID.TOA_CLIENT_PARTYSTATUS,2); bits.put(VarbitID.TOA_CLIENT_P0,1); bits.put(VarbitID.TOA_CLIENT_P1,2);
		bits.put(VarbitID.TOA_CLIENT_RAID_LEVEL,350); bits.put(VarbitID.TOA_CLIENT_SCABARAS_LEVEL,3);
		LiveRaid live = LiveRaid.read(client(bits), target);
		assertTrue(live.raidDetected); assertEquals(2,live.values.get("raidPartySize"));
		assertEquals(350,live.values.get("toaRaidLevel")); assertEquals(3,live.values.get("toaPathLevel"));
		bits.clear(); live = LiveRaid.read(client(bits), target);
		assertFalse(live.raidDetected); assertTrue(live.values.isEmpty());
	}
}
