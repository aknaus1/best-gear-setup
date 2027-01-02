package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;

public class PreferenceMigrationTest
{
	@Test public void migratesLegacyTaskAndRaidValues()
	{
		Map<String,String> stored = new HashMap<>();
		stored.put("onSlayerTask","true"); stored.put("taskMode","AUTO");
		stored.put("toaRaidLevel","350"); stored.put("autoRaid","true");
		Map<String,Object> changes = PreferenceMigration.plan(stored::get);
		assertEquals(AutoState.ON,changes.get("taskMode"));
		assertEquals(false,changes.get("autoRaid"));
		assertEquals(true,changes.get(PreferenceMigration.MARKER));
	}

	@Test public void defaultFalseAndDefaultRaidValuesAllowAutomaticDetection()
	{
		Map<String,String> defaults = new HashMap<>();
		defaults.put("onSlayerTask","false"); defaults.put("kandarinDiary","false");
		defaults.put("raidPartySize","1"); defaults.put("toaRaidLevel","0");
		defaults.put("toaPathLevel","0"); defaults.put("coxChallengeMode","false");
		Map<String,Object> changes = PreferenceMigration.plan(defaults::get);
		assertFalse(changes.containsKey("taskMode")); assertFalse(changes.containsKey("diaryMode"));
		assertFalse(changes.containsKey("autoRaid"));
	}

	@Test public void alreadyMigratedSettingsAreNeverOverwritten()
	{
		Map<String,String> stored = new HashMap<>(); stored.put("onSlayerTask","true");
		stored.put(PreferenceMigration.MARKER,"true"); stored.put(Options.GUIDE_KEY,"false");
		assertTrue(PreferenceMigration.plan(stored::get).isEmpty());
	}

	@Test public void onlyAFreshInstallOpensTheGuide()
	{
		// Fresh install: nothing stored yet, so the guide starts unseen and stays so across restarts until closed.
		assertEquals(false,PreferenceMigration.plan(key -> null).get(Options.GUIDE_KEY));
		// Updating from before the guide: settings were already migrated, so it is marked seen.
		Map<String,String> updating = new HashMap<>(); updating.put(PreferenceMigration.MARKER,"true");
		assertEquals(Map.of(Options.GUIDE_KEY,true),PreferenceMigration.plan(updating::get));
		Map<String,String> unseen = new HashMap<>(); unseen.put(Options.GUIDE_KEY,"false");
		assertFalse(PreferenceMigration.plan(unseen::get).containsKey(Options.GUIDE_KEY));
	}

	@Test
	public void migratingOrChangingInventoryHighlightsNeverRepeatsASearch()
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public void rerun()
			{
				throw new AssertionError("Inventory display changes must not search");
			}
		};
		plugin.panel = org.mockito.Mockito.mock(com.bestgearsetup.ui.Sidebar.class);
		for (String key : new String[]{"highlightInventoryGear", "inventoryHighlightGear", "inventoryHighlightSpec", "inventoryHighlightOther"})
		{
			net.runelite.client.events.ConfigChanged event = new net.runelite.client.events.ConfigChanged();
			event.setGroup(Options.GROUP);
			event.setKey(key);
			plugin.onConfigChanged(event);
		}
	}

	@Test
	public void theOldInventoryToggleSetsAllThreeOnceAndANewInstallKeepsItsDefaults()
	{
		for (String old : new String[]{"true", "false"})
		{
			net.runelite.client.config.ConfigManager config = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
			org.mockito.Mockito.when(config.getConfiguration(Options.GROUP, "highlightInventoryGear")).thenReturn(old);
			PreferenceMigration.inventoryHighlights(config);
			for (String key : new String[]{"inventoryHighlightGear", "inventoryHighlightSpec", "inventoryHighlightOther"})
			{
				org.mockito.Mockito.verify(config).setConfiguration(Options.GROUP, key, "true".equals(old));
			}
			org.mockito.Mockito.verify(config).unsetConfiguration(Options.GROUP, "highlightInventoryGear");
		}
		// A new install never stored the old key: nothing is written over its defaults.
		net.runelite.client.config.ConfigManager fresh = org.mockito.Mockito.mock(net.runelite.client.config.ConfigManager.class);
		PreferenceMigration.inventoryHighlights(fresh);
		org.mockito.Mockito.verify(fresh).getConfiguration(Options.GROUP, "highlightInventoryGear");
		org.mockito.Mockito.verifyNoMoreInteractions(fresh);
	}
}
