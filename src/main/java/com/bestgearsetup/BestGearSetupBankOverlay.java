package com.bestgearsetup;

import com.bestgearsetup.ui.Tour;
import java.awt.*;
import java.util.*;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Point;
import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

/**
 * Outlines the selected setup's equipment and spell runes in the bank. Not over the equipment layout, which shows only
 * those items.
 */
class BestGearSetupBankOverlay extends WidgetItemOverlay
{
	private final BestGearSetupPlugin plugin;
	private final Options config;
	private final ItemManager itemManager;
	private final BestGearSetupBankView bankView;
	private final Client client;
	private final TooltipManager tooltips;

	@Inject
	BestGearSetupBankOverlay(BestGearSetupPlugin plugin, Options config, ItemManager itemManager,
		BestGearSetupBankView bankView, Client client, TooltipManager tooltips)
	{
		this.plugin = plugin;
		this.config = config;
		this.itemManager = itemManager;
		this.bankView = bankView;
		this.client = client;
		this.tooltips = tooltips;
		showOnBank();
	}

	/**
	 * Also marks the gear layout's cells for items the bank doesn't hold, faded with a hover naming the item, and
	 * flashes the bank button while the Getting started tour points at it.
	 */
	@Override
	public Dimension render(Graphics2D graphics)
	{
		Shape clip = graphics.getClip();
		Dimension size = super.render(graphics);
		// The item loop leaves the clip on the bank's item area when its last item was cut off by the edge (which
		// depends on the tab shown), and the bank button is in the title bar, outside it.
		graphics.setClip(clip);
		Widget area = bankView.itemArea();
		if (area != null)
		{
			graphics.clip(area.getBounds());
			markMissing(graphics);
			graphics.setClip(clip);
		}
		Rectangle button = plugin.guideBankButton();
		if (button != null)
		{
			Tour.flash(graphics, button);
		}
		return size;
	}

	private void markMissing(Graphics2D graphics)
	{
		Point mouse = client.getMouseCanvasPosition();
		Composite composite = graphics.getComposite();
		for (Map.Entry<Rectangle, Integer> cell : bankView.missingCells().entrySet())
		{
			Rectangle bounds = cell.getKey();
			graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.35f));
			graphics.drawImage(itemManager.getImage(cell.getValue()), bounds.x, bounds.y, null);
			graphics.setComposite(composite);
			graphics.setColor(new Color(255, 210, 77, 140));
			graphics.drawRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1);
			if (graphics.getClip().contains(mouse.getX(), mouse.getY()) && bounds.contains(mouse.getX(), mouse.getY()))
			{
				tooltips.add(new Tooltip("Not in your bank: " + itemManager.getItemComposition(cell.getValue()).getName()));
			}
		}
	}

	@Override
	public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem)
	{
		Set<Integer> ids = plugin.getBankHighlightIds();
		if (!config.highlightBankGear() || bankView.isActive() || itemId <= 0 || widgetItem.getQuantity() <= 0
			|| ids.isEmpty())
		{
			return;
		}
		if (!ids.contains(itemManager.canonicalize(itemId)))
		{
			return;
		}
		Rectangle bounds = widgetItem.getCanvasBounds();
		graphics.drawImage(itemManager.getItemOutline(itemId, widgetItem.getQuantity(), config.bankHighlightColor()),
			bounds.x, bounds.y, null);
	}
}
