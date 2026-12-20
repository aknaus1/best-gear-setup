# Architecture

How the plugin's code is organised, which way its packages depend on each other, and where new code and
tests go. For how the calculations work, see [mechanics.md](mechanics.md); for their sources and known gaps,
see [COMBAT_AUDIT.md](COMBAT_AUDIT.md).

## Packages

All code is under `src/main/java/com/bestgearsetup`.

- **root** (`com.bestgearsetup`): the plugin itself. `BestGearSetupPlugin` wires everything together, listens to
  game events and starts searches. `Options` is the config interface (every setting is a `@ConfigItem`),
  `ConfigSettings` is the table of setting getters, `AutoState` is the Auto/On/Off value of settings that can
  follow the account, `Assumptions` is the immutable settings snapshot one search reads, and `SearchResults` is
  what the results view shows. The bank and inventory highlight overlays and the one-time preference migration
  live here too.
- **data**: the game-data model and loaders for the bundled JSON: monsters, gear, spells, prayers, potions, name
  lists (`Names`), wear requirements, item costs, ownership families and shop stock. It knows nothing about the
  rest of the plugin.
- **calc**: the DPS calculator and the optimizer. `Calc` works out one outfit's DPS against one target; the
  mechanics it applies (accuracy, damage, special attacks, thralls, status effects, raid scaling, encounter
  immunities and so on) each have their own class. `Optimizer` searches the gear for the best setups within the
  `Limits` and `Context` it is given, and `Access` decides which items a search may use and what they cost.
- **account**: what the plugin knows about the player's account: owned items across bank, inventory, worn gear
  and other storage, unlocks, remembered levels, and the optional Dude, Where's My Stuff? bridge.
- **live**: state read from the fight in progress: specials that landed on the target, party members' specials
  and the live raid's scaling.
- **supplies**: what a trip carries besides gear: boosts, food, the runes a setup's spells use and God Wars
  protection items.
- **bank**: the bank's temporary equipment tab and its title-bar button.
- **search**: running a search off the client thread. `SearchRunner` turns a settings snapshot and an account
  snapshot into `Limits` and a fight `Context`, runs each style tab (or reuses it from `SearchCache`, keyed by
  `SearchInputs`), and builds the `SearchResults`.
- **ui**: the Swing side panel: the sidebar and its sections, the result view, the settings and gear rule editors,
  themes and the getting-started tour.

## Shared views and engine

Best Gear Setup and Fights each supply a `MonsterCatalog` for `Game`. The single-target picker needs
variant grouping, ranked searches and NPC fallback matching. Fights selects its targets from its own
plans. The single-target search also owns `SearchNotes`, `GodWarsTrip` and the theme editor's
`ThemeTransfer`. The shared `SetupView` renders the setup, while `ResultView` adds the hold-to-compare
interaction. `SidebarCard` provides the card used by the settings accordion and the Fights panel.

The renderer depends on the local client through `SetupActions`. `PanelParts` owns the layout and tooltip
helpers used by both sidebars. The shared views can compile without either plugin entry point or the sidebar.
`TargetSearch` evaluates one style from a fresh optimizer. Each client owns its eligibility rules, cache,
progress reporting and ranking across tabs. `BoostAccess` applies those rules to levels and displayed potions.

## Dependency directions

Each package may depend only on the packages and root classes named in its row:

| Package  | May use                                                                                        |
|----------|------------------------------------------------------------------------------------------------|
| data     | nothing else in the plugin                                                                     |
| calc     | data                                                                                           |
| account  | calc, data, root `Options`                                                                     |
| live     | calc, data, root `Options`                                                                     |
| supplies | account, calc, data, root `SearchResults`                                                      |
| bank     | account, supplies, calc, data                                                                  |
| search   | account, live, supplies, calc, data, `ui.Sidebar`, root `Options`, `Assumptions`, `ConfigSettings`, `SearchResults` |
| ui       | account, supplies, calc, data, any root class                                                  |
| root     | everything                                                                                     |

`LayeringTest` enforces this table. It reads every import and fully-qualified name in `src/main` and fails
with the file and the reference that breaks it, and it fails for a package that has no row. A new arrow should
be rare and deliberate: change the table in the test and here in the same commit.

## Where a new thing goes

- **An item rule or data table.** Prefer data over code: add it to a bundled JSON file in
  `src/main/resources/com/bestgearsetup/` (a name list in `name-lists.json`, a special attack in
  `special-attacks.json`) and read it from `data`. Item prices, ownership and budget rules belong in `data`
  as well, so `calc` can use them.
- **A calculator mechanic.** A class in `calc`, implemented from the game's rules and Wiki pages, not the
  reference calculator's code. Record it and its source in [COMBAT_AUDIT.md](COMBAT_AUDIT.md) and run
  `python tools/reference_similarity.py` (see [CONTRIBUTING.md](../CONTRIBUTING.md)).
- **An account fact.** `account`, read on the client thread and remembered in the RuneScape profile. The search
  receives it through the account snapshot the plugin takes before each search.
- **A panel feature.** `ui`. A new setting is a `@ConfigItem` on `Options` (usually `hidden = true`, edited in
  the plugin's own panels) with its getter added to `ConfigSettings`; `AssumptionsTest` fails until it is.
- **A search option.** The setting as above, then `SearchRunner` turns it into `Limits` or the fight
  `Context`. If it changes what a style tab's optimizer reads, it must be part of `SearchInputs`, or a cached
  tab would be reused wrongly.

## Tests

Tests are under `src/test/java/com/bestgearsetup` and mostly mirror the main packages, so a test can reach
package-private code in its own package; tests that drive the whole plugin stay in the root package. Tests in
another package use a public `*Internals` helper that sits in the package it reads: `ui/PanelInternals` (panel fields), `account/AccountInternals` (owned-item state) and
`calc/CalcInternals` (package-private calculator rules). Shared builders are `calc/TestData`,
`calc/TestFactories`, `calc/Optimizers` and `ConfigItemsForTests`.

Two test packages have no main counterpart:

- **parity**: `NameRulesParityTest`, `MonsterIdsParityTest` and `SpecialAttackParityTest` compare the
  JSON-driven rules with the original hand-written ones, kept as `Legacy*` classes, over every bundled item
  and monster. A deliberate data change updates the matching `Legacy*` rule in the same commit.
- **bench**: `SingleSearchBench` times a single search for every catalogue boss and class. It is skipped unless
  `-Dbgs.bench.out=<file.csv>` names its output; its class comment lists the other `-Dbgs.bench.*` options.

The main test classes by feature:

- **Calculator:** `CalcTest`, `HitChanceTest`, `CombatMechanicsTest`, `CombatEdgeCasesTest`, `MitigationTest`,
  `ScalingTest`, `SpecialsTest`, `SpecialAttackTest`, `ThrallTest`, `StatusEffectsTest`, `DragonfireTest`.
- **Reference checks:** `ReferenceParityTest`, `PoweredStaffParityTest`, `EncounterNotesParityTest`.
- **Optimizer:** `OptimizerTest`, `OptimizerConstraintsTest`, `OptimizerOracleTest`, `CandidateSearchTest`,
  `GearPruningTest`, `CheapestTieTest`, `WholeFightTest`, `WildernessRiskTest`.
- **Searches:** `SearchInputsTest`, `SearchInvalidationTest`, `QueuedRerunTest`, `search/SearchCacheTest`,
  `search/SearchProgressTest`.
- **Game data:** `WikiDataTest`, `GameDataLoaderTest`, `NamesTest`, `EquipmentRequirementsTest`,
  `ItemCostsTest`, `ShopStockTest`.
- **Account and ownership:** `OwnedItemsTest`, `UnlocksTest`, `AccountFactsTest`, `StoredItemsBridgeTest`,
  `OwnershipRulesTest`, `UseMyGpTest`, `NoGeSettingTest`.
- **Live fight:** `LiveSpecsTest`, `LiveRaidTest`, `ActiveEncounterTest`.
- **Supplies:** `SuppliesTest`, `RunesTest`, `GodWarsProtectionTest`.
- **Bank and overlays:** `BankViewTest`, `BankHighlightTest`.
- **Panel:** `ResultViewTest`, `SidebarLayoutTest`, `SettingsPanelTest`, `LockSearchTest`, `FightsNoticeTest`, `MonsterSearchTest`,
  `HoverTextLengthTest`, `ThemeTest`, `ExtensionHostTest`.
- **Settings:** `AssumptionsTest`, `SettingsMetadataTest`, `PreferenceMigrationTest`.
- **Repository checks:** `LayeringTest`, `DistributionNoticesTest`.

## Code size

The Plugin Hub's automatic review only covers plugins below a size limit on `src/main` code; comments,
resources and tests don't count. [CONTRIBUTING.md](../CONTRIBUTING.md) gives the limit and the import style
that goes with it. This is one more reason to put data in bundled JSON rather than code.
