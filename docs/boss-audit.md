# Which bosses belong in a combat search?

The question for each version is whether changing the player's combat equipment can improve
damage against that target. A boss tag, a combat level or a Hitpoints value alone cannot answer it.

## Scope

The [bundled catalogue](../src/main/resources/com/bestgearsetup/wiki-monsters.json.gz) at
`008f75bf` contains 3,194 records. All 313 rows with `boss: true` also carry the boss attribute,
and vice versa. They cover 170 picker groups and 458 distinct NPC IDs across the `ids` lists.
The inventory included every tagged version, including quest and raid variants. Another 164
untagged rows share one of those group names.

The review screened names, forms and IDs against RuneLite's NPC constants, then checked
unusual cases against the linked Wiki pages and the [combat rules](COMBAT_AUDIT.md).
The 19 rows with combat level zero, four without attack styles and one with no fixed HP
deserved attention. Those checks alone would miss armoured Zalcano and the Penance Queen.
The sources below cover the exceptions and selected comparisons. In-game checks and validation
of individual combat formulas fall outside this review.

## Encounters with a different damage method

| Target | NPC IDs | What to plan |
| --- | --- | --- |
| [Zalcano](https://oldschool.runescape.wiki/w/Zalcano) | 9049 armoured, 9050 weakened | Mining, Smithing and Runecraft produce imbued tephra for the stone armour. A pickaxe damages the weakened boss. Both forms belong to one skilling plan. |
| [Zalcano's golem](https://oldschool.runescape.wiki/w/Team_Player) | 9051 | This untagged add also takes imbued tephra. Match it separately from other golems. |
| [Penance Queen](https://oldschool.runescape.wiki/w/Omega_egg) | 5775 | The team prepares omega eggs and fires them from the launcher. Ordinary weapon DPS cannot predict this kill. |

[Tempoross](https://oldschool.runescape.wiki/w/Tempoross) and
[Wintertodt](https://oldschool.runescape.wiki/w/Wintertodt) are skilling bosses with no boss
record in this snapshot. A Deadman guard at Wintertodt is a separate NPC.

## Versions that cannot sustain a normal fight

These findings concern the listed versions only. Keep the other forms searchable for combat.

| Encounter | NPC IDs | Why a kill estimate would mislead |
| --- | --- | --- |
| [Arzinian avatars](https://oldschool.runescape.wiki/w/Arzinian_Avatar) | 1227, 1230, 1233 | The invincible avatars heal every hit. Carry at least six gold ores and use a levelled version. |
| [Duke Sucellus](https://oldschool.runescape.wiki/w/Duke_Sucellus) | 12166–12167, 12193–12194 asleep, 12192 and 12196 defeated | The awake versions represent combat. The repeated records cover different difficulties. |
| [Kraken](https://oldschool.runescape.wiki/w/Kraken/Strategies) | 496 | Disturbing the whirlpool starts the encounter. The emerged Kraken is 494. |
| [The Hueycoatl](https://oldschool.runescape.wiki/w/The_Hueycoatl) | 14011, 14012, 14015 | The shielded head, defeated head and broken tail differ from the vulnerable head and intact tail. |
| [Wardens](https://oldschool.runescape.wiki/w/Tombs_of_Amascut/Strategies) | 11763, 11764 | The invulnerable forms deploy energy siphons. The separate core-ejected entries 11755 and 11758 already represent damage to the exposed core. |

## Combat cases and limits

- [Hespori](https://oldschool.runescape.wiki/w/Hespori/Strategies) needs Farming to grow.
  Weapons still determine damage. The [Gemstone Crab](https://oldschool.runescape.wiki/w/Gemstone_Crab)
  supports training DPS without a finite kill time.
- [Chambers guardians](https://oldschool.runescape.wiki/w/Guardian_%28Chambers_of_Xeric%29)
  use melee pickaxe attacks with Mining scaling. [Slagilith](https://oldschool.runescape.wiki/w/Slagilith)
  reduces damage from other weapons. The calculator already handles these distinctions.
- Restricted combat still needs encounter-specific rules. Examples include
  [Salarin's Strike spells](https://oldschool.runescape.wiki/w/Strike_spells),
  [Sir Leye's finishing blow](https://oldschool.runescape.wiki/w/Sir_Leye) and
  [Koschei's equipment restrictions](https://oldschool.runescape.wiki/w/Koschei_the_deathless).
  This review does not establish that a proposed kit meets every quest restriction.

On a [catalogue refresh](../tools/wiki_monsters.py), compare both names and complete ID lists.
For instance, a single Vorkath version includes sleeping and fighting IDs. Dropping that entire
record based on one inactive ID would remove a valid combat target. Check related untagged
targets separately, including [Barbarian Assault](https://oldschool.runescape.wiki/w/Barbarian_Assault)
runners and healers, which use traps and poisoned food.
