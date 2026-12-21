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
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.util.Text;

/**
 * Specials that landed on the target being fought. A search of that target uses them in place of the planned
 * pre-fight preparation; saved settings are never changed. Own specials are matched to their hitsplat the way
 * RuneLite's Special Attack Counter does, using only the game API, so they keep working whatever that plugin does;
 * party members' arrive through {@link PartySpecs} when it is available. Client thread only, except {@link #overrides}.
 */
@RequiredArgsConstructor
public final class LiveSpecs {
    static final String AUTO_KEY = "autoSpecs";

    private final Client client;
    private final ClientThread clientThread;
    private final Options config;
    /** Called with the tracked target's name whenever what landed on it changes. */
    private final Consumer<String> changed;

    private final Map<String, Integer> landed = new HashMap<>();
    private int targetIndex = -1;
    /** Lower-case name of the tracked target; read by searches off the client thread. */
    private volatile String targetName;
    private volatile Map<String, Object> snapshot = new HashMap<>();

    private int energy = -1;
    private long hitpointsXp = -1;
    private int hitpointsXpCycle = -1;
    private SpecWeapon weapon;
    private NPC specTarget;
    private boolean specXp;
    private int hitsplatTick;
    private final List<Hitsplat> hitsplats = new ArrayList<>();

    /**
     * The preparation values for a search of this monster: every tracked special, so planned ones that did not
     * land read zero. Empty when the monster isn't the target being fought.
     */
    public Map<String, Object> overrides(String monsterName){
        String name = targetName;
        return name != null && sameTarget(name, monsterName) ? snapshot : new HashMap<>();
    }

    /** Whether a catalogue name ("verzik vitur (phase 2)") names the live NPC ("verzik vitur"). */
    public static boolean sameTarget(String npcName, String monsterName){
        String monster = monsterName.toLowerCase(Locale.ROOT);
        return monster.equals(npcName) || monster.startsWith(npcName + " (");
    }

    @Subscribe public void onVarbitChanged(VarbitChanged event){
        if(event.getVarpId() != VarPlayerID.SA_ENERGY) return;
        int previous = energy;
        energy = event.getValue();
        if(previous == -1 || energy >= previous) return;
        // Player and NPC updates follow this event, so the target is read once they have run.
        int serverTick = client.getTickCount();
        clientThread.invokeLater(() -> {
            Player player = client.getLocalPlayer();
            var used = usedWeapon();
            if(player == null || used == null || !(player.getInteracting() instanceof NPC)) return;
            weapon = used;
            specTarget = (NPC) player.getInteracting();
            specXp = hitpointsXpCycle == client.getGameCycle();
            hitsplats.clear();
            var area = specTarget.getWorldArea();
            hitsplatTick = serverTick + (area == null ? 1 : used.hitDelay(area.distanceTo(player.getWorldLocation())));
        });
    }

    @Subscribe public void onStatChanged(StatChanged event){
        if(event.getSkill() != Skill.HITPOINTS) return;
        if(hitpointsXp != -1 && event.getXp() > hitpointsXp) hitpointsXpCycle = client.getGameCycle();
        hitpointsXp = event.getXp();
    }

    @Subscribe public void onHitsplatApplied(HitsplatApplied event){
        if(event.getHitsplat().isMine() && specTarget != null && event.getActor() == specTarget
            && hitsplatTick == client.getTickCount())
            hitsplats.add(event.getHitsplat());
    }

    @Subscribe public void onGameTick(GameTick event){
        if(weapon == null || specTarget == null) return;
        int tick = client.getTickCount();
        if(weapon == SpecWeapon.ELDER_MAUL){
            // Its hitsplat comes late; the Hitpoints experience of the spec tick shows whether it landed.
            land(weapon, specXp ? 1 : 0, specTarget);
        } else if(tick == hitsplatTick){
            // The weapon's hitsplats (two for Tonalztics) come after same-tick ones such as vengeance or thralls.
            boolean twoHits = weapon == SpecWeapon.TONALZTICS_OF_RALOS;
            int count = hitsplats.size();
            if(count < (twoHits ? 2 : 1)) return;
            int last = hitsplats.get(count - 1).getAmount();
            land(weapon, twoHits ? Math.min(last, 1) + Math.min(hitsplats.get(count - 2).getAmount(), 1) : last, specTarget);
        } else if(tick < hitsplatTick){
            return;
        }
        weapon = null;
        specTarget = null;
        hitsplats.clear();
    }

    /** A party member's special, reported by its Special Attack Counter weapon name. */
    void partySpec(int npcIndex, String weaponName, int hit){
        var used = SpecWeapon.byName(weaponName);
        NPC target = used == null ? null : client.getTopLevelWorldView().npcs().byIndex(npcIndex);
        if(target != null) land(used, hit, target);
    }

    @Subscribe public void onNpcDespawned(NpcDespawned event){
        if(event.getNpc().getIndex() == targetIndex) end();
    }

    @Subscribe public void onGameStateChanged(GameStateChanged event){
        if(event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
            end();
    }

    @Subscribe public void onConfigChanged(ConfigChanged event){
        if(Options.GROUP.equals(event.getGroup()) && AUTO_KEY.equals(event.getKey()) && !config.autoSpecs())
            end();
    }

    private void land(SpecWeapon used, int hit, NPC target){
        if(!config.autoSpecs() || target.getName() == null) return;
        if(target.getIndex() != targetIndex){
            landed.clear();
            targetIndex = target.getIndex();
            targetName = Text.removeTags(target.getName()).toLowerCase(Locale.ROOT).trim();
        }
        landed.merge(used.key, used.amount(hit, target), Integer::sum);
        Map<String, Object> values = new HashMap<>();
        for(var spec : SpecWeapon.values())
            values.put(spec.key, Math.min(spec.limit, landed.getOrDefault(spec.key, 0)));
        snapshot = values;
        changed.accept(targetName);
    }

    /** Stop tracking; the next search of the target uses the planned preparation again. */
    void end(){
        String name = targetName;
        landed.clear();
        targetIndex = -1;
        targetName = null;
        snapshot = new HashMap<>();
        weapon = null;
        specTarget = null;
        hitsplats.clear();
        if(name != null) changed.accept(name);
    }

    private SpecWeapon usedWeapon(){
        var worn = client.getItemContainer(InventoryID.WORN);
        Item item = worn == null ? null : worn.getItem(EquipmentInventorySlot.WEAPON.getSlotIdx());
        return item == null ? null : SpecWeapon.byItem(item.getId());
    }
}
