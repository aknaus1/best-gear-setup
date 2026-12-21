package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import java.util.*;
import lombok.*;

@Value
@Builder(toBuilder = true)
public class Limits {
    SearchMode mode;
    /** Maximum GP to spend on items not already owned (BUDGET mode only). */
    long budget;
    /** No GE: when set, a budget or best-in-slot search buys only what a shop stocks. */
    ShopStock shopStock;
    /** Tradeable only: a best-in-slot search without No GE leaves out gear that can't be bought, unless owned. */
    boolean tradeableOnly;
    /** Limit all equipped expensive items for a Wilderness search, including owned gear. */
    boolean wildernessRiskLimited;
    @Builder.Default
    int maxExpensiveItems = 3;
    /** An item at or above this acquisition value plus PvP repair fee is expensive; unknown values count too. */
    @Builder.Default
    long expensiveItemThreshold = 1_000_000;
    /** Most GP the items beyond the kept {@link #maxExpensiveItems} may lose together on death; 0 is no cap. */
    long maxTotalRisk;
    /** Lower-case spellbook names the player may autocast from: standard, ancient, arceuus. */
    Set<String> spellbooks;
    /** Blocked and forced spells to apply when selecting autocast spells. */
    @Builder.Default
    SpellFilter spellFilter = SpellFilter.NONE;
    /** How many setups to return per combat class. */
    @Builder.Default
    int resultsPerClass = 3;

    /** Attack types that may be used. */
    @Builder.Default
    Set<Style.Type> styles = EnumSet.allOf(Style.Type.class);
    @Builder.Default
    WeaponHands weaponHands = WeaponHands.ANY;
    @Builder.Default
    CalcMode calcMode = CalcMode.DPS;

    /** Experience filter: styles granting a disallowed experience type are never used. */
    @Builder.Default
    boolean attackXp = true;
    @Builder.Default
    boolean strengthXp = true;
    @Builder.Default
    boolean defenceXp = true;

    /** False restricts to free-to-play items. */
    @Builder.Default
    boolean membersItems = true;
    /** Optional world-specific equipment is excluded unless explicitly enabled. */
    boolean dmmItems, betaItems, bountyHunterItems;
    /**
     * Ranged attacks firing ammunition an Ava's device recovers must wear an Ava's device or quiver; special-attack
     * switches are exempt. Name retained for saved-setting compatibility.
     */
    @Builder.Default
    boolean requireAtlatlAmmoRecovery = true;
    /** Spells are only autocast, never cast by hand. */
    boolean preventManualCast;

    @Builder.Default
    FillMode fillMode = FillMode.NONE;
    @Builder.Default
    DefenceFocus defenceFocus = DefenceFocus.TARGET;
    /** How much DPS (percent) may be given up to fit fill items. */
    double fillMarginPercent;

    /** Use special attacks during the kill, switching to the best spec weapon in the same combat class. */
    boolean killSpecials;
    @Builder.Default
    SpecEnergy specEnergy = SpecEnergy.REGENERATION;
    /** How landed stat drains from those specs count. */
    @Builder.Default
    DrainSpecs drainSpecs = DrainSpecs.EXPECTED;

    /** Number of arrows / bolts / darts to price in the budget; 0 ignores ammo cost. */
    int ammoCount;

    /** Distance from the nearest monster tile; 0 uses the encounter's minimum reach. */
    int targetDistance;

    @Builder.Default
    Antifire antifire = Antifire.REGULAR;
    @Builder.Default
    boolean protectMagic = true;
    /** The Elite Kourend & Kebos Diary removes the Karuulm Slayer Dungeon's heat-protection boots requirement. */
    boolean kourendEliteDiary;
    /** The selected target is in Karuulm, or the search plans a matching Karuulm assignment. */
    boolean karuulmDungeon;

    @Builder.Default
    Map<Slot, Lock> locks = Collections.emptyMap();
    @Builder.Default
    Set<Integer> excluded = Collections.emptySet();
}
