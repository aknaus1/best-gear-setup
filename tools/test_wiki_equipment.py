"""Offline equipment snapshot tests."""
import unittest

import wiki_equipment


class DecorationRequirementsTest(unittest.TestCase):
    def test_inherits_only_missing_levels_and_records_each_change_once(self):
        base = {"id": 22322, "name": "avernic defender", "attackReq": 70, "defenceReq": 70, "price": 42}
        variant = {"id": 27550, "attackReq": 1, "defenceReq": 80, "price": 1}
        payload = {"weapons": [], "equipment": {"shield": [variant, base]}}
        provenance = {27550: {"sources": []}}
        for _ in range(2):
            wiki_equipment.apply_decoration_requirements(payload, provenance)
        self.assertEqual(variant, {"id": 27550, "attackReq": 70, "defenceReq": 80, "price": 1})
        self.assertEqual(provenance[27550]["sources"], ["attackReq from avernic defender"])
