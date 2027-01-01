package com.bestgearsetup.bank;

import com.bestgearsetup.supplies.*;
import com.bestgearsetup.account.BoostAccess;
import com.bestgearsetup.account.PotionStorageReader;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import java.awt.Rectangle;
import java.util.*;
import java.util.function.Function;
import javax.inject.*;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.vars.InputType;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.*;
import net.runelite.client.game.*;
import net.runelite.client.plugins.bank.BankSearch;
import net.runelite.client.plugins.banktags.BankTagsPlugin;
import static com.bestgearsetup.supplies.Supplies.*;
import static net.runelite.api.gameval.ItemID.*;

/** Temporary equipment tab; never changes the bank's item slots or opens a search input. */
@Singleton
@RequiredArgsConstructor(onConstructor_=@Inject)
public class BankView {

// Equipment silhouette on the bank's eight-column grid, matching the sidebar.
private static final int[] CELLS={1,8,9,10,16,17,18,25,32,33,34};
// Loaded ammunition flanks the legs. Pouch runes and pre-pots sit above the first extras cell.
private static final int EXTRAS=64, ROW=36;
private static final int GEAR=0, SPELL=1, BOOST=2, RESTORE=3, ANTI=4, FOOD=5, BREW=6;
private final Client client;
private final ItemManager itemManager;
private final BankSearch bankSearch;
private final EventBus eventBus;
private final ClientThread clientThread;
private final PotionStorageReader potionStorageReader;
/** Spare bank slots showing potion-storage entries, with the potion-store action target. */
private final Map<Widget, PotionStorageReader.PotionEntry> potionCopies=new IdentityHashMap<>();
private final Map<Widget, Integer> potionVialCopies=new IdentityHashMap<>();
private volatile Layout selection=new Layout();
/** Layout cells nothing in the bank fills (an item not owned, or held elsewhere), with the item each is for. */
private volatile Map<Integer,Integer> missing=Collections.emptyMap();
private final Map<Widget,int[]> dragSettings=new IdentityHashMap<>();
/** Spare bank slots showing a repeated entry, with the real stack each repeats. */
private final Map<Widget,Widget> copies=new IdentityHashMap<>();
@Getter private boolean active;
/** The layout was showing when the bank last closed, so it opens again with the bank. */
private boolean reopen;

/**
 * Publish a selection from the sidebar; the bank reads one immutable snapshot per rebuild. Each item's ids are in
 * the order they may take its cell; a trip's restores, cure and food follow the boosts, whose bottles already
 * have their boost's cell.
 */
public void setSelection(Setup setup,List<Potion> potions,Function<Gear,List<Integer>> itemIds,
	List<Supply> supplies){selection=layoutFor(setup,potions,itemIds,supplies);}

/**
 * An extension's selection: the worn setup and its inventory by slot, each empty or its group (gear 0, spell
 * item 1, boost 2, prayer restore 3, cure or antifire 4, food 5) and its ids, its own first. A slot holding an
 * earlier slot's item repeats it. Preparation cells use spell for pouch runes and boost for pre-pots.
 */
public void setSelection(Setup setup,Function<Gear,List<Integer>> itemIds,List<List<Integer>> inventory,
	List<List<Integer>> preparation){
	Layout layout=layoutFor(setup,List.of(),itemIds,List.of());
	for(int slot=0; slot<Math.min(inventory.size(),INVENTORY_SLOTS); slot++){
		var cell=inventory.get(slot);
		if(cell.size()>1 && cell.get(0)>=GEAR && cell.get(0)<=FOOD)
			layout.addOrRepeat(cell.subList(1,cell.size()),inventoryCell(slot),cell.get(0));
	}
	for(var cell : preparation)
		if(cell.size()>1) layout.prepare(cell.subList(1,cell.size()),cell.get(0));
	selection=layout;
}

public static Map<Integer,Integer> cellsFor(Setup setup,List<Potion> potions,List<Supply> supplies){
	return Collections.unmodifiableMap(layoutFor(setup,potions,BankView::itemIds,supplies).cells);
}

static Layout layoutFor(Setup setup,List<Potion> potions,Function<Gear,List<Integer>> itemIds,
	List<Supply> supplies){
	var layout=new Layout();
	if(setup==null) return layout;
	var loadout=setup.getLoadout();
	for(Slot slot : Slot.values())
		addItem(layout,itemIds,loadout.get(slot),CELLS[slot.ordinal()]);
	addItem(layout,itemIds,loadout.getLoadedAmmo(),loadout.get(Slot.AMMO)==null ? 10 : 24);
	// The inventory is packed in the slots Supplies.usedSlots counts: the spec switch, the rune pouch
	// and runes beyond its three, each bottle, then food.
	var special=setup.getSpecial();
	if(special!=null && special.isSwitch(loadout)){
		for(var item : switches(setup)) layout.carry(itemIds.apply(item),1,GEAR);
		addItem(layout,itemIds,special.getLoadedAmmo(),26);
	}
	var spellItems=Runes.required(setup);
	if(spellItems.stream().anyMatch(id -> id!=BOOK_OF_THE_DEAD))
		layout.carry(Runes.POUCHES,1,SPELL);
	for(int id : spellItems){
		var ids=new ArrayList<>(Runes.substitutes(id));
		ids.add(0,id);
		if(id==BOOK_OF_THE_DEAD || !layout.prepare(ids,SPELL))
			layout.carry(ids,1,SPELL);
	}
	for(Potion potion : potions){
		// Raid supplies are handed out inside the raid, never withdrawn.
		if(potion.isRaidSupply()) continue;
		// Each dose of the potion, then its divine version and potions giving the same boost; as many
		// bottles as the trip needs. A boost without a carried bottle is taken before leaving.
		var ids=new ArrayList<>(BoostAccess.itemIds(potion));
		int count=supplies.stream().filter(s -> s.getIds().get(0)==potion.getId())
			.mapToInt(Supply::getCount).findFirst().orElse(0);
		if(count>0) layout.carry(ids,count,BOOST);
		else layout.prepare(ids,BOOST);
	}
	// A food's other owned foods only fill its cell when it's missing, otherwise they share the food block.
	for(var supply : supplies){
		var ids=supply.getIds();
		int id=ids.get(0);
		if(!layout.cells.containsKey(id))
			layout.carry(ids,supply.getCount(),isFood(id) || ids.contains(_4DOSEPOTIONOFSARADOMIN)
				? FOOD : ids.contains(_4DOSEPRAYERRESTORE) ? RESTORE : ANTI);
	}
	return layout;
}

/** The bank cell of inventory slot {@code slot} (4 columns right of the silhouette); past 28, the extra rows. */
static int inventoryCell(int slot){
	return slot<INVENTORY_SLOTS ? slot/4*8+4+slot%4
		: EXTRAS+slot-INVENTORY_SLOTS;
}

private static void addItem(Layout layout,Function<Gear,List<Integer>> itemIds,Gear item,int cell){
	if(item!=null) layout.add(itemIds.apply(item),cell,GEAR);
}

/** The item, then its equivalent charge states. */
public static List<Integer> itemIds(Gear item){
	var ids=new ArrayList<>(item.getOwnershipVariants());
	ids.add(0,item.getId());
	return ids;
}

/**
 * Each matching item's cell, extras group (gear, spell, boost and so on) and rank, and the items that take their
 * cell ahead of any alternative. Built once in {@link #layoutFor}, then only read.
 */
static final class Layout {
	// Rank follows insertion order, a cell's own item before its alternatives.
	private final Map<Integer,Integer> cells=new HashMap<>(), groups=new HashMap<>(), ranks=new HashMap<>(),
		// Repeated inventory cells in order, e.g. the trip's second bottle.
		repeats=new LinkedHashMap<>();
	private final Set<Integer> primary=new HashSet<>();

	private int runes, prepots, slot;

	/** A boost also carried in the inventory repeats its stack here without taking another slot. */
	private boolean prepare(List<Integer> ids,int group){
		int cell;
		if(group==SPELL && runes<3) cell=40+runes++;
		else if(group==BOOST && prepots<6){
			cell=48+prepots/3*8+prepots%3;
			prepots++;
		} else
			return false;
		addOrRepeat(ids,cell,group);
		return true;
	}

	private void addOrRepeat(List<Integer> ids,int cell,int group){
		Integer first=cells.get(ids.get(0));
		if(first==null) add(ids,cell,group);
		else repeats.put(cell,first);
	}

	/** Carry this stack in the next free slot, showing copies only within the 28. */
	private void carry(List<Integer> ids,int count,int group){
		int cell=inventoryCell(slot);
		add(ids,cell,group);
		for(int i=1; i<count && slot+i<INVENTORY_SLOTS; i++)
			repeats.put(inventoryCell(slot+i),cell);
		slot+=count;
	}

	/** The first id is the cell's own item; the rest (variants, doses, substitutes) only fill it in its absence. */
	private void add(List<Integer> ids,int cell,int group){
		// Brews arrive as food but their spare doses get a row below the other foods.
		if(group==FOOD && ids.contains(_4DOSEPOTIONOFSARADOMIN)) group=BREW;
		for(int id : ids){
			if(cells.putIfAbsent(id,cell)!=null) continue;
			groups.put(id,group);
			ranks.put(id,ranks.size());
			if(id==ids.get(0)) primary.add(id);
		}
	}

}

/** Whether the potion store is open; it must be closed by the player before the layout can show. */
// Tab 15 is the potion store.
boolean isPotionStoreOpen(){return client.getVarbitValue(VarbitID.BANK_CURRENTTAB)==15;}

/** Client thread: switch from any bank tab/search into a temporary equipment tab. */
boolean show(){
	Widget bank=items();
	// The store is closed server-side by its button; plugins may not click it, and leaving it open behind
	// the layout would stop deposits working (as in Bank Tags).
	if(bank==null || bank.isHidden() || isPotionStoreOpen() || bank.getOnInvTransmitListener()==null
		|| !hasSelection()) return false;
	clear();
	client.setVarbit(VarbitID.BANK_CURRENTTAB,0);
	// Announce a search toggle so Bank Tags and Quest Helper release their tabs without opening search.
	eventBus.post(new ScriptPreFired(ScriptID.BANKMAIN_SEARCH_TOGGLE));
	active=true;
	bank.setScrollY(0);
	client.setVarcIntValue(VarClientID.BANK_SCROLLPOS,0);
	bankSearch.reset(true);
	return true;
}

/** Client thread: update an existing setup search, without replacing the user's own search. */
public void refreshSelection(){
	if(!hasSelection()) clear();
	else if(active) bankSearch.layoutBank();
}

/** Client thread: release our view and restore normal bank search and dragging. */
public void clear(){
	boolean reset=active;
	deactivate();
	if(reset) bankSearch.layoutBank();
}

boolean hasSelection(){return !selection.cells.isEmpty();}

// Run after the other bank views so this temporary tab owns its results while selected.
@Subscribe(priority=-1)
public void onScriptCallbackEvent(ScriptCallbackEvent event){
	if(!active || items()==null) return;
	String name=event.getEventName();
	if("bankSearchFilter".equals(name)){
		var ints=client.getIntStack();
		int size=client.getIntStackSize();
		// Placeholders match through their canonical item, so a withdrawn item keeps its cell.
		ints[size-2]=key(selection,ints[size-1])!=null ? 1 : 0;
	} else if("bankBuildTab".equals(name) || "getSearchingTagTab".equals(name)){
		client.getIntStack()[client.getIntStackSize()-1]=1;
	}
}

/** The layout id this bank item matches, directly or through its canonical item; null when none. */
private Integer key(Layout layout,int id){
	if(id<=0) return null;
	if(layout.cells.containsKey(id)) return id;
	int canonical=itemManager.canonicalize(id);
	return layout.cells.containsKey(canonical) ? canonical : null;
}

@Subscribe(priority=-1)
public void onScriptPreFired(ScriptPreFired event){
	int script=event.getScriptId();
	if(script==ScriptID.BANKMAIN_SEARCH_TOGGLE){
		// Let a normal search open on its first click, without rebuilding inside the script VM.
		deactivate();
	} else if(script==ScriptID.BANKMAIN_BUILD){
		restoreDragging();
		if(client.getVarbitValue(VarbitID.BANK_CURRENTTAB)!=0
			|| client.getVarcIntValue(VarClientID.MESLAYERMODE)==InputType.SEARCH.getType())
			active=false;
	} else if(script==ScriptID.BANKMAIN_FINISHBUILDING && active){
		int height=arrangeItems();
		// Finishbuilding receives the scroll height as int13 (nine from the end).
		if(height>=0) client.getIntStack()[client.getIntStackSize()-9]=height;
	}
}

@Subscribe(priority=-1)
public void onScriptPostFired(ScriptPostFired event){
	if(event.getScriptId()!=ScriptID.BANKMAIN_FINISHBUILDING || !active) return;
	Widget title=client.getWidget(InterfaceID.Bankmain.TITLE);
	if(title!=null) title.setText("Best Gear Setup - equipment layout");
}

private int arrangeItems(){
	Widget bank=items();
	var children=bank==null ? null : bank.getChildren();
	if(children==null) return -1;
	var layout=selection;
	var matches=new IdentityHashMap<Widget,Integer>();
	for(Widget item : children){
		if(item==null || item.isSelfHidden()) continue;
		Integer key=key(layout,item.getItemId());
		// This also hides the tab headings/separators in the bank's scroll container.
		if(key==null) item.setHidden(true);
		else matches.put(item,key);
	}
	// Each cell's own item claims it first; the best-ranked alternative fills it in its absence (the
	// highest dose, the first substitute) and the rest join the extra rows in rank order. Placeholders
	// (quantity 0) come after every real item and only fill a cell nothing withdrawable can, except a
	// spell rune's own placeholder: the bank can't see a rune pouch, so it counts as owning the rune
	// and keeps its cell ahead of combination runes.
	var ordered=new ArrayList<>(matches.keySet());
	ordered.sort(Comparator.comparing((Widget w) -> isPlaceholder(w)
			&& !(layout.groups.get(matches.get(w))==SPELL && layout.primary.contains(matches.get(w))))
		.thenComparing(w -> !layout.primary.contains(matches.get(w)))
		.thenComparingInt(w -> layout.ranks.get(matches.get(w)))
		.thenComparingInt(Widget::getOriginalY).thenComparingInt(Widget::getOriginalX));
	var extras=new ArrayList<List<Widget>>();
	for(int group=GEAR; group<=BREW; group++) extras.add(new ArrayList<>());
	var placed=new HashMap<Integer,Widget>();
	int lastCell=layout.prepots>3 ? 56 : 55;
	for(Widget item : ordered){
		int key=matches.get(item), cell=layout.cells.get(key);
		if(placed.putIfAbsent(cell,item)==null){
			place(item,cell);
			lastCell=Math.max(lastCell,cell);
		} else if(isPlaceholder(item)){
			// A spare placeholder (e.g. another dose) would only clutter the extra rows.
			item.setHidden(true);
		} else {
			extras.get(layout.groups.get(key)).add(item);
		}
	}
	var empty=new HashMap<Integer,Integer>();
	for(int id : layout.primary){
		int cell=layout.cells.get(id);
		if(!placed.containsKey(cell)){
			empty.put(cell,id);
			lastCell=Math.max(lastCell,cell);
		}
	}
	// Items not in the bank but available in potion storage: place a clickable proxy that redirects to the potion store.
	var itemsForCells = new HashMap<Integer, List<Integer>>();
	for (var e : layout.cells.entrySet()) {
		itemsForCells.computeIfAbsent(e.getValue(), k -> new ArrayList<>()).add(e.getKey());
	}
	var itemsContainer=client.getItemContainer(InventoryID.BANK);
	var sparesForPotions=Arrays.stream(children).skip(itemsContainer==null ? children.length : itemsContainer.size())
		.takeWhile(w -> w!=null && w.getOriginalHeight()==BankTagsPlugin.BANK_ITEM_HEIGHT).iterator();
	for (var it = empty.entrySet().iterator(); it.hasNext();) {
		var miss = it.next();
		int cell = miss.getKey();
		List<Integer> candidates = itemsForCells.getOrDefault(cell, Collections.singletonList(miss.getValue()));
		candidates.sort(Comparator.comparingInt(id -> layout.ranks.getOrDefault(id, Integer.MAX_VALUE)));
		boolean placedPotion = false;
		for (int candidate : candidates) {
			PotionStorageReader.PotionEntry potion = potionStorageReader.findPotion(candidate);
			if (potion != null && sparesForPotions.hasNext()) {
				Widget copy = copyPotion(sparesForPotions.next(), potion, candidate);
				place(copy, cell);
				placed.put(cell, copy);
				placedPotion = true;
				break;
			}
			if (candidate == VIAL_EMPTY) {
				int vialsIdx = potionStorageReader.getVialsChildIdx();
				if (vialsIdx >= 0 && sparesForPotions.hasNext()) {
					Widget copy = sparesForPotions.next();
					copy.setOriginalWidth(36);
					copy.setOriginalHeight(32);
					copy.setItemId(VIAL_EMPTY);
					copy.setItemQuantity(1);
					copy.setItemQuantityMode(1);
					copy.setName("<col=ff9040>Vial");
					copy.clearActions();
					copy.setAction(0, "Withdraw-1");
					copy.setAction(1, "Withdraw-5");
					copy.setAction(2, "Withdraw-10");
					copy.setAction(3, "Withdraw-X");
					copy.setAction(4, "Withdraw-All");
					potionVialCopies.put(copy, vialsIdx);
					copy.setHidden(false);
					place(copy, cell);
					placed.put(cell, copy);
					placedPotion = true;
					break;
				}
			}
		}
		if (placedPotion) {
			it.remove();
		}
	}
	missing=empty;
	// Like Bank Tags layouts, repeat real stacks only in unused bank slots before the tab headings.
	// The game builds their menus and a click points back to the real stack.
	var items=itemsContainer;
	var spares=sparesForPotions;
	// Keep packed karambwans in the food row even when there's only one spare bank slot.
	int cooked=TBWT_COOKED_KARAMBWAN;
	var combo=placed.get(layout.cells.get(cooked));
	if(combo!=null && combo.getItemId()==cooked && !isPlaceholder(combo) && spares.hasNext())
		extras.get(FOOD).add(copy(spares.next(),combo));
	for(var repeat : layout.repeats.entrySet()){
		var source=placed.get(repeat.getValue());
		if(source!=null && !isPlaceholder(source) && spares.hasNext())
			place(copy(spares.next(),source),repeat.getKey());
	}
	// Alternatives start below the inventory, any second pre-pot row and any overflow from long trips.
	int rows=lastCell/8+1, start=Math.max(EXTRAS/8,rows);
	int left=extraRows(extras,matches,start,0,3,BOOST,ANTI);
	int right=extraRows(extras,matches,start,4,4,RESTORE,FOOD,BREW);
	int end=extraRows(extras,matches,Math.max(left,right),0,8,GEAR,SPELL);
	bank.setScrollHeight((end>start ? end : rows)*ROW);
	bank.setScrollY(Math.max(0,Math.min(bank.getScrollY(),bank.getScrollHeight()-bank.getHeight())));
	client.setVarcIntValue(VarClientID.BANK_SCROLLPOS,bank.getScrollY());
	return bank.getScrollHeight();
}

/** Stack the two sides independently. Each potion family starts a fresh row, highest dose first. */
private int extraRows(List<List<Widget>> extras,Map<Widget,Integer> matches,int top,int column,int width,int... groups){
	for(int group : groups){
		boolean doses=group==BOOST || group==RESTORE || group==ANTI;
		int at=0, previous=-1;
		for(Widget item : extras.get(group)){
			int type=doses ? ItemVariationMapping.map(matches.get(item)) : 0;
			if(type!=previous && at%width!=0) at+=width-at%width;
			place(item,(top+at/width)*8+column+at%width);
			previous=type;
			at++;
		}
		top+=(at+width-1)/width;
	}
	return top;
}

private static int x(int cell){return 51+cell%8*48;}

private static int y(int cell){return cell/8*ROW;}

/** Client thread. The canvas bounds of each layout cell nothing in the bank fills, with the item it is for. */
public Map<Rectangle,Integer> missingCells(){
	Widget bank=itemArea();
	if(bank==null || missing.isEmpty()) return Collections.emptyMap();
	var cells=new LinkedHashMap<Rectangle,Integer>();
	Point origin=bank.getCanvasLocation();
	missing.forEach((cell,id) -> cells.put(new Rectangle(origin.getX()+x(cell),
		origin.getY()+y(cell)-bank.getScrollY(),36,32),id));
	return cells;
}

/** The bank's scrolling item area, or null while the bank is closed. */
private Widget items(){return client.getWidget(InterfaceID.Bankmain.ITEMS);}

/** Client thread. The bank's scrolling item area while the layout shows; null otherwise. */
public Widget itemArea(){
	Widget bank=items();
	return !active || bank==null || bank.isHidden() ? null : bank;
}

private Widget copy(Widget copy,Widget source){
	copy.setOriginalWidth(source.getOriginalWidth());
	copy.setItemId(source.getItemId());
	copy.setItemQuantity(source.getItemQuantity());
	copy.setItemQuantityMode(source.getItemQuantityMode());
	copy.setName(source.getName());
	copy.setOpacity(100); // Fainter than the real stack.
	copy.clearActions();
	var actions=source.getActions();
	for(int i=actions==null ? -1 : actions.length-1; i>=0; i--)
		if(actions[i]!=null) copy.setAction(i,actions[i]);
	copies.put(copy,source);
	copy.setHidden(false);
	return copy;
}

private Widget copyPotion(Widget copy, PotionStorageReader.PotionEntry potion, int requestedId){
	copy.setOriginalWidth(36);
	copy.setOriginalHeight(32);
	int displayId = potion.itemId > 0 ? potion.itemId : requestedId;
	copy.setItemId(displayId);
	copy.setItemQuantityMode(1);
	copy.setItemQuantity(Math.max(1, potion.doses / Math.max(1, potion.withdrawDoses)));
	copy.setName(itemManager.getItemComposition(displayId).getName());
	copy.clearActions();
	copy.setAction(0, "Withdraw-1");
	copy.setAction(1, "Withdraw-5");
	copy.setAction(2, "Withdraw-10");
	copy.setAction(3, "Withdraw-X");
	copy.setAction(4, "Withdraw-All");
	potionCopies.put(copy, potion);
	copy.setHidden(false);
	return copy;
}

private static boolean isPlaceholder(Widget item){return item.getItemQuantity()<=0;}

private void place(Widget item,int cell){
	// Preserve each real widget's index and withdrawal actions; only change its display position.
	// The scroll widget can be wider than its clipped viewport (e.g. stretched mode).
	// Match RuneLite's bank layout spacing: 36px items with 12px horizontal padding.
	item.setOriginalX(x(cell));
	item.setOriginalY(y(cell));
	item.revalidate();
	dragSettings.putIfAbsent(item,new int[]{item.getDragDeadZone(),item.getDragDeadTime()});
	// This is a temporary display layout, so dragging must not rearrange actual bank slots.
	item.setDragDeadZone(Integer.MAX_VALUE);
	item.setDragDeadTime(Integer.MAX_VALUE);
}

/** Leaves the layout: the bank's own tabs and searches take over. */
private void deactivate(){
	active=false;
	restoreDragging();
}

/** Restores dragging and empties the spare slots showing repeated entries. */
private void restoreDragging(){
	dragSettings.forEach((item,drag) -> {
		item.setDragDeadZone(drag[0]);
		item.setDragDeadTime(drag[1]);
	});
	dragSettings.clear();
	for(Widget copy : copies.keySet()){
		copy.setHidden(true);
		copy.setItemId(-1);
		copy.setItemQuantity(0);
		copy.clearActions();
	}
	copies.clear();
	potionCopies.clear();
	potionVialCopies.clear();
}

@Subscribe(priority=1)
public void onMenuOptionClicked(MenuOptionClicked event){
	// A repeated entry's game-built op names its spare slot; point it at the real stack, as Bank Tags does.
	if(active && event.getParam1()==InterfaceID.Bankmain.ITEMS){
		for(var copy : copies.entrySet()){
			if(copy.getKey().getIndex()!=event.getParam0()) continue;
			event.getMenuEntry().setParam0(copy.getValue().getIndex());
			return;
		}
		for(var copy : potionCopies.entrySet()){
			if(copy.getKey().getIndex()!=event.getParam0()) continue;
			PotionStorageReader.PotionEntry p = copy.getValue();
			potionStorageReader.prepareWidgets();
			var menu = event.getMenuEntry();
			menu.setParam1(InterfaceID.Bankmain.POTIONSTORE_ITEMS);
			if (event.getMenuOption() != null && event.getMenuOption().startsWith("Withdraw-")) {
				if (event.getId() > 0xffff) {
					menu.setParam0(p.dosesChildId());
					menu.setIdentifier((event.getId() >> 16) - 1);
				} else {
					menu.setParam0(p.withdrawChildId());
				}
			} else {
				menu.setParam0(p.withdrawChildId());
			}
			return;
		}
		for(var copy : potionVialCopies.entrySet()){
			if(copy.getKey().getIndex()!=event.getParam0()) continue;
			potionStorageReader.prepareWidgets();
			var menu = event.getMenuEntry();
			menu.setParam1(InterfaceID.Bankmain.POTIONSTORE_ITEMS);
			menu.setParam0(copy.getValue());
			return;
		}
	}
	String option=event.getMenuOption();
	if(option.startsWith("View tab") || option.startsWith("View tag tab")
		|| option.equals("View all items") || option.startsWith("Potion store"))
		deactivate();
}

@Subscribe public void onWidgetLoaded(WidgetLoaded event){
	if(event.getGroupId()!=InterfaceID.BANKMAIN || !reopen) return;
	// After bankmain_init, where Bank Tags opens its remembered tab; retried until the bank can take a layout.
	clientThread.invokeLater(() -> {
		Widget bank=items();
		if(bank!=null && (bank.isHidden() || bank.getOnInvTransmitListener()==null)) return false;
		if(bank!=null && reopen) show();
		return true;
	});
}

@Subscribe public void onWidgetClosed(WidgetClosed event){
	if(event.getGroupId()==InterfaceID.BANKMAIN && event.isUnload()){
		reopen=active;
		deactivate();
	}
}
}
