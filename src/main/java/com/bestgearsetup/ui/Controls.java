package com.bestgearsetup.ui;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.function.IntBinaryOperator;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.border.*;
import javax.swing.event.*;
import javax.swing.plaf.basic.BasicButtonUI;
import lombok.RequiredArgsConstructor;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.*;
import net.runelite.client.util.ImageUtil;

/**
 * Shared look for the sidebar's inputs and buttons. RuneLite's look and feel is FlatLaf, so most styling is
 * passed as FlatLaf client properties, which other look and feels ignore. Buttons, cards and boxes follow the
 * {@link Theme}: its flat and edge painters are FlatLaf styles; the others are painted by {@link Forged}.
 */
final class Controls
{
	/** Inputs sit in a recessed well with a visible outline; buttons are raised above the panel. */
	static final Color WELL = ColorScheme.DARKER_GRAY_COLOR;
	static final Color OUTLINE = new Color(0x3E3E3E);
	static final Color DISABLED_TEXT = new Color(0x7A7A7A);

	/** The main button is at least this tall whatever its margin. */
	static final int PRIMARY_HEIGHT = 30;

	private static final String STYLE = "FlatLaf.style";
	/** FlatLaf style settings for square corners and no focus ring. */
	private static final String SQUARE = "focusWidth: 0; arc: 0";
	private static final String MINIMUM_HEIGHT = "JComponent.minimumHeight";
	/** Extra room above the banner's label for its band, which sits below its tails. */
	private static final int BANNER_PAD = 2;
	/** Which of primary, secondary, wiki or header a button is, so a theme change can repaint it. */
	private static final String KIND = "bestgearsetup.kind";
	private static final String ROLE = "bestgearsetup.role";
	/** The theme key naming a button's words; see {@link #label}. */
	private static final String LABEL = "bestgearsetup.label";
	/** The Swing colours the panel is built with, in the order of the theme colours that replace them. */
	private static final List<Color> BUILT = Arrays.asList(ColorScheme.DARK_GRAY_COLOR,
		ColorScheme.DARKER_GRAY_COLOR, Color.WHITE, ColorScheme.LIGHT_GRAY_COLOR);
	private static final String[] ROLES = {"panel", "well", "text", "muted"};
	private static final List<String> INPUTS = Arrays.asList("field", "search", "check");
	private static final List<String> MINOR = Arrays.asList("badge", "ghost", "row", "scroll",
		"progress");
	/** The font a button was built with, kept so a theme's "default" font can put it back. */
	private static final String BUILT_FONT = "bestgearsetup.font";
	private static final String PLACEHOLDER = "JTextField.placeholderText";
	private static final String PADDING = "JTextField.padding";
	/** Set on a field while the pointer is over it. */
	private static final String HOVERED = "bestgearsetup.hovered";
	private static final String HOVER_OUTLINE = "#5C5C5C";

	private Controls()
	{
	}

	/**
	 * RuneLite's fonts are UI resources, which a look and feel replaces whenever it reinstalls a
	 * component's UI; FlatLaf does that when a style is first set. A derived copy is kept.
	 */
	static Font plain(Font font)
	{
		return font.deriveFont(font.getStyle());
	}

	/** The one main action in view. */
	static void primary(AbstractButton button)
	{
		button.setFont(plain(FontManager.getRunescapeFont()));
		skin(button, "primary");
	}

	/** Ordinary buttons. */
	static void secondary(AbstractButton button)
	{
		button.setFont(plain(FontManager.getRunescapeSmallFont()));
		button.setMargin(new Insets(3, 6, 3, 6));
		skin(button, "secondary");
	}

	/** Sets the font a styled (not minor) button is built with, which themes with the default button font keep. */
	static void builtFont(AbstractButton button, Font font)
	{
		button.putClientProperty(BUILT_FONT, font);
		skin(button);
	}

	/** The Wiki link: a small ordinary button, or the theme's ribbon. */
	static void wiki(AbstractButton button)
	{
		skin(button, "wiki");
	}

	/** Puts the theme's words for {@code key} on a button, as {@link #restyle} does again at each theme change. */
	static void label(AbstractButton button, String key)
	{
		button.putClientProperty(LABEL, key);
		button.setText(Theme.text(key));
	}

	/**
	 * Re-applies the current theme to every themed button under {@code root}. Every container is invalidated too:
	 * Swing passes invalidation up only through valid parents, so a panel not laid out since it was built (such as a
	 * sidebar never opened) would otherwise keep its layouts' cached sizes from the old theme.
	 */
	static void restyle(Container root)
	{
		root.invalidate();
		if (root instanceof JComponent && ((JComponent) root).getClientProperty(KIND) == null)
		{
			recolour((JComponent) root);
		}
		for (Component child : root.getComponents())
		{
			Object kind = child instanceof JComponent ? ((JComponent) child).getClientProperty(KIND) : null;
			Object label = child instanceof AbstractButton ? ((JComponent) child).getClientProperty(LABEL) : null;
			if (label != null)
			{
				((AbstractButton) child).setText(Theme.text((String) label));
			}
			if (kind == null && child instanceof JComponent)
			{
				recolour((JComponent) child);
			}
			else if (INPUTS.contains(kind))
			{
				skinInput((JComponent) child);
				recolour((JComponent) child);
			}
			else if (MINOR.contains(kind))
			{
				skinMinor((JComponent) child);
				recolour((JComponent) child);
			}
			else if (kind != null)
			{
				skin((AbstractButton) child);
			}
			if (child instanceof Container)
			{
				restyle((Container) child);
			}
		}
	}

	/**
	 * Gives a component the theme's panel, well, text or muted colour in place of the Swing colour it was built
	 * with; the first restyle records which it was, so later themes recolour it again.
	 */
	private static void recolour(JComponent c)
	{
		int[] role = (int[]) c.getClientProperty(ROLE);
		// A colour swatch's text is black or white to contrast with its own colour
		if (role == null && c instanceof ColorJButton)
		{
			ownColours(c);
			return;
		}
		if (role == null)
		{
			role = new int[]{BUILT.indexOf(c.getBackground()), BUILT.indexOf(c.getForeground())};
			c.putClientProperty(ROLE, role);
		}
		if (role[0] == 0 || role[0] == 1)
		{
			c.setBackground(Theme.color(ROLES[role[0]]));
		}
		if (role[1] == 2 || role[1] == 3)
		{
			c.setForeground(Theme.color(ROLES[role[1]]));
		}
	}

	/** Leaves a component's colours to the code that sets them, which follows the theme itself. */
	static void ownColours(JComponent c)
	{
		c.putClientProperty(ROLE, new int[]{-1, -1});
	}

	/** Marks a button as one of the styled kinds and styles it. */
	private static void skin(AbstractButton button, String kind)
	{
		button.putClientProperty(KIND, kind);
		skin(button);
	}

	private static void skin(AbstractButton button)
	{
		String kind = (String) button.getClientProperty(KIND);
		if (kind.equals("header"))
		{
			button.putClientProperty(STYLE, "buttonType: borderless; " + SQUARE
				+ "; hoverBackground: " + hex("headerHover")
				+ "; pressedBackground: " + hex("headerPressed"));
			button.setForeground(Theme.color("headerText"));
			return;
		}
		String painter = Theme.style(kind);
		boolean primary = kind.equals("primary");
		boolean wiki = kind.equals("wiki");
		if (wiki)
		{
			boolean ribbon = painter.equals("ribbon");
			button.setFont(plain(ribbon ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeSmallFont()));
			button.setMargin(ribbon ? new Insets(BANNER_PAD, 10, 0, 10) : new Insets(1, 6, 1, 6));
		}
		else
		{
			if (button.getClientProperty(BUILT_FONT) == null)
			{
				button.putClientProperty(BUILT_FONT, button.getFont());
			}
			String font = Theme.style(primary ? "primaryFont" : "buttonFont");
			button.setFont(font.equals("default") ? (Font) button.getClientProperty(BUILT_FONT)
				: plain(font.equals("bold") ? FontManager.getRunescapeBoldFont()
				: font.equals("small") ? FontManager.getRunescapeSmallFont() : FontManager.getRunescapeFont()));
		}
		if (!painter.equals("flat") && !painter.equals("edge"))
		{
			if (!(button.getUI() instanceof Forged) || !((Forged) button.getUI()).paints(primary, painter))
			{
				button.setUI(new Forged(primary, painter));
			}
			button.repaint();
			return;
		}
		boolean edge = painter.equals("edge");
		// Back from a painter of ours: FlatLaf puts its own UI and border back only when none is set.
		if (button.getUI() instanceof Forged || !edge && (button.getBorder() instanceof Edge || button.getBorder() instanceof Lip))
		{
			button.setBorder(null);
			button.updateUI();
		}
		if (primary)
		{
			button.putClientProperty(MINIMUM_HEIGHT, PRIMARY_HEIGHT);
		}
		// The main button's colours are the primary* keys, the others' the button* keys. The edge painter's border is
		// the plugin's own, which takes no FlatLaf border settings.
		String keys = primary ? "primary" : "button";
		button.putClientProperty(STYLE, (edge ? "" : primary ? "borderWidth: 0; " + SQUARE + "; "
			: SQUARE
			+ "; borderColor: " + hex("buttonBorder")
			+ "; hoverBorderColor: " + hex("buttonHoverBorder")
			+ "; disabledBorderColor: " + hex(OUTLINE) + "; ")
			+ "hoverBackground: " + hex(keys + "Hover")
			+ "; pressedBackground: " + hex(keys + "Pressed")
			+ "; disabledBackground: " + (primary ? "#2C2C2C" : hex(ColorScheme.DARK_GRAY_COLOR))
			+ "; disabledText: " + hex(DISABLED_TEXT));
		button.setBackground(Theme.color(keys + "Fill"));
		button.setForeground(Theme.color(keys + "Text"));
		if (edge)
		{
			button.setBorder(primary ? new Lip() : new Edge(Theme.color(wiki ? "wikiAccent" : "accent")));
		}
	}

	/** A small status tag, e.g. the active Bosses filter: orange outline and text. */
	static void badge(AbstractButton button)
	{
		themed(button, "badge");
		button.setFont(plain(FontManager.getRunescapeSmallFont()));
		button.setMargin(new Insets(0, 4, 0, 4));
	}

	/** A text-only button such as Back or a disclosure toggle: no chrome until hovered. */
	static void ghost(AbstractButton button)
	{
		themed(button, "ghost");
		button.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		button.setFont(plain(FontManager.getRunescapeSmallFont()));
		button.setHorizontalAlignment(SwingConstants.LEFT);
		button.setMargin(new Insets(3, 4, 3, 4));
	}

	/** The header of a collapsible card: the whole bar is the click target and lightens on hover. */
	static void cardHeader(AbstractButton button)
	{
		skin(button, "header");
		button.setHorizontalAlignment(SwingConstants.LEFT);
		button.setMargin(new Insets(5, 6, 5, 6));
		button.setIconTextGap(7);
		button.setFocusable(false);
	}

	/** A dot in the theme's accent midway down the right edge, clear of the corner studs some frames draw. */
	static void dot(Graphics g, JComponent c)
	{
		Graphics2D dot = (Graphics2D) g.create();
		dot.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		dot.setColor(Theme.color("accent"));
		dot.fillOval(c.getWidth() - 8, c.getHeight() / 2 - 2, 5, 5);
		dot.dispose();
	}

	/** A clickable row in a suggestion list, matching the monster search rows; it keeps its own padding border. */
	static void listRow(AbstractButton button)
	{
		themed(button, "row");
		button.setHorizontalAlignment(SwingConstants.LEFT);
	}

	/**
	 * Text fields, combo boxes and spinners: a rounded dark well whose outline lights under the pointer and turns
	 * orange on focus.
	 */
	static void field(JComponent field)
	{
		boolean fresh = field.getClientProperty(KIND) == null;
		field.putClientProperty(KIND, "field");
		skinInput(field);
		if (fresh)
		{
			lit(field, field);
		}
		if (field instanceof JTextField)
		{
			field.putClientProperty(PADDING, new Insets(2, 6, 2, 6));
		}
	}

	/** Lights a field's outline while the pointer is over it or one of its parts. */
	private static void lit(JComponent field, Component part)
	{
		part.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				field.putClientProperty(HOVERED, true);
				skinInput(field);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				field.putClientProperty(HOVERED, null);
				skinInput(field);
			}
		});
		if (part instanceof Container)
		{
			for (Component child : ((Container) part).getComponents())
			{
				lit(field, child);
			}
		}
	}

	/** Outline the check box's square like the other fields. Call before setting its font. */
	static void checkBox(AbstractButton box)
	{
		box.putClientProperty(KIND, "check");
		skinInput(box);
	}

	/** Marks a scroll pane or progress bar for the theme's scrollbar or progress colours. */
	static void themed(JComponent c, String kind)
	{
		c.putClientProperty(KIND, kind);
		skinMinor(c);
	}

	/** Text-only buttons, list rows, the badge, scrollbars and progress bars in the theme's colours. */
	private static void skinMinor(JComponent c)
	{
		switch ((String) c.getClientProperty(KIND))
		{
			case "badge":
				c.putClientProperty(STYLE, SQUARE
					+ "; borderColor: " + hex("badgeRim")
					+ "; hoverBorderColor: " + hex("badge")
					+ "; hoverForeground: " + hex("badgeHover")
					+ "; hoverBackground: #2C2C2C"
					+ "; pressedBackground: " + hex("well"));
				c.setBackground(Theme.color("panel"));
				c.setForeground(Theme.color("badge"));
				break;
			case "ghost":
				c.putClientProperty(STYLE, "buttonType: borderless; " + SQUARE
					+ "; hoverForeground: " + hex("text")
					+ "; hoverBackground: " + hex("ghostHover")
					+ "; pressedBackground: #2C2C2C");
				break;
			case "row":
				c.putClientProperty(STYLE, "hoverBackground: " + hex("rowHover")
					+ "; pressedBackground: #2C2C2C");
				c.setBackground(Theme.color("well"));
				break;
			case "scroll":
				((JScrollPane) c).getVerticalScrollBar().putClientProperty(STYLE, "track: " + hex("scrollTrack")
					+ "; thumb: " + hex("scrollThumb")
					+ "; hoverTrackColor: " + hex("scrollTrack")
					+ "; hoverThumbColor: " + hex("scrollHover")
					+ "; pressedThumbColor: " + hex("scrollHover"));
				break;
			default:
				c.setForeground(Theme.color("progress"));
				c.setBackground(Theme.color("well"));
		}
	}

	/** Fields, check boxes and the search box in the theme's well and outline colours. */
	private static void skinInput(JComponent c)
	{
		String kind = (String) c.getClientProperty(KIND);
		String well = hex("well");
		String outline = hex("wellOutline");
		if (kind.equals("check"))
		{
			String accent = hex("accent");
			c.putClientProperty(STYLE, "icon.arc: 6; icon.borderColor: " + outline
				+ "; icon.selectedBorderColor: " + accent
				+ "; icon.hoverBorderColor: " + HOVER_OUTLINE
				+ "; icon.hoverSelectedBorderColor: " + accent
				+ "; icon.focusedBorderColor: " + hex("focus")
				+ "; icon.checkmarkColor: " + accent
				+ "; icon.background: " + well
				+ "; icon.selectedBackground: " + well
				+ "; icon.hoverBackground: #2C2C2C");
			return;
		}
		c.setBackground(Theme.color("well"));
		if (kind.equals("search"))
		{
			c.setBorder(BorderFactory.createLineBorder(Theme.color("wellOutline")));
			return;
		}
		JTextField text = c instanceof JTextField ? (JTextField) c
			: c instanceof JSpinner && ((JSpinner) c).getEditor() instanceof JSpinner.DefaultEditor
			? ((JSpinner.DefaultEditor) ((JSpinner) c).getEditor()).getTextField() : null;
		if (text != null)
		{
			text.setCaretColor(Theme.color("accent"));
			text.setSelectionColor(Theme.color("accent"));
			text.setSelectedTextColor(Theme.color("well"));
		}
		c.putClientProperty(STYLE, "focusWidth: 0; arc: 8"
			+ "; borderColor: " + (c.getClientProperty(HOVERED) == null ? outline : HOVER_OUTLINE)
			+ "; focusedBorderColor: " + hex("focus")
			+ "; disabledBorderColor: " + hex(ColorScheme.DARK_GRAY_HOVER_COLOR)
			+ (c instanceof JTextField ? "" : "; padding: 2,6,2,6; buttonArrowColor: " + hex(ColorScheme.LIGHT_GRAY_COLOR)
			+ "; buttonHoverArrowColor: " + hex("accent") + "; buttonPressedArrowColor: " + hex("focus")));
	}

	static void placeholder(JTextField field, String text)
	{
		field.putClientProperty(PLACEHOLDER, text);
	}

	/**
	 * RuneLite's search box: outline it like the other fields, turn the outline orange on focus,
	 * show a placeholder while it is empty, and run {@code onChange} whenever its text changes.
	 */
	static void search(IconTextField search, int width, String placeholder, Runnable onChange)
	{
		search.setIcon(IconTextField.Icon.SEARCH);
		search.setPreferredSize(new Dimension(width, 30));
		search.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				onChange.run();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				onChange.run();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				onChange.run();
			}
		});
		search.putClientProperty(KIND, "search");
		skinInput(search);
		search.setHoverBackgroundColor(ColorScheme.DARK_GRAY_HOVER_COLOR);
		JTextField input = textFieldIn(search);
		if (input == null)
		{
			return;
		}
		placeholder(input, placeholder);
		input.addFocusListener(new FocusAdapter()
		{
			@Override
			public void focusGained(FocusEvent e)
			{
				search.setBorder(BorderFactory.createLineBorder(Theme.color("focus")));
			}

			@Override
			public void focusLost(FocusEvent e)
			{
				search.setBorder(BorderFactory.createLineBorder(Theme.color("wellOutline")));
			}
		});
	}

	private static JTextField textFieldIn(Container container)
	{
		for (Component child : container.getComponents())
		{
			if (child instanceof JTextField)
			{
				return (JTextField) child;
			}
			if (child instanceof Container)
			{
				JTextField found = textFieldIn((Container) child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Join a suggestion list to the search box above it; an empty list draws nothing. */
	static void outlineList(JPanel list)
	{
		list.setBorder(list.getComponentCount() == 0 ? null
			: BorderFactory.createMatteBorder(0, 1, 1, 1, OUTLINE));
	}

	/** A caption above a control. */
	static JLabel caption(String text)
	{
		return Sidebar.small(text, ColorScheme.LIGHT_GRAY_COLOR);
	}

	static String hex(Color color)
	{
		return String.format("#%06X", color.getRGB() & 0xFFFFFF);
	}

	/** The theme colour {@code key} as hex, for FlatLaf styles. */
	private static String hex(String key)
	{
		return hex(Theme.color(key));
	}

	/**
	 * A card or box in the theme's frame: flat fills it and outlines it in {@code rim}; chamfer cuts its corners,
	 * shades it from the top and rims it dark, adding {@code rim} as a coloured outline when it isn't the card rim.
	 */
	static void paintFrame(Graphics graphics, int w, int h, Color fill, Color rim)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		String frame = Theme.style("frame");
		if (frame.equals("flat") || frame.equals("plank"))
		{
			g.setColor(fill);
			g.fillRect(0, 0, w, h);
			if (frame.equals("plank") && textured())
			{
				woodGrain(g, w, h);
				g.setColor(new Color(255, 255, 255, 22));
				g.drawLine(1, 1, w - 2, 1);
			}
			g.setColor(rim);
			g.drawRect(0, 0, w - 1, h - 1);
		}
		else
		{
			Color dark = Theme.color("cardRim");
			g.setColor(dark);
			int k = corner();
			g.fill(Forged.chamfer(0, 0, w, h, k));
			g.setPaint(new GradientPaint(0, 0, fill.brighter(), 0, Math.min(h, 40), fill));
			g.fill(Forged.chamfer(1, 1, w - 2, h - 2, Math.max(0, k - 1)));
			g.setColor(new Color(255, 255, 255, 18));
			g.drawLine(3, 1, w - 4, 1);
			if (!rim.equals(dark))
			{
				g.setColor(rim);
				g.draw(Forged.chamfer(0, 0, w - 1, h - 1, k));
			}
		}
		g.dispose();
	}

	/** A tile of wood grain, dark streaks with paler rings, to lay over any wood colour. */
	private static final BufferedImage WOOD_GRAIN = ImageUtil.loadImageResource(Controls.class, "/com/bestgearsetup/wood-grain.png");

	/** Fills {@code w} by {@code h} with tiles of wood grain. */
	private static void woodGrain(Graphics2D g, int w, int h)
	{
		g.setPaint(new TexturePaint(WOOD_GRAIN, new Rectangle(0, 0, 96, 16)));
		g.fillRect(0, 0, w, h);
	}

	/**
	 * {@code cached} if it is {@code w} by {@code h}, else a new image of that size whose pixels {@code pixel} gives
	 * as ARGB, leaving a clear border {@code margin} wide.
	 */
	private static BufferedImage texture(BufferedImage cached, int w, int h, int margin, IntBinaryOperator pixel)
	{
		if (cached != null && cached.getWidth() == w && cached.getHeight() == h)
		{
			return cached;
		}
		BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		for (int y = margin; y < h - margin; y++)
		{
			for (int x = margin; x < w - margin; x++)
			{
				image.setRGB(x, y, pixel.applyAsInt(x, y));
			}
		}
		return image;
	}

	/** The theme's corner cut in pixels, for painted buttons and chamfered cards. */
	static int corner()
	{
		return Integer.parseInt(Theme.style("corner"));
	}

	/** Whether the theme keeps grain, stars and wood textures. */
	static boolean textured()
	{
		return Theme.style("texture").equals("on");
	}

	/** A box drawn by {@link #paintFrame} in the theme's box fill with a coloured rim, padded 6px inside it. */
	static JPanel framed(LayoutManager layout, int top, int bottom, Color rim)
	{
		JPanel box = new JPanel(layout)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				paintFrame(g, getWidth(), getHeight(), Theme.color("boxFill"), rim);
			}
		};
		box.setOpaque(false);
		box.setBorder(new EmptyBorder(top + 1, 7, bottom + 1, 7));
		return box;
	}

	/** The edge painter's outline, with a strip down the left: dim at rest, full colour on hover or press. */
	private static final class Edge extends AbstractBorder
	{
		private final Color accent;
		private final Color dim;

		Edge(Color accent)
		{
			this.accent = accent;
			dim = new Color(accent.getRed() / 2, accent.getGreen() / 2, accent.getBlue() / 2);
		}

		@Override
		public void paintBorder(Component c, Graphics g, int x, int y, int w, int h)
		{
			ButtonModel model = ((AbstractButton) c).getModel();
			boolean lit = c.isEnabled() && (model.isRollover() || model.isPressed());
			g.setColor(Theme.color(lit ? "buttonHoverBorder" : "cardRim"));
			g.drawRect(x, y, w - 1, h - 1);
			g.setColor(!c.isEnabled() ? OUTLINE : lit ? accent : dim);
			g.fillRect(x, y, 2, h);
		}

		@Override
		public Insets getBorderInsets(Component c, Insets insets)
		{
			Insets m = ((AbstractButton) c).getMargin();
			insets.set(m.top + 1, m.left + 3, m.bottom + 1, m.right + 1);
			return insets;
		}
	}

	/** The edge painter's darker lip under the main button, gone while it is pressed so it looks pushed in. */
	private static final class Lip extends AbstractBorder
	{
		@Override
		public void paintBorder(Component c, Graphics g, int x, int y, int w, int h)
		{
			if (c.isEnabled() && !((AbstractButton) c).getModel().isPressed())
			{
				g.setColor(Theme.color("primaryLip"));
				g.fillRect(x, y + h - 2, w, 2);
			}
		}

		/** FlatLaf's minimum height needs its own border, so this pads the button to that height itself. */
		@Override
		public Insets getBorderInsets(Component c, Insets insets)
		{
			int spare = Math.max(6, PRIMARY_HEIGHT - c.getFontMetrics(c.getFont()).getHeight());
			insets.set(spare / 2 - 1, 14, spare - spare / 2 + 1, 14);
			return insets;
		}
	}

	/**
	 * Paints {@link #primary}, {@link #secondary} and {@link #wiki} buttons: chamfered corners (notched ends for the
	 * ribbon), a gradient body and text with the game's drop shadow. Hover and press fade in and out over a few
	 * frames; the timer runs only while one moves.
	 */
	static final class Forged extends BasicButtonUI
	{
		private static final int FRAME_MS = 15;
		private final boolean gold;
		private final boolean ribbon;
		private final String painter;
		/** Molten and arcane keep moving while hovered; this is their clock in milliseconds. */
		private final boolean live;
		private float phase;
		private final Timer timer = new Timer(FRAME_MS, e -> step());
		private final ChangeListener onChange = e -> start();
		private AbstractButton button;
		private float hover;
		private float press;
		/** How far the light has swept across the gold bar, from 0 to 1; negative while it isn't sweeping. */
		private float sweep = -1;
		private boolean rollover;
		private BufferedImage grain;

		boolean paints(boolean gold, String painter)
		{
			return this.gold == gold && this.painter.equals(painter);
		}

		Forged(boolean gold, String painter)
		{
			this.gold = gold;
			this.painter = painter;
			ribbon = painter.equals("ribbon");
			live = painter.equals("molten") || painter.equals("arcane");
		}

		@Override
		protected void installDefaults(AbstractButton b)
		{
			super.installDefaults(b);
			button = b;
			// As UI defaults, not client settings, so the next theme's look and feel sets its own
			LookAndFeel.installProperty(b, "opaque", false);
			LookAndFeel.installProperty(b, "rolloverEnabled", true);
			b.setBorder(new Pad());
		}

		@Override
		protected void installListeners(AbstractButton b)
		{
			super.installListeners(b);
			b.addChangeListener(onChange);
		}

		@Override
		protected void uninstallListeners(AbstractButton b)
		{
			super.uninstallListeners(b);
			b.removeChangeListener(onChange);
			timer.stop();
		}

		@Override
		public Dimension getPreferredSize(JComponent c)
		{
			Dimension size = super.getPreferredSize(c);
			if (gold && size != null)
			{
				size.height = Math.max(size.height, PRIMARY_HEIGHT);
			}
			return size;
		}

		private void start()
		{
			boolean now = button.isEnabled() && button.getModel().isRollover();
			if ((gold && painter.equals("forged") || painter.equals("crystal")) && now && !rollover)
			{
				sweep = 0;
			}
			rollover = now;
			timer.start();
		}

		private void step()
		{
			// Hidden or removed under the mouse, a button never hears it leave, so it would animate unseen forever
			if (!button.isShowing())
			{
				hover = press = 0;
				sweep = -1;
				rollover = false;
				timer.stop();
				return;
			}
			ButtonModel model = button.getModel();
			boolean on = button.isEnabled();
			float hoverTo = on && model.isRollover() ? 1 : 0;
			float pressTo = on && model.isArmed() && model.isPressed() ? 1 : 0;
			boolean still = !Theme.style("motion").equals("on");
			hover = still ? hoverTo : approach(hover, hoverTo, FRAME_MS / 140f);
			press = still ? pressTo : approach(press, pressTo, FRAME_MS / 70f);
			sweep = still ? -1 : sweep;
			if (sweep >= 0)
			{
				sweep = sweep + FRAME_MS / 650f > 1 ? -1 : sweep + FRAME_MS / 650f;
			}
			boolean moving = live && hover > 0 && !still;
			if (moving)
			{
				phase += FRAME_MS;
			}
			if (hover == hoverTo && press == pressTo && sweep < 0 && !moving)
			{
				timer.stop();
			}
			button.repaint();
		}

		private static float approach(float value, float target, float step)
		{
			return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
		}

		@Override
		public void paint(Graphics graphics, JComponent c)
		{
			AbstractButton b = (AbstractButton) c;
			Graphics2D g = (Graphics2D) graphics.create();
			int w = c.getWidth();
			int h = c.getHeight();
			boolean on = b.isEnabled();
			float hv = on ? ease(hover) : 0;
			float pr = on ? ease(press) : 0;
			if (ribbon)
			{
				paintBanner(g, w, h, on, hv, pr);
				g.dispose();
				super.paint(graphics, c);
				return;
			}
			// The theme gives each material's resting shades; hover brightens them and a press turns them over.
			String m = material();
			Color top = Theme.color(shade() + "Top");
			Color bottom = Theme.color(shade() + "Bottom");
			Color rim = Theme.color(m + "Rim");
			g.setColor(scale(rim, .8f));
			int k = corner();
			g.fill(chamfer(0, 0, w, h, k));
			Shape clip = g.getClip();
			g.clip(chamfer(1, 1, w - 2, h - 2, Math.max(0, k - 1)));
			if (!on)
			{
				// Dormant: a greyed version of the material, so a disabled button still reads as one of these
				g.setPaint(new GradientPaint(0, 0, mix(bottom, new Color(0x303030), .7f), 0, h,
					mix(bottom, new Color(0x202020), .8f)));
				g.fillRect(0, 0, w, h);
				if (textured())
				{
					g.drawImage(grain(w, h), 0, 0, null);
				}
				shine(g, w, white(.06f));
			}
			else if (!painter.equals("forged"))
			{
				paintMaterial(g, w, h, top, bottom, hv, pr);
			}
			else if (gold)
			{
				Color mid = Theme.color("metal");
				g.setPaint(new LinearGradientPaint(0, 0, 0, h, new float[]{0, .55f, 1}, new Color[]{
					mix(lit(top, hv), bottom, pr),
					mix(lit(mid, hv), scale(bottom, .91f), pr),
					mix(lit(bottom, hv), mix(mid, bottom, .5f), pr)}));
				g.fillRect(0, 0, w, h);
				g.setPaint(new GradientPaint(0, 1, white(.55f * (1 - pr)), 0, h * .45f, white(0)));
				g.fillRect(0, 0, w, h / 2);
				if (sweep >= 0)
				{
					float x = -40 + ease(sweep) * (w + 80);
					Color light = mix(top, Color.WHITE, .85f);
					g.setPaint(new LinearGradientPaint(x - 18, 0, x + 18, h * .6f, new float[]{0, .5f, 1},
						new Color[]{alpha(light, 0), alpha(light, .75f), alpha(light, 0)}));
					g.fillRect(0, 0, w, h);
				}
				shine(g, w, alpha(mix(top, Color.WHITE, .6f), (1 - pr) * (.7f + .3f * hv)));
				g.setColor(alpha(scale(bottom, .58f), .9f));
				g.drawLine(2, h - 2, w - 3, h - 2);
			}
			else
			{
				g.setPaint(new GradientPaint(0, 0,
					mix(lit(top, hv), scale(bottom, .8f), pr), 0, h,
					mix(lit(bottom, hv), scale(bottom, 1.05f), pr)));
				g.fillRect(0, 0, w, h);
				if (textured())
				{
					g.drawImage(grain(w, h), 0, 0, null);
				}
				if (hv > 0)
				{
					Color ember = Theme.color("ember");
					Point2D.Float centre = new Point2D.Float(w / 2f, h + 4);
					g.setPaint(new RadialGradientPaint(centre, Math.max(w * .55f, 1), new float[]{0, .45f, 1},
						new Color[]{alpha(ember, .55f * hv), alpha(ember, .16f * hv), alpha(ember, 0)}));
					g.fillRect(0, 0, w, h);
				}
				if (pr > 0)
				{
					g.setPaint(new GradientPaint(0, 0, alpha(0, .55f * pr), 0, 5, alpha(0, 0)));
					g.fillRect(0, 0, w, 5);
				}
				shine(g, w, white(.1f * (1 - pr)));
				g.setColor(alpha(mix(Theme.color("ember"), Color.WHITE, .3f), .9f * hv));
				g.drawLine(2, h - 2, w - 3, h - 2);
			}
			g.setClip(clip);
			g.setColor(!on ? scale(mix(bottom, new Color(0x202020), .8f), .75f)
				: b.isFocusPainted() && b.hasFocus() ? Theme.color("focus") : mix(rim, Theme.color(m + "HoverRim"), hv));
			g.draw(chamfer(0, 0, w - 1, h - 1, k));
			g.dispose();
			super.paint(graphics, c);
		}

		@Override
		protected void paintText(Graphics g, AbstractButton b, Rectangle r, String text)
		{
			int shift = b.isEnabled() && press > .5f ? 1 : 0;
			int x = r.x + shift;
			if (ribbon)
			{
				// The banner's capitals with a dark edge, centred on the band
				text = text.toUpperCase(Locale.ROOT);
				FontMetrics fm = g.getFontMetrics();
				int bx = (b.getWidth() - fm.stringWidth(text)) / 2 + shift;
				int by = BANNER_TOP + (b.getHeight() - BANNER_TOP - 1 - fm.getHeight()) / 2 + fm.getAscent() + shift;
				g.setColor(Color.BLACK);
				for (int[] d : new int[][]{{-1, 0}, {1, 0}, {0, -1}, {0, 1}, {1, 1}})
				{
					g.drawString(text, bx + d[0], by + d[1]);
				}
				g.setColor(!b.isEnabled() ? new Color(0x8A7C74) : mix(Theme.color("ribbonText"), Color.WHITE, ease(hover)));
				g.drawString(text, bx, by);
				return;
			}
			int y = r.y + g.getFontMetrics().getAscent() + shift;
			Color ink = Theme.color(shade() + "Text");
			boolean dark = ink.getRed() + ink.getGreen() + ink.getBlue() < 384;
			if (!b.isEnabled())
			{
				g.setColor(Color.BLACK);
				g.drawString(text, x + 1, y + 1);
				g.setColor(dark ? mix(Theme.color(shade() + "Top"), new Color(0x606060), .6f) : mix(ink, new Color(0x303030), .55f));
			}
			else if (dark)
			{
				g.setColor(alpha(mix(Theme.color(shade() + "Top"), Color.WHITE, .75f), .55f));
				g.drawString(text, x, y + 1);
				g.setColor(ink);
			}
			else
			{
				g.setColor(Color.BLACK);
				g.drawString(text, x + 1, y + 1);
				g.setColor(mix(ink, Color.WHITE, ease(hover)));
			}
			g.drawString(text, x, y);
		}

		/** Where the banner's band starts: its tails sit higher, as on the game's Wiki banner. */
		private static final int BANNER_TOP = 3;
		private static final int TAIL = 6;

		/**
		 * The game's Wiki banner: a dark red band with a notched tail at each end, set two pixels higher and tucked
		 * behind it, the whole shape outlined in a pale trim that turns gold on hover.
		 */
		private void paintBanner(Graphics2D g, int w, int h, boolean on, float hv, float pr)
		{
			int tailBottom = h - 4;
			int mid = (1 + tailBottom) / 2;
			Polygon left = new Polygon(new int[]{0, TAIL + 2, TAIL + 2, 0, 3}, new int[]{1, 1, tailBottom, tailBottom, mid}, 5);
			Polygon right = new Polygon(new int[]{w - 1, w - TAIL - 3, w - TAIL - 3, w - 1, w - 4},
				new int[]{1, 1, tailBottom, tailBottom, mid}, 5);
			Rectangle band = new Rectangle(TAIL, BANNER_TOP, w - 2 * TAIL - 1, h - BANNER_TOP - 1);
			Color top = Theme.color("ribbonTop");
			Color bottom = Theme.color("ribbonBottom");
			if (!on)
			{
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
			Color trim = Theme.color("ribbonTrim");
			g.setColor(!on ? new Color(0x5A5450) : mix(trim, Theme.color("ribbonHoverRim"), hv));
			g.draw(shape);
		}

		/** The material whose rim colours this painter uses: metal or stone for forged, else the painter itself. */
		private String material()
		{
			return painter.equals("forged") ? (gold ? "metal" : "stone") : painter;
		}

		/** The key prefix for this button's shades: new painters give the main button its own as {@code <painter>Main}. */
		private String shade()
		{
			return painter.equals("forged") || !gold ? material() : painter + "Main";
		}

		/** Crystal, wood, molten and arcane bodies, over a top-to-bottom gradient of the material. */
		private void paintMaterial(Graphics2D g, int w, int h, Color top, Color bottom, float hv, float pr)
		{
			float lift = 1 + .15f * hv - .2f * pr;
			g.setPaint(new GradientPaint(0, 0, scale(top, lift), 0, h, scale(bottom, lift)));
			g.fillRect(0, 0, w, h);
			if (painter.equals("crystal"))
			{
				// Facets: a lit wedge on the left, a pale band, a shaded wedge on the right
				g.setColor(white(.14f + .08f * hv));
				wedge(g, h, 0, w * 35 / 100, w * 15 / 100, 0);
				g.setColor(white(.08f));
				wedge(g, h, w * 55 / 100, w * 68 / 100, w * 50 / 100, w * 37 / 100);
				g.setColor(alpha(0, .14f));
				wedge(g, h, w * 80 / 100, w, w, w * 66 / 100);
				shine(g, w, white(.5f * (1 - pr)));
				if (sweep >= 0)
				{
					// A glint running along the facets
					int x = (int) (ease(sweep) * (w + 20)) - 10;
					int y = h / 3;
					float a = 1 - Math.abs(2 * sweep - 1);
					g.setPaint(new RadialGradientPaint(new Point2D.Float(x, y), 7, new float[]{0, 1},
						new Color[]{white(.7f * a), white(0)}));
					g.fillRect(x - 7, y - 7, 14, 14);
					g.setColor(white(a));
					g.drawLine(x - 4, y, x + 4, y);
					g.drawLine(x, y - 3, x, y + 3);
				}
			}
			else if (painter.equals("wood"))
			{
				if (textured())
				{
					woodGrain(g, w, h);
				}
				shine(g, w, white(.12f * (1 - pr)));
				if (h >= 18)
				{
					Color stud = Theme.color("woodStud");
					for (int[] at : new int[][]{{3, 3}, {w - 6, 3}, {3, h - 6}, {w - 6, h - 6}})
					{
						g.setColor(scale(stud, .55f));
						g.fillOval(at[0], at[1], 3, 3);
						g.setColor(mix(stud, Color.WHITE, .35f * hv));
						g.fillRect(at[0], at[1], 2, 2);
					}
				}
			}
			else if (painter.equals("molten"))
			{
				Color glow = Theme.color("moltenGlow");
				if (gold)
				{
					// Lava: bright bands flowing across, with dark crust along the cracks
					for (int i = 0; i < 3; i++)
					{
						float x = ((phase / 18 + i * w / 3f) % (w + 30)) - 15;
						g.setPaint(new GradientPaint(x - 14, 0, alpha(0xFFE08A, 0), x, h, alpha(0xFFE08A, .28f)));
						wedge(g, h, (int) x - 14, (int) x + 6, (int) x + 16, (int) x - 4);
					}
				}
				g.setStroke(new BasicStroke(1f));
				for (Shape vein : veins(w, h))
				{
					if (!gold && hv > 0)
					{
						g.setStroke(new BasicStroke(3f));
						g.setColor(alpha(glow, .18f * hv));
						g.draw(vein);
						g.setStroke(new BasicStroke(1f));
					}
					g.setColor(gold ? alpha(0x2A0A00, .22f) : alpha(glow, .3f + .6f * hv));
					g.draw(vein);
				}
				// Embers rising while hovered
				for (int i = 0; hv > 0 && i < 7; i++)
				{
					float t = ((phase / 22 + i * 53) % (h + 8)) / (h + 8);
					int x = (int) ((i * 73 % 97) / 97f * (w - 4)) + 2 + (int) (2 * Math.sin(phase / 300 + i));
					g.setColor(alpha(Theme.color("moltenEmber"), hv * (1 - t)));
					int size = i % 3 == 0 ? 2 : 1;
					g.fillRect(x, (int) (h - t * (h + 4)), size, size);
				}
				shine(g, w, white(.08f * (1 - pr)));
			}
			else
			{
				// Arcane: faint stars; hovered, the outline pulses and a spark orbits the rim
				if (textured())
				{
					g.drawImage(stars(w, h), 0, 0, null);
				}
				shine(g, w, white(.12f * (1 - pr)));
				if (hv > 0)
				{
					Color glow = Theme.color("arcaneGlow");
					g.setColor(alpha(glow, hv * (.45f + .25f * (float) Math.sin(phase / 180))));
					g.draw(chamfer(1, 1, w - 3, h - 3, 2));
					float around = (phase / 1400 % 1) * 2 * (w + h);
					float x = around < w ? around : around < w + h ? w - 2 : around < 2 * w + h ? 2 * w + h - around : 1;
					float y = around < w ? 1 : around < w + h ? around - w : around < 2 * w + h ? h - 2 : 2 * (w + h) - around;
					g.setPaint(new RadialGradientPaint(new Point2D.Float(x, y), 6, new float[]{0, 1},
						new Color[]{alpha(glow, .9f * hv), alpha(glow, 0)}));
					g.fillRect((int) x - 6, (int) y - 6, 12, 12);
					g.setColor(white(hv));
					g.fillRect((int) x - 1, (int) y - 1, 2, 2);
				}
			}
		}

		private List<Shape> veinCache;
		private int veinSize;

		/** Molten cracks: a few random walks across the button, the same for every paint at one size. */
		private List<Shape> veins(int w, int h)
		{
			if (veinCache == null || veinSize != w * 1000 + h)
			{
				veinSize = w * 1000 + h;
				veinCache = new ArrayList<>();
				Random random = new Random(veinSize);
				for (int i = 0; i < Math.max(2, w / 28); i++)
				{
					Path2D.Float vein = new Path2D.Float();
					float x = random.nextFloat() * w;
					float y = random.nextBoolean() ? 1 : h - 2;
					vein.moveTo(x, y);
					for (int step = 0; step < 5; step++)
					{
						x += random.nextFloat() * 12 - 6;
						y += (y < h / 2f ? 1 : -1) * (random.nextFloat() * h / 4f);
						vein.lineTo(x, y);
					}
					veinCache.add(vein);
				}
			}
			return veinCache;
		}

		private BufferedImage stars;

		/** A sparse field of faint stars, made once per button size. */
		private BufferedImage stars(int w, int h)
		{
			stars = texture(stars, w, h, 2, (x, y) ->
			{
				int n = (x * 73856093 ^ y * 83492791) * 0x5BD1E995;
				return (n ^ n >>> 15) >>> 24 > 251 ? 0x70FFFFFF : 0;
			});
			return stars;
		}

		/** Fixed speckles of stone grain, made once per button size. */
		private BufferedImage grain(int w, int h)
		{
			grain = texture(grain, w, h, 1, (x, y) ->
			{
				int n = (x * 73856093 ^ y * 19349663) * 0x5BD1E995;
				int v = (n ^ n >>> 13) >>> 24;
				return v > 236 ? 0x0DFFFFFF : v < 18 ? 0x38000000 : 0;
			});
			return grain;
		}

		/** {@code c} brightened as far as hover {@code hv} lifts it. */
		private static Color lit(Color c, float hv)
		{
			return mix(c, scale(c, 1.12f), hv);
		}

		/** The pale line along the top edge of a button body. */
		private static void shine(Graphics2D g, int w, Color color)
		{
			g.setColor(color);
			g.drawLine(2, 1, w - 3, 1);
		}

		/** A band from the top edge to the bottom, through the top two {@code xs} then the bottom two. */
		private static void wedge(Graphics2D g, int h, int... xs)
		{
			g.fillPolygon(xs, new int[]{0, 0, h, h}, 4);
		}

		private static float ease(float t)
		{
			return t * t * (3 - 2 * t);
		}

		private static Color mix(Color a, Color b, float t)
		{
			return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t),
				(int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t), (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
		}

		private static Color alpha(int rgb, float a)
		{
			return new Color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, (int) (Math.max(0, Math.min(1, a)) * 255));
		}

		private static Color white(float a)
		{
			return alpha(0xFFFFFF, a);
		}

		private static Color alpha(Color c, float a)
		{
			return alpha(c.getRGB(), a);
		}

		/** Each channel times {@code f}, capped at 255. */
		private static Color scale(Color c, float f)
		{
			return new Color(Math.min(255, (int) (c.getRed() * f)), Math.min(255, (int) (c.getGreen() * f)),
				Math.min(255, (int) (c.getBlue() * f)));
		}

		static Polygon chamfer(int x, int y, int w, int h, int k)
		{
			return new Polygon(new int[]{x + k, x + w - k, x + w, x + w, x + w - k, x + k, x, x},
				new int[]{y, y, y + k, y + h - k, y + h, y + h, y + h - k, y + k}, 8);
		}
	}

	/** Pads a forged button by its margin plus the 2 px rim, so callers keep sizing buttons with setMargin. */
	private static final class Pad extends AbstractBorder
	{
		@Override
		public Insets getBorderInsets(Component c, Insets insets)
		{
			Insets m = ((AbstractButton) c).getMargin();
			if (m == null)
			{
				m = new Insets(1, 1, 1, 1);
			}
			insets.set(m.top + 2, m.left + 2, m.bottom + 2, m.right + 2);
			return insets;
		}
	}

	/** A step's number in a disc of the theme's accent. */
	static final class Step implements Icon
	{
		private final String number;

		Step(int number)
		{
			this.number = String.valueOf(number);
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setColor(Theme.color("accent"));
			g2.fillOval(x, y, 15, 15);
			g2.setColor(Theme.color("primaryText"));
			g2.setFont(FontManager.getRunescapeSmallFont());
			FontMetrics metrics = g2.getFontMetrics();
			g2.drawString(number, x + (16 - metrics.stringWidth(number)) / 2, y + (15 - metrics.getHeight()) / 2 + metrics.getAscent());
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 15;
		}

		@Override
		public int getIconHeight()
		{
			return 15;
		}
	}

	/** A small chevron or close cross, drawn because the RuneScape font has no arrow glyphs and a thin ×. */
	@RequiredArgsConstructor
	static final class Chevron implements Icon
	{
		static final int LEFT = 0;
		static final int RIGHT = 1;
		static final int DOWN = 2;
		static final int CLOSE = 3;

		private final int direction;
		/** A theme colour read at each paint, so the icon follows a theme change; null draws in the component's foreground, so the icon follows hover colours. */
		private final String themeKey;

		/** A disclosure chevron in the component's foreground: down while open, right while closed. */
		static Chevron fold(boolean open)
		{
			return new Chevron(open ? DOWN : RIGHT, null);
		}

		@Override
		public void paintIcon(Component c, Graphics g, int x, int y)
		{
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g2.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g2.setColor(themeKey != null ? Theme.color(themeKey) : c.getForeground());
			g2.translate(x, y);
			switch (direction)
			{
				case LEFT:
					g2.drawPolyline(new int[]{6, 2, 6}, new int[]{1, 5, 9}, 3);
					break;
				case RIGHT:
					g2.drawPolyline(new int[]{3, 7, 3}, new int[]{1, 5, 9}, 3);
					break;
				case CLOSE:
					g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g2.drawLine(1, 1, 9, 9);
					g2.drawLine(9, 1, 1, 9);
					break;
				default:
					g2.drawPolyline(new int[]{1, 5, 9}, new int[]{3, 7, 3}, 3);
					break;
			}
			g2.dispose();
		}

		@Override
		public int getIconWidth()
		{
			return 10;
		}

		@Override
		public int getIconHeight()
		{
			return 10;
		}
	}
}
