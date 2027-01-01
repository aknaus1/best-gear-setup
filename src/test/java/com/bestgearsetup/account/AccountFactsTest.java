package com.bestgearsetup.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;

public class AccountFactsTest
{
	private static Boolean match(String task, String npc)
	{ return AccountFacts.matches(new AccountFacts.TaskRecord(task, 35, false, null), npc, null); }

	/** Logged out on a profile that never read the diary, it is unknown: null, without throwing. */
	@Test public void anUnreadDiaryIsUnknown()
	{
		net.runelite.api.Client client = org.mockito.Mockito.mock(net.runelite.api.Client.class);
		net.runelite.client.config.ConfigManager manager = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		assertNull(AccountFacts.diary(client, manager));
		org.mockito.Mockito.when(manager.getRSProfileConfiguration(com.bestgearsetup.Options.GROUP, "detectedKandarinHard")).thenReturn("true");
		assertEquals(true, AccountFacts.diary(client, manager));
	}

	@Test public void plannedAndLiveTargetsUseTheSameAliasBoundaries()
	{
		var task = new AccountFacts.TaskRecord("Blue dragons", 4, true, "Unmapped dungeon");
		for (String name : new String[]{"Vorkath", "Vorkath (Quest)", "The Vorkath-test"})
		{
			assertEquals(true, AccountFacts.matchesAssignment(task, name));
			assertNull(AccountFacts.matches(task, name, null));
		}
		for (String name : new String[]{"NotVorkath", "Vorkaths"})
		{
			assertEquals(false, AccountFacts.matchesAssignment(task, name));
			assertEquals(false, AccountFacts.matches(task, name, null));
		}
	}

	@Test public void taskMatchesAliasesAndVariantsInsteadOfAllTargets()
	{
		assertEquals(true, match("Blue dragons", "Vorkath"));
		assertEquals(false, match("Blue dragons", "Turoth"));
		assertEquals(true, match("Turoths", "Turoth (Child)"));
		assertEquals(true, match("Aviansies", "Kree'arra"));
		assertEquals(true, match("Black demons", "Demonic gorilla"));
		assertEquals(true, match("Dagannoth Kings", "Dagannoth Rex"));
		assertEquals(true, match("The Alchemical Hydra", "Alchemical Hydra"));
	}

	@Test public void missingLocationUnknownAssignmentAndFinishedTaskDoNotGrantBonus()
	{
		assertNull(match("Unrecognised new assignment", "Turoth"));
		assertNull(AccountFacts.matches(null, "Turoth", null));
		assertNull(AccountFacts.matches(new AccountFacts.TaskRecord("Blue dragons", 8, true, null), "Vorkath", null));
		assertEquals(false, AccountFacts.matches(new AccountFacts.TaskRecord("Blue dragons", 0, false, null), "Vorkath", null));
		assertEquals(false, match("Turoths", "Notaturoth"));
	}

	@Test public void onlyPlanningCanAssumeATaskForTaskOnlyBosses()
	{
		for (String target : new String[]{"Araxxor (in combat)", "araxxor (enraged)", "Dawn", "Dusk (first form)",
			"Dusk (second form)", "Abyssal Sire (phase 3 (stage 1))", "Alchemical Hydra (fire)", "Cerberus",
			"Kraken (kraken)", "Kraken (whirlpool)"})
		{
			assertEquals(target, true, AccountFacts.assumeTask(target, false, null));
			assertEquals(target, true, AccountFacts.assumeTask(target, false, match("Blue dragons", target)));
			assertEquals(target, false, AccountFacts.assumeTask(target, true, null));
			assertEquals(target, false, AccountFacts.assumeTask(target, true, false));
		}
		assertEquals(false, AccountFacts.assumeTask("Dawn", false, match("Gargoyles", "Dawn")));
		assertEquals(false, AccountFacts.assumeTask("Dusk", false, match("The Grotesque Guardians", "Dusk")));
		assertEquals(false, AccountFacts.assumeTask("Araxxor", false, match("Araxytes", "Araxxor")));
	}

	@Test public void optionalTasksAndSpecialVersionsStillNeedAMatchingAssignment()
	{
		for (String target : new String[]{"Thermonuclear smoke devil", "Shellbane gryphon (post-quest)",
			"Shellbane gryphon (quest)", "Cerberus (echo)", "Cerberus (deadman) (permanent)", "Vorkath",
			"Gargoyle", "Hydra", "Abyssal demon", "Banshee", "Cockatrice", "Dawnbringer"})
		{
			assertEquals(target, false, AccountFacts.assumeTask(target, false, null));
		}
	}

	@Test public void restrictedTurothTaskUsesTheAssignedDungeonAndRejectsOtherLocations()
	{
		AccountFacts.TaskRecord task = new AccountFacts.TaskRecord("Turoth", 5, true, "Fremennik Slayer Dungeon");
		for (int region : new int[]{10907, 10908, 11164})
		{
			WorldPoint inside = new WorldPoint((region >> 8) * 64 + 20, (region & 255) * 64 + 20, 0);
			assertEquals(true, AccountFacts.matches(task, "Turoth (Mum)", inside));
			assertEquals(false, AccountFacts.matches(task, "Turoth (Mum)", new WorldPoint(inside.getX(), inside.getY(), 1)));
			assertEquals(false, AccountFacts.matches(task, "Vorkath", inside));
		}
		assertEquals(false, AccountFacts.matches(task, "Turoth", new WorldPoint(3200, 3200, 0)));
		assertNull(AccountFacts.matches(task, "Turoth", null));
		assertNull(AccountFacts.matches(new AccountFacts.TaskRecord("Turoth", 5, true, "Unmapped dungeon"), "Turoth", new WorldPoint(2800, 9998, 0)));
	}

	private static WorldPoint region(int region, int plane)
	{
		return new WorldPoint((region >> 8) * 64 + 20, (region & 255) * 64 + 20, plane);
	}

	@Test public void konarWyrmsMatchKaruulmAcrossFloorsAndRejectOutsideTargets()
	{
		AccountFacts.TaskRecord task = new AccountFacts.TaskRecord("Wyrms", 35, true, "the Karuulm Slayer Dungeon");
		for (int id : new int[]{5280, 5279, 5023, 5535, 5022, 4766, 4510, 4511, 4767, 4768, 4512})
		{
			for (int plane : new int[]{0, 1, 2})
			{
				assertEquals(true, AccountFacts.matches(task, "Wyrm (Attacking)", region(id, plane)));
				assertEquals(true, AccountFacts.matches(task, "Shadow wyrm", region(id, plane)));
				assertEquals(false, AccountFacts.matches(task, "Drake", region(id, plane)));
			}
		}
		assertEquals(false, AccountFacts.matches(task, "Wyrm", region(5179, 0))); // Mount Karuulm surface
		assertEquals(false, AccountFacts.matches(task, "Wyrm", new WorldPoint(3200, 3200, 0)));
		assertNull(AccountFacts.matches(task, "Wyrm", null));
	}

	@Test public void bootsUseTheVisibleTargetOrMatchingAssignmentForPlanning()
	{
		AccountFacts.TaskRecord task = new AccountFacts.TaskRecord("Wyrms", 35, true, "Karuulm Slayer Dungeon");
		WorldPoint inside = region(5279, 0);
		WorldPoint outside = new WorldPoint(3200, 3200, 0);
		assertEquals(true, AccountFacts.karuulmSearch(task, "Wyrm (Attacking)", inside, outside));
		assertEquals(false, AccountFacts.karuulmSearch(task, "Wyrm (Attacking)", outside, inside));
		assertEquals(true, AccountFacts.karuulmSearch(task, "Wyrm (Attacking)", null, outside));
		assertEquals(true, AccountFacts.karuulmSearch(task, "Shadow wyrm", null, null));
		assertEquals(false, AccountFacts.karuulmSearch(task, "Dust devil", null, outside));
		assertEquals(false, AccountFacts.karuulmSearch(new AccountFacts.TaskRecord("Wyrms", 0, true,
			"Karuulm Slayer Dungeon"), "Wyrm", null, outside));
		assertEquals(true, AccountFacts.karuulmSearch(null, "Wyrm", inside, outside));
		assertEquals(true, AccountFacts.karuulmSearch(null, "Wyrm", null, inside));
		assertEquals(false, AccountFacts.karuulmSearch(null, "Wyrm", null, outside));
	}

	/** A panel search plans the Konar fight, wherever the player is standing or when logged out. */
	@Test public void searchesWithoutALiveTargetPlanTheAssignedLocation()
	{
		AccountFacts.TaskRecord task = new AccountFacts.TaskRecord("Wyrms", 35, true, "Karuulm Slayer Dungeon");
		assertEquals(true, AccountFacts.matchesAssignment(task, "Wyrm"));
		assertEquals(true, AccountFacts.matchesAssignment(task, "Shadow wyrm"));
		assertEquals(false, AccountFacts.matchesAssignment(task, "Drake"));
		assertEquals(false, AccountFacts.matchesAssignment(new AccountFacts.TaskRecord("Wyrms", 0, true,
			"Karuulm Slayer Dungeon"), "Wyrm"));
		assertNull(AccountFacts.matchesAssignment(null, "Wyrm"));
	}
}
