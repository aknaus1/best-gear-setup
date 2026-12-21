package com.bestgearsetup.bank;

import java.awt.Rectangle;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.*;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;

/** Bank title-bar control for the selected setup, styled and placed like Quest Helper's title-bar button. */
@RequiredArgsConstructor
public class BankButton {
    // Quest Helper's button geometry: a 25px square at x=408, with its icon inset by 3px.
    private static final int QUEST_HELPER_X = 408, Y = 5, SIZE = 25, ICON_INSET = 3;
    // Keep the gap tight: the bank's Close button sits just right of Quest Helper's.
    private static final int GAP = 1;
    private final Client client;
    private final ClientThread clientThread;
    private final BankView view;
    private Widget parent, background, icon;
    private boolean enabled, lastSelected, lastAvailable;
    /** Runs when the player opens the gear layout with this button. */
    public Runnable onLayout = () -> {};

    public void start(){
        enabled = true;
        clientThread.invokeLater(this::update);
    }

    public void stop(){
        enabled = false;
        clientThread.invokeLater(this::remove);
    }

    @Subscribe public void onClientTick(ClientTick event){ update(); }

    @Subscribe public void onWidgetLoaded(WidgetLoaded event){
        if(event.getGroupId() == InterfaceID.BANKMAIN){
            remove();
            clientThread.invokeLater(this::update);
        }
    }

    @Subscribe public void onWidgetClosed(WidgetClosed event){
        if(event.getGroupId() == InterfaceID.BANKMAIN && event.isUnload()) remove();
    }

    private void update(){
        if(!enabled) return;
        Widget bank = client.getWidget(InterfaceID.Bankmain.UNIVERSE);
        if(bank == null || bank.isHidden()) return;
        boolean selected = view.isActive(), available = view.hasSelection();
        if(!available){
            hide();
            lastAvailable = false;
            return;
        }
        boolean created = parent != bank || background == null;
        if(created){
            remove();
            parent = bank;
            background = graphic(SIZE, SpriteID.Miscgraphics3.UNKNOWN_BUTTON_SQUARE_SMALL);
            background.setName("<col=ff981f>Best Gear Setup</col>");
            background.setHasListener(true);
            background.setOnOpListener((JavaScriptCallback) event -> {
                int op = event.getOp();
                clientThread.invokeLater(() -> activate(op));
            });
            icon = graphic(SIZE - 2 * ICON_INSET, SpriteID.ICON_SWORDS);
        }
        // Take Quest Helper's slot by the Close button, or sit just right of its button while it's shown.
        place(questHelperShown(bank) ? QUEST_HELPER_X + SIZE + GAP : QUEST_HELPER_X);
        if(created || selected != lastSelected || available != lastAvailable){
            background.setSpriteId(selected ? SpriteID.Miscgraphics3.UNKNOWN_BUTTON_SQUARE_SMALL_SELECTED
                : SpriteID.Miscgraphics3.UNKNOWN_BUTTON_SQUARE_SMALL);
            background.setHidden(false);
            icon.setHidden(false);
            background.clearActions();
            background.setAction(0, selected ? "Show all items" : "Gear layout");
            background.revalidate();
            lastSelected = selected;
            lastAvailable = available;
        }
    }

    private boolean questHelperShown(Widget bank){
        var children = bank.getChildren();
        return children != null && Arrays.stream(children)
            .anyMatch(child -> child != null && "quest-helper".equals(child.getName()) && !child.isSelfHidden());
    }

    private void place(int x){
        if(background.getOriginalX() == x) return;
        background.setOriginalX(x);
        background.setOriginalY(Y);
        background.revalidate();
        icon.setOriginalX(x + ICON_INSET);
        icon.setOriginalY(Y + ICON_INSET);
        icon.revalidate();
    }

    private Widget graphic(int size, int sprite){
        Widget widget = parent.createChild(-1, WidgetType.GRAPHIC);
        widget.setOriginalWidth(size);
        widget.setOriginalHeight(size);
        widget.setSpriteId(sprite);
        widget.revalidate();
        return widget;
    }

    private void activate(int op){
        if(!enabled || background == null || !view.hasSelection()) return;
        if(op == 1){
            client.playSoundEffect(SoundEffectID.UI_BOOP);
            if(view.isActive()){
                view.clear();
            } else if(view.isPotionStoreOpen()){
                client.addChatMessage(ChatMessageType.GAMEMESSAGE, "", "Close the potion store to view the gear setup.", null);
            } else {
                view.show();
                onLayout.run();
            }
        }
        update();
    }

    /** The button's canvas bounds, or null while it isn't shown. */
    public Rectangle bounds(){ return background == null || background.isHidden() ? null : background.getBounds(); }

    private void hide(){
        if(background != null){
            background.setHidden(true);
            background.clearActions();
            icon.setHidden(true);
        }
    }

    private void remove(){
        hide();
        if(background != null) background.setOnOpListener((Object[]) null);
        parent = background = icon = null;
    }
}
