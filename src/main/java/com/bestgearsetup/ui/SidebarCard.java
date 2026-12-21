package com.bestgearsetup.ui;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.*;
import net.runelite.client.ui.FontManager;

/** Related controls, drawn as a raised card with a collapsible header that shows a chevron. */
class SidebarCard extends JPanel {
    /** Space below each card, outside its outline. */
    static final int GAP = 4;

    private final String title;
    private final JButton toggle = new JButton(){
        @Override protected void paintComponent(Graphics g){
            super.paintComponent(g);
            if(unseen()) Controls.dot(g, this);
        }
    };
    private final JPanel content = new JPanel();
    int count;
    /** What the section covers, shown under the expand / collapse hint. */
    private String description;

    SidebarCard(String key, String title){
        this.title = title;
        setName(key + "Section");
        setLayout(new BorderLayout());
        // The card is painted inside the border, leaving the gap below it in the panel's colour.
        setOpaque(false);
        setBorder(new CardBorder());
        toggle.setName(key + "Toggle");
        Controls.cardHeader(toggle);
        toggle.addActionListener(e -> setExpanded(!content.isVisible()));
        add(toggle, BorderLayout.NORTH);
        content.setName(key + "Content");
        PanelParts.clearColumn(content);
        content.setBorder(new EmptyBorder(2, 6, 8, 6));
        add(content);
        content.setVisible(false);
        updateToggle();
    }

    @Override protected void paintComponent(Graphics g){
        super.paintComponent(g);
        Controls.paintFrame(g, getWidth(), getHeight() - GAP, Theme.color("card"), Theme.color("cardRim"));
    }

    JPanel getContent(){ return content; }

    void setCount(int count){
        this.count = count;
        updateToggle();
    }

    /** Whether this card shows on the screen for this target. */
    boolean inView(){ return getParent() != null && getParent().isVisible(); }

    /** A standalone card marks changed settings. An editor can clear the mark as its changes are seen. */
    boolean unseen(){ return count > 0 && inView(); }

    void setToolTip(String description){
        this.description = description;
        updateToggle();
    }

    void setExpanded(boolean expanded){
        content.setVisible(expanded);
        updateToggle();
        revalidate();
        repaint();
    }

    private void updateToggle(){
        boolean open = content.isVisible();
        toggle.setText(title + (count > 0 ? " (" + count + ")" : ""));
        toggle.setIcon(new Controls.Chevron(open ? Controls.Chevron.DOWN : Controls.Chevron.RIGHT,
            open ? "cardEdge" : "chevron"));
        toggle.setFont(Controls.plain(open ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeFont()));
        String hint = (open ? "Collapse " : "Expand ") + title;
        toggle.setToolTipText(description == null ? hint : description);
        toggle.getAccessibleContext().setAccessibleDescription(open ? "Expanded" : "Collapsed");
    }

    /** An orange strip down the left of the open card (the outline is part of the frame), and the gap below it. */
    private final class CardBorder extends AbstractBorder {
        @Override public void paintBorder(Component c, Graphics g, int x, int y, int width, int height){
            if(content.isVisible()){
                // Inside the chamfer's cut corners when there are any
                int inset = Theme.style("frame").equals("chamfer") ? Controls.corner() : 0;
                g.setColor(Theme.color("cardEdge"));
                g.fillRect(x + inset / 3, y + inset, 2, height - GAP - 2 * inset);
            }
        }

        @Override public Insets getBorderInsets(Component c){ return new Insets(1, 2, 1 + GAP, 1); }
    }
}
