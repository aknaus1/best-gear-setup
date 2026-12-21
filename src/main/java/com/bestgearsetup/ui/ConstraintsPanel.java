package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.google.gson.JsonObject;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.*;
import java.util.stream.Stream;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.ImageUtil;
import static com.bestgearsetup.ui.Sidebar.*;
import static com.bestgearsetup.ui.PanelParts.*;

/**
 * Editor for gear rules: locks, excluded items, excluded prayers and spells, and items marked as owned by hand. Each
 * is a card listing the current rules above a search for adding another; prayers are a grid of the prayer book.
 */
class ConstraintsPanel extends JPanel {
    private static final int MAX_SUGGESTIONS = 8;
    /** Each card's words, by its key. */
    private static final JsonObject CARDS = Names.load("/com/bestgearsetup/rule-cards.json");
    private static final Color OWNED_COLOR = new Color(0x6BD56B), REMOVE_COLOR = new Color(0xFF6B6B);
    /** Wrap width inside a card, whose padding leaves less room than the sidebar's full width. */
    private static final int CARD_HTML_WIDTH = 140;
    /** An inventory item icon's size. */
    private static final Dimension ICON_SIZE = new Dimension(36, 32);

    private final BestGearSetupPlugin plugin;
    /** Null in tests, which show the rules without icons. */
    private final ItemManager itemManager;
    private final SpriteCache sprites;
    private final JComboBox<String> lockSlot = new JComboBox<>();
    private final RuleCard locks, exclusions, forcedSpells, blockedSpells, owned;
    private final SidebarSection prayers, spellbooks;
    private final JCheckBox allBooks = new JCheckBox("Exclude all spellbooks");
    private final Map<String, JCheckBox> spellbookToggles = new LinkedHashMap<>();
    /** Each card's heading counts its rules; the total marks the Rules button. */
    final SidebarSection.Accordion accordion = new SidebarSection.Accordion(true);
    private final JPanel prayerGrid = new JPanel(new GridLayout(0, 5, 2, 2));
    /** Excluded names that aren't in the prayer book, such as one typed in an earlier version. */
    private final JPanel otherPrayers = new JPanel();

    ConstraintsPanel(BestGearSetupPlugin plugin, ItemManager itemManager, SpriteCache sprites){
        this.plugin = plugin;
        this.itemManager = itemManager;
        this.sprites = sprites;
        column(this);
        add(left(accordion.expandCollapseAll("gear")));

        locks = new RuleCard("locks");
        lockSlot.setName("lockSlot");
        lockSlot.setToolTipText("Slot to search");
        lockSlot.addItem("Any slot");
        for(Slot slot : Slot.values()) lockSlot.addItem(slot.getDisplayName());
        lockSlot.addActionListener(e -> locks.suggest());
        Controls.field(lockSlot);
        locks.section.getContent().add(spaced(lockSlot));
        locks.addSearch(this::suggestLocks);

        exclusions = new RuleCard("exclusions");
        exclusions.addSearch(this::suggestExclusions);

        prayers = accordion.create("excludedPrayers", "Excluded prayers");
        add(left(prayers));
        prayers.getContent().add(hint("Click a prayer to exclude or allow it."));
        prayerGrid.setOpaque(false);
        prayers.getContent().add(transparent(prayerGrid));
        JPanel all = clearPanel(new GridLayout(1, 2, 4, 0));
        all.setBorder(new EmptyBorder(4, 0, 4, 0));
        all.add(allButton("excludeAllPrayers", "Exclude all", String.join(",", PrayerBook.SPRITES.keySet())));
        all.add(allButton("allowAllPrayers", "Allow all", ""));
        prayers.getContent().add(transparent(all));
        clearColumn(otherPrayers);
        prayers.getContent().add(transparent(otherPrayers));

        spellbooks = accordion.create(Options.EXCLUDED_SPELLBOOKS_KEY, "Excluded spellbooks");
        add(left(spellbooks));
        allBooks.setName("excludeAllSpellbooks");
        allBooks.setOpaque(false);
        allBooks.setToolTipText("Toggle all spellbooks without changing individual spell rules");
        allBooks.addActionListener(e -> plugin.setConfig(Options.EXCLUDED_SPELLBOOKS_KEY,
            allBooks.isSelected() ? String.join(",", Options.SPELLBOOKS) : ""));
        spellbooks.getContent().add(transparent(allBooks));
        for(String book : Options.SPELLBOOKS){
            var toggle = new JCheckBox(Game.titleCase(book));
            toggle.setOpaque(false);
            toggle.setToolTipText("Exclude " + Game.titleCase(book) + " spells");
            toggle.addActionListener(e -> plugin.setSpellbookExcluded(book, toggle.isSelected()));
            spellbookToggles.put(book, toggle);
            spellbooks.getContent().add(transparent(toggle));
        }

        forcedSpells = new RuleCard("forcedSpells");
        forcedSpells.addSearch(() -> suggestSpells(forcedSpells, plugin.getSpellFilter().getForced(), SpellRule.FORCE));

        blockedSpells = new RuleCard("blockedSpells");
        blockedSpells.addSearch(() -> suggestSpells(blockedSpells, plugin.getSpellFilter().getBlocked(), SpellRule.BLOCK));

        owned = new RuleCard("extraOwnedItems");
        owned.addSearch(this::suggestOwned);

        JLabel more = small(html("Persistent preferences (equipment, styles, experience and fill slots) are in "
            + "<b>Settings</b>."), ColorScheme.LIGHT_GRAY_COLOR);
        more.setBorder(new EmptyBorder(2, 2, 0, 0));
        add(left(more));
    }

    /** Limit the lock search to a slot (null for any) and put the cursor in it. */
    void startLockSearch(Slot slot){
        locks.section.setExpanded(true);
        lockSlot.setSelectedIndex(slot == null ? 0 : slot.ordinal() + 1);
        locks.search.setText("");
        locks.search.requestFocusInWindow();
    }

    private Slot selectedLockSlot(){
        int index = lockSlot.getSelectedIndex();
        return index <= 0 ? null : Slot.values()[index - 1];
    }

    /** Rebuild from the plugin's current state (after data load or config change). */
    void refresh(){
        Game data = plugin.getGameData();
        rebuildLocks(data);
        rebuildExcluded(data);
        var excludedBooks = plugin.getExcludedSpellbooks();
        allBooks.setSelected(excludedBooks.containsAll(Options.SPELLBOOKS));
        spellbookToggles.forEach((book, toggle) -> toggle.setSelected(excludedBooks.contains(book)));
        spellbooks.setSummary(excludedBooks);
        rebuildSpells(plugin.getSpellFilter());
        rebuildPrayers();
        rebuildOwned(data);
        locks.suggest();
        exclusions.suggest();
        owned.suggest();
    }

    /** Rebuild the owned list after the manual list changed. */
    void refreshOwned(){
        rebuildOwned(plugin.getGameData());
        owned.suggest();
    }

    private void rebuildLocks(Game data){
        locks.list.removeAll();
        var current = plugin.getLocks();
        current.forEach((slot, lock) -> {
            String slotName = slot.getDisplayName();
            JLabel icon = lock.getKind() == Lock.Kind.ITEM ? itemIcon(lock.getItemId()) : slotIcon(slot);
            locks.list.add(ruleRow(icon, lockLabel(data, slot, lock), slotName, "Unlock " + slotName,
                () -> plugin.setLock(slot, null)));
        });
        locks.finish(current.entrySet(), plugin::clearLocks);
    }

    /** What the lock list calls a lock: "Keep empty", "Always fill", or the locked item's name. */
    private static String lockLabel(Game data, Slot slot, Lock lock){
        switch(lock.getKind()){
            case EMPTY: return "Keep empty";
            case FILL: return "Always fill";
            default: return name(data == null ? null : data.getItem(slot, lock.getItemId()), lock.getItemId());
        }
    }

    /** The item's name, or its id while the game data doesn't have it. */
    private static String name(Gear item, int id){ return item == null ? "Item " + id : Game.titleCase(item.getName()); }

    private void rebuildExcluded(Game data){
        exclusions.list.removeAll();
        var excluded = plugin.getExcluded();
        for(int id : excluded){
            Gear item = data == null ? null : data.findItem(id);
            Potion boost = item != null || data == null ? null : data.findPotion(id);
            var antifire = Antifire.of(id);
            String name = item != null ? Game.titleCase(item.getName()) : boost != null ? Game.titleCase(boost.getName())
                : antifire != null ? antifire.toString() : "Item " + id;
            exclusions.list.add(ruleRow(itemIcon(id), name, item != null ? item.getSlot().getDisplayName()
                : boost != null || antifire != null ? "Boost" : null,
                "Use " + name + " again", () -> plugin.setExcluded(id, false)));
        }
        exclusions.finish(excluded, plugin::clearExclusions);
    }

    /** The prayer book with excluded prayers dimmed and outlined, then any other excluded names. */
    private void rebuildPrayers(){
        var excluded = plugin.getExcludedPrayers();
        prayerGrid.removeAll();
        PrayerBook.SPRITES.forEach((name, sprite) -> prayerGrid.add(prayerToggle(name, sprite, excluded.contains(name))));
        otherPrayers.removeAll();
        for(String name : excluded){
            if(!PrayerBook.SPRITES.containsKey(name))
                otherPrayers.add(ruleRow(iconLabel(), Game.titleCase(name), "not a prayer", "Remove " + Game.titleCase(name),
                    () -> plugin.setPrayerExcluded(name, false)));
        }
        prayers.setSummary(excluded);
        prayers.revalidate();
        prayers.repaint();
    }

    private JButton allButton(String name, String text, String value){
        var button = new JButton(text);
        button.setName(name);
        Controls.ghost(button);
        button.addActionListener(e -> plugin.setConfig(Options.EXCLUDED_PRAYERS_KEY, value));
        return button;
    }

    /**
     * One prayer's square: dimmed and outlined red while excluded. It changes on the press, before the setting is
     * saved and the search reruns, and lights up under the cursor so the click area is clear.
     */
    private JLabel prayerToggle(String name, int sprite, boolean excludedNow){
        String title = Game.titleCase(name);
        var toggle = new JLabel();
        toggle.setName("prayer:" + name);
        toggle.setHorizontalAlignment(SwingConstants.CENTER);
        toggle.setPreferredSize(new Dimension(34, 34));
        toggle.setOpaque(true);
        toggle.setBackground(Controls.WELL);
        hand(toggle);
        boolean[] excluded = {excludedNow};
        Runnable show = () -> {
            toggle.setBorder(excluded[0] ? BorderFactory.createLineBorder(REMOVE_COLOR, 2) : new EmptyBorder(2, 2, 2, 2));
            toggle.setToolTipText(excluded[0] ? title + " excluded: click to allow"
                : title + " (level " + PrayerBook.LEVELS.get(name) + "): click to exclude");
            toggle.getAccessibleContext().setAccessibleName((excluded[0] ? "Allow " : "Exclude ") + title);
            if(sprites != null)
                showSprite(icon -> toggle.setIcon(excluded[0]
                    ? new ImageIcon(ImageUtil.alphaOffset(((ImageIcon) icon).getImage(), 0.3f)) : icon), sprite);
        };
        show.run();
        toggle.addMouseListener(new MouseAdapter(){
            @Override public void mousePressed(MouseEvent e){
                if(!SwingUtilities.isLeftMouseButton(e)) return;
                excluded[0] = !excluded[0];
                show.run();
                plugin.setPrayerExcluded(name, excluded[0]);
            }
        });
        hover(toggle, () -> Theme.color("rowHover"), () -> Theme.color("well"));
        return toggle;
    }

    private void rebuildOwned(Game data){
        owned.list.removeAll();
        var manual = plugin.getOwnedItems().getManual();
        for(int id : manual){
            Gear item = data == null ? null : data.findItem(id);
            String name = name(item, id);
            owned.list.add(ruleRow(itemIcon(id), name, item == null ? null : item.getSlot().getDisplayName(),
                "Unmark " + name, () -> plugin.setManualOwned(id, false)));
        }
        owned.finish(manual, null);
    }

    /** Rebuild the blocked and forced cards from the current spell rules. */
    private void rebuildSpells(SpellFilter filter){
        Map<String, Spell> known = new HashMap<>();
        Map<String, Integer> order = new HashMap<>();
        int position = 0;
        for(Spell spell : plugin.getCombatSpells()){
            known.putIfAbsent(spell.getLowerName(), spell);
            order.putIfAbsent(spell.getLowerName(), position++);
        }
        listSpells(blockedSpells, filter.getBlocked(), known, order, plugin::clearBlockedSpells);
        listSpells(forcedSpells, filter.getForced(), known, order, plugin::clearForcedSpells);
        blockedSpells.suggest();
        forcedSpells.suggest();
    }

    /** List a card's spells in combat spell list order, leaving stale names in stored order. */
    private void listSpells(RuleCard card, Set<String> names, Map<String, Spell> known, Map<String, Integer> order,
        Runnable clear){
        card.list.removeAll();
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(Comparator.comparingInt(name -> order.getOrDefault(name, Integer.MAX_VALUE)));
        for(String name : sorted) card.list.add(spellRow(name, known.get(name)));
        card.finish(names, clear);
    }

    /** A spell rule shows its level and spellbook, or flags a stale name. */
    private JPanel spellRow(String name, Spell spell){
        String title = Game.titleCase(name);
        String detail = spell != null ? spellDetail(spell) : name.equals("mark of darkness") ? "Arceuus support spell"
            : "not in game data";
        JLabel icon = iconLabel();
        showSpellIcon(icon::setIcon, name);
        return ruleRow(icon, title, detail, "Remove " + title, () -> plugin.setSpellRule(name, SpellRule.ALLOW));
    }

    /** Show a spell's unlock level and spellbook, with fallbacks for incomplete game data. */
    private static String spellDetail(Spell spell){
        String spellbook = spell.getSpellbook();
        String label = spellbook == null ? "unknown spellbook" : Game.titleCase(spellbook);
        return spell.getLevel() > 0 ? "lvl " + spell.getLevel() + ", " + label : label;
    }

    private void suggestLocks(){
        Game data = plugin.getGameData();
        Slot only = selectedLockSlot();
        var current = plugin.getLocks();
        matches(locks, only, current.size(), item -> !isLockedTo(current.get(item.getSlot()), item)).forEach(item -> {
            String name = Game.titleCase(item.getName()), slotName = item.getSlot().getDisplayName();
            Lock lock = current.get(item.getSlot());
            // The button names the item and slot; the tooltip names the lock it would replace.
            String tooltip = lock == null ? "Lock to " + name : "Replaces lock: " + lockLabel(data, item.getSlot(), lock);
            itemButton(locks, item, only == null ? name + " (" + slotName + ")" : name, tooltip, () -> plugin.lockItem(item));
        });
    }

    private static boolean isLockedTo(Lock lock, Gear item){
        return lock != null && lock.getKind() == Lock.Kind.ITEM && lock.getItemId() == item.getId();
    }

    private void suggestExclusions(){
        var excluded = plugin.getExcluded();
        matches(exclusions, null, excluded.size(), item -> !excluded.contains(item.getId())).forEach(item -> {
            String name = Game.titleCase(item.getName());
            itemButton(exclusions, item, name + " (" + item.getSlot().getDisplayName() + ")", "Exclude " + name,
                () -> plugin.setExcluded(item.getId(), true));
        });
    }

    private void suggestOwned(){
        var manual = plugin.getOwnedItems().getManual();
        matches(owned, null, manual.size(), item -> !manual.contains(item.getId())).forEach(item ->
            itemButton(owned, item, Game.titleCase(item.getName()), "Mark as owned",
                () -> plugin.setManualOwned(item.getId(), true)));
    }

    /**
     * Items matching the card's search that {@code isNew} keeps, none before the game data loads; {@code taken} more
     * are searched to make up for those it drops.
     */
    private Stream<Gear> matches(RuleCard card, Slot only, int taken, Predicate<Gear> isNew){
        Game data = plugin.getGameData();
        return data == null ? Stream.empty() : data.searchItems(card.search.getText(), MAX_SUGGESTIONS + taken, only).stream()
            .filter(isNew).limit(MAX_SUGGESTIONS);
    }

    /** Like the item searches: nothing until the user types, then name-prefix matches before the rest. */
    private void suggestSpells(RuleCard card, Set<String> existing, SpellRule rule){
        String query = card.search.getText().trim().toLowerCase(Locale.ROOT);
        if(!query.isEmpty())
            plugin.getCombatSpells().stream()
                .filter(spell -> !existing.contains(spell.getLowerName()) && spell.getLowerName().contains(query))
                .sorted(Comparator.comparing((Spell spell) -> !spell.getLowerName().startsWith(query)))
                .limit(MAX_SUGGESTIONS).forEach(spell -> {
                    String name = Game.titleCase(spell.getName());
                    JButton row = suggestion(card, name + " (" + spellDetail(spell) + ")", Color.WHITE,
                        (rule == SpellRule.BLOCK ? "Exclude " : "Allow ") + name,
                            () -> plugin.setSpellRule(spell.getLowerName(), rule));
                    showSpellIcon(row::setIcon, spell.getName());
                });
    }

    /** A search suggestion with the item's icon; items you own are green. */
    private void itemButton(RuleCard card, Gear item, String text, String tooltip, Runnable add){
        JButton row = suggestion(card, text, plugin.owns(item) ? OWNED_COLOR : Color.WHITE, tooltip, add);
        if(itemManager != null) itemManager.getImage(item.getId()).addTo(row);
    }

    /** A row in the card's suggestions that adds a rule, then refreshes the suggestions and returns to the search. */
    private static JButton suggestion(RuleCard card, String text, Color color, String tooltip, Runnable add){
        var row = new JButton(text);
        SidebarControls.listRow(row);
        row.setFont(Controls.plain(FontManager.getRunescapeSmallFont()));
        row.setForeground(color);
        row.setBorder(new EmptyBorder(1, 4, 1, 6));
        row.setIconTextGap(6);
        hand(row);
        row.setToolTipText(tooltip);
        row.addActionListener(e -> {
            add.run();
            card.suggest();
            card.search.requestFocusInWindow();
        });
        card.suggestions.add(left(row));
        return row;
    }

    /** The spell's spellbook icon; none for a stale name. */
    private void showSpellIcon(Consumer<Icon> setIcon, String spell){
        int sprite = BestGearSetupPlugin.spellSprite(spell);
        if(sprites != null && sprite >= 0) showSprite(setIcon, sprite);
    }

    /** One rule: its icon, name and slot in a recessed tile, with a button that removes it. */
    private static JPanel ruleRow(JLabel icon, String name, String detail, String removeTip, Runnable onRemove){
        var row = new JPanel(new BorderLayout(6, 0));
        row.setBackground(Controls.WELL);
        row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Controls.OUTLINE),
            new EmptyBorder(1, 2, 1, 2)));
        row.add(icon, BorderLayout.WEST);

        JPanel text = clearPanel(new GridLayout(0, 1));
        text.add(small(name, Color.WHITE));
        if(detail != null) text.add(small(detail, ColorScheme.LIGHT_GRAY_COLOR));
        text.setToolTipText(detail == null ? name : name + " (" + detail + ")");
        row.add(text, BorderLayout.CENTER);

        var remove = new JButton("×");
        Controls.ghost(remove);
        remove.setForeground(REMOVE_COLOR);
        remove.setHorizontalAlignment(SwingConstants.CENTER);
        remove.setMargin(new Insets(0, 6, 0, 6));
        remove.getAccessibleContext().setAccessibleName(removeTip);
        hand(remove);
        remove.setToolTipText(removeTip);
        remove.addActionListener(e -> onRemove.run());
        row.add(remove, BorderLayout.EAST);

        return spaced(row);
    }

    private JLabel itemIcon(int itemId){
        JLabel label = iconLabel();
        if(itemManager != null) itemManager.getImage(itemId).addTo(label);
        return label;
    }

    /** The equipment screen's empty-slot icon, for locks that keep a slot empty or filled. */
    private JLabel slotIcon(Slot slot){
        JLabel label = iconLabel();
        if(sprites != null) showSprite(label::setIcon, EquipmentGrid.placeholderSprite(slot));
        return label;
    }

    /** Show the sprite now if it is loaded, or once it has loaded. */
    private void showSprite(Consumer<Icon> setIcon, int sprite){
        BufferedImage image = sprites.get(sprite, () -> showSprite(setIcon, sprite));
        if(image != null) setIcon.accept(new ImageIcon(image));
    }

    private static JLabel iconLabel(){
        var label = new JLabel();
        label.setHorizontalAlignment(SwingConstants.CENTER);
        label.setPreferredSize(ICON_SIZE);
        return label;
    }

    private static JLabel hint(String text){
        JLabel label = small(html(text, CARD_HTML_WIDTH), ColorScheme.LIGHT_GRAY_COLOR);
        label.setBorder(new EmptyBorder(0, 0, 6, 0));
        return label;
    }

    private static JPanel caption(String text){
        JLabel label = Controls.caption(text);
        label.setBorder(new EmptyBorder(4, 0, 2, 0));
        return transparent(label);
    }

    /** {@link #transparent}, with a gap below. */
    private static JPanel spaced(Component c){
        JPanel p = transparent(c);
        p.setBorder(new EmptyBorder(0, 0, 4, 0));
        return p;
    }

    /** Lay a component out full width without painting over the card behind it. */
    private static JPanel transparent(Component c){
        JPanel p = left(c);
        p.setOpaque(false);
        return p;
    }

    /** A card listing the current rules of one kind above a search for adding another. */
    private final class RuleCard {
        private final SidebarSection section;
        private final JPanel list = new JPanel();
        private final IconTextField search = new IconTextField();
        private final JPanel suggestions = new JPanel();
        /** The card's words from {@link #CARDS}. */
        private final JsonObject words;
        /** Adds a suggestion for each match of the search's text. */
        private Runnable suggester;

        private RuleCard(String key){
            words = CARDS.getAsJsonObject(key);
            section = accordion.create(key, word("title"));
            if(words.has("tip")) section.setToolTip(word("tip"));
            add(left(section));
            clearColumn(list);
            JPanel body = section.getContent();
            body.add(hint(word("hint")));
            body.add(transparent(list));
            body.add(caption(word("caption")));
        }

        private String word(String name){ return words.get(name).getAsString(); }

        /** The search below the card's rules, named after its "search" word; Escape clears it. */
        private void addSearch(Runnable suggester){
            this.suggester = suggester;
            String name = word("search");
            search.setName(name + "Search");
            Controls.search(search, 0, word("placeholder"), this::suggest);
            search.setToolTipText(word("tooltip"));
            search.addKeyListener(new KeyAdapter(){
                @Override public void keyPressed(KeyEvent e){
                    if(e.getKeyCode() == KeyEvent.VK_ESCAPE) search.setText("");
                }
            });
            JPanel body = section.getContent();
            body.add(transparent(search));
            suggestions.setName(name + "Suggestions");
            suggestions.setLayout(new BoxLayout(suggestions, BoxLayout.Y_AXIS));
            suggestions.setBackground(Controls.WELL);
            body.add(transparent(suggestions));
        }

        /** Show the suggestions for the search's text. */
        private void suggest(){
            suggestions.removeAll();
            suggester.run();
            SidebarControls.outlineList(suggestions);
            Controls.restyle(suggestions);
            suggestions.revalidate();
            suggestions.repaint();
        }

        /**
         * Count the listed rules in the header. An empty list says so; a list of several rules ends with a button
         * that clears them all.
         */
        private void finish(Collection<?> rules, Runnable clear){
            int count = rules.size();
            if(count == 0){
                JLabel none = small(word("empty"), Controls.DISABLED_TEXT);
                none.setBorder(new EmptyBorder(0, 0, 4, 0));
                list.add(transparent(none));
            } else if(clear != null && count > 1){
                var button = new JButton(word("clear"));
                Controls.ghost(button);
                button.setHorizontalAlignment(SwingConstants.RIGHT);
                button.addActionListener(e -> clear.run());
                list.add(transparent(button));
            }
            Controls.restyle(list);
            list.revalidate();
            list.repaint();
            section.setSummary(rules);
        }
    }
}
