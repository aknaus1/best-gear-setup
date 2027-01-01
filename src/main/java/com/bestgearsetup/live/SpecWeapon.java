package com.bestgearsetup.live;

import java.util.Set;
import lombok.RequiredArgsConstructor;
import net.runelite.api.NPC;
import net.runelite.api.gameval.ItemID;
import static net.runelite.api.gameval.NpcID.*;

/**
 * Special attack weapons whose landed specs set a pre-fight preparation value. Constant names match RuneLite's
 * Special Attack Counter weapons, so party updates map across by name; timings follow that plugin's measurements.
 */
@RequiredArgsConstructor
enum SpecWeapon {

DRAGON_WARHAMMER("specDwh",10,false,0,0,Set.of(ItemID.DRAGON_WARHAMMER,ItemID.BH_DRAGON_WARHAMMER_CORRUPTED)),
ELDER_MAUL("specElderMaul",10,false,50,0,Set.of(ItemID.ELDER_MAUL,ItemID.ELDER_MAUL_ORNAMENT)),
ARCLIGHT("specArclight",20,false,0,0,Set.of(ItemID.ARCLIGHT)),
EMBERLIGHT("specEmberlight",20,false,0,0,Set.of(ItemID.EMBERLIGHT)),
// The hit counts of its double hit, reported as one value like the Special Attack Counter does.
TONALZTICS_OF_RALOS("specTonalztics",20,true,50,0,Set.of(ItemID.TONALZTICS_OF_RALOS_CHARGED)),
BANDOS_GODSWORD("specBgsDamage",2000,true,0,0,Set.of(ItemID.BGS,ItemID.BGSG)),
SEERCULL("specSeercullDamage",2000,true,46,5,Set.of(ItemID.DAGANOTH_CAVE_MAGIC_SHORTBOW)),
EYE_OF_AYAK("specAyakDamage",2000,true,120,0,Set.of(ItemID.EYE_OF_AYAK));

/** The preparation setting the special fills. */
final String key;
/** The setting's upper bound. */
final int limit;
/** Whether the setting counts damage (or Tonalztics hits) rather than successful specials. */
final boolean damage;
private final int baseCycles, cyclesPerTile;
private final Set<Integer> items;

static SpecWeapon byItem(int id){
	for(var weapon : values()) if(weapon.items.contains(id)) return weapon;
	return null;
}

/** The weapon a Special Attack Counter weapon name refers to, or null when it isn't modelled. */
static SpecWeapon byName(String name){
	for(var weapon : values()) if(weapon.name().equals(name)) return weapon;
	return null;
}

/** Game ticks from the spec energy drop to the hitsplat, at this distance in tiles. */
int hitDelay(int distance){
	// Projectile travel in client cycles (30 per tick), plus the tick every attack waits.
	return (baseCycles+cyclesPerTile*distance)/30+1;
}

/** What one special adds to its setting. */
int amount(int hit,NPC target){
	// Tekton's six consecutive forms lose Defence even on a Bandos godsword miss.
	if(this==BANDOS_GODSWORD && hit==0 && target!=null
		&& target.getId()>=RAIDS_TEKTON_WAITING && target.getId()<=RAIDS_TEKTON_HAMMERING) return 10;
	return damage ? Math.max(0,hit) : hit>0 ? 1 : 0;
}
}
