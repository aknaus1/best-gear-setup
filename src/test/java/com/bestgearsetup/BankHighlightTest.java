package com.bestgearsetup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.Setup;
import com.bestgearsetup.data.Combat;
import com.bestgearsetup.data.Gear;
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
		// Rendering can still hold an older snapshot while the sidebar changes its selection.
		assertEquals(4, first.size());
		plugin.setBankHighlightedSetup(null);
		assertTrue(plugin.getBankHighlightIds().isEmpty());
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
		BestGearSetupBankOverlay overlay = new BestGearSetupBankOverlay(plugin, new Options() {}, null, view(false), null, null);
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
			new BestGearSetupBankOverlay(plugin, disabled, null, view(false), null, null).renderItemOverlay(graphics, 4151,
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
			new BestGearSetupBankOverlay(plugin, new Options() {}, null, view(true), null, null).renderItemOverlay(graphics, 4151,
				new WidgetItem(4151, 1, new Rectangle(0, 0, 36, 32), null, null));
		}
		finally
		{
			graphics.dispose();
		}
	}

	private static BestGearSetupBankView view(boolean active)
	{
		BestGearSetupBankView view = mock(BestGearSetupBankView.class);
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
