package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.calc.Scaling.Raid;
import com.bestgearsetup.data.*;
import com.bestgearsetup.supplies.*;
import com.google.gson.*;
import java.util.*;
import java.util.stream.Collectors;
import javax.swing.*;
import net.runelite.client.config.ConfigItemDescriptor;

/** Boss lookup assumptions, edited here while configuration stores their existing keys. */
class FightOptionsPanel extends JPanel {
    /** Wide enough for the largest maximum shown here (2000 damage). */
    private static final int SPINNER_COLUMNS = 4;
    /** The cards and their rows, top to bottom. */
    private static final JsonArray SECTIONS = Names.load("/com/bestgearsetup/fight-options.json").getAsJsonArray("sections");
    private final SettingRows settingRows;
    /** Each card's heading counts its changed options; the total marks the Assumptions button. */
    final SidebarSection.Accordion accordion = new SidebarSection.Accordion(true);
    private final String wildernessTip;
    private Monster target = new Monster();
    private static final Map<String, Raid> RAIDS = Map.of(
        "chambers of xeric", Raid.COX, "tombs of amascut", Raid.TOA,
        "theatre of blood", Raid.TOB, "the fractured archive", Raid.TFA);
    private Raid plan = Raid.NONE;

    /** @param items the config's item descriptors, from {@link net.runelite.client.config.ConfigManager#getConfigDescriptor} */
    FightOptionsPanel(BestGearSetupPlugin plugin, Options config, Collection<ConfigItemDescriptor> items){
        PanelParts.column(this);
        add(PanelParts.left(accordion.expandCollapseAll("fight")));
        // Each row's control is built as its one-level section is filled.
        settingRows = new SettingRows(plugin, config, items, SPINNER_COLUMNS, this::updateVisibility);
        for(var entry : SECTIONS){
            var card = entry.getAsJsonObject();
            var section = accordion.create(card.get("key").getAsString(), card.get("title").getAsString());
            if(card.has("tip")) section.setToolTipText(card.get("tip").getAsString());
            for(var key : card.getAsJsonArray("rows"))
                section.getContent().add(settingRows.add(key.getAsString()));
            if(card.has("open")) section.setExpanded(true);
            add(PanelParts.left(section));
        }
        wildernessTip = settingRows.control("wilderness").getToolTipText();
        refresh();
    }

    /** Match the encounter rules used by the calculation, without changing saved assumptions. */
    void setTarget(Summary summary){
        plan = Raid.NONE;
        target = summary == null ? new Monster() : targetOf(summary);
        refresh();
    }

    /** Fights offers whole raids by name, without a selected monster. */
    void setRaid(String name){
        plan = RAIDS.getOrDefault(name.toLowerCase(Locale.ROOT), Raid.NONE);
        updateVisibility();
    }

    /** The id, name and tags the encounter rules read, without loading the variant's full stats. */
    static Monster targetOf(Summary summary){
        var target = new Monster();
        target.setId(summary.getId());
        target.setName(summary.getName());
        target.setAttributes(summary.getAttributes().stream().map(name -> {
            var attribute = new Monster.Attribute();
            attribute.setName(name);
            return attribute;
        }).collect(Collectors.toList()));
        return target;
    }

    /** Dims the options this target or the options above them leave unused; every option stays in view. */
    private void updateVisibility(){
        Raid raid = plan == Raid.NONE ? Scaling.raid(target) : plan;
        boolean raids = raid != Raid.NONE;
        String toa = raid == Raid.TOA ? null : "Only for Tombs of Amascut";
        String raidOnly = raids ? null : "Only for raids";
        dim("autoRaid", plan == Raid.NONE ? raidOnly : "Only for individual raid targets");
        dim("raidPartySize", raidOnly);
        dim("toaRaidLevel", toa);
        dim("toaPathLevel", toa != null ? toa : plan == Raid.TOA || Scaling.toaPath(target)
            ? null : "Only for the Tombs of Amascut path bosses");
        dim("coxChallengeMode", raid == Raid.COX ? null : "Only for Chambers of Xeric");
        dim("miningLevel", raid == Raid.COX && target.getName().contains("guardian") ? null
            : "Only for the Chambers of Xeric guardians");
        dim("killsPerTrip", raids ? "Not for raids: the raid hands out supplies"
            : Supplies.oneRun(target) ? "Not for this fight: it is one run" : null);
        dim("aoeTargets", settingRows.selected("aoe") ? null : "Turn on Enable AoE first");
        dim("godItems", GodWarsTrip.gods(target).isEmpty() ? "Only for God Wars Dungeon bosses" : null);
        boolean wilderness = settingRows.selected("wilderness");
        dim("limitWildernessRisk", wilderness ? null : "Turn on In Wilderness first");
        String risk = !wilderness ? "Turn on In Wilderness and Limit expensive items first"
            : settingRows.selected("limitWildernessRisk") ? null : "Turn on Limit expensive items first";
        dim("maxExpensiveItems", risk);
        dim("expensiveItemThreshold", risk);
        dim("maxTotalRisk", risk);
        dim("forinthrySurge", !target.getName().contains("revenant") ? "Only for revenants"
            : wilderness ? null : "Turn on In Wilderness first");
        dim("specTomeOfWater", settingRows.selected("specVulnerability") ? null : "Turn on Vulnerability first");
        accordion.summarise(settingRows);
        revalidate();
        repaint();
    }

    private void dim(String key, String reason){ settingRows.dim(key, reason); }

    /** Synchronise saved values without triggering another search. */
    void refresh(){
        settingRows.refresh();
        // The search turns Wilderness on for these targets whatever is saved, so show that instead.
        boolean wildernessOnly = WildernessTargets.only(target.getName());
        var wilderness = (JCheckBox) settingRows.control("wilderness");
        wilderness.setEnabled(!wildernessOnly);
        wilderness.setToolTipText(wildernessOnly ? "Always on: this target is only in the Wilderness." : wildernessTip);
        if(wildernessOnly) wilderness.setSelected(true);
        updateVisibility();
    }
}
