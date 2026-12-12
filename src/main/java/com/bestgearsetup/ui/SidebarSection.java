package com.bestgearsetup.ui;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.border.*;
import net.runelite.client.ui.FontManager;

/** Related controls, drawn as a raised card with a collapsible header that shows a chevron. */
class SidebarSection extends JPanel
{
	/** Space below each card, outside its outline. */
	private static final int GAP = 4;

	private final Accordion accordion;
	private final String key;
	private final String title;
	private final JButton toggle = new JButton()
	{
		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);
			if (unseen())
			{
				Controls.dot(g, this);
			}
		}
	};
	private final JPanel content = new JPanel();
	private String summary = "";
	private int count;
	/** What the card's changes are; while it differs from what was last seen, the card shows a dot. */
	private String state = "";
	/** What the section covers, shown under the expand / collapse hint. */
	private String description;

	private SidebarSection(Accordion accordion, String key, String title)
	{
		this.accordion = accordion;
		this.key = key;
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
		Sidebar.clearColumn(content);
		content.setBorder(new EmptyBorder(2, 6, 8, 6));
		add(content);
		setExpanded(false);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		super.paintComponent(g);
		Controls.paintFrame(g, getWidth(), getHeight() - GAP, Theme.color("card"), Theme.color("cardRim"));
	}

	JPanel getContent()
	{
		return content;
	}

	/** Show how many rules this card lists; the card is marked until these rules, not just their count, are seen. */
	void setSummary(Collection<?> rules)
	{
		List<String> sorted = new ArrayList<>();
		rules.forEach(rule -> sorted.add(String.valueOf(rule)));
		Collections.sort(sorted);
		setSummary(rules.size(), Integer.toString(sorted.hashCode(), 36));
	}

	/** Show the count, and mark the card until {@code state} has been seen. */
	void setSummary(int count, String state)
	{
		this.count = count;
		this.state = state;
		summary = count > 0 ? " (" + count + ")" : "";
		updateToggle();
		view();
		accordion.onChange.run();
	}

	/** Whether this card shows on the screen for this target. */
	private boolean inView()
	{
		return getParent() != null && getParent().isVisible();
	}

	/** Whether this card holds changes that haven't been seen since they were made. */
	boolean unseen()
	{
		return count > 0 && inView() && !state.equals(accordion.seen.get(key));
	}

	/** Note the changes as seen while the card is open in the editor in view. */
	private void view()
	{
		// Search opens matching cards automatically and can hide the rows that changed.
		if (accordion.open && !accordion.filtering && content.isVisible() && unseen())
		{
			accordion.seen.put(key, state);
			toggle.repaint();
			accordion.onSeen.run();
		}
	}

	void setToolTip(String description)
	{
		this.description = description;
		updateToggle();
	}

	void setExpanded(boolean expanded)
	{
		if (expanded && !accordion.independent && !accordion.filtering)
		{
			accordion.sections.stream().filter(section -> section != this)
				.forEach(section -> section.setExpanded(false));
		}
		content.setVisible(expanded);
		updateToggle();
		view();
		revalidate();
		repaint();
	}

	private void updateToggle()
	{
		boolean open = content.isVisible();
		toggle.setText(title + summary);
		toggle.setIcon(new Controls.Chevron(open ? Controls.Chevron.DOWN : Controls.Chevron.RIGHT,
			open ? "cardEdge" : "chevron"));
		toggle.setFont(Controls.plain(open ? FontManager.getRunescapeBoldFont() : FontManager.getRunescapeFont()));
		String hint = (open ? "Collapse " : "Expand ") + title;
		toggle.setToolTipText(description == null ? hint : description);
		toggle.getAccessibleContext().setAccessibleDescription(open ? "Expanded" : "Collapsed");
	}

	/** An orange strip down the left of the open card (the outline is part of the frame), and the gap below it. */
	private final class CardBorder extends AbstractBorder
	{
		@Override
		public void paintBorder(Component c, Graphics g, int x, int y, int width, int height)
		{
			if (content.isVisible())
			{
				// Inside the chamfer's cut corners when there are any
				int inset = Theme.style("frame").equals("chamfer") ? Controls.corner() : 0;
				g.setColor(Theme.color("cardEdge"));
				g.fillRect(x + inset / 3, y + inset, 2, height - GAP - 2 * inset);
			}
		}

		@Override
		public Insets getBorderInsets(Component c)
		{
			return new Insets(1, 2, 1 + GAP, 1);
		}
	}

	/** A group of sections: only one open at a time, or each opened and collapsed on its own. */
	static class Accordion
	{
		private final List<SidebarSection> sections = new ArrayList<>();
		private final boolean independent;
		/** Runs when a card's count changes, so the button that opens this editor can mark it. */
		Runnable onChange = () ->
		{
		};
		/** The state each card's changes were in when last seen, by card; shared by every editor. */
		Map<String, String> seen = new HashMap<>();
		/** Runs when a card's changes are seen, to save that and clear the editor's mark. */
		Runnable onSeen = () ->
		{
		};
		/** Whether this group's editor is the view shown. */
		private boolean open;
		private boolean filtering;

		void setFiltering(boolean filtering)
		{
			this.filtering = filtering;
		}

		Accordion(boolean independent)
		{
			this.independent = independent;
		}

		/** Expand all and Collapse all buttons for an independent group. */
		JPanel expandCollapseAll(String key)
		{
			JPanel row = new JPanel(new GridLayout(1, 2, 4, 0));
			row.setName(key + "ExpandCollapseAll");
			row.setOpaque(false);
			row.setBorder(new EmptyBorder(0, 0, GAP, 0));
			for (boolean expand : new boolean[]{true, false})
			{
				JButton button = new JButton(expand ? "Expand all" : "Collapse all");
				button.setName(key + (expand ? "ExpandAll" : "CollapseAll"));
				Controls.secondary(button);
				button.setFocusable(false);
				button.addActionListener(e -> sections.forEach(section -> section.setExpanded(expand)));
				row.add(button);
			}
			return row;
		}

		/** Set each card's count of the options it holds that are not at their default. */
		void summarise(SettingRows rows)
		{
			sections.forEach(section -> section.setSummary(rows.changed(section), rows.state(section)));
		}

		/** The counts of the cards in view; a card hidden for this target doesn't count. */
		int changed()
		{
			return sections.stream().filter(SidebarSection::inView).mapToInt(section -> section.count).sum();
		}

		/** Whether any card in view holds changes not yet seen. */
		boolean unseen()
		{
			return sections.stream().anyMatch(SidebarSection::unseen);
		}

		/** Show or leave this group's editor; the cards open in it count as seen. */
		void setOpen(boolean open)
		{
			this.open = open;
			sections.forEach(SidebarSection::view);
		}

		SidebarSection create(String key, String title)
		{
			SidebarSection section = new SidebarSection(this, key, title);
			sections.add(section);
			return section;
		}
	}
}
