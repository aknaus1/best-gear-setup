package com.bestgearsetup;

import java.awt.*;
import java.util.Set;
import java.util.function.Supplier;
import javax.inject.Inject;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

/** Outlines the selected setup's equipment in the inventory, including while banking. */
class InventoryOverlay extends WidgetItemOverlay
{
	private final BestGearSetupPlugin plugin;
	private final Options config;
	private final ItemManager itemManager;

	@Inject
	InventoryOverlay(BestGearSetupPlugin plugin, Options config, ItemManager itemManager)
	{
		this.plugin = plugin;
		this.config = config;
		this.itemManager = itemManager;
		showOnInventory();
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem)
	{
		if (config.highlightInventoryGear())
		{
			outline(graphics, plugin, itemManager, itemId, widgetItem, config::inventoryHighlightColor);
		}
	}

	/** Outline the item in this colour if it belongs to the selected setup; the bank's overlay shares this. */
	static void outline(Graphics2D graphics, BestGearSetupPlugin plugin, ItemManager itemManager, int itemId,
		WidgetItem widgetItem, Supplier<Color> color)
	{
		Set<Integer> ids = plugin.getBankHighlightIds();
		if (itemId > 0 && widgetItem.getQuantity() > 0 && !ids.isEmpty() && ids.contains(itemManager.canonicalize(itemId)))
		{
			Rectangle bounds = widgetItem.getCanvasBounds();
			graphics.drawImage(itemManager.getItemOutline(itemId, widgetItem.getQuantity(), color.get()), bounds.x, bounds.y,
				null);
		}
	}
}
