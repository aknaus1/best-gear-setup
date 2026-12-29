package com.bestgearsetup;

import com.bestgearsetup.account.BoostAccess;
import com.bestgearsetup.calc.Outfit;
import com.bestgearsetup.calc.SearchMode;
import com.bestgearsetup.data.Budget;
import com.bestgearsetup.data.Game;
import com.bestgearsetup.data.Gear;
import com.bestgearsetup.data.Names;
import com.bestgearsetup.data.ShopStock;
import com.bestgearsetup.data.Slot;
import com.bestgearsetup.search.SearchInputs;
import com.bestgearsetup.supplies.Supplies;
import com.bestgearsetup.supplies.Supplies.Supply;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.client.game.ItemVariationMapping;

/** A static skilling plan. Only the bank layout uses its outfit, never the combat calculator. */
public final class Zalcano {

private static final com.google.gson.JsonObject DATA=Names.load("/com/bestgearsetup/skilling.json");
static final Map<Integer,String> GUIDES=new HashMap<>();
static {
	DATA.getAsJsonObject("guides").entrySet().forEach(row ->
		row.getValue().getAsJsonArray().forEach(id -> GUIDES.put(id.getAsInt(),row.getKey())));
}

static boolean applies(int id){return id==NpcID.ZALCANO || id==NpcID.ZALCANO_WEAK;}

/** Only changes to these items can change the current plan. */
final Set<Integer> inputs=new HashSet<>();
public final Outfit worn=new Outfit();
public final List<Supply> pack=new ArrayList<>();
public final String estimate;
public static final String METHOD=DATA.get("method").getAsString();

Zalcano(Game game,Options config,ShopStock shops,Map<Integer,Long> prices,Set<Integer> held,
	int mining,int attack,int smithing,int runecraft){
	var excluded=SearchInputs.excluded(config);
	var mode=config.mode();
	boolean best=mode==SearchMode.UNLIMITED && shops==null && !config.tradeableOnly();
	var owned=new HashMap<Integer,Integer>();
	for(int id : held)
		if(!excluded.contains(id)){
			owned.put(id,id);
			owned.putIfAbsent(ItemVariationMapping.map(id),id);
		}

	// The pickaxe is the only purchase. Keep the best owned tool on a tie.
	int hit=0;
	for(var tier : DATA.getAsJsonArray("tools")){
		for(var entry : tier.getAsJsonArray()){
			var row=entry.getAsJsonArray();
			if(mining<row.get(1).getAsInt()) continue;
			int bonus=row.get(3).getAsInt(), base=row.get(4).getAsInt();
			int id=base;
			for(int i=4; i<row.size(); i++){
				int variant=row.get(i).getAsInt();
				inputs.add(variant);
				if(held.contains(variant) && !excluded.contains(variant)){
					id=variant;
					break;
				}
			}
			if(excluded.contains(base)) continue;
			boolean missing=!held.contains(id);
			if(missing){
				if(mode.isHeldOnly() || entry!=tier.getAsJsonArray().get(0)) continue;
				var item=game.findItem(id);
				if(item==null || !(best && id==ItemID.CRYSTAL_PICKAXE
					|| (shops!=null ? shops.stocks(item) : item.isTradeable()))) continue;
				long price=prices.getOrDefault(id,-1L);
				if(mode==SearchMode.BUDGET && (price<0 || price>Budget.parse(config.budget()))) continue;
			}
			hit=30+Math.max(0,(mining-65)/10)+bonus;
			var name=row.get(0).getAsString()+(missing ? " (get)" : "");
			pack.clear();
			if(attack>=row.get(2).getAsInt()) wear(Slot.WEAPON,id,name);
			else {
				worn.set(Slot.WEAPON,null);
				pack.add(new Supply(name,List.of(id),1));
			}
			if(!missing) break;
		}
		if(hit>0) break;
	}
	for(var slot : DATA.getAsJsonObject("wear").entrySet()){
		for(var choice : slot.getValue().getAsJsonObject().entrySet()){
			int base=choice.getValue().getAsInt();
			inputs.add(base);
			inputs.addAll(ItemVariationMapping.getVariations(ItemVariationMapping.map(base)));
			var id=owned.get(base);
			if((id!=null || best) && !excluded.contains(base)){
				wear(Slot.valueOf(slot.getKey()),id==null ? base : id,choice.getKey()+(id==null ? " (get)" : ""));
				break;
			}
		}
	}
	pack.add(new Supply("Stamina potion",BoostAccess.doseIds(ItemID._4DOSESTAMINA),1));
	if(config.fillFood()) Supplies.addFood(pack,4,id -> {
		inputs.add(id);
		return held.contains(id);
	},false);
	estimate=(smithing>0 && runecraft>0 ? String.format(Locale.ROOT,"Tephra ~%.1f (+50%% on blue)",5+(smithing+runecraft)/14.0)
		: "Log in for tephra damage")
		+"<br>"+(hit>0 ? "Pickaxe "+hit+" at "+mining+" Mining" : "No usable pickaxe found.");
}

private void wear(Slot slot,int id,String name){
	var item=new Gear();
	item.setId(id);
	item.setName(name);
	worn.set(slot,item);
}

}
