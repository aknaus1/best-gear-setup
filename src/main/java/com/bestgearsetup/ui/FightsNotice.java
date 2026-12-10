package com.bestgearsetup.ui;

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The popup about the Best Gear Setup: Fights plugin, on a glass pane over the whole sidebar. It dims the panel
 * behind a card that pictures a fight's phases and says what the plugin adds and where to get it. The close button,
 * Got it and a click on the dimmed panel close it; Don't show again also runs {@code off}.
 */
public final class FightsNotice extends JPanel
{
	private static final Color DIM = new Color(0, 0, 0, 150);
	private static final Skill[] STYLES = {Skill.ATTACK, Skill.RANGED, Skill.MAGIC};
	/** The width in HTML units of the card's wrapped text, which fits the panel's fixed width. */
	private static final int TEXT_WIDTH = 134;

	private final JPanel card = new JPanel()
	{
		@Override
		protected void paintComponent(Graphics g)
		{
			Controls.paintFrame(g, getWidth(), getHeight(), Theme.color("boxFill"), Theme.color("accent"));
		}
	};
	/** The combat style pictured for each phase, or null without the client's icons. */
	private final BufferedImage[] styles = new BufferedImage[STYLES.length];
	final JButton close = new JButton(new Controls.Chevron(Controls.Chevron.CLOSE, null));
	final JButton done = new JButton("Got it");
	final JButton never = new JButton("Don't show again");
	/** Fades the popup in; {@link #shade} is how far it has come, out of 1. */
	private final Timer fade = new Timer(25, e -> step());
	private float shade = 1;

	FightsNotice(Runnable off, SkillIconManager icons)
	{
		super(null);
		setName("fightsNotice");
		setOpaque(false);
		setVisible(false);
		// A click on the dimmed panel closes the popup; one on the card stops there.
		addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				setShown(false);
			}
		});
		card.addMouseListener(new MouseAdapter() {});
		card.setOpaque(false);
		card.setBorder(new EmptyBorder(8, 10, 8, 10));
		for (int i = 0; icons != null && i < STYLES.length; i++)
		{
			styles[i] = icons.getSkillImage(STYLES[i], true);
		}

		JLabel kicker = new JLabel("COMPANION PLUGIN")
		{
			@Override
			public Color getForeground()
			{
				return Theme.color("accent");
			}
		};
		kicker.setFont(FontManager.getRunescapeSmallFont());
		close.setName("fightsNoticeClose");
		Controls.ghost(close);
		close.setMargin(new Insets(4, 5, 4, 5));
		close.setToolTipText("Close");
		close.getAccessibleContext().setAccessibleName("Close");
		JPanel head = Sidebar.clearPanel(new BorderLayout());
		head.add(kicker, BorderLayout.CENTER);
		head.add(close, BorderLayout.EAST);

		JLabel title = new JLabel("Best Gear Setup: Fights");
		title.setFont(FontManager.getRunescapeBoldFont());
		title.setForeground(Color.WHITE);

		JPanel points = Sidebar.clearPanel(new GridLayout(0, 1, 0, 3));
		for (String point : new String[]{"A setup per phase or room", "What to carry and switch to",
			"Opens right here in this panel"})
		{
			JLabel row = Sidebar.small(point, Color.WHITE);
			row.setIcon(new Tick());
			row.setIconTextGap(6);
			points.add(row);
		}

		JLabel get = Sidebar.small(Sidebar.html("Free in RuneLite's <b>Plugin Hub</b>.<br>Search for <b>Fights</b>.",
			TEXT_WIDTH - 14), ColorScheme.LIGHT_GRAY_COLOR);
		JPanel where = new JPanel(new BorderLayout())
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				g.setColor(Theme.color("card"));
				g.fillRect(0, 0, getWidth(), getHeight());
				g.setColor(Theme.color("accent"));
				g.fillRect(0, 0, 2, getHeight());
			}
		};
		where.setOpaque(false);
		where.setBorder(new EmptyBorder(5, 9, 5, 5));
		where.add(get);

		done.setName("fightsNoticeDone");
		Controls.primary(done);
		never.setName("fightsNoticeNever");
		Controls.ghost(never);
		never.setHorizontalAlignment(SwingConstants.CENTER);
		never.addActionListener(e -> off.run());
		for (JButton button : new JButton[]{close, done, never})
		{
			Sidebar.hand(button);
			button.setFocusable(false);
			button.addActionListener(e -> setShown(false));
		}

		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		int[] gaps = {0, 4, 9, 3, 8, 9, 10, 2};
		Component[] rows = {head, new Phases(), title,
			Sidebar.small(Sidebar.html("Plan gear for a whole boss fight or raid, not just one target.", TEXT_WIDTH),
				ColorScheme.LIGHT_GRAY_COLOR), points, where, done, never};
		for (int i = 0; i < rows.length; i++)
		{
			// Each row takes the card's width.
			JPanel row = Sidebar.clearPanel(new BorderLayout());
			row.setBorder(new EmptyBorder(gaps[i], 0, 0, 0));
			row.setAlignmentX(LEFT_ALIGNMENT);
			row.add(rows[i]);
			card.add(row);
		}
		add(card);
	}

	/** Open the popup, fading it in where the theme allows motion, or close it. */
	void setShown(boolean on)
	{
		boolean opening = on && !isVisible();
		setVisible(on);
		if (opening && Theme.style("motion").equals("on"))
		{
			shade = 0;
			fade.start();
		}
	}

	private void step()
	{
		shade = Math.min(1, shade + 0.2f);
		if (shade == 1 || !isShowing()) { shade = 1; fade.stop(); }
		repaint();
	}

	@Override
	public void removeNotify()
	{
		fade.stop();
		super.removeNotify();
	}

	/** The card sits near the top of the panel, where the player is looking, and never taller than it. */
	@Override
	public void doLayout()
	{
		int height = Math.min(getHeight(), card.getPreferredSize().height);
		card.setBounds(5, Math.max(0, Math.min(34, getHeight() - height)), getWidth() - 10, height);
		card.validate();
	}

	@Override
	public void paint(Graphics graphics)
	{
		Graphics2D g = (Graphics2D) graphics.create();
		g.setComposite(AlphaComposite.SrcOver.derive(shade));
		super.paint(g);
		g.dispose();
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		g.setColor(DIM);
		g.fillRect(0, 0, getWidth(), getHeight());
	}

	/** A fight in three phases, each fought in another combat style: what the plugin plans. */
	private final class Phases extends JComponent
	{
		private static final int TILE = 30;
		private static final int GAP = 24;

		Phases()
		{
			setFont(FontManager.getRunescapeSmallFont());
		}

		@Override
		public Dimension getPreferredSize()
		{
			return new Dimension(TILE, 64);
		}

		@Override
		protected void paintComponent(Graphics graphics)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			int w = getWidth();
			g.setColor(Theme.color("card"));
			g.fillRect(0, 0, w, getHeight());
			g.setColor(Theme.color("cardRim"));
			g.drawRect(0, 0, w - 1, getHeight() - 1);
			int left = (w - STYLES.length * TILE - (STYLES.length - 1) * GAP) / 2;
			FontMetrics metrics = g.getFontMetrics();
			for (int i = 0; i < STYLES.length; i++)
			{
				int x = left + i * (TILE + GAP);
				g.setColor(Theme.color("boxFill"));
				g.fillRoundRect(x, 9, TILE, TILE, 6, 6);
				g.setColor(Theme.color("accent"));
				g.drawRoundRect(x, 9, TILE - 1, TILE - 1, 6, 6);
				BufferedImage style = styles[i];
				if (style != null)
				{
					g.drawImage(style, x + (TILE - style.getWidth()) / 2, 9 + (TILE - style.getHeight()) / 2, null);
				}
				String label = "Phase " + (i + 1);
				g.setColor(Theme.color("muted"));
				g.drawString(label, x + (TILE - metrics.stringWidth(label)) / 2, 9 + TILE + 4 + metrics.getAscent());
				if (i > 0)
				{
					// The switch between two phases.
					int mid = x - GAP / 2;
					g.setColor(Theme.color("muted"));
					g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g.drawLine(mid - 6, 24, mid + 5, 24);
					g.drawPolyline(new int[]{mid + 2, mid + 6, mid + 2}, new int[]{20, 24, 28}, 3);
				}
			}
			g.dispose();
		}
	}

	/** A check mark in the theme's accent. */
	private static final class Tick implements Icon
	{
		@Override
		public void paintIcon(Component c, Graphics graphics, int x, int y)
		{
			Graphics2D g = (Graphics2D) graphics.create();
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(Theme.color("accent"));
			g.drawPolyline(new int[]{x + 1, x + 4, x + 9}, new int[]{y + 5, y + 8, y + 2}, 3);
			g.dispose();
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
