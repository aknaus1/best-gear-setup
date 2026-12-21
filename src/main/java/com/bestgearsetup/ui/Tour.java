package com.bestgearsetup.ui;

import com.bestgearsetup.data.Names;
import com.google.gson.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.geom.*;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.*;
import net.runelite.client.util.LinkBrowser;
import static java.awt.BorderLayout.*;

/**
 * The Getting started tour, on the glass pane over the sidebar's views. It dims the panel around the step's controls,
 * flashes them and points its callout at them, opening the view and section they're in. Clicks pass through to the
 * panel everywhere but the callout, so the player can do what the step asks.
 */
public final class Tour extends JPanel {
    /**
     * The steps: title, HTML text, the names of the controls to flash (or bankButton for the bank's button), the
     * action that moves the tour on by itself: target, bank, or opening a view (fight, gear, settings, results), and
     * for a step recommending another plugin, its name ("unless": passed over while it's on) and page ("link").
     */
    private static final JsonArray STEPS = Names.load("/com/bestgearsetup/guide.json").getAsJsonArray("steps");
    /** Room between a control and the callout, where its pointer goes. */
    private static final int GAP = 9;
    private static final Color DIM = new Color(0, 0, 0, 120);

    private final Container views;
    private final Consumer<String> open;
    private final Runnable seen;
    private final BooleanSupplier searching;
    private final Predicate<String> pluginOn;
    private final JPanel callout = new JPanel(new BorderLayout(0, 4)){
        @Override protected void paintComponent(Graphics g){
            Controls.paintFrame(g, getWidth(), getHeight(), Theme.color("boxFill"), Theme.color("accent"));
        }
    };
    private final JLabel title = new JLabel(), text = PanelParts.small("", Color.WHITE);
    private final JLabel count = PanelParts.small("", ColorScheme.LIGHT_GRAY_COLOR);
    final JButton back = new JButton("Back"), next = new JButton();
    /** Opens the recommended plugin's Plugin Hub page, on steps that have one. */
    final JButton link = new JButton();
    private final Timer timer = new Timer(40, e -> tick());
    private int page;
    /** The step's control names while the tour shows; read on the client thread for the bank button. */
    private volatile String target;
    /** The flashed controls' bounds on this pane, or null while none are in view. */
    private Rectangle spot;
    /** The step's controls, found again once one is gone: results are rebuilt by every search. */
    private Component[] parts = {};
    /** While the tour opens a view itself, which mustn't count as the player doing a step. */
    private boolean moving;

    /**
     * Over {@code views}, whose cards {@code open} shows by key; {@code seen} runs when the tour is closed, result
     * steps wait while {@code searching}, and a plugin's step is passed over while {@code pluginOn}.
     */
    Tour(Container views, Consumer<String> open, Runnable seen, BooleanSupplier searching, Predicate<String> pluginOn){
        super(null);
        this.views = views;
        this.open = open;
        this.seen = seen;
        this.searching = searching;
        this.pluginOn = pluginOn;
        setOpaque(false);
        setVisible(false);
        callout.setOpaque(false);
        callout.setBorder(new EmptyBorder(5, 8, 6, 8));
        // Clicks on the callout stop here instead of reaching the control under it.
        callout.addMouseListener(new MouseAdapter(){});
        title.setFont(FontManager.getRunescapeBoldFont());
        title.setForeground(Color.WHITE);
        JButton close = new JButton(new Controls.Chevron(Controls.Chevron.CLOSE, null));
        close.setName("guideClose");
        Controls.ghost(close);
        close.setMargin(new Insets(4, 5, 4, 5));
        PanelParts.hand(close);
        close.setToolTipText("End the tour");
        close.getAccessibleContext().setAccessibleName("End the tour");
        close.addActionListener(e -> setShown(false));
        JPanel head = PanelParts.clearPanel(new BorderLayout());
        head.add(title, CENTER);
        head.add(close, EAST);
        callout.add(head, NORTH);
        link.setName("guideLink");
        Controls.ghost(link);
        link.setHorizontalAlignment(SwingConstants.LEFT);
        link.addActionListener(e -> LinkBrowser.browse(field(page, "link")));
        JPanel body = PanelParts.clearPanel(new BorderLayout(0, 2));
        body.add(text, CENTER);
        body.add(link, SOUTH);
        callout.add(body, CENTER);
        back.addActionListener(e -> move(-1));
        next.addActionListener(e -> move(1));
        Controls.secondary(back);
        Controls.primary(next);
        JPanel nav = PanelParts.clearPanel(new BorderLayout(4, 0));
        nav.add(back, WEST);
        count.setHorizontalAlignment(SwingConstants.CENTER);
        nav.add(count, CENTER);
        nav.add(next, EAST);
        for(JButton button : new JButton[]{back, next, close, link}){ button.setFocusable(false); }
        callout.add(nav, SOUTH);
        add(callout);
        go(0, 1);
    }

    /** Start the tour at its first step, or end it; ending it marks it seen. */
    void setShown(boolean on){
        if(!on && isVisible()){ seen.run(); }
        setVisible(on);
        if(on) timer.start();
        else timer.stop();
        go(0, 1);
    }

    /** Back or Next: the step {@code by} away, or the end of the tour past either end. */
    private void move(int by){
        if(page + by >= 0 && page + by < STEPS.size()) go(page + by, by);
        else setShown(false);
    }

    /** The player did the current step's action: move on. */
    void done(String action){
        if(isVisible() && !moving && action.equals(field(page, "done")) && page + 1 < STEPS.size()){ go(page + 1, 1); }
    }

    /** The flashed controls' names, or null while the tour is closed or the step points at nothing. */
    String target(){ return target; }

    /** Shows the step's words with the panel's buttons named as the theme labels them. */
    void relabel(){
        title.setText(field(page, "title"));
        text.setText(PanelParts.html(Sidebar.labelled(field(page, "text")), Sidebar.HTML_WIDTH - 14));
        String linkText = field(page, "linkText");
        link.setText(linkText);
        link.setVisible(linkText != null);
        place();
    }

    /**
     * Show step {@code to}, passing over steps whose controls this target doesn't have, or that recommend a plugin
     * that's already on, in the direction of travel.
     */
    private void go(int to, int step){
        while(to > 0 && to < STEPS.size() - 1
            && (!available(field(to, "target")) || field(to, "unless") != null && pluginOn.test(field(to, "unless"))))
            to += step;
        page = to;
        count.setText((page + 1) + " / " + STEPS.size());
        // The first step offers a way out to anyone who doesn't want a tour; later ones step back.
        back.setText(page > 0 ? "Back" : "Skip tour");
        next.setText(page + 1 < STEPS.size() ? "Next" : "Done");
        target = isVisible() ? field(page, "target") : null;
        Component first = target == null ? null : Sidebar.named(views, target.split(" ")[0]);
        if(first instanceof JComponent){
            // The control may be in another view or a closed section: open them so the step can always be done.
            Component card = first;
            while(card.getParent() != views){ card = card.getParent(); }
            if(!card.isVisible()){ openView(card.getName().replace("Editor", "").replace("Scroll", "")); }
            if(first instanceof SidebarSection){ ((SidebarSection) first).setExpanded(true); }
            var shown = (JComponent) first;
            SwingUtilities.invokeLater(() -> shown.scrollRectToVisible(new Rectangle(shown.getSize())));
        } else if(isVisible()){
            // Nothing in the panel to point at: back to the results, which the in-game steps are about.
            openView("results");
        }
        parts = new Component[]{null};
        spot = spot();
        relabel();
        repaint();
    }

    private void openView(String key){
        moving = true;
        open.accept(key);
        moving = false;
    }

    /** Whether this target has the step's controls (a version list, results, the style tabs) or a search will bring them. */
    private boolean available(String names){
        if(names == null || names.equals("bankButton")) return true;
        Component c = Sidebar.named(views, names.split(" ")[0]);
        for(Component up = c; up != null && up.getParent() != views; up = up.getParent())
            if(!up.isVisible()) return false;
        return c != null && c.getPreferredSize().height > 0 || searching.getAsBoolean();
    }

    private static String field(int page, String name){
        var value = STEPS.get(page).getAsJsonObject().get(name);
        return value == null ? null : value.getAsString();
    }

    /** Where the step's controls show on this pane, all in one box. */
    private Rectangle spot(){
        if(Arrays.stream(parts).anyMatch(c -> c == null || !c.isShowing()))
            parts = target == null ? new Component[0]
                : Arrays.stream(target.split(" ")).map(name -> Sidebar.named(views, name)).toArray(Component[]::new);
        Rectangle all = null;
        for(Component c : parts){
            if(c instanceof JComponent && c.isShowing()){
                Rectangle r = SwingUtilities.convertRectangle(c, ((JComponent) c).getVisibleRect(), this);
                if(!r.isEmpty()){ all = all == null ? r : all.union(r); }
            }
        }
        return all;
    }

    /** Follow the controls as they move (scrolling, a new result) and keep them flashing. */
    private void tick(){
        if(!isShowing()) return;
        Rectangle now = spot();
        if(!Objects.equals(now, spot)){
            spot = now;
            place();
            repaint();
        } else if(spot != null){
            repaint(spot.x - 16, spot.y - 16, spot.width + 32, spot.height + 32);
        }
    }

    /** The callout goes below the controls, or above when there's no room; with nothing to point at, in the middle. */
    private void place(){
        Dimension size = callout.getPreferredSize();
        int y = (getHeight() - size.height) / 2;
        if(spot != null){
            int below = spot.y + spot.height + GAP, above = spot.y - GAP - size.height;
            y = below + size.height <= getHeight() ? below : above >= 0 ? above : getHeight() - size.height - 4;
        }
        callout.setBounds(4, Math.max(0, y), getWidth() - 8, size.height);
        callout.validate();
    }

    @Override public void doLayout(){ place(); }

    @Override public void addNotify(){
        super.addNotify();
        if(isVisible()){ timer.start(); }
    }

    @Override public void removeNotify(){
        timer.stop();
        super.removeNotify();
    }

    @Override protected void paintComponent(Graphics graphics){
        var g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Area dim = new Area(new Rectangle(getSize()));
        if(spot != null)
            dim.subtract(new Area(new RoundRectangle2D.Float(spot.x, spot.y, spot.width, spot.height, 8, 8)));
        g.setColor(DIM);
        g.fill(dim);
        Rectangle box = callout.getBounds();
        if(spot != null && (box.y >= spot.y + spot.height || box.y + box.height <= spot.y)){
            // A pointer from the callout's edge to the controls.
            boolean below = box.y >= spot.y + spot.height;
            int x = Math.max(box.x + 12, Math.min(box.x + box.width - 12, spot.x + spot.width / 2));
            int edge = below ? box.y + 1 : box.y + box.height - 1;
            int tip = below ? edge - GAP + 1 : edge + GAP - 1;
            g.setColor(Theme.color("accent"));
            g.fillPolygon(new int[]{x - 7, x + 7, x}, new int[]{edge, edge, tip}, 3);
        }
        if(spot != null){ flash(g, spot); }
        g.dispose();
    }

    /** Flashes a control: a bright edge in the theme's accent, a glow that beats and a ring that ripples outward. */
    public static void flash(Graphics2D graphics, Rectangle r){
        var g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color accent = Theme.color("accent");
        long now = System.currentTimeMillis();
        int beat = (int) (50 + 50 * Math.sin(now / 160.0)), ripple = (int) (now % 1200 / 100);
        g.setColor(fade(accent, beat / 3));
        g.fillRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        g.setStroke(new BasicStroke(2));
        g.setColor(fade(accent, 200 - ripple * 18));
        g.drawRoundRect(r.x - ripple, r.y - ripple, r.width + 2 * ripple, r.height + 2 * ripple, 8 + ripple, 8 + ripple);
        g.setStroke(new BasicStroke(5));
        g.setColor(fade(accent, 50 + beat));
        g.drawRoundRect(r.x, r.y, r.width, r.height, 8, 8);
        g.setStroke(new BasicStroke(2));
        g.setColor(accent);
        g.drawRoundRect(r.x + 1, r.y + 1, r.width - 2, r.height - 2, 8, 8);
        g.dispose();
    }

    private static Color fade(Color c, int alpha){ return new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha); }
}
