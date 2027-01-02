package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.bestgearsetup.BestGearSetupPlugin.Highlight;
import com.bestgearsetup.bank.BankView;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.OwnershipRules;
import com.bestgearsetup.data.Slot;
import com.google.gson.Gson;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.BeforeClass;
import org.junit.Test;

public class BankHighlightTest
{
	/** Main code gets the client's Gson in startUp; tests use the same instance. */
	@BeforeClass
	public static void ownershipRules()
	{
		OwnershipRules.init(RuneLiteAPI.GSON);
	}

	@Test
	public void selectedSetupIncludesVariantsAndLoadedAmmoAndReplacesPreviousSelection()
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		Outfit ranged = new Outfit();
		ranged.set(Slot.WEAPON, item(12926, 12924));
		ranged.set(Slot.HEAD, item(11826, 11827));
		ranged.setLoadedAmmo(item(11230, 11231));
		plugin.setBankHighlightedSetup(new Setup(Combat.RANGED, ranged, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null));
		Set<Integer> first = plugin.getBankHighlightIds();
		assertEquals(new HashSet<>(Arrays.asList(12926, 12924, 11826, 11230)), first);

		Outfit melee = new Outfit();
		melee.set(Slot.WEAPON, item(4151));
		plugin.setBankHighlightedSetup(new Setup(Combat.MELEE, melee, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null));
		assertEquals(new HashSet<>(Arrays.asList(4151)), plugin.getBankHighlightIds());
		// The shown result (the followed form's, or the version picked) outlines all its gear in the inventory too.
		assertEquals(java.util.Map.of(4151, BestGearSetupPlugin.Highlight.GEAR), plugin.getHighlights());
		// Rendering can still hold an older snapshot while the sidebar changes its selection.
		assertEquals(4, first.size());
		plugin.setBankHighlightedSetup(null);
		assertTrue(plugin.getBankHighlightIds().isEmpty());
	}

	@Test
	public void gearAndOtherItemsAreToldApartAndEachInventoryToggleOutlinesItsOwn()
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		Outfit melee = new Outfit();
		melee.set(Slot.WEAPON, item(4151));
		melee.set(Slot.SHIELD, item(12954));
		// The special attack keeps the worn defender on: only its godsword is the special's own.
		com.bestgearsetup.calc.SpecialPlan special = new com.bestgearsetup.calc.SpecialPlan(item(11804), item(12954), null, null, null, null,
			null, null, null, null, 2, 0, 0);
		Setup setup = new Setup(Combat.MELEE, melee, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), special, null);
		plugin.setBankHighlightedSetup(setup, java.util.Collections.emptyList(),
			java.util.Collections.singletonList(new com.bestgearsetup.supplies.Supplies.Supply("Shark", Arrays.asList(385), 1)), false);
		assertEquals(new HashSet<>(Arrays.asList(4151, 12954, 11804, 385)), plugin.getBankHighlightIds());
		assertEquals("shared gear wins", Highlight.GEAR, plugin.getHighlights().get(12954));
		assertEquals(Highlight.SPEC, plugin.getHighlights().get(11804));
		assertEquals(Highlight.OTHER, plugin.getHighlights().get(385));

		assertEquals(Arrays.asList(4151, 11804, 385), outlined(plugin, true, true, true));
		assertEquals(Arrays.asList(4151), outlined(plugin, true, false, false));
		assertEquals(Arrays.asList(11804), outlined(plugin, false, true, false));
		assertEquals(Arrays.asList(385), outlined(plugin, false, false, true));
		assertEquals(Arrays.asList(4151, 385), outlined(plugin, true, false, true));
		assertEquals(Arrays.asList(4151, 11804), outlined(plugin, true, true, false));
		assertEquals(Arrays.asList(11804, 385), outlined(plugin, false, true, true));
		assertTrue(outlined(plugin, false, false, false).isEmpty());
		plugin.setBankHighlightedSetup(null);
		assertTrue(plugin.getHighlights().isEmpty());
	}

	/** The ids the inventory overlay goes on to outline, of the whip, the godsword and the shark, under these toggles. */
	private static java.util.List<Integer> outlined(BestGearSetupPlugin plugin, boolean gear, boolean spec, boolean other)
	{
		return outlined(plugin, gear, spec, other, false, 4151, 11804, 385);
	}

	static java.util.List<Integer> drawn(BestGearSetupPlugin plugin, boolean gear, boolean bank, int... ids)
	{
		return outlined(plugin, gear, false, false, bank, ids);
	}

	private static java.util.List<Integer> outlined(BestGearSetupPlugin plugin, boolean gear, boolean spec, boolean other,
		boolean bank, int... ids)
	{
		java.util.List<Integer> drawn = new java.util.ArrayList<>();
		net.runelite.client.game.ItemManager items = org.mockito.Mockito.mock(net.runelite.client.game.ItemManager.class);
		org.mockito.Mockito.when(items.canonicalize(org.mockito.Mockito.anyInt())).thenAnswer(call -> call.getArgument(0));
		org.mockito.Mockito.when(items.getItemOutline(org.mockito.Mockito.anyInt(), org.mockito.Mockito.anyInt(), org.mockito.Mockito.any()))
			.thenAnswer(call ->
			{
				drawn.add(call.getArgument(0));
				return new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
			});
		Options config = new Options()
		{
			@Override
			public boolean highlightInventoryGear()
			{
				return gear;
			}

			@Override
			public boolean highlightInventorySpec()
			{
				return spec;
			}

			@Override
			public boolean highlightInventoryOther()
			{
				return other;
			}
		};
		Graphics2D graphics = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			var overlay = bank ? new BankOverlay(plugin, config, items, view(false), null, null)
				: new InventoryOverlay(plugin, config, items);
			for (int id : ids)
			{
				overlay.renderItemOverlay(graphics, id, new WidgetItem(id, 1, new Rectangle(0, 0, 36, 32), null, null));
			}
		}
		finally
		{
			graphics.dispose();
		}
		for (int id : ids)
		{
			org.mockito.Mockito.verify(items).canonicalize(id);
		}
		return drawn;
	}

	@Test
	public void aNewInstallOutlinesOnlyItsGear()
	{
		Options fresh = new Options() {};
		assertTrue(fresh.highlightInventoryGear());
		assertFalse(fresh.highlightInventorySpec() || fresh.highlightInventoryOther());
	}

	@Test(expected = UnsupportedOperationException.class)
	public void rendererCannotMutateTheSelection()
	{
		new BestGearSetupPlugin().getBankHighlightIds().add(4151);
	}

	@Test
	public void emptyPlaceholdersAndDisabledHighlightsDoNotReadItemSprites()
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, item(4151));
		plugin.setBankHighlightedSetup(new Setup(Combat.MELEE, loadout, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null));
		// No ItemManager is installed: these paths must stop before any cache or sprite lookup.
		BankOverlay overlay = new BankOverlay(plugin, new Options() {}, null, view(false), null, null);
		Graphics2D graphics = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			overlay.renderItemOverlay(graphics, 4151, new WidgetItem(4151, 0, new Rectangle(0, 0, 36, 32), null, null));
			Options disabled = new Options()
			{
				@Override
				public boolean highlightBankGear()
				{
					return false;
				}
			};
			new BankOverlay(plugin, disabled, null, view(false), null, null).renderItemOverlay(graphics, 4151,
				new WidgetItem(4151, 1, new Rectangle(0, 0, 36, 32), null, null));
			plugin.setBankHighlightedSetup(null);
			overlay.renderItemOverlay(graphics, 4151, new WidgetItem(4151, 1, new Rectangle(0, 0, 36, 32), null, null));
		}
		finally
		{
			graphics.dispose();
		}
	}

	@Test
	public void theEquipmentLayoutShowsItsItemsWithoutOutlines()
	{
		BestGearSetupPlugin plugin = new BestGearSetupPlugin();
		Outfit loadout = new Outfit();
		loadout.set(Slot.WEAPON, item(4151));
		plugin.setBankHighlightedSetup(new Setup(Combat.MELEE, loadout, null, 0, 0, java.util.Collections.emptySet(), java.util.Collections.emptySet(), null, null));
		// Every item the layout shows is the setup's, so outlining them would mark them all; no sprite is read.
		Graphics2D graphics = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB).createGraphics();
		try
		{
			new BankOverlay(plugin, new Options() {}, null, view(true), null, null).renderItemOverlay(graphics, 4151,
				new WidgetItem(4151, 1, new Rectangle(0, 0, 36, 32), null, null));
		}
		finally
		{
			graphics.dispose();
		}
	}

	private static BankView view(boolean active)
	{
		BankView view = mock(BankView.class);
		when(view.isActive()).thenReturn(active);
		return view;
	}

	private static Gear item(int id, Integer... variants)
	{
		Gear item = new Gear();
		item.setId(id);
		item.setVariants(Arrays.asList(variants));
		return item;
	}
}
