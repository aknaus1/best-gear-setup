package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import com.bestgearsetup.Options;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.calc.Antifire;
import com.bestgearsetup.data.EncounterPhase;
import com.bestgearsetup.data.Summary;
import java.util.Arrays;
import java.awt.Component;
import java.awt.Container;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JCheckBox;
import javax.swing.JButton;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class FightOptionsPanelTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	@Test
	public void wildernessRiskControlsShowTogetherAndSaveTheirValues() throws Exception
	{
		Map<String, Object> writes = new HashMap<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public void setConfig(String key, Object value)
			{
				writes.put(key, value);
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			FightOptionsPanel panel = new FightOptionsPanel(plugin, new Options() {},
				com.bestgearsetup.ConfigItemsForTests.items());
			assertFalse(control(panel, "limitWildernessRiskRow").isVisible());
			assertFalse(control(panel, "maxExpensiveItemsRow").isVisible());
			assertFalse(control(panel, "expensiveItemThresholdRow").isVisible());
			assertFalse(control(panel, "maxTotalRiskRow").isVisible());
			assertTrue(writes.isEmpty());
			((JCheckBox) control(panel, "wilderness")).doClick();
			assertTrue(control(panel, "limitWildernessRiskRow").isVisible());
			assertFalse(control(panel, "maxExpensiveItemsRow").isVisible());
			((JCheckBox) control(panel, "limitWildernessRisk")).doClick();
			assertTrue(control(panel, "maxExpensiveItemsRow").isVisible());
			assertTrue(control(panel, "expensiveItemThresholdRow").isVisible());
			assertTrue(control(panel, "maxTotalRiskRow").isVisible());
			assertEquals(3, ((JSpinner) control(panel, "maxExpensiveItems")).getValue());
			JTextField totalRisk = (JTextField) control(panel, "maxTotalRisk");
			assertEquals("0", totalRisk.getText());
			totalRisk.setText("5m");
			totalRisk.postActionEvent();
			assertEquals("5m", writes.get("maxTotalRisk"));
			JTextField threshold = (JTextField) control(panel, "expensiveItemThreshold");
			assertEquals("1m", threshold.getText());
			((JSpinner) control(panel, "maxExpensiveItems")).setValue(0);
			threshold.setText("500k");
			threshold.postActionEvent();
			assertEquals(0, writes.get("maxExpensiveItems"));
			assertEquals("500k", writes.get("expensiveItemThreshold"));
			((JCheckBox) control(panel, "wilderness")).doClick();
			assertFalse(control(panel, "limitWildernessRiskRow").isVisible());
			assertFalse(control(panel, "maxExpensiveItemsRow").isVisible());
			assertFalse(control(panel, "expensiveItemThresholdRow").isVisible());
			assertFalse(control(panel, "maxTotalRiskRow").isVisible());
			assertEquals("500k", threshold.getText());
		});
	}

	@Test
	public void encounterControlsFollowTheTargetAndPreserveSavedValues() throws Exception
	{
		Map<String, Object> writes = new HashMap<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin()
		{
			@Override
			public net.runelite.client.config.ConfigDescriptor getConfigDescriptor()
			{
				return com.bestgearsetup.ConfigItemsForTests.descriptor();
			}

			@Override
			public void setConfig(String key, Object value)
			{
				writes.put(key, value);
			}
		};
		Options config = new Options()
		{
			@Override
			public EncounterPhase encounterPhase()
			{
				return EncounterPhase.YAMA_MELEE_TANK;
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			FightOptionsPanel panel = new FightOptionsPanel(plugin, config, com.bestgearsetup.ConfigItemsForTests.items());
			panel.setTarget(target("wolf"));
			assertFalse(control(panel, "raidScalingSection").getParent().isVisible());
			assertTrue(control(panel, "protectionSection") == null);
			for (String key : Arrays.asList("toaRaidLevel", "toaPathLevel", "raidPartySize", "coxChallengeMode",
				"miningLevel", "aoeTargets", "forinthrySurge"))
			{
				assertFalse(key, control(panel, key + "Row").isVisible());
			}
			assertTrue(control(panel, "killsPerTripRow").isVisible());
			// One run is the trip in wave and challenge fights, and a raid hands out its own supplies.
			panel.setTarget(target("tztok-jad"));
			assertFalse(control(panel, "killsPerTripRow").isVisible());
			panel.setTarget(target("kephri", "tombs of amascut"));
			assertFalse(control(panel, "killsPerTripRow").isVisible());
			assertTrue(control(panel, "raidScalingSection").getParent().isVisible());
			assertTrue(control(panel, "toaRaidLevelRow").isVisible());
			assertTrue(control(panel, "toaPathLevelRow").isVisible());
			assertTrue(control(panel, "raidPartySizeRow").isVisible());
			assertFalse(control(panel, "coxChallengeModeRow").isVisible());
			panel.setTarget(target("elidinis' warden", "tombs of amascut"));
			assertTrue(control(panel, "toaRaidLevelRow").isVisible());
			assertFalse(control(panel, "toaPathLevelRow").isVisible());
			panel.setTarget(target("guardian", "xerician"));
			assertTrue(control(panel, "miningLevelRow").isVisible());
			assertTrue(control(panel, "coxChallengeModeRow").isVisible());
			assertFalse(control(panel, "toaRaidLevelRow").isVisible());
			panel.setTarget(target("vorkath", "dragon"));
			assertTrue(control(panel, "protectionSection") == null);
			assertFalse(control(panel, "raidScalingSection").getParent().isVisible());
			assertTrue(control(panel, "antifireRow") == null);
			// The boss phase is picked below the monster search instead.
			assertTrue(control(panel, "encounterPhaseRow") == null);
			assertTrue(writes.isEmpty());
			((JCheckBox) control(panel, "aoe")).doClick();
			assertTrue(control(panel, "aoeTargetsRow").isVisible());
		});
	}

	private static Summary target(String name, String... attributes)
	{
		Summary target = new Summary();
		target.setName(name);
		target.setAttributes(Arrays.asList(attributes));
		return target;
	}

	private static Component control(Container parent, String name)
	{
		for (Component component : parent.getComponents())
		{
			if (name.equals(component.getName()))
			{
				return component;
			}
			if (component instanceof Container)
			{
				Component found = control((Container) component, name);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	@Test
	public void preFightPreparationIsCollapsedAndCountsWhatIsSet() throws Exception
	{
		Map<String, Object> writes = new HashMap<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin() {
			@Override public void setConfig(String key, Object value) { writes.put(key, value); }
		};
		Options config = new Options() { @Override public int specDwh() { return 2; } };
		SwingUtilities.invokeAndWait(() -> {
			FightOptionsPanel panel = new FightOptionsPanel(plugin, config, com.bestgearsetup.ConfigItemsForTests.items());
			assertFalse("Collapsed by default", control(panel, "preparationContent").isVisible());
			JButton toggle = (JButton) control(panel, "preparationToggle");
			assertEquals("Pre-fight preparation (1)", toggle.getText());
			assertEquals(2, ((JSpinner) control(panel, "specDwh")).getValue());
			assertFalse("Tome only applies with Vulnerability", control(panel, "specTomeOfWaterRow").isVisible());
			((JCheckBox) control(panel, "specVulnerability")).doClick();
			assertEquals(true, writes.get("specVulnerability"));
			assertTrue(control(panel, "specTomeOfWaterRow").isVisible());
			assertEquals("Pre-fight preparation (2)", toggle.getText());
			((JSpinner) control(panel, "specBgsDamage")).setValue(40);
			assertEquals(40, writes.get("specBgsDamage"));
			assertEquals("Pre-fight preparation (3)", toggle.getText());
			// Each card opens and collapses on its own; the buttons above them open or collapse them all.
			assertTrue("Fight conditions start open", control(panel, "fightConditionsContent").isVisible());
			assertFalse("Other cards start collapsed", control(panel, "raidScalingContent").isVisible());
			toggle.doClick();
			assertTrue(control(panel, "preparationContent").isVisible());
			assertTrue("Fight conditions stay open", control(panel, "fightConditionsContent").isVisible());
			assertFalse(control(panel, "raidScalingContent").isVisible());
			toggle.doClick();
			assertFalse(control(panel, "preparationContent").isVisible());
			assertTrue(control(panel, "fightConditionsContent").isVisible());
			((JButton) control(panel, "fightExpandAll")).doClick();
			assertTrue(control(panel, "raidScalingContent").isVisible());
			assertTrue(control(panel, "preparationContent").isVisible());
			((JButton) control(panel, "fightCollapseAll")).doClick();
			assertFalse(control(panel, "fightConditionsContent").isVisible());
			assertFalse(control(panel, "preparationContent").isVisible());
			assertEquals("Spinners share one width", ((JSpinner) control(panel, "specDwh")).getPreferredSize().width,
				((JSpinner) control(panel, "specBgsDamage")).getPreferredSize().width);
		});
	}

	@Test
	public void restoresPlanningValuesWithoutWritingAndMovedSettingsAreAbsent() throws Exception
	{
		Map<String, Object> writes = new HashMap<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin() {
			@Override public void setConfig(String key, Object value) { writes.put(key, value); }
		};
		Options config = new Options() { @Override public int soulreaperStacks() { return 3; } };
		SwingUtilities.invokeAndWait(() -> {
			FightOptionsPanel panel = new FightOptionsPanel(plugin, config, com.bestgearsetup.ConfigItemsForTests.items());
			assertEquals(3, ((JSpinner) control(panel, "soulreaperStacks")).getValue());
			assertTrue(writes.isEmpty());
			// The trip's length, starting spec energy and food are assumptions, in their own card.
			assertEquals(1, ((JSpinner) control(panel, "killsPerTrip")).getValue());
			for (String key : Arrays.asList("killsPerTrip", "specEnergy", "fillFood"))
			{
				assertTrue(key, SwingUtilities.isDescendingFrom(control(panel, key), control(panel, "tripContent")));
			}
			// Following the combat target is a fight condition, off by default.
			assertTrue(SwingUtilities.isDescendingFrom(control(panel, "activeEncounter"), control(panel, "fightConditionsContent")));
			assertFalse(((JCheckBox) control(panel, "activeEncounter")).isSelected());
			((JCheckBox) control(panel, "activeEncounter")).doClick();
			assertEquals(true, writes.remove("activeEncounter"));
			assertTrue(control(panel, "ammoCount") == null);
			assertTrue(control(panel, "antifire") == null);
			assertTrue(control(panel, "targetDistance") == null);
			assertTrue(control(panel, "currentDistance") == null);
			assertTrue(control(panel, "monsterHitpoints") == null);
			((JSpinner) control(panel, "soulreaperStacks")).setValue(4);
			assertEquals(4, writes.get("soulreaperStacks"));
			panel.refresh();
			assertEquals(3, ((JSpinner) control(panel, "soulreaperStacks")).getValue());
			assertEquals(1, writes.size());
		});
	}

	@Test
	public void wildernessOnlyTargetsShowWildernessOnWithoutSavingIt() throws Exception
	{
		Map<String, Object> writes = new HashMap<>();
		BestGearSetupPlugin plugin = new BestGearSetupPlugin() {
			@Override public void setConfig(String key, Object value) { writes.put(key, value); }
		};
		SwingUtilities.invokeAndWait(() -> {
			FightOptionsPanel panel = new FightOptionsPanel(plugin, new Options() {},
				com.bestgearsetup.ConfigItemsForTests.items());
			JCheckBox wilderness = (JCheckBox) control(panel, "wilderness");
			panel.setTarget(target("mammoth"));
			assertTrue(wilderness.isSelected());
			assertFalse("The search forces it, so it can't be turned off", wilderness.isEnabled());
			assertTrue(control(panel, "limitWildernessRiskRow").isVisible());
			panel.setTarget(target("revenant knight"));
			assertTrue(control(panel, "forinthrySurgeRow").isVisible());
			panel.setTarget(target("wolf"));
			assertFalse("Back to the saved value", wilderness.isSelected());
			assertTrue(wilderness.isEnabled());
			assertFalse(control(panel, "limitWildernessRiskRow").isVisible());
			assertTrue(writes.isEmpty());
		});
	}
}
