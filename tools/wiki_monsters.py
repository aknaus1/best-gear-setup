"""Generate the bundled OSRS Wiki monster snapshot.

Reads the OSRS Wiki infobox_monster bucket (CC BY-NC-SA 3.0) and writes
src/main/resources/com/bestgearsetup/wiki-monsters.json.gz in the plugin's monster JSON schema. Encounter
tags the Wiki has no field for (raid membership, Gauntlet, combat-class restrictions, absorption, boss)
and the version names the encounter rules expect are derived from the tables below; each entry is a
documented game fact, not copied data.

  python tools/wiki_monsters.py            # use the cached bucket download
  python tools/wiki_monsters.py --refresh  # download again (set BGS_WIKI_CONTACT; see tools/wiki_api.py)

A failed or implausibly small download raises and leaves both the cache and the bundled snapshot untouched.
"""
import argparse
import datetime
import gzip
import json
import pathlib
import re
import sys
import time

ROOT = pathlib.Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "tools"))
import wiki_api  # noqa: E402

CACHE = ROOT / "build" / "combat-reference"
OUT = ROOT / "src" / "main" / "resources" / "com" / "bestgearsetup" / "wiki-monsters.json.gz"
TOOL = "wiki_monsters.py"
# A refresh with fewer rows than this is a broken response, not the Wiki's ~3,000 monster variants.
MIN_MONSTER_ROWS = 1000
MIN_BOSSES = 50
FIELDS = ["page_name", "id", "name", "version_anchor", "default_version", "combat_level", "hitpoints",
          "attack_level", "strength_level", "defence_level", "ranged_level", "magic_level", "magic_attack_bonus",
          "stab_defence_bonus", "slash_defence_bonus", "crush_defence_bonus", "magic_defence_bonus",
          "range_defence_bonus", "light_range_defence_bonus", "standard_range_defence_bonus",
          "heavy_range_defence_bonus", "flat_armour", "size", "attribute", "elemental_weakness",
          "elemental_weakness_percent", "attack_speed", "attack_style", "max_hit", "slayer_category",
          "thrall_immune", "poisonous"]

ATTRIBUTE_NAMES = {"vampyre1": "vampyre (t1)", "vampyre2": "vampyre (t2)", "vampyre3": "vampyre (t3)"}
TOA = {"akkha", "akkha's shadow", "ba-ba", "kephri", "zebak", "elidinis' warden", "tumeken's warden",
       "obelisk (tombs of amascut)", "soldier scarab", "spitting scarab", "arcane scarab", "agile scarab",
       "baboon brawler", "baboon thrower", "baboon mage", "baboon shaman", "baboon thrall", "cursed baboon",
       "volatile baboon", "scarab swarm (tombs of amascut)"}
TOB = {"the maiden of sugadinti", "pestilent bloat", "nylocas ischyros", "nylocas toxobolos", "nylocas hagios",
       "nylocas vasilias", "nylocas prinkipas", "nylocas matomenos", "nylocas athanatos", "sotetseg", "xarpus",
       "verzik vitur", "blood spawn"}
# The Fractured Archive (released 2026-10-20): its bosses from the raid page, so the boss tag that raid scaling uses
# doesn't depend on Category:Bosses. The rest are adds fought beside a boss: Dreadnoth's jellies, the undead binders,
# Xarth's corpses, Ezekiel's animated swords, the Archive Guardian's inert guardians and Ocellus's phase 3 void rifts,
# augmenters and siphons.
FRACTURED_ARCHIVE_BOSSES = {"archive guardian", "ezekiel", "bork", "the smorks", "moia", "dagon'hai elder",
                            "dagon'hai monk", "dreadnoth the jellied", "xarth", "ocellus"}
FRACTURED_ARCHIVE = FRACTURED_ARCHIVE_BOSSES | {"jelly (dreadnoth)", "undead binder", "corpse (xarth)", "void rift",
                                                "void augmenter", "void siphon", "animated sword",
                                                "inert guardian", "inert guardian (wall)"}
# Attacks an infobox leaves out, from the encounter's strategy page: {(page, version): {style: (max hit, weighting)}}.
# The Archive Guardian's infobox gives only crush 25. Flying, it mostly throws ranged rocks (up to 50+) at the tank,
# slams whoever steps under it with melee and, enraged, fires a magic hyper beam (99+); grounded, its landing slam hits
# up to 30 beside it.
ATTACK_OVERRIDES = {("archive guardian", "flying"): {"ranged": (50, 2), "crush": (25, 1), "magic": (99, 1)},
                    ("archive guardian", "grounded"): {"crush": (30, 1)}}
GAUNTLET = re.compile(r"(crystalline|corrupted) (hunllef|bat|bear|dark beast|dragon|rat|scorpion|spider|unicorn|wolf)$")
# (page name pattern, version pattern or None, tag), from the Wiki encounter pages.
CLASS_TAGS = [
    (r"dusk", None, "melee only"), (r"glowing crystal", None, "melee only"),
    (r"eclipse moon", r"clone", "melee only"), (r"nylocas ischyros", None, "melee only"),
    (r"nylocas prinkipas", r"melee", "melee only"),
    (r"kolodion", None, "magic only"), (r"nylocas hagios", None, "magic only"),
    (r"nylocas prinkipas", r"mag", "magic only"),
    (r"nylocas toxobolos", None, "ranged only"), (r"nylocas prinkipas", r"rang", "ranged only"),
    (r"abyssal portal", None, "melee immune"), (r"(cave )?kraken", None, "melee immune"),
    (r"deathly (mage|ranger)", None, "melee immune"), (r"the leviathan", None, "melee immune"),
    (r"maggot king", r"far", "melee immune"), (r"tekton", None, "ranged immune"),
    (r"akkha|blood moon|blue moon|eclipse moon", None, "absorption"),
]
# Names the encounter rules expect where the Wiki versions name a spawn or location instead of the role.
ROLE_BY_ID = {
    7551: "great olm (head)", 7550: "great olm (mage hand)", 7552: "great olm (melee hand)",
    14009: "the hueycoatl (head)", 14014: "the hueycoatl (tail)",
}
# NPCs the Wiki documents on another NPC's page: they keep their own name and tags, so the page's name still
# finds the boss (the quest's Strange Creature is on the Phantom Muspah page).
OWN_PAGE_NAMES = {"Strange Creature"}
# Pages whose versions are one NPC under different looks, with one id and the same stats (Ezekiel's swords take a
# god's colours): only the default version is kept, under the page's name, so the picker doesn't offer four of one.
ONE_NPC_PAGES = {"animated sword"}
WARDEN_VERSIONS = {"active": "phase 2", "damaged": "phase 3", "enraged": "phase 3 enraged"}
TOB_MODE_BY_ID = {**{i: "entry mode" for i in range(10830, 10837)}, **{i: "hard mode" for i in range(10847, 10854)}}
# Nylocas Vasilias changes colour; each colour has its own NPC id and accepts one combat class.
VASILIAS_COLOURS = {8355: "melee", 8356: "magic", 8357: "ranged", 10808: "melee", 10809: "magic", 10810: "ranged",
                    10787: "melee", 10788: "magic", 10789: "ranged"}
COLOUR_TAGS = {"melee": "melee only", "magic": "magic only", "ranged": "ranged only"}


def bucket(name, fields, cache_name, refresh, minimum):
    return wiki_api.cached(CACHE / cache_name, refresh, lambda: wiki_api.bucket_all(name, fields, TOOL),
                           minimum=minimum)


def category_members(title):
    pages, extra = [], {}
    while True:
        data = wiki_api.get_json({"action": "query", "list": "categorymembers", "cmtitle": title, "cmlimit": 500,
                                  **extra}, TOOL)
        members = data.get("query", {}).get("categorymembers")
        if not isinstance(members, list):
            raise wiki_api.WikiError(f"{title}: response has no category members: {json.dumps(data)[:300]}")
        pages += [p["title"] for p in members]
        if "continue" not in data:
            return pages
        extra = data["continue"]
        time.sleep(wiki_api.BATCH_PAUSE)


def category(title, cache_name, refresh, minimum):
    return wiki_api.cached(CACHE / cache_name, refresh, lambda: category_members(title), minimum=minimum)


def number(value, default=0):
    if isinstance(value, list):
        value = value[0] if value else None
    try:
        return int(str(value).replace(",", "").replace("+", "").strip())
    except (TypeError, ValueError):
        return default


def as_list(value):
    if value is None:
        return []
    return value if isinstance(value, list) else [value]


def style_names(value):
    """The styles one infobox value names, without the markup the bucket leaves in: a citation's strip marker
    (Araxxor's "<marker> Magic"), a line break between two styles (Vespula's "Ranged <br/> Typeless"), a link's
    target before its text ("Typeless|Typeless Stab") and melee's own type in brackets ("Melee (Slash)")."""
    names = []
    for part in re.split(r"<br\s*/?>", re.sub(r"\x7f.*?\x7f", " ", str(value)), flags=re.IGNORECASE):
        name = " ".join(part.split("|")[-1].split()).lower()
        match = re.fullmatch(r"melee \((stab|slash|crush)\)", name)
        name = match.group(1) if match else name
        # "N/a" or "None" mark an NPC that doesn't attack (Xarth's corpses), not a style.
        if name not in ("", "n/a", "none") and name not in names:
            names.append(name)
    return names


def attack_styles(row):
    styles = [name for value in as_list(row.get("attack_style")) if value for name in style_names(value)]
    labelled, plain = {}, None
    for hit in (str(h) for h in as_list(row.get("max_hit"))):
        match = re.match(r"\s*(\d[\d,]*)\s*(?:\((.*?)\))?", hit)
        if not match:
            continue
        value = number(match.group(1))
        if match.group(2):
            labelled[match.group(2).strip().lower()] = value
        elif plain is None:
            plain = value
    out = {}
    for key in styles:
        value = labelled.get(key)
        if value is None and key in ("stab", "slash", "crush"):
            value = labelled.get("melee")
        if value is None:
            value = plain if plain is not None else max(labelled.values(), default=0)
        out[key] = {"max_hit": value, "weighting": 1, "typeless": key == "typeless"}
    return out


def attacks(row):
    override = ATTACK_OVERRIDES.get((row["page_name"].lower(), (row.get("version_anchor") or "").lower()))
    if override is None:
        return attack_styles(row)
    return {style: {"max_hit": hit, "weighting": weight, "typeless": False} for style, (hit, weight) in override.items()}


def tags(page, version, attributes, bosses):
    lower = page.lower()
    version_lower = (version or "").lower()
    out = [ATTRIBUTE_NAMES.get(a, a) for a in attributes]
    if version_lower == "grounded":
        # The Archive Guardian's infobox gives both forms the flying attribute; the grounded form is on the ground.
        out = [a for a in out if a != "flying"]
    if page in bosses or lower in FRACTURED_ARCHIVE_BOSSES:
        out.append("boss")
    if lower in TOA:
        out.append("tombs of amascut")
    if lower in TOB:
        out.append("theatre of blood")
    if lower in FRACTURED_ARCHIVE:
        out.append("the fractured archive")
    match = GAUNTLET.match(lower)
    if match:
        out.append(match.group(1))
    for name_pattern, version_pattern, tag in CLASS_TAGS:
        if re.fullmatch(name_pattern, lower) and (version_pattern is None or re.search(version_pattern, version_lower)):
            out.append(tag)
    return sorted(set(out))


def poisons(value):
    """What the infobox's poisonous field says the monster inflicts on the player: "venom" for "Yes ([[venom]])",
    "poison" for "Yes", "Yes (8)" or a bare poison max hit, None for "No", blank or anything else."""
    text = " ".join(as_list(value)).strip().lower()
    if "venom" in text:
        return "venom"
    if text.startswith("yes") or number(text) > 0:
        return "poison"
    return None


def build(row, ids, name, bosses, extra_tags=()):
    page = row["page_name"]
    standard = number(row.get("standard_range_defence_bonus"), None)
    if standard is None:
        standard = number(row.get("range_defence_bonus"))
    weakness = (row.get("elemental_weakness") or "").strip().lower() or None
    attributes = tags(page, row.get("version_anchor"), as_list(row.get("attribute")), bosses) + list(extra_tags)
    inflicts = poisons(row.get("poisonous"))
    return {
        "id": ids[0], "ids": ids, "name": name, "level_cb": number(row.get("combat_level")),
        "level_hp": number(row.get("hitpoints")), "level_attack": number(row.get("attack_level")),
        "level_strength": number(row.get("strength_level")), "level_defence": number(row.get("defence_level")),
        "level_magic": number(row.get("magic_level")), "level_ranged": number(row.get("ranged_level")),
        "agg_magic": number(row.get("magic_attack_bonus")),
        "def_stab": number(row.get("stab_defence_bonus")), "def_slash": number(row.get("slash_defence_bonus")),
        "def_crush": number(row.get("crush_defence_bonus")), "def_magic": number(row.get("magic_defence_bonus")),
        "def_ranged": standard,
        "def_light": number(row.get("light_range_defence_bonus"), None),
        "def_heavy": number(row.get("heavy_range_defence_bonus"), None),
        "flat": number(row.get("flat_armour"), None),
        "weakness_type": weakness, "weakness": number(row.get("elemental_weakness_percent")) if weakness else 0,
        "size": max(1, number(row.get("size"), 1)),
        "task": bool(as_list(row.get("slayer_category"))),
        "immune_thrall": str(row.get("thrall_immune")).lower() == "immune",
        "boss": page in bosses or page.lower() in FRACTURED_ARCHIVE_BOSSES,
        "attributes": [{"name": t} for t in sorted(set(attributes))],
        "attackStyles": attacks(row),
        # Bucket BOOLEAN fields are present (empty string) when true and absent when false.
        "default_version": row.get("default_version") is not None,
        # Only monsters that poison or envenom the player carry the field, keeping the snapshot small.
        **({"poisons": inflicts} if inflicts else {}),
    }


STAT_FIELDS = ["attack_level", "strength_level", "defence_level", "ranged_level", "magic_level", "stab_defence_bonus",
               "slash_defence_bonus", "crush_defence_bonus", "magic_defence_bonus", "range_defence_bonus",
               "standard_range_defence_bonus", "light_range_defence_bonus", "heavy_range_defence_bonus", "flat_armour"]


def stub(row):
    """A page with no combat levels and no defence bonuses (a new monster's unfinished infobox):
    zero Defence would make every setup look equally accurate, so the variant waits for its stats."""
    return all(row.get(f) in (None, "", []) for f in STAT_FIELDS)


def records(row, bosses):
    ids = [int(i) for i in as_list(row.get("id")) if str(i).isdigit()]
    version = row.get("version_anchor")
    # The numeric bucket omits HP for infinite (Gemstone Crab), variable (Entry Verzik's Nylocas)
    # and lower-bound (Lava beast) values. Keep targets with known defensive levels for sustained DPS.
    # build() writes zero for missing HP so the calculator skips per-kill estimates.
    if number(row.get("hitpoints"), None) is None and any(
            number(row.get(field), None) is None for field in ("defence_level", "magic_level")):
        return []
    if not ids or version and "challenge mode" in version.lower() or stub(row):
        # Challenge Mode variants come from the CoX scaling option applied to the normal stats.
        return []
    if row.get("name") in OWN_PAGE_NAMES:
        row = {**row, "page_name": row["name"]}
    page = row["page_name"].lower()
    if page in ONE_NPC_PAGES:
        if row.get("default_version") is None:
            return []
        version = None
    name = page + (f" ({version.lower()})" if version else "")
    if ids[0] in ROLE_BY_ID:
        name = ROLE_BY_ID[ids[0]]
    elif "warden" in page and version and version.lower() in WARDEN_VERSIONS:
        name = f"{page} ({WARDEN_VERSIONS[version.lower()]})"
    elif ids[0] in TOB_MODE_BY_ID:
        name += f" ({TOB_MODE_BY_ID[ids[0]]})"
    if page == "nylocas vasilias":
        colours = [i for i in ids if i in VASILIAS_COLOURS]
        suffix = f" ({version.lower()})" if version else ""
        return [build(row, [i], f"nylocas vasilias ({VASILIAS_COLOURS[i]}){suffix}", bosses,
                      [COLOUR_TAGS[VASILIAS_COLOURS[i]]]) for i in colours]
    return [build(row, ids, name, bosses)]


# Record keys whose Java field is not simply the camel-case form.
JAVA_NAMES = {"level_cb": "combatLevel", "level_hp": "hitpoints", "level_attack": "attackLevel",
              "level_strength": "strengthLevel", "level_defence": "defenceLevel", "level_magic": "magicLevel",
              "level_ranged": "rangedLevel", "agg_magic": "magicAttackBonus", "flat": "flatArmour"}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--refresh", action="store_true")
    args = parser.parse_args()
    rows = bucket("infobox_monster", FIELDS, "wiki-monsters-full.json", args.refresh, MIN_MONSTER_ROWS)
    bosses = set(category("Category:Bosses", "wiki-bosses.json", args.refresh, MIN_BOSSES))
    monsters = [record for row in rows for record in records(row, bosses)]
    if len(monsters) < MIN_MONSTER_ROWS:
        raise SystemExit(f"Only {len(monsters)} monster variants built; keeping the existing {OUT.name}")
    # The list and per-variant lookup are keyed by name, so names must be unique.
    monsters.sort(key=lambda m: (not m["default_version"], m["name"], m["id"]))
    seen = set()
    for record in monsters:
        if record["name"] in seen:
            record["name"] = f"{record['name']} (npc {record['id']})"
        seen.add(record["name"])
    # The plugin binds records to its model classes by field name, so keys are written in Java camel case.
    monsters = [wiki_api.java_keys(dict(record, attackStyles={style: wiki_api.java_keys(attack)
                                                             for style, attack in record["attackStyles"].items()}),
                                   JAVA_NAMES) for record in monsters]
    payload = {"source": "Old School RuneScape Wiki infobox_monster bucket and Category:Bosses (CC BY-NC-SA 3.0)",
               "retrievedUtc": datetime.datetime.fromtimestamp((CACHE / "wiki-monsters-full.json").stat().st_mtime,
                                                               datetime.timezone.utc).isoformat(),
               "monsters": monsters}
    text = json.dumps(payload, separators=(",", ":"), sort_keys=True)
    wiki_api.write_atomic(OUT, gzip.compress(text.encode("utf-8")), "wb")
    print(f"Wiki monsters: {len(monsters)} variants from {len(rows)} rows; {OUT.stat().st_size} bytes")


if __name__ == "__main__":
    main()
