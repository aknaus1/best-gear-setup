package com.bestgearsetup;

import com.bestgearsetup.BestGearSetupPlugin.Highlight;
import java.awt.*;
import javax.inject.Inject;
import lombok.RequiredArgsConstructor;
import net.runelite.api.widgets.WidgetItem;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.overlay.WidgetItemOverlay;

/** Outlines selected inventory items by role, including while banking. */
@RequiredArgsConstructor(onConstructor_ = @Inject)
class InventoryOverlay extends WidgetItemOverlay {
    private final BestGearSetupPlugin plugin;
    private final Options config;
    private final ItemManager itemManager; {
        showOnInventory();
    }

    @Override public void renderItemOverlay(Graphics2D graphics, int itemId, WidgetItem widgetItem){
        outline(graphics, plugin, itemManager, itemId, widgetItem, config, false);
    }

    /** The bank uses the entire selection. Inventory checks just the matched item's setting. */
    static void outline(Graphics2D graphics, BestGearSetupPlugin plugin, ItemManager itemManager, int itemId,
        WidgetItem widgetItem, Options config, boolean bank){
        var selection = plugin.getHighlights();
        if(itemId <= 0 || widgetItem.getQuantity() <= 0 || selection.isEmpty()) return;
        Highlight kind = selection.get(itemManager.canonicalize(itemId));
        if(kind != null && (bank || kind == Highlight.GEAR && config.highlightInventoryGear()
            || kind == Highlight.SPEC && config.highlightInventorySpec()
            || kind == Highlight.OTHER && config.highlightInventoryOther())){
            Rectangle bounds = widgetItem.getCanvasBounds();
            Color color = bank ? config.bankHighlightColor() : config.inventoryHighlightColor();
            graphics.drawImage(itemManager.getItemOutline(itemId, widgetItem.getQuantity(), color), bounds.x, bounds.y, null);
        }
    }
}
