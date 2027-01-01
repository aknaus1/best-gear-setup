package com.bestgearsetup.live;

import com.bestgearsetup.Options;
import java.util.*;
import java.util.function.Consumer;
import lombok.*;
import net.runelite.api.*;
import net.runelite.api.events.*;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.*;
import net.runelite.client.util.Text;

/**
 * Specials that landed on the target being fought. A search of that target uses them in place of the planned
 * pre-fight preparation; saved settings are never changed. Own specials are matched to their hitsplat the way
 * RuneLite's Special Attack Counter does, using only the game API, so they keep working whatever that plugin does;
 * party members' arrive through {@link PartySpecs} when it is available. Client thread only, except {@link #overrides}.
 */
@RequiredArgsConstructor
public final class LiveSpecs {

// Sotetseg non-combat forms in Normal, Entry and Hard mode.
private static final Set<Integer> MAZE=Set.of(8387,10864,10867);
private final Client client;
private final ClientThread clientThread;
private final Options config;
/** Called with the tracked target's name whenever what landed on it changes. */
private final Consumer<String> changed;

private final Map<String,Integer> landed=new HashMap<>();
private int index=-1;
/** Lower-case name of the tracked target; read by searches off the client thread. */
private volatile String targetName;
private volatile Map<String,Object> snapshot=Map.of();

private int energy=-1,hpXpCycle=-1;
// Only the final two hits can belong to the spec. -1 distinguishes a missing hitsplat from a miss.
private int hitsplatTick,last,prior;
private long hpXp=-1;
private SpecWeapon weapon;
private NPC victim;
private boolean specXp,reset;

/**
 * The preparation values for a search of this monster: every tracked special, so planned ones that did not
 * land read zero. Empty when the monster isn't the target being fought.
 */
public Map<String,Object> overrides(String monsterName){
	String name=targetName;
	return name!=null && sameTarget(name,monsterName) ? snapshot : Map.of();
}

/** Client thread: a live encounter must match the NPC instance, even among identically named targets. */
public Map<String,Object> drains(int npcIndex){return !reset&&npcIndex==index?snapshot:Map.of();}

/** Whether a catalogue name ("verzik vitur (phase 2)") names the live NPC ("verzik vitur"). */
public static boolean sameTarget(String npcName,String monsterName){
	String monster=monsterName.toLowerCase(Locale.ROOT);
	return monster.equals(npcName) || monster.startsWith(npcName+" (");
}

@Subscribe public void onVarbitChanged(VarbitChanged event){
	if(event.getVarpId()!=VarPlayerID.SA_ENERGY) return;
	int previous=energy;
	energy=event.getValue();
	if(previous==-1 || energy>=previous) return;
	// Player and NPC updates follow this event, so the target is read once they have run.
	int serverTick=client.getTickCount();
	clientThread.invokeLater(() -> {
		Player player=client.getLocalPlayer();
		var used=usedWeapon();
		if(player==null || used==null || !(player.getInteracting() instanceof NPC)) return;
		weapon=used;
		victim=(NPC) player.getInteracting();
		specXp=hpXpCycle==client.getGameCycle();
		last=prior=-1;
		var area=victim.getWorldArea();
		hitsplatTick=serverTick+(area==null ? 1 : used.hitDelay(area.distanceTo(player.getWorldLocation())));
	});
}

@Subscribe public void onStatChanged(StatChanged event){
	if(event.getSkill()!=Skill.HITPOINTS) return;
	if(hpXp!=-1 && event.getXp()>hpXp) hpXpCycle=client.getGameCycle();
	hpXp=event.getXp();
}

@Subscribe public void onHitsplatApplied(HitsplatApplied event){
	if(victim!=null&&event.getActor()==victim&&hitsplatTick==client.getTickCount()&&event.getHitsplat().isMine()){
		prior=last;
		last=event.getHitsplat().getAmount();
	}
}

@Subscribe public void onGameTick(GameTick event){
	if(victim==null) return;
	int tick=client.getTickCount();
	if(weapon==SpecWeapon.ELDER_MAUL){
		// Its hitsplat comes late; the Hitpoints experience of the spec tick shows whether it landed.
		land(weapon,specXp ? 1 : 0,victim);
	} else if(tick==hitsplatTick){
		// The weapon's hitsplats (two for Tonalztics) come after same-tick ones such as vengeance or thralls.
		boolean twoHits=weapon==SpecWeapon.TONALZTICS_OF_RALOS;
		if(last<0||twoHits&&prior<0)return;
		land(weapon,twoHits?Math.min(last,1)+Math.min(prior,1):last,victim);
	} else if(tick<hitsplatTick)return;
	victim=null;
}

/** A party member's special, reported by its Special Attack Counter weapon name. */
void partySpec(int npcIndex,String weaponName,int hit){
	var used=SpecWeapon.byName(weaponName);
	NPC target=used==null ? null : client.getTopLevelWorldView().npcs().byIndex(npcIndex);
	if(target!=null) land(used,hit,target);
}

// The maze teleport restores Sotetseg's Defence, even when the NPC index stays the same.
// Use the same boundary as RuneLite's Special Attack Counter in all three modes.
@Subscribe public void onScriptPostFired(ScriptPostFired event){
	if(event.getScriptId()!=ScriptID.TOB_HUD_SOTETSEG_FADE)return;
	if(victim!=null&&"Sotetseg".equalsIgnoreCase(victim.getName()))victim=null;
	if("sotetseg".equals(targetName)&&!reset){
		// Keep planned specials out of the current fight, but send an empty refresh to the raid.
		landed.replaceAll((key,value)->0);
		publish(true);
	}
}

@Subscribe public void onNpcDespawned(NpcDespawned event){
	if(event.getNpc()==victim) victim=null;
	if(event.getNpc().getIndex()==index) end();
}

@Subscribe public void onGameStateChanged(GameStateChanged event){
	if(event.getGameState()==GameState.LOGIN_SCREEN||event.getGameState()==GameState.HOPPING)end();
}

@Subscribe public void onRuneScapeProfileChanged(RuneScapeProfileChanged event){clientThread.invoke(this::end);}

@Subscribe public void onConfigChanged(ConfigChanged event){
	if(Options.GROUP.equals(event.getGroup()) && "autoSpecs".equals(event.getKey()) && !config.autoSpecs())
		clientThread.invoke(this::end);
}

private void land(SpecWeapon used,int hit,NPC target){
	// Party messages can arrive after the boss has switched to its non-combat form.
	if(!config.autoSpecs()||target.getName()==null||MAZE.contains(target.getId()))return;
	if(target.getIndex()!=index){
		for(var spec : SpecWeapon.values()) landed.put(spec.key,0);
		index=target.getIndex();
		targetName=Text.removeTags(target.getName()).toLowerCase(Locale.ROOT).trim();
	}
	landed.merge(used.key,used.amount(hit,target),(a,b) -> Math.min(used.limit,a+b));
	publish(false);
}

private void publish(boolean cleared){
	reset=cleared;
	snapshot=Map.copyOf(landed);
	changed.accept(targetName);
}

/** Stop tracking; the next search of the target uses the planned preparation again. */
void end(){
	String name=targetName;
	index=-1;
	targetName=null;
	snapshot=Map.of();
	victim=null;
	if(name!=null) changed.accept(name);
}

private SpecWeapon usedWeapon(){
	var worn=client.getItemContainer(InventoryID.WORN);
	Item item=worn==null ? null : worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
	return item==null ? null : SpecWeapon.byItem(item.getId());
}
}
