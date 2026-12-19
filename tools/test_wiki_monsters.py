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


if __name__ == "__main__":
    unittest.main()
