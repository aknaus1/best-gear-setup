package com.bestgearsetup.account;

import java.util.*;
import javax.inject.Inject;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.*;
import net.runelite.api.widgets.Widget;
import static net.runelite.api.gameval.InterfaceID.Bankmain.POTIONSTORE_ITEMS;
import static net.runelite.api.gameval.ItemID.VIAL_EMPTY;
import static net.runelite.api.gameval.VarPlayerID.*;
import static net.runelite.api.widgets.WidgetType.*;

/**
 * Client-thread cache. Adapted from RuneLite Bank Tags PotionStorage and LayoutManager (see THIRD_PARTY_NOTICES).
 * Read the scripts only on ClientTick. Bank construction itself is a script and the VM is not reentrant.
 */
@Slf4j
@RequiredArgsConstructor(onConstructor_=@Inject)
public class PotionStorageReader {
private final Client client;
private final OwnedItems owned;
private Widget store;
private int[] triggers;
private boolean dirty;
private int children,failed=-1;
private Map<Integer,Entry> entries=Map.of();

@RequiredArgsConstructor
public static final class Entry {
	public final int id,count,child;
}

/** Forget live widgets, never the last saved contents of this account. */
public void reset(){
	store=null;
	failed=-1;
	entries=Map.of();
	triggers=null;
}

public void changed(int id){
	if(triggers==null || dirty || id<0) return;
	dirty=id==POTIONSTORE_VIALS || id>=POTIONSTORE_BASE_VAR_1 && id<=POTIONSTORE_BASE_VAR_6;
	for(int trigger : triggers)
		if(trigger==id) dirty=true;
}

/** A fresh bank supplies the quantity varps, including potions added since the plugin was built. */
public boolean refresh(){
	var widget=client.getWidget(POTIONSTORE_ITEMS);
	if(widget==null || client.getGameState()!=GameState.LOGGED_IN){
		if(store!=null) reset();
		return false;
	}
	if(widget==store && !dirty || failed==client.getTickCount()) return false;
	var vars=widget.getVarTransmitTrigger();
	if(vars==null || vars.length==0) return false;
	var next=new HashMap<Integer,Entry>();
	var bottles=new HashMap<Integer,Long>();
	int child=0;
	failed=client.getTickCount();
	try {
		for(int list : new int[]{EnumID.POTIONSTORE_POTIONS,EnumID.POTIONSTORE_UNFINISHED_POTIONS}){
			for(int key : client.getEnum(list).getIntVals()){
				int slot=child;
				child+=5;
				int doses=read(ScriptID.POTIONSTORE_DOSES,key);
				if(doses<=0) continue;
				int size=read(ScriptID.POTIONSTORE_WITHDRAW_DOSES,key);
				if(size<=0 || doses<size) continue;
				var types=client.getEnum(key);
				int id=types.getIntValue(size);
				if(id<=0) continue;
				var entry=new Entry(id,doses/size,slot);
				bottles.put(id,(long)entry.count);
				for(int variant : types.getIntVals())
					if(variant>0) next.put(variant,entry);
			}
		}
	} catch(RuntimeException ex){
		log.debug("Potion storage unavailable",ex);
		return false;
	}
	int vials=client.getVarpValue(POTIONSTORE_VIALS);
	if(vials>0){
		next.put(VIAL_EMPTY,new Entry(VIAL_EMPTY,vials,child+4));
		bottles.put(VIAL_EMPTY,(long)vials);
	}
	owned.setPotionStorage(bottles);
	children=child;
	entries=next;
	store=widget;
	triggers=vars;
	failed=-1;
	dirty=false;
	return true;
}

private int read(int script,int key){
	client.runScript(script,key);
	return client.getIntStack()[0];
}

public Entry findPotion(int id){return entries.get(id);}

/** Native potion-store targets for a user click before the first visit to that tab. */
public boolean prepareWidgets(int child){
	if(store==null || dirty || store!=client.getWidget(POTIONSTORE_ITEMS)) return false;
	if(store.getChildren()==null){
		for(int i=0;i<children;i++) store.createChild(i,GRAPHIC);
		int i=children;
		for(int type : new int[]{GRAPHIC,RECTANGLE,TEXT,RECTANGLE,TEXT}) store.createChild(i++,type);
	}
	return store.getChild(child)!=null;
}
}
