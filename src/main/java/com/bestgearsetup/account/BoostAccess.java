package com.bestgearsetup.account;

import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import java.util.*;
import java.util.function.Predicate;
import net.runelite.client.game.ItemVariationMapping;
import static net.runelite.api.gameval.ItemID.*;

/**
 * Which stat boosts (potions, hearts) a search may assume when the potion choice is "best".
 * Owned items only uses boosts the player owns (Inventory + equipped only, those carried); Owned + budget adds anything tradeable (boosts are
 * not counted against the budget); Best in slot assumes every boost. Any dose counts as owning a
 * potion, and a divine potion counts as its ordinary version. Raid supplies (overloads, smelling salts) are handed
 * out inside the raid, so they need no ownership. Excluded items leave any of them out.
 */
public final class BoostAccess {
    /** The skills a potion can boost, each with the combat class whose potion setting applies to it. */
    private static final String[] BOOST_SKILLS = {"attack", "strength", "ranged", "magic"};
    private static final Combat[] BOOST_CLASSES = {Combat.MELEE, Combat.MELEE, Combat.RANGED, Combat.MAGIC};

    /** Divine variants, keyed by the ordinary potion's 4-dose id in the bundled potion table. */
    private static final Map<Integer, Integer> DIVINE = Map.of(_4DOSE2COMBAT, _4DOSEDIVINECOMBAT,
        _4DOSE2ATTACK, _4DOSEDIVINEATTACK, _4DOSE2STRENGTH, _4DOSEDIVINESTRENGTH,
        _4DOSERANGERSPOTION, _4DOSEDIVINERANGE, _4DOSE1MAGIC, _4DOSEDIVINEMAGIC,
        _4DOSEBATTLEMAGE, _4DOSEDIVINEBATTLEMAGE, _4DOSEBASTION, _4DOSEDIVINEBASTION);
    /**
     * Potions that give the same boost, keyed like {@link #DIVINE}: a (super) combat potion is an attack and a
     * strength potion in one.
     */
    private static final Map<Integer, List<Integer>> SAME_BOOST = Map.of(
        _4DOSE2ATTACK, List.of(_4DOSE2COMBAT),
        _4DOSE2STRENGTH, List.of(_4DOSE2COMBAT),
        _4DOSE2COMBAT, List.of(_4DOSE2ATTACK, _4DOSE2STRENGTH),
        _4DOSE1ATTACK, List.of(_4DOSECOMBAT),
        STRENGTH4, List.of(_4DOSECOMBAT),
        _4DOSECOMBAT, List.of(_4DOSE1ATTACK, STRENGTH4));
    /** Boosts that cannot be bought. */
    private static final Set<Integer> UNTRADEABLE = Set.of(IMBUED_HEART, SATURATED_HEART);

    private BoostAccess(){}

    /** @param owned owned item ids, expanded so that any dose of a potion includes its 4-dose id */
    public static Predicate<Potion> allowed(SearchMode mode, Set<Integer> owned){
        switch(mode){
            case OWNED_ONLY:
            case INVENTORY_ONLY: return p -> p.isRaidSupply() || owns(p, owned);
            case BUDGET: return p -> p.isRaidSupply() || !UNTRADEABLE.contains(p.getId()) || owns(p, owned);
            default: return p -> true;
        }
    }

    /**
     * The strongest antifire not in {@code excluded}: owned (either version, extended or not) when the search only
     * uses owned items, otherwise bought. With none owned an owned-items search still assumes the ordinary potion,
     * as a dragon fight without one has no setup at all.
     */
    public static Antifire antifire(SearchMode mode, Set<Integer> owned, Set<Integer> excluded){
        boolean buys = mode == SearchMode.BUDGET || mode == SearchMode.UNLIMITED;
        for(var potion : new Antifire[]{Antifire.SUPER, Antifire.REGULAR})
            if(!excluded.contains(potion.getItemId()) && (buys || owned.contains(potion.getItemId())
                || owned.contains(potion.getExtendedId())))
                return potion;
        return excluded.contains(Antifire.REGULAR.getItemId()) ? Antifire.NONE : Antifire.REGULAR;
    }

    /**
     * For finding the boost in the bank: the potion's 4-dose id first, then its other doses, its divine version and
     * potions giving the same boost (super combat for super attack, and the reverse).
     */
    public static Set<Integer> itemIds(Potion potion){
        Set<Integer> ids = new LinkedHashSet<>();
        addDoses(ids, potion.getId());
        for(int same : SAME_BOOST.getOrDefault(potion.getId(), Collections.emptyList()))
            addDoses(ids, same);
        return ids;
    }

    /** The potion giving both boosts, e.g. super combat for super attack and super strength; null when none does. */
    public static Integer combined(int potion, int other){
        List<Integer> covers = SAME_BOOST.getOrDefault(other, Collections.emptyList());
        for(int same : SAME_BOOST.getOrDefault(potion, Collections.emptyList()))
            if(covers.contains(same)) return same;
        return null;
    }

    private static void addDoses(Set<Integer> ids, int potion){
        addFamily(ids, potion);
        Integer divine = DIVINE.get(potion);
        if(divine != null) addFamily(ids, divine);
    }

    /** Every dose of a potion, the 4-dose first and then the others highest first. */
    public static List<Integer> doseIds(int fourDose){
        Set<Integer> ids = new LinkedHashSet<>();
        addFamily(ids, fourDose);
        return new ArrayList<>(ids);
    }

    /** The 4-dose id, then the other doses highest first: their ids rise as the dose falls, (3) to (1). */
    private static void addFamily(Set<Integer> ids, int fourDose){
        ids.add(fourDose);
        // RuneLite's variation order is unspecified.
        ids.addAll(new TreeSet<>(ItemVariationMapping.getVariations(ItemVariationMapping.map(fourDose))));
    }

    static boolean owns(Potion potion, Set<Integer> owned){
        Integer divine = DIVINE.get(potion.getId());
        return owned.contains(potion.getId()) || divine != null && owned.contains(divine);
    }

    /** Boosted Attack, Strength, Ranged and Magic in the order used by the combat context. */
    public static int[] boostedLevels(Game data, Levels levels, Monster monster, Predicate<Potion> boosts){
        var boosted = boostBases(levels);
        for(int i = 0; i < boosted.length; i++)
            boosted[i] = PotionChoice.boostedLevel(data, BOOST_SKILLS[i], boosted[i], boosts, monster);
        return boosted;
    }

    /** Potions to show by combat class. Omit classes for which no potion was available. */
    public static Map<Combat, List<Potion>> potionsUsed(Game data, Levels levels, Monster target, Predicate<Potion> boosts){
        Map<Combat, List<Potion>> out = new EnumMap<>(Combat.class);
        var base = boostBases(levels);
        var picks = new Potion[base.length];
        for(int i = 0; i < base.length; i++)
            picks[i] = PotionChoice.resolve(data, BOOST_SKILLS[i], base[i], boosts, target);
        preferCombined(data, base, boosts, picks);
        for(int i = 0; i < base.length; i++){
            Potion p = picks[i];
            if(p == null) continue;
            List<Potion> list = out.computeIfAbsent(BOOST_CLASSES[i], k -> new ArrayList<>());
            // Only Attack and Strength share a class. For one combat potion keep the Strength boost the atlatl uses.
            if(!list.isEmpty() && list.get(0).getId() == p.getId()) list.set(0, p);
            else list.add(p);
        }
        return out;
    }

    /**
     * A (super) combat potion in place of the attack and strength potions it matches, when allowed and as strong in
     * both: one bottle and one inventory slot instead of two.
     */
    private static void preferCombined(Game data, int[] base, Predicate<Potion> boosts, Potion[] picks){
        if(picks[0] == null || picks[1] == null) return;
        Integer combo = combined(picks[0].getId(), picks[1].getId());
        if(combo == null) return;
        Potion attack = potion(data, BOOST_SKILLS[0], combo);
        Potion strength = potion(data, BOOST_SKILLS[1], combo);
        if(attack != null && strength != null && boosts.test(attack) && boosts.test(strength)
            && attack.boost(base[0]) >= picks[0].boost(base[0]) && strength.boost(base[1]) >= picks[1].boost(base[1])){
            picks[0] = attack;
            picks[1] = strength;
        }
    }

    private static Potion potion(Game data, String skill, int id){
        return data.getPotions(skill).stream().filter(p -> p.getId() == id).findFirst().orElse(null);
    }

    /** Base levels of the boosted skills, in the order of {@link #BOOST_SKILLS}. */
    private static int[] boostBases(Levels levels){
        return new int[]{levels.getAttack(), levels.getStrength(), levels.getRanged(), levels.getMagic()};
    }
}
