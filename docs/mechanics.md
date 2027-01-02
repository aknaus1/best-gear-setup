# How Best Gear Setup works

This page covers what the plugin assumes and what it enforces. For installation and a quick tour, see the
[README](../README.md). For the calculation audit, sources and known gaps, see [COMBAT_AUDIT.md](COMBAT_AUDIT.md).

## Skilling and encounter-specific results

Both versions of [Zalcano](https://oldschool.runescape.wiki/w/Zalcano) show one plan. Access assumes
Song of the Elves. Mine the glowing formations, refine the tephra at the furnace and imbue it at
the altar. Throw it from a blue sigil to break the armour. Use the pickaxe on the weakened boss.

- The tephra estimate uses 5 + (Smithing + Runecraft) / 14. The fractional part represents a
  chance to gain one more point. Blue sigils increase the maximum by 50%. These two skills
  come from the logged-in account. The pickaxe estimate uses base Mining, saved when available
  or 99 for a new offline profile. The base hit rises from 30 to 31, 32 and 33 at 75, 85 and
  95 Mining. Dragon-tier tools add one and the charged [crystal pickaxe](https://oldschool.runescape.wiki/w/Crystal_pickaxe)
  adds two. Neither number predicts kills per hour.
- Gear source and exclusions apply. Only a pickaxe is priced against the gear budget.
  At equal mining speed an owned tool takes priority. Low Attack puts the tool in the pack.
  Unrestricted Best in slot can suggest earned gear. Items to acquire are marked "(get)".
  Varrock armour and charged celestial jewellery can yield extra tephra. Other slots favour
  Graceful for run energy with Prospector pieces as an XP alternative.
- The [strategy guide](https://oldschool.runescape.wiki/w/Zalcano/Strategies) informs the kit.
  A suggested starting inventory of one stamina potion and four food leaves at least 22 free
  spaces. Turning off Fill inventory with food omits the food. Adjust supplies for your team.
  Combat locks, prayers, styles, boosts and kills per trip do not enter this plan.

Other [mechanic-only targets and inactive forms](boss-audit.md) show instructions for the selected
version. Selecting a fightable version restores the ordinary search. If the NPC you are already
fighting changes to a guide-only form, Active encounter keeps your current setup. An explicit
lookup still opens the guide. Mining and processing tephra leave the Zalcano plan in place.

## Items, ownership and prices

- **Owned items**: the plugin remembers your bank (once you've opened it), inventory, worn equipment, looting
  bag (once you've checked or opened it) and POH costume room (once you've opened any of its storage: one
  opening shows the whole room), per account. Anything you own costs nothing in a setup. Bank placeholders
  don't count as owned. The looting bag is only updated when the game shows its contents, so items added to a
  closed bag count once you next check it.
- **Other storage**: with [Dude, Where's My Stuff?](https://runelite.net/plugin-hub/show/dude-wheres-my-stuff)
  (DWMS) enabled, the gear it has recorded counts as owned too: STASH units, the POH spice rack, active
  deathbanks and death piles, group storage, bags and sailing storage, and the costume room and looting bag
  until you've opened them yourself. DWMS's own copies of the bank, inventory and equipment are skipped, since
  those are read directly, as are its copies of the costume room and looting bag once the plugin has seen
  them, log storage, pets, mounted POH displays, coin counters and minigame points. Visit a storage once so
  DWMS has its contents; these are DWMS's records, so a storage's retrieval rules or a deathbank's fee still
  apply. Hovering an item in a result lists where it is ("Bank", "POH: Costume room", "STASH: ...").
  The plugin asks DWMS through its [plugin-message interface](https://github.com/Thource/dude-wheres-my-stuff/blob/2f636ab8f75400219b6e35dd0412b42f510e528a/src/main/java/dev/thource/runelite/dudewheresmystuff/DudeWheresMyStuffPlugin.java)
  (version 1), with no dependency on that plugin: after a container read here changes (storing or retrieving
  an item moves it through the inventory) and otherwise about every 30 seconds. Each reply replaces
  the whole set, so emptied storage drops out; no reply clears it. Logging out clears it (another account may
  log in), a world hop keeps it. *Inventory + equipped only* ignores other storage.
- **Extensions**: another plugin can add to this side panel, through plugin messages (version 1; only JDK
  types cross; one extension at a time). `bestgearsetup`/`extension`
  `{version, id, title, component, settings, targets, icons}` hosts the component in the results view and puts the settings
  in the Assumptions editor as one more card titled `title`; there is no page or button for it. Both replace
  any already hosted (whose plugin is sent `<id>`/`unhosted` `{version}`). It answers `<id>`/`hosted`
  `{version, bankSections}` (`bankSections` true: the bank has rows of its own for `preparation`, below) on the Swing thread just before hosting and theming them, so the extension can rebuild for its
  new place first; the same message without a component (it still needs `title`) removes both and ends that
  plugin's `account` subscription. The id is whatever the posting plugin gives: this is a cooperative protocol
  between plugins in the same client, not a security boundary, and any plugin may host itself in place of another. `targets` (optional, a list of names) are the extension's own search items: the monster
  search lists the ones that match what is typed (in the name, or its words' initials) above the monsters, and one picked takes the place of a
  searched monster, with the component in place of a result, no search run, `<id>`/`selected` sent as for
  an entry and its name as the snapshot's `target`, until a monster is searched or the search is cleared.
  `icons` (optional, a map from a target's name to a bundled monster's name) gives a target's row that
  monster's picture; other entries are ignored. They go when the extension does. For a searched monster the component shows only through an entry in the
  Version picker:
  `bestgearsetup`/`offer` `{version, id, entry}` from the hosted extension puts `entry` (a label, e.g.
  *Full fight*) first in the picker of the searched target, picked, and without an entry takes it out.
  While the entry is picked the component stands in place of the result (which is still searched, and
  returns when a single version is picked), and the extension is told with `<id>`/`selected`
  `{version, selected}` each time it is picked or left. The entry lasts until another monster is searched
  or the search is cleared, and a repeated offer leaves the user's pick alone, so the extension offers it
  for each target it has something to show for.
  When **Active encounter** follows a new target, or the player right-clicks **Best setup** on an NPC (with
  Active encounter on or off), the visible extension receives `<id>`/`encounter`
  `{version, monsters, npcId, handled}` on the Swing thread. The list starts with the matched monster's catalog
  name and includes other names sharing its NPC id; it is empty for a target without a catalog entry.
  `npcId` is the targeted NPC's id, which tells forms apart even when their names coincide. To keep the plan,
  the extension must set the `handled` AtomicBoolean to true before returning. Otherwise the normal search
  rules apply.
  `bestgearsetup`/`layout` `{version, id, worn, wornSlots, inventory, specItems, preparation, phaseGear}`
  gives the bank what the picked entry needs, in place of the result's setup: `worn` (a list of equipment
  item ids) fills the equipment cells and `inventory` the inventory, all highlighted like a selected setup; it
  is ignored while the entry isn't picked, and the result's own setup returns to the bank when it is left.
  When present, `wornSlots` maps equipment slot names such as `WEAPON` to item ids and takes precedence over
  `worn`. Older senders can omit it. The bank treats a dart in a flat worn list as a weapon.
  `inventory` is a list by inventory slot, up to 28 (later cells, and cells of any other group, are ignored by
  the layout and the outlines alike), each an empty list for a free slot or a list of integers:
  what the slot holds (0 gear, 1 a spell item, 2 a boost, 3 a prayer restore, 4 a cure or antifire, 5 food),
  then its item ids, its own first and after it the ones that may stand in. The extension decides which slot
  each item takes; an item carried more than once is listed in each of its slots. A piece of gear brings its
  own variants, and what a slot holds decides the block its alternatives join under the layout.
  The optional `specItems` (item ids) names carried gear used only for special attacks; it still sits in its
  gear cells in `inventory`. The optional `preparation` is a list of cells like `inventory`'s, shown in rows
  below the worn gear: group 1 for up to three pouch runes, 2 for pre-pots drunk before going in. The optional
  `phaseGear` (item ids) is the outfit of the page shown: only that gear gets ordinary gear outlines in the inventory, an empty
  list gives none of those, and without the field the whole layout is outlined. In a raid the displayed outfit
  can include gear outside the bank plan. It takes priority over special-attack and supply roles for that page.
  The bank always shows the full planned kit.
  While the entry is picked the
  status line and the Boss phase picker are hidden, as the section covers them. So a result shown in the
  section can change the same rules a result here does, the hosted extension may post
  `bestgearsetup`/`set` `{version, id, key, value}` (`key` one of `locks`, `excluded`, `excludedPrayers`,
  `blockedSpells`, `forcedSpells`, `excludedSpellbooks`, or `coxChallengeMode` and `thrall` with a string value of
  `"true"` or `"false"`). Each is stored as this
  plugin's own setting, as its editors store it, so the panel follows and the target is searched again.
  The extension can also send `bestgearsetup`/`owned`
  `{version, id, item, owned}` (a mark as owned, or with `owned` false taking it back; ignored unless `owned`
  is a Boolean) and `bestgearsetup`/`chooseLock`
  `{version, id, slot}` (opens the lock search of that slot).
  The theme reaches only the components there when it is applied, so after a rebuild the hosted extension
  posts `bestgearsetup`/`restyle` `{version, id}` and its section and card are themed again (from any other
  id it does nothing). Starting posts `bestgearsetup`/`ready`, so a running extension offers its components
  again; stopping removes them and posts `<id>`/`unhosted` `{version}`.
  At most 32 ids stay subscribed besides the hosted extension, which can always subscribe; one past that
  still gets the single answer to its request.
  `bestgearsetup`/`account` `{version, reply}` answers `<reply>`/`account` with what a search in the current
  mode reads: `owned` (item id to quantity, `Long.MAX_VALUE` for items marked owned by hand; the inventory and
  worn equipment alone in *Inventory + equipped only*, else every storage *Owned items only* counts), `mode`,
  `budget` (GP), `locks`, `excluded` item ids and `target` (the searched monster's name with its version, as
  in the monster list, or the extension's own search item that was picked; empty when nothing is searched) and `onTask` (whether the *Slayer task* setting puts that
  target on task; false until its search has matched it). It is sent again whenever owned items settle to new
  totals, those settings change, a search starts (each one, so the extension can follow it), its search finds
  another task state or the search is cleared. The optional `shops` field is an empty map when No GE is inactive.
  With No GE active it carries Field Guide's version 1 `coins` and `other` maps, even when both are empty.
  Changes to active stock also trigger an update. `tradeableOnly` is true only when the search applies
  *Tradeable only*: in Best in slot, and not while No GE has Field Guide's stock; it is sent again when that
  changes. Every snapshot is posted on the Swing thread, in order, each read as it is posted; the hosted
  extension gets one just before `hosted`. A subscription works independently of a hosted panel. The hosted
  extension withdrawing, its replacement by another or stopping the plugin ends its subscription.
- **Moving items**: a deposit, withdrawal or equip arrives as one container update per side, sometimes on
  different game ticks, so in between the item looks lost or doubled. The bank, inventory, worn equipment,
  looting bag and costume room (and DWMS's reply, when it was asked) are added up every tick, and a new total
  is only used once the next tick sees the same total. Moving gear therefore doesn't search again, even when
  its two updates land on consecutive ticks, and a real gain or loss updates the results one game tick (0.6
  seconds) later than it otherwise would.
- Searches and slot swaps use plain equipment until you own the decorated version. Unrestricted Best in
  slot also accepts Ghommal's hilt 5 or 6 for the matching Avernic defender. The BiS comparison checks
  decorations across the whole account even when the main search uses only carried items. Both colours of the amulet
  of rancour require 90 Hitpoints. Only the plain amulet can be bought on the Grand Exchange.
- **Four modes**
  - *Owned items only*: only gear you already have.
  - *Inventory + equipped only*: only what you're carrying right now, in your inventory or worn. Your bank,
    other storage and items marked as owned by hand are ignored, so it suits picking a setup when you're already at the
    fight. It works without opening your bank, and withdrawing or dropping gear runs the search again.
  - *Owned + budget*: your gear plus anything you can buy within the budget (e.g. `50m`).
    Untradeable items are only used if you own them, unless they can be bought as tradeable components.
  - *Best in slot* assumes every diary tier and allows unowned gear subject to the decoration rule above. Its **Tradeable
    only** box leaves out gear you can't buy: it keeps what you own plus what *Owned + budget* could buy. The
    box is hidden and ignored while **No GE** is on, which limits the search to shop stock instead.
- The **Equipment** settings switch Members, DMM, Beta and BH equipment on or off independently.
  Members is on by default; DMM, Beta and BH are off. These filters also apply to owned items and slot
  locks, and changing one reruns the search.
- Untradeable equipment built from tradeable parts counts toward the budget: crystal armour seeds, the
  inactive Bow of faerdhinen and Blade of saeldor, charged weapons, and every Avernic treads upgrade. The
  Blood fury includes the fury and the blood shard. Owning the base treads or an Elidinis' ward doesn't give
  you their paid upgrades. Current prices come from RuneLite's component mappings.
  Earned gear isn't bought through its tradeable base, so it needs owning: imbued rings, capes and black
  masks, Slayer helmets, salve amulets, (bh) gear, emberlight, mutagen helms, coloured dragon hunter
  crossbows, Gauntlet crystal armour and raid and Bounty Hunter ornaments. The exception is an earned upgrade
  onto an earned base you own, which is bought for its other parts when they all have a price: the Avernic
  defender's hilt for a dragon defender (trimmed or locked counts), the bonecrusher necklace's parts for a
  bonecrusher.
  Costs cover the equipment and any upgrade components it uses up. Crystal shards, corruption fees,
  weapon charges and ongoing upkeep aren't included. Because this gear can be bought, budget searches may
  buy it (including Tumeken's shadow, the Sanguinesti staff, tridents and the tormented-synapse weapons
  other than emberlight).
  Reward-only gear such as void and fire capes can't be bought on the GE, so budget searches only use it
  if you own it. Best in slot can, unless *Tradeable only* is ticked.
  Culinaromancer's Chest gloves cost their full chest price in coins (barrows and dragon gloves 130,000),
  but like other quest rewards they're only used if you own them.
- Tradeable items (or tradeable components) without a current GE price are never treated as free. Budget
  searches only use them if you own them, and Best in slot marks them as unpriced instead of guessing a
  cost.
- Each search works from a snapshot of your items. If you gain or lose equipment afterwards (selling,
  dropping, buying), the results are thrown away and the search runs again. Consumables don't trigger this.
  Diary rewards need the exact tier to be tracked as owned or marked as owned by hand. Owning a lower tier
  never unlocks a higher one (Best in slot assumes every tier).

## Levels, prayers and potions

- The plugin uses your real combat levels and item requirements. Levels are remembered per account, so a
  logged-out search uses the levels it last saw in game (it only assumes 99s before the account's first
  login). By default it assumes the best prayer your levels and unlocks allow, plus potion boosts (exclude a
  prayer or potion in **Rules** to plan without it). Piety/Chivalry (Knight Waves), Rigour, Augury, Deadeye, Mystic Vigour and Zeal (the Horn of
  Bran; it replaces Piety with +25% Attack and +28% Strength) are read from your account while you're logged in
  and remembered the same way, as are the Fractured Archive's elemental fragments you've broken (+2 base max hit
  to that element's spells). Before the first login they're all assumed unlocked, like the 99s. Zeal's 75 Attack
  and Strength requirement isn't checked.
- Potion boosts follow the search mode. *Owned items only* uses only
  potions and hearts you own (any dose; a divine potion counts as the regular one), and *Inventory +
  equipped only* only those you're carrying. *Owned + budget* can buy
  potions and both hearts, which trade on the Grand Exchange (boosts don't count against the budget).
  *Best in slot* assumes everything. Against Chambers of Xeric and Tombs of Amascut targets, every mode
  also considers that raid's own supplies (overloads, smelling salts) without needing you to own them, and
  leaves them out of the bank layout. Exclude a raid potion to plan for the start of a raid, before you
  have it.
- **Thralls** are on by default. Each setup adds the strongest thrall your base Magic level can cast:
  lesser (38, +0.208 DPS), superior (57, +0.417) or greater (76, +0.625). Its type is the first of ghostly
  (magic), skeletal (ranged) and zombified (melee) that can damage the target; all three share a tier's max hit.
  None is added where thralls can't be raised for the fight. Thralls always hit, rolling 0 to
  their max hit of 1, 2 or 3 every 2.4 seconds. They need A Kingdom Divided, which is read from your
  account while you're logged in and assumed
  complete before the first login. They aren't added to setups autocasting a non-Arceuus spell or against
  thrall-immune targets. A setup that includes one shows the thrall's icon next to its prayer and potions
  and an **Incl. thrall** line under its DPS.
- Each setup shows the target's **overhead** protection prayer from `encounter-prayers.json`: game-mode
  versions (Deadman, PvM Arena, Echo) by their own Wiki attack styles, then checked Wiki strategy pages, then
  the monster's Wiki attack styles, with a melee setup's own advice where it stands
  in melee range. It's static per target (one prayer, the prayers a fight switches between, or none needed),
  never a live cue. It shows as an icon before the offensive prayer and potions (the Prayer icon when none is
  needed), with the Wiki's note as its hover text, and as the last line of the statistics box. That box shows
  only its DPS line until you click it. A protection prayer excluded in **Rules** leaves the advice,
  so it isn't prayed, drains no prayer and blocks no hits for the food count.
- **Trips**: with **Kills per trip** above 1 a setup shows the trip's combat time (kills x TTK, no banking).
  Prayer per kill counts the setup's offensive prayer and the recommended overhead, at the Wiki's drain
  rates and your worn prayer bonus; restores cover what the trip drains beyond your full Prayer. The trip
  brings each boost's bottles, a cure against a target that poisons or
  envenoms unless a serpentine helm makes you immune, and with **Fill inventory
  with food** food in the free slots. Raid targets have no trip lines: the raid hands out its supplies.
  - Against dragons the trip brings the antifire its fire protection relies on: a dose for every 6 minutes of
    combat (3 for super antifire), never for wyverns. The cure is a superantipoison, or anti-venom+ against
    venom.
  - Food fills the free slots with your best owned one-bite food (sharks if none). With 4 or more free, up to a
    quarter each can be owned karambwans (against targets hitting 20 or more) and Saradomin brews (no more
    brews than super restores or Sanfew serums). There's no food against a target that can't hurt you, and 3
    emergency food when your overhead, full fire protection or distance blocks every attack of a target
    that isn't a boss.
  - Wave and challenge fights (Fight Caves, Inferno, Fortis Colosseum, TzHaar-Ket-Rak, the Gauntlet) count one
    kill per trip, and **Kills per trip** is hidden for them. A trip that needs more than 28 slots is flagged
    *Doesn't fit one inventory*.
- Demonbane spells assume Mark of Darkness is active, and its icon appears next to the prayer and potions
  when a setup uses it. Exclude it as a spell (right-click its icon) and elemental weaknesses such as
  Yama's weakness to water can outrank demonbane spells.
- **Potions**: each style uses the strongest potion you can use anywhere (leaving out NMZ and Deadman
  potions and brews) that isn't an excluded item, and a (super) combat potion rather than the matching
  attack and strength potions, since one bottle gives both. Exclude a potion to plan without it.
- Monster variants match all of their NPC IDs, and the search notes give the snapshot dates.
- Wear requirements combine the game cache's requirement parameters, levels stated in each item's Wiki
  text, and a reviewed rules table for older item families. The live client cache can only raise them.
  Quest, diary and creation levels aren't treated as wear requirements. Black masks need 20 Strength and
  40 combat as well as 10 Defence. Neither owned items nor armour locks can get around wear requirements.

## Bank layout and highlights

- **Bank highlights** outline the gear and ammunition in the selected setup, including equivalent item
  variants and darts loaded in a blowpipe. Switching result tabs or picking another setup updates them.
  Toggle **Bank highlights** on the main panel without clearing the setup or changing inventory outlines.
  Empty bank placeholders are skipped. You can change **Highlight bank gear** and **Bank color** under
  **Display & interaction** in the plugin settings.
- The **bank gear layout** shows the selected setup's equipment and ammunition from your bank, arranged like
  the equipment slots in the sidebar. Loaded darts use the ammunition cell if free or sit beside the legs.
  The 4×7 inventory on the right holds the special attack switch, rune pouch, loose runes, Book of the dead
  for a thrall, bottles and food as needed.
  - Up to three pouch runes for combat and support spells sit below the worn equipment.
    Elemental runes supplied by your staff or tome are left out. Combination, sunfire and aether runes count
    as substitutes.
  - Pre-pots sit below the runes. They include boosts without a carried bottle or the boosts on **Going in** for a Fights plan.
    A boost you also carry can appear in both places.
  - For potions and hearts any dose and the divine version count, and a (super) combat potion stands in for
    the matching attack and strength potions, and the other way round.
  - An item carried more than once (a trip's second bottle, the rest of its food) is repeated in the bank's
    spare slots, fainter, and withdrawing it takes from the real stack. A full bank has no spare slots.
  - Each cell shows its own item if you have it (the basic rune, the 4-dose potion, the exact gear piece).
    Spare boosts, cures and antifires sit on the left by type, highest dose first.
    Extra prayer restores and food sit on the right, with spare brew doses below the food.
    When the inventory includes cooked karambwans, the first spare bank slot shows a second,
    withdrawable copy in the food row. A full bank shows just the inventory stack.
    Spare gear and spell items follow below. Alternatives fill the main cell only when its own item is missing.
  - When a cell has nothing left to withdraw, its item's placeholder stays in the cell, so withdrawing
    gear doesn't empty the layout. A real item (such as another variant or dose) still takes the cell
    ahead of a placeholder, and spare placeholders aren't shown in the extra rows.
  - Bank and inventory highlights cover all of these too, though bank highlights are hidden over the layout,
    where every item shown is the setup's. Empty placeholders are skipped there, and picking another setup
    updates the layout.
  - Withdraw items as usual; dragging is turned off in this temporary view. Clicking the title-bar button
    again or opening another bank search or tab takes you back to normal browsing without touching your
    saved bank order. If the layout is showing when you close the bank, it opens again with the bank. The layout uses a temporary bank tab, so the chatbox stays
    free and no search box opens.
- The **gear button in the bank title bar** only appears while a setup is selected. Click it to switch
  between the gear layout and normal browsing. It closes any open Bank Tags tab, Quest Helper tab or potion
  store first. It looks like Quest Helper's button and sits in the same place beside Close, or just to the
  right of Quest Helper's button when that's showing. Its background shows as selected while the gear
  layout is open.
- **Clear search**, next to **Search again**, cancels the current search and clears its target,
  recommendations, bank and inventory highlights, and bank gear layout. Your saved settings stay.
- **Inventory highlights** outline the same setup's items in your inventory, including while the bank is open.
  **Highlight inventory gear** covers its worn gear and ammunition, **Highlight inventory spec** the special
  attack's weapon and whatever else it swaps in, and **Highlight inventory other** its runes, potions and
  supplies; with **Inventory color**, under **Display & interaction**, they are set separately from the bank
  highlights. A new install starts with gear only. When upgrading, all three start at the previous setting.
  For hosted fights and raids, regular switches count as gear. An item used only for special attacks anywhere
  in the plan counts as spec. Older versions of Fights report all carried equipment as gear.

## Side panel

The main sidebar keeps the monster search, the relevant variant or phase, the ownership mode and
**Search again** above the results. Picking a target, changing its version or changing a search setting searches
straight away; what you own, your levels and prices don't, since the bank updates on every withdrawal, so
**Search again** catches the result up with them. The budget row only appears in budget mode, and the Wiki link sits
next to the target. **Assumptions** and **Rules (count)** open separate views with a **Back to results** button,
and your results and scroll position are still there when you come back. **Settings** shows the plugin's
preferences in the sidebar, with a link to the same page in RuneLite's configuration panel.

**Assumptions** has **Active encounter**, your HP, the Slayer task override, AoE, Wilderness, Forinthry Surge and Soulreaper
stacks, and a **Trip** card with **Kills per trip**, **Spec energy** and **Fill inventory with food**. Raid
settings only appear for raid targets. **Use active raid** reads the party, mode, invocation
and path values when the selected NPC belongs to the raid you're in; otherwise your saved planning values
apply. CoX still uses your account's HP and the Mining level you've chosen.

**In Wilderness** is always on for monsters that only appear in the Wilderness: revenants, mammoths,
lava dragons, elder chaos druids and the Wilderness bosses with their minions. For those targets the box
shows checked and can't be cleared. PvM Arena versions of the bosses aren't included.

Under **Assumptions → In Wilderness**, turn on **Limit expensive items** to set **Expensive items allowed**
(0–11) and **Expensive at (GP)** (e.g. `500k` or `1m`; the defaults are 3 items and `1m`). The limit counts
every equipped item at or above the threshold, including items you own, and a special attack weapon (with an
off-hand or ammunition carried only for it), using the same full prices
(including components) as the equipment budget. Untradeables that break on an unprotected PvP death also
add the fee Perdu charges to repair them, from the OSRS Wiki's (broken) list: for example a fire cape counts
as 150,000, a dragon defender 240,000 (plus its kit when trimmed), an infernal cape 225,000 and an elite void
top 250,000. Items with unknown prices count as expensive. It applies
in every search mode and to slot locks, set bonuses and fill items, and does nothing outside Wilderness
searches. An invalid threshold counts every equipped item as expensive and shows a warning. This is a limit
on equipment, not a prediction of what you'd lose on death: protected items aren't subtracted, and
inventory supplies, loaded ammunition and charges aren't counted. Equipped ammunition is priced per item.

Results are always for a full kill from your saved assumptions. Right-clicking an NPC with **Best setup**, or
fighting it with **Active encounter** on, runs the same search; the live NPC is only used to confirm your Slayer
task location and, with **Use active raid**, to read raid scaling.

**Active encounter** (under **Assumptions → Fight conditions**, off by default) follows the attackable NPC you
are in combat with, checked once per game tick, and selects and searches it in the sidebar. Combat starts when
one of your own hitsplats (including blocked hits) lands on the NPC, or when the NPC attacks you back while you
target it; clicking, walking up to or standing near an NPC does not. With several NPCs hit at once (AoE,
chinning) the one you target leads. Combat lapses after 16 ticks without either signal, or when the NPC dies or
despawns. A visible fight plan gets the first chance to select the target within the plan, keeping the
search and bank layout intact. Otherwise a new NPC, or a new id on the same NPC that is listed as its own monster (the Kalphite Queen's airborne
form), starts a search unless the results shown (or being searched) are already for that variant and came from a
live NPC, so fighting the next abyssal demon keeps the results, as do Akkha's forms, which share one entry. With
**Use active raid** on, a live raid level, party size or path level that differs from the shown search's also
searches again. A monster picked in the panel didn't read your Slayer task location, so the
first live fight with it searches again, and so does the next NPC after a failed search. The last target stays
shown between fights. Following never opens the sidebar and performs no game action; it reads only which NPC
you're fighting and its id, not overhead prayers, projectiles, animations or attack timers.

**Rules** lists your locks, exclusions and the items you've marked as owned, with the same right-click menus
as in the results and buttons to remove or reset each one. Its **Excluded prayers** card is the whole prayer
book: click a prayer to exclude it (it dims and is outlined red) or to allow it again, or use **Exclude all**
and **Allow all**. Any prayer can be
excluded; an excluded offensive prayer is never assumed (the next best one is) and an excluded protection
prayer leaves the overhead advice. The others don't change a setup. RuneLite's Best Gear Setup configuration
groups the remaining preferences into
**Search options**, **Attack styles**, **Equipment**, **Combat boosts**, **Experience filters**, **Fill empty
slots** and **Display & interaction**. Combat boosts has thralls, weapon poison, Charge and sunfire runes.
Each highlight toggle sits next to
its colour.

**Assumptions** also has a collapsed **Pre-fight preparation** section for Vulnerability (with the tome of water
option once it's on), landed special attacks and damage from defence-draining attacks. Its heading counts
how many are set.

Completion of the Kandarin hard diary is detected and remembered per RuneScape profile, with no manual
override. With the Slayer
task set to **Auto**, the selected monster is matched against your current or remembered assignment,
including boss tasks and alternative names. For a task tied to a location (Konar's), a search from the
panel plans the assigned fight, so a matching monster counts as on task wherever you are, even logged
out. When the search has a live target (a right-clicked NPC or the one you're fighting), the target's own
location is checked instead; the Fremennik Slayer Dungeon and the Karuulm Slayer Dungeon are supported.
Other locations can't be mapped yet, so for a live target they stay unknown and don't give the task bonus
automatically. For a panel search with no live target, Auto assumes a task for Abyssal Sire, Alchemical
Hydra, Araxxor, regular Cerberus, Dawn, Dusk and Kraken, even if the current assignment is unrelated.
The task tooltip says when this happens. The search still compares helmets and respects slot locks.
Thermonuclear smoke devil and Shellbane gryphon allow exceptions, so Auto still checks the assignment.
Choose **On** or **Off** to override Auto. Search details show the assumptions actually used and anything that couldn't be read.
By default, account details are read automatically and raid scaling
follows the raid you're in.

**Locks and owned items**:

- **Right-click any item in a result** (or the special attack weapon, off-hand or ammunition, which only
  offer exclude and mark as owned) to lock its slot to that item, keep the slot empty, always fill it
  for defence or prayer, exclude the item, or mark it as owned. When an item has variants listed
  separately (e.g. *Dragon hunter crossbow (b)*), the menu offers both **Exclude all ... variants** and
  **Exclude only** that one, and a variant of an excluded item says so in its tooltip. Locks and exclusions
  are listed with a remove button, and the search reruns automatically.
- **Right-click a boost icon** in a result to exclude it: the offensive prayer or the overhead (excluded in
  the **Rules** prayer book, where the overhead's menu can also allow it again), a potion or the antifire
  (listed with the excluded items), or the spell or Mark of Darkness (excluded spells). The thrall icon
  turns thralls off.
- **Lock any item**: right-click any slot in a result and pick **Lock (slot) to another item...**, or use
  **Locked items** in **Rules**. Search for the item (for example a lightbearer for the ring slot) and
  click it. The slot filter limits the search to one slot. Locking an excluded item restores it. In *Owned
  items only* and *Inventory + equipped only* a locked item is worn even if you don't own it (the rest of the
  setup still uses only what you own); it keeps its price, so the result shows what buying it costs. In
  *Owned + budget* a lock you don't own must still be buyable within the budget. If the locked item can't be
  used (over the budget, levels too low, members items off...), the slot is left empty, its padlock turns red
  and the reason is shown above the results.
- **Extra owned items** in **Rules**: search for any item and mark it as owned. This is for things the bank scan can't
  see (items on another account, or a STASH unit without DWMS...).

## Plugin settings

These preferences are under **Settings** in the side panel and on the plugin's RuneLite configuration page:

- **Search options**: optimise for DPS, accuracy, max hit or average hit; one-handed or two-handed weapons
  only; **Search bosses only**; **Ammo to price** in the budget; **Use special attacks** and **Drain specs**.
- **Attack styles**: toggles for stab, slash, crush, ranged, magic and atlatl (the eclipse atlatl gets its
  own tab: ranged accuracy, Strength-based damage and Eclipse Moon burns), and **Prevent manual casting**
  (off by default; on, spells are only autocast, never cast by hand).
- **Equipment**: Members, DMM, Beta and BH equipment, and **Require Ava's / quiver** (on by default): every
  ranged attack whose ammunition an Ava's
  device recovers must wear an Ava's device, an assembler cape, Dizana's quiver or Dizana's max cape. That
  covers arrows, bolts, javelins and atlatl darts from the ammo slot, blowpipe darts, and thrown darts, knives,
  thrownaxes, toktz-xil-ul and blisterwood stakes. Bolt racks (Karil's crossbow), chinchompas, holy water,
  salamander tar and weapons without ammunition (crystal bows, Tonalztics of Ralos, the Hunter's spear) are
  unaffected, and so are special-attack switches, which keep the worn cape. The rule applies only when a
  recovery cape is available to the search (owned, carried or bought, by the search mode), not excluded and
  wearable and allowed by the cape lock; without one, ranged setups are searched as if it were off. A cape
  locked to another cape, or left empty, keeps ranged setups with that cape.
- **Combat boosts**: thralls, weapon poison, Charge and sunfire runes.
  Potions, prayers and spells are all assumed unless excluded in **Rules**.
- **Experience filters**: rule out styles that give Attack, Strength or Defence XP (for pures). Turn off the
  other two to train one melee skill only; controlled gives all three, so it needs all three on.
- **Fill empty slots**: fill slots that don't add damage with prayer or defence items (by defence type, or
  weighted by the target's own attacks), optionally giving up a little DPS to do so. With it off, a slot is left
  empty when its item changes neither the setup's rates nor its special attacks' hits (a strength bonus short of
  the next max hit, say); the weapon, its ammunition, locked slots and lightbearer behind a spec plan always stay.
- **Display & interaction**: the **Right-click option** that adds **Best setup** to the menu of attackable
  NPCs (on by default), the bank and inventory highlights with their colours, and the **Theme**: Classic (the
  default), Forged (gold and stone buttons, chamfered warm-stone cards), Edge (flat buttons with
  an orange edge), Runite (blue metal and slate), Ancient (purple), Dragon (red), Midnight
  (high contrast), Crystal (faceted, a glint on hover), Woodcut (oak planks and brass studs), Inferno (obsidian
  cracks and embers, a lava main button) or Arcane (stars, a pulsing outline and an orbiting spark). Themes are JSON files in `src/main/resources/com/bestgearsetup/themes/`: each names a painter
  for the main, ordinary and Wiki buttons and a frame for cards, plus colours; keys it leaves out come from
  `classic.json`, which lists them all. The Wiki button is the game's Wiki banner in every theme. Besides
  painters and frames, a theme sets the corner cut (0-6 px), animation and textures (on or off), the panel,
  text, muted text and input colours, and the result boxes' edges and owned colour. **Custom** is the
  player's own theme, kept in a hidden setting: **Custom theme** in Settings starts it from any theme, sets its
  painters and colours, and exports or imports it as JSON through the clipboard. Imports are checked (colours as
  `#RRGGBB`, known painters and frames, at least one theme key) and keys from other versions are ignored. Until
  Custom is first saved the editor shows the panel's theme and the first change copies it into Custom. The
  editor previews the main button, Wiki banner and result boxes, can change every part that shares a colour at
  once, keeps an in-session Undo, and flags text with under 3:1 contrast (WCAG's ratio) against the middle of its
  fill, using the text and fill pairs in `theme-editor.json`; no built-in theme is flagged.

## Encounter rules

### Ammunition and fighting distance

External ammunition goes in the ammo slot, including atlatl darts that have no bonuses. Blowpipe darts are
shown separately as loaded ammo. Consumable ammo is priced using the quantity you've set, and so are thrown
weapons that get used up (knives, darts, thrownaxes, javelins and chinchompas; not blowpipes, Tonalztics of
Ralos or the Hunter's spear). Whatever you hold in your bank, inventory and equipment covers part of that
quantity, and only the shortfall is bought (and counted against the budget). *Owned items only* only uses
them if you hold the full quantity, and *Inventory + equipped only* only if you carry it. Ammunition you've marked as owned by hand has no known stack size, so
it's assumed to cover any quantity. When a stack you hold changes in a way that matters for the requested
quantity, the search runs again once the stack has stayed the same for five seconds, so it doesn't restart
on every shot.

In **Assumptions**, use **Distance (0 = Auto)** to choose a distance of 1 to 10 tiles from the target's nearest edge.
This applies to all styles in an individual search, even with AoE off. For chinchompas, check the fuse
shown on the setup. The search compares legal fuses with their speed and accuracy at that distance.
Whole-fight plans use their own ranges. Auto uses each encounter's reach rules:

- Zulrah needs at least two tiles, so melee setups need a halberd.
- Olm's head also needs halberd reach for melee; his hands are separate targets. The head takes a third of
  the damage from melee and Magic, the mage hand a third from melee and Ranged, and the melee hand a third
  from Magic and Ranged. Each damage roll is divided and rounded down on its own, including scythe hits and
  the fang's bounded roll. Thralls aren't affected. Head results assume the final phase; regeneration and
  clenched-hand phases aren't simulated.
- Kree'arra, his three bodyguards and Dawn have their own flying rules even when the monster tags are
  missing: melee setups need a halberd or salamander. Aviansies, including reanimated ones, allow
  salamanders for melee but not halberds. Dusk is a separate target. Salamander DPS isn't modelled, so
  salamanders are still left out.
- Kraken and cave krakens rule out all melee, halberds included. Their ranged damage rolls are divided by
  seven and rounded down, but a hit that does any damage still does at least one. Magic and thrall damage
  aren't affected. Sailing krakens and enormous tentacles don't get that reduction.
- TzKal-Zuk rules out all melee and assumes nine tiles to cover the shield's corner positions, which rules
  out attacks that only reach five.
- Zebak allows normal melee next to its footprint and halberds at two tiles; adjacent melee stays available.

For most targets Auto assumes you're adjacent. Search details show the effective distance for AoE,
manual distances and fights beyond one tile. Each attack style's tooltip shows its range. Longrange's two extra tiles, its attack speed
and its Defence XP restrictions all apply. Weapon locks can't get around reach. Weapons with an unknown
range are left out when an encounter needs more than one tile. Reach checks don't pathfind or account for
line of sight, obstacles or changing boss phases.

Weapon reach follows the [OSRS Wiki combat tables](https://oldschool.runescape.wiki/w/Weapons/Types),
including [shortbows](https://oldschool.runescape.wiki/w/Shortbow_(weapon)),
[crossbows](https://oldschool.runescape.wiki/w/Crossbow_(weapon)) and
[Zulrah](https://oldschool.runescape.wiki/w/Zulrah). Encounter rules follow
[Kree'arra](https://oldschool.runescape.wiki/w/Kree%27arra),
[Grotesque Guardians](https://oldschool.runescape.wiki/w/Grotesque_Guardians/Strategies) and
[Inferno strategies](https://oldschool.runescape.wiki/w/Inferno/Strategies).
The Kraken's per-hit reduction follows the
[OSRS Wiki DPS calculator](https://github.com/weirdgloop/osrs-dps-calc/blob/main/src/lib/PlayerVsNPCCalc.ts),
and Olm's per-part reductions follow [Great Olm](https://oldschool.runescape.wiki/w/Great_Olm).
Encounter caps change expected damage as well as the max hit shown, after player bonuses and before
thralls. Multi-hit scythes are capped hit by hit, and the fang uses its bounded damage rolls. The rule in
effect is explained above the results and in the max-hit tooltip.

### Damage caps, reductions and immunities

- **Zulrah:** raw hits above 50 are rerolled evenly between 45 and 50, which isn't the same as simply
  capping the max hit.
- **Fragment of Seren:** each hit is capped at a random 22–24.
- **Verzik P1:** random caps of 0–10 for melee and 0–3 for Ranged and Magic, at every raid difficulty.
  The Dawnbringer's normal attacks get past these caps; its damaging special isn't part of sustained DPS.
  P2 and P3 don't have the P1 cap.
- **Tekton:** immune to Ranged and takes a fifth of Magic damage, with any hit that does damage still doing
  at least one.
- **Vasa's glowing crystal:** immune to Ranged and takes a third of Magic damage. This overrides the data's
  overly broad melee-only tag, so reduced-damage Magic is still an option.
- **Ice Demon:** takes a third of the damage, except from fire spells and demonbane attacks.
- **Tormented Demon:** its fire shield cuts damage by 20%, except from demonbane and abyssal melee attacks.
  Use **Boss phase** for the unshielded state or the shielded-but-defenceless state. These are snapshots:
  shield cycling and the unshielded speed and damage bonus aren't averaged over a whole fight.
- **Corporeal Beast:** takes half damage except from Magic and qualifying stab attacks (the fang,
  polearms, and spears other than the blue moon spear). Ruby bolt replacement hits bypass Corp's halving.
- **Slagilith:** takes a third of the damage unless you use a pickaxe. Zogres, skogres and Slash Bash take
  a quarter of the damage, except half from Crumble Undead and full damage from a comp ogre bow with brutal
  arrows.
- **Equipment immunities:** CoX guardians need melee with a pickaxe. Leafy monsters need leaf-bladed melee,
  broad ammunition or Magic Dart. Higher-tier vampyres need qualifying weapons; silver attacks on tier 2
  vampyres cap at 10, while Efaritay's aid allows normal attacks at half damage. Combat-style immunity tags
  are enforced too, including tags that contradict each other.

Caps and reductions follow the
[OSRS Wiki DPS calculator's encounter transforms](https://github.com/weirdgloop/osrs-dps-calc/blob/main/src/lib/PlayerVsNPCCalc.ts)
and its [equipment exceptions](https://github.com/weirdgloop/osrs-dps-calc/blob/main/src/lib/BaseCalc.ts).
These rules don't simulate changing protection prayers, movement, invulnerable periods, caps on damage over
time, or every quest- or raid-specific mechanic.

### AoE and grouped enemies

AoE is off by default. When it's on, the optimizer ranks setups by total damage across identical enemies
grouped together in multicombat, up to each attack's limit:

- Ancient burst and barrage spells hit up to nine; grey and red chinchompas up to eleven, and black
  chinchompas up to twelve; a charged venator bow hits up to three.
- The venator bow's two bounces roll accuracy separately and deal floor(two-thirds of the raw max hit),
  with encounter caps applied afterwards. With two enemies, the last bounce comes back to the main target.
- Scythes, including the holy and sanguine versions, hit one, two or three times, at full, half and
  quarter damage, against 1x1, 2x2 and 3x3-or-larger enemies. With AoE, any leftover hits can land on
  adjacent targets, but a large main target never gets another three hits on top.
- The Hallowfell hits the main enemy once and cleaves up to two other nearby enemies, each for
  floor(half the raw max hit) before encounter caps. Both extra hits use the same halved max, and neither a
  bigger enemy nor a bigger group adds more. The group has to fit in the Hallowfell's cleave arc (the
  tiles in front, to the side and the player's own tile).
- Normal weapons and Ancient rush and blitz spells only hit one target.

Chinchompa accuracy uses heavy ranged defence and the accuracy penalty of the fuse for the selected
distance. All enemies share the primary accuracy roll, but only the primary gets Salve or Avarice damage.
Burst and barrage spells roll separately per enemy. Only the primary roll gets the Salve bonus.
Multi-target melee keeps Salve on every hit.

If you wear both Salve and an imbued Slayer helmet on task, the calculator assumes the helmet
applies to secondary burst and barrage targets. For secondary chinchompa hits, it uses the primary
max hit without Salve or a helmet bonus. This combination hasn't been verified in game.

The group is assumed to share defences and encounter rules and to be
positioned so splashes and bounces work. A mixed group, such as Kree'arra and his minions, isn't modelled.

Results show total DPS, DPS on the main target, enemies hit and estimated kills per hour. Time to kill for
the main target uses the damage dealt to that enemy, including a returning venator bounce. Kills per hour
is based on damage output with no breaks in combat, so it ignores overkill, respawn times, movement,
eating, banking and phase changes. Thrall DPS is added once, to the main enemy, and is never multiplied by
the group size.

### Dragonfire protection

Fire protection is always required against dragons and wyverns, as long as an allowed shield, antifire or
Protect from Magic can give it. Without a usable antifire, full protection is impossible against dragons,
so a fire shield is required instead: it cuts regular and metal dragonfire to 5 (more from bosses). When
excluded items, ownership or a shield or two-handed weapon lock rule out every option, the requirement is
lifted and a warning says the breath isn't blocked. The strongest
antifire not excluded is assumed: super antifire, then antifire. *Owned items only* and *Inventory + equipped
only* need you to own it (either the potion or its extended version) and fall back to antifire when you
own neither. It shows with the boosts, where right-clicking excludes it. Protect from Magic is assumed
unless it's an excluded prayer.

- Regular chromatic and brutal dragons: super antifire on its own, or regular antifire plus a fire shield
  or Protect from Magic. Metal dragons and drakes ignore the prayer.
- Vorkath and the KBD: a potion plus a fire shield, or super antifire plus Protect from Magic. Some chip
  damage from the boss can still get through.
- Galvek and Elvarg: a potion and a fire shield.
- Wyverns: an icy breath shield. A normal anti-dragon shield and antifire potions don't work. The ancient
  wyvern shield also blocks freezing.
- Baby dragons have no fire requirement.

Protective shields stay in the running even when another shield has better offensive stats, and locks,
ownership and slot filling can't get around the requirement. This is a gear requirement, not a simulation
of incoming damage, food or downtime. To model safespots or other strategies that avoid the breath, exclude
every protective shield, antifire and Protect from Magic.

### Slayer protection

Slayer monsters that need protective equipment always get it, on or off task, in every mode and with AoE.
If a slot lock leaves it out, the setup is reported as unusable. Superior variants follow their base
monster.

| Monsters | Required (any one) | Slot |
| --- | --- | --- |
| Dust, choke, smoke, nuclear and thermonuclear smoke devils | Facemask or slayer helmet | Head |
| Banshees, twisted and screaming banshees | Earmuffs or slayer helmet | Head |
| Aberrant, deviant, abhorrent and repugnant spectres | Nose peg or slayer helmet | Head |
| Sourhogs | Reinforced goggles or slayer helmet | Head |
| The sourhog fought during A Porcine of Interest | Reinforced goggles (slayer helmets only get this protection once the quest is complete) | Head |
| Basilisks, basilisk knights and sentinels, monstrous basilisks, cockatrices, cockathrices | Mirror shield or V's shield | Shield |
| Basilisk younglings | Mirror shield | Shield |
| Harpie bug swarms | Lit bug lantern | Shield |
| Hydras, Alchemical Hydra, drakes, sulphur lizards (Karuulm Slayer Dungeon) | Boots of stone, boots of brimstone or granite boots | Feet |

Shield requirements rule out two-handed weapons. You don't need the Karuulm boots once the Elite Kourend &
Kebos Diary is done. The plugin reads this from your account (or works it out from you owning Rada's
blessing 4), remembers it per profile, and assumes it isn't done before the first login. Wyrms also live
in Wyrmscraig, so their boots are a note rather than a requirement. Wall beasts only need a spiny helmet to
start the fight, and insulated boots (killerwatts), slayer gloves (fever spiders) and witchwood icons (cave
horrors) are recommended rather than required, so none of these limit the setup.

### God Wars Dungeon protection

Every follower in the God Wars Dungeon attacks unless you wear one item devoted to its god, and one item a god
calms all of that god's followers. A search for a general, one of its bodyguards or Nex lists the god items the boss's
Wiki strategy page says to bring (`gwd-protection.json`): Bandos and Zamorak for General Graardor, Saradomin and
Zamorak for Commander Zilyana, Zamorak for K'ril Tsutsaroth, and for Kree'arra, whose page only says "any necessary
god items", the Eyrie's own followers, Armadyl and Zamorak. Nex, her mages and the blood reavers need a Zaros item, which calms the
Ancient Prison's followers (Nex strategy page); the outer dungeon's god items on the way to the Frozen Door aren't
planned, and the main dungeon's other followers (the God Wars Dungeon page's per-area table) are not covered. The gear search never trades DPS for them: a setup wearing one of the god's items, or carrying one as
its spec weapon or off-hand, is covered, and for every other god the trip carries one, taking an inventory slot
from the food like a bottle, with the alternatives shown in the bank layout. The carried item is the cheapest one
you own, else the cheapest the search could wear (owned-only modes carry only owned items; a budget search doesn't
charge it to the budget). Each god's items follow the Wiki's table, so the ancient mace counts for Bandos and the
staff of light for both Saradomin and Zamorak. When no usable item of a god exists, a note says so instead. **God
Wars god items** in Fight conditions (shown for these targets) turns it off. Deadman and PvM Arena versions have
no walk and get nothing.

### Sources and prayers

The AoE and dragonfire rules follow [Scythe of vitur](https://oldschool.runescape.wiki/w/Scythe_of_vitur),
[Hallowfell](https://oldschool.runescape.wiki/w/Hallowfell),
[Venator bow](https://oldschool.runescape.wiki/w/Venator_bow),
[chinchompa fuses](https://oldschool.runescape.wiki/w/Chinchompa_(weapon)),
[black chinchompas](https://oldschool.runescape.wiki/w/Black_chinchompa),
[Ancient Magicks](https://oldschool.runescape.wiki/w/Ancient_Magicks),
[dragonfire protection](https://oldschool.runescape.wiki/w/Dragonfire) and, for god items, the strategy pages of
[General Graardor](https://oldschool.runescape.wiki/w/General_Graardor/Strategies),
[Commander Zilyana](https://oldschool.runescape.wiki/w/Commander_Zilyana/Strategies),
[Kree'arra](https://oldschool.runescape.wiki/w/Kree%27arra/Strategies),
[K'ril Tsutsaroth](https://oldschool.runescape.wiki/w/K%27ril_Tsutsaroth/Strategies) and
[Nex](https://oldschool.runescape.wiki/w/Nex/Strategies), with the
[God Wars Dungeon](https://oldschool.runescape.wiki/w/God_Wars_Dungeon) page's god item table.
Offensive prayers are checked against RuneLite's actual prayer list. Piety keeps its real 20% accuracy and 23% strength boosts.

## Calculation

### Bundled data

The plugin has its own DPS calculator (using OSRS Wiki formulas) and optimiser. By default it reads two
bundled snapshots: 3,194 monster variants (`tools/wiki_monsters.py`) and about 1,900 pieces of equipment
along with the spell, prayer and potion tables (`tools/wiki_equipment.py`). Copies with identical stats
(charges, ornament kits, locked, poisoned, degraded and NMZ versions, recolours) are merged into one entry,
then distinct variants are expanded using the game cache. Only reviewed equivalents share ownership.
Ties between eligible copies favour the one you hold, then the original catalogue entry and then newer IDs. League-only, Grid Master, beta, Last Man Standing and PvP Arena items are
left out (League reward-shop cosmetics of main-game items, such as the soulreaper axe (o), are kept), and
Deadman and Bounty Hunter gear is hidden behind its setting.
See [the bundled data notes](equipment-requirements.md) for how the snapshots are built.

Weapon styles, ammunition, autocast spells, spell max hits, prayers and potions don't have structured Wiki
fields, so they're kept as small tables in the generator, each based on its Wiki page (Weapons/Types,
Arrows, Bolts, Darts, Autocast, Combat spells, and each prayer and potion). The Wiki pages set the rules.
For example, the skull sceptre (i) can only autocast Crumble Undead from the standard spellbook, and
slayer's staves and the void knight mace can only autocast waves and surges.

Any weapon can also cast a spell by hand, so Magic setups include each allowed spell a weapon can't
autocast, shown as *Manual cast*; damage and accuracy are the same as autocasting it, at the spell's own
speed (the harmonised nightmare staff's faster casts apply to autocasting only). Iban Blast, Magic Dart,
Saradomin Strike, Claws of Guthix and Flames of Zamorak need one of their own staves wielded, so no other
weapon casts them by hand. The plain Saradomin, Guthix and Zamorak staves can't autocast their god spell, so
they cast it by hand. Weapons
without Magic styles (a twisted bow, say) cast by hand only when no Magic weapon is left: none is held, or
the weapon slot is locked to another kind. **Prevent manual casting** turns this off. Special-attack
searches never cast by hand.

The search is exact: each weapon gets the best combination of your allowed gear, so there's no search depth
to set. Setups tied on score wear the cheapest gear, and a slot whose item changes nothing is left empty
unless **Fill empty slots** fills it. Searching again with unchanged gear and settings returns at once, and
turning styles on or off reuses the styles already searched. [COMBAT_AUDIT.md](COMBAT_AUDIT.md) explains
how the search prunes and how it was checked.

Modelled effects: void (including elite), slayer helmet and black mask (including imbued), salve amulet
variants, obsidian armour and the berserker necklace, inquisitor's, crystal armour with the bow of
faerdhinen or crystal bow, the dragon hunter lance and crossbow, arclight and emberlight, the keris, the
twisted bow, the scythe of vitur, osmumten's fang, Tumeken's shadow and the other powered staves, autocast
spells (standard, Ancient and Arceuus), light, standard and heavy ranged defence, and a charged Dizana's
quiver (+10 ranged accuracy and +1 ranged strength, but only when firing arrows or bolts).

The calculator also handles per-hit rounding, elemental weaknesses, damaging enchanted bolt procs, Barrows
and Moon set effects, conditional multi-hit weapons, health and buff snapshots, more weapon family
bonuses, flat armour and boss phase exceptions. The optimizer keeps the equipment those effects depend on
and searches it with every other choice. Rewards from past Leagues are left out of normal searches.

### Fight inputs and raid scaling

**Assumptions** includes your HP, Wilderness, Forinthry Surge, Soulreaper stacks, Mining, pre-fight
preparation and the trip. Changing **Kills per trip** or **Fill inventory with food** updates the shown
supplies without searching again. Charge and sunfire runes are in the Combat boosts settings. An HP of zero
means the full maximum, and a Mining level of zero uses your own level (99 when logged out). Your HP is a
snapshot (for Dharok's and ruby bolts). Attacks that change with the target's remaining HP (ruby bolts, the
Sun keris inside ToA, and Vardorvis's Defence and Strength) are integrated over a full kill, and the
optimizer ranks them by that whole-fight DPS. Gauntlet gear is only available inside the Gauntlet, and named Warden
variants take priority over conflicting source IDs.

**Raid scaling** follows the Wiki calculator's scaling modules, and The Fractured Archive follows its Wiki
pages and update posts. Raid monsters are listed with solo, unscaled stats, so the plugin scales them for
**Raid party size**, **ToA raid level**, **ToA path level** and **CoX Challenge Mode**.

- **CoX** scales levels and HP by party size and the highest combat and HP levels in the party (taken as
  your own), with exceptions for Olm, the guardians (Mining), Tekton, the crystals and solo encounters.
- **ToB** normal and hard modes scale HP (fewer than three players counts as three); entry mode has its
  own table.
- **ToA** scales boss and path HP, and multiplies the boss's defence roll by (250 + raid level) / 250.
  Kephri's overlords keep an unscaled defence roll and puzzle-room NPCs keep their listed stats, as in the
  reference.
- **The Fractured Archive** scales boss HP for two to eight players (a solo counts as two): a duo has the listed
  HP (the 11 November +10% was reverted on 18 November), and three or more players have the listed HP x (1.45 +
  0.42 per player after the third), rounded to 10. Moia's undead binders scale too (rounded to 1); Ocellus's second phase and the other adds don't.
  The party size isn't read from the game, so set it in **Assumptions → Raid scaling**. Defence drains can only take the Archive
  Guardian, Bork, Ezekiel, Moia, Xarth and Ocellus (phases 1 and 3) to 60% of their Defence.

### Special attacks

**Use special attacks** (in Search options, on by default) works specials into every normal search.

Once a setup's equipment is chosen, the plugin tries that weapon's own special and every other usable
weapon of the same combat style with a damaging special, keeping the same armour (so a two-handed spec
weapon can't drop a required dragonfire shield). If a spec weapon that uses the ammo slot doesn't suit the
worn ammunition (say, a Zaryte crossbow with enchanted bolts after a bow), it brings its own: the
strongest usable ammunition, priced for the ammo quantity like the setup's own. When a one-handed spec
weapon follows a two-handed main weapon, the best off-hand (an avernic defender, for example) is switched
in with it.

A damage special is used whenever there's enough energy, as long as it beats normal attacks over the same
attack interval. A draining special (dragon warhammer, Statius's warhammer, elder maul, Bandos godsword,
arclight, emberlight, Tonalztics, seercull, Eye of Ayak) opens the kill instead. Each spec hits or misses
against the target's current stats, and the rest of the kill is fought at the drained stats, so both a
missed and a landed warhammer are taken into account. That makes the figure an average: kills where the
drain misses are slower, sometimes slower than not speccing at all.

**Drain specs** sets how drains are ranked:

- **Expected** (default): the average kill.
- **Ignore drain**: drains are ignored and the spec only counts for its damage.
- **Worst case**: every opening drain spec misses and just costs its
  attack. A drain spec is then only picked if it's worth it anyway, so a damage spec such as dragon claws
  usually wins instead.

DPS, time to kill and kills per hour include the specs, and setups are ranked with them, so a strong spec
switch can overtake a slightly stronger main weapon. **Spec energy** (Assumptions → Trip) can be **Regenerating**
(the default: the steady state over a trip, 10% every 30 seconds, with the energy regenerated during one
kill opening the next) or **Full bar** (each kill opens with every whole spec in a full bar,
which suits single boss kills). The Lightbearer replaces your ring when doubled regeneration is worth more
than the ring it pushes out. In budget mode, the spec weapon, off-hand and ammunition are bought from
whatever budget is left.

The result shows the spec, its energy cost, the expected specs per kill, one spec's max hit and accuracy,
and, for draining specs, the DPS after one landed spec. The spec items are added to the cost and to the
bank and inventory highlights. Pre-fight preparation drains still apply first, so clear them if they
describe the same specs. Switch timing and overkill aren't modelled, and Tonalztics drains once per landed
special.

About 45 specials use the Wiki calculator's exact formulas. That covers accuracy and max hit multipliers,
the defence style each spec rolls against, multi-hit patterns (the dragon and burning claws cascades, the
dragon dagger, abyssal dagger, Crimson kisten, halberds on large targets, the Saradomin sword's magic hit,
the dark bow's minimums and 48 cap, the magic shortbow, Webweaver and Tonalztics), guaranteed hits
(Voidwaker, magic longbow and comp bow, Seercull, Dawnbringer), fixed-formula bows and staves, the Zaryte
crossbow's guaranteed bolt effect, and spec burns.

Specials the reference leaves out follow their Wiki pages: the Armadyl crossbow (double accuracy), the
abyssal tentacle (a normal hit), the ursine chainmace (double accuracy), rune claws (+10% damage, one tick
slower), Dinh's bulwark (+20% accuracy), and the damage ranges of the Bounty Hunter weapons. The Eclipse
atlatl's special isn't scored.

A spec is scored as one hit at the target's current HP. The abyssal bludgeon assumes full Prayer, and the Ancient godsword's delayed blood sacrifice isn't included.

### Boss phases

**Boss phase** picks a temporary state:

- Hueycoatl with the pillar buff: head and tail hits ×1.3 after the tail's caps.
- Royal Titans out of melee range: ranged attack roll ×6.
- Abyssal Sire mid-transition: hits halved.
- Mokhaiotl shielded (only demonbane works, and it always hits) or burrowing (always hits).
- Tormented Demon unshielded or defenceless.
- Yama with your partner tanking with Melee. Yama's Magic defence bonus is +60 while his target uses Magic
  and −30 while they use Melee. By default you're his target, so magic setups face +60; *Partner tanks
  with Melee* applies −30 instead.

Other targets ignore the phase. Named Wiki variants, such as Araxxor enraged or the Maggot King's ranges,
are picked with the **Version** picker instead. Royal Titans elementals use your Magic attack bonus for
accuracy, and every hit that lands is a max hit.

### Poison, venom and burns

**Poison, venom and burns** are added as damage over time, following the OSRS Wiki's Poison, Venom and
Burn pages.

- **Venom** comes from the toxic blowpipe, trident of the swamp and toxic staff of the dead (25%, or 100%
  with a serpentine helm), the noxious halberd (33%/50%) and the serpentine helm itself (1/6 with
  unpoisoned melee, 1/2 with poisoned weapons). It starts at 6 and goes up by 2 per hit to a maximum of
  20, hitting every 30 ticks, and never wears off.
- **Poison** comes from the abyssal tentacle, the swamp lizard, emerald bolts (e) (55% of hits, severity
  25, or 27 with a Zaryte crossbow), smoke spells (1/8; ancient sceptres add 10%) and the **Weapon poison**
  fight option. The item list only has unpoisoned versions, so that option treats poisonable daggers,
  spears, hastae and metal darts, knives, javelins, arrows and bolts as (p), (p+) or (p++). Melee poisons
  on 1/4 of successful hits, and ranged on 1/8 at 14 lower severity. Poison deals
  floor((severity + 4) / 5) every 30 ticks and drops 1 severity per hit; a new application resets it.
- **Burns** from the Eclipse Moon set (20% of successful atlatl hits) deal 1 damage per stack every 4 ticks
  for 10 hits, with up to five stacks, and are reduced like ranged damage.

Damage over time is integrated across the kill: the kill time is the point where direct damage plus
expected poison, venom and burn damage adds up to the target's HP. Because the target's poison timer
starts at a random point, short kills gain little from it and long boss fights get close to the steady
rate. Immunities come from a bundled snapshot of the OSRS Wiki's monster data (poison, venom, freeze and
burn resistance). Targets that are immune to venom but can be poisoned take severity-26 poison instead.

The **Ice ancient sceptre**'s +10% accuracy on ice spells applies to targets that can be frozen and aren't
frozen yet. Each cast that lands freezes the target and is followed by five ticks of immunity, so only the
casts trying to freeze it again get the bonus. Bosses without Wiki freeze data are treated as unfreezable.

### Known gaps

See [COMBAT_AUDIT.md](COMBAT_AUDIT.md) for calculation adjustments, sources, validation and remaining
gaps. Weapon-switch timing, overkill, protection-prayer timing and attackable windows still aren't
supported, and the tests don't cover every mechanic.
