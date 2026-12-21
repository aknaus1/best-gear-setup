package com.bestgearsetup.ui;

import com.bestgearsetup.SetupActions;
import com.bestgearsetup.calc.Lock;
import com.bestgearsetup.data.*;
import java.util.*;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.event.*;

/**
 * Right-click menus for an item, slot or boost in a result.
 */
final class ItemMenus {
    private ItemMenus(){}

    /**
     * @param item the item shown (null for an empty slot)
     * @param slot the equipment slot, or null for blowpipe darts and special attack items
     */
    static JPopupMenu create(Gear item, Slot slot, boolean locked, SetupActions plugin){
        var menu = new JPopupMenu();
        String name = item == null ? "" : Game.titleCase(item.getName());
        if(slot != null){
            String slotName = slot.getDisplayName().toLowerCase(Locale.ROOT);
            if(locked){
                add(menu, "Unlock " + slotName + " slot", () -> plugin.setLock(slot, null));
            } else if(item != null){
                add(menu, "Lock " + slotName + " to " + name,
                    () -> plugin.setLock(slot, Lock.item(item.getId())));
            }
            add(menu, "Lock " + slotName + " to another item...", () -> plugin.chooseLockItem(slot));
            if(slot != Slot.WEAPON && !locked){
                add(menu, "Keep " + slotName + " slot empty", () -> plugin.setLock(slot, Lock.empty()));
                add(menu, "Always fill " + slotName + " for defence / prayer", () -> plugin.setLock(slot, Lock.fill()));
            }
        }
        if(item != null){
            int id = item.getId();
            Game data = plugin.getGameData();
            List<Gear> family = data == null ? List.of() : data.variantFamily(item);
            boolean variants = family.size() > 1;
            if(variants)
                add(menu, "Exclude all " + Game.titleCase(item.getFamilyName()) + " variants (" + family.size() + ")",
                    () -> plugin.setExcluded(family.stream().map(Gear::getId).collect(Collectors.toList()), true));
            add(menu, (variants ? "Exclude only " : "Exclude ") + name, () -> plugin.setExcluded(id, true));
            boolean manual = plugin.isManual(id);
            if(manual || !plugin.owns(item))
                add(menu, manual ? "Unmark as owned" : "Mark as owned", () -> plugin.setManualOwned(id, !manual));
            withFieldGuide(menu, id, plugin);
        }
        return menu;
    }

    /** Adds "Look up in Field Guide" for the item, shown only while that plugin is on as the menu opens. */
    static JPopupMenu withFieldGuide(JPopupMenu menu, int itemId, SetupActions plugin){
        var lookUp = menu.add("Look up in Field Guide");
        lookUp.addActionListener(e -> plugin.lookUpInFieldGuide(itemId));
        lookUp.setVisible(false);
        menu.addPopupMenuListener(new PopupMenuListener(){
            @Override public void popupMenuWillBecomeVisible(PopupMenuEvent e){
                lookUp.setVisible(plugin.fieldGuideActive());
            }

            @Override public void popupMenuWillBecomeInvisible(PopupMenuEvent e){}

            @Override public void popupMenuCanceled(PopupMenuEvent e){}
        });
        return menu;
    }

    /** A menu of one entry, such as "Exclude Piety" on a boost icon. */
    static JPopupMenu of(String text, Runnable action){
        var menu = new JPopupMenu();
        add(menu, text, action);
        return menu;
    }

    static void add(JPopupMenu menu, String text, Runnable action){ menu.add(text).addActionListener(e -> action.run()); }
}
