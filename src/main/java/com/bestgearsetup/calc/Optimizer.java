package com.bestgearsetup.calc;

import com.bestgearsetup.data.*;
import com.google.gson.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
import lombok.*;
import net.runelite.api.gameval.ItemID;
import static com.bestgearsetup.data.Slot.*;
import static java.lang.Math.*;
import static java.util.Collections.*;
import static java.util.Comparator.*;
import static java.util.stream.Collectors.*;
import static com.bestgearsetup.calc.Weapons.*;
import static com.bestgearsetup.calc.Mitigation.*;
import static com.bestgearsetup.calc.Effects.*;

/**
 * Searches for the best setup per combat class under the owned-items / budget rules and the
 * user's constraints (styles, experience, locks, exclusions...).
 *
 * <p>Each weapon is solved exactly ({@link #exactWeapon}): plain gear changes the score only through a few bonus
 * totals and never lowers it as one rises, so the slots are combined keeping only loadouts no other matches in every
 * total at no more cost, around each choice of effect gear and whole set, and the survivors are scored by the
 * calculator with each allowed stance or spell. The kill's specials are added afterwards; the strongest weapons also
 * finish their next-best choices ({@link #ALTERNATIVES}).
 *
 * <p>Per-slot candidates are pruned to items no other item dominates in every damage bonus, price
 * and expensive-item status, plus items with special effects. Once the best setups are chosen, slots
 * that add nothing can be filled with prayer or defence items (optionally trading a small DPS margin).
 */
public class Optimizer {
    private static final double EPS = 1e-9;
    /** Slot.values() copies the array on every call; the per-setup loops share this one. */
    private static final Slot[] SLOTS = Slot.values();
    /**
     * The search maximises the ordinary attacks, but the kill's specials can favour another option or effect gear:
     * the strongest few weapons also finish this many of their next-best choices (each option group's and each effect
     * gear's best) within this share of their best score, keeping whichever is fastest with its specials.
     */
    private static final int ALTERNATIVES = 3, ALTERNATIVE_WEAPONS = 10;
    private static final double ALTERNATIVE_SHARE = 0.03;
    /**
     * How far below the best score an option's bound must be to skip it. Far above {@link #EPS} times the number of
     * options, so an option skipped this way can't have changed which of the others wins a near tie.
     */
    private static final double BOUND_MARGIN = 1e-6;
    /** Weight that makes the calc-mode metric dominate DPS, which only breaks ties. */
    private static final double PRIMARY_WEIGHT = 1e6;
    /**
     * Relative change in a damage rate or the calc mode's figure below which a piece of equipment makes no meaningful
     * difference to a setup, so it isn't worth wearing or buying ({@link #prune}).
     */
    private static final double MEANINGFUL_BENEFIT = 1e-6;
    /** Share of your Hitpoints a target's max hit reaches to count as hitting hard ({@link #hardHitter}). */
    private static final double HARD_HIT_SHARE = 0.25;

    /** Every defence bonus, summed. */
    private static final ToDoubleFunction<Gear> ALL_DEFENCES =
        i -> i.getStabDef() + i.getSlashDef() + i.getCrushDef() + i.getMagicDef() + i.getRangedDef();
    /** Gear whose effects the calculator reads by name, so it stays a candidate whatever its bonuses. */
    private static final Names.NameList SPECIAL_GEAR = Names.list("special gear");
    private static final Names.NameList MAGIC_ONLY_GEAR = Names.list("magic-only gear");
    /** The plain god staves cast their god spell, but can't autocast it (each spell's OSRS Wiki page). */
    private static final Names.NameList HAND_CAST_STAVES = Names.list("hand-cast god staves");
    private static final Names.NameList VENOM_HELMS = Names.list("venom helms");
    /** Sets whose effect needs every piece, worn whole by the search ({@link #wholeSets}). */
    private static final JsonArray SETS = Names.rows("optimizer sets");
    /** Bonuses a total can read; {@link #ABOVE} plus ten times one attack bonus plus another is how far it leads. */
    private static final int STAB = 1, SLASH = 2, CRUSH = 3, RANGED = 4, MAGIC = 5, MELEE_STR = 6, RANGED_STR = 7,
        MAGIC_STR = 8, DEFENCE = 9, ABOVE = 100;
    /** Each total's bonus by code: the defences' sum for {@link #DEFENCE}; after it, each defence and prayer for {@link #noWorseBonuses}. */
    private static final List<ToDoubleFunction<Gear>> STATS = Arrays.asList(null, Gear::getStabBonus, Gear::getSlashBonus,
        Gear::getCrushBonus, Gear::getRangedBonus, Gear::getMagicBonus, Gear::getMeleeStr, Gear::getRangedStr, Gear::getMagicStr,
        i -> i.getStabDef() + i.getSlashDef() + i.getCrushDef() + i.getRangedDef(), Gear::getStabDef, Gear::getSlashDef,
        Gear::getCrushDef, Gear::getRangedDef, Gear::getMagicDef, Gear::getPrayerBonus);
    /** Sets a total's bonus on an imaginary item: the stab defence for {@link #DEFENCE}. */
    private static final List<ObjDoubleConsumer<Gear>> SETTERS = Arrays.asList(null, (i, v) -> i.setStabBonus((int) v),
        (i, v) -> i.setSlashBonus((int) v), (i, v) -> i.setCrushBonus((int) v), (i, v) -> i.setRangedBonus((int) v),
        (i, v) -> i.setMagicBonus((int) v), (i, v) -> i.setMeleeStr((int) v), (i, v) -> i.setRangedStr((int) v),
        Gear::setMagicStr, (i, v) -> i.setStabDef((int) v));

    private final Game data;
    private final Context ctx;
    /** The fight with a special attack being thrown. */
    private final Context specCtx;
    private final Limits settings;
    private final boolean budgeted;
    /** What the search may wear and what it costs. */
    @Getter private final Access access;
    private final Map<Combat, List<Gear>> specWeapons = new EnumMap<>(Combat.class);
    private final Map<Combat, Map<Gear, List<Option>>> specOptions = new EnumMap<>(Combat.class);
    /**
     * Special attacks scored by {@link #strongest}, for the whole search: setups found for different weapons often
     * share their armour, and so hold the same spec loadouts.
     */
    private final Map<Outfit, Dps> specResults = new HashMap<>();
    /** Per weapon, the best setups for each option and effect gear worth finishing ({@link #exactWeapon}). */
    private final Map<Gear, List<Found>> alternatives = new IdentityHashMap<>();
    /** The search behind each setup found, to search again around its effect gear. */
    private final Map<Outfit, Exact> origins = new IdentityHashMap<>();
    private final Map<Gear, Boolean> setPieces = new IdentityHashMap<>();
    /** Per weapon and {@link #optionKey}, whether each item is effect gear. */
    private final Map<Gear, Map<String, Map<Gear, Boolean>>> effectItems = new IdentityHashMap<>();
    private Combat boundClass;
    /** The running search's cancellation, polled inside each weapon's search too. */
    private BooleanSupplier cancelled = () -> false;
    /** The searched class's candidate shields, offered as an off-hand for one-handed spec weapons. */
    private List<Gear> specShields = emptyList();
    private final Levels levels;
    private final Monster monster;
    /** Spells that pass the search-wide gates, before each weapon's autocast restrictions. */
    private final List<Spell> autocastableSpells;
    /** Targets rewarding an attack bonus above the others ({@link #totals}). */
    private final boolean araxyte, hueyTail;
    // Whether the target demands protective equipment is fixed for the search; only the setup varies.
    private final boolean slayerEquipmentRequired;
    // Fire protection is required wherever it applies and something usable gives it; null until first asked.
    private Boolean fireProtectionRequired;
    // Without full protection (antifire excluded or unowned), a usable fire shield is still required to cut the breath.
    private boolean fireShieldRequired;
    // An ammunition recovery cape is required only when the setting is on and one could be worn here, cape lock included.
    // Decided on first use, so a search that never asks doesn't scan the capes; null until then.
    private Boolean recoveryRequired;
    // Whether chaos gauntlets could be worn, which keeps bolt spells in the search; null until first asked.
    private Boolean chaosGauntlets;
    private List<ToDoubleFunction<Gear>> tieOrder;
    /** Tests turn this off to compare the search against one that scores every spell. */
    static boolean pruneSpells = true;

    /**
     * @param owned         whether the player owns an item id (bank, inventory, worn or marked owned)
     * @param ownedQuantity units of an item id held; ammunition beyond this is bought for the ammo quantity
     * @param priceFn       acquisition cost of an item, including tradable components of untradeables
     */
    public Optimizer(Game data, Context ctx, Limits settings, IntPredicate owned,
        IntToLongFunction ownedQuantity, ToLongFunction<Gear> priceFn){
        this.data = data;
        this.ctx = ctx.withFightOptions(ctx.getAoeTargets(), settings.getTargetDistance());
        specCtx = this.ctx.withModifiers(this.ctx.getModifiers().toBuilder().specialAttack(true).build());
        this.settings = settings;
        budgeted = settings.getMode() == SearchMode.BUDGET;
        this.levels = ctx.getLevels();
        this.monster = ctx.getMonster();
        access = new Access(data, settings, levels, monster, owned, ownedQuantity, priceFn);
        this.autocastableSpells = settings.getSpellbooks() == null ? emptyList()
            : SpellRules.autocastSpells(data, this.ctx.getMagic(), monster, settings);
        this.slayerEquipmentRequired = SlayerEquipment.applies(monster, settings);
        this.araxyte = named(monster, "acidic araxyte") || named(monster, "mirrorback araxyte");
        this.hueyTail = hueyTail(monster);
    }

    /**
     * Best setups for one combat class, best first, one per weapon, reporting the fraction of work done (0 to 1,
     * never decreasing) on the calling thread. Each weapon solved or finished counts as one step.
     */
    public List<Setup> optimize(Combat cls, BooleanSupplier cancelled, DoubleConsumer progress){
        if(!EncounterImmunities.classAllowed(monster, cls)){
            progress.accept(1);
            return emptyList();
        }
        var candidates = candidates(cls);
        this.cancelled = cancelled;
        boundClass = cls;
        alternatives.clear();
        origins.clear();
        specShields = candidates.getOrDefault(SHIELD, emptyList());
        var weapons = weapons(cls);
        var steps = new Steps(progress, weapons.size() * 2);
        List<Found> found = new ArrayList<>();
        for(Gear weapon : weapons){
            if(cancelled.getAsBoolean()) return emptyList();
            Found f = exactWeapon(weapon, cls, candidates);
            if(f != null) found.add(f);
            steps.step();
        }
        found.sort(comparingDouble((Found f) -> -f.getScore()).thenComparingLong(Found::getCost));
        steps.total(weapons.size() + found.size());
        for(int i = ALTERNATIVE_WEAPONS; i < found.size(); i++)
            alternatives.remove(found.get(i).getLoadout().getWeapon());

        List<Setup> results = new ArrayList<>();
        Map<Setup, Exact> originOf = new IdentityHashMap<>();
        for(Found f : found){
            if(cancelled.getAsBoolean()) return emptyList();
            Gear weapon = f.getLoadout().getWeapon();
            // The kill's specials can favour another option or effect gear than the ordinary attacks do.
            Setup kept = null;
            Exact origin = null;
            for(Found tried : alternatives.getOrDefault(weapon, singletonList(f))){
                Exact from = origins.get(tried.getLoadout());
                Setup r = finish(tried.getLoadout(), cls);
                if(faster(r, kept)){
                    kept = r;
                    origin = from;
                }
            }
            // Its special can favour other gear around the same effect gear, e.g. a crush bonus for the elder maul.
            if(kept != null && kept.getSpecial() != null && origin != null && alternatives.containsKey(weapon)){
                for(Outfit trade : specialTrades(origin, kept.getSpecial())){
                    Setup r = finish(trade, cls);
                    if(faster(r, kept)) kept = r;
                }
            }
            if(kept != null){
                results.add(kept);
                originOf.put(kept, origin);
            }
            steps.step();
        }
        // Filling can lower different setups by different amounts; rank the equipment actually returned.
        Comparator<Setup> rank = comparingDouble((Setup r) -> -metric(r.getDps())).thenComparing(this::tieCompare);
        results.sort(rank);
        // Only the setups returned (and any tied with the last) are finished further: pruning changes no rate, only cost.
        int returned = min(max(0, settings.getResultsPerClass()), results.size()), finished = returned;
        while(finished > 0 && finished < results.size()
            && abs(metric(results.get(finished).getDps()) - metric(results.get(returned - 1).getDps())) <= EPS)
            finished++;
        for(int i = 0; i < finished; i++){
            if(cancelled.getAsBoolean()) return emptyList();
            // They wear the cheapest gear as good as the one found ({@link #cheapest}).
            Exact origin = originOf.get(results.get(i));
            Setup kept = results.get(i);
            for(Exact e : origin == null ? Collections.<Exact>emptyList() : origin.ties){
                cheapest(e);
                Setup r = finish(e.loadout.copy(), cls);
                kept = faster(r, kept) ? r : kept;
            }
            Setup r = origin == null || !cheapest(origin) ? null : finish(origin.loadout.copy(), cls);
            results.set(i, pruned(faster(r, kept) ? r : kept, cls));
        }
        results = results.subList(0, finished);
        results.sort(rank);
        return new ArrayList<>(results.subList(0, returned));
    }

    /** Whether {@code r} has a higher figure than {@code kept} (or none), or ties it and comes first in {@link #tieCompare}. */
    private boolean faster(Setup r, Setup kept){
        if(r == null || kept == null) return r != null;
        return better(metric(r.getDps()), tieCompare(r, kept), metric(kept.getDps()), 0);
    }

    /**
     * Setups with the same figure: the {@link #tieOrder} bonuses summed over the worn gear (higher first), then less GP.
     */
    private int tieCompare(Setup a, Setup b){
        return tieCompare(a.getLoadout(), a.getBuyCost(), b.getLoadout(), b.getBuyCost());
    }

    private int tieCompare(Outfit a, long costA, Outfit b, long costB){
        for(var bonus : tieOrder()){
            double d = worn(b, bonus) - worn(a, bonus);
            if(abs(d) > EPS) return d > 0 ? 1 : -1;
        }
        return Long.compare(costA, costB);
    }

    private static double worn(Outfit l, ToDoubleFunction<Gear> bonus){
        double total = 0;
        for(Slot slot : SLOTS){
            Gear item = l.get(slot);
            total += item == null ? 0 : bonus.applyAsDouble(item);
        }
        return total;
    }

    /**
     * What breaks ties between items (and setups) of the same DPS before cost: the Fill with bonus first, then the
     * other. Leaving slots empty, defence comes first against a {@link #hardHitter} and prayer elsewhere.
     */
    private List<ToDoubleFunction<Gear>> tieOrder(){
        if(tieOrder == null){
            var mode = settings.getFillMode();
            var prayer = fillMetric(FillMode.PRAYER);
            var defence = fillMetric(FillMode.DEFENCE);
            tieOrder = mode == FillMode.DEFENCE || mode == FillMode.NONE && hardHitter()
                ? Arrays.asList(defence, prayer) : Arrays.asList(prayer, defence);
        }
        return tieOrder;
    }

    /**
     * Whether one of the target's attacks that armour can block (not typeless, not dragonfire) hits at least
     * {@link #HARD_HIT_SHARE} of your Hitpoints.
     */
    private boolean hardHitter(){
        var attacks = monster.getAttackStyles();
        return attacks != null && attacks.entrySet().stream().anyMatch(e -> e.getValue() != null && !e.getValue().isTypeless()
            && !e.getKey().equals("dragonfire") && e.getValue().getMaxHit() >= HARD_HIT_SHARE * levels.getHitpoints());
    }

    /**
     * The found equipment filled, with the kill's specials; null when it deals no damage. Tie swaps ({@link #fill})
     * are undone when the setup without them does better with its specials: a dearer tied item can leave no budget or
     * risk allowance for the spec weapon. Owned items cost nothing, so only bought ones can.
     */
    private Setup finish(Outfit l, Combat cls){
        Outfit untied = l.copy();
        var filled = fill(l);
        boolean tied = false;
        for(Slot slot : SLOTS){
            if(filled.contains(slot)) untied.set(slot, l.get(slot));
            tied |= untied.get(slot) != l.get(slot);
        }
        Setup r = finished(l, cls, filled);
        Setup u = tied && plansSpecials() ? finished(untied, cls, filled) : null;
        return faster(u, r) ? u : r;
    }

    private Setup finished(Outfit l, Combat cls, Set<Slot> filled){
        var dps = calculate(l);
        return dps.getDps() <= 0 || !access.withinWildernessRisk(l) ? null : withSpecial(l, cls, filled, dps);
    }

    private Setup withSpecial(Outfit l, Combat cls, Set<Slot> filled, Dps dps){
        var specced = special(l, cls, dps, access.cost(l));
        if(specced != null && specced.getWorn() != l){
            // Lightbearer replaced the ring.
            l = specced.getWorn();
            filled = EnumSet.copyOf(filled.isEmpty() ? EnumSet.noneOf(Slot.class) : filled);
            filled.remove(RING);
        }
        return result(cls, l, specced == null ? dps : specced.getResult(), filled, specced == null ? null : specced.getPlan());
    }

    private Setup result(Combat cls, Outfit l, Dps dps, Set<Slot> filled, SpecialPlan plan){
        var support = SupportSpell.assumed(l, ctx);
        return new Setup(cls, l, dps, access.cost(l) + (plan == null ? 0 : plan.getExtraCost()),
            access.unpricedItems(l) + (plan == null ? 0 : plan.getUnpricedItems()), filled,
            support, plan, support.contains(SupportSpell.THRALL) ? ctx.getThrall() : null);
    }

    /**
     * The setup without what changes no rate: pruned for the ordinary attacks, its spec chosen again with that lighter
     * setup's cost and Wilderness risk (a piece doing nothing can leave no room for a spec weapon), then pruned for the
     * spec kept.
     */
    private Setup pruned(Setup found, Combat cls){
        Outfit l = found.getLoadout().copy();
        prune(l, found.getFilledSlots(), null);
        Setup again = withSpecial(l, cls, found.getFilledSlots(), calculate(l));
        Setup kept = faster(again, found) ? again : found;
        Outfit worn = kept.getLoadout().copy();
        prune(worn, kept.getFilledSlots(), kept.getSpecial());
        return result(cls, worn, kept.getDps(), kept.getFilledSlots(), kept.getSpecial());
    }

    // ------------------------------------------------------------ what-if swaps

    /**
     * What-if swaps for a found setup: up to {@code count} items {@code slot} could hold instead (a blowpipe's darts in
     * the ammo slot), each as the setup with it swapped in, its figure recalculated and its specials planned again. The
     * best by the ordinary attacks' DPS are chosen, ties going by {@link #tieCompare}. Items the search couldn't own or
     * afford are offered too; excluded items, requirements, two-handed weapons, ammunition and the encounter's
     * protection rules still apply, as does the Wilderness risk limit. Items with the worn one's DPS are listed too;
     * one tied with an item before it in DPS, prayer and defence is left out. A weapon swap keeps the worn ammunition
     * when it fits, else takes the best the search could use, and attacks with its best allowed style.
     *
     * <p>With a non-blank {@code search}, every item for the slot whose name contains it, whatever its style.
     */
    public List<Setup> swaps(Setup setup, Slot slot, int count, String search){
        Combat cls = setup.getCombatClass();
        bind(cls);
        Outfit worn = setup.getLoadout();
        String query = search.trim().toLowerCase(Locale.ROOT);
        List<Found> found = new ArrayList<>();
        // Wearable items for the slot, whatever the budget or ownership: none for the shield beside a two-handed weapon.
        Gear weapon = worn.getWeapon();
        for(Gear item : slot == SHIELD && weapon.isTwoHanded() ? Collections.<Gear>emptyList()
            : withoutCosmeticCopies(data.getItems(slot).stream()
                .filter(item -> (slot == WEAPON ? supports(item, cls) : slot != AMMO || ammoFits(weapon, item))
                    && access.equipmentAllowed(item) && levels.canEquip(item)).collect(toList()))){
            if(!item.getName().toLowerCase(Locale.ROOT).contains(query)) continue;
            Outfit l = item == worn.get(slot) || item == worn.getLoadedAmmo() ? null : swapped(worn, slot, item, cls);
            double score = l == null ? 0 : calculate(l).getDps();
            if(score > 0) found.add(new Found(l, score, access.cost(l)));
        }
        found.sort(comparingDouble((Found f) -> -f.getScore())
            .thenComparing((a, b) -> tieCompare(a.getLoadout(), a.getCost(), b.getLoadout(), b.getCost())));
        for(int i = found.size() - 1; i > 0 && query.isEmpty(); i--){
            Found a = found.get(i - 1);
            Found b = found.get(i);
            if(abs(a.getScore() - b.getScore()) <= EPS && tieCompare(a.getLoadout(), 0, b.getLoadout(), 0) == 0)
                found.remove(i);
        }
        List<Setup> out = new ArrayList<>();
        for(Found f : found.subList(0, min(max(0, count), found.size())))
            out.add(swapped(setup, f.getLoadout(), cls, slot));
        return out;
    }

    /**
     * {@code best} wearing what the player has wherever that keeps its rates and calc-mode figure, so it differs from
     * the shown setup only where its own gear raises them; null when no slot changes. Each slot whose item {@code has}
     * rejects tries {@code shown}'s item, then the owned items in {@link #tieOrder}. The weapon only changes for an
     * owned version of it ({@link CosmeticVariants#equivalent}), and the ammunition only when both wield the same weapon.
     */
    public Setup keepingTies(Setup best, Setup shown, Predicate<Gear> has){
        Combat cls = best.getCombatClass();
        bind(cls);
        Outfit l = best.getLoadout().copy(), mine = shown.getLoadout();
        var target = calculate(l);
        var order = tieOrder();
        boolean changed = false;
        for(Slot slot : SLOTS){
            Gear theirs = l.get(slot), item = mine.get(slot);
            if(theirs != null && has.test(theirs) || slot == AMMO && l.getWeapon() != mine.getWeapon()
                || slot == SHIELD && l.getWeapon().isTwoHanded())
                continue;
            List<Gear> held = new ArrayList<>();
            for(Gear g : data.getItems(slot)){
                if(g != theirs && has.test(g) && access.equipmentAllowed(g) && levels.canEquip(g)
                    && (slot != WEAPON || CosmeticVariants.equivalent(g, theirs)))
                    held.add(g);
            }
            held.sort((a, b) -> ahead(order, a, 0, b, 0) ? -1 : ahead(order, b, 0, a, 0) ? 1 : 0);
            if(slot != WEAPON && item != theirs) held.add(0, item);
            for(Gear g : held){
                l.set(slot, g);
                if(!differs(target, calculate(l)) && protectedSetup(l) && access.withinWildernessRisk(l)){
                    changed = true;
                    break;
                }
                l.set(slot, theirs);
            }
        }
        return changed ? swapped(best, l, cls, null) : null;
    }

    /** The per-class state {@link #optimize} sets, for recalculations outside a search. */
    private void bind(Combat cls){
        if(boundClass != cls){
            boundClass = cls;
            specShields = candidates(cls).getOrDefault(SHIELD, emptyList());
        }
    }

    /** Whether the weapon can fire the ammunition, or wear it in the ammo slot when it fires nothing (a blessing). */
    private static boolean ammoFits(Gear weapon, Gear ammo){
        return ammo != null && (firesAmmoSlot(weapon) || loadsAmmo(weapon) ? weapon.getAmmunition().contains(ammo.getCombatId())
            : !isAmmunition(ammo));
    }

    /** A copy of the worn setup with the item in the slot, attacking its best way; null when a weapon can't fire. */
    private Outfit swapped(Outfit worn, Slot slot, Gear item, Combat cls){
        if(slot != WEAPON){
            Outfit l = worn.copy();
            if(slot == AMMO && loadsAmmo(l.getWeapon())) l.setLoadedAmmo(item);
            else l.set(slot, item);
            return l;
        }
        Outfit l = specLoadout(worn, item);
        if(l != null && firesAmmoSlot(item) && !ammoFits(item, worn.get(AMMO))){
            var ammo = compatibleAmmo(item, true);
            if(ammo.isEmpty()) return null;
            l.set(AMMO, ammo.get(0));
        }
        return l == null || bestOption(l, options(item, cls, false)) <= 0 ? null : l;
    }

    /**
     * The found setup with the swapped-in gear: the slot is no longer filled for defence, and its specials are planned
     * again, bought on the found setup's spend so an unaffordable swap still keeps them.
     */
    private Setup swapped(Setup setup, Outfit l, Combat cls, Slot slot){
        var dps = calculate(l);
        Set<Slot> filled = EnumSet.noneOf(Slot.class);
        filled.addAll(setup.getFilledSlots());
        filled.remove(slot);
        Specced specced = plansSpecials() ? special(l, cls, dps, min(access.cost(l),
            access.cost(setup.getLoadout())), regen(l)) : null;
        return result(cls, l, specced == null ? dps : specced.getResult(), filled, specced == null ? null : specced.getPlan());
    }

    /** Counts finished steps against a total that may only shrink, so the reported fraction never falls. */
    private static final class Steps {
        private final DoubleConsumer progress;
        private int done, total;

        Steps(DoubleConsumer progress, int total){
            this.progress = progress;
            this.total = total;
            report();
        }

        void step(){
            done++;
            report();
        }

        void total(int total){
            this.total = max(done, min(this.total, total));
            report();
        }

        private void report(){ progress.accept(total <= 0 ? 1 : min(1, (double) done / total)); }
    }

    // ------------------------------------------------------------ exact search

    /** A higher score, or the same score for less GP. */
    private static boolean better(double score, long cost, double bestScore, long bestCost){
        return score > bestScore + EPS || abs(score - bestScore) <= EPS && cost < bestCost;
    }

    /**
     * The weapon's best setup, found exactly. For each ammunition and choice of effect gear (every whole set, and every
     * item whose effect can apply, in its slot), the other slots hold plain items, which change the score only through
     * the few bonus totals an option reads ({@link #totals}) and never lower it as one rises. So, slot by slot, only
     * loadouts no other matches in every total at no more cost and expensive items are kept, and the survivors are
     * scored with each option. Ties keep the cheapest. The best of each option group and effect gear within
     * {@link #ALTERNATIVE_SHARE} are kept as {@link #alternatives}.
     */
    private Found exactWeapon(Gear weapon, Combat cls, Map<Slot, List<Gear>> candidates){
        var options = options(weapon, cls, false);
        boolean fires = firesAmmoSlot(weapon), loads = loadsAmmo(weapon);
        List<Gear> ammo = fires || loads ? compatibleAmmo(weapon, fires) : singletonList(null);
        if(options.isEmpty() || ammo.isEmpty()) return null;
        boolean recovery = recoveryRequired() && firesRecoverableAmmo(weapon, cls);
        List<Slot> free = new ArrayList<>();
        Map<Slot, List<Gear>> choices = new EnumMap<>(Slot.class);
        for(Slot slot : SLOTS){
            Lock lock = settings.getLocks().get(slot);
            // A fill-locked cape is still searched among the recovery capes the weapon needs.
            boolean open = lock == null || recovery && slot == CAPE && lock.getKind() == Lock.Kind.FILL;
            if(slot == WEAPON || slot == AMMO || slot == SHIELD && weapon.isTwoHanded() || !open) continue;
            free.add(slot);
            List<Gear> items = new ArrayList<>();
            items.add(null);
            items.addAll(candidates.get(slot));
            choices.put(slot, items);
        }
        var best = new Exact();
        for(Gear a : ammo){
            var base = new Outfit();
            base.set(WEAPON, weapon);
            // Put locked items / empties in place. Locked slots are then left out of the search.
            for(Slot slot : settings.getLocks().keySet()){
                // A locked ammo slot is handled by compatibleAmmo(): the ammo list is restricted to the locked ammo.
                if(slot == WEAPON || (slot == SHIELD && weapon.isTwoHanded()) || slot == AMMO && fires) continue;
                // EMPTY stays empty; FILL is filled after the search.
                Gear locked = access.lockedItem(slot);
                base.set(slot, locked != null && access.usable(locked) ? locked : null);
            }
            if(fires) base.set(AMMO, a);
            else base.setLoadedAmmo(a);
            if(!budgeted || access.withinBudget(access.cost(base)))
                solveAround(base, free, choices, options, best);
        }
        if(best.loadout == null || calculate(best.loadout).getDps() <= 0) return null;
        List<Found> kept = new ArrayList<>();
        kept.add(new Found(best.loadout, best.score, best.cost));
        best.tried.sort(comparingDouble((Exact e) -> -e.score));
        Exact winner = best.tried.stream().filter(e -> e.loadout == best.loadout).findFirst().orElse(null);
        for(Exact e : best.tried){
            // Without a budget each branch kept only its strongest totals, so branches tied with the best are tried
            // again once they wear their cheapest gear: effect gear adding nothing mustn't win on a dearer plain fill.
            if(winner != null && e != winner && abs(e.score - best.score) <= EPS) winner.ties.add(e);
            if(e.loadout == best.loadout) origins.put(e.loadout, e);
            else if(kept.size() <= ALTERNATIVES && e.score > 0 && e.score >= best.score * (1 - ALTERNATIVE_SHARE)){
                kept.add(new Found(e.loadout, e.score, e.cost));
                origins.put(e.loadout, e);
            }
        }
        // The best gear's other options (a stance the special favours, say) are finished too.
        Exact origin = origins.get(best.loadout);
        List<Found> others = new ArrayList<>();
        for(Option o : origin == null ? Collections.<Option>emptyList() : origin.options){
            if(o.getStyle().equals(best.loadout.getStyle()) && o.getSpell() == best.loadout.getSpell()) continue;
            Outfit other = best.loadout.copy();
            o.apply(other);
            double s = metric(calculate(other));
            if(s > 0 && s >= best.score * (1 - ALTERNATIVE_SHARE))
                others.add(new Found(other, s, best.cost));
        }
        others.sort(comparingDouble((Found f) -> -f.getScore()));
        for(Found f : others.subList(0, min(ALTERNATIVES, others.size()))){
            kept.add(f);
            origins.put(f.getLoadout(), origin);
        }
        alternatives.put(weapon, kept);
        return kept.get(0);
    }

    /**
     * The best loadouts of {@code base} with each free slot holding one of its choices (the empty slot among them), for
     * each of the options, into {@code best}.
     */
    private void solveAround(Outfit base, List<Slot> free, Map<Slot, List<Gear>> choices, List<Option> options, Exact best){
        // Options reading the same totals with the same effect gear share one search.
        Map<List<Object>, List<Option>> groups = new LinkedHashMap<>();
        for(Option o : options){
            o.apply(base);
            List<Object> key = new ArrayList<>(totals(base));
            key.add(optionKey(base));
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(o);
        }
        var sets = wholeSets(base, free, choices);
        for(var group : groups.values()){
            group.get(0).apply(base);
            int[] totals = totals(base).stream().mapToInt(Integer::intValue).toArray();
            var known = effectItems.computeIfAbsent(base.getWeapon(), w -> new HashMap<>())
                .computeIfAbsent(optionKey(base), k -> new IdentityHashMap<>());
            // Effect items that differ only in their bonuses are searched together; the rest are plain.
            Map<Slot, List<Gear>> pools = new EnumMap<>(Slot.class);
            Map<Slot, Collection<List<Gear>>> effects = new EnumMap<>(Slot.class);
            for(Slot slot : free){
                List<Gear> pool = new ArrayList<>();
                Map<String, List<Gear>> alike = new LinkedHashMap<>();
                for(Gear item : choices.get(slot)){
                    if(item != null && known.computeIfAbsent(item, i -> !setPiece(i) && !plain(i, base)))
                        alike.computeIfAbsent(effectKey(base, item), k -> new ArrayList<>()).add(item);
                    else
                        pool.add(item);
                }
                pools.put(slot, pool);
                effects.put(slot, alike.values());
            }
            // Slots offering several kinds of effect gear are fixed first, so the rest can be bounded early.
            List<Slot> order = new ArrayList<>(free);
            order.sort(comparingInt((Slot slot) -> -effects.get(slot).size()));
            var search = new GroupSearch(base, order, pools, effects, totals, group);
            for(var set : sets) search.fixEffects(0, new EnumMap<>(set), best);
        }
    }

    /** What decides which items have an effect besides the weapon ({@link #effectApplies}): the option and ammunition. */
    private static String optionKey(Outfit trial){
        Spell spell = trial.getSpell();
        return trial.getStyle().getType() + "/" + (spell == null ? "-" : spell.getSpellbook() + "/" + SpellRules.element(spell)
            + "/" + spell(trial).endsWith(" bolt")) + "/" + Effects.named(trial, AMMO, "crystal blessing");
    }

    /** The best exact result so far, and the search that found it. */
    private static final class Exact {
        Outfit loadout;
        double score = -1;
        long cost = Long.MAX_VALUE;
        double spare;
        /** The fixed gear, its plain slots and their items, its totals and options. */
        Outfit frame;
        List<Slot> plain;
        Map<Slot, List<Gear>> pools;
        int[] totals;
        List<Option> options;
        /** Each option group's and effect gear's own best. */
        final List<Exact> tried = new ArrayList<>();
        /** Whether {@link #cheapest} has searched it. */
        boolean cheapened;
        /** Other branches scoring the same, finished beside it. */
        final List<Exact> ties = new ArrayList<>();
    }

    /**
     * The bonus totals the worn option's score reads: its attack bonus and strength, with the bulwark's defences. Where
     * the target compares the attack bonuses with each other, the leads over the others count too.
     */
    private List<Integer> totals(Outfit trial){
        Style style = trial.getStyle();
        Gear weapon = trial.getWeapon();
        Combat cls = classOf(style);
        int attack = cls == Combat.MAGIC ? MAGIC : cls == Combat.RANGED ? RANGED
            : style.getType() == Style.Type.STAB ? STAB : style.getType() == Style.Type.SLASH ? SLASH : CRUSH;
        List<Integer> out = new ArrayList<>();
        out.add(attack);
        out.add(cls == Combat.MAGIC ? MAGIC_STR
            : cls == Combat.RANGED && !scalesWithStrength(weapon) ? RANGED_STR : MELEE_STR);
        if(lower(weapon).contains("bulwark")) out.add(DEFENCE);
        // Huey's tail and the araxytes reward an attack bonus above the others (Mitigation, Rules.araxyteMax).
        boolean lead = araxyte && (attack == CRUSH || attack == RANGED && weapon.getSubcategory().equals("crossbow"));
        if(lead || hueyTail && attack == CRUSH){
            for(int other = STAB; other <= MAGIC; other++)
                if(other != attack && (lead || other < CRUSH)) out.add(ABOVE + attack * 10 + other);
        }
        return out;
    }

    /** The item's attack and strength bonuses of the searched class, whichever the option reads. */
    private double spare(Gear item){
        if(item == null) return 0;
        switch(boundClass){
            case MELEE:
                return item.getStabBonus() + item.getSlashBonus() + item.getCrushBonus() + item.getMeleeStr();
            case RANGED: return item.getRangedBonus() + item.getRangedStr() + item.getMeleeStr();
            default: return item.getMagicBonus() + item.getMagicStr();
        }
    }

    private static double stat(int code, Gear item){
        if(item == null) return 0;
        if(code > ABOVE) return stat((code - ABOVE) / 10, item) - stat((code - ABOVE) % 10, item);
        return STATS.get(code).applyAsDouble(item);
    }

    /**
     * What decides an effect item's effect besides its bonuses: its name, the venom shared by the venom helms, or for
     * a protective shield with no named effect, whether it protects.
     */
    private String effectKey(Outfit trial, Gear item){
        String name = lower(item);
        if(Dragonfire.isProtectiveShield(item) && !SPECIAL_GEAR.matches(name)){
            Outfit l = trial.copy();
            l.set(SHIELD, item);
            return "protects " + fireProtects(l) + (required(item) ? " " + name : "");
        }
        return VENOM_HELMS.matches(name) && !name.contains("uncharged") ? "venom helm"
            : Calc.Bonuses.QUIVERS.contains(name) ? "quiver" : name;
    }

    private boolean setPiece(Gear item){
        return setPieces.computeIfAbsent(item, i -> {
            for(var set : SETS){
                for(var piece : set.getAsJsonObject().getAsJsonArray("pieces"))
                    if(namedAny(i, piece.getAsJsonArray())) return true;
            }
            return false;
        });
    }

    /** Whether the item has one of a set piece's names (after its slot). */
    private static boolean namedAny(Gear item, JsonArray names){
        for(int i = 1; i < names.size(); i++)
            if(namedWeapon(item, names.get(i).getAsString())) return true;
        return false;
    }

    /** No set, then every way to wear each whole set that this class and weapon can use around the locks. */
    private List<Map<Slot, List<Gear>>> wholeSets(Outfit trial, List<Slot> free, Map<Slot, List<Gear>> choices){
        List<Map<Slot, List<Gear>>> out = new ArrayList<>();
        out.add(new EnumMap<>(Slot.class));
        set:
        for(var element : SETS){
            var set = element.getAsJsonObject();
            if(boundClass != Combat.valueOf(set.get("class").getAsString()) || set.has("weapon")
                && !Names.NameList.of(set.get("weapon")).matches(lower(trial.getWeapon())))
                continue;
            // Each slot's pieces are searched together: a way to wear the set with a stronger effect (elite void) is
            // listed as a set of its own, and only adds to the score here.
            Map<Slot, List<Gear>> pieces = new EnumMap<>(Slot.class);
            for(var piece : set.getAsJsonArray("pieces")){
                var names = piece.getAsJsonArray();
                Slot slot = Slot.valueOf(names.get(0).getAsString());
                List<Gear> named = new ArrayList<>();
                // A locked slot already holds its piece, or the set can't be worn.
                for(Gear item : free.contains(slot) ? choices.get(slot) : singletonList(trial.get(slot)))
                    if(namedAny(item, names)) named.add(item);
                if(named.isEmpty()) continue set;
                if(free.contains(slot)) pieces.put(slot, named);
            }
            out.add(pieces);
        }
        return out;
    }

    /** One option group's search around {@code base}: its free slots, their plain items and effect gear, and the totals. */
    @RequiredArgsConstructor
    private final class GroupSearch {
        private final Outfit base;
        private final List<Slot> free;
        private final Map<Slot, List<Gear>> plainPools;
        private final Map<Slot, Collection<List<Gear>>> effects;
        private final int[] totals;
        private final List<Option> options;
        // Each pool belongs to one slot and never changes within this group of options and totals.
        private final Map<List<Gear>, Gear> tops = new IdentityHashMap<>();
        private final Map<Slot, Gear> combined = new EnumMap<>(Slot.class);

        private Gear upperItem(Slot slot, List<Gear> items){
            return items.size() == 1 ? items.get(0) : tops.computeIfAbsent(items, pool ->
                boundItem(slot, pool == plainPools.get(slot) ? null : pool.get(0), pool, totals));
        }

        /** Fixes each free slot from {@code index} on to one kind of its effect items, or leaves it to the plain items. */
        void fixEffects(int index, Map<Slot, List<Gear>> fixed, Exact best){
            if(cancelled.getAsBoolean()) return;
            if(index == free.size()){
                var own = new Exact();
                solveFixed(fixed, own, best.score * (1 - ALTERNATIVE_SHARE));
                if(own.loadout == null) return;
                if(better(own.score, own.cost, best.score, best.cost)){
                    best.loadout = own.loadout;
                    best.score = own.score;
                    best.cost = own.cost;
                    best.spare = own.spare;
                    best.tried.removeIf(e -> e.score < best.score * (1 - ALTERNATIVE_SHARE));
                }
                // Only those that can become alternatives are kept.
                if(own.score >= best.score * (1 - ALTERNATIVE_SHARE)) best.tried.add(own);
                return;
            }
            Slot slot = free.get(index);
            if(!fixed.containsKey(slot) && !effects.get(slot).isEmpty()
                && !openBound(index, fixed, best.score * (1 - ALTERNATIVE_SHARE)))
                return;
            fixEffects(index + 1, fixed, best);
            if(fixed.containsKey(slot)) return;
            for(var alike : effects.get(slot)){
                fixed.put(slot, alike);
                fixEffects(index + 1, fixed, best);
            }
            fixed.remove(slot);
        }

        /**
         * Whether the choices still open from {@code index} on can reach {@code floor}, once every open slot has at most one
         * kind of effect gear: each holds an imaginary item with the highest of each total among its plain and effect items,
         * named as that effect gear when it has one. An effect never lowers the score below the same bonuses without it,
         * so this bounds the plain items too. True (no bound) while a slot still offers several kinds.
         */
        boolean openBound(int index, Map<Slot, List<Gear>> fixed, double floor){
            Outfit top = base.copy();
            for(int i = 0; i < free.size(); i++){
                Slot slot = free.get(i);
                if(i >= index && !fixed.containsKey(slot) && !effects.get(slot).isEmpty()){
                    if(effects.get(slot).size() > 1) return true;
                    top.set(slot, combined.computeIfAbsent(slot, s -> {
                        var alike = effects.get(s).iterator().next();
                        List<Gear> all = new ArrayList<>(plainPools.get(s));
                        all.addAll(alike);
                        return boundItem(s, alike.get(0), all, totals);
                    }));
                } else
                    top.set(slot, upperItem(slot, fixed.getOrDefault(slot, plainPools.get(slot))));
            }
            for(Option o : options){
                o.apply(top);
                if(!protectedSetup(top)) continue;
                double bound = metric(Calc.calculate(top, ctx));
                if(bound <= 0 || bound >= floor - EPS - BOUND_MARGIN) return true;
            }
            return false;
        }

        /** The best plain items around the fixed effect gear, for each option of the group. */
        void solveFixed(Map<Slot, List<Gear>> fixed, Exact best, double floor){
            Outfit l = base.copy();
            List<Slot> plainSlots = new ArrayList<>();
            Map<Slot, List<Gear>> pools = new EnumMap<>(Slot.class);
            for(Slot slot : free){
                var items = fixed.getOrDefault(slot, plainPools.get(slot));
                l.set(slot, items.size() == 1 ? items.get(0) : null);
                if(items.size() == 1) continue;
                plainSlots.add(slot);
                pools.put(slot, items);
            }
            if(budgeted && !access.withinBudget(access.cost(l)) || !access.withinWildernessRisk(l)) return;
            // Each option's bound: every searched slot holding the highest of each total among its items (as one of its
            // effect items, when they are).
            Outfit top = l.copy();
            for(Slot slot : plainSlots) top.set(slot, upperItem(slot, pools.get(slot)));
            List<Option> open = new ArrayList<>();
            Map<Option, Double> bounds = new IdentityHashMap<>();
            for(Option o : options){
                o.apply(top);
                if(!protectedSetup(top)) continue;
                double bound = metric(Calc.calculate(top, ctx));
                // Gear rules can reject the imaginary items (the Gauntlet): then there is no bound.
                if(bound <= 0) bound = Double.POSITIVE_INFINITY;
                if(bound >= floor - EPS - BOUND_MARGIN){
                    open.add(o);
                    bounds.put(o, bound);
                }
            }
            if(open.isEmpty()) return;
            open.sort(comparingDouble(o -> -bounds.get(o)));

            best.frame = l.copy();
            best.plain = plainSlots;
            best.pools = pools;
            best.totals = totals;
            best.options = options;
            var partials = loadouts(l, plainSlots, pools, totals, Double.NaN);
            // Keep the original order for equal costs in the cheaper-loadout pass.
            List<Partial> strongest = new ArrayList<>(partials);
            if(budgeted || plainSlots.isEmpty()) strongest = undominated(strongest, false);
            partials.sort(comparingLong((Partial p) -> -p.cost));
            for(Option o : open){
                if(bounds.get(o) < max(floor, best.score) - EPS - BOUND_MARGIN) continue;
                o.apply(l);
                // The highest score is on a loadout no other beats in every total; then look for a cheaper one as good.
                for(Partial p : strongest) consider(l, p, best);
                List<Partial> lower = new ArrayList<>();
                for(Partial p : partials){
                    if(p.cost >= best.cost || p.coveredBy(lower)) continue;
                    if(!consider(l, p, best)) lower.add(p);
                }
            }
        }
    }

    /** An imaginary item with the highest of each total among the items (a lead's other bonus at its lowest). */
    private static Gear boundItem(Slot slot, Gear like, List<Gear> items, int[] totals){
        var bound = new Gear();
        bound.setName(like == null ? "" : like.getName());
        bound.setCombatName(like == null ? null : like.getCombatName());
        bound.setId(like == null ? -1 : like.getId());
        bound.setSlot(slot);
        for(int code : totals){
            int raw = code > ABOVE ? (code - ABOVE) % 10 : code;
            double most = code > ABOVE ? Double.POSITIVE_INFINITY : Double.NEGATIVE_INFINITY;
            for(Gear item : items)
                most = code > ABOVE ? min(most, stat(raw, item)) : max(most, stat(raw, item));
            SETTERS.get(raw).accept(bound, most);
        }
        return bound;
    }

    /**
     * A partial loadout over the plain slots: its totals, cost, the items it keeps on death (every expensive one among
     * them) and the risk value it loses, and the item it last added.
     */
    @RequiredArgsConstructor
    private static final class Partial {
        final double[] totals;
        final long cost;
        final int expensive;
        final long lost;
        /** The class's other bonuses ({@link #spare}), breaking ties towards gear the specials may use. */
        final double spare;
        final Slot slot;
        final Gear item;
        final Partial previous;

        /** Writes every slot filled so far, including empty choices. */
        void wear(Outfit l){
            for(Partial p = this; p.slot != null; p = p.previous) l.set(p.slot, p.item);
        }

        /** Any earlier setup with at least these totals and no greater death risk. Callers order by cost if needed. */
        boolean coveredBy(List<Partial> earlier){
            // Recent choices tend to have higher bonuses when sorted by ascending price.
            outer:
            for(int i = earlier.size() - 1; i >= 0; i--){
                Partial p = earlier.get(i);
                if(p.expensive > expensive || p.lost > lost) continue;
                for(int k = 0; k < totals.length; k++)
                    if(p.totals[k] < totals[k] - EPS) continue outer;
                return true;
            }
            return false;
        }
    }

    /**
     * Without a budget the search keeps only the strongest totals, which can drop a cheaper loadout scoring the same
     * (strength short of the next max hit, say). This searches the found setup's plain slots again keeping every
     * cheaper trade, but only loadouts whose best completion still reaches its score, and wears the cheapest. True when
     * it found one; each search runs once.
     */
    private boolean cheapest(Exact e){
        if(budgeted || e.plain == null || e.plain.isEmpty() || e.cheapened) return false;
        e.cheapened = true;
        Outfit found = e.loadout, l = e.frame.copy();
        l.setStyle(found.getStyle());
        l.setSpell(found.getSpell());
        for(Partial p : loadouts(l, e.plain, e.pools, e.totals, e.score)) consider(l, p, e);
        return e.loadout != found;
    }

    /**
     * The plain loadouts around {@code l}'s fixed gear within the budget and Wilderness limits that no other matches in
     * every total keeping and losing no more on death (and, under a budget, at no more cost). Given a {@code floor},
     * cost counts too, but only loadouts that can still reach it with {@code l}'s option are kept.
     */
    private List<Partial> loadouts(Outfit l, List<Slot> plainSlots, Map<Slot, List<Gear>> pools, int[] totals,
        double floor){
        boolean bounded = !Double.isNaN(floor);
        // The slots still to fill hold their best bonuses, keeping the effect of a slot's effect gear: its items are
        // one kind of effect gear, where a plain slot can also be left empty.
        Outfit top = bounded ? l.copy() : null;
        // A lead starts from the weapon's and fixed gear's bonuses, so its sign is the worn total's.
        boolean leads = false;
        for(int code : totals) leads |= code > ABOVE;
        var start = new double[totals.length];
        if(leads){
            var worn = Calc.Bonuses.of(l);
            int[] bonus = {0, worn.stab, worn.slash, worn.crush, worn.ranged, worn.magic};
            for(int k = 0; k < totals.length; k++){
                int lead = totals[k] - ABOVE;
                if(lead > 0) start[k] = bonus[lead / 10] - bonus[lead % 10];
            }
        }
        // Under a total cap, the fixed gear's most valuable items are kept on death, in any number the allowance leaves.
        long cap = settings.isWildernessRiskLimited() ? max(0, settings.getMaxTotalRisk()) : 0;
        long[] values = cap > 0 ? access.riskValues(l) : null;
        int expensive = settings.isWildernessRiskLimited() ? access.expensiveItemCount(l) : 0;
        List<Partial> partials = new ArrayList<>();
        long fixedCost = access.cost(l);
        int keepable = cap > 0 ? min(values.length, settings.getMaxExpensiveItems()) : expensive;
        for(int kept = expensive; kept <= max(expensive, keepable); kept++){
            long lost = cap > 0 ? Arrays.stream(values, kept, values.length).sum() : 0;
            if(lost <= cap) partials.add(new Partial(start, fixedCost, kept, lost, 0, null, null, null));
        }
        // The least and most the slots still to fill can add to each lead: one sure to end above or below zero is
        // clamped, so loadouts differing only in a settled lead compare equal.
        int rows = plainSlots.size() + 1;
        double[][] low = leads ? new double[rows][totals.length] : null;
        double[][] high = leads ? new double[rows][totals.length] : null;
        // Likewise the most the slots still to fill can lose: a loadout sure to stay within the cap loses "nothing".
        long[] losable = cap > 0 ? new long[rows] : null;
        for(int i = plainSlots.size() - 1; i >= 0 && (bounded || leads || cap > 0); i--){
            Slot slot = plainSlots.get(i);
            var pool = pools.get(slot);
            if(bounded)
                top.set(slot, boundItem(slot, pool.contains(null) ? null : pool.get(0), pool, totals));
            if(cap > 0){
                for(Gear item : pool){
                    if(item != null && !access.expensive(item))
                        losable[i] = max(losable[i], access.riskValue(item));
                }
                losable[i] += losable[i + 1];
            }
            for(int k = 0; leads && k < totals.length; k++){
                if(totals[k] <= ABOVE) continue;
                double least = Double.POSITIVE_INFINITY, most = Double.NEGATIVE_INFINITY;
                for(Gear item : pool){
                    double value = stat(totals[k], item);
                    least = min(least, value);
                    most = max(most, value);
                }
                low[i][k] = low[i + 1][k] + least;
                high[i][k] = high[i + 1][k] + most;
            }
        }
        int filled = 0;
        for(Slot slot : plainSlots){
            filled++;
            var items = pools.get(slot);
            boolean byPrice = false;
            List<Partial> grown = new ArrayList<>();
            for(Partial p : partials){
                for(Gear item : items){
                    long c = p.cost + access.itemCost(item);
                    if(!access.withinBudget(c)){
                        if(byPrice) break;
                        continue;
                    }
                    var t = p.totals.clone();
                    for(int k = 0; k < totals.length; k++){
                        t[k] += stat(totals[k], item);
                        if(totals[k] > ABOVE && t[k] + low[filled][k] >= 1) t[k] = 1 - low[filled][k];
                        else if(totals[k] > ABOVE && t[k] + high[filled][k] <= -1)
                            t[k] = -1 - high[filled][k];
                    }
                    // The item is kept on death, as an expensive one must be, or under a total cap lost with the rest: both
                    // are tried.
                    boolean risky = settings.isWildernessRiskLimited() && access.expensive(item);
                    long value = cap > 0 && item != null && !risky ? access.riskValue(item) : 0;
                    for(int keep = risky ? 1 : 0; keep <= (risky || value > 0 ? 1 : 0); keep++){
                        long lost = p.lost + (keep == 0 ? value : 0);
                        if(cap > 0 && lost + losable[filled] <= cap) lost = 0;
                        if(p.expensive + keep <= max(0, settings.getMaxExpensiveItems()) && lost <= cap)
                            grown.add(new Partial(t, c, p.expensive + keep, lost, p.spare + spare(item), slot, item, p));
                    }
                }
                // In budget order the first partial can afford the most. For additive bonuses, an item beaten
                // on price and totals here stays beaten for every later partial. Leads and risk depend on other slots.
                if(budgeted && !leads && !settings.isWildernessRiskLimited() && partials.size() > 1 && p == partials.get(0)){
                    grown = undominated(grown, true);
                    byPrice = true;
                    items = new ArrayList<>(grown.size());
                    for(Partial choice : grown) items.add(choice.item);
                }
            }
            if(bounded)
                grown.removeIf(p -> {
                    p.wear(top);
                    double bound = metric(Calc.calculate(top, ctx));
                    return bound > 0 && bound < floor - EPS - BOUND_MARGIN;
                });
            partials = undominated(grown, bounded || budgeted);
        }
        return partials;
    }

    /**
     * Around a found setup's effect gear, the loadouts trading ordinary damage for a harder hit of the plan's special:
     * each keeps its totals and the special's, and only those no other beats in both scores are returned.
     */
    private List<Outfit> specialTrades(Exact found, SpecialPlan plan){
        Outfit frame = found.frame.copy();
        int[] totals = IntStream.concat(Arrays.stream(found.totals),
            totals(heldFor(frame, plan)).stream().mapToInt(Integer::intValue)).distinct().toArray();
        List<double[]> scores = new ArrayList<>();
        List<Outfit> loadouts = new ArrayList<>();
        for(Partial p : undominated(loadouts(frame, found.plain, found.pools, totals, Double.NaN), false)){
            p.wear(frame);
            double ordinary = bestOption(frame, found.options);
            if(ordinary < found.score * (1 - ALTERNATIVE_SHARE)) continue;
            double spec = Calc.calculate(heldFor(frame, plan), specCtx).getPrimaryDps();
            scores.add(new double[]{ordinary, spec});
            loadouts.add(frame.copy());
        }
        List<Outfit> out = new ArrayList<>();
        for(int i = 0; i < loadouts.size(); i++){
            boolean beaten = false;
            for(int j = 0; j < loadouts.size() && !beaten; j++){
                var a = scores.get(j);
                var b = scores.get(i);
                beaten = j != i && a[0] >= b[0] - EPS && a[1] >= b[1] - EPS && (a[0] > b[0] + EPS || a[1] > b[1] + EPS || j < i);
            }
            if(!beaten) out.add(loadouts.get(i));
        }
        return out;
    }

    /** The loadout's score with its best option, which it is left holding (the first on ties). */
    private double bestOption(Outfit l, List<Option> options){
        Option kept = null;
        double best = Double.NEGATIVE_INFINITY;
        for(Option o : options){
            o.apply(l);
            double s = metric(calculate(l));
            if(s > best + EPS){
                best = s;
                kept = o;
            }
        }
        if(kept != null) kept.apply(l);
        return best;
    }

    /** {@link #bestOption} over the weapon's allowed options; package-private to test option choice alone. */
    double scoreWithBestOption(Outfit l, Combat cls){ return bestOption(l, options(l.getWeapon(), cls, false)); }

    /** Scores the loadout; true when it became the best (or ties it). */
    private boolean consider(Outfit l, Partial p, Exact best){
        p.wear(l);
        double s = metric(calculate(l));
        if(better(s, p.cost, best.score, best.cost)
            || abs(s - best.score) <= EPS && p.cost == best.cost && p.spare > best.spare + EPS){
            best.loadout = l.copy();
            best.score = s;
            best.cost = p.cost;
            best.spare = p.spare;
            return true;
        }
        return s >= best.score - EPS;
    }

    /** Sorts in place and returns the partials no other covers (cheapest first among equals). */
    private static List<Partial> undominated(List<Partial> partials, boolean costed){
        partials.sort((a, b) -> {
            int cost = Long.compare(a.cost, b.cost);
            if(costed && cost != 0) return cost;
            if(costed && a.expensive != b.expensive) return Integer.compare(a.expensive, b.expensive);
            int c = Arrays.compare(b.totals, a.totals);
            return c != 0 ? c : cost != 0 ? cost : Double.compare(b.spare, a.spare);
        });
        List<Partial> kept = new ArrayList<>();
        for(Partial p : partials)
            if(!p.coveredBy(kept)) kept.add(p);
        return kept;
    }

    private Dps calculate(Outfit l){
        return protectedSetup(l) && access.withinWildernessRisk(l) ? Calc.calculate(l, ctx) : Dps.ZERO;
    }

    /** Mandatory protection and, when required, an ammunition recovery cape are enforced throughout the search. */
    private boolean protectedSetup(Outfit l){
        return protectedEquipment(l) && (!recoveryRequired() || l.getStyle() == null
                || !firesRecoverableAmmo(l.getWeapon(), classOf(l.getStyle())) || isAmmoRecoveryCape(l.get(CAPE)));
    }

    /** Special switches must meet the equipment protection rules, but keep the worn cape: no recovery cape is required. */
    private boolean protectedEquipment(Outfit l){
        return fireProtects(l) && (!slayerEquipmentRequired || SlayerEquipment.allowed(monster, settings, l));
    }

    private double metric(Dps r){
        var mode = settings.getCalcMode();
        if(mode == CalcMode.DPS) return r.getDps();
        return mode == CalcMode.ACCURACY && r.getDps() <= 0 ? 0 : primary(r) * PRIMARY_WEIGHT + r.getDps();
    }

    private double primary(Dps r){
        switch(settings.getCalcMode()){
            case ACCURACY: return r.getAccuracy();
            case MAX_HIT: return r.getMaxHit();
            case AVERAGE_HIT: return r.getAverageHit();
            default: return r.getDps();
        }
    }

    // ------------------------------------------------------------ special attacks during the kill

    /**
     * The best special attack to mix into the worn setup's kill, or null when none helps. Also tries the setup
     * wearing lightbearer, which doubles energy regeneration at the cost of its ring.
     */
    private Specced special(Outfit worn, Combat cls, Dps ordinary, long wornCost){
        if(!plansSpecials()) return null;
        var best = special(worn, cls, ordinary, wornCost, regen(worn));
        Gear ring = data.getItem(RING, ItemID.LIGHTBEARER);
        Outfit lit = worn.copy();
        lit.set(RING, ring);
        if(ring != null && !lightbearer(worn) && !settings.getLocks().containsKey(RING) && access.usable(ring)
            && protectedSetup(lit) && access.withinWildernessRisk(lit)){
            var litOrdinary = calculate(lit);
            long litCost = access.cost(lit);
            if(litOrdinary.getDps() > 0 && access.withinBudget(litCost)){
                var s = special(lit, cls, litOrdinary, litCost, 2 * SpecialRotation.REGEN_PER_SECOND);
                if(s != null && (best == null || metric(s.getResult()) > metric(best.getResult()) + EPS))
                    best = s;
            }
        }
        return best;
    }

    /** Whether the kill mixes in specials: not when they are off, nor in a search of the specials alone. */
    private boolean plansSpecials(){ return settings.isKillSpecials() && !ctx.getModifiers().isSpecialAttack(); }

    /** Special energy regained per second in the setup: lightbearer doubles it. */
    private static double regen(Outfit l){ return SpecialRotation.REGEN_PER_SECOND * (lightbearer(l) ? 2 : 1); }

    private static boolean lightbearer(Outfit l){
        Gear ring = l.get(RING);
        return ring != null && ring.getId() == ItemID.LIGHTBEARER;
    }

    /**
     * Candidates are the worn weapon and every usable weapon of the same combat class with a damaging spec,
     * held with the worn armour, plus an off-hand when a one-handed spec weapon leaves the shield slot empty.
     * They are bought within what the budget has left.
     */
    private Specced special(Outfit worn, Combat cls, Dps ordinary, long wornCost, double regen){
        int hp = ctx.getTargetHitpoints();
        // Ordinary attacks after each set of landed drains, shared by every draining candidate.
        Map<Specials, Dps> drainedOrdinary = new HashMap<>();
        drainedOrdinary.put(Specials.NONE, ordinary);
        Specced best = null;
        double bestScore = metric(ordinary);
        var styles = specOptions.computeIfAbsent(cls, c -> new IdentityHashMap<>());
        for(Gear weapon : specWeapons(cls)){
            Outfit base = specLoadout(worn, weapon);
            if(base == null) continue;
            boolean same = weapon == worn.getWeapon();
            long weaponCost = same ? 0 : access.itemCost(weapon) + access.ammoCost(base.getLoadedAmmo());
            if(!access.withinBudget(wornCost + weaponCost)) continue;
            for(Option o : styles.computeIfAbsent(weapon, w -> options(w, cls, true))){
                o.apply(base);
                var spec = SpecialAttack.of(base, specCtx);
                if(spec == null || spec.getEnergy() <= 0) continue;
                // The ammunition, then the off-hand, that make this spec hit hardest (they hardly interact, and
                // trying every pair would multiply the candidates).
                // For an ammo-slot spec weapon, each compatible ammunition (the worn one kept as null when it fits); for a
                // one-handed spec weapon leaving the worn shield slot empty, no off-hand or a candidate shield.
                Held choice = strongest(worn, base, AMMO, same || !firesAmmoSlot(weapon) ? singletonList(null)
                    : compatibleAmmo(weapon, true), weaponCost, wornCost, null);
                if(choice == null) continue;
                if(!weapon.isTwoHanded() && worn.get(SHIELD) == null && !settings.getLocks().containsKey(SHIELD))
                    choice = strongest(worn, choice.getLoadout(), SHIELD, specShields, choice.getCost(), wornCost, choice);
                Outfit held = choice.getLoadout();
                var opening = choice.getResult();
                long extra = choice.getCost();
                SpecialRotation.Blend blend;
                Dps drained = null;
                if(spec.getDrain() == SpecialAttack.Drain.NONE || settings.getDrainSpecs() == DrainSpecs.DAMAGE_ONLY){
                    blend = SpecialRotation.blend(ordinary, opening, spec.getEnergy(), hp, settings.getSpecEnergy(), regen);
                } else {
                    // Ordinary and spec attacks once drains land; each state is calculated once.
                    Map<Specials, Dps> specs = new HashMap<>();
                    specs.put(Specials.NONE, opening);
                    var fight = new SpecialRotation.Fight(){
                        @Override public Dps ordinary(Specials drains){
                            return drainedOrdinary.computeIfAbsent(drains, d -> Calc.calculate(worn, ctx.withDrains(d)));
                        }

                        @Override public Dps spec(Specials drains){
                            return specs.computeIfAbsent(drains, d -> Calc.calculate(held, specCtx.withDrains(d)));
                        }
                    };
                    blend = SpecialRotation.draining(fight, spec.getDrain(), spec.getEnergy(), hp,
                        settings.getSpecEnergy(), regen, settings.getDrainSpecs() == DrainSpecs.ALL_MISS);
                    // Shown as the ordinary attacks after one landed spec of average damage.
                    int damage = (int) round(opening.getAccuracy() > 0
                        ? opening.getPrimaryDps() * opening.getExpectedSpeedTicks() * 0.6 / opening.getAccuracy() : 0);
                    drained = fight.ordinary(Specials.NONE.landed(spec.getDrain(), damage));
                }
                if(blend == null) continue;
                double score = metric(blend.getResult());
                if(better(score, extra, bestScore, best == null ? Long.MIN_VALUE : best.getPlan().getExtraCost())){
                    Gear offhand = held.get(SHIELD) == worn.get(SHIELD) ? null : held.get(SHIELD);
                    Gear specAmmo = held.get(AMMO) == worn.get(AMMO) ? null : held.get(AMMO);
                    int unpriced = same ? 0 : (access.unpriced(weapon) ? 1 : 0) + (access.unpriced(held.getLoadedAmmo()) ? 1 : 0);
                    unpriced += (access.unpriced(offhand) ? 1 : 0) + (access.unpriced(specAmmo) ? 1 : 0);
                    best = new Specced(new SpecialPlan(weapon, offhand, specAmmo, o.getStyle(), o.getSpell(),
                        held.getLoadedAmmo(), spec, opening, ordinary, drained, blend.getSpecsPerKill(), extra, unpriced),
                        blend.getResult(), worn);
                    bestScore = score;
                }
            }
        }
        return best;
    }

    /**
     * The spec loadout with the item from {@code items} (null keeps the slot) that makes the spec hit hardest,
     * cheapest on ties, or null when none is protected, affordable and within the Wilderness risk limit together
     * with the {@code worn} setup it is carried alongside. For shields, start with the already scored bare hand.
     */
    private Held strongest(Outfit worn, Outfit base, Slot slot, List<Gear> items, long baseCost, long wornCost, Held best){
        Outfit l = base.copy();
        for(Gear item : items){
            if(item == worn.get(slot)) item = null;
            l.set(slot, item == null ? base.get(slot) : item);
            long c = baseCost + (item == null ? 0 : access.itemCost(item));
            if(!protectedEquipment(l) || !access.withinBudget(wornCost + c) || !access.withinWildernessRisk(worn, l))
                continue;
            // The next item changes the trial. Share one stable snapshot if both the cache and the winner need it.
            var r = specResults.get(l);
            Outfit saved = null;
            if(r == null){
                r = Calc.calculate(l, specCtx);
                saved = l.copy();
                specResults.put(saved, r);
            }
            if(best == null || better(r.getPrimaryDps(), c, best.getResult().getPrimaryDps(), best.getCost()))
                best = new Held(saved == null ? l.copy() : saved, r, c);
        }
        return best;
    }

    /**
     * The worn setup holding the spec weapon instead, or null when it cannot fire: a blowpipe brings its own
     * darts (ammo-slot ammunition is chosen separately).
     */
    Outfit specLoadout(Outfit worn, Gear weapon){
        Outfit l = worn.copy();
        if(weapon == worn.getWeapon()) return l;
        l.set(WEAPON, weapon);
        l.setSpell(null);
        l.setLoadedAmmo(null);
        if(weapon.isTwoHanded()) l.set(SHIELD, null);
        if(loadsAmmo(weapon)){
            var darts = compatibleAmmo(weapon, false);
            if(darts.isEmpty()) return null;
            l.setLoadedAmmo(darts.get(0));
        }
        return l;
    }

    /** Usable weapons of the class with a damaging special attack; weapon locks and hand limits apply to the worn weapon only. */
    List<Gear> specWeapons(Combat cls){
        return specWeapons.computeIfAbsent(cls, c -> withoutCosmeticCopies(data.getItems(WEAPON).stream()
            .filter(w -> access.usable(w) && supports(w, c) && hasSpecialAttack(w, c)).collect(toList())));
    }

    // ------------------------------------------------------------ fill phase

    /**
     * Fill slots that add nothing with prayer or defence items, allowing up to the configured DPS
     * margin to be lost. Slots locked to FILL are always filled. Returns the filled slots.
     */
    private Set<Slot> fill(Outfit l){
        // Leaving slots empty, worn items are still swapped for others of the same DPS that come first in the tie order.
        boolean tiesOnly = settings.getFillMode() == FillMode.NONE;
        Gear weapon = l.getWeapon();
        boolean firesAmmo = firesAmmoSlot(weapon);
        var base = Calc.calculate(l, ctx);
        double minDps = base.getDps() * (1 - (tiesOnly ? 0 : max(0, settings.getFillMarginPercent())) / 100) - EPS;
        double basePrimary = primary(base);
        var order = tieOrder();

        Set<Slot> filled = EnumSet.noneOf(Slot.class);
        long curCost = access.cost(l);
        for(Slot slot : SLOTS){
            Lock lock = settings.getLocks().get(slot);
            boolean forced = lock != null && lock.getKind() == Lock.Kind.FILL, tie = tiesOnly && !forced;
            Gear orig = l.get(slot);
            if(slot == WEAPON || (slot == AMMO && firesAmmo) || (slot == SHIELD && weapon.isTwoHanded())
                || (lock != null && !forced) || tie && orig == null) continue;
            Gear bestItem = orig;
            long bestCost = curCost, baseCost = curCost - access.itemCost(orig);
            for(Gear cand : data.getItems(slot)){
                // A tie swap keeps every attack and strength bonus, so the specials hit no less either.
                if(cand == orig || tie && !noWorse(cand, orig, MAGIC_STR) || !access.usable(cand)) continue;
                long c = baseCost + access.itemCost(cand);
                if(!ahead(order, cand, c, bestItem, bestCost) || !access.withinBudget(c)) continue;
                l.set(slot, cand);
                var r = Calc.calculate(l, ctx);
                boolean acceptable = forced || (r.getDps() >= minDps
                    && (settings.getCalcMode() == CalcMode.DPS || primary(r) >= basePrimary - EPS));
                if(acceptable && protectedSetup(l) && access.withinWildernessRisk(l)){
                    bestItem = cand;
                    bestCost = c;
                }
            }
            l.set(slot, bestItem);
            if(bestItem != orig){
                // A tie swap isn't a filled slot: pruning still takes it off if it adds nothing.
                if(!tie) filled.add(slot);
                curCost = bestCost;
            }
        }
        return filled;
    }

    /** Whether {@code a} comes before {@code b} in the tie order's bonuses (an empty slot has none), then in cost. */
    private static boolean ahead(List<ToDoubleFunction<Gear>> order, Gear a, long cost, Gear b, long bCost){
        for(var bonus : order){
            double d = (a == null ? 0 : bonus.applyAsDouble(a)) - (b == null ? 0 : bonus.applyAsDouble(b));
            if(abs(d) > EPS) return d > 0;
        }
        return cost < bCost;
    }

    /** Every bonus of {@code a} up to code {@code last} at least {@code b}'s ({@link #MAGIC_STR}: the attack and strength bonuses). */
    private static boolean noWorse(Gear a, Gear b, int last){
        for(int code = STAB; code <= last; code++)
            if(stat(code, a) < stat(code, b)) return false;
        return true;
    }

    // ------------------------------------------------------------ pruning

    /**
     * Take off every piece that makes no meaningful difference to the setup: its ordinary attack's rates and calc-mode
     * figure, and the hit of the spec weapon the kill switches to ({@code spec}, null without one), are the same (within {@link #MEANINGFUL_BENEFIT})
     * with the slot empty. Such a piece was worn for a bonus that never paid off, e.g. strength short of the next max
     * hit, and would otherwise be carried or bought for nothing. Set pieces, salve and slayer
     * effects, protection the target demands and anything moving accuracy, max hit or speed all change a rate, so they
     * stay. The weapon, the ammunition it fires, locked slots, slots filled for prayer or defence, pieces with the fill
     * mode's bonus (the mode asked for them) and lightbearer behind a spec plan (it pays in energy, not rates) also stay.
     */
    private void prune(Outfit l, Set<Slot> filled, SpecialPlan spec){
        boolean firesAmmo = firesAmmoSlot(l.getWeapon());
        ToDoubleFunction<Gear> fillBonus = settings.getFillMode() == FillMode.NONE ? null : fillMetric(settings.getFillMode());
        var worn = calculate(l);
        for(Slot slot : SLOTS){
            Gear item = l.get(slot);
            if(item == null || slot == WEAPON || (slot == AMMO && firesAmmo) || settings.getLocks().containsKey(slot)
                || filled.contains(slot) || (fillBonus != null && fillBonus.applyAsDouble(item) > 0)
                || (slot == RING && spec != null && lightbearer(l))) continue;
            l.set(slot, null);
            if(differs(worn, calculate(l)) || spec != null && specDiffers(l, slot, item, spec))
                l.set(slot, item);
        }
    }

    /**
     * Whether the spec's hit changes when {@code item} comes off {@code slot} of the worn setup ({@code worn} already
     * has it off). An item the spec replaces with its own off-hand or ammunition, or a shield a two-handed spec weapon
     * takes off, isn't held during the spec.
     */
    private boolean specDiffers(Outfit worn, Slot slot, Gear item, SpecialPlan plan){
        Outfit without = heldFor(worn, plan);
        if(without.get(slot) != null || slot == SHIELD && plan.getWeapon().isTwoHanded()) return false;
        Outfit with = without.copy();
        with.set(slot, item);
        return differs(Calc.calculate(with, specCtx), Calc.calculate(without, specCtx));
    }

    /** The worn setup holding a spec plan's weapon, stance, spell, darts, off-hand and ammunition. */
    private static Outfit heldFor(Outfit worn, SpecialPlan plan){
        Outfit held = worn.copy();
        held.set(WEAPON, plan.getWeapon());
        held.setStyle(plan.getStyle());
        held.setSpell(plan.getSpell());
        held.setLoadedAmmo(plan.getLoadedAmmo());
        if(plan.getWeapon().isTwoHanded()) held.set(SHIELD, null);
        if(plan.getOffhand() != null) held.set(SHIELD, plan.getOffhand());
        if(plan.getAmmo() != null) held.set(AMMO, plan.getAmmo());
        return held;
    }

    /** Whether two results differ meaningfully in a damage rate or in the calc mode's figure. */
    private boolean differs(Dps a, Dps b){
        return differs(a.getDps(), b.getDps()) || differs(a.getPrimaryDps(), b.getPrimaryDps())
            || differs(primary(a), primary(b));
    }

    private static boolean differs(double a, double b){ return abs(a - b) > MEANINGFUL_BENEFIT * max(abs(a), abs(b)); }

    // ------------------------------------------------------------ fill metrics

    private ToDoubleFunction<Gear> fillMetric(FillMode mode){
        if(mode == FillMode.PRAYER) return Gear::getPrayerBonus;
        switch(settings.getDefenceFocus()){
            case STAB: return Gear::getStabDef;
            case SLASH: return Gear::getSlashDef;
            case CRUSH: return Gear::getCrushDef;
            case MELEE: return i -> i.getStabDef() + i.getSlashDef() + i.getCrushDef();
            case MAGIC: return Gear::getMagicDef;
            case RANGED: return Gear::getRangedDef;
            case TOTAL: return ALL_DEFENCES;
            default: return targetDefenceMetric();
        }
    }

    /** Weighted by how often the monster uses each attack type (typeless attacks ignored). */
    private ToDoubleFunction<Gear> targetDefenceMetric(){
        var w = new double[5];
        if(monster.getAttackStyles() != null){
            for(var e : monster.getAttackStyles().entrySet()){
                var a = e.getValue();
                if(a == null || a.isTypeless()) continue;
                String k = e.getKey().toLowerCase(Locale.ROOT);
                double weight = a.getWeighting() > 0 ? a.getWeighting() : 1;
                int type = k.contains("stab") ? 0 : k.contains("slash") ? 1 : k.contains("crush") || k.equals("melee") ? 2
                    : k.contains("magic") || k.contains("mage") ? 3 : k.contains("ranged") || k.contains("range") ? 4 : -1;
                if(type >= 0) w[type] += weight;
            }
        }
        if(Arrays.stream(w).sum() <= 0) return ALL_DEFENCES;
        return i -> w[0] * i.getStabDef() + w[1] * i.getSlashDef() + w[2] * i.getCrushDef()
            + w[3] * i.getMagicDef() + w[4] * i.getRangedDef();
    }

    // ------------------------------------------------------------ candidates

    /**
     * Per-slot armour candidates: the usable items no other usable item dominates, plus items with special effects
     * and required protection. Package-private so tests can audit the pruning.
     */
    Map<Slot, List<Gear>> candidates(Combat cls){
        var stats = damageStats(cls);
        Map<Slot, List<Gear>> out = new EnumMap<>(Slot.class);
        for(Slot slot : SLOTS){
            if(slot == WEAPON || slot == AMMO) continue;
            List<Gear> pool = data.getItems(slot).stream().filter(access::usable).collect(toList());
            Set<Gear> keep = new LinkedHashSet<>(nondominated(pool, stats));
            for(Gear item : pool){
                if(isSpecial(item) || Dragonfire.isProtectiveShield(item) || required(item)
                    || recoveryRequired() && isAmmoRecoveryCape(item) && !outranked(item, pool))
                    keep.add(item);
            }
            out.put(slot, new ArrayList<>(keep));
        }
        return out;
    }

    /** The item bonuses the class's damage reads; damage never falls as one of them rises. */
    private List<ToDoubleFunction<Gear>> damageStats(Combat cls){
        List<ToDoubleFunction<Gear>> m = new ArrayList<>();
        switch(cls){
            case MELEE:
                // Defence-derived strength reads the defences' sum.
                m.addAll(Arrays.asList(STATS.get(STAB), STATS.get(SLASH), STATS.get(CRUSH), STATS.get(MELEE_STR),
                    STATS.get(DEFENCE)));
                break;
            case RANGED:
                m.add(Gear::getRangedBonus);
                m.add(Gear::getRangedStr);
                if(settings.getStyles().contains(Style.Type.ATLATL)
                    || data.getItems(WEAPON).stream().anyMatch(w -> scalesWithStrength(w) && !isAtlatl(w) && access.usable(w))){
                    // The atlatl and Hunter's spear hit with melee strength but aim with ranged attack.
                    m.add(Gear::getMeleeStr);
                }
                break;
            default:
                m.add(Gear::getMagicBonus);
                m.add(Gear::getMagicStr);
                break;
        }
        if(araxyte || hueyTail){
            // These targets reward an attack bonus above the others, so a lower other bonus can be worth more.
            for(int code = STAB; code <= MAGIC; code++){
                var bonus = STATS.get(code);
                m.add(i -> -bonus.applyAsDouble(i));
            }
        }
        return m;
    }

    /**
     * Items that neither another item nor the empty slot dominates: at least as high in every damage stat, no
     * dearer, and no riskier under the Wilderness limits ({@link Access#risk}). Swapping a dominated item for its dominator
     * never lowers the score, raises the cost or breaks a limit, so no optimum is lost. A union of single-stat
     * fronts is not enough: +1 attack and +1 strength can beat both +3 attack and +3 strength when +1 strength
     * already reaches the same max hit.
     */
    private List<Gear> nondominated(List<Gear> pool, List<ToDoubleFunction<Gear>> stats){
        int n = pool.size();
        var values = new double[n][stats.size()];
        var costs = new long[n];
        var risks = new long[n];
        for(int i = 0; i < n; i++){
            Gear item = pool.get(i);
            for(int k = 0; k < stats.size(); k++) values[i][k] = stats.get(k).applyAsDouble(item);
            costs[i] = access.itemCost(item);
            risks[i] = access.risk(item);
        }
        List<Gear> out = new ArrayList<>();
        for(int i = 0; i < n; i++){
            boolean dominated = true;
            for(double v : values[i]){
                // The empty slot dominates an item with no positive damage stat.
                dominated &= v <= EPS;
            }
            for(int j = 0; j < n && !dominated; j++)
                dominated = j != i && dominates(pool, values, costs, risks, j, i);
            if(!dominated) out.add(pool.get(i));
        }
        return out;
    }

    /**
     * Equipment that changes this weapon's score only through its bonuses, the score never falling as one rises: no
     * named effect the calculator checks can apply with this weapon, option, ammunition and target ({@code trial}), and
     * it isn't protection or ammunition recovery the setup may need. Effects not recognised here count as applying.
     */
    private boolean plain(Gear item, Outfit trial){
        Gear weapon = trial.getWeapon();
        if(Dragonfire.isProtectiveShield(item) || required(item) || isAmmoRecoveryCape(item) && recoveryRequired()
                && firesRecoverableAmmo(weapon, boundClass)) return false;
        // Effects match the calculator's name, which drops the "corrupted " of Deadman items.
        String name = lower(item);
        // Coloured slayer helmets ("hydra slayer helmet") have the effect without the special name.
        if(!SPECIAL_GEAR.matches(name) && (name.equals(item.getLowerCombatName()) || !isSpecial(item))
            && !name.contains("max cape") && !Calc.isSlayerHelm(item)) return true;
        return !ctx.getModifiers().isSpecialAttack() && !effectApplies(item, name, trial);
    }

    /** Whether a named effect of the item could change this weapon's score against this target; true if unsure. */
    private boolean effectApplies(Gear item, String name, Outfit trial){
        Combat cls = boundClass;
        Gear weapon = trial.getWeapon();
        String w = lower(weapon);
        // Target stats can follow its remaining HP; keep target-specific effects whenever they might.
        boolean fixedTarget = ctx.getHealthStates() == null;
        // The pieces of whole sets (Barrows, moon, obsidian, void) never get here: setPiece filters them first.
        if(name.startsWith("berserker necklace"))
            return cls == Combat.MELEE && (w.startsWith("toktz-") || w.startsWith("tzhaar-ket-"));
        if(name.startsWith("inquisitor's "))
            return cls == Combat.MELEE && trial.getStyle().getType() == Style.Type.CRUSH;
        if(name.startsWith("crystal helm") || name.startsWith("crystal body") || name.startsWith("crystal legs"))
            return cls == Combat.MELEE && Effects.named(trial, AMMO, "crystal blessing")
                || cls == Combat.RANGED && (w.startsWith("bow of faerdhinen") || w.startsWith("crystal bow"));
        if(MAGIC_ONLY_GEAR.matches(name)){
            // Each needs its spellbook, spell or element (Calc's magic rules).
            Spell spell = trial.getSpell();
            String book = spell == null || spell.getSpellbook() == null ? "" : spell.getSpellbook().toLowerCase(Locale.ROOT);
            String element = SpellRules.element(spell);
            return cls == Combat.MAGIC && (name.startsWith("virtus ") ? book.equals("ancient")
                : name.startsWith("chaos gauntlets") ? book.equals("standard") && spell(trial).endsWith(" bolt")
                : name.startsWith("confliction gauntlets") ? !weapon.isTwoHanded()
                : name.startsWith("brimstone ring") || !element.isEmpty() && !name.contains("empty")
                    && (name.startsWith("elemental amulet") || name.contains(element)));
        }
        if((name.contains("saradomin") || name.contains("guthix") || name.contains("zamorak")) && name.contains("cape")){
            // Only Charge reads the god capes.
            return cls == Combat.MAGIC && ctx.getModifiers().isCharge();
        }
        if(name.startsWith("dizana's") || name.startsWith("blessed dizana's")) return cls == Combat.RANGED;
        if(name.startsWith("salve amulet")){
            // Ranged and Magic need it imbued, except the atlatl's strength-scaled max hit.
            return (!fixedTarget || monster.hasAttribute("undead"))
                && (cls == Combat.MELEE || name.contains("i)") || isAtlatl(weapon));
        }
        if(name.startsWith("amulet of avarice"))
            return !fixedTarget || monster.getLowerName().startsWith("revenant");
        if(name.startsWith("efaritay's aid")) return !fixedTarget || vampyre(ctx);
        if(Calc.isSlayerHelm(item)) return ctx.isOnTask();
        // Other max capes read by name are the god, Dizana's and recovery capes above.
        return !name.contains("max cape");
    }

    private boolean dominates(List<Gear> pool, double[][] values, long[] costs, long[] risks, int j, int i){
        if(costs[j] > costs[i] || risks[j] > risks[i]) return false;
        boolean strict = costs[j] < costs[i] || risks[j] < risks[i];
        for(int k = 0; k < values[i].length; k++){
            if(values[j][k] < values[i][k] - EPS) return false;
            strict |= values[j][k] > values[i][k] + EPS;
        }
        if(strict) return true;
        // Equal in everything the search scores: keep other bonuses the fill phase may use (Fury vs Glory), and
        // only one of exact duplicates.
        Gear a = pool.get(j), b = pool.get(i);
        return noWorseBonuses(a, b) && (!noWorseBonuses(b, a) || preferredDuplicate(a, b));
    }

    /** Whether another item in the pool is an exact duplicate of this one that is preferred to it. */
    private boolean outranked(Gear item, List<Gear> pool){
        return pool.stream().anyMatch(other -> other != item && noWorseBonuses(other, item) && noWorseBonuses(item, other)
            && access.itemCost(other) == access.itemCost(item) && access.risk(other) == access.risk(item)
            && isSpecial(other) == isSpecial(item) && preferredDuplicate(other, item));
    }

    /**
     * Of two exact duplicates: the one held, then a catalogue item over a cosmetic copy, then the newer catalogue
     * item, so kitted and upgraded versions (Masori assembler over Ava's assembler) win over the base.
     */
    private boolean preferredDuplicate(Gear a, Gear b){
        if(access.owns(a) != access.owns(b)) return access.owns(a);
        boolean catalogueA = a.getId() == a.getCombatId();
        if(catalogueA != (b.getId() == b.getCombatId())) return catalogueA;
        return catalogueA ? a.getId() > b.getId() : a.getId() < b.getId();
    }

    /** Package-private: {@link CosmeticVariants#equivalent} compares the same bonuses. */
    static boolean noWorseBonuses(Gear candidate, Gear current){
        return candidate != null && current != null && noWorse(candidate, current, STATS.size() - 1);
    }

    private boolean required(Gear item){
        return slayerEquipmentRequired && SlayerEquipment.isRequired(monster, settings, item);
    }

    private static boolean isSpecial(Gear item){ return SPECIAL_GEAR.matches(item.getLowerCombatName()); }

    private List<Gear> weapons(Combat cls){
        Lock weaponLock = settings.getLocks().get(WEAPON);
        List<Gear> out = new ArrayList<>();
        List<Gear> byHand = new ArrayList<>();
        var alone = new Outfit();
        for(Gear w : data.getItems(WEAPON)){
            alone.set(WEAPON, w);
            // Locks restrict the candidates but never bypass wear or availability rules.
            if(!access.usable(w) || !access.withinWildernessRisk(alone) || weaponLock != null
                && (weaponLock.getKind() != Lock.Kind.ITEM
                || w.getId() != weaponLock.getItemId()) || handsReason(w) != null) continue;
            if(!supports(w, cls)){
                if(cls == Combat.MAGIC && !ctx.getModifiers().isSpecialAttack() && !settings.isPreventManualCast())
                    byHand.add(w);
                continue;
            }
            if(ctx.getModifiers().isSpecialAttack() && !hasSpecialAttack(w, cls)) continue;
            out.add(w);
        }
        // With no Magic weapon left (none held, or the weapon locked to another kind), spells are cast by hand.
        return withoutCosmeticCopies(out.isEmpty() ? byHand : out);
    }

    /**
     * One weapon per set of cosmetic variants: the owned or cheapest priced one, then the snapshot item. Each copy
     * would repeat the same ascent and crowd distinct weapons out of the capped preselection and refinement sweeps.
     * A cheaper copy over the Wilderness value limit doesn't replace a dearer one under it, so both stay.
     */
    private List<Gear> withoutCosmeticCopies(List<Gear> weapons){
        var byCombatId = weapons.stream().collect(groupingBy(Gear::getCombatId));
        return weapons.stream().filter(w -> byCombatId.get(w.getCombatId()).stream()
            .noneMatch(other -> other != w && preferredCopy(other, w) && CosmeticVariants.equivalent(other, w)))
            .collect(toList());
    }

    /** Whether {@code a} serves wherever {@code b} does, at no greater cost or Wilderness risk. */
    private boolean preferredCopy(Gear a, Gear b){
        // An unknown price is never assumed free: a priced copy wins over an unpriced one.
        long costA = access.unpriced(a) ? Long.MAX_VALUE : access.itemCost(a);
        long costB = access.unpriced(b) ? Long.MAX_VALUE : access.itemCost(b);
        if(costA > costB || access.risk(a) > access.risk(b)) return false;
        if(costA < costB || access.risk(a) < access.risk(b)) return true;
        // Free and untradeable copies tie on cost: the one held is the one to show and highlight.
        if(access.owns(a) != access.owns(b)) return access.owns(a);
        boolean snapshotA = a.getId() == a.getCombatId(), snapshotB = b.getId() == b.getCombatId();
        return snapshotA != snapshotB ? snapshotA : a.getId() < b.getId();
    }

    /** Whether the setup meets this search's fire protection rule: full protection, a fire shield, or none. */
    private boolean fireProtects(Outfit l){
        return isFireProtectionRequired() ? Dragonfire.protects(monster, l, settings, levels)
            : !fireShieldRequired || Dragonfire.cutsBreath(monster, l);
    }

    /**
     * Whether setups must block the target's dragonfire or icy breath. Protection that no usable shield, antifire or
     * prayer can give (all excluded, unowned, or ruled out by a lock) is lifted rather than emptying the search; a
     * usable fire shield is then still required ({@link #isFireShieldRequired}).
     */
    public boolean isFireProtectionRequired(){
        if(fireProtectionRequired == null){
            Lock lock = settings.getLocks().get(SHIELD);
            Gear lockedWeapon = access.lockedItem(WEAPON);
            boolean shieldFree = lockedWeapon == null || !lockedWeapon.isTwoHanded();
            boolean possible = Dragonfire.protects(monster, (Gear) null, settings, levels), shieldPossible = false;
            for(Gear shield : data.getItems(SHIELD)){
                boolean wearable = shieldFree && access.usable(shield) && permits(lock, shield);
                possible |= wearable && Dragonfire.protects(monster, shield, settings, levels);
                shieldPossible |= wearable && Dragonfire.cutsBreath(monster, shield);
            }
            boolean applies = Dragonfire.applies(monster);
            fireProtectionRequired = applies && possible;
            fireShieldRequired = applies && !possible && shieldPossible;
        }
        return fireProtectionRequired;
    }

    /** Whether, without full protection, a fire shield is still required to cut the breath (Wiki: Dragonfire). */
    public boolean isFireShieldRequired(){
        isFireProtectionRequired();
        return fireShieldRequired;
    }

    /** Whether the slot's lock leaves room for the item: none, a fill lock, or that item. */
    private static boolean permits(Lock lock, Gear item){
        return lock == null || lock.getKind() == Lock.Kind.FILL
            || lock.getKind() == Lock.Kind.ITEM && lock.getItemId() == item.getId();
    }

    private boolean recoveryRequired(){
        if(recoveryRequired == null){
            // A cape locked to anything else, or left empty, lifts the rule rather than blocking ranged.
            Lock lock = settings.getLocks().get(CAPE);
            recoveryRequired = settings.isRequireAtlatlAmmoRecovery() && data.getItems(CAPE).stream()
                    .anyMatch(cape -> isAmmoRecoveryCape(cape) && access.usable(cape) && permits(lock, cape));
        }
        return recoveryRequired;
    }

    /** Whether any of the weapon's styles in this class has a damaging special attack. */
    private boolean hasSpecialAttack(Gear weapon, Combat cls){
        var l = new Outfit();
        l.set(WEAPON, weapon);
        for(String raw : weapon.getStyles()){
            Style style = Style.parse(raw);
            if(style != null && classOf(style) == cls){
                l.setStyle(style);
                if(SpecialAttack.of(l, ctx) != null) return true;
            }
        }
        return false;
    }

    /** @param anyType allow every attack type of the class, not just the searched tab's (spec weapons) */
    List<Option> options(Gear weapon, Combat cls, boolean anyType){
        List<Option> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        boolean byHand = cls == Combat.MAGIC && !anyType && !ctx.getModifiers().isSpecialAttack()
            && !settings.isPreventManualCast() && styleAllowed(weapon, Style.MANUAL_CAST, false);
        // Any weapon can cast a spell by hand, including one it can't autocast, unless the spell needs its own staff.
        List<Spell> spells = cls == Combat.MAGIC ? strongest(byHand ? autocastableSpells : autocastableSpells.stream()
            .filter(spell -> spell.castableWith(weapon.getCombatId())).collect(toList()), weapon) : emptyList();
        boolean autocasts = false, handOnly = HAND_CAST_STAVES.matches(weapon.getLowerCombatName());
        for(String raw : weapon.getStyles()){
            Style s = Style.parse(raw);
            if(s == null || classOf(s) != cls || !seen.add(s.getType() + "/" + s.getStance())
                || !styleAllowed(weapon, s, anyType)) continue;
            if(cls == Combat.MAGIC){
                if(weapon.getSubcategory().equals("salamander") && salamanderMaxHit(weapon, ctx.getMagic()) > 0){
                    out.add(new Option(s, null));
                } else if(s.isAutocast()){
                    autocasts = true;
                    for(Spell spell : spells){
                        if(spell.castableWith(weapon.getCombatId()) && !(handOnly && SpellRules.staffBound(spell)))
                            out.add(new Option(s, spell));
                    }
                } else if(isPoweredStaff(weapon) && poweredStaffMaxHit(weapon, ctx.getMagic()) > 0){
                    out.add(new Option(s, null));
                }
            } else {
                out.add(new Option(s, null));
            }
        }
        if(byHand){
            for(Spell spell : spells){
                boolean castable = spell.castableWith(weapon.getCombatId()), bound = SpellRules.staffBound(spell);
                if((!autocasts || !castable || handOnly && bound) && (castable || !bound))
                    out.add(new Option(Style.MANUAL_CAST, spell));
            }
        }
        return out;
    }

    /** Reach, attack type and experience filter. */
    private boolean styleAllowed(Gear weapon, Style s, boolean anyType){
        if(!AttackReach.canReach(monster, weapon, s, settings.getTargetDistance())
            || !anyType && !settings.getStyles().contains(tabType(weapon, s))) return false;
        String stance = s.getStance();
        boolean melee = s.isMelee(), controlled = melee && stance.equals("controlled");
        boolean grantsAttack = melee && (stance.equals("accurate") || controlled);
        boolean grantsStrength = melee && (stance.equals("aggressive") || controlled);
        boolean grantsDefence = (melee && (stance.equals("defensive") || controlled)) || stance.equals("longrange");
        return (settings.isAttackXp() || !grantsAttack) && (settings.isStrengthXp() || !grantsStrength)
            && (settings.isDefenceXp() || !grantsDefence);
    }

    /**
     * The spells worth scoring with this weapon: a spell is dropped when a stronger tier of the same element or
     * ancient school is also castable, since nothing the setup wears can make the weaker one win.
     */
    private List<Spell> strongest(List<Spell> spells, Gear weapon){
        if(chaosGauntlets == null)
            chaosGauntlets = data.getItems(HANDS).stream()
                .anyMatch(hands -> hands.getLowerCombatName().startsWith("chaos gauntlets") && access.usable(hands));
        boolean twinflame = weapon.getLowerCombatName().startsWith("twinflame staff");
        return spells.stream().filter(weak -> !pruneSpells || spells.stream().noneMatch(
            strong -> SpellRules.outclasses(strong, weak, ctx.getMagic(), twinflame, chaosGauntlets, ctx.getAoeTargets() > 1)))
            .collect(toList());
    }
    private List<Gear> compatibleAmmo(Gear weapon, boolean firesAmmoSlot){
        Lock ammoLock = firesAmmoSlot ? settings.getLocks().get(AMMO) : null;
        // Cosmetic copies such as poisoned arrows have ids the Wiki's ammunition list doesn't name; they follow
        // their original, after it so equal-strength ties keep the listed order.
        return Stream.concat(weapon.getAmmunition().stream().map(id -> data.getItem(AMMO, id)).filter(Objects::nonNull),
                data.getItems(AMMO).stream()
                    .filter(a -> a.getCombatId() != a.getId() && weapon.getAmmunition().contains(a.getCombatId())))
            .filter(a -> access.usable(a)
                && (ammoLock == null || ammoLock.getKind() == Lock.Kind.ITEM && ammoLock.getItemId() == a.getId()))
            .sorted(comparingInt((Gear a) -> -a.getRangedStr())).collect(toList());
    }

    /** Why a locked weapon gives no setup at all in this search, in plain words, or null if it can be searched. */
    public String weaponLockReason(Gear weapon){
        String reason = access.unusableReason(weapon);
        if(reason != null) return reason;
        reason = handsReason(weapon);
        if(reason != null) return reason;
        boolean anyStyle = false;
        for(Combat cls : Combat.values()){
            if(!supports(weapon, cls) || !EncounterImmunities.classAllowed(monster, cls) || options(weapon, cls, false).isEmpty())
                continue;
            anyStyle = true;
            if(ctx.getModifiers().isSpecialAttack() && !hasSpecialAttack(weapon, cls)) continue;
            boolean fires = firesAmmoSlot(weapon);
            if((fires || loadsAmmo(weapon)) && compatibleAmmo(weapon, fires).isEmpty())
                return "none of its ammunition can be used" + (fires && settings.getLocks().containsKey(AMMO)
                    ? " with the ammo slot lock" : "");
            return null;
        }
        return anyStyle ? "it has no damaging special attack (Only special attacks is on)"
            : "none of its attack styles are allowed by your style, experience or distance settings";
    }

    /** Why the weapon's hands rule it out: a locked shield slot or the one- or two-handed setting; null if they don't. */
    private String handsReason(Gear weapon){
        Lock shieldLock = settings.getLocks().get(SHIELD);
        if(weapon.isTwoHanded() && shieldLock != null && shieldLock.getKind() != Lock.Kind.EMPTY)
            return "it's two-handed and the shield slot is locked";
        if(settings.getWeaponHands() == WeaponHands.ONE_HANDED && weapon.isTwoHanded())
            return "it's two-handed and the search only allows one-handed weapons";
        return settings.getWeaponHands() == WeaponHands.TWO_HANDED && !weapon.isTwoHanded()
            ? "it's one-handed and the search only allows two-handed weapons" : null;
    }

    @Value
    static class Option {
        Style style;
        Spell spell;

        /** Leaves the loadout attacking this way. */
        void apply(Outfit l){
            l.setStyle(style);
            l.setSpell(spell);
        }
    }

    /** A spec loadout, one special attack with it, and the GP it adds to the worn setup. */
    @Value
    private static class Held {
        Outfit loadout;
        Dps result;
        long cost;
    }

    @Value
    private static class Specced {
        SpecialPlan plan;
        /** The worn setup's whole-kill rates with the specs mixed in. */
        Dps result;
        /** The worn setup the specs are mixed into (with lightbearer, when it pays). */
        Outfit worn;
    }

    @Value
    private static class Found {
        Outfit loadout;
        double score;
        long cost;
    }
}
