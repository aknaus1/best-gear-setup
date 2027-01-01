package com.bestgearsetup;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.Phase;
import com.bestgearsetup.ui.Theme;
import java.awt.Color;
import java.util.List;
import net.runelite.client.config.*;

/** Hidden Assumptions controls keep their labels and tips with their cards in fight-options.json. */
@ConfigGroup(Options.GROUP)
public interface Options extends Config {

String GROUP="bestgearsetup", MODE_KEY="mode";
String BUDGET_KEY="budget", NO_GE_KEY="noGe";
String TRADE_KEY="tradeableOnly", ON_TASK_KEY="onSlayerTask";
String BOSSES_KEY="bossesOnly", PHASE_KEY="encounterPhase";
String LOCKS_KEY="locks", EXCLUDED_KEY="excluded";
String PRAYERS_KEY="excludedPrayers";
List<String> SPELLBOOKS=List.of("standard","ancient","arceuus");
String BOOKS_KEY="excludedSpellbooks", BLOCK_KEY="blockedSpells";
String FORCE_KEY="forcedSpells", BANK_GEAR="highlightBankGear";
String BANK_COLOR="bankHighlightColor";
/** The one inventory toggle before it was split in three; stored only by an install from then, until it is carried over. */
String OLD_INV="highlightInventoryGear";
String INV_GEAR="inventoryHighlightGear", INV_SPEC="inventoryHighlightSpec", INV_OTHER="inventoryHighlightOther";
String INV_COLOR="inventoryHighlightColor", THEME_KEY="theme";
String CUSTOM_THEME_KEY="customTheme";
/** Whether the sidebar's Getting started guide was closed; set by the panel, not a config item. */
String GUIDE_KEY="guideSeen";
/** The changes each editor card held when last opened, so its dot stays cleared; set by the panel. */
String SEEN_KEY="seenChanges";

/**
 * A search snapshot returns its captured value; a plain config or RuneLite's own config proxy uses the declared
 * default. Private, so it is neither a config item nor routed through RuneLite's configuration handler. A
 * {@link ConfigSettings.KeyReader} records the name, which is the setting's config key.
 */
private <T> T value(String name,T defaultValue){
	if(this instanceof ConfigSettings.KeyReader) ((ConfigSettings.KeyReader) this).key=name;
	return Assumptions.value(this,name,defaultValue);
}

@ConfigSection(name="Search options",
	description="What to optimise for, weapon limits and special attacks", position=0)
String searchSection="search";

@ConfigSection(name="Attack styles", description="Attack types to include, and how spells are cast", position=1)
String optionsSection="options";

@ConfigSection(name="Equipment",
	description="Equipment the search may use or must wear", position=2, closedByDefault=true)
String equipmentSection="equipment";

@ConfigSection(name="Experience filters",
	description="Limit attack styles by the experience they give", position=4, closedByDefault=true)
String experienceSection="experience";

@ConfigSection(name="Fill empty slots",
	description="What to wear in slots that add no damage", position=5, closedByDefault=true)
String fillSection="fill";

@ConfigSection(name="Combat boosts",
	description="Thralls, weapon poison, Charge and sunfire runes", position=3, closedByDefault=true)
String boostSection="boosts";

@ConfigSection(name="Display & interaction",
	description="NPC right-click lookup and highlights for the selected setup", position=6, closedByDefault=true)
String displaySection="display";

@ConfigItem(keyName="showMenuOption", name="Right-click option",
	description="Add a 'Best setup' option when right-clicking attackable NPCs",
	section=displaySection, position=0)
default boolean showMenuOption(){return value("showMenuOption",true);}

@ConfigItem(keyName=BANK_GEAR, name="Highlight bank gear",
	description="Outline the selected setup's gear in your bank", section=displaySection, position=1)
default boolean highlightBankGear(){return value("highlightBankGear",true);}

@ConfigItem(keyName=BANK_COLOR, name="Bank color",
	description="Outline color for the selected setup's bank items", section=displaySection, position=2)
default Color bankHighlightColor(){return value("bankHighlightColor",new Color(0x00,0xFF,0x80));}

@ConfigItem(keyName=INV_GEAR, name="Highlight inventory gear",
	description="Outline the selected setup's gear in your inventory", section=displaySection, position=3)
default boolean highlightInventoryGear(){return value(INV_GEAR,true);}

@ConfigItem(keyName=INV_SPEC, name="Highlight inventory spec",
	description="Outline the setup's special attack items in your inventory",
	section=displaySection, position=4)
default boolean highlightInventorySpec(){return value(INV_SPEC,false);}

@ConfigItem(keyName=INV_OTHER, name="Highlight inventory other",
	description="Outline the setup's runes, potions and supplies when carried",
	section=displaySection, position=5)
default boolean highlightInventoryOther(){return value(INV_OTHER,false);}

@ConfigItem(keyName=INV_COLOR, name="Inventory color",
	description="Outline color for the selected setup's inventory items", section=displaySection, position=6)
default Color inventoryHighlightColor(){return value("inventoryHighlightColor",new Color(0x00,0xFF,0x80));}

@ConfigItem(keyName=THEME_KEY, name="Theme",
	description="Look of the panel's buttons, cards and boxes", section=displaySection, position=7)
default Theme theme(){return value(THEME_KEY,Theme.CLASSIC);}

/** The Custom theme as JSON, edited in the sidebar's Settings. */
@ConfigItem(keyName=CUSTOM_THEME_KEY,name="",description="",hidden=true)
default String customTheme(){return value(CUSTOM_THEME_KEY,"");}

@ConfigItem(keyName="fillFood",name="",description="",hidden=true)
default boolean fillFood(){return value("fillFood",true);}

// ------------------------------------------------------------ search

/** Mode: Owned only, carried only, owned plus budget, or unlimited. Edited by its own sidebar control, so it needs no label. */
@ConfigItem(keyName=MODE_KEY,name="",description="",hidden=true)
default SearchMode mode(){return value("mode",SearchMode.BUDGET);}

/** Budget: GP to spend on unowned items, e.g. 50m. Edited by its own sidebar control, so it needs no label. */
@ConfigItem(keyName=BUDGET_KEY,name="",description="",hidden=true)
default String budget(){return value("budget","10m");}

/** No GE: buy only what a shop stocks. Edited by its own sidebar control under the mode. */
@ConfigItem(keyName=NO_GE_KEY,name="",description="",hidden=true)
default boolean noGe(){return value("noGe",false);}

/** Tradeable only: Best in slot leaves out gear the player can't buy or doesn't own. Edited by its own sidebar control under the mode. */
@ConfigItem(keyName=TRADE_KEY,name="",description="",hidden=true)
default boolean tradeableOnly(){return value("tradeableOnly",false);}

@ConfigItem(keyName=BOSSES_KEY, name="Search bosses only",
	description="Monster search lists only bosses", section=searchSection, position=3)
default boolean bossesOnly(){return value("bossesOnly",false);}

/** On slayer task: Apply slayer helmet / black mask bonuses. Detected per search from the Slayer task setting, so it needs no label. */
@ConfigItem(keyName=ON_TASK_KEY,name="",description="",hidden=true)
default boolean onSlayerTask(){return value("onSlayerTask",false);}

@ConfigItem(keyName="preventManualCast", name="Prevent manual casting",
	description="Only autocast spells; off also allows casting by hand", section=optionsSection, position=6)
default boolean preventManualCast(){return value("preventManualCast",false);}

@ConfigItem(keyName="membersItems", name="Members items",
	description="Turn off for free-to-play worlds", section=equipmentSection, position=0)
default boolean membersItems(){return value("membersItems",true);}

@ConfigItem(keyName="ammoCount", name="Ammo to price",
	description="Ammo to price in the budget; 0 ignores it", section=searchSection, position=4)
@Range(max=100_000)
default int ammoCount(){return value("ammoCount",0);}

@ConfigItem(keyName="killsPerTrip",name="",description="",hidden=true)
@Range(min=1, max=1000)
default int killsPerTrip(){return value("killsPerTrip",1);}

@ConfigItem(keyName="godItems",name="",description="",hidden=true)
default boolean godItems(){return value("godItems",true);}

@ConfigItem(keyName="currentHitpoints",name="",description="",hidden=true)
@Range(max=99)
default int currentHitpoints(){return value("currentHitpoints",0);}

@ConfigItem(keyName="wilderness",name="",description="",hidden=true)
default boolean wilderness(){return value("wilderness",false);}

@ConfigItem(keyName="limitWildernessRisk",name="",description="",hidden=true)
default boolean limitWildernessRisk(){return value("limitWildernessRisk",false);}

@ConfigItem(keyName="maxExpensiveItems",name="",description="",hidden=true)
@Range(max=11)
default int maxExpensiveItems(){return value("maxExpensiveItems",3);}

@ConfigItem(keyName="expensiveItemThreshold",name="",description="",hidden=true)
default String expensiveItemThreshold(){return value("expensiveItemThreshold","1m");}

@ConfigItem(keyName="maxTotalRisk",name="",description="",hidden=true)
default String maxTotalRisk(){return value("maxTotalRisk","0");}

@ConfigItem(keyName="charge", name="Assume Charge",
	description="Boost god spells when wearing the matching god cape.", section=boostSection, position=2)
default boolean charge(){return value("charge",false);}

@ConfigItem(keyName="sunfireRunes", name="Use sunfire runes",
	description="Raise fire spell minimum hits to 10% of max", section=boostSection, position=3)
default boolean sunfireRunes(){return value("sunfireRunes",false);}

/** Kandarin hard diary: Increase enchanted bolt proc chances by 10%. Detected per search from the account's diaries, so it needs no label. */
@ConfigItem(keyName="kandarinDiary",name="",description="",hidden=true)
default boolean kandarinDiary(){return value("kandarinDiary",false);}

@ConfigItem(keyName="killSpecials", name="Use special attacks",
	description="Mix the best special attacks into each kill", section=searchSection, position=6)
default boolean killSpecials(){return value("killSpecials",true);}

@ConfigItem(keyName="specEnergy",name="",description="",hidden=true)
default SpecEnergy specEnergy(){return value("specEnergy",SpecEnergy.REGENERATION);}

@ConfigItem(keyName="drainSpecs", name="Drain specs",
	description="How defence-draining specs are ranked against misses", section=searchSection, position=7)
default DrainSpecs drainSpecs(){return value("drainSpecs",DrainSpecs.EXPECTED);}

@ConfigItem(keyName="weaponPoison", name="Weapon poison",
	description="Poison assumed on poisonable weapons and ammo", section=boostSection, position=1)
default WeaponPoison weaponPoison(){return value("weaponPoison",WeaponPoison.NONE);}

@ConfigItem(keyName="forinthrySurge",name="",description="",hidden=true)
default boolean forinthrySurge(){return value("forinthrySurge",false);}

@ConfigItem(keyName="soulreaperStacks",name="",description="",hidden=true)
@Range(max=5)
default int soulreaperStacks(){return value("soulreaperStacks",0);}

@ConfigItem(keyName="miningLevel",name="",description="",hidden=true)
@Range(max=99)
default int miningLevel(){return value("miningLevel",0);}

@ConfigItem(keyName="raidPartySize",name="",description="",hidden=true)
@Range(min=1, max=100)
default int raidPartySize(){return value("raidPartySize",1);}

@ConfigItem(keyName="toaRaidLevel",name="",description="",hidden=true)
@Range(max=600)
default int toaRaidLevel(){return value("toaRaidLevel",0);}

@ConfigItem(keyName="toaPathLevel",name="",description="",hidden=true)
@Range(max=6)
default int toaPathLevel(){return value("toaPathLevel",0);}

@ConfigItem(keyName="coxChallengeMode",name="",description="",hidden=true)
default boolean coxChallengeMode(){return value("coxChallengeMode",false);}

/** Boss phase: Temporary boss state; only the named boss changes. Edited by its own sidebar control, so it needs no label. */
@ConfigItem(keyName=PHASE_KEY,name="",description="",hidden=true)
default Phase encounterPhase(){return value("encounterPhase",Phase.STANDARD);}

@ConfigItem(keyName="aoe",name="",description="",hidden=true)
default boolean aoe(){return value("aoe",false);}

@ConfigItem(keyName="aoeTargets",name="",description="",hidden=true)
@Range(min=1, max=12)
default int aoeTargets(){return value("aoeTargets",9);}

/** Chosen per search from the mode, owned potions and Excluded items; see BoostAccess#antifire. */
@ConfigItem(keyName="antifire",name="",description="",hidden=true)
default Antifire antifire(){return value("antifire",Antifire.REGULAR);}

@ConfigItem(keyName="dmmItems", name="DMM equipment",
	description="Include Deadman-only equipment", section=equipmentSection, position=1)
default boolean dmmItems(){return value("dmmItems",false);}

@ConfigItem(keyName="betaItems", name="Beta equipment",
	description="Include beta equipment when present in the bundled data", section=equipmentSection, position=3)
default boolean betaItems(){return value("betaItems",false);}

@ConfigItem(keyName="bountyHunterItems", name="BH equipment",
	description="Include Bounty Hunter-only equipment, including Vesta's blighted longsword",
	section=equipmentSection, position=2)
default boolean bountyHunterItems(){return value("bountyHunterItems",false);}

// Retain the original key so existing saved preferences continue to apply.
@ConfigItem(keyName="requireAtlatlAmmoRecovery", name="Require Ava's / quiver",
	description="Ammo-firing ranged setups wear an ammo-saving cape when available",
	section=equipmentSection, position=4)
default boolean requireAtlatlAmmoRecovery(){return value("requireAtlatlAmmoRecovery",true);}

// ------------------------------------------------------------ options

@ConfigItem(keyName="styleStab", name="Stab",
	description="Allow stab attacks", section=optionsSection, position=0)
default boolean styleStab(){return value("styleStab",true);}

@ConfigItem(keyName="styleSlash", name="Slash",
	description="Allow slash attacks", section=optionsSection, position=1)
default boolean styleSlash(){return value("styleSlash",true);}

@ConfigItem(keyName="styleCrush", name="Crush",
	description="Allow crush attacks", section=optionsSection, position=2)
default boolean styleCrush(){return value("styleCrush",true);}

@ConfigItem(keyName="styleRanged", name="Ranged",
	description="Allow ranged attacks", section=optionsSection, position=3)
default boolean styleRanged(){return value("styleRanged",true);}

@ConfigItem(keyName="styleMagic", name="Magic",
	description="Allow magic attacks", section=optionsSection, position=5)
default boolean styleMagic(){return value("styleMagic",true);}

@ConfigItem(keyName="styleAtlatl", name="Atlatl",
	description="Allow the eclipse atlatl as its own style", section=optionsSection, position=4)
default boolean styleAtlatl(){return value("styleAtlatl",true);}

@ConfigItem(keyName="weaponHands", name="Weapon hands",
	description="Restrict to one-handed or two-handed weapons", section=searchSection, position=2)
default WeaponHands weaponHands(){return value("weaponHands",WeaponHands.ANY);}

@ConfigItem(keyName="calcMode", name="Optimise for",
	description="What to maximise. DPS is used to break ties", section=searchSection, position=0)
default CalcMode calcMode(){return value("calcMode",CalcMode.DPS);}

// ------------------------------------------------------------ experience

@ConfigItem(keyName="attackXp", name="Attack XP",
	description="Allow styles that give Attack experience", section=experienceSection, position=20)
default boolean attackXp(){return value("attackXp",true);}

@ConfigItem(keyName="strengthXp", name="Strength XP",
	description="Allow styles that give Strength experience", section=experienceSection, position=21)
default boolean strengthXp(){return value("strengthXp",true);}

@ConfigItem(keyName="defenceXp", name="Defence XP",
	description="Allow styles that give Defence experience; off for pures",
	section=experienceSection, position=22)
default boolean defenceXp(){return value("defenceXp",true);}

// ------------------------------------------------------------ fill

@ConfigItem(keyName="fillMode", name="Fill with",
	description="What to wear in slots that add no damage", section=fillSection, position=30)
default FillMode fillMode(){return value("fillMode",FillMode.NONE);}

@ConfigItem(keyName="defenceFocus", name="Defence",
	description="Which defence to maximise when filling with defence", section=fillSection, position=31)
default DefenceFocus defenceFocus(){return value("defenceFocus",DefenceFocus.TARGET);}

@ConfigItem(keyName="fillMargin", name="Max DPS loss",
	description="DPS percent you'll give up for fill items", section=fillSection, position=32)
@Units(Units.PERCENT)
default double fillMargin(){return value("fillMargin",0.0);}

// ------------------------------------------------------------ specials

@ConfigItem(keyName="autoSpecs",name="",description="",hidden=true)
default boolean autoSpecs(){return value("autoSpecs",true);}

@ConfigItem(keyName="specVulnerability",name="",description="",hidden=true)
default boolean specVulnerability(){return value("specVulnerability",false);}

@ConfigItem(keyName="specTomeOfWater",name="",description="",hidden=true)
default boolean specTomeOfWater(){return value("specTomeOfWater",false);}

@ConfigItem(keyName="specElderMaul",name="",description="",hidden=true)
@Range(max=10)
default int specElderMaul(){return value("specElderMaul",0);}

@ConfigItem(keyName="specDwh",name="",description="",hidden=true)
@Range(max=10)
default int specDwh(){return value("specDwh",0);}

@ConfigItem(keyName="specEmberlight",name="",description="",hidden=true)
@Range(max=20)
default int specEmberlight(){return value("specEmberlight",0);}

@ConfigItem(keyName="specArclight",name="",description="",hidden=true)
@Range(max=20)
default int specArclight(){return value("specArclight",0);}

@ConfigItem(keyName="specTonalztics",name="",description="",hidden=true)
@Range(max=20)
default int specTonalztics(){return value("specTonalztics",0);}

@ConfigItem(keyName="specBgsDamage",name="",description="",hidden=true)
@Range(max=2000)
default int specBgsDamage(){return value("specBgsDamage",0);}

@ConfigItem(keyName="specSeercullDamage",name="",description="",hidden=true)
@Range(max=2000)
default int specSeercullDamage(){return value("specSeercullDamage",0);}

@ConfigItem(keyName="specAyakDamage",name="",description="",hidden=true)
@Range(max=2000)
default int specAyakDamage(){return value("specAyakDamage",0);}

// ------------------------------------------------------------ boosts

@ConfigItem(keyName=PRAYERS_KEY,name="",description="",hidden=true)
default String excludedPrayers(){return value(PRAYERS_KEY,"");}

@ConfigItem(keyName="thrall", name="Thralls",
	description="Add your best thrall (Arceuus, A Kingdom Divided)", section=boostSection, position=0)
default boolean thrall(){return value("thrall",true);}

@ConfigItem(keyName="activeEncounter",name="",description="",hidden=true)
default boolean activeEncounter(){return value("activeEncounter",false);}

@ConfigItem(keyName="taskMode",name="",description="",hidden=true)
default AutoState taskMode(){return value("taskMode",AutoState.AUTO);}

@ConfigItem(keyName="autoRaid",name="",description="",hidden=true)
default boolean autoRaid(){return value("autoRaid",true);}

// ------------------------------------------------------------ managed from the side panel

@ConfigItem(keyName=LOCKS_KEY,name="",description="",hidden=true)
default String locks(){return value("locks","");}

@ConfigItem(keyName=EXCLUDED_KEY,name="",description="",hidden=true)
default String excluded(){return value("excluded","");}

@ConfigItem(keyName=BOOKS_KEY,name="",description="",hidden=true)
default String excludedSpellbooks(){return value(BOOKS_KEY,"");}

@ConfigItem(keyName=BLOCK_KEY,name="",description="",hidden=true)
default String blockedSpells(){return value("blockedSpells","");}

@ConfigItem(keyName=FORCE_KEY,name="",description="",hidden=true)
default String forcedSpells(){return value("forcedSpells","");}
}
