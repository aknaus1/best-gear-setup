# Combat calculations

This page explains how the calculator handles each sustained-attack mechanic, where the formulas come from
and how they're tested. It **doesn't claim that every OSRS mechanic, phase, item state or encounter
rotation is implemented**. The gaps, and what it would take to close them, are listed at the end.

See the [boss audit](boss-audit.md) for versions that skip this calculator and the
[skilling plan](mechanics.md#skilling-and-encounter-specific-results) for Zalcano.

For the [exposed Core](https://oldschool.runescape.wiki/w/Core), use the Warden's scaled HP but the
Core's footprint. The game cache gives NPCs 11770 and 11771 size 1 and the Warden bodies 11755
and 11758 size 5. A [scythe](https://oldschool.runescape.wiki/w/Scythe_of_Vitur) gets one hit on
the Core. The scaling step changes only the combat copy of the core-ejected form.

[Shellbane gryphon](https://oldschool.runescape.wiki/w/Shellbane_gryphon/Strategies) setups, including
the [quest fight](https://oldschool.runescape.wiki/w/Shellbane_gryphon_%28Troubled_Tortugans%29), plan for
the knockback counter. The optimizer requires a Tortugan shield in the cape slot and at least 40,000 g
equipped, including during planned special attacks. Inventory items and loaded darts do not count.
This is a planning constraint. It does not model the counterattack or guarantee protection without player
input. The Featherweight Fighter achievement deliberately calls for a lighter setup and is outside this search.

The game cache supplies signed equipment weights. Run `tools/cache/WeightDump.java` after refreshing
the equipment snapshot. `SlayerEquipmentTest` checks the exact threshold, slot and budget constraints,
weight-only gear, ranged cape conflicts and what-if swaps.

The [amulet of rancour](https://oldschool.runescape.wiki/w/Amulet_of_rancour) and its recolour both
require 90 Hitpoints. The [Avernic defender](https://oldschool.runescape.wiki/w/Avernic_defender)
and its Ghommal variants require 70 Attack and Defence. [Ghommal's hilt](https://oldschool.runescape.wiki/w/Ghommal%27s_hilt)
5 and 6 permit the corresponding decoration in unrestricted Best in slot. The [dragon hunter crossbow (b)](https://oldschool.runescape.wiki/w/Dragon_hunter_crossbow_%28b%29)
and light and dark [infinity robes](https://oldschool.runescape.wiki/w/Infinity_robes) also inherit
the requirements of their plain versions. The other reviewed kit IDs
require ownership even for a Best in slot comparison. These rules affect eligibility only.

The Java formatting and import cleanup preserves the existing formulas and evaluation order.
The compiled calculator classes matched the previous implementation after ignoring debug information
and constant pool order.

The single-target scaling and dragonfire text in `encounter-notes.json` comes from the existing
`SearchNotes` messages. The formulas, format arguments and conditions are unchanged.

## Search and damage calculation cleanup

The search now reuses the starting gear map for each option group. Each recursive step removes only
the entries it added, including on cancellation. A copy of the pre-fill outfit is needed only when
planning special attacks. The damage and raid scaling changes reuse intermediate values from the
existing implementation. Chambers keeps levels of one unchanged and still truncates at each step.

For each weapon, the optimizer groups contenders with the branches that produced them. The leading
weapons still refine alternatives, with the same score threshold and cost tie-break. The calculator
reuses intermediate results and computes claw splits directly. The source for these changes is the
previous implementation in this repository. No game rules or multiplier order changed.

## Target evaluation

Both plugins use the same style-to-class mapping, per-tab optimizer construction, prayer ranking and boost
selection. These operations come from the previous single-target search and Fights' engine adapter. Their
combat formulas and ordering are unchanged. Fights supplies its own raid, inventory and unlock predicates.

## Search notes

`SearchNotes` collects the existing descriptions from `Scaling`, `Dragonfire` and `EncounterPhases`.
The calculations and their sources are unchanged. The single-target search adds the descriptions
after applying the same scaling, protection and phase rules as before.

## Search efficiency

The exact search builds optimistic equipment only for a bounded search. Only the lead totals from
`Optimizer.totals` use the remaining slots' minimum and maximum bonuses. The total Wilderness cap uses
the same sorted, deduplicated risk values as the expensive-item check. These are internal changes to
`Optimizer` and `Access` with no change to combat formulas, item values or defaults. The search oracle
and `WildernessRiskTest` exercise these rules.

Search profiles showed repeated bonus scans in `GroupSearch.openBound` and duplicate scoring in
`Optimizer.special`. Each option group now reuses bounds only for its own unchanged slot pools and
bonus totals. An unbudgeted search that filled at least one slot already filtered its final partials
by those totals. Special attacks reuse the eligible styles for the same class and weapon and keep the
ammunition winner as the starting score for off-hand comparisons. `KillSpecialsTest` checks that a
later, weaker ammunition choice leaves the winner intact. Outfit hashes use slot item IDs while equality
still checks the full gear, as exercised by `CombatMechanicsTest`. The Deadman name check in
`Mitigation.lower` now checks the prefix first. All rules and formulas come from the existing engine.

The budget search reuses the existing price and bonus ordering in Optimizer.loadouts. Each slot
starts with the cheapest partial setup. It can afford every choice a later partial can afford.
When bonuses add independently, a cheaper or equally priced item that matches or beats another's
totals still does so on every later partial. The search keeps the existing tie order, including
spare bonuses. It skips this shortcut for relative attack bonuses and Wilderness risk because they
depend on other slots. A fixed setup or special switch that already exceeds the budget cannot be
made cheaper by adding gear. These changes follow the existing optimizer rules. CandidateSearchTest
checks a purchase at the exact budget in both item orders, and OptimizerOracleTest compares results
with exhaustive searches.

StatusEffects.Fight uses the existing timer model described below. At whole-tick attack speeds,
the integer elapsed time for each attack is constant within a tick. The kill-time search reuses
that effect damage for consecutive probes in the same tick, still evaluating direct damage at
each probe. Fractional speeds keep separate evaluations. The burn cap is constant for the fight.
Without burns the loop can stop once neither poison nor venom exceeds the existing probability
cutoff. StatusEffectsTest checks both sides of the lethal instant at whole and fractional speeds.

Special attack scores now use Outfit snapshots directly. Item IDs determine the hash and full
equality distinguishes bonuses, styles, spells and loaded ammunition. CombatMechanicsTest checks
collisions and changes to a trial outfit. Calc and SpecialDamage attach details when constructing
the damage result. Access skips variant lookups for an already owned item, while ammunition
shortfalls still count all equivalent stacks. These use existing engine rules and catalogue data.

## Evidence

Monsters, equipment, spells, prayers and potions come from bundled Wiki snapshots
(`wiki-monsters.json.gz`, 3,194 variants; `wiki-gamedata.json.gz`, 641 weapons and 1,314 other slot
entries, 48 spells). The plugin makes no network requests. Wear requirements combine cache parameters,
Wiki item text and the reviewed rules, and the live client cache can only raise them; see
[the bundled data notes](equipment-requirements.md). Sources and licences are listed in
[the source notices](../THIRD_PARTY_NOTICES.md).

Some encounter rules also recognise variant names from before the Wiki snapshot (such as
"(100% accuracy)" or "(unshielded)" variants). These are harmless aliases: the Wiki variants and the
Boss phase option select the same states.

The main formula reference is the
[OSRS Wiki calculator at revision 89c3e25](https://github.com/weirdgloop/osrs-dps-calc/tree/89c3e25b344aea90d0189746e4b5f73dde0f0383),
especially `PlayerVsNPCCalc.ts`, `BaseCalc.ts`, `dists/bolts.ts` and the scaling modules. Access to
historical equipment was also checked against the
[Raging Echoes equipment list](https://oldschool.runescape.wiki/w/Raging_Echoes_League/Guide/Magic)
and [Drygore blowpipe](https://oldschool.runescape.wiki/w/Drygore_blowpipe).
Matching another calculator is good evidence, but it isn't independent proof from the game itself.
The [source-provenance review](source-provenance.md) records the manual comparison with the GPL
reference, the retained reference-derived mechanics, and the limits of that comparison.

## Calculation order

For ordinary weapons, the model uses the weapon's speed, attack styles, equipment bonuses, requirements
and compatible ammunition. Attack and strength use your boosted visible levels, prayer, stance and the
effective-level constants. Ranged defence picks light, standard or heavy, or the salamander average.
Magic normally uses the monster's Magic level, with the known Defence-based exceptions handled
separately.

The key distinction is between changing the maximum of a roll and changing each hitsplat after it's
rolled. Values are rounded down at every stage where the game does so:

0. Scale raid targets (CoX, ToB, then ToA, as in the reference), attach the selected
   boss phase, apply health-dependent stats (Vardorvis), then pre-fight drains.
1. Build effective levels, summed applicable equipment bonuses, and base rolls.
   Prayer and magic damage percentages are applied in whole-number steps
   (level × (100 + percent) / 100; base × (1000 + tenths of a percent) / 1000),
   so a product that is exactly a whole number, such as 100 under a 15% prayer,
   is never floored one short of it.
2. Apply equipment, task, monster-family, spell, and elemental maximum/accuracy
   effects in their documented order. Salve, slayer equipment, and avarice use
   their applicable mutually exclusive branches.
3. Construct each weapon's accuracy and damage distribution, including conditional
   second hits, bounded rolls, and equipment procs.
4. Apply per-roll equipment transformations. A **successful zero becomes one**
   after player-side effects. A miss remains a miss unless an explicit encounter
   rule changes it. Twinflame's secondary hit can remain zero.
5. Apply the monster's division, random cap/reroll, and flat armour **to each
   hitsplat**, then average. Negative armour increases successful damage without
   granting extra damage to ordinary misses.
6. Divide expected attack damage by the mean attack interval. Add compatible
   thrall damage afterward, once on the primary target.
7. When the attack depends on the target's remaining HP, integrate kill time
   `∫ dHP / DPS(HP)` from the selected HP to zero and report that HP divided by the
   time. Breakpoints split the integral (ruby's cap at 500 HP, the Sun keris at a
   quarter of maximum HP); three Gauss–Legendre points per segment evaluate the
   exact per-HP calculation. This is the fluid kill time without overkill.

This avoids mistakes such as multiplying a mean that's already been rounded, capping the total of a
scythe's three hits, or treating two linked hits as if they were independent.

## Weapons and equipment

| Case | How it's calculated |
| --- | --- |
| Ordinary melee weapons, tools, shields, decorative weapons and unarmed styles | Use actual style, speed, accuracy/strength stats and requirements. Bulwark's block stance is not an attack. Non-offensive items can contribute defence/prayer through the existing fill rules. |
| Void and elite void | Effective-level bonuses remain before roll calculation. Elite ranged strength and elite Magic damage use their respective branches. The optimizer wears a set whole or treats its pieces as plain gear. |
| Slayer helmets/black masks, salve variants and avarice | Preserve exclusions and style-specific eligibility. Atlatl and Hunter's spear damage accept melee task/salve eligibility while accuracy still requires ranged eligibility. Avarice applies to revenants: 24/20 melee/ranged and +20% Magic, or 27/20 and +35% with the optional Forinthry Surge. |
| Obsidian and berserker necklace | Armour adds one tenth of the **base** max, after applicable task/salve effects. Necklace multiplies each rolled melee hit by 6/5; it does not simply create a larger uniform roll. |
| Inquisitor | Crush bonus weights are helm 1, body 2, legs 2, each over 200; so partial sets get a partial bonus. Full set is 2.5%. |
| The Fractured Archive rewards (release-day Wiki, 2026-10-20) | Bonuses and wear levels come from the game cache (Zorya's tome's +2 prayer is on the charged version, not the uncharged one as the infobox had it). Zorya's tome is a powered staff whose max hit is floor(Magic / 3) - 9, so 24 at 99 (its Wiki page, 2026-11-07); [Zorya's flow](https://oldschool.runescape.wiki/w/Zorya%27s_tome) costs 50%, scales attack roll by 5/2 and max hit after bonuses by 8/5. A successful opener grants three independent shots with the same bonuses at two ticks each ([rewards blog](https://oldschool.runescape.wiki/w/Update:The_Fractured_Archive_-_Rewards_Poll_Blog)). With accuracy p, expected damage is the mitigated single-shot mean including misses times (1 + 3p), over 3 + 6p ticks. The planner spends each burst before activating again, avoiding overlap, and assumes all shots can target the same form. Max is the four-shot total. The Obligator (Wiki style table: Thrust accurate and aggressive, Smash aggressive, all crush) attacks at 5 ticks with Thrust and 3 with Smash (page text and launch post; `Weapons.attackSpeed`). Thrust keeps the highest of 2 damage rolls, plus one for each of the target's stab and slash defence bonuses above its crush defence, so 4 on a target weakest to crush (rewards poll blog 2026-07-30; the first proposal says the highest hit is kept), averaged exactly over the uniform roll from the best roll's distribution, ((h + 1) / (max + 1))^rolls (`HitDamage.bestOf`; its one token-window flag in `reference_similarity.py`, against the reference's hit transformers, is shared vocabulary, not shared logic). Its chain adds 20% damage on a 2x2 target and 40% on 3x3 or larger (poll blog; size split confirmed by the maintainer). Accuracy is one ordinary roll. Line hits on up to three smaller targets are not modelled. Checked against the blog's balance: Thrust beats the Scythe by a wide margin on large crush-weak targets (Xarth, Bork) and loses on neutral and slash-weak ones. The Ascension crossbows (range 6) fire only ascension bolts, whose diamond and onyx (e) tips use the ordinary enchanted-bolt effects (they are made with the ordinary enchant spells, Wiki); the tome's range is 7 (both from their infoboxes). The Rondache's flat armour and mitigation-charged special are defensive and not modelled. |
| Crystal bows and armour | Weighted accuracy/damage bonuses apply to ordinary crystal bow/Bow of faerdhinen. Gauntlet bow tiers do not receive ordinary crystal-armour bonuses. |
| Dizana's quiver | Charged quiver, blessed quiver or Dizana's max cape: +10 ranged accuracy and +1 ranged strength only when the weapon fires the equipped arrows or bolts (reference `Equipment.ts`). The Wiki lists the bonus separately from the base stats. |
| Dragon hunter weapons | Lance, crossbow and wand bonuses are style-specific. Crossbow's task and dragon damage bonuses are additive. Wand bonuses also apply when melee bashing. |
| Demonbane weapons | Arclight/emberlight, silverlight/darklight, burning claws and scorching bow use the monster's vulnerability, including Duke, Yama, Void flare and Ice Demon exceptions. [Demonbane vulnerability](https://oldschool.runescape.wiki/w/Demon_(attribute)#Demonbane_vulnerability) is 25% on [Dreadnoth](https://oldschool.runescape.wiki/w/Dreadnoth_the_Jellied), 80% on Xarth and Ocellus (demon-tagged phases 1 and 3). Apply the product of the two percentages to the roll before truncating. Emberlight gains 17.5% on Dreadnoth. The scorching bow's 7.5% stacks additively with task damage. [Mark of Darkness](https://oldschool.runescape.wiki/w/Mark_of_Darkness) applies the scaled bonus to each damage roll after gear. |
| Keris family | Kalphite damage uses 133/100, or the amascut variant's 115/100. Breaching adds accuracy. The 1/51 triple roll is averaged before encounter caps. Sun accuracy depends on ToA and the target's health threshold. Inside/outside ToA variants are filtered by encounter. |
| Twisted bow | Clamp the appropriate Magic input and multipliers; apply task damage **before** bow scaling. P2 Wardens apply its accuracy scaling twice before deriving bounded damage. |
| Fang | Stab alone receives the accuracy reroll. Inside ToA, reroll both ordinary accuracy checks; elsewhere, reroll attack against the same defence roll. Bounded 15–85% damage remains on other styles. |
| Scythe | One, two or three independently accurate hits according to target size, each with its own maximum and encounter transformation. Spare AoE hits remain subject to the existing geometry assumptions. |
| Torag's hammers, sulphur blades, glacial temotli, earthbound tecpatl | Split the maximum into floor(max/2) and the remainder, with independent accuracy and per-splat mitigation. |
| Dual macuahuitl | Second attack is conditional on the first accuracy success: its unconditional success probability is accuracy squared. Each splat receives armour/caps separately. |
| Blood Moon | Complete set shortens the mean interval by `accuracy/3 + 2*accuracy^2/9`. Display and DPS use the mean interval; thrall DPS is unaffected by that speed change. |
| Dharok | Complete set transforms every rolled hit by `(10000 + (baseHP-currentHP)*baseHP)/10000`. Uses an explicit health snapshot; defaults to full HP. |
| Verac | Complete set mixes ordinary damage with a 25% guaranteed-accuracy 1..max+1 roll, followed by NPC mitigation. This also adjusts reported accuracy. |
| Hunter's spear | Like the eclipse atlatl, damage uses visible Strength, melee strength bonus and the melee slayer/salve branches; accuracy stays ranged. Candidate pruning keeps melee-strength items for ranged searches when the spear is usable. It stays on the Ranged tab. |
| Ahrim/Karil with amulet of the damned | Ahrim has a 25% per-hit 13/10 damage branch. Karil has a 25% secondary splat at half the first rolled damage. The optimizer wears each set with its necklace whole. |
| Guthan, defensive Barrows passives, resource-saving gear and healing jewellery | Their healing, stat restoration, resource saving or defensive benefits don't directly add sustained damage, so they get no made-up DPS multiplier. Benefits to rotations or downtime are outside this model. |
| Bulwark | Defence-derived strength is included, and defensive equipment stats participate in candidate ranking for that weapon. |
| Colossal blade, leaf-bladed battleaxe, barronite mace, granite hammer | Size bonus capped at +10, leafy damage modifier, and distinct golem bonuses apply in the correct family contexts. |
| Gadderhammer | Shade damage mixes the normal 5/4 modifier with the 5% double-damage branch before NPC mitigation. |
| Rat bone weapons | Rat-only legality and the +10 damage bonus are enforced. Scurry rat adds have their separate one-hit rule and rat-weapon speed. |
| Soulreaper | Explicit 0–5 stack snapshot adds boosted Strength separately from prayer; stack buildup and lost HP are not simulated. |
| Wilderness revenant weapons | Charged weapon bonuses apply only when the Wilderness option is selected. Uncharged ranged variants cannot produce a normal ranged attack. |
| Vampyrebane, silver and Efaritay | Tier legality, flail/sickle/stake/rod/sunspear rolled damage, silver accuracy, silver cap and Efaritay reduction branches are shared between scoring and filtering. Degraded/name-suffixed variants are recognized. |
| Dark bow and Tonalztics | Dark bow has two independent full rolls. Tonalztics uses a 3/4 maximum and the charged multi-hit branch. Ordinary special-attack damage remains excluded. |
| Seeking broad arrows | Successful hits deal at least 3 before encounter mitigation (as in the reference); misses are unchanged. |
| Ogre bows and holy water | Ogre bow damage uses visible Ranged +10 and ammunition strength, ignoring normal gear/prayer damage boosts. Holy water is demon-only with its own level/strength formula and Nezikchened bonus. |
| Salamanders | All three attack styles are available with tar. Magic uses the built-in salamander formula; ranged uses tar and mixed ranged defence. Range is one tile for every style. Melee is the aviansie exception. |
| Enchanted bolts | Opal/pearl include damage on misses; diamond/ruby can replace misses with accurate effects; dragonstone/onyx require success and obey their immunities. Zaryte strengths and Kandarin hard diary probabilities apply. Sapphire/jade/emerald status effects and poison are not direct-hit DPS additions here. |
| Ruby bolts | Use current target HP, player HP >=10, normal/Zaryte caps, and 300 effective HP for the [Gemstone Crab](https://oldschool.runescape.wiki/w/Gemstone_Crab) alone (60 damage, 66 with Zaryte). Ruby replacement bypasses Corp halving but still receives later encounter caps such as Zulrah's reroll. Ranking uses the whole-fight integral from full target HP; the displayed max hit and accuracy are the starting state. |
| Venator, chinchompas, Hallowfell and Ancient AoE | Existing target-count/reach rules remain; accurate-zero and per-splat changes also apply to secondary damage. The chosen distance controls reach and [fuse accuracy](https://oldschool.runescape.wiki/w/Chinchompa_(weapon)). [Chinchompas](https://oldschool.runescape.wiki/w/Chinchompa) share the primary accuracy roll and remove Salve and Avarice from secondary max hits. [Salve](https://oldschool.runescape.wiki/w/Salve_amulet(i)) stays active for all melee hits, but only the primary [barrage](https://oldschool.runescape.wiki/w/Ice_Barrage) or burst roll. We assume an eligible imbued Slayer helmet applies to secondary spells when Salve is worn. The combined case is unverified in game. Mixed groups and actual geometry are not simulated. |
| Historical Leagues and custom items | Past Echo rewards are left out of ordinary searches even when they have real cache IDs. Custom, unranked and Fractured Archive entries stay excluded. Supported DMM variants that are listed separately keep their category. This stops the plugin recommending items you can't get just because their stats look good. |
| Gauntlet gear and Dawnbringer | Retained in the data loader, then filtered by encounter. Gauntlet targets accept their activity's gear, and that gear is excluded elsewhere. Dawnbringer is restricted to the supported Verzik P1 context. |
| Ammunition recovery (*Require Ava's / quiver*) | Every ranged attack whose ammunition an Ava's device recovers (ammo-slot arrows, bolts, javelins and atlatl darts; blowpipe darts; thrown darts, knives, thrownaxes, toktz-xil-ul and blisterwood stakes) must wear an Ava's device, assembler cape, Dizana's quiver or Dizana's max cape, following the Wiki's Ava's device and quiver pages. Bolt racks, chinchompas, holy water, salamander tar and weapons without ammunition are exempt, as are special-attack switches, which keep the worn cape. The rule applies only when one of those capes is available to the search (by ownership, carried items or budget for the mode), not excluded, wearable and allowed by the cape lock; otherwise ranged setups are searched as if it were off. No DPS formula changes: it only constrains the cape slot. |
| Locks on unowned items | In *Owned items only* and *Inventory + equipped only*, an item locked into its slot is worn even when it isn't held, and keeps its purchase price in the result's cost. *Owned + budget* still requires a locked item to be owned or affordable. No DPS formula changes. |
| No GE (shop items only) | *No GE* needs the Field Guide plugin, which says what shops sell this account: each shop's and row's quest, skill and diary requirements checked against the account, and the cheapest price it qualifies for (diary and quest discounts included). Without Field Guide on, the setting is hidden and searches buy as if it were off. With it, *Owned + budget* buys only those items, at that price; an item sold only for another currency (Tokkul, Castle Wars tickets, points) costs 0 against the budget. A catalog entry is stocked when its own ID or a catalogued variant is. Owned items are unchanged, and the expensive-item limit and total risk cap value every item at its Grand Exchange price, as a death loses it to the killer, whatever the shop charged. *Best in slot* picks only stocked items, in any currency. Held-only modes are unchanged, and earned gear (diary rewards, earned upgrades) still needs owning. No DPS formula changes. |
| Tradeable only | A *Best in slot* option that keeps the gear the player owns plus what the budget search could buy: tradeable items and untradeables bought through tradable parts (charged staves, synapse weapons). Earned gear needs owning: diary rewards, earned imbues and upgrades, Bounty Hunter (bh) upgrades, mutagen helms, coloured dragon hunter crossbows, Gauntlet crystal armour, raid and Bounty Hunter ornaments (`earned upgrades` and `earned item ids`), and untradeable ornament copies of earned gear such as dragon defender (t), which RuneLite maps to its kit alone. An earned upgrade is bought when the player owns its earned base and every other part has a price, in *Owned + budget* too: the Avernic hilt for a dragon defender, a hydra tail and dragonbone necklace for a bonecrusher, the kit for a dragon defender (t) (`earned upgrade bases`, reviewed rows whose RuneLite price counts only the parts to buy; a trimmed or locked dragon defender counts as the base). Other earned cosmetics, such as a black Slayer helmet, still need owning, as does emberlight (its Arclight also needs untradeable ancient shards). Earned bases join the search's tracked ownership, so gaining one searches again. Boosts follow the same rule: both hearts trade on the GE, so *Owned + budget* and *Tradeable only* may assume one without owning it. With No GE active it is hidden and ignored. The style tabs compare with plain Best in slot. No DPS formula changes. |
| Wilderness total risk (*Max total risk*) | With *Limit expensive items* on, an optional cap on the GP lost on death: the value plus PvP repair fee of each different worn or spec item, skipping the *Expensive items allowed* most valuable ones (the items kept on death: 3, 4 with Protect Item, 0 skulled). It applies with the per-item rule; an unknown value counts as the most valuable, so it must be kept. Items are ranked by value plus repair fee, where the game ranks kept items by item value alone (Wiki: Items Kept on Death), so a broken untradeable can rank higher here than in game. 0 (the default) is off. No DPS formula changes. |

The optimizer keeps equipment with special effects that ordinary stat pruning would throw away, and
wears sets that work together whole (`optimizer sets` in `name-lists.json`). Stat pruning only drops an item
when another is at least as good in every damage bonus, no dearer and no riskier under the Wilderness limits
(no higher value plus repair fee under a total risk cap; against Huey's tail and the araxytes, where a lower other attack bonus can be worth more, also no higher in
any other attack bonus). Each weapon is then solved exactly (`Optimizer.exactWeapon`): every way to fill the
effect slots (one kind of effect item per slot, or plain gear) and every whole set is tried, and the plain
slots are filled by a dynamic programme over the bonus totals the stance or spell reads (attack bonus,
strength, the bulwark's defences, and the attack bonus's lead over the others where the target compares
them), cost under a budget, and the items kept and value lost on death (each item tried both ways under a total risk
cap, the loss ignored once the slots left can't break it), scoring each surviving total with its best allowed stance or
spell, since some only win together. A special item is effect gear only when its effect could apply with that
weapon, option, ammunition and target (Dharok's armour with the greataxe, a slayer helmet on task, a salve
amulet against undead, imbued for Ranged and Magic, inquisitor's on crush, virtus on Ancients, a tome or
elemental amulet with its element; unrecognised effects count as applying); elsewhere it is judged on its
bonuses like any other item. A branch is skipped only when an upper bound (the gear's best bonuses scored as
if the effect always applied) can't come within 3% of the best found. Without a budget, cost only breaks
ties: each found setup then swaps in, slot by slot, the cheapest item keeping its score. No DPS formula
changes. The kill's specials are added after the search; the ten best weapons also finish up to three
alternatives within 3% of their best, the best gear's other stances or spells and the trades their special
favours, so a setup that is only best with its specials can still be missed. Once a setup is found, each
worn piece is taken off again if its ordinary rates, calc-mode figure and the hits of the kill's spec
weapons are unchanged (relative 1e-6) without it, so strength short of the next max-hit floor isn't worn or
bought; the weapon, fired ammunition, locks, fill-mode pieces and lightbearer behind a spec plan are exempt.
This follows from the game's floored max-hit and attack-roll formulas (Wiki: Maximum melee hit, Successful
hit), not the reference calculator. Compared with an exhaustive search (`OptimizerOracleTest`), the ordinary
attacks' best matches the optimum in all 6,000 generated small banks and in 6,000 banks against the
bonus-lead targets (Huey's tail, acidic araxyte). Over 1,872 benchmark single searches (`SingleSearchBench`: every catalogue boss, each class,
a 10m budget and best in slot, with the kill's specials) it found a better setup than the local search it replaced
in 280 and none worse, in 354 s instead of 845 s. The exact search needs the score never to fall as a bonus
rises, so the kill time with damage over time halves the same intervals for every setup (see below).

## Special attacks

| Case | How it's calculated |
| --- | --- |
| Scoring | A kill's spec plan scores each candidate weapon's special attack with the special-attack modifiers; weapons without a damaging special are not candidates. Whole-fight HP integration is off for a spec, which is one hit at the selected HP. |
| Accuracy and max hit | Reference spec multipliers are applied at the reference positions: melee after inquisitor (godswords ×2 accuracy and ×1.1 damage before the per-sword multiplier, each truncated), ranged before the Royal Titans ×6, Magic before the elemental weakness bonus (Eye of Ayak's ×1.3 at base damage). |
| Defence style | Specs roll against their fixed style regardless of stance (dragon dagger/claws/halberds/godswords slash, arclight/emberlight/dragon sword stab, dragon mace/kisten crush, Voidwaker/Saradomin's blessed sword Magic with the Magic level). |
| Hit structures | Dragon claws (4-roll cascade, 1+1 on total failure) and burning claws (3-roll cascade with the reference burn table), dragon dagger/knife/rosewood ×2, abyssal dagger (second hit lands with the first), Crimson kisten (4 accuracy rolls widening one hit), halberds (second hit at ¾ attack roll on size > 1), Saradomin sword (+1–16 magic hit), granite hammer (+5 even on misses), Sunspear (70% hit), dark bow (two arrows, min 5/8 even on misses, cap 48), magic shortbow (two arrows), Webweaver (four hits at 40%), Tonalztics (second throw after the first throw's Defence reduction), Blood Moon dual macuahuitl (raised minimum, conditional second hit, attack-speed proc). Each hitsplat is mitigated separately; inaccurate damage splats skip flat armour. |
| Guaranteed and fixed | Voidwaker (50–150%, mitigated as Magic), magic longbow/comp bow/Seercull (ammunition-only max, always accurate), Dawnbringer (75–150), accursed sceptre and nightmare staves (built-in spell even when autocasting). |
| Bolts and burns | The Zaryte crossbow spec guarantees the bolt effect on accurate hits while misses keep their usual chance. Burning claws, Arkan blade and scorching bow burns are added unless the target is burn-immune. |
| Wiki-page specials | Specials the reference leaves out follow their Wiki pages: Armadyl crossbow ×2 accuracy, abyssal tentacle an ordinary hit (no accuracy bonus on its Wiki page), ursine chainmace ×2 accuracy vs slash, rune claws +10% damage and +1 tick, Dinh's bulwark ×1.2 accuracy vs crush, Statius's warhammer 25–125%, Vesta's longsword 20–120%, Morrigan's throwing axe ×1.5 accuracy and 50–150%, Morrigan's javelin ×1.5 accuracy. Side effects (binds, bleeds, drains, Vesta's quarter-Defence roll, ACB's bolt chance) are not scored. |

## Poison, venom, burns and freezing

Sources: OSRS Wiki [Poison](https://oldschool.runescape.wiki/w/Poison), [Venom](https://oldschool.runescape.wiki/w/Venom),
[Burn](https://oldschool.runescape.wiki/w/Burn), [Serpentine helm](https://oldschool.runescape.wiki/w/Serpentine_helm),
[Emerald bolts (e)](https://oldschool.runescape.wiki/w/Emerald_bolts_(e)), [Smoke spells](https://oldschool.runescape.wiki/w/Smoke_spells),
[Ice spells](https://oldschool.runescape.wiki/w/Ice_spells) and the `infobox_monster` bucket. The Wiki DPS calculator
that the direct-damage formulas follow doesn't model poison or venom.

| Case | How it's calculated |
| --- | --- |
| Poison | Damage floor((S + 4) / 5) every 30 ticks, severity S falling by 1 per hit. Players' poison needs a successful (non-zero) hit: 1/4 melee, 1/8 ranged and smoke spells. Ranged weapon poison is 14 severity lower; emerald bolts and smoke spells are not. A new application resets severity with the same chance as the first. Each hit's expected damage accounts for the chance r = 1 - (1 - q)^(30 / speed) of at least one reset since the previous hit. |
| Poison sources | Weapon poison option (20/25/30 severity) on poisonable daggers, spears, hastae, metal darts/knives/javelins/arrows/bolts; abyssal tentacle (20, 1/4); swamp lizard melee (30, 1/4 assumed); emerald bolts (e) 55% × Kandarin diary, 25 or 27 with the Zaryte; smoke rush/burst 10, blitz/barrage 20, ×1.1 with any ancient sceptre. Neither catalogue lists poisoned copies separately (the Wiki snapshot folds them into the base item), so the option stands in for them. |
| Venom | 6, 8, ... 20 per 30 ticks, never wearing off; venom replaces poison on the shared timer (any earlier poison is ignored). Toxic blowpipe, trident of the swamp, toxic staff of the dead 25% (100% with serpentine helm against NPCs); noxious halberd 33%/50%; serpentine helm alone 1/6 with unpoisoned melee, 1/2 with poisoned weapons, nothing with unpoisoned ranged/magic per the Wiki; emerald bolts do not count as poisoned. Venom-immune but poison-susceptible targets take severity-26 poison instead. |
| Burns | 1 damage per stack every 4 ticks for 10 hits (scorching bow special: 5), at most 5 stacks with extras discarded (expected via a Poisson cap on active stacks). Burns are ranged damage: ranged-immune targets take none and ranged reductions apply. Severity immunity: weak, normal (Cerberus, red Hydra) and strong (Zuk, Moons, Mad Angel, Gemstone Crab...) from the Wiki data plus the reference's Tekton/Dusk/crystal/cyclops list. Eclipse set burns are strong (20% of successful atlatl hits); burning claws and scorching bow special burns are normal, Arkan blade strong. The scorching bow special fails against non-demons, so it is not scored there. |
| Kill integration | Attacks at 0, speed, 2 × speed...; first application per source is geometric; poison/venom hits follow the target's own 30-tick timer with a uniformly random phase, burns a 4-tick timer. Kill time T solves direct damage per tick × T + expected damage over time by T = target HP (bisection to 1e-3 ticks from a power of two, so every setup halves the same intervals and more damage never gives a longer kill); the reported DPS is HP / T. Targets with unknown or infinite HP use the steady-state rate. Only the primary target is poisoned; AoE secondaries are not credited. |
| Immunities | Monster `immune_poison`/`immune_venom` flags are unreliable (Akkha, Alchemical Hydra and the Dagannoth Kings would read as susceptible), so a bundled Wiki snapshot (4,254 NPC ids, 1,651 names) is consulted by NPC id, then base name, combined with the monster's own flags. |
| Ice ancient sceptre | +10% attack roll for ice spells against freezable, unfrozen targets. A landed cast freezes for 8/17/26/35 ticks (with the sceptre's +10%), reduced by partial freeze resistance, then 5 immune ticks; the casts in that window get no bonus, and later casts get it until one lands. Mean accuracy = share × bonus + (1 - share) × normal, share = (1/bonus) / (1/bonus + casts in window). Freezability: Wiki freeze resistance below 100%; without data, non-bosses only. |

## Magic

| Case | How it's calculated |
| --- | --- |
| Elemental strike/bolt/blast/wave/surge | Every element in a tier scales to the highest elemental spell unlocked at the boosted Magic level. Search uses boosted spell eligibility. |
| Elemental weakness | Read `weakness_type` and `weakness`; add weakness-scaled **base** attack roll and **base** spell maximum. Do not multiply all equipment bonuses by the weakness. |
| Powered staffs | Support the verified built-in formulas, their minimums, accurate stance +2, and activity staff fixed maxima. Unknown built-in formulas return no supported Magic score. |
| Tumeken's shadow | Multiply gear accuracy and magic damage by 3, or 4 in ToA. Cap the amplified equipment damage at 100%; prayer damage remains separate. DMM canonicalization also reaches this predicate. |
| Smoke staff, Magic salve, task equipment and Virtus | Smoke's standard-spell bonus and Magic salve damage are additive with equipment damage; task damage applies afterward. Ancient spells receive Virtus's additional per-piece damage. |
| Magic Dart | Level-dependent maximum; enhanced slayer staff on task uses its distinct formula. |
| Chaos gauntlets, elemental amulets, elemental fragments and Charge | Modify base spell damage only for eligible spells. A broken Fractured Archive fragment adds 2 to its element's spells before magic damage and weakness (Wiki "Fragment of burning fire"), read from the account (`TFA_MOTE_*_UNLOCKED`). Charge requires the matching god cape. These are explicit fight assumptions, not always-on bonuses. |
| Charged elemental tomes | Matching standard spells receive the damage bonus. Water's accuracy bonus also requires a charged tome. Empty/uncharged variants do not receive those effects. |
| Sunfire | Eligible fire spells get a minimum floor(max/10) before tome damage. |
| Demonbane and Purging staff | Mark of Darkness changes accuracy and applies per-roll damage, scaled by demon vulnerability; Purging doubles the supported Mark modifiers. |
| Brimstone and Confliction | Mix the 25% reduced-defence branch with normal Magic accuracy. Confliction uses its one-handed formula in both branches. |
| Sanguinesti | Model the current reference's 20% +8 damage branch before accurate-zero/NPC mitigation, distinct from its healing benefit. |
| Ahrim/Twinflame/Harmonised | Ahrim's proc requires its set/necklace. Twinflame's second bolt/blast/wave splat uses 40% of first damage and six ticks. Harmonised standard spells use four ticks. |

## Spell rules and rune estimates

Excluded (blocked) and allowed (forced) spell names are matched after the usual level, spellbook and target gates.
Blocked names win if a name is present in both lists. A nonempty forced list permits only its named
spells; powered staves and salamanders remain eligible because they do not cast a spell. A spell the weapon
can't autocast is still cast by hand (*Manual cast*, same damage and accuracy) unless **Prevent manual
casting** is on; weapons without Magic styles cast by hand only when no Magic weapon is left. Iban Blast, Magic
Dart, Saradomin Strike, Claws of Guthix and Flames of Zamorak need one of their staves wielded (each spell's
OSRS Wiki page), so only those staves cast them (name-lists.json, "staff-bound spells"); the plain Saradomin, Guthix and Zamorak
staves cast their god spell by hand only ("hand-cast god staves"), as those pages say they can't autocast it; and the harmonised
nightmare staff's 4-tick casts apply to autocasting only (its Wiki page), so a hand cast keeps 5 ticks. Of the
spells a weapon can cast, one is left out when a higher tier of the same element (strike, bolt, blast, wave, surge)
or ancient school (rush, burst, blitz, barrage) is castable too: both share every weakness, tome, amulet and sceptre
effect, so only the maximum differs. Tier-only effects keep the weaker spell in: bolts when chaos gauntlets can be
worn, bolt, blast and wave on the twinflame staff (its second hit skips surges), and a burst beside a blitz when
targets are grouped. No DPS formula changes.
Unknown names remain stored so an outdated forced name does not silently permit another spell.

The result's **Runes/kill** and **Support/kill** rows are expected values. For a target with full
hitpoints `HP` and total setup damage per second `D`, time per kill is `T = HP / D`, the same
basis as estimated kills per hour. Attack casts are
`max(0, T - specsPerKill × specSpeedTicks × 0.6) / (ordinaryExpectedSpeedTicks × 0.6)`.
For each attack rune, multiply casts by its per-cast count and `1 - runeSaveChance`. Support
runes are summed as `perCast × T / duration` for each assumed support spell. Staff and tome
supplies are removed from both rows. Rune saving applies only to attack casts. There is no
rounding up to whole casts; these are long-run averages, not inventory requirements.
AoE uses total DPS, so it includes kills across targets. If DPS or target HP is nonpositive,
the rows are absent. Powered staves and salamanders have no attack rune row; the UI notes
that charges are not counted. Combination runes display as their base rune; when selected,
fire may be labelled fire/sunfire. Tome pages, staff charges, prayer points and GP are outside
this estimate.

### Rune quantities

Each quantity below is the OSRS Wiki spell page's ordinary per-cast rune cost, accessed
2026-10-29. The links on each spell are the source for that row. These 48 entries cover
every bundled combat spell; `SpellRunesTest.costPerCastMatchesTheWiki` checks the complete
table and its rune order.

| Spell and source | Runes per cast |
| --- | --- |
| **Standard spellbook** | |
| [wind strike](https://oldschool.runescape.wiki/w/Wind_Strike) | air 1, mind 1 |
| [water strike](https://oldschool.runescape.wiki/w/Water_Strike) | air 1, water 1, mind 1 |
| [earth strike](https://oldschool.runescape.wiki/w/Earth_Strike) | air 1, earth 2, mind 1 |
| [fire strike](https://oldschool.runescape.wiki/w/Fire_Strike) | air 2, fire 3, mind 1 |
| [wind bolt](https://oldschool.runescape.wiki/w/Wind_Bolt) | air 2, chaos 1 |
| [water bolt](https://oldschool.runescape.wiki/w/Water_Bolt) | air 2, water 2, chaos 1 |
| [earth bolt](https://oldschool.runescape.wiki/w/Earth_Bolt) | air 2, earth 3, chaos 1 |
| [fire bolt](https://oldschool.runescape.wiki/w/Fire_Bolt) | air 3, fire 4, chaos 1 |
| [wind blast](https://oldschool.runescape.wiki/w/Wind_Blast) | air 3, death 1 |
| [water blast](https://oldschool.runescape.wiki/w/Water_Blast) | air 3, water 3, death 1 |
| [earth blast](https://oldschool.runescape.wiki/w/Earth_Blast) | air 3, earth 4, death 1 |
| [fire blast](https://oldschool.runescape.wiki/w/Fire_Blast) | air 4, fire 5, death 1 |
| [wind wave](https://oldschool.runescape.wiki/w/Wind_Wave) | air 5, blood 1 |
| [water wave](https://oldschool.runescape.wiki/w/Water_Wave) | air 5, water 7, blood 1 |
| [earth wave](https://oldschool.runescape.wiki/w/Earth_Wave) | air 5, earth 7, blood 1 |
| [fire wave](https://oldschool.runescape.wiki/w/Fire_Wave) | air 5, fire 7, blood 1 |
| [wind surge](https://oldschool.runescape.wiki/w/Wind_Surge) | air 7, wrath 1 |
| [water surge](https://oldschool.runescape.wiki/w/Water_Surge) | air 7, water 10, wrath 1 |
| [earth surge](https://oldschool.runescape.wiki/w/Earth_Surge) | air 7, earth 10, wrath 1 |
| [fire surge](https://oldschool.runescape.wiki/w/Fire_Surge) | air 7, fire 10, wrath 1 |
| [crumble undead](https://oldschool.runescape.wiki/w/Crumble_Undead) | air 2, earth 2, chaos 1 |
| [iban blast](https://oldschool.runescape.wiki/w/Iban_Blast) | fire 5, death 1 |
| [magic dart](https://oldschool.runescape.wiki/w/Magic_Dart) | mind 4, death 1 |
| [saradomin strike](https://oldschool.runescape.wiki/w/Saradomin_Strike) | air 4, fire 2, blood 2 |
| [claws of guthix](https://oldschool.runescape.wiki/w/Claws_Of_Guthix) | air 4, fire 1, blood 2 |
| [flames of zamorak](https://oldschool.runescape.wiki/w/Flames_Of_Zamorak) | air 1, fire 4, blood 2 |
| **Ancient spellbook** | |
| [smoke rush](https://oldschool.runescape.wiki/w/Smoke_Rush) | air 1, fire 1, chaos 2, death 2 |
| [shadow rush](https://oldschool.runescape.wiki/w/Shadow_Rush) | air 1, chaos 2, death 2, soul 1 |
| [blood rush](https://oldschool.runescape.wiki/w/Blood_Rush) | chaos 2, death 2, blood 1 |
| [ice rush](https://oldschool.runescape.wiki/w/Ice_Rush) | water 2, chaos 2, death 2 |
| [smoke burst](https://oldschool.runescape.wiki/w/Smoke_Burst) | air 2, fire 2, chaos 4, death 2 |
| [shadow burst](https://oldschool.runescape.wiki/w/Shadow_Burst) | air 1, chaos 4, death 2, soul 2 |
| [blood burst](https://oldschool.runescape.wiki/w/Blood_Burst) | chaos 4, death 2, blood 2 |
| [ice burst](https://oldschool.runescape.wiki/w/Ice_Burst) | water 4, chaos 4, death 2 |
| [smoke blitz](https://oldschool.runescape.wiki/w/Smoke_Blitz) | air 2, fire 2, death 2, blood 2 |
| [shadow blitz](https://oldschool.runescape.wiki/w/Shadow_Blitz) | air 2, death 2, blood 2, soul 2 |
| [blood blitz](https://oldschool.runescape.wiki/w/Blood_Blitz) | death 2, blood 4 |
| [ice blitz](https://oldschool.runescape.wiki/w/Ice_Blitz) | water 3, death 2, blood 2 |
| [smoke barrage](https://oldschool.runescape.wiki/w/Smoke_Barrage) | air 4, fire 4, death 4, blood 2 |
| [shadow barrage](https://oldschool.runescape.wiki/w/Shadow_Barrage) | air 4, death 4, blood 2, soul 3 |
| [blood barrage](https://oldschool.runescape.wiki/w/Blood_Barrage) | death 4, blood 4, soul 1 |
| [ice barrage](https://oldschool.runescape.wiki/w/Ice_Barrage) | water 6, death 4, blood 2 |
| **Arceuus spellbook** | |
| [ghostly grasp](https://oldschool.runescape.wiki/w/Ghostly_Grasp) | air 4, chaos 1 |
| [skeletal grasp](https://oldschool.runescape.wiki/w/Skeletal_Grasp) | earth 8, death 1 |
| [undead grasp](https://oldschool.runescape.wiki/w/Undead_Grasp) | fire 12, blood 1 |
| [inferior demonbane](https://oldschool.runescape.wiki/w/Inferior_Demonbane) | fire 3, chaos 1 |
| [superior demonbane](https://oldschool.runescape.wiki/w/Superior_Demonbane) | fire 5, soul 1 |
| [dark demonbane](https://oldschool.runescape.wiki/w/Dark_Demonbane) | fire 7, soul 2 |

Support casts use these Wiki pages, accessed 2026-10-29:

| Support spell and source | Runes per cast | Duration |
| --- | --- | --- |
| [Mark of Darkness](https://oldschool.runescape.wiki/w/Mark_of_Darkness) | cosmic 1, soul 1 | `0.6 × 3 × base Magic` seconds; five times longer with a purging staff |
| [Charge](https://oldschool.runescape.wiki/w/Charge) | air 3, fire 3, blood 3 | 420 seconds |
| [Lesser thrall](https://oldschool.runescape.wiki/w/Resurrect_Lesser_Ghost) | air 10, mind 5, cosmic 1 | `0.6 × boosted Magic` seconds |
| [Superior thrall](https://oldschool.runescape.wiki/w/Resurrect_Superior_Ghost) | earth 10, death 5, cosmic 1 | `0.6 × boosted Magic` seconds |
| [Greater thrall](https://oldschool.runescape.wiki/w/Resurrect_Greater_Ghost) | fire 10, blood 5, cosmic 1 | `0.6 × boosted Magic` seconds |

The thrall durations assume the Master Combat Achievements reward is absent. Every thrall
also requires the Book of the dead, which is shown in the bank layout but is not consumed.
[The Kodai wand](https://oldschool.runescape.wiki/w/Kodai_wand) supplies water runes and saves
15% of offensive spell rune costs. [The staff of the dead](https://oldschool.runescape.wiki/w/Staff_of_the_Dead)
and its toxic, light and balance variants save 1/7 of combat casts according to the staff's
own Wiki page. The Wiki's broader passive-effect table still says 1/8; this estimate follows
the item page and the approved rune anchor. Bryophyta's staff only saves nature runes, which
none of the bundled combat spells use.


## Monsters, bosses and phases

| Case | How it's calculated |
| --- | --- |
| Ordinary monster variants | Use the selected record's supplied stats, attributes, ranged defence split, size and elemental weakness. Copying/draining preserves those fields; replacing attributes invalidates the derived cache. |
| No fixed HP | The Wiki gives [Gemstone Crab](https://oldschool.runescape.wiki/w/Gemstone_Crab) infinite HP, [Lava beast](https://oldschool.runescape.wiki/w/Lava_beast) 60+ and [Nylocas Matomenos](https://oldschool.runescape.wiki/w/Nylocas_Matomenos) (Entry Mode Verzik) variable HP. Zero in the snapshot means sustained DPS without a kill duration, per-kill special rotation or HP-based ruby damage except for the crab's fixed effect. |
| Flat armour | Read `flatArmour` (the Wiki's `flat`). Apply it to each non-Magic splat, including negative armour on Amoxliatl/Dusk/Moons and positive armour on zombies/drakes. |
| Warden P2/core/P3 | Named variants take priority over IDs. P2 has guaranteed accuracy and attack-roll-dependent damage bounds. Core's supported melee maximum is separate. Phase IDs are not reused across core/P2/P3. |
| Perilous Moons | Blue/Blood/Eclipse armour is applied per splat. The Eclipse clone, matched by name, has melee-only, guaranteed-accuracy, armour-4 behaviour. |
| Vardorvis | Quest, post-quest and Awakened defence/strength interpolate from health before drains; defence cannot be drained further. The search supplies the state at every HP and integrates the whole fight. Unknown/Echo modes keep supplied stats. |
| Chambers of Xeric scaling | Every `xerician` target: offensive and defensive levels by the highest party HP level and party size, HP by highest combat level and party size, with the reference clamps. Magic is defensive for Tekton, Olm hands, Vespula, the portal, vespine soldiers and deathly rangers. Challenge Mode adds 50% (Tekton defence +20%/+35%, crystal unscaled). Scavengers and vespine soldiers use solo scaling. Olm HP is 800/600 + 400/300 per effective extra player, mage-hand Magic halved; guardians use 151 + average Mining. Levels of 1 stay 1. Solo at 126 combat/99 HP leaves the base stats unchanged. |
| Theatre of Blood scaling | HP only. Normal/hard: × (party + 3)/8 with party clamped to 3–5. Entry/story: 10, 19, 27, 34, 40 /40 for 1–5 players. Variant names decide the mode because some IDs are shared between modes. |
| Tombs of Amascut scaling | Boss and path HP: +0.4% per raid level (core-ejected 4,500 at +0.1%), path +8% then +5% per level, party +90%/+180% then +60% each, rounded to 5/10. Defence rolls are multiplied by (250 + raid level)/250 except Kephri's overlord scarabs. Puzzle-room NPCs (baboons, agile scarab) keep their base stats, as in the reference. Fang, Shadow and Keris ToA rules use the scaled roll. |
| The Fractured Archive defences | Both forms of the [Archive Guardian](https://oldschool.runescape.wiki/w/The_Fractured_Archive/Strategies#Archive_Guardian) block Ancient Magicks, including manual casts. [Xarth](https://oldschool.runescape.wiki/w/Xarth) appears to defend against Magic with his current Defence level. This includes any landed drains. |
| [Bork](https://oldschool.runescape.wiki/w/Bork) | Use the boss page's explicit initial 8 flat armour and 0 magic resistance. The [raid guide](https://oldschool.runescape.wiki/w/The_Fractured_Archive/Strategies#Bork_and_the_Smorks) lists 2 initial magic resistance. The Smorks' 75%, 50% and 25% health selections add 2, 4 and 6 respectively to both reductions per hit. Cannon stun represents the early window with no armour and guaranteed melee accuracy, assuming the Smorks start at full health. These are independent manual selections. |
| Ocellus adds | [Void Rifts](https://oldschool.runescape.wiki/w/Void_Rift) take guaranteed maximum hits in all styles, [Void Siphons](https://oldschool.runescape.wiki/w/Void_Siphon) from Ranged. For [Void Augmenters](https://oldschool.runescape.wiki/w/Void_Augmenter), require a Magic attack with the worn Magic bonus strictly above each other attack bonus before Tumeken's shadow multiplies it. Treat ties as ordinary hits. The optimizer retains items that improve these differences. The figures describe attack damage and omit the rift kill's cooldown reset. Checked in `CombatMechanicsTest` against the bundled targets. |
| The Fractured Archive scaling | HP only, for every `boss`-tagged raid NPC and Moia's undead binders. The raid scales for 2–8 players and a solo uses duo scaling ("Everything You Need To Know", 2026-10-06). The listed HP is the solo/duo base: the 10% solo and duo increase of 2026-11-11 ("Quest Month: Week Two & TFA Changes") was reverted on 2026-11-18 ("Quest Month Week 3 & TFA Practice Mode"), so a duo has the listed HP. Three or more players: base × (1.45 + 0.42 × (players − 3)). No post states that multiplier; rounded half up to 10, it reproduces the 3–8 player rows of the Wiki team-size tables for the Archive Guardian, Ezekiel, Moia, Dreadnoth and Ocellus, Bork's and the Smorks' trio rows on their new bases (2,390 and 940), and their other rows and Xarth's on the old bases. The tables list a solo at the base HP; the code follows the posts' duo scaling instead. Adds round to 1 (a binder stays 95 in a duo). Ocellus phase 2 (the Blade) is not in his table and stays unscaled; the Dagon'hai are scaled because the raid page says all bosses scale. Party size is not read from the client. |
| Boss phase input | Hueycoatl head/tail with pillar: each outcome × 13/10 after the tail's cap and minimum (body excluded). Royal Titans out of melee: ranged attack roll × 6. Abyssal Sire transition: per-hit ÷ 2. Mokhaiotl shielded: only demonbane deals damage and always hits; burrowing always hits. A phase never alters other targets and is reported as ignored. |
| Named phase variants | Names containing "(100% accuracy)" always hit. Enraged/mage-tank/range variants already carry their stat changes, so the reference phase stat changes are not applied again. |
| Royal Titans elementals | Magic accuracy is min(1, magic attack bonus/100 + 0.3), × 1.45 with void mage (capped), and successful hits are maximum. |
| Tormented Demon | Shielded and defenceless-shielded variants retain 20% mitigation except eligible demonbane/abyssal attacks. Unshielded is accurate and eligible crush/heavy/cast-spell attacks gain speed-squared-minus-16 rolled damage and a one-tick shorter interval. Powered spells do not get that bonus. |
| Zulrah, Seren, Verzik P1 and Huey tail | Exact random per-hit caps/rerolls are averaged. Huey crush requires a strictly higher crush bonus than stab/slash; its minimum one also applies to misses. Earth spells have the larger cap without the crush minimum. |
| Nightmare totems | Double Magic damage. Totems are recognised by name rather than applying Wiki totem IDs indiscriminately. |
| Corp | Qualifying stab weapons/Magic avoid halving; other rolls are halved individually. Ruby has its separate replacement order. |
| CoX Olm, Tekton, Vasa crystal, Ice Demon and guardians | Existing off-style divisions/immunities remain. Ice Demon permits fire and demonbane exceptions. Guardian damage requires a melee pickaxe and uses Mining plus pickaxe tier. |
| Aviansies, flying targets, Kraken, Zuk, Leviathan and other reach restrictions | Shared calculator/search legality and distance checks. Aviansies reject halberds and permit melee salamanders. Auto Zuk distance covers shield corners. Auto Vespula distance is 7 tiles, and the abyssal portal always needs 7-tile reach. Unknown ranged reach cannot be assumed to safespot. |
| Kurasks/turoths, vampyres and quest targets | Required leaf weapons/ammo/Magic Dart, vampyre-tier weapons, ice arrows for Fire Warrior, and Fareed's spell/ammunition restrictions are enforced. |
| Acidic/Mirrorback araxytes | Supported weapon and highest-accuracy-bonus conditions receive guaranteed maximum damage; other attacks retain ordinary scoring. |
| Respiratory system | Ordinary supported attacks have a raised minimum; demonbane attacks have their one-hit-kill branch with ordinary accuracy. |
| Scurrius rat adds and other one-hit targets | Use the target's HP as damage, and the supported rat-weapon one-tick interval. |
| Baboon/Fremennik style weaknesses, Void flare and Judge | Supported class-specific guaranteed maximum damage is distinct from ordinary accuracy bonuses. The Judge always takes maximum hits; void flares only from magic and standard ranged weapons (bows and salamanders), while melee, crossbows (including Karil's, listed as heavy on the Wiki), chinchompas and thrown weapons roll normally ([Void Flare](https://oldschool.runescape.wiki/w/Void_Flare): "guaranteed a maximum hit when attacking them with magic or Standard Ranged weapons"; [Ranged weapons](https://oldschool.runescape.wiki/w/Ranged_weapons) for the light/standard/heavy classes). Karil's crossbow also rolls against heavy ranged defence and gets the unshielded Tormented Demon bonus like other crossbows, as in the Wiki DPS calculator (`getRangedDamageType`: every crossbow is heavy); the older standard-ranged exception had no source. |
| Thrall immunity and type | `Thrall.eligibleType`: no thrall when the infobox `thrall_immune` field is Immune (generated `immune_thrall`: Vorkath and his spawn, Abyssal Sire, CoX guardians, Kurasks/Turoths, cave krakens, Sol Heredit and others; the Kraken boss is not immune since the 23 November 2023 fix) or in a fight where thralls can't be resurrected but the target isn't flagged (`thrall-restricted fights` in `name-lists.json`: Galvek, Robert the Strong, Vanstrom Klause, Fragment of Seren, Lowerniel Drakan and Nightmare Zone versions; [Thrall](https://oldschool.runescape.wiki/w/Thrall), Restrictions). Otherwise the first of ghostly (magic), skeletal (ranged) and zombified (melee) whose class can damage the target, from the same class-immunity rules as the player's attacks; the Thrall page prefers magic thralls "whenever there are no special type resistances". All three types share a tier's max hit, so only eligibility changes DPS. |
| Defence-drain floors and absorption | Preserve full immunity for supported absorption targets, while respecting Akkha's distinct drain floor despite the API's broad tag. The Fractured Archive's Archive Guardian, Bork, Ezekiel, Moia, Xarth and Ocellus (not the Blade in phase 2) floor at 60% of their Defence (2026-10-21 hotfix, "Out Today" post); the Dagon'hai are uncapped after the 2026-11-11 fix. Restore known boss floor fallbacks when the API supplies zero. BGS drain stops at a positive floor; Ayak cannot push positive Magic defence below zero or raise existing negative defence. Arclight includes its +1. |

## Trip supplies

`Supplies` estimates what a trip to a target outside the raids carries for **Kills per trip**. It never
changes a search's ranking.

- A kill lasts the target's hitpoints over the setup's DPS, the panel's TTK, with no overkill, respawns or
  banking. The trip's combat time is that times the kills.
- Prayer drain follows the Wiki's Prayer page: each tick the active prayers' drain effects build toward a
  resistance of `2 × prayer bonus + 60`, and each time it is reached one point is lost. The drain effects of the
  offensive prayers are in `name-lists.json` ("prayer drain"). **Assumption:** the setup's offensive prayer and
  the target's recommended overhead (drain effect 12) are kept on throughout. The overhead comes from
  `encounter-prayers.json` (`Overheads`: game-mode versions (Deadman, PvM Arena, Echo) first, then checked Wiki strategy pages, then
  each monster's Wiki attack styles; a melee setup can have its own advice). No overhead drains when the advice needs none or the Prayer
  level is below it; a switching fight counts one overhead at a time; a target without advice (its attacks can't be
  read, or no prayer helps against them) drains none. Prayer flicking is not modelled. The advice is static per target, never a live switching cue.
- Restores cover the points beyond the full Prayer level the trip starts with: a prayer potion dose restores
  `7 + level / 4`, a super restore `8 + level / 4` and a Sanfew serum `4 + ⌊level × 3 / 10⌋` (Wiki), in four-dose
  bottles: super restores when owned, else Sanfew serums when owned, otherwise prayer potions.
- Boost items: a dose is drunk again once half its boost has drained, at one level a minute, the first after half
  a minute on average; a divine dose is counted as an ordinary one. An item holds its dose family's doses (four a
  potion, two a wild pie, one a butterfly jar or beer). A heart is carried once. Nightmare Zone potions are never
  assumed (`PotionChoice`), so never packed.
- Drain effects follow the Wiki's Prayer table: Piety, Rigour, Augury and Zeal 24 (40 points a minute without
  bonus); Chivalry (since 12 August 2026), Deadeye, Mystic Vigour and the protection prayers 12.
- Food fills the 28 slots less every bottle, a rune pouch (plus spell items beyond its three runes) and a spec
  switch's weapon, off-hand and ammunition. The food list and its order (best heal at 99 Hitpoints) are in
  `name-lists.json` ("trip foods").
- Against dragons whose fire protection relies on an antifire (`Dragonfire.takesPotion`, never wyverns), the
  trip brings a dose for every 6 minutes of combat, 3 for super antifire (Wiki), in four-dose bottles with the
  extended potion as an alternative.
- Free slots hold the best owned one-bite food (sharks if none). With 4 or more free, up to a quarter each can be
  owned karambwans (against targets hitting 20 or more) and Saradomin brews (no more brews than super restores or
  Sanfew serums). No food against a target that can't hurt you, and 3 emergency food when the overhead, full fire
  protection or distance blocks every attack of a target that isn't a boss.
- Wave and challenge fights (`name-lists.json` "one-run fights": Fight Caves, Inferno, Fortis Colosseum,
  TzHaar-Ket-Rak, the Gauntlet) count one kill per trip, and **Kills per trip** is hidden for them. A trip that
  needs more than 28 slots is flagged *Doesn't fit one inventory*.
- A monster whose Wiki infobox says it is poisonous (`poisonous` field; "venom" when it envenoms) adds one bottle
  of superantipoison or anti-venom+, none while a charged serpentine helm (or recolour) is worn. Immunity length and doses per trip are not modelled.
- God Wars Dungeon targets (`GodWarsProtection`, `gwd-protection.json`) carry the god items the boss's Wiki Strategies page
  recommends (Kree'arra's names none, so its row is the Eyrie's Armadyl and Zamorak followers; Nex's is the Zaros item for the
  Ancient Prison's followers, not the outer dungeon's god items) unless the setup wears one or
  carries one for its special. Candidates are the items the search could wear (`Access.unusableReason`), owned
  first then cheapest; the search's ranking never changes for them, a budget search doesn't charge them, and a god
  with no usable item gets a note. The God Wars Dungeon page's fuller per-area follower table is not applied.

## Remaining adjustments and limits

These limits can noticeably change results:

| Not modelled | What full support would need |
| --- | --- |
| Raid party composition | CoX uses your own combat/HP levels as the party's highest and the Mining option as the party average. Other members' levels would need separate inputs. Raid NPC offensive levels are scaled, but supplied attack max hits are not rescaled, so incoming-damage checks use supplied values. |
| Health changing through the fight | Target-HP effects are integrated as a fluid kill time. Overkill and the discrete hit distribution are not modelled, so very low-HP targets and large single hits can differ from the reference `getTtkDistribution`. Player-state effects (Dharok's missing HP, Soulreaper stacks) remain explicit snapshots because they depend on incoming damage and the rotation. |
| Boss transitions, protection prayers and scripted timing | Single states are selectable (variants or Boss phase), but rotations between them, attackable windows, healing, Olm immunity, Hydra vents, Araxxor enrage timing, Yama's Glyphic Attenuation and Huey pillar uptime are not weighted. The Mad Angel's Sword Cleave/Perfect Lightning and the Maggot King's Melee Punish need first-hit distribution changes and unambiguous variant mappings; both are left unmodelled rather than approximated. |
| Special-attack rotations | Normal searches mix one spec weapon (with an off-hand after a two-handed main weapon, and its own ammunition when the worn ammunition doesn't suit it; ammunition is chosen first, then the off-hand) into the kill (`SpecialRotation`). Damage specs take the expected-value share of fight time that regenerated energy (10% per 30 seconds, doubled by lightbearer) pays for, plus the whole specs in a full bar when chosen. Draining specs open the kill: every hit/miss sequence is weighed, each spec rolling at the stats left by the earlier ones, and the kill finishes with ordinary attacks at the drained stats; with regeneration only, the opening uses one kill's regenerated energy (a fixed point, fractional specs mixing the neighbouring whole counts), up to a full bar; energy regenerated beyond that during a long kill is spent mid-fight for damage, as after a full-bar opening. A landed spec's drain uses its expected damage given a hit; Tonalztics drains once per landed special; drains from specs regenerated mid-fight are not applied. The Drain specs setting can rank on that expected value, on damage alone, or on the all-miss worst case. Weapon-switch timing is not modelled. Spec-only mode scores the special itself. Pre-fight landed stat drains remain a separate option. The bludgeon assumes full Prayer; Ancient godsword's blood sacrifice and the Sunspear finisher are excluded, as are underwater-only Brine sabre and specials neither the reference nor the weapon's Wiki page defines. |
| Statuses beyond the model | Damage over time uses expected values (mean field), not a joint kill-time distribution, and gives no damage to AoE secondaries. Poison applied before venom is ignored once venom is possible. Multi-hit attacks get one application chance per attack. Projectile delay, the out-of-combat venom pause, NPC healing, smoke sceptre heal reduction, sapphire/jade/topaz bolt statuses (PvP-only or non-damaging), recoil and player-inflicted bleed (none exists) are not modelled. The serpentine helm's ranged/magic behaviour follows the Wiki's wording; freeze immunity without Wiki data is inferred from the boss attribute. |
| Healing, sustain, defensive prayers and resource saving | Model incoming attacks, healing, and time lost to eating, movement and banking, to turn sustain into an effective kill rate. Plain offensive DPS doesn't count these benefits. |
| Historical Leagues profiles | A supported profile would need relic/mastery inputs, Echo item passives, modified speeds/accuracy, variant access and the full set interactions. Historic gear is currently excluded from ordinary search. |
| Unknown/new/synthetic equipment formulas | Obtain a primary formula and independent regression vectors before adding a powered attack or passive multiplier. The row-level inventory flags Nature's reprisal, Nature's recurve, Drygore, Ice ancient sceptre, Infernal tecpatl and Shadowflame cases; most synthetic/historical entries are excluded from ordinary search. |
| Quest, skill, diary and environmental access | The optimizer uses provided equipment requirements and explicit options, not a complete account progression/environment model. Mount Karuulm protection, task/quest access, underwater rules, finisher items and NPC scripting may require additional eligibility inputs. |
| Overkill, ammo cost per kill, accuracy vs TTK optimization | Add full hit/kill-time distributions and consumable accounting. Expected DPS optimization and current ammo budget counts are not equivalent to minimum real kill time or operating cost. |
| Rare simultaneous proc/phase interactions | Independently validate complex combinations, including Brimstone with Warden bounds, spell procs with TD/phase overrides and forced-max multi-hit distributions. Existing exact vectors cover common interactions, not the complete combinatorial space. |

## Validation and reproduction

`./gradlew build` (JDK 11, no network) runs the unit tests:

- Exact numeric and enumerated regression cases cover modifier order, Fang styles, ToA rerolls,
  conditional hits, Barrows and Moon sets, magic weakness, tomes, the Shadow, bolts, HP thresholds,
  mitigation, health scaling, drain floors and access rules.
- `RaidScalingTest` has hand-worked cases from the reference scaling modules for every CoX, ToB and ToA
  branch, and The Fractured Archive against the Wiki's team-size tables. `WholeFightTest` checks the ruby
  and Vardorvis integrals against a brute-force sum over every HP value (within 0.2%; the Sun keris breakpoint is exact). `ReferenceParityTest` covers the 295 named
  equipment and monster special cases taken from `PlayerVsNPCCalc.ts` and `BaseCalc.ts`.
- `CombatCatalogTest` sweeps the bundled Wiki catalogue: every weapon style against representative
  targets, five weapons against every monster variant, special-attack mode for every weapon, and budget,
  whole-fight, raid-scaled and damage-over-time searches. These check that results are finite,
  non-negative and bounded, and that budget and access rules hold; they **don't independently verify
  every formula**.
- `python tools/reference_similarity.py` flags short normalized-token and comment-vocabulary matches
  against the GPL-3.0 reference for manual inspection. It cannot prove that code is not a translation;
  see the [source-provenance review](source-provenance.md) and [notices](../THIRD_PARTY_NOTICES.md).
- The build only applies the Java plugin, so there are **no Checkstyle or PMD tasks**. The tests don't
  cover the UI or in-game combat.

To regenerate the bundled data, follow [the bundled data notes](equipment-requirements.md).
