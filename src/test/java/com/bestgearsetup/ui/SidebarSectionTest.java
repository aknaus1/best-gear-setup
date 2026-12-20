package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import javax.swing.JButton;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class SidebarSectionTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	@Test
	public void standaloneCardKeepsItsMarkUntilDefaultsAreRestored() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			SidebarCard card = new SidebarCard("fightSettings", "Fight settings");
			javax.swing.JPanel panel = new javax.swing.JPanel();
			panel.add(card);
			JButton toggle = (JButton) card.getComponent(0);
			card.setCount(2);
			assertEquals("Fight settings (2)", toggle.getText());
			toggle.doClick();
			assertTrue(card.getContent().isVisible());
			assertTrue(card.unseen());
			panel.setVisible(false);
			assertFalse(card.unseen());
			panel.setVisible(true);
			assertTrue(card.unseen());
			card.setCount(0);
			assertFalse(card.unseen());
			assertEquals("Fight settings", toggle.getText());
		});
	}

	@Test
	public void openingAnotherSectionClosesThePreviousOneWithoutLosingItsSummary() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			SidebarSection.Accordion accordion = new SidebarSection.Accordion(false);
			SidebarSection fight = accordion.create("fightConditions", "Fight conditions");
			SidebarSection gear = accordion.create("gearRules", "Locks & exclusions");
			gear.setSummary(java.util.Arrays.asList(1, 2, 3));
			JButton fightToggle = (JButton) fight.getComponent(0);
			JButton gearToggle = (JButton) gear.getComponent(0);
			assertFalse(fight.getContent().isVisible());
			assertFalse(gear.getContent().isVisible());
			fightToggle.doClick();
			assertTrue(fight.getContent().isVisible());
			gearToggle.doClick();
			assertFalse(fight.getContent().isVisible());
			assertTrue(gear.getContent().isVisible());
			assertEquals("Locks & exclusions (3)", gearToggle.getText());
			assertEquals("Expanded", gearToggle.getAccessibleContext().getAccessibleDescription());
			fightToggle.doClick();
			assertFalse(gear.getContent().isVisible());
			assertEquals("Collapsed", gearToggle.getAccessibleContext().getAccessibleDescription());
			fightToggle.doClick();
			assertFalse(fight.getContent().isVisible());
		});
	}

	@Test
	public void aRuleCardIsMarkedAgainWhenItsRulesChangeAtTheSameCount() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			SidebarSection.Accordion accordion = new SidebarSection.Accordion(true);
			SidebarSection rules = accordion.create("exclusions", "Excluded items");
			javax.swing.JPanel editor = new javax.swing.JPanel();
			editor.add(rules);
			rules.setSummary(java.util.Arrays.asList(4151));
			assertTrue(rules.unseen());
			rules.setExpanded(true);
			accordion.setOpen(true);
			assertFalse("Seen once open", rules.unseen());
			accordion.setOpen(false);
			rules.setSummary(java.util.Arrays.asList(4587));
			assertTrue("Another item at the same count is new", rules.unseen());
			rules.setSummary(java.util.Arrays.asList(4151));
			assertFalse("Back to what was seen", rules.unseen());
		});
	}

	@Test
	public void independentSectionsOpenAndCloseOnTheirOwn() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			SidebarSection.Accordion accordion = new SidebarSection.Accordion(true);
			SidebarSection first = accordion.create("first", "First");
			SidebarSection second = accordion.create("second", "Second");
			first.setExpanded(true);
			second.setExpanded(true);
			assertTrue(first.getContent().isVisible());
			second.setExpanded(false);
			assertTrue(first.getContent().isVisible());
			assertFalse(second.getContent().isVisible());
		});
	}
}
