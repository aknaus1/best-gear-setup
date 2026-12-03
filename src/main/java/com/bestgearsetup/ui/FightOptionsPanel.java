package com.bestgearsetup.ui;

import com.bestgearsetup.*;
import com.bestgearsetup.calc.RaidScaling;
import com.bestgearsetup.calc.WildernessTargets;
import com.bestgearsetup.data.Monster;
import com.bestgearsetup.data.Summary;
import java.util.Collection;
import java.util.stream.Collectors;
import javax.swing.*;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.ui.ColorScheme;

/** Boss lookup assumptions, edited here while configuration stores their existing keys. */
class FightOptionsPanel extends JPanel
{
	/** Wide enough for the largest maximum shown here (2000 damage). */
	private static final int SPINNER_COLUMNS = 4;
	private final SettingRows settingRows;
	/** Each card's heading counts its changed options; the total marks the Assumptions button. */
	final SidebarSection.Accordion accordion = new SidebarSection.Accordion(true);
	private final String wildernessTip;
	private Monster target = new Monster();

	/** @param items the config's item descriptors, from {@link net.runelite.client.config.ConfigManager#getConfigDescriptor} */
	FightOptionsPanel(BestGearSetupPlugin plugin, Options config, Collection<ConfigItemDescriptor> items)
	{
		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		add(Sidebar.left(accordion.expandCollapseAll("fight")));
		// Each row's control is built as its one-level section is filled.
		settingRows = new SettingRows(plugin, config, items, SPINNER_COLUMNS, this::updateVisibility);
		SidebarSection conditions = accordion.create("fightConditions", "Fight conditions");
		addRows(conditions, "activeEncounter", "taskMode", "currentHitpoints", "aoe", "aoeTargets", "godItems", "wilderness",
			"limitWildernessRisk", "maxExpensiveItems", "expensiveItemThreshold", "maxTotalRisk", "forinthrySurge",
			"soulreaperStacks");
		wildernessTip = control("wilderness").getToolTipText();
		conditions.setExpanded(true);
		add(Sidebar.left(conditions));
		SidebarSection trip = accordion.create("trip", "Trip");
		addRows(trip, "killsPerTrip", "specEnergy", "fillFood");
		trip.setExpanded(true);
		add(Sidebar.left(trip));
		SidebarSection raidSection = accordion.create("raidScaling", "Raid scaling");
		addRows(raidSection, "autoRaid", "raidPartySize", "toaRaidLevel", "toaPathLevel", "coxChallengeMode", "miningLevel");
		add(Sidebar.left(raidSection));
		SidebarSection preparationSection = accordion.create("preparation", "Pre-fight preparation");
		preparationSection.setToolTipText("Specs and defence drains landed before the fight");
		addRows(preparationSection, "autoSpecs", "specVulnerability", "specTomeOfWater", "specElderMaul", "specDwh",
			"specEmberlight", "specArclight", "specTonalztics", "specBgsDamage", "specSeercullDamage", "specAyakDamage");
		add(Sidebar.left(preparationSection));
		refresh();
	}

	private void addRows(SidebarSection section, String... keys)
	{
		for (String key : keys)
		{
			section.getContent().add(settingRows.add(key));
		}
	}

	/** Match the encounter rules used by the calculation, without changing saved assumptions. */
	void setTarget(Summary summary)
	{
		target = summary == null ? new Monster() : targetOf(summary);
		refresh();
	}

	/** The id, name and tags the encounter rules read, without loading the variant's full stats. */
	static Monster targetOf(Summary summary)
	{
		Monster target = new Monster();
		target.setId(summary.getId());
		target.setName(summary.getName());
		target.setAttributes(summary.getAttributes().stream().map(name ->
		{
			Monster.Attribute attribute = new Monster.Attribute();
			attribute.setName(name);
			return attribute;
		}).collect(Collectors.toList()));
		return target;
	}

	/** Dims the options this target or the options above them leave unused; every option stays in view. */
	private void updateVisibility()
	{
		RaidScaling.Raid raid = RaidScaling.raid(target);
		boolean raids = raid != RaidScaling.Raid.NONE;
		String toa = raid == RaidScaling.Raid.TOA ? null : "Only for Tombs of Amascut";
		dim("autoRaid", raids ? null : "Only for raids");
		dim("raidPartySize", raids ? null : "Only for raids");
		dim("toaRaidLevel", toa);
		dim("toaPathLevel", toa != null ? toa : RaidScaling.toaPath(target) ? null : "Only for the Tombs of Amascut path bosses");
		dim("coxChallengeMode", raid == RaidScaling.Raid.COX ? null : "Only for Chambers of Xeric");
		dim("miningLevel", raid == RaidScaling.Raid.COX && target.getName().contains("guardian") ? null
			: "Only for the Chambers of Xeric guardians");
		dim("killsPerTrip", raids ? "Not for raids: the raid hands out supplies"
			: TripSupplies.oneRun(target) ? "Not for this fight: it is one run" : null);
		dim("aoeTargets", selected("aoe") ? null : "Turn on Enable AoE first");
		dim("godItems", GodWarsProtection.gods(target).isEmpty() ? "Only for God Wars Dungeon bosses" : null);
		boolean wilderness = selected("wilderness");
		dim("limitWildernessRisk", wilderness ? null : "Turn on In Wilderness first");
		String risk = !wilderness ? "Turn on In Wilderness and Limit expensive items first"
			: selected("limitWildernessRisk") ? null : "Turn on Limit expensive items first";
		dim("maxExpensiveItems", risk);
		dim("expensiveItemThreshold", risk);
		dim("maxTotalRisk", risk);
		dim("forinthrySurge", !target.getName().contains("revenant") ? "Only for revenants"
			: wilderness ? null : "Turn on In Wilderness first");
		dim("specTomeOfWater", selected("specVulnerability") ? null : "Turn on Vulnerability first");
		accordion.summarise(settingRows);
		revalidate();
		repaint();
	}

	private void dim(String key, String reason)
	{
		settingRows.dim(key, reason);
	}

	private JComponent control(String key)
	{
		return settingRows.control(key);
	}

	private boolean selected(String key)
	{
		return settingRows.selected(key);
	}

	/** Synchronise saved values without triggering another search. */
	void refresh()
	{
		settingRows.refresh();
		// The search turns Wilderness on for these targets whatever is saved, so show that instead.
		boolean wildernessOnly = WildernessTargets.only(target.getName());
		JCheckBox wilderness = (JCheckBox) control("wilderness");
		wilderness.setEnabled(!wildernessOnly);
		wilderness.setToolTipText(wildernessOnly ? "Always on: this target is only in the Wilderness." : wildernessTip);
		if (wildernessOnly)
		{
			wilderness.setSelected(true);
		}
		updateVisibility();
	}
}
