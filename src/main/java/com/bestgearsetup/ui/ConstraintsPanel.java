package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.google.gson.JsonObject;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.function.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import net.runelite.client.game.ItemManager;
import net.runelite.client.ui.*;
import net.runelite.client.ui.components.IconTextField;
import net.runelite.client.util.ImageUtil;
import static com.bestgearsetup.ui.Sidebar.*;
import static com.bestgearsetup.ui.Controls.*;
import static com.bestgearsetup.data.Game.titleCase;
import static com.bestgearsetup.ui.PanelParts.*;

/**
 * Editor for gear rules: locks, excluded items, excluded prayers and spells, and items marked as owned by hand. Each
 * is a card listing the current rules above a search for adding another; prayers are a grid of the prayer book.
 */
class ConstraintsPanel extends JPanel {

private static final int LIMIT=8;
/** Each card's words, by its key. */
private static final JsonObject CARDS=Names.load("/com/bestgearsetup/rule-cards.json");
private static final Color OWNED_COLOR=new Color(0x6BD56B);
/** An inventory item icon's size. */
private static final Dimension ICON_SIZE=new Dimension(36,32);

private final BestGearSetupPlugin plugin;
/** Null in tests, which show the rules without icons. */
private final ItemManager images;
private final SpriteCache sprites;
private final JComboBox<String> slots=new JComboBox<>();
private final Card locks, exclusions, forced, blocked, owned;
private final SidebarSection prayers, spellbooks;
private final JCheckBox allBooks=new JCheckBox("Exclude all spellbooks");
private final Map<String,JCheckBox> books=new LinkedHashMap<>();
/** Each card's heading counts its rules; the total marks the Rules button. */
final SidebarSection.Accordion accordion=new SidebarSection.Accordion(true);
private final JPanel grid=new JPanel(new GridLayout(0,5,2,2));
/** Excluded names that aren't in the prayer book, such as one typed in an earlier version. */
private final JPanel unknown=new JPanel();

ConstraintsPanel(BestGearSetupPlugin plugin,ItemManager images,SpriteCache sprites){
	this.plugin=plugin;
	this.images=images;
	this.sprites=sprites;
	column(this);
	add(left(accordion.expandCollapseAll("gear")));

	locks=new Card("locks");
	slots.setName("lockSlot");
	slots.setToolTipText("Slot to search");
	slots.addItem("Any slot");
	for(Slot slot : Slot.values()) slots.addItem(slot.getDisplayName());
	slots.addActionListener(e -> locks.suggest());
	field(slots);
	locks.section.getContent().add(padded(slots,0,4));
	locks.addSearch(() -> suggestItems(locks,Set.of()));

	exclusions=new Card("exclusions");
	exclusions.addSearch(() -> suggestItems(exclusions,plugin.getExcluded()));

	prayers=accordion.create("excludedPrayers","Excluded prayers");
	add(left(prayers));
	var body=prayers.getContent();
	body.add(hint("Click a prayer to exclude or allow it."));
	grid.setOpaque(false);
	body.add(transparent(grid));
	var all=clearPanel(new GridLayout(1,2,4,0));
	all.setBorder(new EmptyBorder(4,0,4,0));
	all.add(allButton("excludeAllPrayers","Exclude all",String.join(",",PrayerBook.SPRITES.keySet())));
	all.add(allButton("allowAllPrayers","Allow all",""));
	body.add(transparent(all));
	clearColumn(unknown);
	body.add(transparent(unknown));

	spellbooks=accordion.create(Options.EXCLUDED_SPELLBOOKS_KEY,"Excluded spellbooks");
	add(left(spellbooks));
	allBooks.setName("excludeAllSpellbooks");
	bookToggle(allBooks,"Toggle all spellbooks without changing individual spell rules",
		on -> plugin.setConfig(Options.EXCLUDED_SPELLBOOKS_KEY,on ? String.join(",",Options.SPELLBOOKS) : ""));
	for(String book : Options.SPELLBOOKS){
		var toggle=new JCheckBox(titleCase(book));
		bookToggle(toggle,"Exclude "+toggle.getText()+" spells",on -> plugin.setSpellbookExcluded(book,on));
		books.put(book,toggle);
	}

	forced=new Card("forcedSpells");
	forced.addSearch(() -> suggestSpells(forced,plugin.getSpellFilter().getForced(),SpellRule.FORCE));

	blocked=new Card("blockedSpells");
	blocked.addSearch(() -> suggestSpells(blocked,plugin.getSpellFilter().getBlocked(),SpellRule.BLOCK));

	owned=new Card("extraOwnedItems");
	owned.addSearch(() -> suggestItems(owned,plugin.getOwnedItems().getManual()));

	var more=caption(html("Persistent preferences (equipment, styles, experience and fill slots) are in "
		+ "<b>Settings</b>."));
	more.setBorder(new EmptyBorder(2,2,0,0));
	add(left(more));
}

private void bookToggle(JCheckBox box,String tip,Consumer<Boolean> save){
	smallCheckBox(box);
	box.setToolTipText(tip);
	box.addActionListener(e -> save.accept(box.isSelected()));
	spellbooks.getContent().add(transparent(box));
}

/** Limit the lock search to a slot (null for any) and put the cursor in it. */
void startLockSearch(Slot slot){
	locks.section.setExpanded(true);
	slots.setSelectedIndex(slot==null ? 0 : slot.ordinal()+1);
	locks.search.setText("");
	locks.search.requestFocusInWindow();
}

/** Rebuild from the plugin's current state (after data load or config change). */
void refresh(){
	var data=plugin.getGameData();
	rebuildLocks(data);
	listItems(exclusions,data,plugin.getExcluded());
	var excludedBooks=plugin.getExcludedSpellbooks();
	allBooks.setSelected(excludedBooks.containsAll(Options.SPELLBOOKS));
	books.forEach((book,toggle) -> toggle.setSelected(excludedBooks.contains(book)));
	spellbooks.setSummary(excludedBooks);
	rebuildSpells(plugin.getSpellFilter());
	rebuildPrayers();
	refreshOwned();
}

/** Rebuild the owned list after the manual list changed. */
void refreshOwned(){
	listItems(owned,plugin.getGameData(),plugin.getOwnedItems().getManual());
}

private void rebuildLocks(Game data){
	locks.list.removeAll();
	var current=plugin.getLocks();
	current.forEach((slot,lock) -> {
		var slotName=slot.getDisplayName();
		var icon=itemIcon(lock.getKind()==Lock.Kind.ITEM ? lock.getItemId() : null,slot);
		locks.list.add(ruleRow(icon,lockLabel(data,slot,lock),slotName,"Unlock "+slotName,
			() -> plugin.setLock(slot,null)));
	});
	locks.finish(current.entrySet(),plugin::clearLocks);
}

/** What the lock list calls a lock: "Keep empty", "Always fill", or the locked item's name. */
private static String lockLabel(Game data,Slot slot,Lock lock){
	switch(lock.getKind()){
		case EMPTY: return "Keep empty";
		case FILL: return "Always fill";
		default: return name(data==null ? null : data.getItem(slot,lock.getItemId()),lock.getItemId());
	}
}

/** The item's name, or its id while the game data doesn't have it. */
private static String name(Gear item,int id){return item==null ? "Item "+id : titleCase(item.getName());}

/** Both item lists show gear by slot. Only exclusions can also contain boosts. */
private void listItems(Card card,Game data,Set<Integer> ids){
	boolean manual=card==owned;
	card.list.removeAll();
	for(int id : ids){
		var item=data==null ? null : data.findItem(id);
		var name=name(item,id);
		var detail=item==null ? null : item.getSlot().getDisplayName();
		if(!manual && item==null){
			var boost=data==null ? null : data.findPotion(id);
			var antifire=Antifire.of(id);
			if(boost!=null || antifire!=null){
				name=boost==null ? antifire.toString() : titleCase(boost.getName());
				detail="Boost";
			}
		}
		card.list.add(ruleRow(itemIcon(id,null),name,detail,manual ? "Unmark "+name : "Use "+name+" again",
			manual ? () -> plugin.setManualOwned(id,false) : () -> plugin.setExcluded(id,false)));
	}
	card.finish(ids,manual ? null : plugin::clearExclusions);
}

/** The prayer book with excluded prayers dimmed and outlined, then any other excluded names. */
private void rebuildPrayers(){
	var excluded=plugin.getExcludedPrayers();
	grid.removeAll();
	PrayerBook.SPRITES.forEach((name,sprite) -> grid.add(prayerToggle(name,sprite,excluded.contains(name))));
	unknown.removeAll();
	for(String name : excluded)
		if(!PrayerBook.SPRITES.containsKey(name))
			unknown.add(ruleRow(iconLabel(ICON_SIZE),titleCase(name),"not a prayer","Remove "+titleCase(name),
				() -> plugin.setPrayerExcluded(name,false)));
	prayers.setSummary(excluded);
	prayers.revalidate();
	prayers.repaint();
}

private JButton allButton(String name,String text,String value){
	var button=button(text,null,() -> plugin.setConfig(Options.EXCLUDED_PRAYERS_KEY,value));
	button.setName(name);
	ghost(button);
	return button;
}

/**
 * One prayer's square: dimmed and outlined red while excluded. It changes on the press, before the setting is
 * saved and the search reruns, and lights up under the cursor so the click area is clear.
 */
private JLabel prayerToggle(String name,int sprite,boolean excludedNow){
	var title=titleCase(name);
	var toggle=iconLabel(new Dimension(34,34));
	toggle.setName("prayer:"+name);
	toggle.setOpaque(true);
	toggle.setBackground(WELL);
	hand(toggle);
	boolean[] excluded={excludedNow};
	Runnable show=() -> {
		toggle.setBorder(excluded[0] ? BorderFactory.createLineBorder(ERROR_COLOR,2) : new EmptyBorder(2,2,2,2));
		toggle.setToolTipText(excluded[0] ? title+" excluded: click to allow"
			: title+" (level "+PrayerBook.LEVELS.get(name)+"): click to exclude");
		toggle.getAccessibleContext().setAccessibleName((excluded[0] ? "Allow " : "Exclude ")+title);
		showSprite(icon -> toggle.setIcon(excluded[0]
			? new ImageIcon(ImageUtil.alphaOffset(icon.getImage(),0.3f)) : icon),sprite);
	};
	show.run();
	toggle.addMouseListener(new MouseAdapter(){
		@Override public void mousePressed(MouseEvent e){
			if(!SwingUtilities.isLeftMouseButton(e)) return;
			excluded[0]=!excluded[0];
			show.run();
			plugin.setPrayerExcluded(name,excluded[0]);
		}
	});
	hover(toggle,() -> Theme.color("rowHover"),() -> Theme.color("well"));
	return toggle;
}

/** Rebuild the blocked and forced cards from the current spell rules. */
private void rebuildSpells(SpellFilter filter){
	var known=new LinkedHashMap<String,Spell>();
	if(!filter.isEmpty())
		for(var spell : plugin.getCombatSpells()) known.putIfAbsent(spell.getLowerName(),spell);
	listSpells(blocked,filter.getBlocked(),known,plugin::clearBlockedSpells);
	listSpells(forced,filter.getForced(),known,plugin::clearForcedSpells);
}

/** List a card's spells in combat spell list order, leaving stale names in stored order. */
private void listSpells(Card card,Set<String> names,Map<String,Spell> known,Runnable clear){
	card.list.removeAll();
	var ordered=new LinkedHashSet<>(known.keySet());
	ordered.retainAll(names);
	ordered.addAll(names);
	for(String name : ordered) card.list.add(spellRow(name,known.get(name)));
	card.finish(names,clear);
}

/** A spell rule shows its level and spellbook, or flags a stale name. */
private JPanel spellRow(String name,Spell spell){
	var title=titleCase(name);
	var detail=spell!=null ? spellDetail(spell) : name.equals("mark of darkness") ? "Arceuus support spell"
		: "not in game data";
	var icon=iconLabel(ICON_SIZE);
	showSprite(icon::setIcon,BestGearSetupPlugin.spellSprite(name));
	return ruleRow(icon,title,detail,"Remove "+title,() -> plugin.setSpellRule(name,SpellRule.ALLOW));
}

/** Show a spell's unlock level and spellbook, with fallbacks for incomplete game data. */
private static String spellDetail(Spell spell){
	var book=spell.getSpellbook();
	var label=book==null ? "unknown spellbook" : titleCase(book);
	return spell.getLevel()>0 ? "lvl "+spell.getLevel()+", "+label : label;
}

/** Locks, exclusions and manual ownership share a gear search. Ask for enough to skip existing rules. */
private void suggestItems(Card card,Set<Integer> listed){
	var data=plugin.getGameData();
	if(data==null) return;
	boolean locking=card==locks;
	var current=locking ? plugin.getLocks() : Collections.<Slot,Lock>emptyMap();
	int slot=locking ? slots.getSelectedIndex() : 0;
	var only=slot<=0 ? null : Slot.values()[slot-1];
	int remaining=LIMIT;
	for(var item : data.searchItems(card.search.getText(),LIMIT+current.size()+listed.size(),only)){
		int id=item.getId();
		if(listed.contains(id)) continue;
		var where=item.getSlot();
		Lock lock=current.get(where);
		if(lock!=null && lock.getKind()==Lock.Kind.ITEM && lock.getItemId()==id) continue;
		var name=titleCase(item.getName());
		var label=card==owned || only!=null ? name : name+" ("+where.getDisplayName()+")";
		String tip=card==owned ? "Mark as owned" : !locking ? "Exclude "+name
			: lock==null ? "Lock to "+name : "Replaces lock: "+lockLabel(data,where,lock);
		var row=suggestion(card,label,plugin.owns(item) ? OWNED_COLOR : Color.WHITE,tip,
			locking ? () -> plugin.lockItem(item) : card==owned ? () -> plugin.setManualOwned(id,true)
				: () -> plugin.setExcluded(id,true));
		if(images!=null) images.getImage(id).addTo(row);
		if(--remaining==0) break;
	}
}

/** Like the item searches: nothing until the user types, then name-prefix matches before the rest. */
private void suggestSpells(Card card,Set<String> existing,SpellRule rule){
	var query=card.search.getText().trim().toLowerCase(Locale.ROOT);
	plugin.getCombatSpells().stream()
		.filter(spell -> !existing.contains(spell.getLowerName()) && spell.getLowerName().contains(query))
		.sorted(Comparator.comparing((Spell spell) -> !spell.getLowerName().startsWith(query)))
		.limit(LIMIT).forEach(spell -> {
			var name=titleCase(spell.getName());
			var row=suggestion(card,name+" ("+spellDetail(spell)+")",Color.WHITE,
				(rule==SpellRule.BLOCK ? "Exclude " : "Allow ")+name,
				() -> plugin.setSpellRule(spell.getLowerName(),rule));
			showSprite(row::setIcon,BestGearSetupPlugin.spellSprite(spell.getName()));
		});
}

/** A row in the card's matches that adds a rule, then refreshes the matches and returns to the search. */
private static JButton suggestion(Card card,String text,Color color,String tooltip,Runnable add){
	var row=button(text,tooltip,() -> {
		add.run();
		card.suggest();
		card.search.requestFocusInWindow();
	});
	SidebarControls.listRow(row);
	row.setFont(plain(FontManager.getRunescapeSmallFont()));
	row.setForeground(color);
	row.setBorder(new EmptyBorder(1,4,1,6));
	row.setIconTextGap(6);
	hand(row);
	card.matches.add(left(row));
	return row;
}

/** One rule: its icon, name and slot in a recessed tile, with a button that removes it. */
private static JPanel ruleRow(JLabel icon,String name,String detail,String removeTip,Runnable onRemove){
	var row=new JPanel(new BorderLayout(6,0));
	row.setBackground(WELL);
	row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(OUTLINE),
		new EmptyBorder(1,2,1,2)));
	row.add(icon,BorderLayout.WEST);

	var text=clearPanel(new GridLayout(0,1));
	text.add(small(name,Color.WHITE));
	if(detail!=null) text.add(caption(detail));
	text.setToolTipText(detail==null ? name : name+" ("+detail+")");
	row.add(text);

	var remove=button("×",removeTip,onRemove);
	ghost(remove);
	remove.setForeground(ERROR_COLOR);
	remove.setHorizontalAlignment(SwingConstants.CENTER);
	remove.setMargin(new Insets(0,6,0,6));
	remove.getAccessibleContext().setAccessibleName(removeTip);
	hand(remove);
	row.add(remove,BorderLayout.EAST);

	return padded(row,0,4);
}

/** A gear icon, or the empty slot's sprite for locks that keep a slot empty or filled. */
private JLabel itemIcon(Integer id,Slot slot){
	var label=iconLabel(ICON_SIZE);
	if(id==null) showSprite(label::setIcon,EquipmentGrid.placeholderSprite(slot));
	else if(images!=null) images.getImage(id).addTo(label);
	return label;
}

/** Show the sprite now if it is loaded, or once it has loaded. */
private void showSprite(Consumer<ImageIcon> setIcon,int sprite){
	if(sprites==null || sprite<0) return;
	var image=sprites.get(sprite,() -> showSprite(setIcon,sprite));
	if(image!=null) setIcon.accept(new ImageIcon(image));
}

private static JLabel iconLabel(Dimension size){
	var label=new JLabel("",SwingConstants.CENTER);
	label.setPreferredSize(size);
	return label;
}

private static JLabel hint(String text){
	// The wrap width inside a card, whose padding leaves less room than the sidebar's full width.
	return note(html(text,140),0,6);
}

private static JLabel note(String text,int top,int bottom){
	var label=caption(text);
	label.setBorder(new EmptyBorder(top,0,bottom,0));
	return label;
}

/** A card listing the current rules of one kind above a search for adding another. */
private final class Card {
	private final SidebarSection section;
	private final JPanel list=new JPanel(), matches=new JPanel();
	private final IconTextField search=new IconTextField();
	/** The card's words from {@link #CARDS}. */
	private final JsonObject words;
	/** Adds a suggestion for each match of the search's text. */
	private Runnable populate;

	private Card(String key){
		words=CARDS.getAsJsonObject(key);
		section=accordion.create(key,word("title"));
		if(words.has("tip")) section.setToolTip(word("tip"));
		add(left(section));
		clearColumn(list);
		var body=section.getContent();
		body.add(hint(word("hint")));
		body.add(transparent(list));
		body.add(transparent(note(word("caption"),4,2)));
	}

	private String word(String name){return words.get(name).getAsString();}

	/** The search below the card's rules, named after its "search" word; Escape clears it. */
	private void addSearch(Runnable populate){
		this.populate=populate;
		var name=word("search");
		search.setName(name+"Search");
		Controls.search(search,0,word("placeholder"),this::suggest);
		search.setToolTipText(word("tooltip"));
		search.addKeyListener(new KeyAdapter(){
			@Override public void keyPressed(KeyEvent e){
				if(e.getKeyCode()==KeyEvent.VK_ESCAPE) search.setText("");
			}
		});
		var body=section.getContent();
		body.add(transparent(search));
		matches.setName(name+"Suggestions");
		matches.setLayout(new BoxLayout(matches,BoxLayout.Y_AXIS));
		matches.setBackground(WELL);
		body.add(transparent(matches));
	}

	/** Show the matches for the search's text. */
	private void suggest(){
		matches.removeAll();
		if(!search.getText().trim().isEmpty()) populate.run();
		SidebarControls.outlineList(matches);
		redraw(matches);
	}

	/**
	 * Count the listed rules in the header. An empty list says so; a list of several rules ends with a button
	 * that clears them all.
	 */
	private void finish(Collection<?> rules,Runnable clear){
		int count=rules.size();
		if(count==0){
			var none=small(word("empty"),DISABLED_TEXT);
			none.setBorder(new EmptyBorder(0,0,4,0));
			list.add(transparent(none));
		} else if(clear!=null && count>1){
			var button=button(word("clear"),null,clear);
			ghost(button);
			button.setHorizontalAlignment(SwingConstants.RIGHT);
			list.add(transparent(button));
		}
		redraw(list);
		section.setSummary(rules);
		suggest();
	}
}
}
