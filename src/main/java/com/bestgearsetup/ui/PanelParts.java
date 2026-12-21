package com.bestgearsetup.ui;

import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.*;
import net.runelite.client.ui.*;

/** Low-level Swing helpers for both sidebars. */
final class PanelParts {
    private PanelParts(){}

    static JPanel left(Component c){
        JPanel p = darkPanel(new BorderLayout());
        p.add(c);
        p.setMinimumSize(new Dimension(0, 0));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    /** Stacks the panel's children top to bottom, in the sidebar's colour. */
    static void column(JPanel panel){
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(ColorScheme.DARK_GRAY_COLOR);
    }

    /** Stacks the panel's children top to bottom, painting nothing so what holds it shows through. */
    static void clearColumn(JPanel panel){
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setOpaque(false);
    }

    /** A panel in the sidebar's colour. */
    static JPanel darkPanel(LayoutManager layout){
        var p = new JPanel(layout);
        p.setBackground(ColorScheme.DARK_GRAY_COLOR);
        return p;
    }

    /** A panel that paints nothing, so what holds it shows through. */
    static JPanel clearPanel(LayoutManager layout){
        var p = new JPanel(layout);
        p.setOpaque(false);
        return p;
    }

    /** A small label in this colour. */
    static JLabel small(String text, Color color){
        var label = new JLabel(text);
        setSmall(label, color);
        return label;
    }

    /** The hand cursor, over something that can be clicked. */
    static void hand(Component c){ c.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)); }

    /** Shows the hand cursor over {@code c} and runs {@code action} when it is clicked. */
    static void onClick(Component c, Runnable action){
        hand(c);
        c.addMouseListener(new MouseAdapter(){
            @Override public void mouseClicked(MouseEvent e){ action.run(); }
        });
    }

    /** Gives {@code c} the background {@code over} supplies while the mouse is over it, and {@code out}'s once it leaves. */
    static void hover(Component c, Supplier<Color> over, Supplier<Color> out){
        c.addMouseListener(new MouseAdapter(){
            @Override public void mouseEntered(MouseEvent e){ c.setBackground(over.get()); }

            @Override public void mouseExited(MouseEvent e){ c.setBackground(out.get()); }
        });
    }

    /** Makes {@code p} a full-width gap {@code height} tall in a column. */
    static JPanel strut(JPanel p, int height){
        p.setPreferredSize(new Dimension(1, height));
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        p.setAlignmentX(Component.LEFT_ALIGNMENT);
        return p;
    }

    static String html(String body, int width){
        return "<html><body style='width:" + width + "px'>" + body + "</body></html>";
    }

    static String escape(String s){ return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

    /** Hover text stays under 10 words in total. */
    static final int TIP_WORDS = 9;

    /**
     * A tooltip of HTML lines, most important first: the first always shows and later lines are left out once the
     * total would pass {@link #TIP_WORDS}. Null or empty lines are skipped; null when nothing is left.
     */
    static String tip(String... lines){
        List<String> kept = new ArrayList<>();
        int words = 0;
        for(String line : lines){
            if(line == null || line.isEmpty()) continue;
            int count = words(line);
            if(!kept.isEmpty() && words + count > TIP_WORDS) continue;
            kept.add(line);
            words += count;
        }
        if(kept.isEmpty()) return null;
        return kept.size() == 1 && !kept.get(0).contains("<") ? kept.get(0) : "<html>" + String.join("<br>", kept) + "</html>";
    }

    /** Words in hover text: tags are spaces; a word has a letter or digit. */
    static int words(String text){
        int count = 0;
        for(String word : text.replaceAll("<[^>]*>|&[a-z]+;", " ").trim().split("\\s+"))
            if(word.chars().anyMatch(Character::isLetterOrDigit)) count++;
        return count;
    }

    static void setSmall(JLabel label, Color color){
        label.setFont(FontManager.getRunescapeSmallFont());
        label.setForeground(color);
        label.setBorder(BorderFactory.createEmptyBorder());
    }
}
