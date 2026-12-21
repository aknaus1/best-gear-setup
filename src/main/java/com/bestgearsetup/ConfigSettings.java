package com.bestgearsetup;

import java.util.*;
import java.util.function.Function;

/**
 * Every setting's getter, in one table shared by search snapshots ({@link Assumptions}) and both settings
 * editors. Bindings are method references, so a renamed or removed getter fails to compile; each one's config key
 * is the name its default reads its value under. AssumptionsTest fails until a new config item is added here.
 */
public final class ConfigSettings {
    /** Every setting's getter, in capture order; reading one from a {@link KeyReader} names its config key. */
    private static final List<Function<Options, Object>> GETTERS = List.of(
        Options::showMenuOption, Options::highlightBankGear, Options::bankHighlightColor,
        Options::highlightInventoryGear, Options::highlightInventorySpec, Options::highlightInventoryOther,
        Options::inventoryHighlightColor, Options::theme, Options::customTheme, Options::fillFood,
        Options::mode, Options::budget, Options::noGe, Options::tradeableOnly, Options::bossesOnly,
        Options::onSlayerTask, Options::preventManualCast, Options::membersItems, Options::ammoCount,
        Options::killsPerTrip, Options::godItems, Options::currentHitpoints,
        Options::wilderness, Options::limitWildernessRisk, Options::maxExpensiveItems,
        Options::expensiveItemThreshold, Options::maxTotalRisk,
        Options::charge, Options::sunfireRunes, Options::kandarinDiary, Options::killSpecials,
        Options::specEnergy, Options::drainSpecs, Options::weaponPoison, Options::forinthrySurge,
        Options::soulreaperStacks, Options::miningLevel,
        Options::raidPartySize, Options::toaRaidLevel, Options::toaPathLevel, Options::coxChallengeMode,
        Options::encounterPhase, Options::aoe, Options::aoeTargets, Options::antifire,
        Options::dmmItems, Options::betaItems, Options::bountyHunterItems, Options::requireAtlatlAmmoRecovery,
        Options::styleStab, Options::styleSlash, Options::styleCrush,
        Options::styleRanged, Options::styleMagic, Options::styleAtlatl, Options::weaponHands, Options::calcMode,
        Options::attackXp, Options::strengthXp, Options::defenceXp,
        Options::fillMode, Options::defenceFocus, Options::fillMargin,
        Options::specVulnerability, Options::specTomeOfWater, Options::specElderMaul, Options::specDwh,
        Options::specEmberlight, Options::specArclight, Options::specTonalztics, Options::specBgsDamage,
        Options::specSeercullDamage, Options::specAyakDamage,
        Options::thrall, Options::activeEncounter, Options::taskMode, Options::autoRaid, Options::autoSpecs,
        Options::locks, Options::excluded, Options::excludedSpellbooks,
        Options::blockedSpells, Options::forcedSpells, Options::excludedPrayers);
    private static final Map<String, Integer> INDICES = new LinkedHashMap<>();
    /** Each setting's value type, taken from its declared default, so overrides are checked when captured. */
    private static final List<Class<?>> TYPES = new ArrayList<>();

    static {
        var reader = new KeyReader();
        for(var getter : GETTERS){
            Object value = getter.apply(reader);
            INDICES.put(reader.key, TYPES.size());
            TYPES.add(value instanceof Enum ? ((Enum<?>) value).getDeclaringClass() : value.getClass());
        }
    }

    /** Returns every default, recording the key each getter reads it under (see Options' private value method). */
    static final class KeyReader implements Options {
        String key;
    }

    private ConfigSettings(){}

    /** Position of a setting, by config key, in captured values. */
    public static int index(String name){
        Integer index = INDICES.get(name);
        if(index == null) throw new IllegalArgumentException("Unknown setting " + name);
        return index;
    }

    /** Replace one captured value, rejecting a value its getter could not return. */
    static void set(Object[] values, String name, Object value){
        int index = index(name);
        Class<?> type = TYPES.get(index);
        // Boolean, int and double settings are primitive getters: null would fail when read.
        if(value == null ? type == Boolean.class || type == Integer.class || type == Double.class : !type.isInstance(value))
            throw new IllegalArgumentException("Setting " + name + " cannot be " + value);
        values[index] = value;
    }

    /** Getter for a stored config key. A key without a binding fails before an editor is half built. */
    public static Function<Options, Object> getter(String key){ return GETTERS.get(index(key)); }

    /** Every setting's current value, in table order; each getter is called once. */
    public static Object[] capture(Options config){
        if(config instanceof Assumptions) return ((Assumptions) config).copy();
        return GETTERS.stream().map(getter -> getter.apply(config)).toArray();
    }
}
