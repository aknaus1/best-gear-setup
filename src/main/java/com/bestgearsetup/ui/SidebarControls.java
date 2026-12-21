package com.bestgearsetup.ui;

import java.awt.*;
import java.awt.geom.Area;
import java.util.Locale;
import javax.swing.*;
import static com.bestgearsetup.ui.Controls.*;
import static com.bestgearsetup.ui.Theme.color;
import static net.runelite.client.ui.FontManager.*;

/** Extra styles for the monster picker, the Wiki link and the sidebar guide. */
final class SidebarControls {
    /** Extra room above the banner's label for its band, which sits below its tails. */
    private static final int BANNER_PAD = 2;

    private SidebarControls(){}

    /** The Wiki link: an ordinary button, or the theme's ribbon. */
    static void wiki(AbstractButton button){
        themed(button, refresh -> {
            String painter = Theme.style("wiki");
            boolean ribbon = painter.equals("ribbon");
            button.setFont(plain(ribbon ? getRunescapeBoldFont() : getRunescapeSmallFont()));
            button.setMargin(ribbon ? new Insets(BANNER_PAD, 10, 0, 10) : new Insets(1, 6, 1, 6));
            if(ribbon){
                if(!(button.getUI() instanceof Ribbon)) button.setUI(new Ribbon());
                button.repaint();
            } else {
                applyPainter(button, false, painter, "wikiAccent");
            }
        });
    }

    /** A small status tag, e.g. the active Bosses filter: orange outline and text. */
    static void badge(AbstractButton button){
        themed(button, refresh -> {
            button.putClientProperty(STYLE, SQUARE + "; borderColor: " + hex("badgeRim")
                + "; hoverBorderColor: " + hex("badge") + "; hoverForeground: " + hex("badgeHover")
                + "; hoverBackground: #2C2C2C" + "; pressedBackground: " + hex("well"));
            button.setBackground(color("panel"));
            button.setForeground(color("badge"));
            if(refresh) recolour(button);
        });
        button.setFont(plain(getRunescapeSmallFont()));
        button.setMargin(new Insets(0, 4, 0, 4));
    }

    /** A clickable row in a suggestion list, matching the monster search rows; it keeps its own padding border. */
    static void listRow(AbstractButton button){
        themed(button, refresh -> {
            button.putClientProperty(STYLE, "hoverBackground: " + hex("rowHover") + "; pressedBackground: #2C2C2C");
            button.setBackground(color("well"));
            if(refresh) recolour(button);
        });
        button.setHorizontalAlignment(SwingConstants.LEFT);
    }

    static void scrollBar(JScrollPane scroll){
        themed(scroll, refresh -> {
            scroll.getVerticalScrollBar().putClientProperty(STYLE, "track: " + hex("scrollTrack")
                + "; thumb: " + hex("scrollThumb") + "; hoverTrackColor: " + hex("scrollTrack")
                + "; hoverThumbColor: " + hex("scrollHover") + "; pressedThumbColor: " + hex("scrollHover"));
            if(refresh) recolour(scroll);
        });
    }

    /** Join a suggestion list to the search box above it; an empty list draws nothing. */
    static void outlineList(JPanel list){
        list.setBorder(list.getComponentCount() == 0 ? null : BorderFactory.createMatteBorder(0, 1, 1, 1, OUTLINE));
    }

    /** Reuse the button's motion, padding and text layout, painting the Wiki banner instead of a bar. */
    private static final class Ribbon extends Forged {
        Ribbon(){ super(false, "ribbon"); }

        @Override protected void paintText(Graphics g, AbstractButton b, Rectangle r, String text){
            int shift = b.isEnabled() && press > .5f ? 1 : 0;
            // The banner's capitals with a dark edge, centred on the band
            text = text.toUpperCase(Locale.ROOT);
            var fm = g.getFontMetrics();
            int bx = (b.getWidth() - fm.stringWidth(text)) / 2 + shift;
            int by = BANNER_TOP + (b.getHeight() - BANNER_TOP - 1 - fm.getHeight()) / 2 + fm.getAscent() + shift;
            g.setColor(Color.BLACK);
            for(var d : TEXT_OUTLINE) g.drawString(text, bx + d[0], by + d[1]);
            g.setColor(!b.isEnabled() ? new Color(0x8A7C74) : mix(color("ribbonText"), Color.WHITE, ease(hover)));
            g.drawString(text, bx, by);
        }

        /** Where the banner's band starts: its tails sit higher, as on the game's Wiki banner. */
        private static final int BANNER_TOP = 3, TAIL = 6;
        private static final int[][] TEXT_OUTLINE = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {1, 1}};

        /**
         * The game's Wiki banner: a dark red band with a notched tail at each end, set two pixels higher and tucked
         * behind it, the whole shape outlined in a pale trim that turns gold on hover.
         */
        @Override void paintBody(Graphics2D g, AbstractButton b, int w, int h, boolean on, float hv, float pr){
            int tailBottom = h - 4, mid = (1 + tailBottom) / 2;
            var left = new Polygon(new int[]{0, TAIL + 2, TAIL + 2, 0, 3}, new int[]{1, 1, tailBottom, tailBottom, mid}, 5);
            var right = new Polygon(new int[]{w - 1, w - TAIL - 3, w - TAIL - 3, w - 1, w - 4},
                new int[]{1, 1, tailBottom, tailBottom, mid}, 5);
            var band = new Rectangle(TAIL, BANNER_TOP, w - 2 * TAIL - 1, h - BANNER_TOP - 1);
            Color top = color("ribbonTop"), bottom = color("ribbonBottom");
            if(!on){
                top = mix(top, new Color(0x3A3434), .7f);
                bottom = mix(bottom, new Color(0x262222), .7f);
            }
            float lift = 1 + .25f * hv - .2f * pr;
            // The tails, a shade darker, then the band over them
            g.setPaint(new GradientPaint(0, 1, scale(top, .7f * lift), 0, tailBottom, scale(bottom, .7f * lift)));
            g.fill(left);
            g.fill(right);
            g.setColor(alpha(0, .55f));
            g.drawLine(TAIL + 1, BANNER_TOP, TAIL + 1, tailBottom);
            g.drawLine(w - TAIL - 2, BANNER_TOP, w - TAIL - 2, tailBottom);
            g.setPaint(new GradientPaint(0, BANNER_TOP, scale(top, lift), 0, h, scale(bottom, lift)));
            g.fill(band);
            g.setColor(white(.1f * (1 - pr)));
            g.drawLine(band.x + 1, band.y + 1, band.x + band.width - 2, band.y + 1);
            Area shape = new Area(left);
            shape.add(new Area(right));
            shape.add(new Area(band));
            Color trim = color("ribbonTrim");
            g.setColor(!on ? new Color(0x5A5450) : mix(trim, color("ribbonHoverRim"), hv));
            g.draw(shape);
        }
    }

    /** A step's number in a disc of the theme's accent. */
    static final class Step implements Icon {
        private final String number;

        Step(int number){ this.number = String.valueOf(number); }

        @Override public void paintIcon(Component c, Graphics g, int x, int y){
            var g2 = smooth(g);
            g2.setColor(color("accent"));
            g2.fillOval(x, y, 15, 15);
            g2.setColor(color("primaryText"));
            g2.setFont(getRunescapeSmallFont());
            var metrics = g2.getFontMetrics();
            g2.drawString(number, x + (16 - metrics.stringWidth(number)) / 2, y
                + (15 - metrics.getHeight()) / 2 + metrics.getAscent());
            g2.dispose();
        }

        @Override public int getIconWidth(){ return 15; }

        @Override public int getIconHeight(){ return 15; }
    }
}
