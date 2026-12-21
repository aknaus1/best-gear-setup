package com.bestgearsetup.ui;

import java.awt.GridLayout;
import java.util.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

/** An editor card that tracks which changes have been seen with the other cards in its group. */
final class SidebarSection extends SidebarCard {
    private final Accordion accordion;
    private final String key;
    /** What the card's changes are; while it differs from what was last seen, the card shows a dot. */
    private String state = "";

    private SidebarSection(Accordion accordion, String key, String title){
        super(key, title);
        this.accordion = accordion;
        this.key = key;
    }

    /** Show how many rules this card lists; the card is marked until these rules, not just their count, are seen. */
    void setSummary(Collection<?> rules){
        List<String> sorted = new ArrayList<>();
        rules.forEach(rule -> sorted.add(String.valueOf(rule)));
        Collections.sort(sorted);
        setSummary(rules.size(), Integer.toString(sorted.hashCode(), 36));
    }

    /** Show the count, and mark the card until {@code state} has been seen. */
    void setSummary(int count, String state){
        this.state = state;
        setCount(count);
        view();
        accordion.onChange.run();
    }

    @Override boolean unseen(){ return super.unseen() && !state.equals(accordion.seen.get(key)); }

    /** Note the changes as seen while the card is open in the editor in view. */
    private void view(){
        // Search opens matching cards automatically and can hide the rows that changed.
        if(accordion.open && !accordion.filtering && getContent().isVisible() && unseen()){
            accordion.seen.put(key, state);
            repaint();
            accordion.onSeen.run();
        }
    }

    @Override void setExpanded(boolean expanded){
        if(expanded && !accordion.independent && !accordion.filtering)
            accordion.sections.stream().filter(section -> section != this)
                .forEach(section -> section.setExpanded(false));
        super.setExpanded(expanded);
        view();
    }

    /** A group of sections: only one open at a time, or each opened and collapsed on its own. */
    static class Accordion {
        private final List<SidebarSection> sections = new ArrayList<>();
        private final boolean independent;
        /** Runs when a card's count changes, so the button that opens this editor can mark it. */
        Runnable onChange = () -> {};
        /** The state each card's changes were in when last seen, by card; shared by every editor. */
        Map<String, String> seen = new HashMap<>();
        /** Runs when a card's changes are seen, to save that and clear the editor's mark. */
        Runnable onSeen = () -> {};
        /** Whether this group's editor is the view shown. */
        private boolean open, filtering;

        void setFiltering(boolean filtering){ this.filtering = filtering; }

        Accordion(boolean independent){ this.independent = independent; }

        /** Expand all and Collapse all buttons for an independent group. */
        JPanel expandCollapseAll(String key){
            JPanel row = new JPanel(new GridLayout(1, 2, 4, 0));
            row.setName(key + "ExpandCollapseAll");
            row.setOpaque(false);
            row.setBorder(new EmptyBorder(0, 0, GAP, 0));
            for(boolean expand : new boolean[]{true, false}){
                var button = new JButton(expand ? "Expand all" : "Collapse all");
                button.setName(key + (expand ? "ExpandAll" : "CollapseAll"));
                Controls.secondary(button);
                button.setFocusable(false);
                button.addActionListener(e -> sections.forEach(section -> section.setExpanded(expand)));
                row.add(button);
            }
            return row;
        }

        /** Set each card's count of the options it holds that are not at their default. */
        void summarise(SettingRows rows){
            sections.forEach(section -> section.setSummary(rows.changed(section), rows.state(section)));
        }

        /** The counts of the cards in view; a card hidden for this target doesn't count. */
        int changed(){ return sections.stream().filter(SidebarSection::inView).mapToInt(section -> section.count).sum(); }

        /** Whether any card in view holds changes not yet seen. */
        boolean unseen(){ return sections.stream().anyMatch(SidebarSection::unseen); }

        /** Show or leave this group's editor; the cards open in it count as seen. */
        void setOpen(boolean open){
            this.open = open;
            sections.forEach(SidebarSection::view);
        }

        SidebarSection create(String key, String title){
            var section = new SidebarSection(this, key, title);
            sections.add(section);
            return section;
        }
    }
}
