# Changelog

Notable changes to Best Gear Setup. Version numbers match `version=` in `runelite-plugin.properties`, which
is what the Plugin Hub shows. A branch lists its changes under Unreleased until it merges into `main`, where
they join the newest version: *in progress* while it collects changes, *released* from the day it is sent to
the Plugin Hub.

## Unreleased

- Show the highest available dose of each prayer potion, super restore, Sanfew serum and moonlight moth mix, plus jarred moonlight moths, below bank layouts that recommend prayer or restores.

## 1.1.8 (in progress)

- Outline the displayed raid gear in inventory even when it differs from the bank plan.
- Let Fights edit raid party size, Tombs raid and path levels, and Mining in Assumptions.
- Enable Mining for Chambers and Tombs plans. Share message handling and read raid names from the Assumptions data.
- Read legacy raid preferences directly during migration to avoid duplicating the setting list.
- Show spare prayer potions below the bank inventory for raid presets that reserve super restores for brews.
- Share storage keys and container order between bank loading and item location lists.
- Include cooked Hunter meats in trip food and bank alternatives.
- Share encounter ID checks through the bundled monster tables.
- Plan both Shellbane gryphon fights with a Tortugan shield and at least 40 kg of worn gear. Show equipped weight on the setup.
- Share equipment and lock messages through bundled notes, shorten settings tips and simplify local declarations.
- Limit Salve bonuses to the primary target of bursts, barrages and chinchompas. Keep the primary accuracy roll for chinchompas and remove Avarice damage from their extra hits.
- Set a fighting distance of 1 to 10 tiles in Assumptions for weapon reach and chinchompa fuses.
- Assume an eligible Slayer task when planning bosses that require one in Auto.
- Toggle Bank highlights without clearing the search. It sits with No GE and Tradeable only in compact rows under Gear source.
- Check Emberlight's max hit on Xarth with a boosted, off-task setup.
- Count stored potions in owned setups and withdraw them from the equipment bank layout.
- Move Assumptions labels and search explanations to bundled resources to make room for potion storage.
- Tell Fights when a bank snapshot is available for raid upgrade rankings.
- Correct Dawnbringer's special attack energy cost from 30% to 35%.
- Clear tracked Defence drains at each Sotetseg maze in all Theatre modes.
- Keep only the last two hitsplats for an incoming special attack.
- Share party size counting for the Theatre and Tombs.
- Fix demonbane bonuses, Xarth's Magic defence and the Archive Guardian's Ancient Magicks immunity.
- Model Bork's armour and cannon stun, and score guaranteed max hits on Ocellus's void creatures.
- Move demonbane bonuses, Gauntlet gear, more Defence floors and elemental spell maxima into combat tables.
- Share landed special attacks with a selected raid plan and refresh it when the target's drains change.
- Simplify special weapon lookup and separate client snapshot capture from search scheduling.

## 1.1.7 (released 2026-12-28)

- Prefer owned dragon pickaxe ornaments at Zalcano and show the decorated tool in the worn or carried setup.
- Keep the mining plan steady while processing tephra and retain active gear during inactive forms.
- Plan Zalcano with a pickaxe, mining equipment, tephra and mining hit estimates, and a light inventory.
- Explain mechanic-only targets and inactive boss forms in place of combat setups.
- Offer Best setup on Zalcano even when the action is Mine.
- Document the boss catalogue audit and the skilling plan.
- Share item tables, bank layout and settings helpers to keep the plugin within its source limit.
- Tab and Shift+Tab reach Gear source, No GE, Tradeable only and Use my GP when shown and enabled.
- Show cooked karambwans with the food below the bank layout's inventory even when packed for combo eating.
- Prefer bosses among monster name prefixes, so Enter on blood selects Blood Moon. Tab moves from Search monsters to Version when shown, and typing closes the version list.
- Recommend plain gear until the decorated version is owned. Best in slot also accepts the matching Ghommal hilt for an Avernic defender. Both colours of the amulet of rancour require 90 Hitpoints. Decorated infinity robes, black dragon hunter crossbows and Ghommal defenders keep the base level requirements.
- Show owned karambwans with other food choices when not packed separately. Spare brew doses start below the other foods.

- A boosted level of exactly 100 under a 15% prayer is 115, not 114, and magic max hits such as a base of 25 with 16% magic damage are no longer one short: percentages are applied in whole-number steps.
- An alternative setup's outfit is no longer filled in place while the search compares it, so a cheaper or tied version keeps its filled-slot marks.
- Number boxes in Settings and Assumptions read what is typed to the end or not at all: `1,000` and `50k` used to save 1 and 50, and `2.9` in a whole-number box saved 2.
- The GP boxes in Assumptions accept only amounts. Anything else stays as typed with the reason under it, a cleared box goes back to its default, and the search note about a bad saved value points at Assumptions.
- The Excluded spellbooks tick boxes use the theme's check box style like every other.
- Turning the plugin off releases the Grand Exchange and shop prices of the last search and the catalogue they were read for.
- The list of account subscribers holds at most 32 ids besides the hosted extension, which can always subscribe; a request past that still gets its one answer.
- An extension's inventory cells past the 28th, or of an unknown group, are no longer outlined in the inventory: the bank layout already left them out.
- The tour's Raids and drains step flashes Raid scaling with Preparation, its Prayers and spells step covers Excluded spellbooks, and its Field Guide step links to the Plugin Hub page.
- Monster data: Wiki markup is taken out of attack styles (Araxxor, Dusk, Vespula, Sanguidae, Xarth), and Animated sword is one entry instead of four identical ones. `tools/wiki_monsters.py` does both on the next refresh.
- Internal: single-use numeric constants are written where they are used, with their notes, to keep the source under the size limit.
- The monster search's open matches close on a click anywhere else in the panel or in the game, instead of staying over the controls below them.
- Clicking a style's best setup again drops the weapon remembered for it, so later results open on whatever is then best.
- An extension's owned mark is set or removed only by a Boolean `owned`; a missing or mistyped one no longer removes the mark.
- An owned mark still waiting for the game's thread when the account changes is dropped instead of landing on the new account.
- Owned + budget may assume an imbued or saturated heart, like any potion: both trade on the Grand Exchange, as Tradeable only already assumed.
- Docs: mechanics.md describes Tradeable only, the earned gear that needs owning and the extension messages as they are now (`bankSections`, `npcId`, `specItems`, `preparation`, `phaseGear`, right-click Best setup), and says the extension id is cooperative, not a security boundary; the README lists Tradeable only, Excluded spellbooks and the Settings search.
- Internal: the monster picture test paints through the same read the panel uses, and small simplifications keep the source under the size limit.

- Skip status-effect work for ordinary attacks and reuse thrall tiers while scoring gear.
- Reuse optimizer branch state and combat calculations, and avoid copying unchanged spell filters.
- Share gear suggestions, equipment interactions and theme painting across the sidebar.
- Group alternatives by weapon and reuse the winning search branch.
- Share settings and spell-rule controls, theme styles, ownership checks and search snapshots.
- Count production Java with indentation and keep both tokenizer estimates below 170,000 in CI.
- Compact Java formatting and imports without changing calculated results or settings.
- Share per-style searches, prayer ranking and potion selection with Fights while keeping each plugin's eligibility rules.
- Give the shared setup display its own actions and sidebar helpers.
- Group related constants and shorten repeated types in the setup and sidebar code.
- Keep monster search, search explanations, God Wars trip choices and theme transfer out of the shared engine.
- Share setup costs, stats and cards with Fights while keeping best-in-slot comparison and sidebar controls here.

- Send the account snapshot to extensions from the Swing thread only, in order, so none keeps an older one, and to the hosted extension just before "hosted"; it now says whether Tradeable only applies, and is sent again when it changes (docs/mechanics.md).
- A withdrawal under another id than the hosted extension's leaves it and its account subscription in place, kept in order with a restart's new one; a snapshot still queued for a withdrawn one is dropped too.
- Ignore extension settings over 65,536 characters and owned marks for item ids of 0 or below.
- A hosted layout whose worn slots aren't keyed by slot name keeps the rest of its layout.
- A failed search without a message names the error instead of "null".
- A Grand Exchange refresh that changes only a No GE search's risk prices searches again instead of reusing cached tabs.
- An earned upgrade you could buy onto your base, left out only for a missing price, says it has no current Grand Exchange price.
- Paint monster pictures off the game's client thread, which now only reads the model, and downscale them with a box average.
- One failing picture callback no longer leaves the other rows waiting for that monster's picture.
- Remember a monster whose model never loads as having no picture instead of asking again on every paint.
- Drop waiting picture callbacks when the plugin stops, and pictures still being painted then.
- Draw pictures in the open Version list as they arrive, without waiting for the pointer.
- Match fight and raid names from the start of their words, and let a monster whose name matches more closely come first and take Enter, so blood finds Blood Moon.
- Tradeable only keeps untradeables you own. Owning an earned base lets a search buy its upgrade: an Avernic defender's hilt for your dragon defender, or the other parts for your bonecrusher. Owning a trimmed or locked dragon defender counts.

- Add a Tradeable only box under Best in slot that leaves out gear you can't buy, such as quest and minigame rewards. Gear bought through tradeable parts stays.
- Owned + budget no longer buys an Avernic defender for its hilt alone, or ornamented earned gear such as a dragon defender (t) for its kit alone. Ring of suffering (ri), the bonecrusher necklace, (bh) gear, emberlight, mutagen helms, coloured dragon hunter crossbows, Gauntlet crystal armour and raid and Bounty Hunter ornaments need owning too.

- Find Gemstone Crab, Lava beast and Entry Mode Verzik's Nylocas Matomenos even without fixed HP. Show DPS without kill estimates and use the crab's ruby bolt damage.
- Refresh Wiki monsters and status immunities, including Skeletal Horror and the new Animated Sword variants.

- Include Zorya's flow in special attack searches, with three faster shots when the opener lands.

- Remember the weapon picked under each style for a monster and restore it when available.

- Pass the targeted NPC form to open fight plans, including targets without a monster entry.

- Keep the current fight or raid plan when right-clicking Best setup on one of its targets.

- Limit inventory gear outlines to the phase shown by Fights while keeping the full bank kit.

- Let a visible fight plan follow Active encounter targets before starting a monster search.
- Group pouch runes and pre-pots below worn gear and place spare potions opposite prayer restores and food.
- Use the Going in pre-pots and packed inventory sent by Fights when available.

- Split inventory outlines into gear, special attack items and supplies, including hosted fight and raid plans.
  New profiles start with gear only. Existing profiles keep their old choice for all three without rerunning a search.
- Look up each inventory item once per draw, even with several highlight options enabled.
- Clear hosted bank gear and return to the search panel on account changes.
- Remove raid suggestions when their plugin leaves and ignore clicks on old rows.
- Keep wielded darts and blessings in their own bank cells in hosted plans.
- Share active No GE shop stock and prices with local account subscribers.
- Remove the Fights login prompt and clarify how long search prices are cached.
- Keep the themed equipment grid and pending swaps during comparisons, and cache variant names for item menus.
- Share button borders and streamline theme loading and equipment tooltips.
- Share control painting and styling, reuse result tabs and refresh trip supplies in one panel update.
- Reuse poison, venom and burn damage within a tick when attacks occur at whole-tick intervals.
- Share outfit snapshots when scoring special attacks and build damage results with their details in one step.
- Skip ownership variant checks for items already held or without variants.
- Speed up budget searches by skipping unaffordable switches and comparing slot choices before combining them.
- Reuse gear comparisons for cheaper setups and check tie bonuses before equipment availability.
- Reuse gear bounds and effect checks across search branches and skip redundant sorting.
- Reuse special attack styles and scores while comparing ammunition and off-hands.
- Speed up outfit lookups in fight and raid planning with item ID hashes.
- Copy gear directly, index monsters in one pass and share prayer and name lookups.
- Skip unused search bounds, reuse Wilderness risk calculations and simplify search defaults.
- Calculate result costs and shop currencies together without per-item arrays.
- Shorten repeated helper and slot references in the shared code.

- Search Settings by setting name, description or section. Filtering keeps change counts and unseen indicators.
- The Fights thrall menu can turn off the shared Thralls setting.
- Exclude or restore all combat spellbooks together under Excluded spellbooks.
- Fights can exclude a spellbook from Going in using the shared spellbook settings.
- Exclude entire spellbooks from gear searches in Rules.
- Empty searches show one red error. Additional warnings and blocked locks fold into Search details.
- Enable the relevant Raid scaling settings when searching a whole raid with Fights.
- Code size cuts with no visible change (about -1.3k tokens): shared helpers in the side panel, the account
  facts, owned items and setting rows, Lombok constructors for the highlight overlays, and simpler loops.
- An extension can set CoX Challenge Mode through the "set" message (`coxChallengeMode`, "true" or "false"); the
  mechanics notes also list the extension message's `icons` key.
- Fixed a stutter when a search starts, most noticeable when picking up or dropping an item re-ran it mid-fight:
  the Grand Exchange prices are read on the game's thread once every few minutes instead of for every search
  (twice with No GE). A debug log line says how long each search's snapshot held that thread.
- The monster search's matches and the Version picker's entries each show the monster's picture, drawn from the
  game's own model. An extension's search items can name a monster for theirs, and an extension can ask for a
  monster's picture (the "icon" message).
- The monster search's matches open over the panel instead of pushing what is below them down.
- Text boxes, drop-downs and number boxes have rounded corners and more room around their values; their outline
  lights under the pointer, and the caret and selection follow the theme's accent. Tick boxes are rounded, with
  the tick and a ticked box's outline in the accent.
- Extensions are part of the panel instead of a page of their own: the extension offers an entry in the Version
  picker of a searched target (first, and picked by default), its section shows in place of the result while
  that entry is picked, and it can give the bank layout the items to show meanwhile. Its settings are one more
  Assumptions card, after Trip, with no extra button. The account snapshot also names the searched target and
  is sent again when a search starts or is cleared (see docs/mechanics.md). The bank layout it gives can carry
  supplies (runes, potions, food), the status line and the Boss phase picker are hidden while its entry is
  picked, and locks, exclusions, prayer and spell rules and owned marks changed in its section are stored as
  those changed in a result are.
- An extension can add search items of its own to the monster search (`targets` in its `extension` message), found by name or
  by initials. One picked shows
  the extension's section in place of a result, and the account snapshot names it as the target.
- The account snapshot also says whether the Slayer task setting puts the searched target on task, so an
  extension needs no Slayer task setting of its own.
- Bank layout: the alternatives under the layout sit in four blocks instead of full-width rows, in the same two
  columns as the worn gear and the inventory above them: other boosts beside prayer restores, then cures and
  antifires beside other foods.
- An extension's bank layout names each inventory slot, so its switches sit where they are clicked, and what each
  slot holds; this replaces the carried and supplies lists of its layout message.
- Extensions: another plugin can show its panel in this side panel, with this panel's theme
  (applied again when it asks after a rebuild), and read the owned items a search in the current mode uses and
  the search settings, through plugin messages (see docs/mechanics.md).
- Internal: the optimizer's spec weapon list, spec loadout and attack options are package-private, so code in
  the calc package can plan specials with them. No visible change.
- Internal: the source is reorganised into layered packages (data, calc, account, live, supplies, bank, search,
  ui) with no visible change. docs/architecture.md describes them and where new code goes.
- The combat audit moved to docs/COMBAT_AUDIT.md.
- Esc closes the monster search's open matches or its no-matches hint.
- Fixed: marking an item owned while an extension's own target is shown now reaches the extension at once, and a
  change of account sends it the new account's items rather than the last one's.
- Fixed: a search whose snapshot fails on the game's thread reports "Search failed" instead of searching forever.
- Fixed: an extension's settings card is reused when it is hosted again and emptied when it is withdrawn, and a
  "set" message without a key is ignored.
- Side panel: a start card (what the plugin finds and the two ways to pick a monster) in place of the one-line hint
  while nothing is targeted, and the target shows as a card with its name, level and the Wiki link, hidden until
  something is targeted.
- Results: up to six style tabs sit in one row, and more split into even rows, in place of five and a stray one.
- Assumptions: *Expensive items allowed* is no longer cut off.
- Fixed a search that never finished ("Searching setups...") on a profile whose Kandarin hard diary state was
  never read, such as a search made before the first login.

## 1.1.6 (released 2026-12-02)

- Items and setups with the same DPS now go to the higher prayer bonus, then the higher defence, then the cheaper
  one. Fill with Defence or Prayer puts that bonus first, and against a target whose max hit is at least a quarter
  of your Hitpoints, Leave empty puts defence first. Leave empty still leaves slots empty: only worn items swap.
- Slot swaps list the best items for the slot instead of the nearest ones above and below the worn item, items with
  the same DPS included. A swap search now matches any item for the slot, whatever its combat style, and lists up
  to 10. Ties go to prayer, then defence, then price; copies tied in all of those show only the cheapest.
- Holding BiS keeps your shown item in every slot where the Best in slot item gives the same DPS, so only the
  slots that raise it change. Where your shown item doesn't tie, an item you own that does is shown instead,
  including an owned version of the Best in slot item.
- A tie is never bought with budget a special-attack weapon needs: when the dearer tied item would lower the kill
  DPS with specials, the cheaper one is kept. Owned items cost nothing, so they still win the tie.
- More code size cuts with no visible change (about -5.9k tokens, under the Plugin Hub's 200k review cap
  again): NPC id lists, phase notes, staff penalties, spell icons and charge-state groups as JSON data, each setting's
  key read from its getter, shared helpers in the optimizer, calculator and side panel, test-only code moved into
  the tests, and more wildcard imports.
- More code size cuts with no visible change (about -4.3k tokens, for room under the Plugin Hub's 200k review cap):
  encounter, restriction and Deadman item data as JSON, the nav icon and wood grain as images, single-use helpers
  written in place in the optimizer and calculator, and shared helpers in the side panel and theme painters.

## 1.1.5 (released 2026-12-02)

- Code size cuts with no visible change (about -3.3k tokens, back under the Plugin Hub's 200k review cap): shared
  Swing and painting helpers, unreachable Wiki-ribbon paint code removed, the Rules and Assumptions card words in
  JSON, test-only code moved into the tests, more Lombok, and shorter type names (`TripSupplies` to `Supplies`,
  `DpsCalculator` to `Calc`, `BestGearSetupBankView` to `BankView` and others).
- Right-click the trip's anti-venom+ or superantipoison icon to exclude it; the trip then brings the next cure
  (anti-venom, antidote++, anti-venom+), or none once all are excluded.
- Getting started tour: the bank button's flash shows on every bank tab; RuneLite's item overlay left the
  drawing clipped to the item area when the tab's last item was cut off at its edge (the main tab, tabs 5 and 8).
- The Best in slot hold button is a small themed **BiS** button beside the helmet in the equipment grid, its hover
  saying *Hold to see Best in slot* (*Showing Best in slot* while held), instead of a full-width row under the style
  tabs; the "Best in slot: x DPS" line above the grid is gone, since the stats below show it.
- Trouver-locked items such as the Infernal cape (l) need owning again: RuneLite prices them as a trouver parchment,
  so Owned + budget bought an earned cape for the parchment's price.
- Slot swaps get a **Search items...** field: it lists the best items whose names match, among those that suit
  the tab's combat style (nothing negative for its attack, and a bonus for it unless the item has none for any).
- Bank gear layout: a cell for an item the bank doesn't hold shows it faded and outlined, with a hover saying it
  isn't in your bank, instead of a blank space. A God Wars god no usable item covers says so in the trip lines.
- Assumptions shows every option: those this target or the options above them leave unused are dimmed with a
  hover saying why, instead of hidden (Raid scaling stays in view outside raids too). Dimmed options don't count as
  changed.
- Wilderness searches show **Risk: x lost on death** under the cost: value plus repair fee of the setup and its
  spec items, at Grand Exchange prices, but for the *Expensive items allowed* most valuable.
- Max total risk and the expensive-item limit value items at the Grand Exchange with No GE on too, so items bought for
  Tokkul or points no longer count as worth nothing on death.
- Slot swaps: ranked and labelled by DPS whatever the search aims for (a Max hit search listed higher-max-hit items as
  better with a DPS loss); a swap the budget can't cover keeps the found setup's special attack; "Swaps unavailable"
  instead of "Working out swaps..." forever when they fail; they no longer wait for the whole Best in slot comparison,
  and are skipped once a newer search starts. Kills per trip, Food fill and theme changes keep a What-if and open swaps.
- Hold to see Best in slot can't stick when the release is missed (focus lost while held): a tab click or a supplies
  refresh ends it, and the next hold still returns to the shown setup.
- God Wars: one carried item of two gods (a staff of light at Zilyana) covers both instead of being planned twice.
- No GE: Field Guide is asked for shop access once the plugin is listening, so its answer can't be missed at startup;
  a search uses the shop stock it was priced with throughout.
- Themes: Export says so when another program has the clipboard; the editors' Back buttons keep their font and result
  warnings follow a theme change; the ribbon's capitals ignore the system locale; importing JSON whose only theme key
  is a "_comment" is refused instead of resetting Custom.
- Best in slot comparison cache: a new budget no longer redoes it (Best in slot never reads the budget, so its tab
  key leaves it out, in Best in slot mode too), and with No GE on it is priced at the Grand Exchange instead of with
  the shop prices, so it shares one cache with No GE off and matches its "GE Best in slot" hover text.
- **Hold to see Best in slot** under the style tabs, once the comparison is in: while held, the result shows that
  style's Best in slot setup (its grid, stats and costs, labelled with its DPS); releasing it goes back to the setup
  shown before, a what-if included. The bank layout and highlights keep the found setup.
- Archive Guardian prayer advice from the Fractured Archive strategy page, replacing the generated "Melee only" rows:
  flying, Protect from Missiles against its ranged rocks at the tank (which also hit players on the tank's side and
  the opposite side), then Protect from Magic against the enraged hyper beam, split between players in its line;
  grounded, Protect from Melee against its lashing vines (up to 20, about 11 through the prayer).
- Prayer advice for the rest of the Fractured Archive (Dreadnoth, Moia, Xarth, the Dagon'hai
  and Ocellus had none; the Smorks had a generated fallback): the Smorks, Missiles or Magic after seeing which is
  coming; Dreadnoth, Melee for his slam with a flick to Missiles for the ranged attack he sends out on landing; Moia,
  Missiles with a flick to Magic after a ranged hit when she throws one, her undead binders melee within 2 tiles; Xarth, Magic
  in the pillar phase (burning), then Missiles for the tank and Melee in melee distance; the Dagon'hai, Magic, with
  Missiles in reaction to the elder's ranged rock throw;
  Ocellus, Magic or Missiles to match blue or orange in phase 1, none in phase 2, Melee in phase 3 and any of the
  three, reacting to each attack, in its final phase.
- Search details keep only this search's own details (its target, inputs and limits). Gone: the owned-items count,
  the pre-fight preparation and Ava's device rule explanations (the Dude, Where's My Stuff? connection line went with the count), and "attacks that can't reach are excluded", "ranked
  by total DPS" and "eating and movement downtime are not simulated" from the distance, AoE and fire protection notes.
- Slot swaps: click a slot in a result's equipment grid to see the nearest better and worse items it could hold
  (unowned and over-budget ones too, ranked by the setup's DPS with each swapped in), with their DPS change. Click
  one to try it on: the result recalculates with that item for this target only, marked **What-if** with an Undo back to
  the setup found; a new search clears it. Ownership, rules and settings are untouched.
- Searches in any other gear source (or Best in slot with No GE) then run a plain Best in slot search in the
  background, and each style tab shows its percentage of that style's Best in slot DPS in the corner when under 100
  (the hover text says it; with No GE on it is the Grand Exchange Best in slot). It never delays the results, stops
  when a newer search starts, and is cached without ownership, so gear changes don't redo it. The tab cache holds
  128 style tabs (was 64) to fit both.
- God Wars Dungeon: a trip to a general, its bodyguards or Nex wears or carries the god items the boss's Wiki
  strategy page says to bring (Bandos and Zamorak for Graardor, Saradomin and Zamorak for Zilyana, Armadyl and
  Zamorak for Kree'arra, Zamorak for K'ril, a Zaros item for Nex and her chamber's followers). A setup already wearing one, or carrying one for its special, is covered; otherwise the trip
  carries the cheapest one you own (or can buy or wear in that search) with the supplies, shown in the bank layout
  and highlights, and a note names any god no usable item covers. **God Wars god items** in Fight conditions turns it
  off. The table is `gwd-protection.json`.
- Add **Max total risk (GP)** beside the Wilderness expensive-item rows: the most a Wilderness setup and its spec
  items may lose on death, counting value plus repair fee of every item but the *Expensive items allowed* most
  valuable (the items you keep on death). 0, the default, is off. The search trades strong items for cheaper ones
  to fit it, and the result notes show the cap. *Expensive items allowed* now says it means items kept on death.
- Owned items include the looting bag and the POH costume room (armour case, magic wardrobe, cape rack, toy box,
  treasure chests and fancy dress box) without Dude, Where's My Stuff?: each is remembered per profile once you've
  checked the bag or opened the room's storage, and updates as items go in or out. DWMS's copies of them are
  skipped once seen, so nothing counts twice; Search details counts them as other storage locations. The Extra
  owned items hint and tour step no longer point at the costume room.
- Getting started tour: while **Dude, Where's My Stuff?** isn't on, a step after *Open your bank* recommends it,
  with a button to its Plugin Hub page, so gear in other storage counts; while **Field Guide** isn't on, a step
  before the last points to it in the Plugin Hub for **No GE** and item lookups. Steps can now be passed over while
  a named plugin is on.
- Getting started tour: the first step offers **Skip tour**, the close button is a clearer ×, and Esc ends the tour
  while the sidebar has the keyboard.
- Getting started tour: now an overlay instead of a card at the top. It dims the panel around the control each step
  is about, flashes it, and points a callout at it that follows it as you scroll. Next opens the view and section a
  step is in, steps for controls this monster doesn't have are passed over, and every step is a line or two.
- Field Guide: right-click a result item to look it up in Field Guide (shown while that plugin is on); Field Guide
  can open the best setup for a monster.
- Add **No GE (shop items only)** under the gear source, shown while the Field Guide plugin is on. Field Guide says
  what shops sell your account: only shops and items whose quest, skill and diary requirements you meet, at the
  cheapest price you qualify for (Barrows gloves 104,000 with the Lumbridge & Draynor elite diary, else 130,000).
  Owned + budget then buys only those items at that price (items sold only for Tokkul, tickets or points cost no
  coins and say what they cost), and Best in slot picks from them only. Owned gear works as before.
- **Use my GP** beside the budget sets it to your coins and platinum tokens (bank, inventory and other tracked
  storage; bank coins count once you've opened the bank).
- The changelog gets an Unreleased section for branches, and each version says whether it is in progress or
  released. CONTRIBUTING.md explains where new lines go and how a release is marked.
- Add a **Theme** setting (Display & interaction), switched at once:
  - **Classic**, the current look and the default.
  - **Forged**: a gold main button that light sweeps across, grained stone buttons and chamfered warm-stone
    cards and boxes.
  - **Edge**: flat buttons with an orange edge like the open cards.
  - **Runite** (blue forged metal and slate), **Ancient** (Zarosian purple) and **Dragon** (dragon-red buttons with
    red-edged cards).
  - **Midnight**: high contrast, near-black buttons and cards with light outlines.
  - **Crystal**: faceted cyan crystal buttons that a glint runs across on hover.
  - **Woodcut**: oak plank buttons with grain and brass studs, and plank cards.
  - **Inferno**: obsidian buttons with molten cracks that glow and shed embers on hover; the main button is lava
    that flows while hovered.
  - **Arcane**: starfield buttons whose outline pulses on hover while a spark orbits the rim.
  - **Saradomin**, **Zamorak**, **Guthix**, **Armadyl** and **Bandos** in their gods' colours; **Barrows** (still
    grey crypt stone); **Retro** (the 2004 interface: brown stone, yellow text, square and still); **Desert**
    (sandstone); **Void** (Pest Control purple with a green spark); **Frost** (ice crystal); **Venom** (toxic green
    lava); **Gilded** (gold on gold).
  - **Custom**: your own. **Custom theme** in Settings starts it from any theme and sets its painters, card frame,
    corner cut, animation and textures, and every colour: panel, text and inputs, cards, buttons and result
    boxes, plus fonts and the smaller parts (text buttons, list rows, the Bosses badge, scrollbars, the progress
    bar, boss names and warnings), previewed as you pick. **Surprise me** makes a random one from a recoloured
    built-in theme. Export and Import share it as text through the clipboard. The editor previews the main
    button, Wiki banner and result boxes that Settings hides, folds its colours into groups you open,
    **Change every use of a colour** recolours every part that shares the one you pick, **Undo** steps back
    through the session's changes, and text under 3:1 contrast with its fill is flagged. Until Custom is first
    saved the editor shows the panel's theme, which the first change starts from. Imports need at least one
    theme key. Saving or undoing re-themes the panel once, and the bank overlay reads colours safely meanwhile.
  - Themes colour the whole panel, its text and inputs, not just the buttons; Midnight has square corners and no
    textures.
- The **Wiki** button is a banner like the game's own Wiki button, in every theme.
- **Active encounter** (Assumptions → Fight conditions, off by default) follows the NPC you're in combat with: your
  own hits on it, or it attacking you back while you target it, select it in the sidebar and search its setup. A
  form listed as its own monster (the Kalphite Queen's airborne form) is searched again; the next NPC of the same
  type keeps the results shown unless the live raid's level, party or path level has changed.
- Getting started guide: a fresh install walks you through the panel step by step in a card above it: your bank, a
  monster and its version, gear source, the result and its attack style tabs, Settings' attack styles and search
  options, each Assumptions section, each kind of rule, the bank gear layout, highlights and Search again. Each step
  highlights its control, including inside Settings, Assumptions and Rules and the bank's gear layout button, and
  moves on by itself when you do it (pick a monster, open a view, go back, open the gear layout); Close ends it and
  the **?** by the title opens it again. Players updating from an earlier version don't get it automatically.
- *Find best setup* is now **Search again**: picking a monster or changing a setting already searches, so the button
  is for catching up with new gear, levels and prices.
- **Assumptions**, **Rules** and **Settings** show a dot in the theme's accent while they hold changes you haven't
  looked at yet. Each card with changes shows its own dot, which clears once you open that card in its editor; the
  button's dot clears once every such card is seen. They stay cleared after a restart, are kept per RuneLite
  profile, and come back only when a card's changes differ from what it showed you last, e.g. a setting changed on
  RuneLite's config page or one rule swapped for another. The hover says how many options are changed from their
  defaults. Every card in those editors counts its changed options in its heading, like the rule cards (Pre-fight
  preparation now also counts the tome and *Use active defence* turned off). Options hidden for the target, or
  forced on by it, don't count. Rules now counts all its rules (prayers, spells and owned items too), not only locks
  and exclusions, and no longer adds the count to its label. Highlight and menu settings changed on RuneLite's
  config page now show in the panel too.
- **Button labels** in the Custom theme editor rename the panel's buttons (Search again, Clear search, Assumptions,
  Rules, Settings, Back to results, Wiki, Use my GP), each as long as its spot has room for (8 to 20 characters); an
  empty field puts back the usual words. The labels are saved, exported and imported with Custom, kept by Start
  from and Surprise me, and the Getting started guide names the buttons by them. Export now escapes quotes in theme
  values.
- Archive Guardian attacks for the "Target's attacks" defence fill: flying, its ranged rocks at the tank (up to
  50+, its main attack, weighted double), the melee slam when someone steps under it and the enraged magic hyper beam
  (99+), where the Wiki infobox gave only crush; grounded, its landing slam (up to 30 beside it). Its prayer notes
  mention both slams.

## 1.1.4 (released 2026-11-25)

- Add **Kills per trip** (Assumptions → Trip, default 1). Each setup shows its prayer points per kill, the trip's
  combat time and the boost and restore bottles it needs (super restores when owned, or Sanfew serums, otherwise
  prayer potions). Wave and challenge fights (Fight Caves, Inferno, Fortis Colosseum, TzHaar-Ket-Rak, the
  Gauntlet) count one kill per trip.
- Fill the trip's free slots with your best owned food (sharks if none), with owned Saradomin brews and, against
  hard hitters, karambwans. No food against a target that can't hurt you, and three emergency food when your
  overhead, fire protection or distance blocks its every attack. Turn it off with **Fill inventory with food**.
- Trips bring a superantipoison or anti-venom+ against monsters that poison or envenom you (not with a serpentine
  helm), and the antifire a dragon's fire protection relies on (not for wyverns).
- The bank layout shows the inventory as you'd pack it, in a 4x7 grid beside the equipment: spec switch, rune
  pouch, boosts, restores, then food, with other owned foods on a row below. Repeated items use the bank's
  spare slots and withdraw from the real stack.
- The bank layout opens again with the bank when it was showing as the bank closed.
- Bank highlights stay off over the bank layout, which only shows the setup's items. A two-handed spec weapon no
  longer keeps an inventory slot free for the worn shield, so food fills it and the layout has no gap.
- The trip's superantipoison or anti-venom+ is no longer dropped for targets with a boss phase, raid scaling or a
  special attack's drain, such as Yama and Vorkath. The cure also shows beside the boosts and antifire,
  and extended anti-venom+ counts as either cure.
- A (super) combat potion is preferred to the (super) attack and strength potions it matches when allowed: one
  bottle and one inventory slot instead of two.
- Each setup shows the target's overhead protection prayer (one prayer, a switch, or none needed) as an icon
  beside its boosts and in its statistics, with static advice from the Wiki's strategy pages and the monster's
  attack styles.
- Gear searches are exact: each weapon gets the best combination of your allowed gear. Across 1,872 test
  searches 280 found a better setup and none a worse one, in under half the time. **Search depth** is gone.
- Searching again with unchanged gear and settings returns at once, and turning styles on or off reuses the
  styles already searched.
- Setups tied on score wear the cheapest gear, and a slot whose item changes nothing is left empty instead of
  worn or bought (**Fill empty slots** still fills it).
- Add **Excluded prayers** to Rules: click any prayer in the prayer book to exclude it. An excluded offensive
  prayer is never assumed, and an excluded protection prayer leaves the overhead advice and its prayer drain.
- Right-click a result's prayer, spell, potion, antifire or Mark of Darkness icon to exclude it (excluded
  potions are listed with the excluded items), or its thrall icon to turn thralls off.
- Remove the **Ancient Magicks**, **Arceuus spellbook**, **Offensive prayers**, **Include raid potions**, potion
  per style, **Mark of Darkness**, **Antifire potion** and **Protect from Magic** settings: exclude the spell,
  prayer or potion instead. The strongest antifire you own (or can buy) is assumed and shown with the boosts.
  Anything these settings turned off is assumed again until excluded.
- Zeal is assumed once unlocked, and each broken Fractured Archive elemental fragment adds 2 to its element's
  spells.
- Show the thrall that can damage the target (ghostly, then skeletal, then zombified), or none.
- A special attack weapon, and an off-hand or ammunition held only for it, counts in the Wilderness
  expensive-item limit.
- The atlatl only gets the Strength boost, and damage over time never credits a faster setup with a slower kill.
- The Fractured Archive: bosses and Moia's undead binders scale with **Raid party size** (solos and duos have the
  listed hitpoints, as since the 18 November update), defence drains stop at 60% on the Archive Guardian, Bork,
  Ezekiel, Moia, Xarth and Ocellus (21 October hotfix), and the NPCs are refreshed after the 11 November update,
  adding Ezekiel's animated swords and the inert guardians.
- Refresh the other Wiki monster data with poison and venom, adding the Leech and Snelmlover500.
- Karil's crossbow is heavy ranged like every other crossbow, and only magic and standard ranged hits on Yama's
  void flares are guaranteed maximum.
- The sidebar's **Fight** and **Gear** buttons are now **Assumptions** and **Rules**. Every card in them opens
  and collapses on its own, with **Expand all** and **Collapse all**. The picked
  style tab stays selected when results recalculate.
- A new **Trip** card in Assumptions holds **Kills per trip**, **Spec energy** (moved from Search options) and
  **Fill inventory with food** (moved from Display & interaction); neither is on RuneLite's settings page
  any more. **Prevent manual casting** moves to Attack styles, replacing the Spellbooks section, and each
  section's description matches its items. Fight conditions and Trip open expanded, and *Back to results* is a
  full-width button.
- Remove **Require fire protection** and the Dragonfire section: protection is always required against dragons
  and wyverns when an allowed shield, antifire or Protect from Magic can give it. Without a usable antifire, a
  fire shield such as the anti-dragon shield is still required, since it cuts dragonfire to 5. Exclude them all
  to go without, and a warning says the breath isn't blocked. Anyone who had the setting off gets protection
  required again.
- Tidy the result panel (style box under the gear, a "<Style> setups" list, two-decimal DPS, whole-second TTK
  from 10 seconds, the statistics collapsed to their DPS line until clicked, the spec weapon shown even when it is
  the one worn, and a colour edge per box), keep hover text under 10 words (but the overhead's advice), and make
  the *Open in RuneLite settings* link look like one.
- Right-click the special attack weapon, off-hand or ammo in a result to exclude it or mark it owned.

## 1.1.3 (released 2026-11-10)

- A slot locked to an item you don't own is now worn in *Owned items only* and *Inventory + equipped only*
  searches instead of being left empty (or, for a weapon, finding no setup at all). The rest of the setup still
  uses only what you own, and the locked item still costs its price, so the result shows what buying it would
  cost. *Owned + budget* is unchanged: a lock you don't own must still fit the budget.
- **Require Ava's / quiver** (Settings, Equipment; was *Require Ava's / quiver for atlatl*) now covers every ranged
  attack whose ammunition an Ava's device recovers: arrows, bolts, javelins, atlatl darts, blowpipe darts and
  thrown darts, knives and thrownaxes. Chinchompas, bolt racks, salamanders, crystal bows and other weapons
  without ammunition are unaffected, and so are special-attack switches. It applies only when the search could
  wear one of those capes, so an account without one, or a cape locked to something else, keeps its ranged
  setups. It is now on for new installs;
  existing installs keep their saved choice. Dizana's max cape counts as a recovery cape.
- With [Dude, Where's My Stuff?](https://runelite.net/plugin-hub/show/dude-wheres-my-stuff) enabled, gear it has
  recorded in STASH units, POH storage (costume room, armour case, cape rack, toy box, treasure chests), active
  deathbanks and death piles, group storage, bags and sailing storage counts as owned. Hovering an item in a
  result shows where it is. Without that plugin nothing changes.
- A deposit, withdrawal or equip whose two container updates arrive on different game ticks no longer searches
  again. Ownership is now published once it has held for two ticks, so gaining or losing gear updates the
  results one tick later than before.
- When two items are equal in everything the search scores, a kitted or upgraded version is now chosen over the
  base item, so a ranged setup shows the Masori assembler rather than Ava's assembler. An item you hold still wins
  over one you don't.
- Magic setups can cast a spell by hand with any weapon, including one that can't autocast it. A weapon locked to
  a bow or melee weapon, an allowed spell no staff of yours autocasts, or an account with no Magic weapon now
  still gets a Magic setup, shown as *Manual cast*. Spells that need their own staff (Iban Blast, Magic Dart and
  the god spells) are still only cast with it, with a warning when they are the only allowed spells and no
  such staff is available. The plain Saradomin, Guthix and Zamorak staves cast their god spell by hand, since
  they can't autocast it, and the harmonised nightmare staff's faster casts apply to autocasting only. Turn on **Prevent manual casting** (Settings, Spellbooks) to keep to autocast only.
- Removed the "no Magic setup is left" spell warning, which blamed spell rules when something else emptied the
  Magic tab. A spell warning now shows only when no allowed spell can be cast at all.
- Magic and Ranged searches are faster. A spell is no longer scored when a stronger tier of the same element or
  ancient school can be cast (Fire Wave beside Fire Surge, Ice Blitz beside Ice Barrage), unless chaos gauntlets, the
  twinflame staff or grouped targets could make the weaker one win. With **Require Ava's / quiver** on, a search
  starts only from the recovery capes no other one beats. Results are unchanged.
- Searches are faster at every depth, most of all at *Best*. Gear with a named effect (Dharok's, void,
  obsidian, a slayer helmet off task) is only tried with weapons and targets its effect can apply to, unless its
  bonuses alone earn it a place. Results are unchanged.
- Owned items are only added up again on a game tick after something moved.

## 1.1.2 (released 2026-11-07)

- Keep Gear's searches open after adding a rule, so one search can add several items or spells. Suggestions drop
  what you just added, a lock suggestion says when it replaces the slot's current lock, and Escape clears a search.
- Bank placeholders no longer count as owned items, so *Owned items only* searches don't suggest gear you've
  only kept a placeholder for. Open your bank once to refresh a bank remembered by an earlier version.
- Keep the previous results in the sidebar, and the gear layout open in the bank, while a new search runs. The
  new best setup replaces both when the search finishes, so the bank layout no longer needs selecting again.
- Depositing gear into the bank, or withdrawing it, no longer searches again: the item is still owned, it has
  only moved. Losing or gaining gear still updates the results, on the next game tick.
- Zorya's tome's max hit now scales with Magic level, as the Wiki now gives it: floor(Magic / 3) - 9, so 24 at
  99 Magic instead of a flat 18.
- Refresh The Fractured Archive's NPCs from the Wiki, which corrected many of them after release: the grounded
  Archive Guardian has 1,100 Hitpoints, Moia 1,900 and Xarth's corpses 62; Ezekiel has 200 Defence and Bork 10
  crush defence; the undead binders and void augmenters have their full defences and elemental weaknesses; and
  the Dagon'hai and the Smorks count as bosses. Ocellus's second phase is added now that the Wiki has its stats.
- Refresh the other Wiki monster data. The quest's Strange Creature keeps its own name now that the Wiki lists it
  on the Phantom Muspah page, so "phantom muspah" still finds the boss. Some variants take the names of the
  Wiki's new version tabs: Brutus is now *quest*, *charging* and *post-quest*, and the Slayer-only Nechryael and
  Waterfiend are *slayer tower basement* and *slayer task area*.

## 1.1.1 (released 2026-10-30)

- Add The Fractured Archive's NPCs from the Wiki: the Archive Guardian (flying and grounded), Ezekiel, Bork and
  the Smorks, Moia, Dreadnoth the Jellied and his jellies, Xarth and his corpses, the Dagon'hai Elder and Monks,
  the undead binders, and Ocellus's first and third phases with his void rifts, augmenters and siphons, with
  their poison, venom and freeze resistances. Ocellus's second phase is left out until the Wiki has its stats, as
  is any monster page without them.
- Refresh the other Wiki monster data (Blink's forms are now named *combo eating* and *special attacks*).
- Add the raid's equipment from the Wiki and the game cache: the Ascension crossbows with their bolts (plain,
  diamond and onyx, enchanted or not), the Obligator, Zorya's tome and the Rondache. Zorya's tome is a 3-tick
  powered staff with its base max hit of 18. The Obligator's Thrust (accurate or aggressive, 5 ticks) keeps the
  best of two damage rolls, three if crush is the target's second-weakest melee defence and four if its weakest,
  and deals 20% more to a 2x2 target and 40% more to 3x3 or larger; its Smash is a plain 3-tick crush attack.
  Thrust's hits on several small targets in a line and the Rondache's flat armour aren't modelled.
- Add Allowed and Excluded spell cards to Gear, with spell icons. They restrict autocast choices while leaving
  powered staves and salamanders available, show spells by unlock level, and explain when no permitted spell can
  be cast.
- Show expected attack and support runes per kill below estimated kills per hour. Counts include rune saving,
  staff and tome supply, special attack time, and the correct rune costs for each thrall tier. Powered staff
  charges, tome pages and the Master Combat Achievements thrall duration bonus are not counted.
- The bank layout shows your rune pouch or divine rune pouch beside the spell runes, and a rune's bank
  placeholder now keeps its cell ahead of combination runes, since runes in a pouch aren't visible to the bank.
- Searching a monster now picks its normal version instead of a Leagues (echo), Deadman, Nightmare Zone or PvP
  Arena one, so "black dragon" uses the level 227 dragon and its water weakness.

## 1.1.0 (released 2026-10-10)

- New *Inventory + equipped only* mode: searches use only what you carry and wear, ignoring the bank.
- New **Gear** panel lists your locks, excluded items and extra owned items, with a search to add more and
  separate buttons to clear locks and exclusions.
- New in-panel **Settings** view with the same options as the RuneLite configuration page.
- With *Use active defence* (on by default), defence reductions from specials that land on your target,
  yours and your party's, replace the pre-fight preparation values. Own specs are tracked without the
  Special Attack Counter plugin.
- Searches are about 40% faster, with the same results.
- Cosmetic copies with identical stats (recolours, ornament kits) are searched once. Tooltips list the
  alternatives and the bank layout accepts any of them. The blazing blowpipe and Dinh's blazing bulwark now
  count as their base items.
- Cosmetic copies use their original's ammo and spell compatibility.
- Results header shows raid party scaling and the target's Defence before and after drains.
- OSRS Wiki snapshots refreshed (retrieved 10 October 2026 UTC).

## 1.0.0 (released 2026-10-09)

First Plugin Hub submission.

- Finds the best melee, ranged and magic setup for any monster or boss, from the side panel or by
  right-clicking an NPC, in *Owned items only*, *Owned + budget* or *Best in slot* mode.
- Reads owned items from your bank, inventory and equipment and remembers them per account. You can also
  mark items as owned by hand, lock slots and exclude items.
- DPS calculator based on the OSRS Wiki formulas, covering encounter rules, raid scaling, boss phases,
  special attacks, AoE, damage over time and effects that change with HP over the fight. See
  [COMBAT_AUDIT.md](docs/COMBAT_AUDIT.md).
- Mandatory slayer protection (facemasks, earmuffs, nose pegs, mirror shields, Karuulm boots and others)
  and dragonfire protection are enforced as gear requirements.
- Ships with OSRS Wiki snapshots (retrieved 1 October 2026 UTC), so the plugin makes no network requests.
