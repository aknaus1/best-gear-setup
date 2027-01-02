package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertFalse;
import com.bestgearsetup.Options;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.calc.Antifire;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.Phase;
import com.bestgearsetup.data.Summary;
import java.util.Arrays;
import java.awt.Component;
import java.awt.Container;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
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
	public void assumptionsRowsHaveUniqueHiddenKeysLabelsAndShortTips() throws Exception
	{
		var sections = Names.load("/com/bestgearsetup/fight-options.json").getAsJsonArray("sections");
		var items = com.bestgearsetup.ConfigItemsForTests.items();
		SwingUtilities.invokeAndWait(() ->
		{
			var panel = new FightOptionsPanel(new BestGearSetupPlugin(), new Options() {}, items);
			var keys = new HashSet<String>();
			for (var section : sections)
			{
				for (var field : section.getAsJsonObject().getAsJsonArray("rows"))
				{
					var row = field.getAsJsonArray();
					assertEquals(3, row.size());
					String key = row.get(0).getAsString();
					String label = row.get(1).getAsString();
					String tip = row.get(2).getAsString();
					assertTrue(key, keys.add(key));
					assertTrue(key, items.stream().anyMatch(d -> d.key().equals(key) && d.getItem().hidden()));
					assertFalse(key, label.isBlank());
					assertFalse(key, tip.isBlank());
					assertTrue(key, HoverTextLengthTest.words(tip) <= HoverTextLengthTest.MAX_WORDS);
					var editor = (JComponent) control(panel, key);
					if (editor instanceof JCheckBox)
					{
						assertEquals(key, label, ((JCheckBox) editor).getText());
					}
					else
					{
						var caption = Arrays.stream(editor.getParent().getComponents())
							.filter(c -> c instanceof JLabel && ((JLabel) c).getLabelFor() == editor)
							.map(JLabel.class::cast).findFirst().orElseThrow();
						assertEquals(key, label, caption.getText());
					}
					// Disabled controls explain why they are disabled until they apply again.
					if (editor.isEnabled()) assertEquals(key, tip, editor.getToolTipText());
				}
			}
			assertEquals(34, keys.size());
		});
	}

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
			assertFalse(control(panel, "limitWildernessRiskRow").isEnabled());
			assertFalse(control(panel, "maxExpensiveItemsRow").isEnabled());
			assertFalse(control(panel, "expensiveItemThresholdRow").isEnabled());
			assertFalse(control(panel, "maxTotalRiskRow").isEnabled());
			assertTrue(writes.isEmpty());
			((JCheckBox) control(panel, "wilderness")).doClick();
			assertTrue(control(panel, "limitWildernessRiskRow").isEnabled());
			assertFalse(control(panel, "maxExpensiveItemsRow").isEnabled());
			((JCheckBox) control(panel, "limitWildernessRisk")).doClick();
			assertTrue(control(panel, "maxExpensiveItemsRow").isEnabled());
			assertTrue(control(panel, "expensiveItemThresholdRow").isEnabled());
			assertTrue(control(panel, "maxTotalRiskRow").isEnabled());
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
			// Text that isn't an amount is not saved: it stays as typed, with the reason shown under it.
			javax.swing.JLabel reason = (javax.swing.JLabel) Arrays.stream(
				((Container) control(panel, "expensiveItemThresholdRow")).getComponents())
				.filter(c -> c instanceof javax.swing.JLabel && ((javax.swing.JLabel) c).getText().startsWith("Not an amount"))
				.findFirst().get();
			assertFalse(reason.isVisible());
			threshold.setText("abc");
			threshold.postActionEvent();
			assertEquals("500k", writes.get("expensiveItemThreshold"));
			assertEquals("abc", threshold.getText());
			assertTrue(reason.isVisible());
			threshold.setText(" 750k ");
			threshold.postActionEvent();
			assertEquals("750k", writes.get("expensiveItemThreshold"));
			assertEquals("750k", threshold.getText());
			assertFalse(reason.isVisible());
			// A cleared box goes back to the setting's default.
			threshold.setText(" ");
			threshold.postActionEvent();
			assertEquals("1m", threshold.getText());
			assertFalse(reason.isVisible());
			threshold.setText("500k");
			threshold.postActionEvent();
			// A number box reads its text to the end or not at all, where "2k" used to save 2.
			JSpinner kept = (JSpinner) control(panel, "maxExpensiveItems");
			javax.swing.JFormattedTextField typed = ((JSpinner.DefaultEditor) kept.getEditor()).getTextField();
			for (String junk : new String[]{"2k", "1,000", "2abc", "", "2.9", "4294967298", "-4294967294", "NaN", "-1"})
			{
				typed.setText(junk);
				try
				{
					typed.commitEdit();
					org.junit.Assert.fail(junk);
				}
				catch (java.text.ParseException expected)
				{
					assertEquals(0, kept.getValue());
				}
			}
			typed.setText("2");
			try
			{
				typed.commitEdit();
			}
			catch (java.text.ParseException e)
			{
				throw new AssertionError(e);
			}
			assertEquals(2, kept.getValue());
			kept.setValue(0);
			((JCheckBox) control(panel, "wilderness")).doClick();
			assertFalse(control(panel, "limitWildernessRiskRow").isEnabled());
			assertFalse(control(panel, "maxExpensiveItemsRow").isEnabled());
			assertFalse(control(panel, "expensiveItemThresholdRow").isEnabled());
			assertFalse(control(panel, "maxTotalRiskRow").isEnabled());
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
			public Phase encounterPhase()
			{
				return Phase.YAMA_MELEE_TANK;
			}
		};
		SwingUtilities.invokeAndWait(() ->
		{
			FightOptionsPanel panel = new FightOptionsPanel(plugin, config, com.bestgearsetup.ConfigItemsForTests.items());
			panel.setTarget(target("wolf"));
			// Every option stays in view: what this target doesn't use is dimmed, its hover saying why.
			assertTrue(control(panel, "raidScalingSection").getParent().isVisible());
			assertTrue(control(panel, "toaRaidLevelRow").isVisible());
			assertFalse(control(panel, "toaRaidLevelRow").isEnabled());
			assertEquals("Only for Tombs of Amascut", ((javax.swing.JComponent) control(panel, "toaRaidLevel")).getToolTipText());
			assertTrue(control(panel, "protectionSection") == null);
			for (String key : Arrays.asList("toaRaidLevel", "toaPathLevel", "raidPartySize", "coxChallengeMode",
				"miningLevel", "aoeTargets", "forinthrySurge"))
			{
				assertFalse(key, control(panel, key + "Row").isEnabled());
			}
			assertTrue(control(panel, "killsPerTripRow").isEnabled());
			// One run is the trip in wave and challenge fights, and a raid hands out its own supplies.
			panel.setTarget(target("tztok-jad"));
			assertFalse(control(panel, "killsPerTripRow").isEnabled());
			panel.setTarget(target("kephri", "tombs of amascut"));
			assertFalse(control(panel, "killsPerTripRow").isEnabled());
			assertEquals("ToA raid level; scales boss HP and defence",
				((JComponent) control(panel, "toaRaidLevel")).getToolTipText());
			assertTrue(control(panel, "raidScalingSection").getParent().isVisible());
			assertTrue(control(panel, "toaRaidLevelRow").isEnabled());
			assertTrue(control(panel, "toaPathLevelRow").isEnabled());
			assertTrue(control(panel, "raidPartySizeRow").isEnabled());
			assertFalse(control(panel, "coxChallengeModeRow").isEnabled());
			panel.setTarget(target("elidinis' warden", "tombs of amascut"));
			assertTrue(control(panel, "toaRaidLevelRow").isEnabled());
			assertFalse(control(panel, "toaPathLevelRow").isEnabled());
			panel.setTarget(target("guardian", "xerician"));
			assertTrue(control(panel, "miningLevelRow").isEnabled());
			assertTrue(control(panel, "coxChallengeModeRow").isEnabled());
			assertFalse(control(panel, "toaRaidLevelRow").isEnabled());
			panel.setTarget(target("vorkath", "dragon"));
			assertTrue(control(panel, "protectionSection") == null);
			assertTrue(control(panel, "raidScalingSection").getParent().isVisible());
			assertTrue(control(panel, "antifireRow") == null);
			// The boss phase is picked below the monster search instead.
			assertTrue(control(panel, "encounterPhaseRow") == null);
			assertTrue(writes.isEmpty());
			((JCheckBox) control(panel, "aoe")).doClick();
			assertTrue(control(panel, "aoeTargetsRow").isEnabled());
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
			assertFalse("Tome only applies with Vulnerability", control(panel, "specTomeOfWaterRow").isEnabled());
			((JCheckBox) control(panel, "specVulnerability")).doClick();
			assertEquals(true, writes.get("specVulnerability"));
			assertTrue(control(panel, "specTomeOfWaterRow").isEnabled());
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
			JSpinner distance = (JSpinner) control(panel, "targetDistance");
			assertTrue(distance.isEnabled());
			assertEquals(0, distance.getValue());
			assertNull(distance.getPreviousValue());
			distance.setValue(10);
			assertNull(distance.getNextValue());
			assertEquals(10, writes.remove("targetDistance"));
			panel.setRaid("Chambers of Xeric");
			assertFalse(distance.isEnabled());
			assertTrue(control(panel, "miningLevelRow").isEnabled());
			assertTrue(control(panel, "coxChallengeModeRow").isEnabled());
			panel.setRaid("Tombs of Amascut");
			assertTrue(control(panel, "miningLevelRow").isEnabled());
			assertTrue(control(panel, "toaRaidLevelRow").isEnabled());
			for (String raid : Arrays.asList("Theatre of Blood", "The Fractured Archive"))
			{
				panel.setRaid(raid);
				assertTrue(control(panel, "raidPartySizeRow").isEnabled());
				assertFalse(control(panel, "miningLevelRow").isEnabled());
			}
			panel.setTarget(target("wolf"));
			assertTrue(distance.isEnabled());
			assertEquals(0, distance.getValue());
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
			assertTrue(control(panel, "limitWildernessRiskRow").isEnabled());
			panel.setTarget(target("revenant knight"));
			assertTrue(control(panel, "forinthrySurgeRow").isEnabled());
			panel.setTarget(target("wolf"));
			assertFalse("Back to the saved value", wilderness.isSelected());
			assertTrue(wilderness.isEnabled());
			assertFalse(control(panel, "limitWildernessRiskRow").isEnabled());
			assertTrue(writes.isEmpty());
		});
	}
}
