"""Offline tests for tools/wiki_monsters.py: python -m unittest discover -s tools -p "test_*.py" """
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import wiki_monsters  # noqa: E402


def row(**fields):
    base = {"page_name": "Test monster", "id": ["1"], "hitpoints": 100, "attack_level": 50, "defence_level": 50}
    return {**base, **fields}


class MonsterHealthTest(unittest.TestCase):
    def test_unfixed_hp_keeps_defensive_stats_and_variant(self):
        for page, npc, version in (("Gemstone Crab", "14779", None), ("Lava beast", "7817", None),
                                   ("Nylocas Matomenos", "10845", "Entry Mode Verzik")):
            source = row(page_name=page, id=[npc], version_anchor=version, magic_level=1)
            del source["hitpoints"]
            record, = wiki_monsters.records(source, set())
            self.assertEqual(page.lower() + (" (entry mode verzik)" if version else ""), record["name"])
            self.assertEqual([int(npc)], record["ids"])
            self.assertEqual(0, record["level_hp"])
            self.assertEqual(50, record["level_defence"])
            self.assertEqual(1, record["level_magic"])

    def test_only_usable_targets_pass_without_numeric_hp(self):
        source = row(hitpoints="Varies", magic_level=1)
        self.assertEqual(0, wiki_monsters.records(source, set())[0]["level_hp"])
        for fields in (dict(id=[]), dict(defence_level=None), dict(magic_level="?"),
                       dict(version_anchor="Challenge Mode")):
            self.assertEqual([], wiki_monsters.records({**source, **fields}, set()))
        self.assertEqual([], wiki_monsters.records(row(attack_level=None, defence_level=None), set()))
        self.assertEqual(100, wiki_monsters.records(row(), set())[0]["level_hp"])


class PoisonsTest(unittest.TestCase):
    def test_venom_link_is_venom(self):
        self.assertEqual("venom", wiki_monsters.poisons("Yes ([[venom]])"))
        self.assertEqual("venom", wiki_monsters.poisons("Yes (Venom)"))

    def test_yes_or_a_poison_max_hit_is_poison(self):
        self.assertEqual("poison", wiki_monsters.poisons("Yes"))
        self.assertEqual("poison", wiki_monsters.poisons("Yes (8)"))
        self.assertEqual("poison", wiki_monsters.poisons("8"))
        self.assertEqual("poison", wiki_monsters.poisons(["yes"]))

    def test_no_blank_or_missing_is_none(self):
        for value in ("No", "", "0", None, [], "N/A"):
            self.assertIsNone(wiki_monsters.poisons(value), value)

    def test_record_carries_the_field_only_when_the_monster_poisons(self):
        venomous = wiki_monsters.records(row(poisonous="Yes ([[venom]])"), set())[0]
        self.assertEqual("venom", venomous["poisons"])
        harmless = wiki_monsters.records(row(poisonous="No"), set())[0]
        self.assertNotIn("poisons", harmless)
        unknown = wiki_monsters.records(row(), set())[0]
        self.assertNotIn("poisons", unknown)


class AttackOverridesTest(unittest.TestCase):
    def test_archive_guardian_attacks_come_from_its_strategy_page(self):
        guardian = row(page_name="Archive Guardian", attack_style="Crush", max_hit=["25", "99+ (Laser beam)"])
        flying = wiki_monsters.records(dict(guardian, version_anchor="Flying"), set())[0]["attackStyles"]
        self.assertEqual({"ranged": 50, "crush": 25, "magic": 99}, {s: a["max_hit"] for s, a in flying.items()})
        self.assertEqual(2, flying["ranged"]["weighting"])
        grounded = wiki_monsters.records(dict(guardian, version_anchor="Grounded"), set())[0]["attackStyles"]
        self.assertEqual({"crush"}, set(grounded))
        self.assertEqual(30, grounded["crush"]["max_hit"])

    def test_other_monsters_keep_their_infobox_attacks(self):
        styles = wiki_monsters.records(row(attack_style="Crush", max_hit="25"), set())[0]["attackStyles"]
        self.assertEqual({"crush": {"max_hit": 25, "weighting": 1, "typeless": False}}, styles)

    def test_markup_is_not_part_of_a_style(self):
        def styles(attack_style, max_hit="25"):
            return wiki_monsters.records(row(attack_style=attack_style, max_hit=max_hit), set())[0]["attackStyles"]
        marker = "\x7f'\"`UNIQ--ref-00000055-QINU`\"'\x7f"
        self.assertEqual({"crush", "magic", "ranged"}, set(styles(["Crush", marker + " Magic", "Ranged"])))
        self.assertEqual({"slash"}, set(styles("Slash " + marker)))
        vespula = styles("Ranged <br/> Typeless")
        self.assertEqual({"ranged", "typeless"}, set(vespula))
        self.assertTrue(vespula["typeless"]["typeless"])
        self.assertFalse(vespula["ranged"]["typeless"])
        self.assertEqual({"typeless stab"}, set(styles("Typeless|Typeless Stab")))
        self.assertEqual({"magic", "ranged", "slash"}, set(styles(["Magic", "Ranged", "Melee (Slash)"])))
        # Other bracketed notes are the Wiki's own wording and stay.
        self.assertEqual({"melee (crush?)", "magic (special)"}, set(styles(["Melee (Crush?)", "Magic (special)"])))
        self.assertEqual({}, styles(["N/a", "None", ""]))
        # A labelled max hit still finds its style after the clean-up.
        self.assertEqual(40, styles(["Crush", marker + " Magic"], ["25", "40 (Magic)"])["magic"]["max_hit"])


class OneNpcPagesTest(unittest.TestCase):
    def test_looks_of_one_npc_are_one_record(self):
        sword = row(page_name="Animated Sword", id=["16653"])
        kept = wiki_monsters.records(dict(sword, version_anchor="Guthixian", default_version=True), set())
        self.assertEqual(["animated sword"], [record["name"] for record in kept])
        self.assertEqual([], wiki_monsters.records(dict(sword, version_anchor="Bandosian"), set()))
        # Versions of other pages are different monsters.
        other = wiki_monsters.records(row(version_anchor="Bandosian"), set())
        self.assertEqual(["test monster (bandosian)"], [record["name"] for record in other])


if __name__ == "__main__":
    unittest.main()
