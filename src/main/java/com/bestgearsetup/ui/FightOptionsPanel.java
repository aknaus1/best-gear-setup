package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.calc.Scaling.Raid;
import com.bestgearsetup.data.*;
import com.bestgearsetup.supplies.*;
import com.google.gson.*;
import java.util.*;
import javax.swing.*;
import net.runelite.client.config.ConfigItemDescriptor;
import static com.bestgearsetup.ui.Messages.msg;

/** Boss lookup assumptions, edited here while configuration stores their existing keys. */
class FightOptionsPanel extends JPanel {

/** The cards and their rows, top to bottom. */
private static final JsonArray SECTIONS=Names.load("/com/bestgearsetup/fight-options.json").getAsJsonArray("sections");
private final SettingRows rows;
/** Each card's heading counts its changed options; the total marks the Assumptions button. */
final SidebarSection.Accordion accordion=new SidebarSection.Accordion(true);
private final String wildernessTip;
private Monster target=new Monster();
private static final Map<String,Raid> RAIDS=Map.of(
	"chambers of xeric",Raid.COX,"tombs of amascut",Raid.TOA,
	"theatre of blood",Raid.TOB,"the fractured archive",Raid.TFA);
private Raid plan=Raid.NONE;

/** @param items the config's item descriptors, from {@link net.runelite.client.config.ConfigManager#getConfigDescriptor} */
FightOptionsPanel(BestGearSetupPlugin plugin,Options config,Collection<ConfigItemDescriptor> items){
	PanelParts.column(this);
	add(PanelParts.left(accordion.expandCollapseAll("fight")));
	// Each row's control is built as its one-level section is filled.
	// Four spinner columns: wide enough for the largest maximum shown here (2000 damage).
	rows=new SettingRows(plugin,config,items,4,this::updateVisibility);
	for(var entry : SECTIONS){
		var card=entry.getAsJsonObject();
		var section=accordion.create(card.get("key").getAsString(),card.get("title").getAsString());
		if(card.has("tip")) section.setToolTipText(card.get("tip").getAsString());
		for(var field : card.getAsJsonArray("rows")){
			var row=field.getAsJsonArray();
			section.getContent().add(rows.add(row.get(0).getAsString(),section,
				row.get(1).getAsString(),row.get(2).getAsString()));
		}
		if(card.has("open")) section.setExpanded(true);
		add(PanelParts.left(section));
	}
	wildernessTip=rows.control("wilderness").getToolTipText();
	refresh();
}

/** Match the encounter rules used by the calculation, without changing saved assumptions. */
void setTarget(Summary summary){
	plan=Raid.NONE;
	dim("targetDistance",null);
	target=summary==null ? new Monster() : summary.asMonster();
	refresh();
}

/** Fights offers whole raids by name, without a selected monster. */
void setRaid(String name){
	plan=RAIDS.getOrDefault(name.toLowerCase(Locale.ROOT),Raid.NONE);
	dim("targetDistance","Only for individual targets");
	updateVisibility();
}

/** Dims the options this target or the options above them leave unused; every option stays in view. */
private void updateVisibility(){
	Raid raid=plan==Raid.NONE ? Scaling.raid(target) : plan;
	boolean raids=raid!=Raid.NONE;
	String toa=raid==Raid.TOA ? null : msg("toa");
	String raidOnly=raids ? null : "Only for raids";
	dim("autoRaid",plan==Raid.NONE ? raidOnly : msg("soloTarget"));
	dim("raidPartySize",raidOnly);
	dim("toaRaidLevel",toa);
	dim("toaPathLevel",toa!=null ? toa : plan==Raid.TOA || Scaling.toaPath(target)
		? null : msg("path"));
	dim("coxChallengeMode",raid==Raid.COX ? null : msg("cox"));
	dim("miningLevel",raid==Raid.COX && target.getName().contains("guardian") ? null
		: msg("guardians"));
	dim("killsPerTrip",raids ? msg("raidSupplies")
		: Supplies.oneRun(target) ? msg("oneRun") : null);
	dim("aoeTargets",rows.selected("aoe") ? null : msg("aoe"));
	dim("godItems",GodWarsTrip.gods(target).isEmpty() ? msg("gods") : null);
	boolean wilderness=rows.selected("wilderness");
	dim("limitWildernessRisk",wilderness ? null : msg("wilderness"));
	String risk=!wilderness ? msg("limitRisk")
		: rows.selected("limitWildernessRisk") ? null : msg("limitItems");
	dim("maxExpensiveItems",risk);
	dim("expensiveItemThreshold",risk);
	dim("maxTotalRisk",risk);
	dim("forinthrySurge",!target.getName().contains("revenant") ? msg("revenants")
		: wilderness ? null : msg("wilderness"));
	dim("specTomeOfWater",rows.selected("specVulnerability") ? null : msg("vulnerability"));
	accordion.summarise(rows);
	revalidate();
	repaint();
}

private void dim(String key,String reason){rows.dim(key,reason);}

/** Synchronise saved values without triggering another search. */
void refresh(){
	rows.refresh();
	// The search turns Wilderness on for these targets whatever is saved, so show that instead.
	boolean wildernessOnly=WildernessTargets.only(target.getName());
	var wilderness=(JCheckBox) rows.control("wilderness");
	wilderness.setEnabled(!wildernessOnly);
	wilderness.setToolTipText(wildernessOnly ? msg("wildOnly") : wildernessTip);
	if(wildernessOnly) wilderness.setSelected(true);
	updateVisibility();
}
}
