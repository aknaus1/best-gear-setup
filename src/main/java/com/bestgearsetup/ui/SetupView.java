package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.calc.Style.Type;
import com.bestgearsetup.data.*;
import com.bestgearsetup.supplies.*;
import com.bestgearsetup.supplies.Supplies.Supply;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Skill;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.*;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.IconTextField;
import static com.bestgearsetup.data.Game.titleCase;
import static com.bestgearsetup.ui.Controls.*;
import static com.bestgearsetup.ui.PanelParts.*;
import static com.bestgearsetup.ui.Theme.color;
import static java.awt.BorderLayout.*;
import static java.lang.Math.*;
import static java.util.stream.Collectors.joining;
import static javax.swing.BorderFactory.*;
import static net.runelite.api.gameval.ItemID.*;

/**
 * Search result: one tab per attack type (showing that style's best weapon), the worn
 * equipment grid, a stats box, the special attack used during the kill, a cost box ("total - owned = to buy"), the attack style with the
 * prayers and potions used, and the other setups found for the selected tab. Clicking a slot in the grid opens its
 * what-if swaps under it; clicking one shows the setup with that item instead, recalculated, until Undo.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
abstract class SetupView extends JPanel {
    /** Whether the statistics box shows more than its DPS line; closed until opened, then kept for the session. */
    static boolean statsOpen;
    private static final Color YELLOW = new Color(0xFFD24D);

    /** One named spell sprite per thrall type; the tooltip names the tier. */
    private static final Map<Thrall.Type, Integer> THRALL_SPRITES = Map.of(
        Thrall.Type.GHOSTLY, SpriteID.MagicNecroOn.RESURRECT_LESSER_GHOST,
        Thrall.Type.SKELETAL, SpriteID.MagicNecroOn.RESURRECT_SUPERIOR_SKELETON,
        Thrall.Type.ZOMBIFIED, SpriteID.MagicNecroOn.RESURRECT_GREATER_ZOMBIE);

    /** Item icons for the melee styles and the atlatl (white weapons, eclipse atlatl). */
    private static final Map<Type, Integer> TAB_ITEM_ICONS = Map.of(Type.STAB, WHITE_DAGGER,
        Type.SLASH, WHITE_SCIMITAR, Type.CRUSH, WHITE_WARHAMMER, Type.ATLATL, ECLIPSE_ATLATL);

    private static final int TAB_SIZE = 32;
    /** The most style tabs that fit across the panel. */
    private static final int TABS_PER_ROW = 6;
    /** Swaps shown for a slot: the best items for it, and the most a search lists. */
    private static final int SWAPS = 4, SEARCHED_SWAPS = 10;
    /** The swaps when working them out failed. */
    private static final List<Setup> UNAVAILABLE = Collections.unmodifiableList(new ArrayList<>());
    /** CSS width of the wrapped max-hit line; Swing scales CSS px by 1.3, so this fills the stats box. */
    private static final int STAT_WRAP_WIDTH = 155;
    /** The overhead icon's hover text floats over the game, so it can be wider than the panel. */
    private static final int TIP_WRAP_WIDTH = 220;

    final SearchResults results;
    final SetupActions plugin;
    private final ItemManager itemManager;
    final SpriteCache sprites;
    private final SkillIconManager skillIcons;
    private final int ammoCount;
    private final Map<Slot, LockStatus> locks = new EnumMap<>(Slot.class);
    private final JPanel tabs = darkPanel(new GridLayout(0, TABS_PER_ROW, 2, 2)), body = new JPanel();

    Type selectedType;
    /** The setup shown: the one found, or it with what-if swaps tried on. */
    Setup selected;
    /** The setup as the search found it, which Undo returns to. */
    private Setup searched;
    /** The slot whose swaps are open under the grid, or null. */
    private Slot swapSlot;
    /** The swaps worked out for that slot on the shown setup; null while they are being calculated. */
    private List<Setup> swaps;
    private final Map<Type, Integer> weapons;
    /** A tab click passes no weapon. Only an explicit setup pick supplies an item id. */
    private final BiConsumer<Type, Integer> onPick;
    /** The whole plan's gear, or null to cost only the selected setup. */
    private final Collection<Gear> planGear;
    /** The plan overview lists potions separately and uses phase icons in place of the target's prayers. */
    private final boolean goingIn;
    /** While the button is held, the setup to show again on release (found or tried on); null otherwise. */
    Setup peekReturn;
    /** Searches the open slot's items by name; kept across rebuilds, and only the list under it is redrawn as it changes. */
    private final IconTextField swapSearch = new IconTextField();
    /** The range of rows under the equipment grid. Everything below stays in place when the slot changes. */
    private int swapStart, swapEnd;
    private final JPanel swapList = new JPanel();
    EquipmentGrid grid;

    private Monster target(){ return results.getMonster(); }

    /** Each subclass calls this once, after its comparison button or fight details are ready. */
    final void openInitial(Type kept){
        column(this);

        tabs.setName("styleTabs");
        add(centred(tabs));
        swapSearch.setName("swapSearch");
        search(swapSearch, 0, "Search items...", this::searchSwaps);
        column(swapList);
        column(body);
        add(left(body));

        var order = new ArrayList<>(results.getByType().keySet());
        order.sort(Comparator.comparingDouble(t -> -dps(best(t))));

        // A recalculation keeps the picked style; new results open on the best (first) one.
        if(order.isEmpty()) return;
        for(var lock : results.getLocks()) locks.put(lock.getSlot(), lock);
        // Even rows: seven styles show as four and three, never six and a stray one.
        int count = order.size(), rows = (count + TABS_PER_ROW - 1) / TABS_PER_ROW;
        ((GridLayout) tabs.getLayout()).setColumns((count + rows - 1) / rows);
        for(Type type : order) tabs.add(new StyleTab(type));
        open(order.contains(kept) ? kept : order.get(0));
    }

    /** Recomputes the trip supplies after a supply-only setting changed; the setups, a what-if and open swaps stay. */
    void refreshSupplies(){
        if(selected == null) return;
        Setup shown = peekReturn == null ? selected : peekReturn;
        peekReturn = null;
        var potions = potionsFor(shown);
        var supplies = display(shown, potions);

        // A what-if stays on screen, but the bank always follows the search result.
        if(shown != searched){
            potions = potionsFor(searched);
            supplies = plugin.tripSupplies(searched, results, potions);
        }
        var monster = target();
        if(monster != null) potions.removeIf(p -> !Supplies.takes(p, monster));
        plugin.setBankHighlightedSetup(searched, potions, supplies);
    }

    /** Shows a setup the search found and gives it to the bank; any what-if swap is dropped. */
    private void select(Type type, Setup setup){
        selectedType = type;
        selected = searched = setup;
        swapSlot = null;
        peekReturn = null;
        tabs.repaint();
        refreshSupplies();
    }

    /** Shows the setup, found or with a what-if tried on (the bank keeps the found one). */
    void show(Setup setup){ display(setup, potionsFor(setup)); }

    /** Reuse the same potion choice for trip supplies, boost icons and the bank. */
    private List<Supply> display(Setup setup, List<Potion> potions){
        selected = setup;
        if(peekReturn == null) loadPeek();
        var supplies = plugin.tripSupplies(setup, results, potions);
        rebuildBody(potions, supplies);
        restyle(this);
        return supplies;
    }

    /** Opens the slot's swaps under the grid, or closes them when they are open. */
    private void pickSlot(Slot slot){
        if(peekReturn != null) return;
        Slot next = slot == swapSlot ? null : slot;
        // Clear the previous query without triggering a second search through its listener.
        swapSlot = null;
        swapSearch.setText("");
        swapSlot = next;
        loadSwaps();
        updateSwaps();
        // The list restyles itself as matches arrive. The heading and search field are new.
        for(int i = swapStart; i < swapEnd - 1; i++) restyle((Container) body.getComponent(i));
        redraw(body);
    }

    /** Tries a swap on, or Undo's searched setup: the whole result follows, and the open swaps are worked out around it. */
    private void tryOn(Setup setup){
        selected = setup;
        loadSwaps();
        show(setup);
    }

    /** Works out the open slot's swaps for the shown setup on the search thread; the body shows them when they arrive. */
    private void loadSwaps(){
        Setup shown = selected;
        Slot slot = swapSlot;
        Type type = selectedType;
        String search = swapSearch.getText();
        swaps = results.getRecalculators() == null ? List.of() : null;
        if(slot == null || swaps != null) return;
        plugin.offThread(() -> {
            List<Setup> found = UNAVAILABLE;
            try {
                found = results.getRecalculators().apply(type).swaps(shown, slot,
                    search.trim().isEmpty() ? SWAPS : SEARCHED_SWAPS, search);
            } finally {
                showSwaps(shown, slot, search, found);
            }
        }, () -> showSwaps(shown, slot, search, UNAVAILABLE));
    }

    /** The search text changed: work the open slot's swaps out again and show that they are coming. */
    private void searchSwaps(){
        if(swapSlot == null || selected == null) return;
        loadSwaps();
        fillSwaps();
    }

    /** Shows swaps worked out for a slot, or {@link #UNAVAILABLE} when that failed, unless others were asked for since. */
    private void showSwaps(Setup shown, Slot slot, String search, List<Setup> found){
        SwingUtilities.invokeLater(() -> {
            // A held comparison hides the swaps, but they still belong to the setup we return to.
            if((peekReturn == null ? selected : peekReturn) == shown && swapSlot == slot && search.equals(swapSearch.getText())){
                swaps = found;
                if(peekReturn == null) fillSwaps();
            }
        });
    }

    // ------------------------------------------------------------ tabs

    private void open(Type type){
        Integer id = weapons.get(type);
        if(id != null){
            for(Setup setup : results.getByType().get(type)){
                if(weaponId(setup) == id){
                    select(type, setup);
                    return;
                }
            }
        }
        select(type, best(type));
    }

    private static int weaponId(Setup setup){
        Gear weapon = setup.getLoadout().getWeapon();
        return weapon == null ? 0 : weapon.getId();
    }

    private Setup best(Type type){ return results.getByType().get(type).get(0); }

    /** A monster search can compare the current setup and each tab with a second search. */
    void loadPeek(){}
    void updatePeek(){}

    final void refreshComparison(){
        for(Component tab : tabs.getComponents()) ((StyleTab) tab).compare();
        tabs.repaint();
        if(grid != null) updatePeek();
    }

    String tabDetail(StyleTab tab, Setup found){ return " with " + itemName(found.getLoadout().getWeapon()); }

    private static String typeName(Type type){ return titleCase(type.name().toLowerCase(Locale.ROOT)); }

    /**
     * Attack-style tab: the style's icon on a dark square, orange when selected, with its percentage of Best in slot
     * DPS in the corner (like a stack size) when under 100.
     */
    final class StyleTab extends JComponent {
        private final BufferedImage icon;
        final Type type;
        int percent = -1;

        StyleTab(Type type){
            this.type = type;
            Integer itemId = TAB_ITEM_ICONS.get(type);
            if(itemId != null){
                var img = itemManager.getImage(itemId);
                img.onLoaded(this::repaint);
                icon = img;
            } else {
                icon = skillIcons.getSkillImage(type == Type.MAGIC ? Skill.MAGIC : Skill.RANGED);
            }
            setPreferredSize(new Dimension(TAB_SIZE, TAB_SIZE));
            compare();
            onClick(this, () -> {
                onPick.accept(type, null);
                open(type);
            });
        }

        private void compare(){
            Setup found = best(type);
            setToolTipText(typeName(type) + ": " + fmt(dps(found)) + " DPS" + tabDetail(this, found));
        }

        @Override protected void paintComponent(Graphics g){
            var pen = smooth(g);
            int width = getWidth(), height = getHeight();
            pen.setColor(type == selectedType ? color("tabSelected") : WELL);
            pen.fillRoundRect(0, 0, width - 1, height - 1, 6, 6);
            if(icon != null && icon.getWidth() > 0){
                int iconWidth = icon.getWidth(), iconHeight = icon.getHeight();
                // Fit inside the tab, keeping the aspect ratio (item icons are 36x32).
                double scale = min(1.0, min((width - 4) / (double) iconWidth,
                    (height - 4) / (double) iconHeight));
                int w = (int) round(iconWidth * scale), h = (int) round(iconHeight * scale);
                pen.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                pen.drawImage(icon, (width - w) / 2, (height - h) / 2, w, h, null);
            }
            if(percent >= 0 && percent < 100){
                String text = percent + "%";
                pen.setFont(FontManager.getRunescapeSmallFont());
                int x = width - pen.getFontMetrics().stringWidth(text) - 2;
                pen.setColor(Color.BLACK);
                pen.drawString(text, x + 1, height - 1);
                pen.setColor(YELLOW);
                pen.drawString(text, x, height - 2);
            }
            pen.dispose();
        }
    }

    // ------------------------------------------------------------ body

    private void rebuildBody(List<Potion> potions, List<Supply> supplies){
        body.removeAll();
        Outfit l = selected.getLoadout();
        var d = selected.getDps();

        body.add(spacer(6));
        if(peekReturn == null && selected != searched) body.add(left(whatIfRow()));
        grid = new EquipmentGrid(selected, locks, plugin, itemManager, sprites, ammoCount, this::pickSlot);
        updatePeek();
        body.add(centred(grid));
        swapStart = swapEnd = body.getComponentCount();
        updateSwaps();
        body.add(spacer(6));
        body.add(left(styleRow(l, potions)));
        body.add(spacer(6));

        var runes = RuneUse.of(selected, target().getHitpoints(),
            results.getBaseMagic(), results.getBoostedMagic());
        boolean poweredStaff = selected.getCombatClass() == Combat.MAGIC && l.getSpell() == null;
        JPanel stats = statsBox(d, thrallFor(selected), runes, plugin != null && plugin.isSunfireRunes(), poweredStaff);
        if(plugin != null)
            addTripLines(stats, selected, Supplies.kills(target(), plugin.getKillsPerTrip()), supplies);
        collapsible(stats);
        body.add(left(stats));
        var special = selected.getSpecial();
        if(special != null) addBox(specBox(special, l));
        addBox(costBox(l, special));

        var others = results.getByType().getOrDefault(selectedType, List.of());
        if(others.size() > 1){
            body.add(heading(typeName(selectedType) + " setups"));
            for(Setup r : others) body.add(left(alternativeRow(r, r == searched)));
        }
        redraw(body);
    }

    private void addBox(JPanel box){
        body.add(spacer(4));
        body.add(left(box));
    }

    private static void redraw(JPanel panel){
        panel.revalidate();
        panel.repaint();
    }

    private static JPanel heading(String text){
        var header = new JLabel(text);
        header.setFont(FontManager.getRunescapeBoldFont());
        header.setForeground(color("accent"));
        header.setBorder(new EmptyBorder(8, 0, 2, 0));
        return left(header);
    }

    /** "What-if: +0.42 DPS" against the found setup, naming the swaps on hover, with Undo back to it. */
    private JPanel whatIfRow(){
        JPanel row = darkPanel(new BorderLayout(6, 0));
        row.setBorder(new EmptyBorder(0, 0, 4, 0));
        JLabel label = small("What-if: " + signed(dps(selected) - dps(searched)) + " DPS", color("accent"));
        label.setName("whatIf");
        List<String> changes = new ArrayList<>();
        Outfit was = searched.getLoadout(), now = selected.getLoadout();
        for(Slot slot : Slot.values()) change(changes, was.get(slot), now.get(slot));
        change(changes, was.getLoadedAmmo(), now.getLoadedAmmo());
        label.setToolTipText(html(String.join("<br>", changes), TIP_WRAP_WIDTH));
        row.add(label);
        JLabel undo = small("Undo", Color.WHITE);
        undo.setName("whatIfUndo");
        undo.setToolTipText("Back to the setup the search found");
        onClick(undo, () -> tryOn(searched));
        row.add(undo, EAST);
        return row;
    }

    private static void change(List<String> changes, Gear before, Gear after){
        if(before != after) changes.add(itemName(before) + " to " + itemName(after));
    }

    /** Opening another slot leaves the equipment, stats and costs in place. Hide the swaps while peeking. */
    private void updateSwaps(){
        Slot open = peekReturn == null ? swapSlot : null;
        grid.setOpen(open);
        while(swapEnd > swapStart) body.remove(--swapEnd);
        if(open != null){
            body.add(heading(open.getDisplayName() + " swaps"), swapEnd++);
            body.add(left(swapSearch), swapEnd++);
            body.add(swapList, swapEnd++);
            fillSwaps();
        }
    }

    /** The swaps list itself: searched or not, better items above the one worn and worse below. */
    private void fillSwaps(){
        swapList.removeAll();
        if(swaps == null || swaps == UNAVAILABLE)
            swapList.add(left(caption(swaps == null ? "Working out swaps..." : "Swaps unavailable")));
        else
            addSwapRows();
        restyle(swapList);
        redraw(swapList);
    }

    private void addSwapRows(){
        int current = -1;
        for(Setup swap : swaps){
            double delta = dps(swap) - dps(selected);
            if(current < 0 && delta < 0) current = swapList.getComponentCount();
            Gear item = swapItem(swap.getLoadout());
            swapList.add(pickRow(item, signed(delta) + " dps<br>" + costNote(swap), false,
                fmt(dps(swap)) + " DPS with " + itemName(item) + " instead", () -> tryOn(swap)));
        }
        String note = !swaps.isEmpty() ? "current" : swapSearch.getText().trim().isEmpty()
            ? "no other item<br>fits this slot" : "no item<br>matches the search";
        // Insert before the first worse swap, or append (-1) when none is worse.
        swapList.add(pickRow(swapItem(selected.getLoadout()), note, true, null, null), current);
    }

    /** The item the open slot shows: a blowpipe's darts in the ammo slot. */
    private Gear swapItem(Outfit l){
        return swapSlot == Slot.AMMO && l.getLoadedAmmo() != null ? l.getLoadedAmmo() : l.get(swapSlot);
    }

    private static String itemName(Gear item){ return item == null ? "empty" : titleCase(item.getName()); }

    static double dps(Setup setup){ return setup.getDps().getDps(); }

    private static String signed(double delta){ return (delta < 0 ? "-" : "+") + fmt(abs(delta)); }

    /** Statistics, followed by expected attack and support rune use per kill. */
    JPanel statsBox(Dps d, Thrall thrall, RuneUse runes, boolean sunfire, boolean poweredStaff){
        // One column, each row only as tall as its own text, so a wrapped max-hit note doesn't stretch every row
        JPanel box = framed(new GridBagLayout(), 2, 4, color("dpsEdge"));
        String detail = d.getMaxHitDetail();
        boolean area = d.getTargetsHit() > 1;
        line(box, "<b>" + (area ? "Total DPS: " : "DPS: ") + fmt(d.getDps()) + "</b>");
        if(thrall != null)
            line(box, "Incl. thrall: +" + fmt(thrall.getDps()), "thrallDps",
                thrall.displayName(thrallType()) + ": max " + thrall.getMaxHit() + ", always hits");
        String max = (area ? "Primary max: " : "Max hit: ") + d.getMaxHit();
        line(box, detail == null ? max : html(max + " (" + detail + ")", STAT_WRAP_WIDTH));
        line(box, "Accuracy: " + tenth(d.getAccuracy() * 100) + "%");
        line(box, (area ? "Avg attack: " : "Avg hit: ") + fmt(d.getAverageHit()));
        line(box, "Speed: " + fmt(d.getExpectedSpeedTicks() * 0.6) + "s");
        int hp = target().getHitpoints();
        if(hp > 0) addKillTime(box, d);
        if(area){
            line(box, "Primary DPS: " + fmt(d.getPrimaryDps()));
            line(box, "Enemies hit: " + d.getTargetsHit());
        }
        if(hp <= 0){
            line(box, "No fixed HP", null, "Kill time and per-kill estimates are unavailable");
            return box;
        }
        double kph = d.getDps() * 3600 / hp;
        line(box, "Est. KPH: " + tenth(kph), null, "DPS / enemy HP; continuous combat, no downtime");
        if(runes != null && !runes.getAttack().isEmpty()){
            line(box, "Runes/kill: " + runeEntries(runes.getAttack(), sunfire), "runesPerKill",
                "Expected per kill, minus staff and tome supply");
        } else if(poweredStaff){
            line(box, "Runes/kill: uses charges, not counted", "runesPerKill", null);
        }
        if(runes != null && !runes.getSupport().isEmpty())
            line(box, "Support/kill: " + runeEntries(runes.getSupport(), sunfire), "supportRunesPerKill",
                "Averaged over duration, without the Master Combat Achievements reward");
        return box;
    }

    void addKillTime(JPanel box, Dps d){
        double ttk = d.getPrimaryDps() > 0 ? results.getStartingHitpoints() / d.getPrimaryDps() : 0;
        line(box, "TTK: ~" + String.format(Locale.ROOT, ttk < 9.95 ? "%.1f" : "%.0f", ttk) + "s", null, "Enemy hitpoints / DPS, ignoring overkill");
    }

    /** A trip's combat time, prayer use per kill and supplies (Kills per trip), then the overhead advice, below the setup's stats. */
    void addTripLines(JPanel box, Setup setup, int kills, List<Supply> supplies){
        int first = box.getComponentCount();
        // Raid targets have no trip: the raid hands out its supplies. Their overhead advice still shows.
        boolean trip = target() == null || Scaling.raid(target()) == Scaling.Raid.NONE;
        double seconds = Supplies.killSeconds(setup, results) * kills;
        if(trip && kills > 1 && Double.isFinite(seconds))
            line(box, "Trip combat: ~" + duration(seconds), "tripCombatTime",
                "Kills per trip times TTK; no banking");
        double prayer = trip && !goingIn ? Supplies.prayerPerKill(setup, results) : 0;
        if(prayer > 0)
            line(box, "Prayer/kill: ~" + tenth(prayer) + " points", "prayerPerKill",
                "Offensive prayer and the overhead below");
        if(supplies != null && !supplies.isEmpty()){
            line(box, html("Supplies: " + Supplies.summary(supplies), STAT_WRAP_WIDTH), "tripSupplies",
                "Bottles and food for one trip");
            if(Supplies.usedSlots(setup, supplies) > Supplies.INVENTORY_SLOTS)
                line(box, "Doesn't fit one inventory: fewer kills per trip", "tripOverflow", null)
                    .setForeground(color("warning"));
        }
        // A god no usable item covers has nothing in the supplies or the bank layout, so say so here.
        for(var need : results.getGodItems() == null ? List.<GodWarsProtection.Need>of()
            : results.getGodItems()){
            if(need.getItems().isEmpty() && !need.covered(setup))
                line(box, html("No " + titleCase(need.getGod()) + " item: its followers will attack", STAT_WRAP_WIDTH),
                    "missingGodItem", "Not owned, excluded or not wearable in this search").setForeground(color("warning"));
        }
        divide(box, first);
        Overheads.Advice advice = goingIn ? null : results.overhead(setup.getCombatClass());
        if(advice != null){
            int at = box.getComponentCount();
            line(box, html(overheadText(advice), STAT_WRAP_WIDTH), "protectionPrayer", "Static advice from the Wiki");
            divide(box, at);
        }
    }

    /**
     * The overhead advice and the Wiki's note: "Overhead: Protect from Magic: ..." (a note that opens with the summary,
     * "None needed at range: ...", continues it), then any advised overhead excluded in Rules.
     */
    private static String overheadText(Overheads.Advice advice){
        String summary = advice.summary(), note = advice.getNote();
        note = note.startsWith(summary) ? note.substring(summary.length()) : ": " + note;
        String excluded = advice.getExcluded().stream().map(Overheads.Overhead::toString).collect(joining(" and "));
        return "<b>Overhead: " + escape(summary) + "</b>" + escape(note)
            + (excluded.isEmpty() ? "" : "<br>" + escape(excluded) + " excluded in Rules.");
    }

    /** Shows only the box's first (DPS) line until it is clicked; another click hides the rest again. */
    static void collapsible(JPanel box){
        JLabel head = (JLabel) box.getComponent(0);
        head.setName("statsToggle");
        hand(head);
        head.setToolTipText("Show or hide details and overhead advice");
        head.setHorizontalTextPosition(SwingConstants.LEFT);
        head.setIconTextGap(6);
        Runnable show = () -> {
            head.setIcon(Chevron.fold(statsOpen));
            for(int i = 1; i < box.getComponentCount(); i++) box.getComponent(i).setVisible(statsOpen);
            redraw(box);
        };
        show.run();
        head.addMouseListener(new MouseAdapter(){
            @Override public void mousePressed(MouseEvent e){
                statsOpen = !statsOpen;
                show.run();
            }
        });
    }

    /** A thin rule above the component at {@code index}, starting a new group of lines; nothing when none was added. */
    private static void divide(JPanel box, int index){
        if(index < box.getComponentCount())
            ((JComponent) box.getComponent(index)).setBorder(createCompoundBorder(new EmptyBorder(2, 0, 0, 0),
                createCompoundBorder(createMatteBorder(1, 0, 0, 0, ColorScheme.MEDIUM_GRAY_COLOR),
                    new EmptyBorder(3, 0, 0, 0))));
    }

    /** Seconds as "3m 05s", or "1h 02m" from an hour. */
    static String duration(double seconds){
        long total = round(seconds);
        return total < 3600 ? total / 60 + "m " + String.format("%02d", total % 60) + "s"
            : total / 3600 + "h " + String.format("%02d", total / 60 % 60) + "m";
    }

    private static String runeEntries(Map<Integer, Double> counts, boolean sunfire){
        return counts.entrySet().stream().map(entry -> (entry.getValue() < 0.05 ? "<0.1" : tenth(entry.getValue())) + " "
            + (sunfire && entry.getKey() == FIRERUNE ? "fire/sunfire" : RuneUse.runeName(entry.getKey())))
            .collect(joining(", "));
    }

    /** The special attack mixed into the kill: its weapon, energy, uses per kill and one spec's stats. */
    private JPanel specBox(SpecialPlan plan, Outfit worn){
        JPanel box = framed(new BorderLayout(6, 0), 3, 3, color("specEdge"));
        var special = plan.getSpecial();
        boolean newWeapon = plan.getWeapon() != worn.getWeapon();
        JPanel icons = clearPanel(new GridLayout(1, 0, 2, 0));
        for(Gear item : new Gear[]{plan.getWeapon(), plan.getOffhand(), plan.getAmmo()}){
            if(item != null){
                JLabel icon = itemIcon(item.getId(), 36, itemName(item));
                // No slot: locks belong to the worn gear, so the spec items only offer Exclude and Mark as owned.
                icon.setComponentPopupMenu(ItemMenus.create(item, null, false, plugin));
                icons.add(icon);
            }
        }
        if(icons.getComponentCount() > 0) box.add(icons, WEST);
        String uses = newWeapon ? "switch" : plan.getOffhand() != null ? "add off-hand" : "same weapon";
        var spec = plan.getSpec();
        JLabel label = stat(tint("#FF9F40", escape(titleCase(special.getName())))
            + " spec (" + special.getEnergy() + "%)"
            + "<br>~" + tenth(plan.getSpecsPerKill()) + " per kill, " + uses
            + "<br>Max " + spec.getMaxHit() + (special.getKind() == SpecialAttack.Kind.ZORYA ? " total" : "")
            + ", " + tenth(spec.getAccuracy() * 100) + "% acc");
        // The label already shows energy, specs per kill, max hit and accuracy; the icons show the spec weapon.
        box.setToolTipText("Without specs: " + fmt(plan.getOrdinary().getDps()) + " DPS"
            + (newWeapon ? "; switch weapons for it" : ""));
        box.add(label);
        return box;
    }

    /** The setup's priced items: worn, loaded ammo, and the spec items carried for it (nulls for empty slots). */
    private static List<Gear> pricedItems(Outfit l, SpecialPlan special){
        List<Gear> items = new ArrayList<>(16);
        for(Slot slot : Slot.values()) items.add(l.get(slot));
        items.add(l.getLoadedAmmo());
        if(special != null){
            if(special.getWeapon() != l.getWeapon()){
                // The spec weapon (and a spec blowpipe's darts) are carried in the inventory.
                items.add(special.getWeapon());
                items.add(special.getLoadedAmmo());
            }
            items.add(special.getOffhand());
            items.add(special.getAmmo());
        }
        return items;
    }

    JPanel costBox(Outfit l, SpecialPlan special){
        long total = 0, ownedValue = 0;
        int unpriced = 0;
        List<String> other = new ArrayList<>();
        boolean plan = planGear != null;
        for(Gear item : plan ? planGear : pricedItems(l, special)){
            if(item == null) continue;
            boolean ammo = Weapons.consumedPerAttack(item);
            long price = plugin.price(item);
            boolean held = plugin.owns(item);
            long units = ammo ? max(0, ammoCount) : 1;
            long ownedUnits = !held ? 0 : ammo ? min(units, plugin.heldQuantity(item)) : 1;
            if(ItemCosts.isKnown(price)){
                total += price * units;
                ownedValue += price * ownedUnits;
            } else {
                if(ownedUnits < units) unpriced++;
                if(plan) continue;
            }
            // A plan quotes the missing quantity. The single setup quotes the shop once per unowned item.
            long missing = plan ? units - ownedUnits : held ? 0 : 1;
            String currency = missing > 0 ? plugin.shopCurrency(item) : null;
            if(currency != null) other.add((missing > 1 ? missing + " x " : "") + currency);
        }
        long buy = total - ownedValue;
        String unknown = unpriced == 0 ? "" : " + " + tint("#FF6B6B", unpriced + " unpriced");
        String elsewhere = other.isEmpty() ? "" : " + " + escape(String.join(" + ", other));

        JPanel box = framed(new BorderLayout(), 3, 3, color("costEdge"));
        String owned = hex(color("owned"));
        String priceColor = buy == 0 && unpriced == 0 && (plan || other.isEmpty()) ? "#FFFFFF" : "#FFD24D";
        JLabel label = centredStat("Cost: " + tint(owned, Budget.format(total)) + unknown
            + " (own " + tint(owned, Budget.format(ownedValue)) + ")<br>To buy: "
            + tint(priceColor, Budget.format(buy) + (plan ? "" : elsewhere)) + unknown + (plan ? elsewhere : ""));
        label.setToolTipText((plan ? "The fight's gear, worn and carried. " : "")
            + "Cost minus owned = to buy; " + (unpriced > 0 ? "unpriced left out"
            : ammoCount > 0 ? "ammo x" + ammoCount + " included" : "ammo not counted"));
        box.add(label);
        if(results.getDeathRisk() != null){
            long risk = results.getDeathRisk().applyAsLong(selected);
            JLabel line = centredStat("Risk: " + tint("#FFD24D", risk == Long.MAX_VALUE ? "unknown" : Budget.format(risk))
                + " lost on death");
            line.setName("wildernessRisk");
            line.setToolTipText("Value plus repair fees, minus items kept on death");
            box.add(line, SOUTH);
        }
        return box;
    }

    private JPanel styleRow(Outfit l, List<Potion> potions){
        JPanel row = darkPanel(new BorderLayout(6, 0));

        var spell = l.getSpell();
        var card = new JPanel(new BorderLayout());
        // A red edge like the game's selected combat style, on the same dark box as the stats.
        card.setBackground(color("boxFill"));
        ownColours(card);
        card.setBorder(createCompoundBorder(createMatteBorder(0, 3, 0, 0, color("styleEdge")),
            new EmptyBorder(2, 6, 2, 6)));
        Style style = l.getStyle();
        String name = "", sub = "";
        if(spell != null){
            name = spell.toString();
            sub = style != null && style.isManualCast() ? "Manual cast" : "Autocast";
        } else if(style != null){
            name = style.getType() == Type.MAGIC && Weapons.isPoweredStaff(l.getWeapon())
                ? "Built-in spell" : titleCase(style.getName());
            sub = typeName(style.getType()) + ", " + titleCase(style.getStance());
        }
        JLabel label = centredStat("<center>" + tint("#FF9F40", escape(name)) + "<br>" + escape(sub) + "</center>");
        if(style != null){
            int range = AttackReach.range(l.getWeapon(), style);
            label.setToolTipText(range == 0 ? "Attack range unknown" : "Attack range: " + range + " tiles");
        }
        card.add(label);
        if(spell != null){
            var menu = ItemMenus.of("Exclude " + titleCase(spell.getName()),
                () -> plugin.setSpellRule(spell.getLowerName(), SpellRule.BLOCK));
            card.setComponentPopupMenu(menu);
            label.setComponentPopupMenu(menu);
        }
        int spellSprite = spell == null ? -1 : Runes.sprite(spell.getName());
        if(sprites != null && spellSprite >= 0){
            // The spell's spellbook icon on the left, balanced by an empty slot so the text stays centred
            var spellIcon = new SpriteIcon(spellSprite, null);
            spellIcon.setComponentPopupMenu(card.getComponentPopupMenu());
            card.add(spellIcon, WEST);
            JPanel balance = clearPanel(new FlowLayout());
            balance.setPreferredSize(spellIcon.getPreferredSize());
            card.add(balance, EAST);
        }
        row.add(card, NORTH);

        JPanel boosts = darkPanel(new GridLayout(0, 5, 2, 0));
        addPrayerIcons(boosts);
        if(results.isMarkOfDarkness() && spell != null && spell.getLowerName().contains("demonbane")
            && target().hasAttribute("demon")){
            var mark = new SpriteIcon(SpriteID.MagicNecroOn.MARK_OF_DARKNESS,
                "Mark of Darkness (boosts demonbane spells against demons)");
            mark.setComponentPopupMenu(ItemMenus.of("Exclude Mark of Darkness",
                () -> plugin.setSpellRule("mark of darkness", SpellRule.BLOCK)));
            boosts.add(mark);
        }
        var thrall = thrallFor(selected);
        if(thrall != null){
            var type = thrallType();
            var icon = new SpriteIcon(THRALL_SPRITES.get(type),
                thrall.displayName(type) + " (+" + fmt(thrall.getDps()) + " DPS included)");
            icon.setName("thrallIcon");
            icon.setComponentPopupMenu(ItemMenus.of("Turn off thralls", () -> plugin.setConfig("thrall", false)));
            boosts.add(icon);
        }
        if(!goingIn) addPotions(boosts, potions);
        row.add(boosts);
        return row;
    }

    void addPrayerIcons(JPanel boosts){
        Combat cls = selected.getCombatClass();
        var advice = results.overhead(cls);
        if(advice != null) boosts.add(overheadIcon(advice));
        var prayer = results.getPrayers().get(cls);
        if(prayer != null){
            String name = titleCase(prayer.getName());
            Integer sprite = PrayerBook.SPRITES.get(prayer.getName().toLowerCase(Locale.ROOT));
            JComponent icon = sprite == null ? small(name, YELLOW) : new SpriteIcon(sprite, name);
            icon.setComponentPopupMenu(ItemMenus.of("Exclude " + name,
                () -> plugin.setPrayerExcluded(prayer.getName(), true)));
            boosts.add(icon);
        }
    }

    private void addPotions(JPanel boosts, List<Potion> potions){
        for(Potion p : potions)
            boosts.add(boostIcon(p.getId(), titleCase(p.getName()), "", null));
        var antifire = results.getAntifire();
        if(antifire != null && antifire != Antifire.NONE)
            boosts.add(boostIcon(antifire.getItemId(), antifire.toString(), " (assumed against dragonfire)", "antifireIcon"));
        Supply cure = Supplies.cure(selected, target(), plugin.getExcluded()::contains);
        if(cure != null)
            boosts.add(boostIcon(cure.getIds().get(0), cure.getName(), " (the target "
                + ("venom".equals(target().getPoisons()) ? "envenoms" : "poisons") + " you)", "cureIcon"));
    }

    /**
     * The overhead to pray against the target, or the Prayer icon when none is needed or every advised one is
     * excluded. Its hover text is the Wiki advice; right-click excludes an advised overhead or allows an excluded one.
     */
    JComponent overheadIcon(Overheads.Advice advice){
        Integer sprite = advice.getPrayer() == null ? null
            : PrayerBook.SPRITES.get(advice.getPrayer().toString().toLowerCase(Locale.ROOT));
        var icon = new SpriteIcon(sprite == null ? SpriteID.Staticons.PRAYER : sprite, null);
        icon.setName("overheadIcon");
        icon.setToolTipText(html(overheadText(advice), TIP_WRAP_WIDTH));
        var menu = new JPopupMenu();
        for(var o : advice.getSwitches())
            ItemMenus.add(menu, "Exclude " + o, () -> plugin.setPrayerExcluded(o.toString(), true));
        for(var o : advice.getExcluded())
            ItemMenus.add(menu, "Allow " + o, () -> plugin.setPrayerExcluded(o.toString(), false));
        icon.setComponentPopupMenu(menu.getComponentCount() == 0 ? null : menu);
        return icon;
    }

    /** Potions and hearts a setup in the selected tab assumes; the atlatl also uses the Strength boost. */
    private List<Potion> potionsFor(Setup setup){ return potionsFor(results, selectedType, setup.getCombatClass()); }

    static List<Potion> potionsFor(SearchResults results, Type type, Combat cls){
        var potions = new ArrayList<>(results.getPotions().getOrDefault(cls, List.of()));
        if(type == Type.ATLATL){
            for(Potion p : results.getPotions().getOrDefault(Combat.MELEE, List.of())){
                if("strength".equalsIgnoreCase(p.getSkill()) && potions.stream().noneMatch(x -> x.getId() == p.getId()))
                    potions.add(p);
            }
        }
        return potions;
    }

    /** The thrall this setup's DPS includes, or null. */
    private Thrall thrallFor(Setup setup){
        return setup.getSupportSpells() != null && setup.getSupportSpells().contains(SupportSpell.THRALL)
            ? results.getThrall() : null;
    }

    /** The thrall type that can damage this target, magic first; ghostly when none is known. */
    private Thrall.Type thrallType(){
        var type = Thrall.eligibleType(target());
        return type == null ? Thrall.Type.GHOSTLY : type;
    }

    private JPanel alternativeRow(Setup r, boolean current){
        var plan = r.getSpecial();
        return pickRow(r.getLoadout().getWeapon(), fmt(dps(r)) + " dps<br>" + costNote(r), current,
            plan == null ? "Show this setup" : "Show setup; specs with " + itemName(plan.getWeapon()),
            () -> {
                onPick.accept(selectedType, weaponId(r));
                select(selectedType, r);
            });
    }

    /** "owned" in green, or the GP to buy in yellow ("+?" with unpriced items, "+ shop" with other currencies). */
    private String costNote(Setup r){
        // No GE: items bought with other currencies cost 0 coins, so the row isn't "owned" while it buys them.
        boolean elsewhere = pricedItems(r.getLoadout(), r.getSpecial()).stream()
            .anyMatch(item -> item != null && plugin.shopCurrency(item) != null && !plugin.owns(item));
        return r.getBuyCost() == 0 && r.getUnpricedItems() == 0 && !elsewhere ? tint(hex(color("owned")), "owned")
            : tint("#FFD24D", Budget.format(r.getBuyCost()) + (r.getUnpricedItems() > 0 ? "+?"
                : "") + (elsewhere ? " + shop" : ""));
    }

    /**
     * A row of the item's icon and name with a right-aligned two-line note, highlighted when {@code current}; hovering
     * shows the tip and a click runs {@code onClick} when given.
     */
    JPanel pickRow(Gear item, String note, boolean current, String tip, Runnable onClick){
        var row = new JPanel(new BorderLayout(4, 0));
        Color bg = color(current ? "rowCurrent" : "rowFill");
        row.setBackground(bg);
        ownColours(row);
        row.setBorder(current ? createCompoundBorder(
            createMatteBorder(0, 2, 0, 0, color("accent")), new EmptyBorder(1, 0, 1, 4))
            : new EmptyBorder(1, 2, 1, 4));
        if(item != null) row.add(itemIcon(item.getId(), 36, null), WEST);
        row.add(small(itemName(item), Color.WHITE));
        row.add(caption("<html><div style='text-align:right'>" + note + "</div></html>"), EAST);
        row.setToolTipText(tip);
        if(onClick != null){
            onClick(row, onClick);
            hover(row, () -> ColorScheme.DARK_GRAY_HOVER_COLOR, () -> bg);
        }
        JPanel wrap = left(row);
        wrap.setBorder(new EmptyBorder(1, 0, 1, 0));
        return wrap;
    }

    /** A boost's icon, whose menu excludes it and can look it up in Field Guide. */
    private JLabel boostIcon(int itemId, String name, String detail, String key){
        JLabel icon = itemIcon(itemId, 34, name + detail);
        icon.setName(key);
        icon.setComponentPopupMenu(ItemMenus.withFieldGuide(ItemMenus.of("Exclude " + name,
            () -> plugin.setExcluded(itemId, true)), itemId, plugin));
        return icon;
    }

    /** An item's icon, {@code width} wide, with hover text when not null. */
    private JLabel itemIcon(int itemId, int width, String tip){
        var icon = new JLabel();
        icon.setPreferredSize(new Dimension(width, 32));
        icon.setToolTipText(tip);
        itemManager.getImage(itemId).addTo(icon);
        return icon;
    }

    private final class SpriteIcon extends JComponent {
        private final int id;

        SpriteIcon(int id, String tooltip){
            this.id = id;
            setPreferredSize(new Dimension(30, 32));
            setToolTipText(tooltip);
        }

        @Override protected void paintComponent(Graphics g){ center(g, this, sprites.get(id, this::repaint)); }
    }

    /** A full-width row with {@code c} centred at its preferred size. */
    private static JPanel centred(Component c){
        JPanel row = darkPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
        row.add(c);
        return left(row);
    }

    /** GridBagLayout clones these constraints when each label is added. */
    private static final GridBagConstraints STAT_ROW = new GridBagConstraints(
        0, GridBagConstraints.RELATIVE, 1, 1, 1, 0, GridBagConstraints.CENTER, GridBagConstraints.HORIZONTAL,
        new Insets(2, 0, 0, 0), 0, 0);

    private static JLabel line(JPanel box, String html){ return line(box, html, null, null); }

    /** Adds a statistics line under the last, with its test name and hover text when not null. */
    static JLabel line(JPanel box, String html, String name, String tip){
        JLabel label = stat(html);
        label.setName(name);
        label.setToolTipText(tip);
        box.add(label, STAT_ROW);
        return label;
    }

    private static String tint(String hex, String text){ return "<font color='" + hex + "'>" + text + "</font>"; }

    private static JLabel centredStat(String html){
        JLabel label = stat(html);
        label.setHorizontalAlignment(JLabel.CENTER);
        return label;
    }

    private static JLabel stat(String html){
        var l = new JLabel(html.startsWith("<html>") ? html : "<html>" + html + "</html>");
        l.setFont(FontManager.getRunescapeSmallFont());
        l.setForeground(Color.WHITE);
        return l;
    }

    private static String fmt(double v){ return String.format(Locale.ROOT, "%.2f", v); }
    private static String tenth(double v){ return String.format(Locale.ROOT, "%.1f", v); }

    private static Component spacer(int h){ return strut(clearPanel(new FlowLayout()), h); }
}
