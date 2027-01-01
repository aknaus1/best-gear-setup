package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Summary;
import com.bestgearsetup.live.LiveRaid;
import com.bestgearsetup.live.LiveSpecs;
import com.bestgearsetup.ui.Sidebar;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginMessage;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.gameval.VarPlayerID;
import org.junit.Test;

public class ActiveEncounterTest
{
	@Test
	public void raidRefreshesOnLandedSpecsAndClearWithoutSearchingAgain() throws Exception
	{
		Fixture f = new Fixture();
		var offers = f.raid();
		NPC boss = f.npc(200, "Boss");
		when(boss.getIndex()).thenReturn(7);
		f.engage(boss);
		assertEquals(Map.of(), offers.get(0).get("drains"));
		assertEquals(false, offers.get(0).get("refresh"));
		f.hammer(boss, 20);
		f.hammer(boss, 0);
		f.hammer(boss, 32);
		assertEquals(3, offers.size());
		assertEquals(true, offers.get(1).get("refresh"));
		assertEquals(200, offers.get(1).get("npcId"));
		assertEquals(1, ((Map<?, ?>) offers.get(1).get("drains")).get("specDwh"));
		assertEquals(2, ((Map<?, ?>) offers.get(2).get("drains")).get("specDwh"));
		when(f.client.getTickCount()).thenReturn(30);
		f.tick();
		assertEquals(3, offers.size());
		f.plugin.liveSpecs.onNpcDespawned(new NpcDespawned(boss));
		f.tick();
		assertEquals(4, offers.size());
		assertEquals(true, offers.get(3).get("refresh"));
		assertEquals(Map.of(), offers.get(3).get("drains"));
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
	}

	@Test
	public void eachSotetsegMazeClearsTheHostedPlanAndPendingSpecial() throws Exception
	{
		for (int id : new int[]{NpcID.TOB_SOTETSEG_COMBAT_STORY, NpcID.TOB_SOTETSEG_COMBAT, NpcID.TOB_SOTETSEG_COMBAT_HARD})
		{
			Fixture f = new Fixture(monster(id, "sotetseg"));
			var offers = f.raid();
			NPC boss = f.npc(id, "Sotetseg");
			when(boss.getIndex()).thenReturn(7);
			f.engage(boss);
			for (int maze = 0; maze < 2; maze++)
			{
				f.hammer(boss, 19);
				assertEquals(1, ((Map<?, ?>) offers.get(offers.size() - 1).get("drains")).get("specDwh"));
				int before = offers.size();
				// The script can run before the pending hitsplat resolves, without an NPC despawn.
				f.startSpecial(boss);
				f.plugin.liveSpecs.onScriptPostFired(new ScriptPostFired(ScriptID.TOB_HUD_SOTETSEG_FADE));
				f.finishSpecial(boss, 25);
				assertEquals(before + 1, offers.size());
				assertEquals(true, offers.get(before).get("refresh"));
				assertEquals(id, offers.get(before).get("npcId"));
				assertEquals(Map.of(), offers.get(before).get("drains"));
				assertEquals(0, f.plugin.liveSpecs.overrides("Sotetseg").get("specDwh"));
			}
			verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		}
	}

	@Test
	public void tonalzticsUseOnlyTheLastTwoHitsAndDoNotCarryThemToTheNextSpecial() throws Exception
	{
		Fixture f = new Fixture();
		f.raid();
		NPC boss = f.npc(200, "Boss");
		when(boss.getIndex()).thenReturn(7);
		ItemContainer worn = f.client.getItemContainer(net.runelite.api.gameval.InventoryID.WORN);
		when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx()))
			.thenReturn(new Item(net.runelite.api.gameval.ItemID.TONALZTICS_OF_RALOS_CHARGED, 1));
		f.startSpecial(boss);
		f.finishSpecial(boss, 7, 0, 21);
		assertEquals(1, f.plugin.liveSpecs.drains(7).get("specTonalztics"));
		f.startSpecial(boss);
		f.finishSpecial(boss, 21);
		assertEquals(1, f.plugin.liveSpecs.drains(7).get("specTonalztics"));
		f.startSpecial(boss);
		f.finishSpecial(boss, 17, 14);
		assertEquals(3, f.plugin.liveSpecs.drains(7).get("specTonalztics"));
	}

	@Test
	public void liveLookupsAreScopedByIndexEvenWithFollowingOff() throws Exception
	{
		Fixture f = new Fixture();
		var offers = f.raid();
		f.following = false;
		f.plugin.clientToolbar = mock(ClientToolbar.class);
		NPC boss = f.npc(200, "Boss");
		NPC other = f.npc(200, "Boss");
		when(boss.getIndex()).thenReturn(7);
		when(other.getIndex()).thenReturn(9);
		f.hammer(boss, 20);
		f.bestSetup(other);
		f.bestSetup(boss);
		assertEquals(Map.of(), offers.get(0).get("drains"));
		assertEquals(1, ((Map<?, ?>) offers.get(1).get("drains")).get("specDwh"));
		f.autoSpecs = false;
		ConfigChanged change = new ConfigChanged();
		change.setGroup(Options.GROUP);
		change.setKey("autoSpecs");
		f.plugin.liveSpecs.onConfigChanged(change);
		f.tick();
		assertEquals(true, offers.get(2).get("refresh"));
		assertEquals(Map.of(), offers.get(2).get("drains"));
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
	}

	@Test
	public void temporaryInvulnerabilityDoesNotReplaceTheActiveSetup() throws Exception
	{
		var head = monster(14009, "the hueycoatl (head)");
		var shield = monster(14011, "the hueycoatl (shielded)");
		var f = new Fixture(head, shield);
		f.shown(head);
		NPC npc = f.npc(head.getId(), "The Hueycoatl");
		f.engage(npc);
		when(npc.getId()).thenReturn(shield.getId());
		f.tick();
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		f.plugin.clientToolbar = mock(ClientToolbar.class);
		f.bestSetup(npc);
		verify(f.plugin.panel).selectMonster(shield, true);
	}

	@Test
	public void weakenedZalcanoOffersBestSetupWithOnlyAMineAction() throws Exception
	{
		var target = monster(net.runelite.api.gameval.NpcID.ZALCANO_WEAK, "zalcano (weakened)");
		Fixture f = new Fixture(target);
		f.plugin.clientToolbar = mock(ClientToolbar.class);
		var npc = f.npc(target.getId(), "Zalcano");
		when(npc.getTransformedComposition().getActions()).thenReturn(new String[]{"Mine"});
		f.bestSetup(npc);
		verify(f.plugin.panel).selectMonster(target, true);
	}

	@Test
	public void visibleFightGetsFirstChoiceEvenForTheOriginalLiveTarget() throws Exception
	{
		Summary add = monster(201, "add");
		Fixture f = new Fixture(monster(200, "boss"), monster(200, "other form"), add);
		f.plugin.eventBus = mock(EventBus.class);
		List<List<?>> offered = new ArrayList<>();
		doAnswer(call ->
		{
			PluginMessage message = call.getArgument(0);
			if ("encounter".equals(message.getName()) && "fight".equals(message.getNamespace()))
			{
				List<?> names = (List<?>) message.getData().get("monsters");
				offered.add(names);
				((AtomicBoolean) message.getData().get("handled")).set(names.contains("other form"));
			}
			return null;
		}).when(f.plugin.eventBus).post(any(PluginMessage.class));
		f.showFight();
		f.shown(f.boss);
		f.engage(f.npc(200, "Boss"));
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		f.engage(f.npc(201, "Add"));
		verify(f.plugin.panel).selectMonster(add, true);
		assertEquals(List.of(List.of("boss", "other form"), List.of("add")), offered);
	}

	@Test
	public void visiblePlanGetsEachFormAndCoresWithoutCatalogEntries() throws Exception
	{
		Summary akkha = monster(11790, "akkha");
		Fixture f = new Fixture(akkha);
		f.plugin.eventBus = mock(EventBus.class);
		List<Object> ids = new ArrayList<>();
		doAnswer(call ->
		{
			PluginMessage message = call.getArgument(0);
			if ("encounter".equals(message.getName()))
			{
				ids.add(message.getData().get("npcId"));
				((AtomicBoolean) message.getData().get("handled")).set(true);
			}
			return null;
		}).when(f.plugin.eventBus).post(any(PluginMessage.class));
		f.showFight();
		NPC boss = f.npc(11790, "Akkha");
		f.engage(boss);
		when(boss.getId()).thenReturn(11791);
		f.tick();
		f.tick();
		f.engage(f.npc(11770, "Core"));
		f.plugin.clientToolbar = mock(ClientToolbar.class);
		f.bestSetup(f.npc(11771, "Core"));
		assertEquals(List.of(11790, 11791, 11770, 11771), ids);
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		verify(f.plugin.panel, never()).showError(any());
	}

	@Test
	public void olderFightKeepsTheSameLiveSearchWhenItIgnoresEncounters() throws Exception
	{
		Fixture f = new Fixture();
		f.plugin.eventBus = mock(EventBus.class);
		f.showFight();
		f.shown(f.boss);
		f.engage(f.npc(200, "Boss"));
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		f.engage(f.npc(201, "Add"));
		verify(f.plugin.panel).selectMonster(f.add, true);
	}

	@Test
	public void bestSetupKeepsIncludedTargetsEvenWithAutomaticFollowingOff() throws Exception
	{
		Fixture f = new Fixture();
		f.following = false;
		f.plugin.clientToolbar = mock(ClientToolbar.class);
		f.plugin.eventBus = mock(EventBus.class);
		doAnswer(call ->
		{
			PluginMessage message = call.getArgument(0);
			if ("encounter".equals(message.getName()))
			{
				((AtomicBoolean) message.getData().get("handled")).set(List.of("boss").equals(message.getData().get("monsters")));
			}
			return null;
		}).when(f.plugin.eventBus).post(any(PluginMessage.class));
		f.showFight();
		f.bestSetup(f.npc(200, "Boss"));
		verify(f.plugin.clientToolbar).openPanel(null);
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		f.bestSetup(f.npc(201, "Add"));
		verify(f.plugin.panel).selectMonster(f.add, true);
	}

	/** The Kalphite Queen's airborne form is its own monster, so changing into it searches again. */
	@Test
	public void searchesAFormListedAsItsOwnMonster() throws Exception
	{
		Summary crawling = monster(963, "kalphite queen (crawling)");
		Summary airborne = monster(965, "kalphite queen (airborne)");
		Fixture f = new Fixture(crawling, airborne);
		NPC queen = f.npc(963, "Kalphite Queen");
		f.engage(queen);
		verify(f.plugin.panel).selectMonster(crawling, true);
		f.shown(crawling);
		when(queen.getId()).thenReturn(965);
		f.tick();
		verify(f.plugin.panel).selectMonster(airborne, true);
	}

	/** Akkha's forms share one monster entry, so its shown results stand through the fight. */
	@Test
	public void formsOfOneMonsterKeepItsResults() throws Exception
	{
		Summary akkha = monster(11789, "akkha");
		Fixture f = new Fixture(akkha);
		NPC npc = f.npc(11789, "Akkha");
		f.engage(npc);
		verify(f.plugin.panel).selectMonster(akkha, true);
		f.shown(akkha);
		for (int form : new int[]{NpcID.AKKHA_RANGE, NpcID.AKKHA_MAGE, NpcID.AKKHA_ENRAGE})
		{
			when(npc.getId()).thenReturn(form);
			f.tick();
		}
		verify(f.plugin.panel, times(1)).selectMonster(akkha, true);
	}

	/** Results found at one raid level (or party size) are searched again once the live raid differs. */
	@Test
	public void aChangedLiveRaidSearchesTheShownTypeAgain() throws Exception
	{
		Summary kephri = monster(11719, "kephri");
		kephri.setAttributes(Collections.singletonList("tombs of amascut"));
		Fixture f = new Fixture(kephri);
		Map<Integer, Integer> bits = new HashMap<>();
		bits.put(VarbitID.TOA_CLIENT_PARTYSTATUS, 1);
		bits.put(VarbitID.TOA_CLIENT_P0, 1);
		bits.put(VarbitID.TOA_CLIENT_RAID_LEVEL, 300);
		when(f.client.getVarbitValue(anyInt())).thenAnswer(i -> bits.getOrDefault(i.<Integer>getArgument(0), 0));
		f.shown(kephri);
		f.plugin.searchedRaid = LiveRaid.read(f.client, kephri).key();
		f.engage(f.npc(11719, "Kephri"));
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		bits.put(VarbitID.TOA_CLIENT_RAID_LEVEL, 400);
		f.engage(f.npc(11719, "Kephri"));
		verify(f.plugin.panel).selectMonster(kephri, true);
	}

	@Test
	public void deathEndsTheEncounterAndUnattackableNpcsAreNotFollowed() throws Exception
	{
		Fixture f = new Fixture();
		NPC boss = f.npc(200, "Boss");
		f.engage(boss);
		when(boss.getHealthRatio()).thenReturn(0);
		f.tick();
		when(boss.getHealthRatio()).thenReturn(100);
		f.engage(boss);
		verify(f.plugin.panel, times(2)).selectMonster(f.boss, true);
		NPC pet = f.npc(201, "Add");
		when(pet.getTransformedComposition().getActions()).thenReturn(new String[]{"Talk-to"});
		f.engage(pet);
		verify(f.plugin.panel, never()).selectMonster(f.add, true);
	}

	private static Summary monster(int id, String name)
	{
		Summary monster = new Summary();
		monster.setId(id);
		monster.setName(name);
		return monster;
	}

	@Test
	public void followsEachNewTransformedIdOnceAndHonoursDisable() throws Exception
	{
		Fixture f = new Fixture();
		NPC npc = f.npc(200, "Boss");
		when(f.player.getInteracting()).thenReturn(npc);
		when(npc.getInteracting()).thenReturn(f.player);
		f.tick();
		f.tick();
		verify(f.plugin.panel, times(1)).selectMonster(f.boss, true);
		when(npc.getId()).thenReturn(201);
		f.tick();
		verify(f.plugin.panel).selectMonster(f.add, true);
		f.following = false;
		when(npc.getId()).thenReturn(200);
		f.tick();
		verify(f.plugin.panel, times(1)).selectMonster(f.boss, true);
	}

	@Test
	public void targetingOrStandingNearAnNpcIsNotCombat() throws Exception
	{
		Fixture f = new Fixture();
		NPC boss = f.npc(200, "Boss");
		when(f.player.getInteracting()).thenReturn(boss);
		f.tick();
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		f.plugin.onHitsplatApplied(f.hit(boss, false));
		f.tick();
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		f.plugin.onHitsplatApplied(f.hit(boss, true));
		f.tick();
		verify(f.plugin.panel).selectMonster(f.boss, true);
	}

	@Test
	public void ownHitsLeadAndTheTargetedNpcWinsAoeHits() throws Exception
	{
		Fixture f = new Fixture();
		NPC boss = f.npc(200, "Boss");
		NPC add = f.npc(201, "Add");
		f.plugin.onHitsplatApplied(f.hit(boss, true));
		f.plugin.onHitsplatApplied(f.hit(add, true));
		f.tick();
		verify(f.plugin.panel).selectMonster(f.boss, true);
		verify(f.plugin.panel, never()).selectMonster(f.add, true);
		when(f.player.getInteracting()).thenReturn(add);
		f.plugin.onHitsplatApplied(f.hit(add, true));
		f.tick();
		verify(f.plugin.panel).selectMonster(f.add, true);
	}

	@Test
	public void combatLapsesAfterIdleTicksAndOnDespawn() throws Exception
	{
		Fixture f = new Fixture();
		NPC boss = f.npc(200, "Boss");
		f.plugin.onHitsplatApplied(f.hit(boss, true));
		f.tick();
		when(f.client.getTickCount()).thenReturn(16);
		f.tick();
		verify(f.plugin.panel, times(1)).selectMonster(f.boss, true);
		when(f.client.getTickCount()).thenReturn(17);
		f.tick();
		f.plugin.onHitsplatApplied(f.hit(boss, true));
		f.tick();
		verify(f.plugin.panel, times(2)).selectMonster(f.boss, true);
		f.plugin.onNpcDespawned(new NpcDespawned(boss));
		f.tick();
		f.plugin.onHitsplatApplied(f.hit(boss, true));
		f.tick();
		verify(f.plugin.panel, times(3)).selectMonster(f.boss, true);
	}

	@Test
	public void anotherNpcOfTheShownTypeKeepsTheResults() throws Exception
	{
		Fixture f = new Fixture();
		// The boss's results are already shown, from a search of a live NPC.
		f.shown(f.boss);
		// Neither this NPC nor the next one with the same id, e.g. after a kill, searches again.
		for (int i = 0; i < 2; i++)
		{
			f.engage(f.npc(200, "Boss"));
		}
		verify(f.plugin.panel, never()).selectMonster(any(), anyBoolean());
		// A different monster does.
		f.engage(f.npc(201, "Add"));
		verify(f.plugin.panel).selectMonster(f.add, true);
	}

	@Test
	public void failedResultsAreSearchedAgain() throws Exception
	{
		Fixture f = new Fixture();
		f.plugin.lastSearched = f.boss;
		f.plugin.searchedLive = true;
		f.plugin.searchFailed = true;
		f.engage(f.npc(200, "Boss"));
		verify(f.plugin.panel).selectMonster(f.boss, true);
		f.plugin.searchFailed = false;
		assertTrue(f.plugin.showsSameType(f.boss));
		assertFalse(f.plugin.showsSameType(f.add));
		f.plugin.lastSearched = null;
		assertFalse(f.plugin.showsSameType(f.boss));
	}

	@Test
	public void resultsPlannedWithoutALiveNpcAreSearchedOnTheFirstEngagement() throws Exception
	{
		Fixture f = new Fixture();
		// Picked in the panel: no task location was read.
		f.plugin.lastSearched = f.boss;
		f.plugin.searchedLive = false;
		f.engage(f.npc(200, "Boss"));
		verify(f.plugin.panel).selectMonster(f.boss, true);
		assertFalse(f.plugin.showsSameType(f.boss));
		// Once that live search has run, the next NPC of the type keeps its results.
		f.shown(f.boss);
		f.engage(f.npc(200, "Boss"));
		verify(f.plugin.panel, times(1)).selectMonster(f.boss, true);
	}

	/** An active-encounter plugin with known monsters, by default a boss (id 200) and an add (id 201). */
	private static final class Fixture
	{
		final BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		final Client client = mock(Client.class);
		final Player player = mock(Player.class);
		final Summary boss = new Summary();
		final Summary add = new Summary();
		boolean following = true;
		boolean autoSpecs = true;

		Fixture(Summary... monsters)
		{
			when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
			when(client.getLocalPlayer()).thenReturn(player);
			boss.setId(200);
			boss.setName("boss");
			add.setId(201);
			add.setName("add");
			plugin.gameData = new Game(monsters.length == 0 ? Arrays.asList(boss, add) : Arrays.asList(monsters),
				Collections.emptyMap(), Collections.emptyList(), Collections.emptyList(), Collections.emptyMap(),
				Collections.emptyMap());
			plugin.config = new Options()
			{
				@Override
				public boolean activeEncounter()
				{
					return following;
				}

				@Override
				public boolean autoSpecs()
				{
					return autoSpecs;
				}
			};
			plugin.panel = mock(Sidebar.class);
			plugin.client = client;
			plugin.ownedItems = ConfigItemsForTests.emptyOwnedItems();
		}

		List<Map<String, Object>> raid() throws Exception
		{
			List<Map<String, Object>> offers = new ArrayList<>();
			plugin.eventBus = mock(EventBus.class);
			doAnswer(call ->
			{
				PluginMessage message = call.getArgument(0);
				if ("encounter".equals(message.getName()))
				{
					offers.add(message.getData());
					// Ignore refreshes to exercise the no-search fallback even without a reply.
					if (!Boolean.TRUE.equals(message.getData().get("refresh")))
					{
						((AtomicBoolean) message.getData().get("handled")).set(true);
					}
				}
				return null;
			}).when(plugin.eventBus).post(any(PluginMessage.class));
			ClientThread thread = mock(ClientThread.class);
			doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; }).when(thread).invoke(any(Runnable.class));
			doAnswer(i -> { i.<Runnable>getArgument(0).run(); return null; }).when(thread).invokeLater(any(Runnable.class));
			plugin.liveSpecs = new LiveSpecs(client, thread, plugin.config, plugin::liveSpecsChanged);
			ItemContainer worn = mock(ItemContainer.class);
			when(client.getItemContainer(net.runelite.api.gameval.InventoryID.WORN)).thenReturn(worn);
			when(worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx()))
				.thenReturn(new Item(net.runelite.api.gameval.ItemID.DRAGON_WARHAMMER, 1));
			showFight();
			SwingUtilities.invokeAndWait(() -> plugin.searchExtension("Theatre of Blood"));
			return offers;
		}

		void hammer(NPC npc, int damage) throws Exception
		{
			startSpecial(npc);
			finishSpecial(npc, damage);
		}

		void startSpecial(NPC npc)
		{
			when(player.getInteracting()).thenReturn(npc);
			VarbitChanged energy = new VarbitChanged();
			energy.setVarpId(VarPlayerID.SA_ENERGY);
			energy.setValue(1000);
			plugin.liveSpecs.onVarbitChanged(energy);
			energy.setValue(500);
			plugin.liveSpecs.onVarbitChanged(energy);
		}

		void finishSpecial(NPC npc, int... hits) throws Exception
		{
			int next = client.getTickCount() + 1;
			when(client.getTickCount()).thenReturn(next);
			for (int damage : hits)
			{
				var event = hit(npc, true);
				when(event.getHitsplat().getAmount()).thenReturn(damage);
				plugin.liveSpecs.onHitsplatApplied(event);
			}
			plugin.liveSpecs.onGameTick(new GameTick());
			tick();
		}

		void showFight() throws Exception
		{
			plugin.onPluginMessage(new PluginMessage("bestgearsetup", "extension", Map.of("version", 1,
				"id", "fight", "title", "Fight", "component", new JPanel(), "settings", new JPanel())));
			SwingUtilities.invokeAndWait(() -> plugin.extensionSelected(true));
		}

		void bestSetup(NPC npc) throws Exception
		{
			Menu menu = mock(Menu.class);
			when(client.getMenu()).thenReturn(menu);
			MenuEntry examine = mock(MenuEntry.class);
			when(examine.getType()).thenReturn(MenuAction.EXAMINE_NPC);
			when(examine.getNpc()).thenReturn(npc);
			MenuEntry entry = mock(MenuEntry.class, org.mockito.Mockito.RETURNS_SELF);
			when(menu.createMenuEntry(-1)).thenReturn(entry);
			doAnswer(call ->
			{
				Consumer<MenuEntry> click = call.getArgument(0);
				click.accept(entry);
				return entry;
			}).when(entry).onClick(any());
			plugin.onMenuEntryAdded(new MenuEntryAdded(examine));
			verify(entry).setOption("Best setup");
			SwingUtilities.invokeAndWait(() -> {});
		}

		NPC npc(int id, String name)
		{
			NPC npc = mock(NPC.class);
			NPCComposition composition = mock(NPCComposition.class);
			when(npc.getId()).thenReturn(id);
			when(npc.getName()).thenReturn(name);
			when(npc.getHealthRatio()).thenReturn(100);
			when(npc.getTransformedComposition()).thenReturn(composition);
			when(composition.getActions()).thenReturn(new String[]{"Attack"});
			return npc;
		}

		HitsplatApplied hit(NPC npc, boolean mine)
		{
			Hitsplat hitsplat = mock(Hitsplat.class);
			when(hitsplat.isMine()).thenReturn(mine);
			HitsplatApplied event = new HitsplatApplied();
			event.setActor(npc);
			event.setHitsplat(hitsplat);
			return event;
		}

		/** The monster's results are shown, from a search of a live NPC outside any raid. */
		void shown(Summary monster)
		{
			plugin.lastSearched = monster;
			plugin.searchedLive = true;
			plugin.searchedRaid = new LiveRaid().key();
		}

		/** Target the NPC and land a hit on it, then let a tick pass. */
		void engage(NPC npc) throws Exception
		{
			when(player.getInteracting()).thenReturn(npc);
			plugin.onHitsplatApplied(hit(npc, true));
			tick();
		}

		void tick() throws Exception
		{
			plugin.onGameTick(new GameTick());
			SwingUtilities.invokeAndWait(() ->
			{
			});
		}
	}
}
