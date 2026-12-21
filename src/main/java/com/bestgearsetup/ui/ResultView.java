package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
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
    private Map<Style.Type, List<Setup>> bestInSlot = Collections.emptyMap();
    /** No GE is on, which that search ignores. */
    private boolean noGe;
    /** That search's calculators per style, or null; they work out {@link #peekSetup}. */
    private Function<Style.Type, Optimizer> bestInSlotCalculators;
    /** The Best in slot setup wearing {@link #peekFor}'s or owned items where they tie it ({@link Optimizer#keepingTies}). */
    private Setup peekSetup, peekFor;
    /** Held down, shows the selected style's Best in slot setup in place of the shown one. */
    private final JButton peekButton = new JButton("BiS");

    /** @param kept the style tab to open on when these results have one; otherwise the best style */
    ResultView(SearchResults results, BestGearSetupPlugin plugin, ItemManager itemManager, SpriteCache sprites,
        SkillIconManager skillIcons, int ammoCount, Style.Type kept, Map<Style.Type,
            Integer> weapons, BiConsumer<Style.Type, Integer> onPick){
        super(results, plugin, itemManager, sprites, skillIcons, ammoCount, weapons, onPick, null, false);
        // Beside the helmet in each rebuilt grid: the one button is moved into the new grid, so it still gets the release.
        peekButton.setName("showBestInSlot");
        peekButton.setFocusable(false);
        peekButton.setMargin(new Insets(0, 0, 0, 0));
        peekButton.setPreferredSize(new Dimension(EquipmentGrid.SLOT_SIZE - 6, 24));
        // A themed button, painted and animated like the panel's others, and pressed in while held.
        Controls.secondary(peekButton);
        peekButton.addMouseListener(new MouseAdapter(){
            @Override public void mousePressed(MouseEvent e){
                var top = bestInSlot.get(selectedType);
                if(top != null){
                    // Already set if a release went missing (focus lost while held): it still returns there.
                    if(peekReturn == null) peekReturn = selected;
                    // show, not select: the bank keeps the found setup.
                    show(peekFor == peekReturn && peekSetup != null ? peekSetup : top.get(0));
                }
            }

            @Override public void mouseReleased(MouseEvent e){
                if(peekReturn != null){
                    Setup back = peekReturn;
                    peekReturn = null;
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
        Style.Type type = selectedType;
        var top = bestInSlot.get(type);
        if(shown == peekFor || top == null || bestInSlotCalculators == null) return;
        peekFor = shown;
        peekSetup = null;
        plugin.offThread(() -> {
            Optimizer mine = results.getRecalculators() == null ? null : results.getRecalculators().apply(type);
            Setup kept = bestInSlotCalculators.apply(type).keepingTies(top.get(0), shown,
                g -> mine != null && mine.getAccess().owns(g));
            SwingUtilities.invokeLater(() -> {
                if(peekFor == shown) peekSetup = kept;
            });
        }, () -> { });
    }

    /** Shows on each style tab how its best setup compares with that style's Best in slot setup. */
    void compareWith(Map<Style.Type, List<Setup>> best, boolean noGe, Function<Style.Type, Optimizer> calculators){
        bestInSlot = best;
        this.noGe = noGe;
        bestInSlotCalculators = calculators;
        peekFor = null;
        loadPeek();
        refreshComparison();
    }

    /** The comparison's name: it ignores No GE, so with No GE on it is the Grand Exchange Best in slot. */
    private String bestName(){ return (noGe ? "GE " : "") + "Best in slot"; }

    /** The hold button's words: what holding it shows, or that it is showing it. */
    @Override void updatePeek(){
        peekButton.setToolTipText((peekReturn == null ? "Hold to see " : "Showing ") + bestName());
        grid.setCorner(bestInSlot.containsKey(selectedType) ? peekButton : null);
    }

    /** {@code dps} as a whole percentage of {@code best}, at most 100; -1 when there is no best to compare with. */
    static int percentOf(double dps, double best){
        return best > 0 ? (int) Math.min(100, Math.round(100 * dps / best)) : -1;
    }

    @Override String tabDetail(StyleTab tab, Setup found){
        var top = bestInSlot.get(tab.type);
        tab.percent = top == null ? -1 : percentOf(dps(found), dps(top.get(0)));
        return tab.percent < 0 ? super.tabDetail(tab, found) : ", " + tab.percent + "% of " + bestName();
    }
}
