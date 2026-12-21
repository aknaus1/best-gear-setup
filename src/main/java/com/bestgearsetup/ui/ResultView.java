package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.calc.Style.Type;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import net.runelite.client.game.*;

/** The monster search adds a second search to compare with and hold-to-preview its gear. */
final class ResultView extends SetupView {

/** Each style's setups in the plain Best in slot search the tabs compare with; empty until it is done. */
private Map<Type,List<Setup>> comparison = Collections.emptyMap();
/** No GE is on, which that search ignores. */
private boolean noGe;
/** That search's calculators per style, or null; they work out {@link #adjusted}. */
private Function<Type,Optimizer> calculators;
/** The Best in slot setup wearing {@link #source}'s or owned items where they tie it ({@link Optimizer#keepingTies}). */
private Setup adjusted, source;
/** Held down, shows the selected style's Best in slot setup in place of the shown one. */
private final JButton preview = new JButton("BiS");

/** @param kept the style tab to open on when these results have one; otherwise the best style */
ResultView(SearchResults results, BestGearSetupPlugin plugin, ItemManager itemManager, SpriteCache sprites,
    SkillIconManager skillIcons, int ammoCount, Type kept, Map<Type,Integer> weapons, BiConsumer<Type,Integer> onPick){
    super(results, plugin, itemManager, sprites, skillIcons, ammoCount, weapons, onPick, null, false);
    // Beside the helmet in each rebuilt grid: the one button is moved into the new grid, so it still gets the release.
    preview.setName("showBestInSlot");
    preview.setFocusable(false);
    preview.setMargin(new Insets(0,0,0,0));
    preview.setPreferredSize(new Dimension(EquipmentGrid.SLOT_SIZE-6, 24));
    // A themed button, painted and animated like the panel's others, and pressed in while held.
    Controls.secondary(preview);
    preview.addMouseListener(new MouseAdapter(){
        @Override public void mousePressed(MouseEvent e){
            var top = comparison.get(selectedType);
            if(top != null){
                // Already set if a release went missing (focus lost while held): it still returns there.
                if(original == null) original = selected;
                // show, not select: the bank keeps the found setup.
                show(source == original && adjusted != null ? adjusted : top.get(0));
            }
        }

        @Override public void mouseReleased(MouseEvent e){
            if(original != null){
                Setup back = original;
                original = null;
                show(back);
            }
        }
    });
    openInitial(kept);
}

/**
 * Works out, on the search thread, what holding the button shows for the shown setup: Best in slot keeping the
 * shown or owned items that do as well, so only the slots that raise the figure change. Plain Best in slot until it
 * arrives.
 */
@Override void loadPeek(){
    Setup shown = selected;
    Type type = selectedType;
    var top = comparison.get(type);
    if(shown == source || top == null || calculators == null) return;
    source = shown;
    adjusted = null;
    plugin.offThread(() -> {
        var local = results.getRecalculators();
        var mine = local == null ? null : local.apply(type);
        Setup kept = calculators.apply(type).keepingTies(top.get(0), shown,
            g -> mine != null && mine.getAccess().owns(g));
        SwingUtilities.invokeLater(() -> {
            if(source == shown) adjusted = kept;
        });
    }, () -> { });
}

/** Shows on each style tab how its best setup compares with that style's Best in slot setup. */
void compareWith(Map<Type,List<Setup>> best, boolean noGe, Function<Type,Optimizer> calculators){
    comparison = best;
    this.noGe = noGe;
    this.calculators = calculators;
    source = null;
    loadPeek();
    refreshComparison();
}

/** The comparison's name: it ignores No GE, so with No GE on it is the Grand Exchange Best in slot. */
private String bestName(){ return (noGe ? "GE " : "") + "Best in slot"; }

/** The hold button's words: what holding it shows, or that it is showing it. */
@Override void updatePeek(){
    preview.setToolTipText((original == null ? "Hold to see " : "Showing ") + bestName());
    grid.setCorner(comparison.containsKey(selectedType) ? preview : null);
}

/** {@code dps} as a whole percentage of {@code best}, at most 100; -1 when there is no best to compare with. */
static int percentOf(double dps, double best){
    return best > 0 ? (int) Math.min(100, Math.round(100*dps/best)) : -1;
}

@Override String tabDetail(StyleTab tab, Setup found){
    var top = comparison.get(tab.type);
    tab.percent = top == null ? -1 : percentOf(dps(found), dps(top.get(0)));
    return tab.percent < 0 ? super.tabDetail(tab, found) : ", " + tab.percent + "% of " + bestName();
}
}
