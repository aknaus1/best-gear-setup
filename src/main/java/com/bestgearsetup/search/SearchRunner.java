package com.bestgearsetup.search;

import com.bestgearsetup.Assumptions;
import com.bestgearsetup.Options;
import com.bestgearsetup.SearchResults;
import com.bestgearsetup.account.*;
import com.bestgearsetup.calc.*;
import com.bestgearsetup.data.*;
import com.bestgearsetup.live.*;
import com.bestgearsetup.supplies.GodWarsProtection;
import com.bestgearsetup.ui.Sidebar;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * A search on the search thread: limits and fight context from a search's settings snapshot, each style tab from
 * the tab cache or the optimizer, then the notes, warnings and {@link SearchResults} the panel shows. The plugin
 * takes the account snapshot on the client thread and starts, cancels and invalidates searches.
 */
@Slf4j
@RequiredArgsConstructor
public class SearchRunner
{
	/** Read when a search runs: Guice and tests set the plugin's loader after the plugin is built. */
	private final Supplier<GameDataLoader> api;
	/** The plugin's search generation: a newer search, a cleared search or shutdown bumps it. */
	private final AtomicInteger searchGeneration;
	/** Swing thread, later: act on the panel while that search generation is current. */
	private final BiConsumer<Integer, Consumer<Sidebar>> onPanel;
	/** Runs the recalculations queued for the shown results. */
	private final Runnable recalculate;
	/** Marks the current search failed. */
	private final Runnable searchFailed;

	/** The skills a potion can boost, each with the combat class whose potion setting applies to it. */
	private static final String[] BOOST_SKILLS = {"attack", "strength", "ranged", "magic"};
	private static final Combat[] BOOST_CLASSES = {Combat.MELEE, Combat.MELEE, Combat.RANGED, Combat.MAGIC};

	/**
	 * Each style tab's setups by {@link SearchInputs}: repeating a search, toggling a style or rerunning after a
	 * presentation change reuses the tabs whose inputs are unchanged. An entry is its key's small parts and at most
	 * a few setups of catalogue items, a few KB; the large parts (prices, owned gear) are one copy per content (see
	 * {@link SearchInputs#SHARED}). 128 tabs is about ten searches of every style with their Best in slot
	 * comparisons: normally a megabyte or two, and only if every entry were searched under different Grand Exchange
	 * prices would each pin its own price map.
	 */
	public final SearchCache<SearchInputs, List<Setup>> tabCache = new SearchCache<>(128);

	/**
	 * @param comparison whether this is the Best in slot search the shown results are compared with: its tabs go to
	 * the style tabs' percentages, and a failure is only logged, as the shown results stay valid
	 * @param geQuotes the Grand Exchange prices that comparison searches with, and Wilderness risk values;
	 * {@code quotes} without No GE's shop prices
	 * @param shops No GE's shop stock as {@code quotes} were priced with it, or null
	 */
	public void runSearch(Game data, Summary summary, Levels knownLevels, boolean rememberedLevels,
		Set<String> prayerUnlocks, Boolean kourendElite, boolean karuulmDungeon, int mining, Map<Integer, Long> quotes,
		Map<Integer, Long> geQuotes, ShopStock shops, Set<Integer> owned,
		Map<Integer, Long> quantities, int generation, Options config, LiveRaid liveRaid, List<String> detectedNotes, long epoch,
		boolean comparison)
	{
		try
		{
			boolean assumedLevels = knownLevels == null;
			Levels levels = assumedLevels ? Levels.maxed() : knownLevels;
			Monster baseMonster = api.get().getMonster(summary);
			Specials specials = specials(config);
			// Wiki order: raid scaling, health-dependent stats, then pre-fight defence reductions.
			Scaling.Settings raid = raidSettings(levels, mining, config);
			if (liveRaid.maxCombat > 0 && liveRaid.maxCombat <= 126) { raid = raid.toBuilder().partyMaxCombat(liveRaid.maxCombat).build(); }
			Monster scaled = Scaling.apply(baseMonster, raid);
			scaled.setPhase(config.encounterPhase());
			EncounterPhases.applyStats(scaled);
			Monster monster = specials.apply(MonsterStates.atHealth(scaled, 0));

			boolean eliteDiary = Boolean.TRUE.equals(kourendElite);
			ShopStock stock = shopStock(config, shops);
			Limits base = buildSettings(config);
			// No GE already limits Best in slot to what shops sell, so Tradeable only doesn't apply with it.
			Limits settings = base.toBuilder().kourendEliteDiary(eliteDiary).karuulmDungeon(karuulmDungeon)
				.shopStock(stock).tradeableOnly(tradeableOnly(config, shops)).build();
			Map<Combat, OffensivePrayer> prayers = new EnumMap<>(Combat.class);
			Predicate<String> available = Unlocks.available(prayerUnlocks, config.excludedPrayers());
			for (Combat cls : Combat.values())
			{
				OffensivePrayer p = Unlocks.best(data.getPrayers(cls), levels, available);
				if (p != null)
				{
					prayers.put(cls, p);
				}
			}
			Predicate<Potion> boosts = BoostAccess.allowed(settings.getMode(), owned)
				.and(p -> !settings.getExcluded().contains(p.getId()));
			int[] boosted = boostBases(levels);
			for (int i = 0; i < boosted.length; i++)
			{
				boosted[i] = PotionChoice.boostedLevel(data, BOOST_SKILLS[i], boosted[i], boosts, monster);
			}
			Context ctx = new Context(monster, levels, config.onSlayerTask(),
				boosted[0], boosted[1], boosted[2], boosted[3], prayers,
				config.thrall() && settings.getSpellbooks().contains("arceuus"))
				.withFightOptions(config.aoe() ? config.aoeTargets() : 1, 0)
				.withModifiers(CombatModifiers.builder().currentHitpoints(config.currentHitpoints())
					.wilderness(config.wilderness())
					.forinthrySurge(config.forinthrySurge())
					.weaponPoison(config.weaponPoison()).charge(config.charge())
					.markOfDarkness(markOfDarkness(settings)).sunfireRunes(config.sunfireRunes())
					.unlocks(prayerUnlocks == null ? Unlocks.GATED : prayerUnlocks)
					.kandarinDiary(config.kandarinDiary()).soulreaperStacks(config.soulreaperStacks())
					.miningLevel(config.miningLevel() == 0 ? mining : config.miningLevel()).build())
				// HP-dependent target stats are re-derived in the same order for whole-fight averages.
				.withHealthStates(hp -> specials.apply(MonsterStates.atHealth(scaled, hp)));
			// One tab per attack type: melee is optimised separately for stab, slash and crush.
			// An EnumSet, so already in declaration order.
			List<Style.Type> types = new ArrayList<>(settings.getStyles());
			// A newer search, a cleared search or shutdown bumps the generation.
			BooleanSupplier cancelled = () -> generation != searchGeneration.get();
			SearchProgress progress = new SearchProgress(types.size(),
				percent -> onPanel.accept(generation, p -> p.showProgress(percent)));
			// Built here, off the client thread; everything after the tabs (notes, locks, warnings) runs every time.
			SearchInputs inputs = SearchInputs.of(data, summary.getName(), levels, boosted, prayerUnlocks, eliteDiary,
				karuulmDungeon, mining, liveRaid.maxCombat, quotes, geQuotes, owned, quantities, config);
			Map<Style.Type, List<Setup>> byType = new LinkedHashMap<>();
			Function<Limits, Optimizer> optimizerFor = s -> new Optimizer(data, ctx, s, owned::contains,
				id -> quantities.getOrDefault(id, 0L), item -> price(quotes, item));
			Function<Style.Type, Optimizer> optimizer = type ->
			{
				Optimizer o = optimizerFor.apply(settings.toBuilder().styles(EnumSet.of(type)).build());
				o.getAccess().setRiskPriceFn(item -> price(geQuotes, item));
				return o;
			};
			for (int i = 0; i < types.size() && !cancelled.getAsBoolean(); i++)
			{
				if (comparison)
					recalculate.run();
				int tab = i;
				Style.Type type = types.get(i);
				DoubleConsumer done = fraction -> progress.update(tab, fraction);
				List<Setup> found = searchTab(inputs.tab(type), epoch, cancelled, done,
					() -> optimizer.apply(type).optimize(classOf(type), cancelled, done));
				if (!found.isEmpty())
				{
					byType.put(type, found);
				}
			}
			if (cancelled.getAsBoolean())
			{
				return;
			}
			progress.complete();
			if (cancelled.getAsBoolean())
			{
				return;
			}
			if (comparison)
			{
				// Its own calculators: the peek wears your items where they tie, in its fight.
				Map<Style.Type, Optimizer> calculators = new EnumMap<>(Style.Type.class);
				onPanel.accept(generation, p -> p.showBestInSlot(byType, type -> calculators.computeIfAbsent(type, optimizer)));
				return;
			}
			// Also asked whether fire protection could be met, so the note, warning and antifire agree with the search.
			Optimizer checker = optimizerFor.apply(settings);
			// A fire shield without an antifire meets the requirement too, so it gets the note and no warning.
			boolean fireProtected = checker.isFireProtectionRequired() || checker.isFireShieldRequired();
			List<String> notes = describeSearch(baseMonster, scaled, monster, ctx, settings, raid, config,
				fireProtected);
			// The god items a God Wars trip wears or carries, from the items this search could wear.
			List<GodWarsProtection.Need> godItems = config.godItems() ? GodWarsProtection.needs(data, monster,
				checker.getAccess()::unusableReason, owned::contains, item -> price(quotes, item)) : Collections.emptyList();
			addNote(notes, GodWarsProtection.note(godItems));
			notes.addAll(detectedNotes);
			if (prayerUnlocks == null)
			{
				notes.add("Prayer unlocks are unknown until you log in; Piety, Rigour, Augury and similar are assumed unlocked.");
			}
			if (kourendElite == null && !eliteDiary && SlayerEquipment.inKaruulm(baseMonster, settings))
			{
				notes.add("Elite Kourend & Kebos Diary status is unknown until you log in, so Karuulm boots are required.");
			}
			String unpricedNote = unpricedNote(data, quotes, settings);
			if (unpricedNote != null)
			{
				notes.add(0, unpricedNote);
			}
			List<LockStatus> locks = LockStatus.check(data, checker, settings.getLocks());
			List<String> warnings = new ArrayList<>();
			if (!fireProtected && Dragonfire.applies(monster))
			{
				warnings.add("No usable fire protection (excluded or not owned), so its breath isn't blocked.");
			}
			if (settings.getStyles().contains(Style.Type.MAGIC))
			{
				List<Spell> castable = SpellRules.autocastSpells(data, ctx.getMagic(), monster, settings);
				String spellNote = spellFilterNote(settings.getSpellFilter(), castable);
				addNote(warnings, spellNote != null ? spellNote : staffBoundNote(settings.getSpellFilter(), castable,
					byType.getOrDefault(Style.Type.MAGIC, Collections.emptyList())));
			}
			Map<Style.Type, Optimizer> recalculators = new EnumMap<>(Style.Type.class);
			SearchResults found = new SearchResults(monster, ctx.getTargetHitpoints(), byType, notes, ctx.getPrayers(),
				potionsUsed(data, levels, monster, boosts), assumedLevels, locks, markOfDarkness(settings),
				rememberedLevels, warnings,
				Thrall.eligibleType(monster) == null ? null : ctx.getThrall(), raidScaling(baseMonster, raid, liveRaid.raidDetected),
				scaled.getDefenceLevel(), levels.getMagic(), ctx.getMagic(), levels, Unlocks.excluded(config.excludedPrayers()),
				fireProtected && Dragonfire.takesPotion(monster) ? settings.getAntifire() : Antifire.NONE, godItems,
				// One per tab, built on first use by the search thread; the what-if swaps of each tab share it.
				type -> recalculators.computeIfAbsent(type, optimizer),
				// At Grand Exchange value, as the Wilderness limits count it; the kept items are "Expensive items allowed".
				!ctx.getModifiers().isWilderness() ? null
					: setup -> Access.lostOnDeath(setup, settings.getMaxExpensiveItems(), item -> price(geQuotes, item)));
			// Loads the overhead notes here rather than on the Swing thread when the first result is shown.
			Overheads.recommend(monster, Combat.MELEE);
			onPanel.accept(generation, p -> p.showResults(found));
			if (!byType.isEmpty() && (settings.getMode() != SearchMode.UNLIMITED || settings.getShopStock() != null
				|| settings.isTradeableOnly()))
			{
				// Then, on the same task, so it never delays these results and a newer search cancels it: the plain
				// Best in slot search the style tabs compare with. Ownership only breaks ties there, so it is
				// searched without any, and its cached tabs survive gear changes.
				runSearch(data, summary, knownLevels, rememberedLevels, prayerUnlocks, kourendElite, karuulmDungeon, mining,
					geQuotes, geQuotes, null, Collections.emptySet(), Collections.emptyMap(), generation, bestInSlot(config), liveRaid,
					detectedNotes, epoch, true);
			}
		}
		catch (IOException | RuntimeException | Error e)
		{
			// Errors (e.g. assertion failures) would otherwise vanish inside the executor's Future.
			log.warn("Best setup search failed", e);
			if (comparison)
			{
				return;
			}
			if (generation == searchGeneration.get())
			{
				searchFailed.run();
			}
			onPanel.accept(generation, p ->
			{
				// The kept results belong to an earlier search; don't leave them beside the failure.
				p.clearResults("");
				p.showError(failure(e));
			});
		}
	}

	/** The panel's error for a failed search: the exception's message, or its kind when it has none. */
	public static String failure(Throwable e)
	{
		String message = e.getMessage();
		return "Search failed: " + (message == null || message.isBlank() ? e.getClass().getSimpleName() : message);
	}

	/** A search's settings in plain Best in slot mode: No GE and Tradeable only are ignored, and the antifire is bought. */
	public static Options bestInSlot(Options config)
	{
		return Assumptions.capture(config, Map.of(Options.MODE_KEY, SearchMode.UNLIMITED, Options.NO_GE_KEY, false,
			Options.TRADEABLE_ONLY_KEY, false,
			"antifire", BoostAccess.antifire(SearchMode.UNLIMITED, Collections.emptySet(), SearchInputs.excluded(config))));
	}

	/**
	 * One style tab's setups: those remembered for these inputs, else a new search's. A search is remembered only if
	 * it was never cancelled (the generation only moves on, so not cancelled now means not cancelled while it ran):
	 * a cancelled optimiser can return a partial list. Shared lists are read-only, and nothing changes a returned
	 * setup or needs the optimiser that found it.
	 */
	public List<Setup> searchTab(SearchInputs key, long epoch, BooleanSupplier cancelled, DoubleConsumer progress,
		Supplier<List<Setup>> search)
	{
		List<Setup> found = tabCache.get(key, epoch);
		if (found != null)
		{
			progress.accept(1);
			return found;
		}
		found = Collections.unmodifiableList(search.get());
		if (!cancelled.getAsBoolean())
		{
			tabCache.put(key, found, epoch);
		}
		return found;
	}

	private static Combat classOf(Style.Type type)
	{
		switch (type)
		{
			case RANGED:
			case ATLATL:
				return Combat.RANGED;
			case MAGIC:
				return Combat.MAGIC;
			default:
				return Combat.MELEE;
		}
	}

	public static Map<Combat, List<Potion>> potionsUsed(Game data, Levels levels, Monster target, Predicate<Potion> boosts)
	{
		Map<Combat, List<Potion>> out = new EnumMap<>(Combat.class);
		int[] base = boostBases(levels);
		Potion[] picks = new Potion[base.length];
		for (int i = 0; i < base.length; i++)
		{
			picks[i] = PotionChoice.resolve(data, BOOST_SKILLS[i], base[i], boosts, target);
		}
		preferCombined(data, base, boosts, picks);
		for (int i = 0; i < base.length; i++)
		{
			Potion p = picks[i];
			if (p == null)
			{
				continue;
			}
			List<Potion> list = out.computeIfAbsent(BOOST_CLASSES[i], k -> new ArrayList<>());
			int same = list.stream().map(Potion::getId).collect(Collectors.toList()).indexOf(p.getId());
			if (same < 0)
			{
				list.add(p);
			}
			else if (BOOST_SKILLS[i].equals("strength"))
			{
				// Keep a combat potion or overload as its Strength boost, the one the atlatl uses.
				list.set(same, p);
			}
		}
		return out;
	}

	/**
	 * A (super) combat potion in place of the attack and strength potions it matches, when allowed and as strong in
	 * both: one bottle and one inventory slot instead of two.
	 */
	private static void preferCombined(Game data, int[] base, Predicate<Potion> boosts, Potion[] picks)
	{
		if (picks[0] == null || picks[1] == null)
			return;
		Integer combo = BoostAccess.combined(picks[0].getId(), picks[1].getId());
		if (combo == null)
			return;
		Potion attack = potion(data, BOOST_SKILLS[0], combo);
		Potion strength = potion(data, BOOST_SKILLS[1], combo);
		if (attack != null && strength != null && boosts.test(attack) && boosts.test(strength)
			&& attack.boost(base[0]) >= picks[0].boost(base[0]) && strength.boost(base[1]) >= picks[1].boost(base[1]))
		{
			picks[0] = attack;
			picks[1] = strength;
		}
	}

	private static Potion potion(Game data, String skill, int id)
	{
		return data.getPotions(skill).stream().filter(p -> p.getId() == id).findFirst().orElse(null);
	}

	/** Base levels of the boosted skills, in the order of {@link #BOOST_SKILLS}. */
	private static int[] boostBases(Levels levels)
	{
		return new int[]{levels.getAttack(), levels.getStrength(), levels.getRanged(), levels.getMagic()};
	}

	static Limits buildSettings(Options config)
	{
		// In Style.Type order.
		boolean[] allowed = {config.styleStab(), config.styleSlash(), config.styleCrush(), config.styleRanged(),
			config.styleMagic(), config.styleAtlatl()};
		Set<Style.Type> styles = EnumSet.noneOf(Style.Type.class);
		for (Style.Type type : Style.Type.values())
		{
			if (allowed[type.ordinal()])
			{
				styles.add(type);
			}
		}
		Set<String> books = new HashSet<>(Options.SPELLBOOKS);
		books.removeAll(Unlocks.excluded(config.excludedSpellbooks()));
		return Limits.builder()
			.mode(config.mode())
			.tradeableOnly(config.tradeableOnly() && config.mode() == SearchMode.UNLIMITED)
			.budget(Math.max(0, Budget.parse(config.budget())))
			.wildernessRiskLimited(config.wilderness() && config.limitWildernessRisk())
			.maxExpensiveItems(Math.max(0, Math.min(11, config.maxExpensiveItems())))
			.expensiveItemThreshold(Math.max(0, Budget.parse(config.expensiveItemThreshold())))
			.maxTotalRisk(Math.max(0, Budget.parse(config.maxTotalRisk())))
			.spellbooks(books)
			.spellFilter(SpellFilter.parse(config.blockedSpells(), config.forcedSpells()))
			.styles(styles)
			.weaponHands(config.weaponHands())
			.calcMode(config.calcMode())
			.attackXp(config.attackXp())
			.strengthXp(config.strengthXp())
			.defenceXp(config.defenceXp())
			.membersItems(config.membersItems())
			.dmmItems(config.dmmItems())
			.betaItems(config.betaItems())
			.bountyHunterItems(config.bountyHunterItems())
			.requireAtlatlAmmoRecovery(config.requireAtlatlAmmoRecovery())
			.preventManualCast(config.preventManualCast())
			.fillMode(config.fillMode())
			.defenceFocus(config.defenceFocus())
			.fillMarginPercent(config.fillMargin())
			.ammoCount(config.ammoCount())
			.killSpecials(config.killSpecials()).specEnergy(config.specEnergy())
			.drainSpecs(config.drainSpecs())
			.antifire(config.antifire())
			.protectMagic(!Unlocks.excluded(config.excludedPrayers()).contains("protect from magic"))
			// The search's own snapshot, not the live settings, which can change while it waits to run.
			.locks(Lock.parse(config.locks()))
			.excluded(SearchInputs.excluded(config))
			.build();
	}

	private static Scaling.Settings raidSettings(Levels levels, int mining, Options config)
	{
		return Scaling.Settings.builder()
			.partySize(config.raidPartySize())
			.toaRaidLevel(config.toaRaidLevel())
			.toaPathLevel(config.toaPathLevel())
			.coxChallengeMode(config.coxChallengeMode())
			.partyMaxCombat(levels.combatLevel())
			.partyMaxHitpoints(levels.getHitpoints())
			.partyAverageMining(config.miningLevel() == 0 ? mining : config.miningLevel())
			.build();
	}

	private Specials specials(Options config)
	{
		return Specials.builder()
			.vulnerability(config.specVulnerability() || config.specTomeOfWater())
			.tomeOfWater(config.specTomeOfWater())
			.elderMaul(config.specElderMaul())
			.dragonWarhammer(config.specDwh())
			.emberlight(config.specEmberlight())
			.arclight(config.specArclight())
			.tonalztics(config.specTonalztics())
			.bandosGodswordDamage(config.specBgsDamage())
			.seercullDamage(config.specSeercullDamage())
			.ayakDamage(config.specAyakDamage())
			.build();
	}

	/** The party scaling a raid target was searched with, such as "ToB party: 3 (live)"; null outside raids. */
	static String raidScaling(Monster target, Scaling.Settings raid, boolean live)
	{
		int party = raid.getPartySize();
		String end = live ? " (live)" : " (Fight settings)";
		switch (Scaling.raid(target))
		{
			case COX:
				return "CoX party: " + party + (raid.isCoxChallengeMode() ? ", Challenge Mode" : "") + end;
			case TOB:
				return "ToB party: " + party + end;
			case TOB_ENTRY:
				return "ToB entry party: " + party + end;
			case TOA:
				return "ToA party: " + party + ", raid level " + raid.getToaRaidLevel() + end;
			case TFA:
				return "TFA party: " + party + (party < 2 ? " (scaled as 2)" : "") + end;
			default:
				return null;
		}
	}

	/** Adds a note that applies; null means it doesn't. */
	private static void addNote(List<String> notes, String note)
	{
		if (note != null)
		{
			notes.add(note);
		}
	}

	/** The damage-over-time effects this target resists, or null when it takes them all. */
	private static String statusNote(Monster target)
	{
		Immunities.Immunity im = Immunities.of(target);
		List<String> resisted = new ArrayList<>();
		if (im.isPoisonImmune())
		{
			resisted.add("poison immune");
		}
		if (im.isVenomBecomesPoison() || im.isVenomImmune())
		{
			resisted.add(im.isVenomBecomesPoison() ? "venom becomes poison" : "venom immune");
		}
		if (im.getBurnImmunity() >= Immunities.BURN_NORMAL)
		{
			resisted.add(im.getBurnImmunity() >= Immunities.BURN_STRONG ? "burn immune" : "strong burns only");
		}
		return resisted.isEmpty() ? null : "Damage over time: " + String.join(", ", resisted) + ".";
	}

	private List<String> describeSearch(Monster unscaled, Monster base, Monster drained,
		Context ctx, Limits settings, Scaling.Settings raid, Options config,
		boolean fireProtected)
	{
		// Only this search's own details (its target, inputs and limits), never how the plugin works in general; the
		// header shows party scaling and Defence.
		List<String> notes = new ArrayList<>();
		if (settings.isWildernessRiskLimited())
		{
			notes.add("Wilderness limit: at most " + settings.getMaxExpensiveItems() + " equipped or spec items worth "
				+ Budget.format(settings.getExpensiveItemThreshold()) + " GP or more each" + (settings.getMaxTotalRisk() > 0
				? ", and at most " + Budget.format(settings.getMaxTotalRisk()) + " GP lost on death with the rest." : "."));
			if (Budget.parse(config.maxTotalRisk()) < 0)
			{
				notes.add(0, "Invalid max total risk: no total limit applies. Enter an amount such as 5m, or 0 for none, in Fight.");
			}
			if (Budget.parse(config.expensiveItemThreshold()) < 0)
			{
				notes.add(0, "Invalid expensive-item threshold: using 0 GP, so every equipped item counts as expensive. Enter an amount such as 500k or 1m in Fight.");
			}
		}
		addNote(notes, statusNote(base));
		addNote(notes, Scaling.describe(unscaled, base, raid));
		addNote(notes, EncounterPhases.describe(base));
		if (base.getName().toLowerCase(Locale.ROOT).startsWith("vardorvis"))
		{
			notes.add("Vardorvis: Defence and Strength follow his HP; DPS is averaged over the fight.");
		}
		if (base.getWeakness() > 0)
		{
			notes.add("Elemental weakness: " + base.getWeaknessType() + " +" + base.getWeakness() + "% base accuracy and damage.");
		}
		if (base.hasAttribute("demon"))
		{
			notes.add(markOfDarkness(settings) ? "Demonbane spells assume Mark of Darkness is active."
				: "Mark of Darkness is excluded, so demonbane spells get only their base demon accuracy bonus.");
		}
		if (ctx.getAoeTargets() > 1)
		{
			notes.add("AoE: " + ctx.getAoeTargets() + " grouped enemies.");
		}
		if (fireProtected)
		{
			addNote(notes, Dragonfire.note(base, settings));
		}
		notes.addAll(SlayerEquipment.notes(base, settings));
		int distance = AttackReach.distance(base, settings.getTargetDistance());
		if (distance > 1)
		{
			notes.add("Fighting distance: " + distance + " tiles.");
		}
		addNote(notes, AttackReach.restrictionNote(base));
		Thrall.Type thrallType = Thrall.eligibleType(base);
		if (Thrall.immune(base) && ctx.getThrall() != null)
		{
			notes.add(base.isImmuneThrall() ? "Thralls: this target is immune, so none are added."
				: "Thralls: none added, because they can't be resurrected in this fight.");
		}
		else if (thrallType == null && ctx.getThrall() != null)
		{
			notes.add("Thralls: none added, because no thrall's combat style can damage this target.");
		}
		else if (thrallType != null && thrallType != Thrall.Type.GHOSTLY && ctx.getThrall() != null)
		{
			notes.add("Thralls: a " + thrallType.getLabel() + " thrall is assumed, because this target is immune to "
				+ (thrallType == Thrall.Type.SKELETAL ? "magic." : "magic and ranged."));
		}
		else if (ctx.getThrall() == null && ctx.isThrall())
		{
			notes.add("Thralls: none added, because they need 38 Magic.");
		}
		if (drained.getMagicLevel() != base.getMagicLevel() || drained.getDefMagic() != base.getDefMagic())
		{
			notes.add(String.format("After specials: Magic %d -> %d, magic defence %d -> %d.",
				base.getMagicLevel(), drained.getMagicLevel(), base.getDefMagic(), drained.getDefMagic()));
		}
		// The search's own snapshot, matching the setups (see buildSettings).
		int locks = settings.getLocks().size();
		int excluded = settings.getExcluded().size();
		if (locks > 0 || excluded > 0)
		{
			notes.add(locks + " slot lock(s), " + excluded + " excluded item(s)");
		}
		return notes;
	}

	/** Mark of Darkness is assumed before demonbane spells unless it is an excluded spell. */
	private static boolean markOfDarkness(Limits settings)
	{
		return !settings.getSpellFilter().getBlocked().contains("mark of darkness");
	}

	/** Explains when spell rules leave no spell to cast; most allowed spells can at least be cast by hand. */
	static String spellFilterNote(SpellFilter filter, List<Spell> castable)
	{
		if (filter.isEmpty() || !castable.isEmpty())
		{
			return null;
		}
		if (!filter.getForced().isEmpty())
		{
			return "Spells: none of the allowed spells ("
				+ filter.getForced().stream().map(Game::titleCase).collect(Collectors.joining(", "))
				+ ") can be cast here; check your Magic level and the target.";
		}
		return "Spells: every spell you could cast here is excluded.";
	}

	/** Explains when the only allowed spells need their own staff and no setup found wields one. */
	static String staffBoundNote(SpellFilter filter, List<Spell> castable, List<Setup> magic)
	{
		if (filter.getForced().isEmpty() || castable.isEmpty() || !castable.stream().allMatch(SpellRules::staffBound)
			|| magic.stream().anyMatch(r -> r.getLoadout().getSpell() != null))
		{
			return null;
		}
		return "Spells: " + castable.stream().map(Spell::toString).collect(Collectors.joining(", "))
			+ " can only be cast with the right staff wielded, and none is available to this search.";
	}

	public static long price(Map<Integer, Long> quotes, Gear item)
	{
		return quotes.getOrDefault(item.getId(), ItemCosts.UNKNOWN);
	}

	/** Budget searches cannot buy what has no price; say how much of the catalogue that removed. */
	static String unpricedNote(Game data, Map<Integer, Long> quotes, Limits settings)
	{
		// No GE buys only shop-stocked items, which always have a price.
		if (settings.getMode() != SearchMode.BUDGET || settings.getShopStock() != null)
		{
			return null;
		}
		Set<Integer> unpriced = new HashSet<>();
		for (Gear item : data.allItems())
		{
			if (!ItemCosts.isKnown(price(quotes, item)))
			{
				unpriced.add(item.getId());
			}
		}
		return unpriced.isEmpty() ? null : unpriced.size() + " item(s) have no current Grand Exchange price, so the"
			+ " budget search only uses them if owned. Prices load after login; search again if this is unexpected.";
	}

	public static ShopStock shopStock(Options config, ShopStock fieldGuide)
	{
		return config.noGe() && !config.mode().isHeldOnly() ? fieldGuide : null;
	}

	/**
	 * Whether Tradeable only applies: in Best in slot only, and not when No GE's shop stock already limits it to what
	 * shops sell. {@code fieldGuide} as for {@link #shopStock}.
	 */
	public static boolean tradeableOnly(Options config, ShopStock fieldGuide)
	{
		return config.tradeableOnly() && config.mode() == SearchMode.UNLIMITED && shopStock(config, fieldGuide) == null;
	}
}
