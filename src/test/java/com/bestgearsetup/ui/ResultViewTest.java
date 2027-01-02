package com.bestgearsetup.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.bestgearsetup.calc.TestFactories;
import com.bestgearsetup.supplies.RuneUse;
import com.bestgearsetup.BestGearSetupPlugin;
import com.bestgearsetup.data.ItemCosts;
import com.bestgearsetup.SearchResults;
import com.bestgearsetup.TestResults;
import com.bestgearsetup.calc.Style;
import com.bestgearsetup.calc.Context;
import com.bestgearsetup.calc.CombatModifiers;
import com.bestgearsetup.calc.Dps;
import com.bestgearsetup.calc.Optimizer;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.supplies.Supplies.Supply;
import com.bestgearsetup.calc.Overheads;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.calc.SupportSpell;
import com.bestgearsetup.calc.Thrall;
import com.bestgearsetup.calc.Levels;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Potion;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.data.Spell;
import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.Test;

public class ResultViewTest
{
	@org.junit.Before public void trackTips() { HoverTextLengthTest.trackTips(); }
	@org.junit.After public void tipsAreShort() throws Exception { HoverTextLengthTest.assertTrackedTipsShort(); }

	@Test
	public void runesRowListsExpectedCountsPerKill() throws Exception
	{
		Setup setup = setup("ice barrage", "kodai wand", 4, Collections.emptySet());
		RuneUse runes = RuneUse.of(setup, 200, 99, 99);
		SwingUtilities.invokeAndWait(() ->
		{
			JPanel box = view(200).statsBox(setup.getDps(), null, runes, false, false);
			assertEquals("<html>Runes/kill: 56.7 death, 28.3 blood</html>", named(box, "runesPerKill").getText());
			assertNull(named(box, "supportRunesPerKill"));
			assertTrue(named(box, "runesPerKill").getToolTipText().contains("Expected per kill"));
		});
	}

	@Test
	public void supportRowIsSeparate() throws Exception
	{
		Setup setup = setup(null, "abyssal whip", 2, EnumSet.of(SupportSpell.THRALL));
		RuneUse runes = RuneUse.of(setup, 100, 99, 99);
		SwingUtilities.invokeAndWait(() ->
		{
			JPanel box = view(100).statsBox(setup.getDps(), Thrall.GREATER, runes, false, false);
			assertEquals("<html>Support/kill: 8.4 fire, 4.2 blood, 0.8 cosmic</html>",
				named(box, "supportRunesPerKill").getText());
			assertNull(named(box, "runesPerKill"));
			assertTrue(named(box, "supportRunesPerKill").getToolTipText()
				.contains("without the Master Combat Achievements reward"));
		});
	}

	@Test
	public void tinyCountsShowAsLessThanATenth() throws Exception
	{
		Setup setup = setup("dark demonbane", "purging staff", 5,
			EnumSet.of(SupportSpell.MARK_OF_DARKNESS));
		RuneUse runes = RuneUse.of(setup, 200, 99, 99);
		SwingUtilities.invokeAndWait(() -> assertEquals("<html>Support/kill: <0.1 soul, <0.1 cosmic</html>",
			named(view(200).statsBox(setup.getDps(), null, runes, false, false), "supportRunesPerKill").getText()));
	}

	@Test
	public void sunfireLabelsFire() throws Exception
	{
		Setup setup = setup("fire surge", "magic staff", 5, Collections.emptySet());
		RuneUse runes = RuneUse.of(setup, 200, 99, 99);
		SwingUtilities.invokeAndWait(() -> assertTrue(named(view(200).statsBox(setup.getDps(), null,
			runes, true, false), "runesPerKill").getText().contains("fire/sunfire")));
	}

	@Test
	public void poweredStaffSaysChargesAreNotCounted() throws Exception
	{
		Dps dps = dps(5);
		SwingUtilities.invokeAndWait(() -> assertEquals("<html>Runes/kill: uses charges, not counted</html>",
			named(view(100).statsBox(dps, null, RuneUse.of(null, 100, 99, 99), false, true),
				"runesPerKill").getText()));
	}

	@Test
	public void noRowsWithoutRunes() throws Exception
	{
		Dps dps = dps(5);
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = view(100);
			assertNull(named(view.statsBox(dps, null, null, false, false), "runesPerKill"));
			assertNull(named(view.statsBox(dps, null, null, false, false), "supportRunesPerKill"));
			JPanel empty = view.statsBox(dps, null, RuneUse.of(null, 100, 99, 99), false, false);
			assertNull(named(empty, "runesPerKill"));
			assertNull(named(empty, "supportRunesPerKill"));
		});
	}

	@Test
	public void tripLinesShowCombatTimePrayerAndSupplies() throws Exception
	{
		Outfit loadout = new Outfit();
		Setup setup = new Setup(Combat.MELEE, loadout, dps(5), 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null);
		java.util.List<com.bestgearsetup.supplies.Supplies.Supply> supplies = Collections.singletonList(
			new com.bestgearsetup.supplies.Supplies.Supply("Prayer potion", Collections.singletonList(2434), 3));
		SwingUtilities.invokeAndWait(() ->
		{
			JPanel box = view(100, "vorkath (post-quest)").statsBox(dps(5), null, null, false, false);
			view(100, "vorkath (post-quest)").addTripLines(box, setup, 30, supplies);
			// 30 kills of 100 HP at 5 DPS.
			assertEquals("<html>Trip combat: ~10m 00s</html>", named(box, "tripCombatTime").getText());
			assertTrue(named(box, "prayerPerKill").getText().contains("Prayer/kill: ~6.7 points"));
			assertTrue(named(box, "tripSupplies").getText().contains("Supplies: 3 Prayer potion"));
			// A rule opens the trip lines and another the overhead advice; lines within a group have none.
			assertNotNull(named(box, "tripCombatTime").getBorder());
			assertNull(named(box, "prayerPerKill").getBorder());
			assertNull(named(box, "tripSupplies").getBorder());
			assertNotNull(named(box, "protectionPrayer").getBorder());
			assertTrue(named(box, "protectionPrayer").getText().contains("Overhead: Protect from Magic</b>: "));
			JPanel single = view(100).statsBox(dps(5), null, null, false, false);
			view(100).addTripLines(single, setup, 1, Collections.emptyList());
			assertNull(named(single, "tripCombatTime"));
			assertNull(named(single, "tripSupplies"));
			// Raid targets show their overhead but no trip lines.
			Monster tekton = new Monster();
			tekton.setName("tekton (normal)");
			tekton.setHitpoints(100);
			Monster.Attribute xerician = new Monster.Attribute();
			xerician.setName("xerician");
			tekton.setAttributes(Collections.singletonList(xerician));
			ResultView raid = view(tekton);
			JPanel raidBox = raid.statsBox(dps(5), null, null, false, false);
			raid.addTripLines(raidBox, setup, 30, Collections.emptyList());
			assertNull(named(raidBox, "tripCombatTime"));
			assertNull(named(raidBox, "prayerPerKill"));
			// More supplies than one inventory holds get a warning.
			JPanel full = view(100, "vorkath (post-quest)").statsBox(dps(5), null, null, false, false);
			view(100, "vorkath (post-quest)").addTripLines(full, setup, 30, Collections.singletonList(
				new com.bestgearsetup.supplies.Supplies.Supply("Prayer potion", Collections.singletonList(2434), 29)));
			assertNotNull(named(full, "tripOverflow"));
		});
		assertEquals("1h 05m", ResultView.duration(3900));
	}

	@Test
	public void theStatsBoxOpensOnItsDpsLineAndTogglesOnAClick() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView.statsOpen = false;
			ResultView view = view(100, "vorkath (post-quest)");
			JPanel box = view.statsBox(dps(5), null, null, false, false);
			view.addTripLines(box, new Setup(Combat.MELEE, new Outfit(), dps(5), 0, 0, Collections.emptySet(),
				Collections.emptySet(), null, null), 1, Collections.emptyList());
			ResultView.collapsible(box);
			JLabel head = named(box, "statsToggle");
			assertTrue(head.isVisible());
			assertTrue(!named(box, "protectionPrayer").isVisible());
			press(head);
			assertTrue(named(box, "protectionPrayer").isVisible());
			press(head);
			assertTrue(!named(box, "protectionPrayer").isVisible());
		});
	}

	private static void press(Component c)
	{
		for (java.awt.event.MouseListener l : c.getMouseListeners())
			l.mousePressed(new java.awt.event.MouseEvent(c, java.awt.event.MouseEvent.MOUSE_PRESSED, 0, 0, 1, 1, 1, false));
	}

	@Test
	public void theOverheadIconCarriesTheWikiAdviceAndItsExclusions() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = view(100);
			Overheads.Advice vorkath = Overheads.recommend(monster("vorkath (post-quest)"), Combat.MELEE);
			javax.swing.JComponent icon = view.overheadIcon(vorkath);
			assertEquals("overheadIcon", icon.getName());
			assertTrue(icon.getToolTipText().contains("Overhead: Protect from Magic</b>: "));
			assertEquals(1, icon.getComponentPopupMenu().getComponentCount());
			// A note opening with the summary continues it rather than repeating "None needed".
			String dragon = view.overheadIcon(Overheads.recommend(monster("steel dragon (level 246 (task only))"), Combat.MAGIC))
				.getToolTipText();
			assertTrue(dragon, dragon.contains("Overhead: None needed</b> at range: "));
			javax.swing.JComponent bloat = view.overheadIcon(Overheads.recommend(monster("pestilent bloat (normal)"), Combat.MELEE));
			assertTrue(bloat.getToolTipText(), bloat.getToolTipText().contains("Overhead: None needed</b>: step out"));
			assertNull(bloat.getComponentPopupMenu());
			// Excluding the advised overhead says so and offers it back.
			javax.swing.JComponent excluded = view.overheadIcon(vorkath.without(Collections.singleton("protect from magic")));
			assertTrue(excluded.getToolTipText().contains("Overhead: No overhead</b>"));
			assertTrue(excluded.getToolTipText().contains("Protect from Magic excluded in Rules."));
			assertEquals("Allow Protect from Magic",
				((javax.swing.JMenuItem) excluded.getComponentPopupMenu().getComponent(0)).getText());
		});
	}

	private static Monster monster(String name)
	{
		Monster monster = new Monster();
		monster.setName(name);
		return monster;
	}

	private static ResultView view(int hp)
	{
		return view(hp, null);
	}

	private static ResultView view(int hp, String name)
	{
		Monster monster = new Monster();
		if (name != null)
			monster.setName(name);
		monster.setHitpoints(hp);
		return view(monster);
	}

	private static ResultView view(Monster monster)
	{
		int hp = monster.getHitpoints();
		SearchResults results = com.bestgearsetup.TestResults.of(monster, hp, Collections.emptyMap(), Collections.emptyList(),
			Collections.emptyMap(), Collections.emptyMap(), false);
		return new ResultView(results, null, null, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
	}

	private static Setup setup(String spellName, String weapon, double dps, java.util.Set<SupportSpell> support)
	{
		Outfit loadout = new Outfit();
		Gear item = new Gear();
		item.setName(weapon);
		loadout.set(Slot.WEAPON, item);
		if (spellName != null)
		{
			Spell spell = new Spell();
			spell.setName(spellName);
			loadout.setSpell(spell);
		}
		return new Setup(spellName == null ? Combat.MELEE : Combat.MAGIC,
			loadout, dps(dps), 0, 0, Collections.emptySet(), support, null,
			support.contains(SupportSpell.THRALL) ? Thrall.GREATER : null);
	}

	private static Dps dps(double value)
	{
		return new Dps(value, 10, 0.5, 5, 4.8, null, value, 1, 5);
	}

	private static JLabel named(JPanel box, String name)
	{
		for (Component component : box.getComponents())
		{
			if (component instanceof JLabel && name.equals(component.getName()))
			{
				return (JLabel) component;
			}
		}
		return null;
	}

	@Test
	public void killTimeUsesEffectiveStartingHitpoints() throws Exception
	{
		Monster monster = new Monster();
		monster.setHitpoints(750);
		for (int selected : new int[]{100, 0, 1000})
		{
			Context ctx = TestFactories.combatContext(monster, Levels.maxed(), false, false, null)
				.withModifiers(CombatModifiers.builder().monsterHitpoints(selected).build());
			int starting = selected == 100 ? 100 : 750;
			assertEquals(starting, ctx.getTargetHitpoints());
			SearchResults results = com.bestgearsetup.TestResults.of(monster, ctx.getTargetHitpoints(), Collections.emptyMap(),
				Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), false);
			SwingUtilities.invokeAndWait(() ->
			{
				ResultView view = new ResultView(results, null, null, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
				JPanel box = view.statsBox(new Dps(2, 10, 0.5, 4, 4.8, null), null, null, false, false);
				boolean found = false;
				for (Component component : box.getComponents())
				{
					if (component instanceof JLabel && ((JLabel) component).getText().contains("TTK:"))
					{
						assertEquals("<html>TTK: ~" + starting / 2 + "s</html>", ((JLabel) component).getText());
						found = true;
					}
				}
				assertTrue(found);
				assertTrue("No thrall line unless the setup includes one", label(box, "Incl. thrall") == null);
				JPanel withThrall = view.statsBox(new Dps(2, 10, 0.5, 4, 4.8, null), Thrall.SUPERIOR, null, false, false);
				assertEquals("<html>Incl. thrall: +0.42</html>", label(withThrall, "Incl. thrall").getText());
				assertTrue(label(withThrall, "Incl. thrall").getToolTipText().startsWith("Superior ghostly thrall"));
			});
		}
	}

	@Test
	public void noFixedHealthShowsDamageWithoutKillEstimates() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			JPanel box = view(0).statsBox(dps(8), null, null, false, true);
			assertNotNull(label(box, "DPS:"));
			assertNotNull(label(box, "No fixed HP"));
			assertNull(label(box, "TTK:"));
			assertNull(label(box, "KPH:"));
			assertNull(named(box, "runesPerKill"));
			view(0).addTripLines(box, setup(null, "whip", 8, Collections.emptySet()), 5, Collections.emptyList());
			assertNull(named(box, "tripCombatTime"));
		});
	}

	@Test
	public void ttkKeepsADecimalOnlyBelowTenSeconds() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = view(100);
			assertEquals("<html>TTK: ~8.0s</html>", label(view.statsBox(dps(12.5), null, null, false, false), "TTK:").getText());
			// 9.97s rounds to 10, so it drops the decimal like 10s does.
			assertEquals("<html>TTK: ~10s</html>", label(view.statsBox(dps(10.03), null, null, false, false), "TTK:").getText());
			assertEquals("<html>TTK: ~13s</html>", label(view.statsBox(dps(8), null, null, false, false), "TTK:").getText());
		});
	}

	@Test
	public void costLineNamesWhatYouOwn() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			JPanel box = view(100).costBox(new Outfit(), null);
			String text = ((JLabel) box.getComponent(0)).getText();
			assertTrue(text, text.contains(" (own <font color='#6BD56B'>0</font>)<br>To buy: "));
		});
	}

	@Test
	public void costBoxCountsAmmoShopCurrencyAndUnpricedItemsOnce() throws Exception
	{
		BestGearSetupPlugin plugin = mock(BestGearSetupPlugin.class);
		Gear arrows = new Gear();
		arrows.setId(1);
		arrows.setSlot(Slot.AMMO);
		arrows.setRangedStr(1);
		Gear shop = new Gear();
		shop.setId(2);
		Gear unknown = new Gear();
		unknown.setId(3);
		Outfit outfit = new Outfit();
		outfit.set(Slot.AMMO, arrows);
		outfit.set(Slot.HEAD, shop);
		outfit.set(Slot.FEET, unknown);
		when(plugin.owns(arrows)).thenReturn(true);
		when(plugin.heldQuantity(arrows)).thenReturn(4L);
		when(plugin.price(arrows)).thenReturn(5L);
		when(plugin.shopCurrency(shop)).thenReturn("75 Tokkul");
		when(plugin.price(unknown)).thenReturn(ItemCosts.UNKNOWN);
		SearchResults results = TestResults.of(new Monster(), 100, Collections.emptyMap(), Collections.emptyList(),
			Collections.emptyMap(), Collections.emptyMap(), false);
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = new ResultView(results, plugin, null, null, null, 10, null, Collections.emptyMap(), (style, id) -> { });
			String text = ((JLabel) view.costBox(outfit, null).getComponent(0)).getText();
			assertTrue(text, text.contains(">50</font>"));
			assertTrue(text, text.contains(">20</font>"));
			assertTrue(text, text.contains(">30 + 75 Tokkul</font>"));
			assertTrue(text, text.contains("1 unpriced"));
		});
		verify(plugin).owns(arrows);
		verify(plugin).owns(shop);
		verify(plugin).owns(unknown);
	}

	@Test
	public void atlatlAddsOnlyTheStrengthBoost()
	{
		Map<Combat, List<Potion>> potions = new EnumMap<>(Combat.class);
		potions.put(Combat.RANGED, Collections.singletonList(potion(2444, "ranging potion", "ranged")));
		potions.put(Combat.MELEE, Arrays.asList(potion(2436, "super attack", "attack"),
			potion(2440, "super strength", "strength")));
		SearchResults results = TestResults.of(new Monster(), 100, Collections.emptyMap(), Collections.emptyList(),
			Collections.emptyMap(), potions, false);
		List<String> atlatl = new ArrayList<>();
		ResultView.potionsFor(results, Style.Type.ATLATL, Combat.RANGED).forEach(p -> atlatl.add(p.getName()));
		assertEquals(Arrays.asList("ranging potion", "super strength"), atlatl);
		assertEquals(1, ResultView.potionsFor(results, Style.Type.RANGED, Combat.RANGED).size());
	}

	private static Potion potion(int id, String name, String skill)
	{
		Potion p = new Potion();
		p.setId(id);
		p.setName(name);
		p.setSkill(skill);
		return p;
	}

	private static JLabel label(JPanel box, String text)
	{
		for (Component component : box.getComponents())
		{
			if (component instanceof JLabel && ((JLabel) component).getText().contains(text))
			{
				return (JLabel) component;
			}
		}
		return null;
	}

	@Test
	public void setupClickRestoresWeaponByIdAndFallsBackWhenMissing() throws Exception
	{
		BestGearSetupPlugin plugin = mock(BestGearSetupPlugin.class);
		when(plugin.getOwnedItems()).thenReturn(mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = mock(net.runelite.client.game.ItemManager.class);
		when(images.getImage(org.mockito.ArgumentMatchers.anyInt())).thenReturn(mock(net.runelite.client.util.AsyncBufferedImage.class));
		Map<String, String> profile = new java.util.HashMap<>();
		when(plugin.setting(any())).thenAnswer(call -> profile.get(call.getArgument(0)));
		org.mockito.Mockito.doAnswer(call -> profile.put(call.getArgument(0), call.getArgument(1))).when(plugin).setConfig(any(), any());
		SwingUtilities.invokeAndWait(() ->
		{
			SearchResults results = styles();
			Setup other = styleSetup("hammer", 4);
			other.getLoadout().getWeapon().setId(101);
			results.getByType().put(Style.Type.CRUSH, List.of(best(results, Style.Type.CRUSH), other));
			SetupPicks picks = new SetupPicks(plugin, results.getMonster());
			ResultView view = new ResultView(results, plugin, images, null, null, 0, null, picks.weapons, picks::save);
			assertTrue(profile.isEmpty());
			Component row = all(view).stream().filter(c -> c instanceof JLabel && "Hammer".equals(((JLabel) c).getText()))
				.findFirst().get().getParent();
			row.dispatchEvent(new java.awt.event.MouseEvent(row, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			assertEquals(other, highlighted(plugin));
			SetupPicks restored = new SetupPicks(plugin, results.getMonster());
			assertEquals(Style.Type.CRUSH, restored.latest);
			assertEquals(Integer.valueOf(101), restored.weapons.get(Style.Type.CRUSH));
			new ResultView(results, plugin, images, null, null, 0, restored.latest, restored.weapons, restored::save);
			assertEquals(other, highlighted(plugin));
			SearchResults missing = styles();
			new ResultView(missing, plugin, images, null, null, 0, restored.latest, restored.weapons, restored::save);
			assertEquals(best(missing, Style.Type.CRUSH), highlighted(plugin));
			assertEquals(Integer.valueOf(101), restored.weapons.get(Style.Type.CRUSH));
			// Clicking the best row again drops the pick: later results open on whatever is then best.
			ResultView again = new ResultView(results, plugin, images, null, null, 0, restored.latest, restored.weapons, restored::save);
			String bestName = best(results, Style.Type.CRUSH).getLoadout().getWeapon().getName();
			Component top = all(again).stream().filter(c -> c instanceof JLabel && bestName.equalsIgnoreCase(((JLabel) c).getText())
				&& c.getParent().getMouseListeners().length > 0).findFirst().get().getParent();
			top.dispatchEvent(new java.awt.event.MouseEvent(top, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			assertEquals(best(results, Style.Type.CRUSH), highlighted(plugin));
			SetupPicks dropped = new SetupPicks(plugin, results.getMonster());
			assertEquals(Style.Type.CRUSH, dropped.latest);
			assertEquals(Integer.valueOf(-1), dropped.weapons.get(Style.Type.CRUSH));
			// With the hammer now ranked first and the old best still offered, a kept weapon would reopen the old best.
			SearchResults reranked = styles();
			reranked.getByType().put(Style.Type.CRUSH, List.of(other, best(results, Style.Type.CRUSH)));
			new ResultView(reranked, plugin, images, null, null, 0, dropped.latest, dropped.weapons, dropped::save);
			assertEquals(other, highlighted(plugin));
		});
	}

	@Test
	public void shellbaneShowsWornWeightBesideTheGear() throws Exception
	{
		BestGearSetupPlugin plugin = mock(BestGearSetupPlugin.class);
		when(plugin.getOwnedItems()).thenReturn(mock(com.bestgearsetup.account.OwnedItems.class));
		var images = mock(net.runelite.client.game.ItemManager.class);
		when(images.getImage(org.mockito.ArgumentMatchers.anyInt()))
			.thenReturn(mock(net.runelite.client.util.AsyncBufferedImage.class));
		SwingUtilities.invokeAndWait(() ->
		{
			SearchResults results = styles();
			results.getMonster().setName("shellbane gryphon (post-quest)");
			Outfit kit = best(results, Style.Type.CRUSH).getLoadout();
			kit.getWeapon().setId(10887);
			Gear shell = new Gear();
			shell.setId(31398);
			shell.setSlot(Slot.CAPE);
			shell.setName("tortugan shield");
			kit.set(Slot.CAPE, shell);
			ResultView view = new ResultView(results, plugin, images, null, null, 0, null, Map.of(), (type, id) -> { });
			assertTrue(hasText(view, "Worn: 40.0 kg (min 40 kg)"));
		});
	}

	@Test
	public void aRecalculationOpensOnThePickedStyle() throws Exception
	{
		com.bestgearsetup.BestGearSetupPlugin plugin = org.mockito.Mockito.mock(com.bestgearsetup.BestGearSetupPlugin.class);
		org.mockito.Mockito.when(plugin.getOwnedItems()).thenReturn(org.mockito.Mockito.mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(images.getImage(org.mockito.ArgumentMatchers.anyInt()))
			.thenReturn(org.mockito.Mockito.mock(net.runelite.client.util.AsyncBufferedImage.class));
		java.util.List<Style.Type> picked = new java.util.ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			SearchResults results = styles();
			ResultView view = new ResultView(results, plugin, images, null, null, 0, null, Collections.emptyMap(), (type, id) -> picked.add(type));
			assertEquals(best(results, Style.Type.CRUSH), highlighted(plugin));
			Component stab = all(view).stream().filter(c -> c instanceof javax.swing.JComponent
				&& String.valueOf(((javax.swing.JComponent) c).getToolTipText()).startsWith("Stab:")).findFirst().get();
			stab.dispatchEvent(new java.awt.event.MouseEvent(stab, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			assertEquals(Collections.singletonList(Style.Type.STAB), picked);
			assertEquals(best(results, Style.Type.STAB), highlighted(plugin));

			SearchResults recalculated = styles();
			new ResultView(recalculated, plugin, images, null, null, 0, Style.Type.STAB, Collections.emptyMap(), (type, id) -> picked.add(type));
			assertEquals(best(recalculated, Style.Type.STAB), highlighted(plugin));
			new ResultView(recalculated, plugin, images, null, null, 0, Style.Type.MAGIC, Collections.emptyMap(), (type, id) -> picked.add(type));
			assertEquals("A kept style these results lack opens on the best one", best(recalculated, Style.Type.CRUSH),
				highlighted(plugin));
		});
	}

	/** Each style tab gives its share of that style's Best in slot DPS once the comparison is in; none without one. */
	@Test
	public void styleTabsShowTheirPercentageOfBestInSlot() throws Exception
	{
		assertEquals(82, ResultView.percentOf(4.1, 5));
		assertEquals("never over 100", 100, ResultView.percentOf(6, 5));
		assertEquals("no Best in slot setup", -1, ResultView.percentOf(3, 0));
		com.bestgearsetup.BestGearSetupPlugin plugin = org.mockito.Mockito.mock(com.bestgearsetup.BestGearSetupPlugin.class);
		org.mockito.Mockito.when(plugin.getOwnedItems()).thenReturn(org.mockito.Mockito.mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(images.getImage(org.mockito.ArgumentMatchers.anyInt()))
			.thenReturn(org.mockito.Mockito.mock(net.runelite.client.util.AsyncBufferedImage.class));
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = new ResultView(styles(), plugin, images, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
			assertEquals("Crush: 5.00 DPS with Mace", tabTip(view, "Crush:"));
			Map<Style.Type, List<Setup>> best = new EnumMap<>(Style.Type.class);
			best.put(Style.Type.CRUSH, Collections.singletonList(styleSetup("maul", 8)));
			view.compareWith(best, false, null);
			assertEquals("Crush: 5.00 DPS, 63% of Best in slot", tabTip(view, "Crush:"));
			assertEquals("Stab: 3.00 DPS with Spear", tabTip(view, "Stab:"));
			view.compareWith(best, true, null);
			assertEquals("Crush: 5.00 DPS, 63% of GE Best in slot", tabTip(view, "Crush:"));
			verify(images).getImage(net.runelite.api.gameval.ItemID.WHITE_WARHAMMER);
			verify(images).getImage(net.runelite.api.gameval.ItemID.WHITE_DAGGER);
		});
	}

	/** Holding the button shows the style's Best in slot setup; releasing it shows the found one again. The bank keeps it. */
	@Test
	public void holdingTheButtonShowsBestInSlotUntilReleased() throws Exception
	{
		com.bestgearsetup.BestGearSetupPlugin plugin = org.mockito.Mockito.mock(com.bestgearsetup.BestGearSetupPlugin.class);
		org.mockito.Mockito.when(plugin.getOwnedItems()).thenReturn(org.mockito.Mockito.mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(images.getImage(org.mockito.ArgumentMatchers.anyInt()))
			.thenReturn(org.mockito.Mockito.mock(net.runelite.client.util.AsyncBufferedImage.class));
		SwingUtilities.invokeAndWait(() ->
		{
			SearchResults results = styles();
			ResultView view = new ResultView(results, plugin, images, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
			assertTrue("no comparison yet", all(view).stream().noneMatch(c -> "showBestInSlot".equals(c.getName())));
			Setup found = best(results, Style.Type.CRUSH);
			assertEquals(found, highlighted(plugin));
			Map<Style.Type, List<Setup>> best = new EnumMap<>(Style.Type.class);
			best.put(Style.Type.CRUSH, Collections.singletonList(styleSetup("maul", 8)));
			view.compareWith(best, true, null);
			javax.swing.JButton button = (javax.swing.JButton) all(view).stream()
				.filter(c -> "showBestInSlot".equals(c.getName())).findFirst().get();
			assertTrue("beside the helmet", button.getParent().getParent() instanceof EquipmentGrid);
			assertEquals("Hold to see GE Best in slot", button.getToolTipText());
			press(button);
			assertEquals("Showing GE Best in slot", button.getToolTipText());
			assertTrue(shownDps(view).contains("DPS: 8.00"));
			for (java.awt.event.MouseListener l : button.getMouseListeners())
				l.mouseReleased(new java.awt.event.MouseEvent(button, java.awt.event.MouseEvent.MOUSE_RELEASED, 0, 0, 1, 1, 1, false));
			assertTrue(shownDps(view).contains("DPS: 5.00"));
			assertEquals("Hold to see GE Best in slot", button.getToolTipText());
			org.mockito.Mockito.verify(plugin, org.mockito.Mockito.never())
				.setBankHighlightedSetup(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean());
		});
	}

	/** A release that never arrives (focus lost while held) leaves nothing stuck: a tab click or a refresh ends the peek. */
	@Test
	public void aLostReleaseDoesNotLeaveBestInSlotShown() throws Exception
	{
		com.bestgearsetup.BestGearSetupPlugin plugin = org.mockito.Mockito.mock(com.bestgearsetup.BestGearSetupPlugin.class);
		org.mockito.Mockito.when(plugin.getOwnedItems()).thenReturn(org.mockito.Mockito.mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(images.getImage(org.mockito.ArgumentMatchers.anyInt()))
			.thenReturn(org.mockito.Mockito.mock(net.runelite.client.util.AsyncBufferedImage.class));
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = new ResultView(styles(), plugin, images, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
			Map<Style.Type, List<Setup>> best = new EnumMap<>(Style.Type.class);
			best.put(Style.Type.CRUSH, Collections.singletonList(styleSetup("maul", 8)));
			best.put(Style.Type.STAB, Collections.singletonList(styleSetup("lance", 7)));
			view.compareWith(best, false, null);
			javax.swing.JButton button = (javax.swing.JButton) all(view).stream()
				.filter(c -> "showBestInSlot".equals(c.getName())).findFirst().get();
			press(button);
			view.refreshSupplies();
			assertTrue(shownDps(view).contains("DPS: 5.00"));
			assertEquals("Hold to see Best in slot", button.getToolTipText());
			press(button);
			Component stab = all(view).stream().filter(c -> c instanceof javax.swing.JComponent
				&& String.valueOf(((javax.swing.JComponent) c).getToolTipText()).startsWith("Stab:")).findFirst().get();
			stab.dispatchEvent(new java.awt.event.MouseEvent(stab, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			assertTrue(shownDps(view).contains("DPS: 3.00"));
			// The next hold peeks again, and its release returns to the tab now shown.
			press(button);
			assertTrue(shownDps(view).contains("DPS: 7.00"));
			for (java.awt.event.MouseListener l : button.getMouseListeners())
				l.mouseReleased(new java.awt.event.MouseEvent(button, java.awt.event.MouseEvent.MOUSE_RELEASED, 0, 0, 1, 1, 1, false));
			assertTrue(shownDps(view).contains("DPS: 3.00"));
		});
	}

	/** A supplies refresh (Kills per trip, Food fill, a theme change) keeps the open swaps. */
	@Test
	public void aSuppliesRefreshKeepsTheOpenSwaps() throws Exception
	{
		com.bestgearsetup.BestGearSetupPlugin plugin = org.mockito.Mockito.mock(com.bestgearsetup.BestGearSetupPlugin.class);
		org.mockito.Mockito.when(plugin.getOwnedItems()).thenReturn(org.mockito.Mockito.mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(images.getImage(org.mockito.ArgumentMatchers.anyInt()))
			.thenReturn(org.mockito.Mockito.mock(net.runelite.client.util.AsyncBufferedImage.class));
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = new ResultView(styles(), plugin, images, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
			openWeapon(view);
			assertTrue(hasText(view, "Weapon swaps"));
			org.mockito.Mockito.clearInvocations(plugin);
			view.refreshSupplies();
			verify(plugin).tripSupplies(any(), any(), any());
			assertTrue(hasText(view, "Weapon swaps"));
			assertFalse(hasText(view, "Working out swaps"));
		});
	}

	@Test
	public void slotChangesAndComparisonsKeepTheThemedGridAndStats() throws Exception
	{
		BestGearSetupPlugin plugin = mock(BestGearSetupPlugin.class);
		when(plugin.getOwnedItems()).thenReturn(mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = mock(net.runelite.client.game.ItemManager.class);
		when(images.getImage(org.mockito.ArgumentMatchers.anyInt())).thenReturn(mock(net.runelite.client.util.AsyncBufferedImage.class));
		SwingUtilities.invokeAndWait(() ->
		{
			Theme previous = Theme.current();
			try
			{
				Theme.use(Theme.FORGED);
				ResultView view = new ResultView(styles(), plugin, images, null, null, 0, null, Collections.emptyMap(), (style, id) -> { });
				Component grid = all(view).stream().filter(EquipmentGrid.class::isInstance).findFirst().get();
				Component stats = all(view).stream().filter(c -> "statsToggle".equals(c.getName())).findFirst().get();
				openWeapon(view);
				assertTrue(hasText(view, "Weapon swaps"));
				assertEquals(Theme.color("panel"), grid.getParent().getBackground());
				view.compareWith(Map.of(Style.Type.CRUSH, List.of(styleSetup("maul", 8))), false, null);
				assertTrue(hasText(view, "Weapon swaps"));
				assertTrue(all(view).contains(grid));
				openWeapon(view);
				assertFalse(hasText(view, "Weapon swaps"));
				assertTrue(all(view).contains(stats));
				assertTrue(all(view).contains(grid));
			}
			finally
			{
				Theme.use(previous);
			}
		});
	}

	private static void openWeapon(ResultView view)
	{
		Component weapon = all(view).stream().filter(c -> c instanceof EquipmentGrid).map(c -> ((EquipmentGrid) c).getComponent(6))
			.findFirst().get();
		weapon.dispatchEvent(new java.awt.event.MouseEvent(weapon, java.awt.event.MouseEvent.MOUSE_CLICKED, 0,
			java.awt.event.InputEvent.BUTTON1_DOWN_MASK, 1, 1, 1, false, java.awt.event.MouseEvent.BUTTON1));
	}

	@Test
	public void shortTripsAdvertiseOffensiveOrProtectionPrayerWithoutPackingARefill() throws Exception
	{
		var prayer = new com.bestgearsetup.data.OffensivePrayer("Piety", 20, 23, 70, 70);
		for (SearchResults results : List.of(
			TestResults.of(new Monster(), 1, styles().getByType(), List.of(), Map.of(Combat.MELEE, prayer), Map.of(), false),
			TestResults.of(monster("vorkath (post-quest)"), 1, styles().getByType(), List.of(), Map.of(), Map.of(), false)))
		{
			var plugin = mock(BestGearSetupPlugin.class);
			when(plugin.getOwnedItems()).thenReturn(mock(com.bestgearsetup.account.OwnedItems.class));
			var images = mock(net.runelite.client.game.ItemManager.class);
			when(images.getImage(org.mockito.ArgumentMatchers.anyInt())).thenReturn(mock(net.runelite.client.util.AsyncBufferedImage.class));
			SwingUtilities.invokeAndWait(() -> new ResultView(results, plugin, images, null, null, 0, null, Map.of(), (type, id) -> { }));
			verify(plugin).setBankHighlightedSetup(best(results, Style.Type.CRUSH), List.of(), List.of(), true);
		}
	}

	@Test
	public void refreshingASwapKeepsItsSuppliesSeparateFromTheBank() throws Exception
	{
		BestGearSetupPlugin plugin = mock(BestGearSetupPlugin.class);
		when(plugin.getOwnedItems()).thenReturn(mock(com.bestgearsetup.account.OwnedItems.class));
		net.runelite.client.game.ItemManager images = mock(net.runelite.client.game.ItemManager.class);
		when(images.getImage(org.mockito.ArgumentMatchers.anyInt())).thenReturn(mock(net.runelite.client.util.AsyncBufferedImage.class));
		SearchResults results = org.mockito.Mockito.spy(styles());
		Setup found = best(results, Style.Type.CRUSH);
		Setup swap = styleSetup("maul", 4);
		Optimizer optimizer = mock(Optimizer.class);
		when(results.getRecalculators()).thenReturn(type -> optimizer);
		when(optimizer.swaps(found, Slot.WEAPON, 4, "")).thenReturn(List.of(styleSetup("hammer", 6), swap));
		List<Supply> bank = List.of(new Supply("Prayer potion", List.of(2434), 1));
		List<Supply> preview = List.of(new Supply("Shark", List.of(385), 2));
		when(plugin.tripSupplies(found, results, List.of())).thenReturn(bank);
		when(plugin.tripSupplies(swap, results, List.of())).thenReturn(preview);
		org.mockito.Mockito.doAnswer(call ->
		{
			call.<Runnable>getArgument(0).run();
			return null;
		}).when(plugin).offThread(any(), any());

		ResultView[] views = new ResultView[1];
		SwingUtilities.invokeAndWait(() ->
		{
			views[0] = new ResultView(results, plugin, images, null, null, 0, null, Collections.emptyMap(), (type, id) -> { });
			openWeapon(views[0]);
			// The pending swap search belongs to the original setup, even while Best in slot is held.
			views[0].compareWith(Map.of(Style.Type.CRUSH, List.of(styleSetup("club", 8))), false, null);
			press(all(views[0]).stream().filter(c -> "showBestInSlot".equals(c.getName())).findFirst().get());
			assertFalse(hasText(views[0], "Weapon swaps"));
		});
		// The swap callback runs on the event queue before this second dispatch.
		SwingUtilities.invokeAndWait(() ->
		{
			ResultView view = views[0];
			assertFalse(hasText(view, "Weapon swaps"));
			Component button = all(view).stream().filter(c -> "showBestInSlot".equals(c.getName())).findFirst().get();
			for (java.awt.event.MouseListener listener : button.getMouseListeners())
				listener.mouseReleased(new java.awt.event.MouseEvent(button, java.awt.event.MouseEvent.MOUSE_RELEASED, 0, 0, 1, 1, 1, false));
			verify(optimizer).swaps(found, Slot.WEAPON, 4, "");
			List<String> rows = new ArrayList<>();
			for (Component c : all(view))
			{
				if (c instanceof JLabel && List.of("Hammer", "Mace", "Maul").contains(String.valueOf(((JLabel) c).getText())))
					rows.add(((JLabel) c).getText());
			}
			assertEquals(List.of("Hammer", "Mace", "Maul"), rows);
			Component row = all(view).stream().filter(c -> c instanceof JPanel
				&& "4.00 DPS with Maul instead".equals(((JPanel) c).getToolTipText())).findFirst().get();
			row.dispatchEvent(new java.awt.event.MouseEvent(row, java.awt.event.MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false));
			org.mockito.Mockito.clearInvocations(plugin);
			view.refreshSupplies();
			assertTrue(hasText(view, "Supplies: 2 Shark"));
			assertTrue(hasText(view, "What-if: -1.00 DPS"));
			verify(plugin).setBankHighlightedSetup(found, List.of(), bank, false);
		});
	}

	private static boolean hasText(ResultView view, String text)
	{
		return all(view).stream().anyMatch(c -> c instanceof JLabel && String.valueOf(((JLabel) c).getText()).contains(text));
	}

	private static String shownDps(ResultView view)
	{
		return all(view).stream().filter(c -> c instanceof JLabel && ((JLabel) c).getText() != null
			&& ((JLabel) c).getText().contains("DPS: ")).map(c -> ((JLabel) c).getText()).findFirst().get();
	}

	private static String tabTip(ResultView view, String style)
	{
		return all(view).stream().filter(c -> c instanceof javax.swing.JComponent)
			.map(c -> ((javax.swing.JComponent) c).getToolTipText())
			.filter(tip -> tip != null && tip.startsWith(style)).findFirst().get();
	}

	/** Crush beats stab; each call builds new setups. */
	private static SearchResults styles()
	{
		java.util.Map<Style.Type, java.util.List<Setup>> byType = new java.util.EnumMap<>(Style.Type.class);
		byType.put(Style.Type.CRUSH, Collections.singletonList(styleSetup("mace", 5)));
		byType.put(Style.Type.STAB, Collections.singletonList(styleSetup("spear", 3)));
		return com.bestgearsetup.TestResults.of(new Monster(), 100, byType, Collections.emptyList(), Collections.emptyMap(), Collections.emptyMap(), false);
	}

	private static Setup styleSetup(String weaponName, double dps)
	{
		Gear weapon = new Gear();
		weapon.setId(100);
		weapon.setName(weaponName);
		weapon.setSlot(Slot.WEAPON);
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, weapon);
		loadout.setStyle(Style.parse("pound,crush,aggressive"));
		return new Setup(Combat.MELEE, loadout, new Dps(dps, 0, 1, 4, 12, null), 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null);
	}

	private static Setup best(SearchResults results, Style.Type type)
	{
		return results.getByType().get(type).get(0);
	}

	/** The setup last laid out in the bank; Setup is a value class, so this captures rather than counts calls. */
	private static Setup highlighted(com.bestgearsetup.BestGearSetupPlugin plugin)
	{
		org.mockito.ArgumentCaptor<Setup> setup = org.mockito.ArgumentCaptor.forClass(Setup.class);
		org.mockito.Mockito.verify(plugin, org.mockito.Mockito.atLeastOnce())
			.setBankHighlightedSetup(setup.capture(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyBoolean());
		org.mockito.Mockito.clearInvocations(plugin);
		return setup.getValue();
	}

	private static java.util.List<Component> all(java.awt.Container root)
	{
		java.util.List<Component> found = new java.util.ArrayList<>();
		for (Component child : root.getComponents())
		{
			found.add(child);
			if (child instanceof java.awt.Container) { found.addAll(all((java.awt.Container) child)); }
		}
		return found;
	}
}
