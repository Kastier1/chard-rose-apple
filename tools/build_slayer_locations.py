#!/usr/bin/env python3
"""Builds src/main/resources/com/combatgearorganizer/slayer/slayer_locations.json.

Input: slayer_areas.json from Slayer Sensei (https://github.com/rRexhepi/slayer-sensei),
which was written from OSRS Wiki pages (CC BY-NC-SA 3.0) and RuneLite world map data (BSD-2).
See NOTICE.md.

Also reads slayer_tasks.json and slayer_tasks_supplement.json from the same folder, when present, for each
task's weakness, attack style, prayer, required items and notable drops (same sources and licence).

Monster variants (level, hitpoints, slayer XP, attack styles, weakness, which places they spawn at, and the defence
stats and attributes the gear-up DPS maths needs) come from
tools/data/wiki_monsters.json, made by tools/fetch_wiki_monsters.py from the OSRS Wiki (CC BY-NC-SA 3.0).
A monster whose spawns are near none of a task's places gets a place of its own made from those spawns
(source "wiki"), named from the wiki's location for them.

Bosses that count for a task (BOSSES, checked against the OSRS Wiki; see the citations there) are listed as monsters of
that task, after the regular ones, each with its lair as its only place (source "boss", BOSS_LAIRS): the entrance the
player walks to, and the quests and skill levels the wiki says it needs. God Wars Dungeon bodyguards are left out.

Usage: python3 tools/build_slayer_locations.py path/to/slayer_areas.json
"""
import json
import re
import sys
from collections import Counter
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/com/combatgearorganizer/slayer/slayer_locations.json"

# Wilderness bounds: x, y, width, height. The first two are RuneLite NpcAggroAreaPlugin's;
# the third covers the Wilderness Slayer Cave, which sits east of the second box, and the fourth the Escape Caves north
# of it (https://oldschool.runescape.wiki/w/Escape_Caves: "an underground multicombat area found in between level 30-42
# Wilderness"; its grizzly bear and poison spider spawns are at 3333-3382, 10247-10294, and nothing else spawns there)
WILDERNESS = [(2944, 3523, 448, 448), (2944, 9918, 320, 442), (3264, 10030, 192, 200), (3264, 10230, 192, 100)]


def in_wilderness(p):
    return any(x <= p[0] < x + w and y <= p[1] < y + h for x, y, w, h in WILDERNESS)


def access_note(access):
    if not access:
        return None
    notes = [a.get("note") for a in (access if isinstance(access, list) else [access]) if a.get("note")]
    return " ".join(notes) or None


def requirements(*accesses):
    """Merges the source's access blocks into one {questsFinished, questsStarted, skills, boostable, diaries} dict (all
    required)."""
    finished, started, skills, diaries, boostable = [], [], {}, [], []
    for access in accesses:
        for a in (access if isinstance(access, list) else [access]) if access else []:
            finished += [q for q in a.get("questsFinished", []) if q not in finished]
            started += [q for q in a.get("questsStarted", []) if q not in started]
            diaries += [d for d in a.get("diaries", []) if d not in diaries]
            boostable += [s for s in a.get("boostable", []) if s not in boostable]
            for skill, level in a.get("skills", {}).items():
                skills[skill] = max(level, skills.get(skill, 0))
    # A quest that must be finished needn't also be listed as started
    started = [q for q in started if q not in finished]
    out = {k: v for k, v in (("questsFinished", finished), ("questsStarted", started), ("skills", skills),
                             ("boostable", [s for s in boostable if s in skills]), ("diaries", diaries)) if v}
    return out or None


# Walkable entrance tiles for guide places whose upstream entrance sits on a blocked object/wall tile
# (verified against Shortest Path's CollisionMap and transports.tsv).
ENTRANCE_FIXES = {
    "karuulm_slayer_dungeon": [1311, 3808, 0],   # Activate Elevator 34359 (Mount Karuulm)
    "ancient_cavern": [2512, 3511, 0],           # Jump-into Whirlpool 25274 (Baxtorian Falls)
    "isle_of_souls": [2310, 2919, 0],            # Enter Cave 40736
    "waterbirth_island": [2523, 3740, 0],        # Enter Cave entrance 8929
    "kalphite_cave": [3321, 3122, 0],            # Enter Cave 30180
    "western_gryphon_dungeon": [3122, 2490, 0],  # Enter Cave entrance 57908
}


def place(label, key, points, entrance, extra, entrance_routable=True):
    # Some entrances can't be pathed to by Shortest Path; leave those without a point so Go is greyed out
    usable_entrance = (ENTRANCE_FIXES.get(key) or entrance) if entrance and entrance_routable is not False else None
    pts = points or ([usable_entrance] if usable_entrance else [])
    out = {
        "key": key,
        "label": label,
        "points": [p for p in pts if not in_wilderness(p)],
        "wildernessPoints": [p for p in pts if in_wilderness(p)],
    }
    out.update({k: v for k, v in extra.items() if v is not None})
    return out


WIKI = Path(__file__).resolve().parent / "data" / "wiki_monsters.json"
# Task names whose wiki slayer category is spelled differently
CATEGORY_ALIASES = {
    "aquanites": "aquanite",
    "aviansies": "aviansie",
    "custodian stalkers": "custodian stalker",
    "fleshcrawlers": "flesh crawlers",
}
# Not killed on a normal task: Arceuus reanimations, Leagues echoes, quest/minigame rematches
NOT_A_TASK_KILL = re.compile(r"^reanimated |\((echo|hard)\)", re.IGNORECASE)
# Wiki pages of the same monster that aren't fought on a task: the PvM Arena copies of bosses ("Kree'arra (PvM Arena)"),
# the Temple Trekking minigame's encounters ("Zombie (Temple Trekking)"), and the Varrock Palace quest instance of
# Defender of Varrock ("Armoured zombie (Defender of Varrock)", every spawn at x 3900+, y 4900+: an instance)
NOT_A_TASK_PAGE = re.compile(r"\((PvM Arena|Temple Trekking|Defender of Varrock)\)$", re.IGNORECASE)
# Versions only fought during a quest or a minigame ("Vorkath": "Dragon Slayer II" beside "Post-quest"; "Amoxliatl":
# "Quest"; "Dire Wolf": "Meat and Greet", the 10-hitpoint wolves Dire Wolf Alpha summons in the quest; "Pirate": "Cabin
# Fever"; "Blessed spider": "Song of the Elves"), which would widen the level, hitpoints and XP ranges with a fight the
# player can't have on a task
QUEST_VERSIONS = {"quest", "dragon slayer ii", "meat and greet", "cabin fever", "song of the elves"}
# ...and the same said in brackets after the level or style: "Level 50 (In Aid of the Myreque)", "Level 119 (Sins of
# the Father)", "Level 90 (Temple Trekking)", "Ranger (Quest)", "Level 66 (Contact!)", "Melee (invasion)"
QUEST_VERSIONS_IN_BRACKETS = {"quest", "temple trekking", "in aid of the myreque", "sins of the father",
                              "beneath cursed sands", "contact!", "invasion"}


def quest_version(anchor):
    """Whether a wiki version anchor is a quest's or minigame's version of the monster (QUEST_VERSIONS)."""
    anchor = (anchor or "").strip().lower()
    bracket = re.search(r"\(([^)]*)\)$", anchor)
    return anchor in QUEST_VERSIONS or bool(bracket and bracket.group(1) in QUEST_VERSIONS_IN_BRACKETS)


# Spawn spots of a page that are another version than the one that counts, so they are no place for the task:
# (wiki page, spot name) -> evidence. Their points are left out of the monster's spawns everywhere.
NOT_A_TASK_SPOT = {
    # https://oldschool.runescape.wiki/w/Mourner: the Arandar LocLine is "levels = 11", the version with "slayxp1 =
    # None" and "cat1 = None"; only the level 108 Mourners in the Mourner Tunnels count as elves
    ("Mourner", "Arandar"): "the level 11 Mourners, which give no Slayer XP and aren't elves for a task",
    # Spawns no one can reach. https://oldschool.runescape.wiki/w/Isle_of_Serpents: "an inaccessible island ... It
    # cannot be moored on."
    ("Giant Rock Crab", "Isle of Serpents"): "an island players can't reach",
}
# A variant belongs to a place when one of its spawns is this close (tiles) to one of the place's points
NEAR = 40
# Most dungeons sit 6400 tiles north of their entrance on the world map; an entrance-only place gets a looser match
UNDERGROUND_OFFSET = 6400
NEAR_UNDERGROUND = 100
# Big dungeons whose only known point is an entrance far from where the monsters are
NEAR_UNDERGROUND_WIDE = {"neypotzli": 250, "karuulm_slayer_dungeon": 250}
# Distance matches that land on a neighbouring place where the monster doesn't spawn, each checked against the
# monster's spawn spots in tools/data/wiki_monsters.json (named spots go by name, distance_spawns; these are the
# matches by distance to a place's own spots that are still wrong)
NOT_AT = {
    # Wide matches that land on a neighbouring dungeon: Frost Nagua live in the Ruins of Tapoyauik, and Earthen Nagua in
    # the Tonali Cavern under the Crypt of Tonali (wiki Earthen_Nagua: "found in the Tonali Cavern"), not in Neypotzli
    ("Frost Nagua", "neypotzli"), ("Earthen Nagua", "neypotzli"),
    # The KBD lair's map icon sits above the Lava Maze Dungeon, whose black dragons are listed there already
    ("Black dragon", "king_black_dragon_lair"),
    # https://oldschool.runescape.wiki/w/Slayer_task/Monkeys: Maniacal monkeys live only in Kruk's Dungeon (its two
    # "Kruk's Dungeon" spots), which is beside the Ape Atoll Dungeon's spots, not in it; Monkey Zombies only in the Ape
    # Atoll Dungeon and the Temple of Marimbo Dungeon; Monkey Archers only in Marim and at the Marim gates
    ("Maniacal monkey", "ape_atoll_dungeon"), ("Monkey Zombie", "wiki_kruk_s_dungeon_upper_level"),
    ("Monkey Archer", "temple_of_marimbo"),
    # Zogres and skogres live only at Jiggig and in its dungeon, and the Enclave guard only in Gu'Tanoth (their only
    # wiki spots); Gu'Tanoth, Jiggig, the Feldip Hills and west of Yanille are each other's neighbours
    ("Zogre", "gutanoth"), ("Skogre", "gutanoth"), ("Enclave guard", "jiggig"),
    # Ogre and Ogre chieftain: no Jiggig spot on either page (the chieftain: Eastern Feldip Hills, Gu'Tanoth, Ogre
    # Enclave; the Ogre: Feldip Hills, Gu'Tanoth, West of Yanille and others), and Slayer_task/Ogres puts only skogres
    # and zogres at Jiggig. Their Gu'Tanoth (2505,3032; 2510,3044) and West of Yanille (2497,3089) spawns are within
    # NEAR of Jiggig's one point (2467,3049).
    ("Ogre", "jiggig"), ("Ogre chieftain", "jiggig"),
    # Wolf: "Northern side of the Hailstorm Mountains" (wiki Wolf, level 64); White wolf: "The Proudspire" (wiki White
    # wolf, level 38). The two spots are neighbours, each only the one monster's
    ("Wolf", "wiki_the_proudspire"), ("White wolf", "wiki_northern_side_of_the_hailstorm_mountains"),
    # Poison Scorpion: only "Near North Brimhaven mine" and "Taverley Dungeon"; the Dwarven Mine spot it matched is
    # the Dwarves task's
    ("Poison Scorpion", "dwarven_mine"),
    # Chaos dwarf: Taverley Dungeon and three Wilderness spots; Dwarf gang member: only the Dwarven Mine
    ("Chaos dwarf", "dwarven_mine"), ("Dwarf gang member", "taverley_dungeon"),
    # Guard (Prifddinas): only "Prifddinas" and "Prifddinas upper level", not the Iorwerth Dungeon under the city
    ("Guard", "iorwerth_dungeon"),
    # Vyrewatch: only Meiyerditch, Slepe and Darkmeyer; the Haunted Woods, east of Burgh de Rott and Ver Sinhaza are
    # other vampyres' spots near them
    ("Vyrewatch", "haunted_woods"), ("Vyrewatch", "east_of_burgh_de_rott"), ("Vyrewatch", "ver_sinhaza"),
    # Penguin: only the Ardougne Zoo and (north and north-west of) Miscellania, not the Rooster's spots
    ("Penguin", "wiki_rooster"),
    # The level 158 and 182 Zarosian spiritual creatures (wiki version "Zaros", named with a capital) are only in the
    # God Wars Dungeon's Ancient Prison (wiki God_Wars_Dungeon: Nex's area), never in the Wilderness God Wars Dungeon
    ("Spiritual Ranger", "wilderness_god_wars_dungeon"), ("Spiritual Warrior", "wilderness_god_wars_dungeon"),
    ("Spiritual Mage", "wilderness_god_wars_dungeon"),
}
# Other names the wiki gives a guide place's spawn spots, by place key: own_places matches a spot named so as that place.
# https://oldschool.runescape.wiki/w/Crypt_of_Tonali: "The Tonali Cavern is an area beneath the crypt filled with
# monsters, including earthen nagua"; https://oldschool.runescape.wiki/w/Wyrmscraig: the wyrms and mountain trolls of
# the guide's "Wyrmscraig" are the wiki's "Wyrmscraig Cavern" spots
# https://oldschool.runescape.wiki/w/Corsair_Cove_Dungeon: "aka = Myths' Guild dungeon", "mainly inhabited by ogresses"
PLACE_ALIASES = {"crypt_of_tonali": ["Tonali Cavern"], "wyrmscraig": ["Wyrmscraig Cavern"],
                 "myths_guild_dungeon": ["Corsair Cove Dungeon"]}
# Guide places whose only point is an entrance that isn't the way to the monsters, so fill_from_spawns gives them their
# monsters' spawn points instead: (task, place key) -> evidence
SPAWNS_OVER_ENTRANCE = {
    # The guide's point (2456,2847) is the Myths' Guild; the wiki: "the western caves are part of the Myths' Guild",
    # while "The eastern side of the dungeon is accessible to all players. It only contains Ogress Warriors, Ogress
    # Shamans" (the entrance is at Corsair Cove, 2523,2861)
    ("Ogres", "myths_guild_dungeon"): "the ogresses live in the eastern side, reached from Corsair Cove, not through "
                                      "the Myths' Guild",
    # Upstream entrance (1636,3673) is inside the solid 3x3 Kourend Castle statue (unreachable in Shortest Path);
    # Skeletons spawn inside the Catacombs at 1638-1642, 10045-10054 (just like every other Catacombs task)
    ("Skeletons", "catacombs_of_kourend"): "entrance tile is inside the Kourend statue; use Catacombs skeleton spawns",
    # Bottom-floor Karuulm tasks (plane 0): use inside dungeon spawns; upper-floor tasks use ENTRANCE_FIXES elevator
    ("Hellhounds", "karuulm_slayer_dungeon"): "entrance tile is inside the Karuulm elevator; use plane-0 dungeon spawns",
    ("Hydras", "karuulm_slayer_dungeon"): "entrance tile is inside the Karuulm elevator; use plane-0 dungeon spawns",
    ("Wyrms", "karuulm_slayer_dungeon"): "entrance tile is inside the Karuulm elevator; use plane-0 dungeon spawns",
    # Upstream Uzer Mastaba entrance (3490,3021) is inside the solid mastaba; Shortest Path routes through 3485,3023
    ("Scabarites", "uzer_mastaba"): "entrance tile is inside the mastaba; use inside Uzer Mastaba spawns",
    # Upstream Iorwerth Dungeon entrance (3224,6044) is blocked; Shortest Path routes through 3225,6046 -> 3225,12445
    ("Bloodveld", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    ("Dark beasts", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    ("Elves", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    ("Kurask", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    ("Moss giants", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    ("Nechryael", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    ("Waterfiends", "iorwerth_dungeon"): "entrance tile is blocked; use inside Iorwerth Dungeon spawns",
    # Upstream Charred Dungeon entrance (2637,2416) is blocked; Shortest Path routes through 2637,2414 -> 2683,8877
    ("Black demons", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
    ("Black dragons", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
    ("Fire giants", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
    ("Hellhounds", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
    ("Nechryael", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
    ("Red dragons", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
    ("Wyrms", "charred_dungeon"): "entrance tile is blocked; use inside Charred Dungeon spawns",
}
MELEE_WORDS = {"melee", "stab", "slash", "crush"}


def attack_types(styles):
    """Wiki attack styles ("Slash", "Magical ranged", "All", "Dragonfire") -> melee / ranged / magic, in order."""
    out = []
    for raw in styles:
        s = raw.lower().strip()
        if s == "all":
            for kind in ("melee", "ranged", "magic"):
                if kind not in out:
                    out.append(kind)
            continue
        kind = ("magic" if "magic" in s else "ranged" if "ranged" in s or "range" in s
                else "melee" if s in MELEE_WORDS or "melee" in s else None)
        if kind and kind not in out:
            out.append(kind)
    return out


def span(values):
    values = sorted(v for v in values if v is not None)
    return [values[0], values[-1]] if values else None


# A guide entrance that is only a spot on the surface place's own map (its infobox map, or the first kill spot), not
# the way down into a dungeon: no underground match from it (Mort'ton, Lumbridge, Molch and Darkmeyer are towns and
# swamps, not the tops of the dungeons 6400 tiles north of them)
SURFACE_ENTRANCE = re.compile(r"infobox map|first kill spot", re.IGNORECASE)


class PlacePoints(dict):
    """location key -> every point known for that place (place_points), with .entrances: key -> the place's dungeon
    entrance, for the underground match (places_for)."""

    def __init__(self, points, entrances, any_entrances):
        super().__init__(points)
        self.entrances = entrances
        self.any_entrances = any_entrances


def dungeon_entrance(entrance, source):
    """The entrance when it is the way into a dungeon: on the surface, and not a surface place's map spot."""
    if not entrance or entrance[1] >= UNDERGROUND_OFFSET or SURFACE_ENTRANCE.search(source or ""):
        return None
    return entrance


def place_points(data, locations):
    """location key -> every point known for that place: each task's spawn spots there, plus the entrance."""
    points, entrances, any_entrances = {}, {}, {}
    for key, loc in locations.items():
        pts = points.setdefault(key, [])
        if loc.get("entrance"):
            pts.append(loc["entrance"])
            any_entrances.setdefault(key, []).append(loc["entrance"])
            if dungeon_entrance(loc["entrance"], loc.get("entranceSource")):
                entrances[key] = loc["entrance"]
        for per_task in loc.get("tasks", []):
            pts += per_task.get("spots") or []
    for t in data["wildernessTaskLocations"]:
        for p in t.get("places", []):
            pts = points.setdefault(p["key"], [])
            pts += (p.get("spots") or []) + ([p["entrance"]] if p.get("entrance") else [])
            if p.get("entrance"):
                any_entrances.setdefault(p["key"], []).append(p["entrance"])
            if p.get("entrance") and dungeon_entrance(p["entrance"], p.get("entranceSource")):
                entrances.setdefault(p["key"], p["entrance"])
    return PlacePoints(points, entrances, any_entrances)


def near(spawns, points, radius, dy=0):
    return any(sp[2] == pt[2] and abs(sp[0] - pt[0]) <= radius and abs(sp[1] - (pt[1] + dy)) <= radius
               for sp in spawns for pt in points)


def places_for(spawns, places, all_points, named_spawns=()):
    """Keys of the places some of these spawns are within NEAR of, or, for a place known only by a dungeon entrance
    (PlacePoints.entrances), within NEAR_UNDERGROUND of that entrance moved UNDERGROUND_OFFSET north.

    named_spawns (distance_spawns) are the spawns of spots the wiki names like a listed place: they go to that place by
    name, and to another place only when within NEAR of that place's own spawn spots for this task, never of its
    entrance or of other tasks' spots there (the Lizardman Caves' entrance is in the Lizardman Settlement, the Shade
    Catacombs' in Mort'ton, and the Dwarven Mine's spots for the Dwarves task are no place for a chaos dwarf)."""
    keys = []
    entrances = getattr(all_points, "entrances", {})
    any_entrances = getattr(all_points, "any_entrances", {})
    for pl in places:
        if pl.get("source") == BOSS_SOURCE:
            continue  # a boss's lair is for the boss alone
        pts = all_points.get(pl["key"]) or (pl["points"] + pl["wildernessPoints"])
        own = [pt for pt in pl["points"] + pl["wildernessPoints"] if pt not in any_entrances.get(pl["key"], [])]
        entrance = entrances.get(pl["key"])
        if near(spawns, pts, NEAR) or near(named_spawns, own, NEAR):
            keys.append(pl["key"])
        # A place made from wiki spawns is where the monsters are, not an entrance, so no looser underground match
        elif entrance and pl.get("source") != WIKI_SOURCE and all(pt[1] < UNDERGROUND_OFFSET for pt in pts) and near(
                spawns, [entrance], NEAR_UNDERGROUND_WIDE.get(pl["key"], NEAR_UNDERGROUND), UNDERGROUND_OFFSET):
            keys.append(pl["key"])
    return keys


def distance_spawns(pages, wiki, listed):
    """The monster's spawn points split for places_for: (those of the unnamed spots and of the spots the wiki names
    like none of the listed places (place_index), those of the spots named like one). A named spot is that place, not
    its neighbours: the Shade Catacombs' shades aren't at Mort'ton above them, the Dwarven Mine's dwarf gang members
    aren't in Taverley Dungeon next door. Spots that are no place to go (NOT_A_GO_SPOT: an instance, or only during a
    quest, like the Iorwerth Camp in Prifddinas during Song of the Elves) match nothing by distance."""
    free, named = [], []
    for loc, pts in spawn_groups(pages, wiki):
        if loc and NOT_A_GO_SPOT.search(loc):
            continue
        (named if loc and own_places(listed, loc) else free).extend(pts)
    return free, named


RARITY = re.compile(r"~?\s*([\d,.]+)\s*/\s*([\d,.]+)")
# Shared tables (rare drop table, gems, herbs, seeds, runes) rather than this monster's own drops
GENERIC_DROP = re.compile(r"(seed|spore)$|^grimy |^uncut |^clue scroll|talisman$| rune$|^coins$"
                          r"| key$|^looting bag note$|^trouver parchment$|casket", re.IGNORECASE)
ALWAYS_SHOWN = re.compile(r"bones$|ashes$", re.IGNORECASE)
GENERIC_KEEP = {"Long bone", "Curved bone"}
RARE = 1 / 400
MAX_DROPS = 10


def chance(rarity):
    m = RARITY.match(rarity or "")
    if not m:
        return {"Rare": 1 / 1000, "Very rare": 1 / 5000}.get(rarity)
    lo, hi = (float(x.replace(",", "")) for x in m.groups())
    return lo / hi if hi else None


# Items worth carrying for a monster, from the OSRS Wiki's rules for each (see carry_for).
DEMONIC_ASHES = {"fiendish ashes", "vile ashes", "malicious ashes", "abyssal ashes", "infernal ashes"}
# Valuable bones worth banking with the Heavy bonesack (Rag and Bone Man III, holds 28 bones of any type; wiki
# Heavy_bonesack highlights dragons, wyverns, Dagannoth Kings, Vorkath, Alchemical Hydra, plus similar high-value bones)
VALUABLE_BONES = {
    "dragon bones", "wyvern bones", "dagannoth bones", "superior dragon bones", "hydra bones",
    "frost dragon bones", "lava dragon bones", "drake bones", "wyrm bones", "strykewyrm bones",
}
# The ash sanctifier works on every demon's ashes except Skotizo's
NO_ASH_SANCTIFIER = {"Skotizo"}
# The herb sack holds the fifteen grimy normal herbs only (not cleaned, noted or quest herbs)
SACK_HERBS = ("guam leaf", "marrentill", "tarromin", "harralander", "ranarr weed", "toadflax", "irit leaf", "avantoe",
              "kwuarm", "huasca", "snapdragon", "cadantine", "lantadyme", "dwarf weed", "torstol")
# Things named like seeds that aren't farming seeds, so don't go in the seed box
NOT_SEEDS = {"crystal teleport seed", "enhanced crystal teleport seed"}
CARRY_BY_DROP = [
    # key, what the drop looks like, suggest when it drops at least once in this many kills
    ("herbSack", re.compile(r"^grimy (%s)$" % "|".join(SACK_HERBS), re.IGNORECASE), 30),
    # Seeds and spores (mushroom, seaweed); plural "seeds" are ammunition like adamant seeds
    ("seedBox", re.compile(r"\b(seed|spore)$", re.IGNORECASE), 30),
    ("gemBag", re.compile(r"^uncut (sapphire|emerald|ruby|diamond|dragonstone)$", re.IGNORECASE), 50),
    ("soulBearer", re.compile(r"^ensouled .* head$", re.IGNORECASE), 50),
]
# Unstackable high-alch equipment drops (at least 2,000 GP High Alch value) worth bringing High Alchemy for
ALCH_GEAR = re.compile(
    r"^(?:(?:Rune|Adamant|Mithril|Dragon|Mystic|Granite|Lava|Splitbark|Black|Blue|Red)\s+"
    r"(?:full helm|med helm|platebody|chainbody|platelegs|plateskirt|kiteshield|sq shield|scimitar|longsword|sword|"
    r"2h sword|battleaxe|warhammer|mace|halberd|dagger|spear|hasta|axe|pickaxe|boots|gloves|shield|maul|legs|body|helm|"
    r"hat|robe top|robe bottom|air staff|water staff|earth staff|fire staff|lava staff|mud staff|steam staff|"
    r"smoke staff|dust staff|mist staff|d'hide body|d'hide chaps|d'hide vambs?|d'hide vambraces|crossbow)"
    r"|(?:Air|Water|Earth|Fire|Lava|Mud|Steam|Smoke|Dust|Mist)?\s*battlestaff"
    r"|Runite\s+limbs"
    r"|Mystic\s+robe\s+(?:top|bottom)(?:\s+\([^)]+\))?)$",
    re.IGNORECASE,
)
MIN_ALCH_VALUE = 2000
ALCH_EVERY = 15
# Breath attacks that a shield or potion protects against (wiki Dragonfire page). Dragonfire: an anti-dragon shield
# (or dragonfire shield, ward, ancient wyvern shield) and/or an antifire potion. Wyverns' icy breath: only an elemental,
# mind, dragonfire or ancient wyvern shield; an anti-dragon shield and antifire potions do nothing.
BREATH_CARRY = [("Dragonfire", "dragonfire"), ("Icy breath", "wyvernShield")]
# Drakes' volcanic breath counts as dragonfire, but they don't need protection: a step aside dodges it (wiki Drake page)
NO_BREATH_PROTECTION = {"Drake"}
CARRY_KEYS = ({"bonecrusher", "heavyBonesack", "ashSanctifier", "ectoplasmator", "highAlchemy",
               "rockHammer", "iceCooler", "bagOfSalt", "fungicideSpray", "fishingExplosive", "slayerBell",
               "crystalChime", "bugLantern", "mirrorShield", "witchwoodIcon", "slayerGloves", "insulatedBoots",
               "bootsOfStone", "nosePeg", "earmuffs", "facemask", "spinyHelmet"}
              | {k for _, k in BREATH_CARRY}
              | {k for k, _, _ in CARRY_BY_DROP})


def drop_rate(rows, pattern, min_ha=0):
    """About how many matching drops per kill, for the best version in one page's drop rows.

    A page with several versions (e.g. the Catacombs one) lists each version's table one after another, so a new table
    starts when the first matching item comes round again; the tables are rated on their own, not added together.
    """
    best, rate, seen, first = 0.0, 0.0, set(), None
    for row in rows:
        item, rarity = row[0], row[1]
        ha = row[3] if len(row) > 3 else 0
        if ha < min_ha or not pattern.search(item) or item.lower() in NOT_SEEDS:
            continue
        if item == first:
            best, rate, seen = max(best, rate), 0.0, set()
        first = first or item
        if (item, rarity) not in seen:
            seen.add((item, rarity))
            rate += 1.0 if rarity == "Always" else (chance(rarity) or 0)
    return max(best, rate)


def carry_for(pages, wiki):
    """Protection, prayer and storage items worth an inventory slot for this monster.

    Dragonfire protection: a wiki attack style of any version is "Dragonfire" (or "Icy breath" for wyverns), except
    for drakes.
    Bonecrusher: always drops bones (the data counts no tertiary bones: long and curved bones aren't "...bones").
    Ash sanctifier: always drops demonic ashes, except Skotizo. Ectoplasmator: the monster is spectral. Sacks and bags:
    the drop turns up often enough, counted per kill from the drop table. High Alchemy: equipment drops worth at least
    2,000 GP high alch turn up at least 1 in 15 kills. A monster with several pages or versions counts its best one, so
    versions aren't added together.
    """
    drops = [r for p in sorted(pages) for r in wiki.get("drops", {}).get(p, [])]
    always = {r[0].lower() for r in drops if r[1] == "Always"}
    carry = []
    styles = {s for m in wiki.get("monsters", []) if m["page_name"] in pages for s in m.get("attack_style", [])}
    if not set(pages) & NO_BREATH_PROTECTION:
        carry += [{"item": key} for style, key in BREATH_CARRY if style in styles]
    if any(i.endswith("bones") for i in always):
        carry.append({"item": "bonecrusher"})
    if always & VALUABLE_BONES:
        carry.append({"item": "heavyBonesack"})
    if always & DEMONIC_ASHES and not set(pages) & NO_ASH_SANCTIFIER:
        carry.append({"item": "ashSanctifier"})
    if any("spectral" in wiki.get("attributes", {}).get(p, []) for p in pages):
        carry.append({"item": "ectoplasmator"})
    for key, pattern, every in CARRY_BY_DROP:
        best = max((drop_rate(wiki.get("drops", {}).get(p, []), pattern) for p in pages), default=0.0)
        if best >= 1 / every:
            carry.append({"item": key, "per": max(1, round(1 / best))})
    alch_best = max((drop_rate(wiki.get("drops", {}).get(p, []), ALCH_GEAR, MIN_ALCH_VALUE) for p in pages), default=0.0)
    if alch_best >= 1 / ALCH_EVERY:
        carry.append({"item": "highAlchemy", "per": max(1, round(1 / alch_best))})
    return carry


def generic_items(wiki):
    """Rare items that turn up on dozens of monsters: the shared drop tables."""
    count = Counter()
    for rows in wiki.get("drops", {}).values():
        count.update({r[0] for r in rows if (chance(r[1]) or 1) <= RARE})
    return {item for item, n in count.items() if n >= 50 and item not in GENERIC_KEEP}


def in_game_name(item):
    for suffix in (" (item)", " (pet)"):
        if item.endswith(suffix):
            return item[:-len(suffix)]
    return item


# Drops that are a bag of other drops, each with its own wiki drop table. https://oldschool.runescape.wiki/w/Unsired:
# "The unsired is a drop from the Abyssal Sire ... it can be offered to the Font of Consumption ... for one of the
# following rewards" (the bludgeon pieces, abyssal dagger, whip, head, Jar of miasma, orphan). Each reward is listed on
# the dropping monster too, at the bag's rate times the reward's.
DROP_CONTENTS = {"Unsired"}


def rate_text(p):
    """1/206.5, written the way the wiki writes a rate (thousands with a comma, at most one decimal)."""
    n = round(1 / p, 1)
    return "1/" + (f"{n:,.0f}" if n == int(n) else f"{n:,.1f}")


def drop_rows(page, wiki):
    """A page's drop rows, with each DROP_CONTENTS bag followed by what comes out of it (its rate times the bag's)."""
    rows = []
    for row in wiki.get("drops", {}).get(page, []):
        rows.append(row)
        item, rarity = row[0], row[1]
        bag = chance(rarity)
        if item in DROP_CONTENTS and bag:
            for sub, sub_rarity, _alt, value, low, high in wiki.get("drops", {}).get(item, []):
                p = chance(sub_rarity)
                if p:
                    # The bag's own alternative rate is for players who already have its pet, not an on-task rate
                    rows.append([sub, rate_text(bag * p), "", value, low, high])
    return rows


def drops_for(pages, wiki, generic):
    """A monster's own rare drops and collection log slots (rarest first), and what it always drops."""
    clog = {n.lower() for n in wiki.get("collection_log_items", [])}
    best, always = {}, []
    for page in sorted(pages):
        for item, rarity, alt, value, low, high in drop_rows(page, wiki):
            if rarity == "Always":
                if ALWAYS_SHOWN.search(item) and item not in always:
                    always.append(item)
                continue
            in_log = item.lower() in clog
            # The shared rare drop table has log slots too (dragon spear), but they'd fill every monster's list
            if item in generic or (not in_log and GENERIC_DROP.search(item)):
                continue
            p = chance(rarity)
            p_alt = chance(alt)
            if p is None or (not in_log and min(p, p_alt or p) > RARE):
                continue
            # The wiki adds "(item)" to tell an item from a monster of the same name ("Crawling hand (item)"); the
            # game, and so the collection log, calls it "Crawling hand"
            drop = {"item": in_game_name(item), "rarity": rarity}
            # Stack size, for the icon's number: only when it can be more than one
            if isinstance(high, (int, float)) and high > 1:
                drop["quantity"] = [int(low or high), int(high)]
            if in_log:
                drop["clog"] = True
            if p_alt and p_alt > p:
                drop["onTask"] = alt
            key = max(p, p_alt or 0)
            if item not in best or key > best[item][0]:
                best[item] = (key, drop)
    rare = [d for _, d in sorted(best.values(), key=lambda kd: (kd[0], kd[1]["item"]))][:MAX_DROPS]
    return rare, always


def task_monsters(task_name, wiki):
    """monster name -> its wiki versions that count for this task, in the wiki data's order.

    Leaves out the God Wars Dungeon bodyguards, and bosses that aren't in BOSSES for this task (the wiki's category for
    a boss can be wider than what counts); a boss in BOSSES for the task is found by name even outside the category.
    """
    category = CATEGORY_ALIASES.get(task_name.lower(), task_name.lower())
    league_only = set(wiki.get("superiors_league_only", []))
    bosses = bosses_of(task_name)
    by_name = {}
    for m in wiki["monsters"]:
        categories = [c.lower() for c in m.get("slayer_category", [])]
        if m["name"] not in bosses and (category not in categories or "bosses" in categories):
            continue
        if m["name"] in GWD_MINIONS | BOSS_FIGHT_MINIONS | ONE_TIME_FIGHTS or NOT_A_TASK_KILL.search(m["name"]) or NOT_A_TASK_PAGE.search(m["page_name"]):
            continue
        if quest_version(m.get("version_anchor")):
            continue
        if not m.get("combat_level") or m["page_name"] in league_only:
            continue
        by_name.setdefault(m["name"], []).append(m)
    return by_name


def is_superior(name, pages, wiki):
    return bool(pages.intersection(wiki["superiors"])) or name in wiki["superiors"]


def is_boss(name, task_name):
    return name in bosses_of(task_name)


def spawns_of(pages, wiki):
    """The monster's spawn points over its pages, without the NOT_A_TASK_SPOT ones."""
    out = []
    for p in sorted(pages):
        left_out = {tuple(pt) for loc, pts in wiki.get("spawn_locations", {}).get(p, [])
                    if (p, loc) in NOT_A_TASK_SPOT for pt in pts}
        out += [pt for pt in wiki["spawns"].get(p, []) if tuple(pt) not in left_out]
    return out


def places_of(name, spawns, named_spawns, places, all_points):
    return [k for k in places_for(spawns, places, all_points, named_spawns) if (name, k) not in NOT_AT]


# Places made from a monster's own wiki spawn points, for monsters that live away from every listed place
WIKI_SOURCE = "wiki"
# A monster spread over more named spots than this gets one place for them all (Go picks the nearest)
WIKI_MAX_SPOTS = 3
WIKI_NOTE = "Spawn points from the OSRS Wiki."
# The label ending of a monster's place for all its spots, past WIKI_MAX_SPOTS
SEVERAL = " (several places)"
# wiki_places' note (and label) for a several-places place's copy on Krystilia's list, which keeps only the
# Wilderness spots (not bundled)
WILD_NOTE = "_wildernessNote"
NO_ACCESS_NOTE = "The data has no access details for this place."
# Access for wiki locations no guide place is named like, checked on the wiki (keyed by name_keys' first form)
WIKI_ACCESS = {
    # https://oldschool.runescape.wiki/w/Slayer_task/Monkeys, Maniacal monkey in Kruk's Dungeon: "Requires partial
    # completion of Monkey Madness II"
    "kruksdungeonlowerlevel": {"questsStarted": ["MONKEY_MADNESS_II"]},
    "kruksdungeonupperlevel": {"questsStarted": ["MONKEY_MADNESS_II"]},
    # "They can be found throughout the Ancient Guthixian Temple after completion of the quest."
    "ancientguthixiantemple": {"questsFinished": ["WHILE_GUTHIX_SLEEPS"]},
    # The Guard dog page's own spot name says it: "Brimhaven, Black Arm Gang hideout (requires having started Heroes'
    # Quest)"
    "brimhavenblackarmganghideoutrequireshavingstartedheroesquest": {"questsStarted": ["HEROES_QUEST"]},
    # https://oldschool.runescape.wiki/w/Prifddinas: "In order to enter the city, the quest Song of the Elves must be
    # completed"; Slayer_task/Elves, Guards: "available after Song of the Elves"
    "prifddinas": {"questsFinished": ["SONG_OF_THE_ELVES"]},
    "prifddinasupperlevel": {"questsFinished": ["SONG_OF_THE_ELVES"]},
    "prifddinascrwysdistrict": {"questsFinished": ["SONG_OF_THE_ELVES"]},
    # https://oldschool.runescape.wiki/w/Piscatoris_Fishing_Colony: "Swan Song must be partially completed in order to
    # enter the colony, though the area will be instanced until the quest is completed"; the skeleton mages live there
    # after it
    "piscatorisfishingcolony": {"questsFinished": ["SWAN_SONG"]},
    # https://oldschool.runescape.wiki/w/Tonali_Cavern: "Accessing it requires completion of the The Final Dawn quest"
    # (the guide's crypt_of_tonali carries the same gate)
    "tonalicavern": {"questsFinished": ["THE_FINAL_DAWN"]},
    "tonalicavernmoonchamber": {"questsFinished": ["THE_FINAL_DAWN"]},
    "tonalicavernsouthernchamber": {"questsFinished": ["THE_FINAL_DAWN"]},
    "tonalicaverncentralsection": {"questsFinished": ["THE_FINAL_DAWN"]},
    "cryptoftonali": {"questsFinished": ["THE_FINAL_DAWN"]},
    # https://oldschool.runescape.wiki/w/Melzar%27s_Maze: "To enter the building, players must obtain the Maze key ...
    # during the quest" (Dragon Slayer I); the guide's melzars_maze carries the same gate
    "melzarsmazebasement": {"questsStarted": ["DRAGON_SLAYER_I"]},
    "melzarsmazebasementfloor": {"questsStarted": ["DRAGON_SLAYER_I"]},
    # The Dire Wolf page's spot name says it: "Wolf Den (after completing Meat and Greet)"
    "wolfdenaftercompletingmeatandgreet": {"questsFinished": ["MEAT_AND_GREET"]},
    # Islands reached only by boat, each "{{SCP|Sailing|N}}" on its wiki page, not boostable: Charred_Island ("Docking
    # here requires level 60 Sailing, unboosted"), Wintumber_Island ("requires 63 Sailing, unboosted, to moor on"),
    # Tear_of_the_Soul ("Level 61 Sailing is required to moor at the island (not boostable)")
    "charredisland": {"skills": {"SAILING": 60}},
    "wintumberisland": {"skills": {"SAILING": 63}},
    "tearofthesoul": {"skills": {"SAILING": 61}},
}
# A note for wiki locations whose Go point needs explaining (keyed like WIKI_ACCESS)
WIKI_SPOT_NOTES = {
    # https://oldschool.runescape.wiki/w/Mogre_(sea): "found in the Ardent Ocean ... Any boat with an adamant keel or
    # better will not take any damage from mogres"; these LocLines are sea straits
    "kharazistraitsouthofthekharazijungle": "Sea mogres, fought from a boat: the points are open water.",
    "straitofkhazardsoutheastofportkhazard": "Sea mogres, fought from a boat: the points are open water.",
    "mudskippersoundsouthofmusapoint": "Sea mogres, fought from a boat: the points are open water.",
}
# Wiki spots that get a card of their own even though their name reads as beside a listed place (keyed like
# WIKI_ACCESS). Mogre_(sea)'s "Mudskipper Sound - south of Musa Point" is open sea fought from a boat, with no quest;
# folded into the guide's land "Mudskipper Point" it took that card's Skippy and the Mogres gate and had no boat note
OWN_CARD_SPOTS = {"mudskippersoundsouthofmusapoint"}
# A requirement the wiki puts in a spot's name, said by the place's requirements instead of its label
SPOT_REQUIREMENT = re.compile(r"\s*\((?:requires|after completing) [^)]*\)$", re.IGNORECASE)


# God Wars Dungeon bodyguards: they only appear in their general's room and are killed as part of the boss fight, so
# they aren't listed as monsters for a task even where the wiki puts them in its category (Tstanon Karlak under greater
# demons). Each wiki page says "<name> is one of <general>'s bodyguards", e.g.
# https://oldschool.runescape.wiki/w/Tstanon_Karlak, https://oldschool.runescape.wiki/w/Wingman_Skree,
# https://oldschool.runescape.wiki/w/Sergeant_Strongstack, https://oldschool.runescape.wiki/w/Starlight. Nex's
# generals (https://oldschool.runescape.wiki/w/Nex) are left out the same way.
GWD_MINIONS = {
    "Tstanon Karlak", "Zakl'n Gritch", "Balfrug Kreeyath",  # K'ril Tsutsaroth
    "Wingman Skree", "Flockleader Geerin", "Flight Kilisa",  # Kree'arra
    "Sergeant Strongstack", "Sergeant Grimspike", "Sergeant Steelwill",  # General Graardor
    "Starlight", "Growler", "Bree",  # Commander Zilyana
    "Fumus", "Umbra", "Cruor", "Glacies",  # Nex
}
# Monsters that only appear in a boss fight and don't count down the task:
# https://oldschool.runescape.wiki/w/Acidic_Araxyte "hatch from green eggs during the battle with Araxxor ... Araxxor's
# minions and eggs are considered by the game to be part of an araxyte task without decrementing the task count"
BOSS_FIGHT_MINIONS = {"Acidic Araxyte"}
# Fights a player has once per account, during a quest or miniquest, so never a place to go on a task (each wiki page
# says so). (Porazdir is left out of BOSSES for a different reason, given there.)
ONE_TIME_FIGHTS = {
    # Slayer_task/Black_demons: "Kolodion can only be killed once during the Mage Arena miniquest"
    "Kolodion",
    # Dad: "players must fight [him] during the Troll Stronghold quest"; Arrg: "can only be fought during the quest"
    # (Troll Romance). Their Nightmare Zone copies share the name and aren't a task place either.
    "Dad", "Arrg",
    # Temple_Guardian: "During the Priest in Peril quest, the player is tricked into killing it"
    "Temple Guardian",
    # Dire_Wolf_Alpha: "a monster fought during the Meat and Greet quest" (its den spot is mapID -1, an instance)
    "Dire Wolf Alpha",
    # Giant_lobster: "encountered during The Slug Menace quest ... After the quest is complete, they can no longer be
    # found in the dungeon"
    "Giant Lobster",
    # Bouncer: "a hellhound that is fought during the Fight Arena quest"
    "Bouncer",
    # Damien_Leucurte: "a minor antagonist of the Sins of the Father quest", fought in it
    "Damien Leucurte",
}
# Regular monsters that live only in a boss's lair (wiki name -> BOSS_LAIRS id). The lair is their only place.
# https://oldschool.runescape.wiki/w/Slayer_task/Scorpions on Scorpia's offspring: "Only found in Scorpia's Lair in the
# Wilderness."
AT_LAIR = {"Scorpia's offspring": "scorpias_cave"}

# Where each boss that counts for a normal slayer task is fought. Every point is where the player walks in (the
# entrance object, or the tile Shortest Path uses for it), never a spot inside an instance. The plugin never sends
# "Go to nearest" to these places: a boss is a choice the player makes. Requirements use RuneLite Quest and Skill enum
# names, and "diaries" Achievement Diary tiers (SlayerHelper.DIARIES: REGION_TIER, read from the game's diary varbits);
# what they can't say (keys, kill count, fees) is in the note. "konar": the guide place whose
# Konar area the lair counts as (the wiki says the boss can be killed on her task there; each of these drops a brimstone
# key on her tasks). "krystilia": the lair is in the Wilderness and the boss counts on her task.
# Achievement Diary tiers a place can need; SlayerHelper.DIARIES reads each from its *_DIARY_<TIER>_COMPLETE varbit
DIARIES = {"WILDERNESS_EASY", "WILDERNESS_MEDIUM", "WILDERNESS_HARD", "WILDERNESS_ELITE"}
# Slayer levels on boss lairs are "boostable" on task: https://oldschool.runescape.wiki/w/Temporary_skill_boost/Slayer
# "Players can boost the Slayer skill in order to be able to kill higher-level Slayer monsters" (Slayer_task/Araxytes:
# "Players can also boost from level 87 Slayer to kill Araxxor"). The one exception is the Kraken: "It requires level 87
# Slayer to kill and cannot be boosted". (The thermonuclear smoke devil's "Stat-boosts are not accepted" applies only to
# its off-task Western Provinces Diary kill.)
UNBOOSTABLE_SLAYER_LAIRS = {"kraken"}
BOSS_LAIRS = {
    # https://oldschool.runescape.wiki/w/Abyssal_Sire: "requires level 85 Slayer". https://oldschool.runescape.wiki/w/
    # Abyssal_Nexus: "a one-way entrance in the southern part of the outer ring of the Abyss ... the code DIP in the fairy
    # ring network". Abyssal Sire page: "To access the boss, the player must have visited the Abyss at least once, either
    # through the Mage of Zamorak or the Fairy Ring network" (either route, so not a hard quest requirement: ENTER_THE_ABYSS
    # alone would close it to players who came by fairy ring). Point: the DIP fairy ring (Shortest Path fairy_rings.tsv).
    "abyssal_nexus": {
        "label": "Abyssal Nexus",
        "points": [[3037, 4763, 0]],
        "requirements": {"skills": {"SLAYER": 85}, "boostable": ["SLAYER"]},
        "note": "Needs a first visit to the Abyss (through the Mage of Zamorak or a fairy ring). Then fairy ring DIP, "
                "or the one-way entrance in the south of the Abyss's outer ring. The Sire is fought in one of four "
                "chambers.",
        "konar": "the_abyss",
    },
    # https://oldschool.runescape.wiki/w/Araxxor: "requires level 92 Slayer". Point: the web tunnel into his lair in the
    # Morytania Spider Cave (Shortest Path transports.tsv "Araxxor lair", 92 Slayer; wiki Web tunnel 3656,9816).
    "araxxor": {
        "label": "Araxxor's lair (Morytania Spider Cave)",
        "points": [[3658, 9815, 0]],
        "requirements": {"questsFinished": ["PRIEST_IN_PERIL"], "skills": {"SLAYER": 92}, "boostable": ["SLAYER"]},
        "note": "Squeeze through the web tunnel on the west side of the Morytania Spider Cave.",
    },
    # https://oldschool.runescape.wiki/w/God_Wars_Dungeon: entrance and access (as the guide's place).
    # https://oldschool.runescape.wiki/w/Kree%27arra/Strategies: "70 Ranged and a mithril grapple"; 40 kill count.
    "kreearra": {
        "label": "Kree'arra's room (God Wars Dungeon)",
        "points": [[2917, 3747, 0]],
        "requirements": {"skills": {"RANGED": 70}},
        "note": "Go takes you to the dungeon entrance. Needs part of Troll Stronghold or the easy Combat Achievements, "
                "60 Strength or 60 Agility, a crossbow and mithril grapple to reach Armadyl's Eyrie, and 40 Armadyl "
                "kill count to open the door.",
        "konar": "god_wars_dungeon",
    },
    # https://oldschool.runescape.wiki/w/K%27ril_Tsutsaroth/Strategies: "70 Hitpoints (boostable) are required to access
    # Zamorak's Fortress"; 40 kill count. Entrance as above. (The other generals' 70s can't be boosted: God Wars Dungeon
    # page, "Accessing the bases requires 70 in their respective stat, which cannot be boosted", Zamorak's aside.)
    "kril": {
        "label": "K'ril Tsutsaroth's room (God Wars Dungeon)",
        "points": [[2917, 3747, 0]],
        "requirements": {"skills": {"HITPOINTS": 70}, "boostable": ["HITPOINTS"]},
        "note": "Go takes you to the dungeon entrance. Needs part of Troll Stronghold or the easy Combat Achievements, "
                "60 Strength or 60 Agility, 70 Hitpoints (boostable) to cross the river to Zamorak's Fortress, and 40 Zamorak "
                "kill count to open the door.",
    },
    # The six Wilderness lairs below need a diary on a normal task (a boss task, which this data doesn't cover, gets in
    # without it). https://oldschool.runescape.wiki/w/Callisto%27s_Den: "Entering the boss lair requires completion of the
    # medium Wilderness diary OR a Callisto boss Slayer task, and a fee of 50,000 coins ... This fee is shared across
    # Callisto's Den, Hunter's End, the Skeletal Tomb, Vet'ion's Rest, the Silk Chasm, the Web Chasm and the Escape Caves.
    # The fee does not need to be paid again, unless the player dies to another player".
    # https://oldschool.runescape.wiki/w/Callisto: "requires the medium Wilderness Diary ... a bear Slayer task does not
    # bypass the diary requirement". Point: RuneLite world map DungeonLocation.CALLISTOS_DEN (wiki 3292,3849).
    "callistos_den": {
        "label": "Callisto's Den",
        "points": [[3294, 3848, 0]],
        "requirements": {"diaries": ["WILDERNESS_MEDIUM"]},
        "note": "Needs the medium Wilderness Diary (or a Callisto boss task; a bear task doesn't let you in). "
                "A 50,000 coin fee, taken from the bank, opens all the Wilderness boss lairs at once; it is paid again only "
                "after dying to another player.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/Hunter%27s_End: hard Wilderness Diary or a Callisto boss task. Point: RuneLite
    # DungeonLocation.HUNTERS_END (wiki Artio/Strategies 3116,3677).
    "hunters_end": {
        "label": "Hunter's End",
        "points": [[3115, 3677, 0]],
        "requirements": {"diaries": ["WILDERNESS_HARD"]},
        "note": "Needs the hard Wilderness Diary (or a Callisto boss task; a bear task doesn't let you in). "
                "A 50,000 coin fee, taken from the bank, opens all the Wilderness boss lairs at once; it is paid again only "
                "after dying to another player.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/Vet%27ion%27s_Rest: medium Wilderness Diary or a Vet'ion boss task. Point:
    # RuneLite DungeonLocation.VETIONS_REST (wiki Crevice (Vet'ion's Rest) 3222,3788).
    "vetions_rest": {
        "label": "Vet'ion's Rest",
        "points": [[3221, 3788, 0]],
        "requirements": {"diaries": ["WILDERNESS_MEDIUM"]},
        "note": "Needs the medium Wilderness Diary (or a Vet'ion boss task; a skeleton task doesn't let you in). "
                "A 50,000 coin fee, taken from the bank, opens all the Wilderness boss lairs at once; it is paid again only "
                "after dying to another player.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/Skeletal_Tomb: "the hard Wilderness diary, OR ... a Vet'ion boss Slayer task (a
    # skeleton Slayer task does not bypass the diary requirement)". Point: RuneLite DungeonLocation.SKELETAL_TOMB.
    "skeletal_tomb": {
        "label": "Skeletal Tomb (Graveyard of Shadows)",
        "points": [[3179, 3684, 0]],
        "requirements": {"diaries": ["WILDERNESS_HARD"]},
        "note": "Needs the hard Wilderness Diary (or a Vet'ion boss task; a skeleton task doesn't let you in). "
                "A 50,000 coin fee, taken from the bank, opens all the Wilderness boss lairs at once; it is paid again only "
                "after dying to another player.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/Silk_Chasm: medium Wilderness Diary or a Venenatis boss task. Point: RuneLite
    # DungeonLocation.SILK_CHASM (wiki Cave entrance (Silk Chasm) 3321,3794).
    "silk_chasm": {
        "label": "Silk Chasm",
        "points": [[3320, 3798, 0]],
        "requirements": {"diaries": ["WILDERNESS_MEDIUM"]},
        "note": "Needs the medium Wilderness Diary (or a Venenatis boss task; a spider task doesn't let you in). "
                "A 50,000 coin fee, taken from the bank, opens all the Wilderness boss lairs at once; it is paid again only "
                "after dying to another player.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/Web_Chasm: "the hard Wilderness diary, OR ... a Venenatis boss Slayer task (a
    # spider Slayer task does not bypass the diary requirement)". Point: RuneLite DungeonLocation.WEB_CHASM.
    "web_chasm": {
        "label": "Web Chasm (eastern ruins)",
        "points": [[3186, 3747, 0]],
        "requirements": {"diaries": ["WILDERNESS_HARD"]},
        "note": "Needs the hard Wilderness Diary (or a Venenatis boss task; a spider task doesn't let you in). "
                "A 50,000 coin fee, taken from the bank, opens all the Wilderness boss lairs at once; it is paid again only "
                "after dying to another player.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/Scorpia: in the cave under the Scorpion Pit. Points: the three "Enter Cavern"
    # entrances (Shortest Path transports.tsv; RuneLite DungeonLocation.SCORPIA_N/E/S).
    "scorpias_cave": {
        "label": "Scorpia's cave (Scorpion Pit)",
        "points": [[3233, 3950, 0], [3242, 3948, 0], [3232, 3938, 0]],
        "note": "Any of the three cave entrances around the Scorpion Pit. Deep Wilderness.",
        "krystilia": True,
    },
    # https://oldschool.runescape.wiki/w/King_Black_Dragon: "counts towards a black dragon Slayer task, except when
    # assigned by Krystilia". Point: the lever in the Lava Maze Dungeon (wiki Lever (Lava Maze Dungeon); Shortest Path
    # teleportation_levers.tsv).
    "king_black_dragon": {
        "label": "King Black Dragon's lair (lever in the Lava Maze Dungeon)",
        "points": [[3067, 10253, 0]],
        "note": "Pull the lever in the Lava Maze Dungeon, deep in the Wilderness. Doesn't count on a task from "
                "Krystilia.",
        # https://oldschool.runescape.wiki/w/Slayer_task/Black_dragons lists the "King Black Dragon Lair" for the King
        # Black Dragon alone ("1 King Black Dragon"); the guide's place for it is the lair's world map icon
        "replaces": "king_black_dragon_lair",
    },
    # https://oldschool.runescape.wiki/w/Vorkath: "Vorkath is considered a blue dragon and zombie for the purpose of a
    # Slayer task"; fought after Dragon Slayer II. Point: Ice chunks (Vorkath) on Ungael, from the wiki's map.
    "vorkath": {
        "label": "Ungael (Vorkath)",
        "points": [[2272, 4053, 0]],
        "requirements": {"questsFinished": ["DRAGON_SLAYER_II"]},
        "note": "Torfinn's boat from Rellekka's north-east pier, then climb over the ice chunks.",
        "replaces": "ungael",
    },
    # https://oldschool.runescape.wiki/w/Kraken: "Players need level 87 Slayer ... it can only be attacked if the player
    # has it, or cave krakens as a Slayer task". Point: Kraken Cove's entrance (as the guide's place; Shortest Path has
    # no way into the cove).
    "kraken": {
        "label": "Kraken's chamber (Kraken Cove)",
        "points": [[2277, 3611, 0]],
        "requirements": {"skills": {"SLAYER": 87}},
        "note": "Go takes you to the cove's entrance. The boss's crevice is at the north end of the cove, with a "
                "public room or a private one for a fee.",
        "konar": "kraken_cove",
    },
    # https://oldschool.runescape.wiki/w/Thermonuclear_smoke_devil: "requires level 93 Slayer". Point: the crevice into
    # its room (Shortest Path "Use Crevice 535"; RuneLite DungeonLocation.SMOKE_DEVIL_BOSS).
    "thermonuclear_smoke_devil": {
        "label": "Thermonuclear smoke devil's room (Smoke Devil Dungeon)",
        "points": [[2379, 9452, 0]],
        "requirements": {"skills": {"SLAYER": 93}, "boostable": ["SLAYER"]},
        "note": "The crevice in the north-west of the Smoke Devil Dungeon.",
        "konar": "smoke_devil_dungeon",
    },
    # https://oldschool.runescape.wiki/w/Cerberus: "Defeating Cerberus requires a Slayer level of 91"; on a hellhound task
    # "wild pies may be used to boost the player's Slayer level. While boosting, the player's Slayer level must remain at
    # or above 91". Point: the cave in
    # Taverley Dungeon you crawl through (Shortest Path "Crawl Cave 26568"); Konar: "Cerberus lives in her chamber linked
    # to Taverley dungeon".
    "cerberus": {
        "label": "Cerberus' Lair (Taverley Dungeon)",
        "points": [[2873, 9848, 0]],
        "requirements": {"skills": {"SLAYER": 91}, "boostable": ["SLAYER"]},
        "note": "Crawl through the cave in the hellhound area of Taverley Dungeon (a dusty key, or 70 Agility for the "
                "pipe shortcut). Then pick one of the three arenas.",
        "konar": "taverley_dungeon",
    },
    # https://oldschool.runescape.wiki/w/Alchemical_Hydra: "requires level 95 Slayer ... can only be killed while on a
    # hydra Slayer task". The lair door has no wiki coordinate, so Go takes the player to the dungeon's entrance.
    "alchemical_hydra": {
        "label": "Alchemical Hydra's lair (Karuulm Slayer Dungeon)",
        "points": [[1311, 3808, 0]],
        "requirements": {"skills": {"SLAYER": 95}, "boostable": ["SLAYER"]},
        "note": "Go takes you to the dungeon's entrance; the lair is at the north side of the bottom level. Wear boots "
                "of stone, boots of brimstone or granite boots for the hot floor (not needed with the elite Kourend & "
                "Kebos Diary).",
        "konar": "karuulm_slayer_dungeon",
    },
    # https://oldschool.runescape.wiki/w/Kalphite_Queen: lower level of the Kalphite Lair. Point: the tunnel down to her
    # (Shortest Path "Climb-down Tunnel entrance 23609").
    "kalphite_queen": {
        "label": "Kalphite Queen's chamber (Kalphite Lair)",
        "points": [[3508, 9498, 2]],
        "note": "Down the tunnel at the east of the Kalphite Lair. Needs a rope for the entrance and one for the "
                "tunnel (not after the hard Desert Diary).",
        "konar": "kalphite_lair",
    },
    # https://oldschool.runescape.wiki/w/Dagannoth_Kings: "a Slayer-only lair for players who have been assigned
    # dagannoth". Point: the Waterbirth Island Dungeon entrance (as the guide's place; Shortest Path can't path the
    # dungeon's doors).
    "dagannoth_kings": {
        "label": "Dagannoth Kings' lair (Waterbirth Island Dungeon)",
        "points": [[2523, 3740, 0]],
        "note": "Go takes you to the dungeon entrance. Take the Kings' ladder at the bottom of the dungeon and pick "
                "\"Slayer\" for the task-only lair. The doors need a rune thrownaxe and a pet rock (or a friend), or "
                "85 Agility for the shortcut.",
        "konar": "waterbirth_island",
    },
    # https://oldschool.runescape.wiki/w/Sarachnis: "She can be killed as part of a spider Slayer task". Point: Thick Web
    # in the Forthos Dungeon, from the wiki's map.
    "sarachnis": {
        "label": "Sarachnis' crypt (Forthos Dungeon)",
        "points": [[1841, 9912, 0]],
        "note": "Through the thick web in the south of the Forthos Dungeon.",
        "konar": "forthos_dungeon",
    },
    # https://oldschool.runescape.wiki/w/Grotesque_Guardians: "requires level 75 Slayer ... can only be killed while the
    # player is assigned gargoyles". Point: Roof Entrance of the Slayer Tower, from the wiki's map.
    "grotesque_guardians": {
        "label": "Slayer Tower roof (Grotesque Guardians)",
        "points": [[3426, 3542, 2]],
        "requirements": {"questsFinished": ["PRIEST_IN_PERIL"], "skills": {"SLAYER": 75}, "boostable": ["SLAYER"]},
        "note": "The roof entrance at the top of the Slayer Tower. The first visit needs a brittle key.",
        "konar": "slayer_tower",
    },
    # https://oldschool.runescape.wiki/w/Skotizo: "can be substituted for both black demon and greater demon kills";
    # "Skotizo's Lair is part of the Catacombs of Kourend, and does count as such for the purpose of Konar Slayer tasks".
    # Point: Altar (Catacombs of Kourend), from the wiki's map.
    "skotizo": {
        "label": "Skotizo's lair (Catacombs of Kourend altar)",
        "points": [[1664, 10048, 0]],
        "note": "Use a dark totem on the altar in the middle of the Catacombs. One totem per kill.",
        "konar": "catacombs_of_kourend",
    },
    # https://oldschool.runescape.wiki/w/Obor (counts for hill giants: wiki Slayer task page, "Superiors and
    # alternatives"). Keys: "A giant key is needed to unlock the gate ... for the first time ... Subsequent access to the
    # lair does not require a key"; he respawns on trying the chest "regardless of whether the player has a giant key".
    # Point: Gate (Obor) in the Edgeville Dungeon, from the wiki's map.
    "obor": {
        "label": "Obor's lair (Edgeville Dungeon)",
        "points": [[3095, 9832, 0]],
        "note": "The gate at the west of the Edgeville Dungeon's hill giant room. The giant key is only needed to open "
                "the gate the first time and to open his loot chest; he respawns when you try the chest, so you can "
                "keep killing him for the task without keys.",
    },
    # https://oldschool.runescape.wiki/w/Slayer_task/Moss_giants: "Bryophyta, the moss giant boss".
    # https://oldschool.runescape.wiki/w/Bryophyta: "The entrance to the lair is located just east of the moss giants";
    # the key is needed only for the first entry and the chest; she "respawns ... regardless of whether the player has a
    # mossy key". Point: Gate
    # (Bryophyta) in the Varrock Sewers, from the wiki's map.
    "bryophyta": {
        "label": "Bryophyta's lair (Varrock Sewers)",
        "points": [[3174, 9901, 0]],
        "note": "The gate just east of the Varrock Sewers' moss giants. The mossy key is only needed to open the gate the "
                "first time and to open her loot chest; she respawns when you try the chest, so you can keep killing her "
                "for the task without keys.",
    },
    # https://oldschool.runescape.wiki/w/Scurrius: "Scurrius now counts towards rat Slayer tasks". Point: Broken bars in
    # the Varrock Sewers, from the wiki's map.
    "scurrius": {
        "label": "Scurrius' lair (Varrock Sewers)",
        "points": [[3282, 9868, 0]],
        "note": "Climb through the broken bars in the east of the Varrock Sewers.",
    },
    # https://oldschool.runescape.wiki/w/Slayer_task/Cows: "Brutus can be killed on a cow task"; "may be fought
    # repeatedly after the quest" (https://oldschool.runescape.wiki/w/Brutus). Point: Warning Sign (Brutus).
    "brutus": {
        "label": "Brutus' pen (Lumbridge cow field)",
        "points": [[3260, 3294, 0]],
        "requirements": {"questsFinished": ["THE_IDES_OF_MILK"]},
        "note": "By the warning sign at the cow field east of Lumbridge.",
    },
    # https://oldschool.runescape.wiki/w/Royal_Titans: "The entrance tunnel to the bosses can be found in the western part
    # of the dungeon". Point: Scoreboard (Royal Titans), which "can be found by the tunnel".
    "royal_titans": {
        "label": "Royal Titans (Asgarnian Ice Dungeon)",
        "points": [[2954, 9577, 0]],
        "note": "The tunnel in the west of the Asgarnian Ice Dungeon (60 Agility opens a shortcut from the ladder).",
    },
    # https://oldschool.runescape.wiki/w/Shellbane_gryphon: "requiring level 51 Slayer and completion of Troubled
    # Tortugans". Point: the cave entrance on the Great Conch, from the wiki's map.
    "shellbane_gryphon": {
        "label": "Shellbane gryphon's nest (Great Conch)",
        "points": [[3176, 2477, 0]],
        "requirements": {"questsFinished": ["TROUBLED_TORTUGANS"], "skills": {"SLAYER": 51}, "boostable": ["SLAYER"]},
        "note": "The cave north of fairy ring CJQ, in the middle of the Great Conch. Bring a tortugan shield.",
    },
    # https://oldschool.runescape.wiki/w/Slayer_task/Lesser_Nagua: "those assigned Nagua at the Ruins of Tapoyauik may
    # kill Amoxliatl". Point: the Twilight Temple lift down to her (Shortest Path "Use Lift Platform 54524", needs The
    # Heart of Darkness).
    "amoxliatl": {
        "label": "Amoxliatl's chamber (Ruins of Tapoyauik)",
        "points": [[1642, 3222, 0]],
        "requirements": {"questsFinished": ["THE_HEART_OF_DARKNESS"]},
        "note": "The lift platform at the Twilight Temple. Counts on a Nagua task at the Ruins of Tapoyauik.",
        "konar": "ruins_of_tapoyauik",
    },
}

# Bosses that count for a normal slayer task (wiki name -> lair and the tasks it counts for), from the OSRS Wiki's
# https://oldschool.runescape.wiki/w/Slayer_task "Superiors and alternatives" column and each boss's page (cited at its
# lair above). Only these bosses are listed: a monster in the wiki's "Bosses" category that isn't here is left out (Zulrah,
# the Desert Treasure II bosses and the like count only on a boss task). Not here on purpose: Kolodion (one fight per
# account, left out with ONE_TIME_FIGHTS); Porazdir, who does count as a black demon ("Porazdir is considered a black
# demon for the purpose of a Slayer assignment", https://oldschool.runescape.wiki/w/Porazdir) and can be fought again,
# but only as part of the Mage Arena II miniquest "or when reobtaining an imbued Zamorak cape after completing the
# miniquest" (https://oldschool.runescape.wiki/w/Slayer_task/Black_demons): he only appears for the player who is on
# that errand, so there is no lair to send a player to on a task; Elvarg (Dragon Slayer I only), TzTok-Jad and TzKal-Zuk
# (offered instead of a TzHaar task, not killed on one), the Giant Sea Snake (not fightable after Royal Trouble) and the
# Hell-Rat Behemoth (your cat fights it).
# "masters": the only masters whose task the boss counts for; "notMasters": masters whose task it doesn't count for (by
# SlayerMasters name). The plugin also drops a boss whose lair isn't among the places that count for the master: outside
# the Wilderness for Krystilia, outside Konar's area for her.
BOSSES = {
    "Abyssal Sire": {"lair": "abyssal_nexus", "tasks": ["Abyssal demons"]},
    "Araxxor": {"lair": "araxxor", "tasks": ["Araxytes", "Spiders"]},
    "Kree'arra": {"lair": "kreearra", "tasks": ["Aviansies"]},
    "K'ril Tsutsaroth": {"lair": "kril", "tasks": ["Greater demons"]},
    "Callisto": {"lair": "callistos_den", "tasks": ["Bears"]},
    "Artio": {"lair": "hunters_end", "tasks": ["Bears"]},
    "Vet'ion": {"lair": "vetions_rest", "tasks": ["Skeletons"]},
    "Calvar'ion": {"lair": "skeletal_tomb", "tasks": ["Skeletons"]},
    "Venenatis": {"lair": "silk_chasm", "tasks": ["Spiders"]},
    "Spindel": {"lair": "web_chasm", "tasks": ["Spiders"]},
    "Scorpia": {"lair": "scorpias_cave", "tasks": ["Scorpions"]},
    # "counts towards a black dragon Slayer task, except when assigned by Krystilia"
    "King Black Dragon": {"lair": "king_black_dragon", "tasks": ["Black dragons"], "notMasters": ["Krystilia"]},
    "Vorkath": {"lair": "vorkath", "tasks": ["Blue dragons", "Zombies"]},
    "Kraken": {"lair": "kraken", "tasks": ["Cave kraken"]},
    "Thermonuclear smoke devil": {"lair": "thermonuclear_smoke_devil", "tasks": ["Smoke devils"]},
    "Cerberus": {"lair": "cerberus", "tasks": ["Hellhounds"]},
    "Alchemical Hydra": {"lair": "alchemical_hydra", "tasks": ["Hydras"]},
    "Kalphite Queen": {"lair": "kalphite_queen", "tasks": ["Kalphite"]},
    "Dagannoth Prime": {"lair": "dagannoth_kings", "tasks": ["Dagannoth"]},
    "Dagannoth Rex": {"lair": "dagannoth_kings", "tasks": ["Dagannoth"]},
    "Dagannoth Supreme": {"lair": "dagannoth_kings", "tasks": ["Dagannoth"]},
    "Sarachnis": {"lair": "sarachnis", "tasks": ["Spiders"]},
    # The wiki's page for the pair is Dusk's (Dawn has no infobox of her own); the core Slayer plugin counts both names
    # (Dusk's page has no drop table: the pair's loot is on https://oldschool.runescape.wiki/w/Grotesque_Guardians)
    "Dusk": {"lair": "grotesque_guardians", "tasks": ["Gargoyles"], "display": "Grotesque Guardians",
             "dropPages": ["Grotesque Guardians"]},
    "Skotizo": {"lair": "skotizo", "tasks": ["Black demons", "Greater demons"]},
    "Obor": {"lair": "obor", "tasks": ["Hill giants"]},
    "Bryophyta": {"lair": "bryophyta", "tasks": ["Moss giants"]},
    "Scurrius": {"lair": "scurrius", "tasks": ["Rats"]},
    "Brutus": {"lair": "brutus", "tasks": ["Cows"]},
    # https://oldschool.runescape.wiki/w/Slayer_task/Fire_giants: "Players who are not assigned fire giants from Konar or
    # Krystilia can also choose to kill Branda the Fire Queen"
    "Branda the Fire Queen": {"lair": "royal_titans", "tasks": ["Fire giants"], "notMasters": ["Konar", "Krystilia"],
                              "note": "Doesn't count on a fire giant task from Konar or Krystilia."},
    # https://oldschool.runescape.wiki/w/Slayer_task/Ice_giants: "Eldric the Ice King ... can be killed in place of
    # normal ice giants if assigned by Vannaka"
    "Eldric the Ice King": {"lair": "royal_titans", "tasks": ["Ice giants"], "masters": ["Vannaka"],
                            "note": "Counts only on an ice giant task from Vannaka."},
    "Shellbane gryphon": {"lair": "shellbane_gryphon", "tasks": ["Gryphons"]},
    "Amoxliatl": {"lair": "amoxliatl", "tasks": ["Lesser Nagua"]},
}
# Master names the plugin knows (SlayerMasters)
MASTERS = {"Turael", "Mazchna", "Vannaka", "Chaeldar", "Duradel", "Nieve", "Krystilia", "Konar", "Spria", "Mortimer"}
# Where a lair's place comes from (LocationEntry.source): never used by "Go to nearest"
BOSS_SOURCE = "boss"
BOSS_KEY_PREFIX = "boss_"


def bosses_of(task_name):
    """{wiki name: BOSSES entry} for the bosses that count for this task."""
    return {name: b for name, b in BOSSES.items() if task_name in b["tasks"]}


def slug(text):
    return re.sub(r"[^a-z0-9]+", "_", text.lower()).strip("_")


def same_name(text):
    """"Alice's farm, west of the Ectofuntus" and "Alice's farm west of the Ectofuntus" are one place."""
    return re.sub(r"[^a-z0-9]", "", text.lower())


# A floor named after the place without brackets: "Brimhaven Dungeon upper level", "Ancient Cavern lower floor"
LEVEL_SUFFIX = re.compile(r"\s+(?:(?:upper|lower|top|bottom|middle|ground|first|second|third)\s+(?:level|floor)"
                          r"|(?:level|floor)\s+\d+)$", re.IGNORECASE)


def name_keys(text):
    """The forms a wiki location name can match a place's label by: the whole name, then the part before a
    qualifier ("Ancient Cavern (upper level)", "Stronghold of Security: Pit of Pestilence", "Uzer Mastaba - lower
    level" are in "Ancient Cavern", "Stronghold of Security", "Uzer Mastaba") or a bare floor ("Brimhaven Dungeon
    upper level"), each also without a plural s ("Revenant Cave" is "Revenant Caves")."""
    out = []
    head = name_head(text)
    for part in (text, head, LEVEL_SUFFIX.sub("", head)):
        whole = same_name(part)
        for k in (whole, re.sub(r"s$", "", whole)):
            if k and k not in out:
                out.append(k)
    return out


def by_name(labelled):
    """{label form: value} for [(label, value)], so name_keys of a wiki location finds them; the first wins."""
    out = {}
    for label, value in labelled:
        whole = same_name(label)
        for k in (whole, re.sub(r"s$", "", whole)):
            out.setdefault(k, value)
    return out


def find_by_name(index, text):
    return next((index[k] for k in name_keys(text) if k in index), None)


# Words that don't tell two places apart ("In and around Lumbridge" is "Lumbridge")
FILLER_WORDS = {"the", "of", "in", "at", "a", "an", "and", "around", "near", "to", "on", "by"}


def name_words(text):
    """The words of a place name that matter, without plural s: "The Underground Pass, part 1" ->
    {"underground", "pass", "part", "1"}. Wiki markup after the name ("{{Refn") is dropped."""
    text = text.split("{{", 1)[0].lower().replace("'", "")
    return frozenset(re.sub(r"(?<=[a-z]{3})s$", "", w) for w in re.findall(r"[a-z0-9]+", text)
                     if w not in FILLER_WORDS)


def place_index(places):
    """What own_places looks places up in: by_name of the labels, and each label's words."""
    return (by_name([(pl["label"], pl["key"]) for pl in places]
                    + [(alias, pl["key"]) for pl in places for alias in PLACE_ALIASES.get(pl["key"], [])]),
            [(name_words(pl["label"]), name_words(name_head(pl["label"])), pl["key"]) for pl in places])


def own_places(index, loc, beside=None):
    """Keys of the places (place_index) a wiki location name is one of: the same name (name_keys), else the same
    words in another order or with more said ("Kingstown - Councillor Hughes' house" is "Councillor Hughes' house in
    Kingstown"; "Mount Karuulm" is in "Mount Karuulm (north side)"; "Hobgoblin Peninsula west of the Crafting Guild"
    is "Peninsula West of the Crafting Guild"). One word alone only matches one word ("Lumbridge" is "In and around
    Lumbridge", but "Crandor" isn't "Crandor and Karamja Dungeon").

    With the same name found, the word matches go into beside (when given) instead.

    A word match where the longer name only places one relative to the other ("Troll Arena" and "Tunnel between Troll
    arena and Trollheim", "Dark Altar" and "East of Dark Altar": same_spot) isn't the same place: its keys go into
    beside (a set) when given, for named_places to check by distance, and are not returned.
    """
    by_label, worded = index
    same = find_by_name(by_label, loc)
    if same and beside is None:
        return [same]
    words, head = name_words(loc), name_words(name_head(loc))
    out = []
    for label_words, label_head, key in worded:
        if not words or not label_words:
            continue
        if words == label_words:
            out.append(key)
        elif min(len(words), len(label_words)) >= 2 and (words <= label_words or label_words <= words):
            fewer, more, more_head = ((words, label_words, label_head) if words <= label_words
                                      else (label_words, words, head))
            if same_spot(fewer, more, more_head):
                out.append(key)
            elif beside is not None:
                beside.add(key)
    if same:
        # The same name wins; the other places named like it ("Frozen Waste Plateau" for the wiki's "Northern Frozen
        # Waste Plateau", "Near the Bone Yard Hunter area" for its "Bone Yard Hunter area") may hold the spot too,
        # which beside_places checks by distance
        beside.update(k for k in out if k != same)
        beside.discard(same)
        return [same]
    return out


# Words that place a spot relative to another ("North-west of Miscellania", "Tunnel between Troll arena and
# Trollheim", "South of the Slayer Tower", "West of Dark Altar, path towards Fairy Ring"): a name with one of these
# more than a shorter one is somewhere else, not a part of it
RELATION_WORDS = {"north", "south", "east", "west", "northern", "southern", "eastern", "western", "between",
                  "outside", "beside", "next", "behind", "beyond", "past", "path", "towards", "toward", "along",
                  "above", "below", "under", "over", "across", "opposite", "from", "off"}
# ...unless they say which part of it ("Yanille Agility Dungeon north entrance", "Mount Karuulm north side")
PART_WORDS = {"entrance", "side", "part", "wing", "level", "floor"}


def name_head(text):
    """The name before a qualifier: "Mount Karuulm" of "Mount Karuulm (north side)" (as name_keys splits it)."""
    return re.split(r"\s*(?:\(|,|:|\s-\s)", text, maxsplit=1)[0]


def same_spot(fewer, more, more_head):
    """Whether a name of the words `more` is the place named `fewer` with more said, not a place beside it: the extra
    words place nothing relative to it, say which part of it, or `fewer` is the longer name's head ("Mount Karuulm
    (north side)" is on Mount Karuulm; "North of the Troll arena" and "East of Dark Altar" are not the Troll arena or
    the Dark Altar)."""
    extra = more - fewer
    return not extra & RELATION_WORDS or bool(extra & PART_WORDS) or fewer == more_head


def spawn_groups(pages, wiki):
    """[(wiki location name or None, [points])] for one monster's spawns, named groups first, by name.

    The points are the locline bucket's (as everywhere else); each takes the name of the {{LocLine}} it's in, matched
    on x, y and plane, or on x and y when the plane differs.
    """
    names, flat = {}, {}
    for p in sorted(pages):
        for location, pts in wiki.get("spawn_locations", {}).get(p, []):
            for pt in pts:
                names.setdefault(tuple(pt), location or None)
                flat.setdefault((pt[0], pt[1]), location or None)
    groups = {}
    for pt in spawns_of(pages, wiki):
        group = groups.setdefault(names.get(tuple(pt), flat.get((pt[0], pt[1]))), [])
        if pt not in group:
            group.append(pt)
    return sorted(groups.items(), key=lambda g: (g[0] is None, g[0] or ""))


def named_places(pages, wiki, listed, wilderness_only):
    """The listed places (place_index) the wiki names one of the monster's spawn spots like (own_places), as
    ({key: the spot's points}, {key: points} for the spots only named beside the place).

    Distance alone misses a place whose only point is an entrance far from the monsters (the Chasm of Fire's black
    demons, 185 tiles from the entrance underground) or on another plane (Brimhaven Dungeon's greater demons, upstairs),
    and a guide place with no points at all. With wilderness_only, only spots with a spawn in the Wilderness count.
    """
    named, beside = {}, {}
    for loc, pts in spawn_groups(pages, wiki):
        pts = [pt for pt in pts if in_wilderness(pt) or not wilderness_only]
        if pts and loc:
            near_keys = set()
            for key in own_places(listed, loc, near_keys):
                named.setdefault(key, []).extend(pts)
            for key in near_keys:
                beside.setdefault(key, []).extend(pts)
    return named, beside


def beside_places(beside, anchors):
    """Keys of the places a monster's spots are only named beside (named_places) that the spots are still within NEAR
    of: of the place's own points, or of a spot another monster's wiki page names the place itself (anchors: key ->
    points). The grizzly bear's "Land's End" is three tiles from the bear cub's "North of Land's End"; Dad's "Troll
    Arena" is nowhere near the "Tunnel between Troll arena and Trollheim"."""
    return [key for key, pts in beside.items() if near(pts, anchors.get(key, []), NEAR)]


def alike(a, b):
    """Whether two wiki location names (or both none) can name one place: a name_keys form in common."""
    if not a or not b:
        return not a and not b
    return bool(set(name_keys(a)) & set(name_keys(b)))


def merge_close(spots):
    """Joins spots whose spawns are within NEAR tiles of each other, directly or through another spot: one room the
    wiki names two ways ("Godwars Dungeon, Armadyl bossroom" and "God Wars Dungeon (Armadyl boss room)"). The
    biggest named spot's name wins. Only spots the wiki names alike join (a name form of name_keys in common): the
    Wolf's "Northern side of the Hailstorm Mountains" and the White wolf's "The Proudspire" are two places, though
    close. A monster's "several places" spot stays as it is. Keeps the first spot's key."""
    keys = list(spots)
    group = {k: k for k in keys}

    def root(k):
        while group[k] != k:
            k = group[k]
        return k

    for i, a in enumerate(keys):
        for b in keys[i + 1:]:
            if (not spots[a]["spots"] and not spots[b]["spots"] and alike(spots[a]["location"], spots[b]["location"])
                    and near(spots[a]["points"], spots[b]["points"], NEAR)):
                ra, rb = root(a), root(b)
                if ra != rb:
                    group[max(ra, rb, key=keys.index)] = min(ra, rb, key=keys.index)
    merged = {}
    for k in keys:
        spot, r = spots[k], root(k)
        if r not in merged:
            merged[r] = dict(spot, monsters=list(spot["monsters"]), points=list(spot["points"]), size=0)
        target = merged[r]
        if spot["location"] and len(spot["points"]) > target["size"]:
            target["location"], target["size"] = spot["location"], len(spot["points"])
        target["monsters"] += [m for m in spot["monsters"] if m not in target["monsters"]]
        target["points"] += [pt for pt in spot["points"] if pt not in target["points"]]
    return merged


# A surface spot of a monster that has a listed place needs this many spawns to get a place of its own, so a lone spawn
# the wiki pins in a town ("Varrock", 1 spider; "Kourend Castle", 1 guard dog) doesn't make a card. A spot underground
# (y past UNDERGROUND_OFFSET) is a dungeon the player goes to on purpose, so one spawn is enough there (the Charred
# Dungeon's Skeleton Mage, the lesser demon in Melzar's Maze Basement).
EXTRA_SPOT_MIN = 2


def spot_points(task_name, name, loc, pts):
    """The points of a monster's wiki spot that SPOT_PLACES gives a listed place of the task (all of them when an
    entry names no points)."""
    out = []
    for (task, _), (monster, spot, points, _) in SPOT_PLACES.items():
        if task == task_name and (monster, spot) == (name, loc):
            out += pts if points is None else points
    return out


def extra_spot(task_name, name, loc, pts, places, listed, all_points):
    """Whether a spawn spot of a monster that matched a listed place gets a wiki place too: it's named (not a quest,
    instance or unreachable spot: NOT_A_GO_SPOT), has EXTRA_SPOT_MIN spawns (one underground), isn't near a listed place
    (places_of) and isn't named like one (own_places, beside ones included: those are only checked by distance later). The points
    of a listed place's spot by hand (SPOT_PLACES, spot_points) are left out before this."""
    underground = all(pt[1] >= UNDERGROUND_OFFSET for pt in pts)
    if not loc or NOT_A_GO_SPOT.search(loc) or len(pts) < (1 if underground else EXTRA_SPOT_MIN):
        return False
    if places_of(name, pts, (), places, all_points):
        return False
    if name_keys(loc)[0] in OWN_CARD_SPOTS:
        return True
    beside = set()
    return not own_places(listed, loc, beside) and not beside


def wiki_places(task_name, places, wiki, all_points, wilderness_only, guide):
    """Places for the task's regular monsters whose spawns match none of the listed places, from their spawns.

    A spawn spot the wiki names like one of the task's places (the match missed: the place's only point is an
    entrance) joins that place instead. Other spots make one place per wiki location name, shared by every such
    monster there; a monster in many spots gets one place for all of them, and spawns with no name one place named
    after the monster. A place named like a guide place of another task borrows its access, combat and cannon facts.
    With wilderness_only (a Krystilia-only task), only spawns in the Wilderness count.

    Returns (the new places sorted by label, {monster name: keys of the listed places it joins}).
    """
    if not wiki:
        return [], {}
    listed = place_index(places)
    unbossed = place_index([pl for pl in places if pl.get("source") != BOSS_SOURCE])
    joined = {}
    spots = {}
    taken = {pl["key"] for pl in places}
    for name, versions in task_monsters(task_name, wiki).items():
        pages = {v["page_name"] for v in versions}
        if is_superior(name, pages, wiki) or is_boss(name, task_name) or name in AT_LAIR:
            continue
        spawns = spawns_of(pages, wiki)
        if not spawns:
            continue
        # A monster found at a listed place keeps its other spots too (Lumbridge's spiders beside the listed
        # dungeons), but only named ones (extra_spot) that no listed place stands for, by distance or by name
        # (any of its spawns near one, or a spot of the same name; a spot only named like one, "Harmony Island
        # Church", keeps a place of its own)
        matched = bool(places_of(name, spawns, (), places, all_points)
                       or any(find_by_name(unbossed[0], loc) for loc, _ in spawn_groups(pages, wiki) if loc))
        groups = []
        for loc, pts in spawn_groups(pages, wiki):
            # A listed place's spot by hand (SPOT_PLACES) is that place's, not a place of its own: all of the spot, or
            # the points the entry names
            pts = [pt for pt in pts if pt not in spot_points(task_name, name, loc, pts)]
            if not pts or matched and not extra_spot(task_name, name, loc, pts, places, listed, all_points):
                continue
            pts = [pt for pt in pts if in_wilderness(pt) or not wilderness_only]
            # Only the same name joins: a place with more words ("Harmony Island Church") keeps its own spawn
            # points for Go (variants_for still links the monster to "Harmony Island" too)
            own = find_by_name(listed[0], loc) if pts and loc else None
            if own:
                joined.setdefault(name, set()).add(own)
            elif pts:
                groups.append((loc, pts))
        several, several_wild = [], []
        if len(groups) > WIKI_MAX_SPOTS:
            # A spot with its own access (WIKI_ACCESS) keeps its own place, so the pooled card stays ungated
            gated = [(loc, pts) for loc, pts in groups if loc and WIKI_ACCESS.get(name_keys(loc)[0])]
            groups = [g for g in groups if g not in gated]
            several = [loc for loc, _ in groups if loc]
            several_wild = [loc for loc, pts in groups if loc and any(in_wilderness(pt) for pt in pts)]
            groups = [(None, [pt for _, pts in groups for pt in pts])] + gated
        for loc, pts in groups:
            key = "wiki_" + slug(loc or name)
            spot = spots.setdefault(key, {"location": loc, "monsters": [], "points": [],
                                          "spots": several if not loc else [],
                                          "wildSpots": several_wild if not loc else []})
            if name not in spot["monsters"]:
                spot["monsters"].append(name)
            spot["points"] += [pt for pt in pts if pt not in spot["points"]]

    out = []
    for key, spot in merge_close(spots).items():
        loc, monsters = spot["location"], spot["monsters"]
        shown = SPOT_REQUIREMENT.sub("", loc) if loc else loc
        if loc and len(monsters) == 1:
            # "Tormented Demon (Ancient Guthixian Temple)", but not "Arrg (Troll Stronghold (Middle Level))"
            label = f"{monsters[0]}, {shown}" if "(" in shown else f"{monsters[0]} ({shown})"
        elif loc:
            label = shown
        elif spot["spots"]:
            label = monsters[0] + SEVERAL
        else:
            label = ", ".join(monsters)
        known = find_by_name(guide, loc) if loc else None
        access = WIKI_ACCESS.get(name_keys(loc)[0]) if loc else None
        wild_note = None
        if spot["spots"]:
            note = (f"Spawn points from the OSRS Wiki: {', '.join(spot['spots'])}. Go takes you to the nearest. "
                    "The data has no access details for these places.")
            # Krystilia's copy only keeps the Wilderness points, so it names only those spots
            wild = spot["wildSpots"]
            wild_note = (f"Spawn points from the OSRS Wiki: {wild[0]}, the only one of these spots in the "
                         "Wilderness, where kills count for Krystilia. The data has no access details for this place."
                         if len(wild) == 1 else
                         f"Spawn points from the OSRS Wiki: {', '.join(wild)}, the spots in the Wilderness, where "
                         "kills count for Krystilia. Go takes you to the nearest. "
                         "The data has no access details for these places.")
        else:
            note = WIKI_NOTE if known or access else WIKI_NOTE + " " + NO_ACCESS_NOTE
            extra_note = WIKI_SPOT_NOTES.get(name_keys(loc)[0]) if loc else None
            if extra_note:
                note = f"{WIKI_NOTE} {extra_note}" + ("" if known or access else " " + NO_ACCESS_NOTE)
        unique, n = key, 2
        while unique in taken:
            unique, n = f"{key}_{n}", n + 1
        taken.add(unique)
        out.append(place(label, unique, sorted(spot["points"]), None, {
            "combat": known.get("combat") if known else None,
            "cannon": known.get("cannon") if known else None,
            "note": note,
            "requirements": requirements(known.get("access") if known else None, access),
            "source": WIKI_SOURCE,
        }))
        if wild_note and spot["wildSpots"]:
            out[-1][WILD_NOTE] = {"note": wild_note}
            if len(spot["wildSpots"]) == 1:
                out[-1][WILD_NOTE]["label"] = f"{monsters[0]} ({spot['wildSpots'][0]})"
    out.sort(key=lambda pl: (pl["label"].lower(), pl["key"]))
    return out, {k: sorted(v) for k, v in sorted(joined.items())}


def lair_places(task_name, locations, taken):
    """The lairs of the bosses that count for this task as [(lair id, place)], and {boss wiki name: lair key}.

    A lair's Konar area comes from the guide place it counts as, when that place is on the task's list (locations: the
    guide's places by key, as listed for this task). Keys start with "boss_" and don't clash with the task's others.
    """
    out, keys = [], {}
    by_lair = {}
    for name, boss in bosses_of(task_name).items():
        by_lair.setdefault(boss["lair"], []).append(name)
    for lair_id, names in by_lair.items():
        lair = BOSS_LAIRS[lair_id]
        key, n = BOSS_KEY_PREFIX + lair_id, 2
        while key in taken:
            key, n = f"{BOSS_KEY_PREFIX}{lair_id}_{n}", n + 1
        taken.add(key)
        notes = [lair.get("note")] + [BOSSES[name].get("note") for name in names]
        konar = locations.get(lair.get("konar"))
        out.append((lair_id, place(lair["label"], key, lair["points"], None, {
            "areaId": konar.get("areaId") if konar else None,
            "note": " ".join(n for n in notes if n) or None,
            "requirements": lair.get("requirements"),
            "source": BOSS_SOURCE,
        })))
        keys.update({name: key for name in names})
    return out, keys


def variants_for(task_name, places, wiki, all_points, wilderness_only=False, joined=None, lairs=None):
    """Each distinct monster on the task, with the keys of the places it spawns near, plus those wiki_places found by
    name (joined: monster name -> keys). A boss's only place is its lair (lairs: boss wiki name -> lair key); a boss
    with no lair on this task is left out.

    With wilderness_only (a task only Krystilia gives), a monster that never spawns in the Wilderness is left out:
    her kills only count there.
    """
    if not wiki:
        return []
    generic = generic_items(wiki)
    superior_of = wiki.get("superior_of", {})
    lairs = lairs or {}
    # A boss's lair is for the boss alone; the others can also be found by the name the wiki gives a spawn spot
    listed = place_index([pl for pl in places if pl.get("source") != BOSS_SOURCE])

    # A monster's "(several places)" card (wiki_places) is that monster's alone: its many spots would match others by
    # distance to any one of them (the Entrana firebird, a Penguin by the Miscellania chickens), and Go would take
    # them to the nearest chicken, not to their own spot. key -> the monster it is for
    several_of = {pl["key"]: pl["label"][:-len(SEVERAL)] for pl in places
                  if pl.get("source") == WIKI_SOURCE and pl["label"].endswith(SEVERAL)}

    def own(name, keys):
        return [k for k in keys if several_of.get(k, name) == name]

    # Points a place is known by (its own, and spots named like it), for the spots only named beside one
    anchors = {pl["key"]: list(pl["points"]) + list(pl["wildernessPoints"]) for pl in places}
    pending = []
    out = []
    for name, versions in task_monsters(task_name, wiki).items():
        pages = {v["page_name"] for v in versions}
        superior = is_superior(name, pages, wiki)
        spawns = spawns_of(pages, wiki)
        boss = is_boss(name, task_name)
        if boss:
            if name not in lairs:
                continue  # its lair isn't on this task's list (Krystilia's only task, outside the Wilderness)
            found = [lairs[name]]
        elif name in AT_LAIR:
            found = [key for boss_name, key in lairs.items() if BOSSES[boss_name]["lair"] == AT_LAIR[name]][:1]
            if not found:
                continue  # its boss's lair isn't on this task's list
        elif not spawns and not superior:
            continue  # minigame, quest or instance only
        elif wilderness_only and not superior and not any(in_wilderness(pt) for pt in spawns):
            continue  # doesn't count for Krystilia, the only master who gives this task
        else:
            named, beside = named_places(pages, wiki, listed, wilderness_only)
            for key, pts in named.items():
                anchors.setdefault(key, []).extend(pts)
            if beside:
                pending.append((name, beside))
            found = places_of(name, *distance_spawns(pages, wiki, listed), places, all_points) + (joined or {}).get(name, []) + [
                k for k in named if (name, k) not in NOT_AT]
        weak = Counter((v["elemental_weakness"], v.get("elemental_weakness_percent"))
                       for v in versions if v.get("elemental_weakness"))
        variant = {
            "name": BOSSES[name].get("display", name) if boss else name,
            "level": span(v.get("combat_level") for v in versions),
            "hitpoints": span(v.get("hitpoints") for v in versions),
            "xp": span(v.get("slayer_experience") for v in versions),
            "attackTypes": attack_types(s for v in versions for s in v.get("attack_style", [])),
            "superior": superior,
            "boss": boss,
            "places": sorted(set(own(name, found))),
        }
        for field in ("masters", "notMasters") if boss else ():
            if BOSSES[name].get(field):
                variant[field] = BOSSES[name][field]
        base = next((superior_of[p] for p in sorted(pages) if p in superior_of), None)
        if superior and base:
            variant["superiorOf"] = base
        # A boss whose loot is on another wiki page (the Grotesque Guardians') takes its drops from there too
        loot_pages = pages | set(BOSSES[name].get("dropPages", []) if boss else [])
        carry = carry_for(loot_pages, wiki)
        if carry:
            variant["carry"] = carry
        rare, always = drops_for(loot_pages, wiki, generic)
        if rare:
            variant["drops"] = rare
        if always:
            variant["alwaysDrops"] = always
        combat = combat_of(versions, wiki)
        if combat:
            variant["combat"] = combat
        attributes = sorted({a for p in pages for a in wiki.get("attributes", {}).get(p, [])})
        if attributes:
            variant["attributes"] = attributes
        if weak:
            (element, percent), _ = weak.most_common(1)[0]
            # The wiki says "None" for monsters with no elemental weakness; only real elements are shown
            if element.lower() in ELEMENTS:
                variant["weakness"] = {"element": element.lower(), "percent": percent}
        out.append(variant)
    by_name_out = {v["name"]: v for v in out}
    for name, beside in pending:
        extra = [k for k in own(name, beside_places(beside, anchors)) if (name, k) not in NOT_AT]
        if extra and name in by_name_out:
            by_name_out[name]["places"] = sorted(set(by_name_out[name]["places"]) | set(extra))
    out.sort(key=lambda v: (v["superior"], v["boss"], v["level"][0] if v["level"] else 0, v["name"]))
    return out


# Wiki infobox_monster field -> bundled name, for the gear-up DPS maths (SlayerLocationData.Combat)
COMBAT_KEYS = [("defence_level", "defence"), ("magic_level", "magic"), ("magic_attack_bonus", "magicAttack"),
               ("stab_defence_bonus", "stab"), ("slash_defence_bonus", "slash"), ("crush_defence_bonus", "crush"),
               ("magic_defence_bonus", "magicDefence"), ("light_range_defence_bonus", "light"),
               ("standard_range_defence_bonus", "standard"), ("heavy_range_defence_bonus", "heavy"), ("size", "size")]


def combat_of(versions, wiki):
    """The defence stats of a monster's most common version (the first such version on a tie), or None.

    A version's stats are the combat row with its page, version name, combat level and hitpoints (some pages repeat a
    version name). Zeros are left out to keep the file small; the plugin reads a missing value as 0 (size as 1).
    """
    index = wiki.get("_combat_index")
    if index is None:
        index = {}
        for r in wiki.get("combat", []):
            key = (r["page_name"], r.get("version_anchor", ""), r.get("combat_level"), r.get("hitpoints"))
            index.setdefault(key, []).append(r)
        wiki["_combat_index"] = index
    seen = Counter()
    for v in versions:
        key = (v["page_name"], v.get("version_anchor", ""), v.get("combat_level"), v.get("hitpoints"))
        for row in index.get(key, []):
            if "defence_level" in row:
                seen[tuple(row.get(field) or 0 for field, _ in COMBAT_KEYS)] += 1
    if not seen:
        return None
    values, _ = seen.most_common(1)[0]
    return {name: value for (_, name), value in zip(COMBAT_KEYS, values) if value}


# Elements the panel knows (TaskTags.Element)
ELEMENTS = {"air", "water", "earth", "fire"}
# Attack styles the panel knows (TaskTags.Style)
ATTACK_TYPES = {"melee", "ranged", "magic"}


# Task names in slayer_tasks*.json that differ from slayer_areas.json
INFO_ALIASES = {
    "cave kraken": "cave kraken (kraken)",
    "hydras": "hydras (regular hydra + alchemical hydra)",
    "kalphite": "kalphites",
    "lizardmen": "lizardmen (incl. brutes and shamans)",
    "mutated zygomites": "zygomites",
    "vampyres": "vampyres / vyrewatch",
}

INFO_FIELDS = ["weakness", "elementalWeakness", "style", "monsterAttackStyle", "protectionPrayer", "requiredItems",
               "notableDrops"]


# Prayer advice that tells the player to switch prayers during a fight (boss forms, phases, specials). The plugin
# hub's guidelines rule out prayer-switching advice and prayer recommendations for bosses, so these are reworded to
# the plain prayer for the normal monsters, or dropped. None removes the advice.
PRAYER_REWRITES = {
    "aquanites": "Protect from Magic",
    "custodian stalkers": "Protect from Melee",
    "hydras": None,
    "kalphite": "Protect from Melee for the standard kalphites.",
}
PRAYER_SWITCHING = re.compile(r"\b(switch|swap|flick|alternat|phase|rotation|per form)", re.IGNORECASE)


# Gear one place needs, said on that place's card rather than for the whole task
PLACE_NOTES = {
    "karuulm_slayer_dungeon": "Wear boots of stone, boots of brimstone or granite boots for the hot floor "
                              "(not needed with the elite Kourend & Kebos Diary).",
}
# The same advice in a task's "Bring" text, removed there so it doesn't apply to every place
PLACE_ONLY_ITEMS = re.compile(r"(?:Mandatory:\s*)?[^.;]*\b(?:boots of stone|granite boots|not covered by a slayer helm\w*|does not cover the floor damage)\b[^.;]*(?:\([^)]*\))?[^.;]*[.;]\s*",
                              re.IGNORECASE)


def load_info(folder):
    info = {}
    for name in ("slayer_tasks.json", "slayer_tasks_supplement.json"):
        path = folder / name
        if path.exists():
            for t in json.loads(path.read_text()):
                info.setdefault(t["task"].lower(), t)
    return info


def task_info(info, name):
    t = info.get(INFO_ALIASES.get(name.lower(), name.lower()))
    if not t:
        return None
    out = {k: t[k].strip() for k in INFO_FIELDS if isinstance(t.get(k), str) and t[k].strip()}
    if name.lower() in PRAYER_REWRITES:
        rewrite = PRAYER_REWRITES[name.lower()]
        if rewrite is None:
            out.pop("protectionPrayer", None)
        else:
            out["protectionPrayer"] = rewrite
    if "requiredItems" in out:
        bring = PLACE_ONLY_ITEMS.sub("", out["requiredItems"]).strip()
        if bring:
            out["requiredItems"] = bring[0].upper() + bring[1:]
        else:
            del out["requiredItems"]
    return out or None


# Shown on a guide place no monster of the task could be matched to (the panel says which monster is unknown)
NO_MONSTER = "noMonster"
# The reviewed reason, from NO_MONSTER_PLACES, bundled with it
NO_MONSTER_WHY = "noMonsterWhy"

# Guide places linked to a monster by hand, from a wiki spawn spot that names them neither the same nor close enough
# for own_places, with the points of that spot the place stands for (all of them when None). Each is checked against
# tools/data/wiki_monsters.json (the spot must be on the monster's pages, with these points), and the place takes the
# points when it has none, so Go can path there; the points it stands for make no wiki place of their own (spot_points).
# (task, place key) -> (monster, wiki spot, points or None, evidence).
# The Dark Altar points are split by side of the altar (about 1712,3883): west towards the CIS fairy ring (about
# 1639,3868), south towards the Blood Altar (about 1716,3827), east towards the Soul Altar (about 1815,3856).
SPOT_PLACES = {
    ("Scorpions", "stonecutter_outpost_temple_east_of_colossal_wyrm_remains"): (
        "Scorpion", "South-west of Stonecutter Outpost", None,
        "OSRS Wiki Slayer_reward_point#Mazchna_boosting & Scorpion page: multi-combat cannonable scorpions in "
        "Avium Savannah, south-west of Stonecutter Outpost"),
    ("Bats", "west_of_dark_altar_path_towards_fairy_ring"): (
        "Giant bat", "Dark Altar", [[1612, 3849, 0], [1633, 3842, 0], [1633, 3879, 0], [1662, 3870, 0],
                                    [1673, 3861, 0]],
        "the Giant bat page's \"Dark Altar\" spawns west of the altar, on the path to the fairy ring"),
    ("Bats", "south_of_dark_altar_path_towards_blood_altar"): (
        "Giant bat", "Dark Altar", [[1700, 3857, 0], [1709, 3860, 0]],
        "the Giant bat page's \"Dark Altar\" spawns just south of the altar, towards the Blood Altar"),
    ("Bats", "east_of_dark_altar_path_towards_soul_altar"): (
        "Giant bat", "Dark Altar", [[1732, 3855, 0], [1743, 3892, 0]],
        "the Giant bat page's \"Dark Altar\" spawns east of the altar, towards the Soul Altar"),
    # Krystilia's list; the normal list calls the same spot "Outside the Wilderness Resource Area"
    ("Hellhounds", "north_east_of_the_deserted_keep"): (
        "Hellhound", "Outside of the Wilderness Resource Area", None,
        "the Hellhound page's only surface Wilderness spawns (3169-3191, 3906-3956) are just north-east of the "
        "Deserted Keep's lever landing (about 3154,3924)"),
    ("Birds", "farmer_freds_chicken_pen"): (
        "Chicken", "Lumbridge West Farm", None,
        "Fred the Farmer's farm is north-west of Lumbridge, south of the windmill (wiki Fred_the_Farmer); the Chicken "
        "page's \"Lumbridge West Farm\" spawns (3171-3191, 3277-3305) are his pen and yard"),
    ("Dwarves", "falador_near_the_mining_guild_ladders"): (
        "Dwarf", "Surface of Mining Guild", None,
        "the Dwarf page's \"Surface of Mining Guild\" spawns (3012-3025, 3333-3347, plane 0) are the guild's surface "
        "entrance building in Falador, where the ladders down are; wiki Mining_Guild: both entrances \"are guarded by "
        "dwarves\""),
    ("Ghosts", "temple_in_the_golem"): (
        "Ghost", "Ruins of Uzer Temple Basement", None,
        "wiki Ruins_of_Uzer, Temple: \"Underneath the city lies the temple basement. ... A few ghosts lurk in the "
        "hallways\", with the portal to Thammaron's realm from The Golem"),
    # The guide row names both; the list's own tarns_lair is the Tarn's Lair part
    ("Skeletons", "tarns_lair_abandoned_mine"): (
        "Skeleton", "Abandoned Mine (Level 1)", None,
        "the Skeleton (Tarn's Lair) page has a spot \"Abandoned Mine (Level 1)\" and says these skeletons are found "
        "\"inside Tarn's Lair, the Abandoned Mine, and around the Ruins of Ullek\""),
    # Not the list's south_west_wilderness_mine (about 3014,3589, the Skeleton page's "South-west Wilderness mine")
    ("Skeletons", "southern_wilderness_mine"): (
        "Skeleton", "Wilderness, north of Edgeville", [[3102, 3569, 0], [3103, 3567, 0], [3104, 3566, 0],
                                                      [3106, 3567, 0], [3106, 3570, 0]],
        "wiki Southern_Wilderness_mine (the \"Skeleton mine\", about 3105,3569) \"is filled with several aggressive "
        "level 22 and 25 Skeletons\"; these are the Skeleton page's \"Wilderness, north of Edgeville\" spawns there"),
    # Moss giants: the Moss giant page's only Wilderness spot is "Wilderness Pond" (3139-3147, 3805-3826), south-east
    # of the Lava Maze; the normal list calls it the pond reachable by canoe, Krystilia's south-east of the Lava Maze
    ("Moss giants", "wilderness_by_the_pond_reachable_using_a_canoe"): (
        "Moss giant", "Wilderness Pond", None, "the Moss giant page's only Wilderness spot, by the pond"),
    ("Moss giants", "south_east_of_the_lava_maze"): (
        "Moss giant", "Wilderness Pond", None,
        "the Moss giant page's \"Wilderness Pond\" spawns are south-east of the Lava Maze (about 3060,3850)"),
    # https://oldschool.runescape.wiki/w/Slayer_task/Green_dragons lists four Wilderness clusters: west of the Dark
    # Warriors' Fortress, north of the Graveyard of Shadows, south of the Lava Maze, and "South of Venenatis" (the
    # 11 dragons "East of the Bone Yard Hunter area", the largest). Krystilia's list has the first three under their own
    # names, so its "South-west of the Bone Yard" is the fourth; PLACE_OVERRIDES gives it the wiki's name
    ("Green dragons", "south_west_of_the_bone_yard"): (
        "Green dragon", "East of the Bone Yard Hunter area", None,
        "the only Wilderness surface cluster of the task page that the list has under no other name"),
    # The Silk Chasm's entrance is at 3320,3798; the Black Knight page's "North-east of Bone Yard (Wilderness)" spawns
    # (3308-3317, 3765-3773) are just south of it
    ("Black knights", "south_of_silk_chasm"): (
        "Black Knight", "North-east of Bone Yard (Wilderness)", None,
        "the Black Knight spawns just south of the Silk Chasm entrance"),
    # The Mammoth page's only spot (3159-3173, 3587-3599) is west of the Wilderness Chaos Temple (about 3236,3635)
    ("Mammoths", "west_of_the_chaos_temple"): (
        "Mammoth", "South-east of Ferox Enclave", None, "the Mammoth page's only spot, west of the Chaos Temple"),
    # The Graveyard of Heroes is in Shayzien (about 1485,3565); these are the Bat page's "Great Kourend" spawns there
    ("Bats", "graveyard_of_heroes"): (
        "Bat", "Great Kourend", [[1480, 3559, 0], [1482, 3570, 0], [1490, 3557, 0]],
        "the Bat page's Great Kourend spawns at the Graveyard of Heroes"),
    # The Karamja Volcano dungeon is the Crandor and Karamja Dungeon under the volcano
    ("Bats", "karamja_volcano_dungeon"): (
        "Giant bat", "Crandor and Karamja Dungeon", None,
        "the Giant bat page's spawns in the dungeon under the Karamja volcano"),
    ("Bats", "deep_wilderness_west_of_mage_arena"): (
        "Giant bat", "West of Mage Arena", None, "the Giant bat page's \"West of Mage Arena\" spawns"),
    ("Bats", "the_underground_pass_part_1"): (
        "Giant bat", "Underground Pass (Part 1)", None, "the Giant bat page's \"Underground Pass (Part 1)\" spawns"),
    ("Bats", "the_underground_pass_part_2"): (
        "Giant bat", "Underground Pass (Part 2)", None, "the Giant bat page's \"Underground Pass (Part 2)\" spawns"),
    # The three cages the Lesser demon page names "<town> - <where>", one demon each, upstairs
    ("Lesser demons", "cage_on_the_top_floor_of_kourend_castle"): (
        "Lesser demon", "Kourend Castle - Cage on the top floor", None, "the Lesser demon page's spot of that name"),
    ("Lesser demons", "cage_on_the_top_floor_of_wizards_tower"): (
        "Lesser demon", "Wizards' Tower - Cage on the top floor", None, "the Lesser demon page's spot of that name"),
    ("Lesser demons", "councillor_hughes_house_in_kingstown"): (
        "Lesser demon", "Kingstown - Councillor Hughes' house", None, "the Lesser demon page's spot of that name"),
    # The normal list's Lava Maze is the Lesser demon page's Lava Maze spot (Krystilia's list calls it the muddy chest)
    ("Lesser demons", "lava_maze"): (
        "Lesser demon", "Wilderness - by the muddy chest in the Lava Maze", None,
        "the Lesser demon page's only Lava Maze spot"),
    # https://oldschool.runescape.wiki/w/Slayer_task/Bears location table: the bear cub pins of "Fremennik Province -
    # woods outside of Rellekka" and "Great Kourend - north of Land's End" are the Bear Cub page's spots of those names;
    # its "Great Kourend - Farming Guild" black bear pins (1319,3710 and 1322,3713) are the Black bear page's "East of
    # the Farming Guild"; its "West of Lletya" grizzly pin (2293,3156) is in the Grizzly bear page's "Isafdar"; its
    # "West of the Graveyard of Shadows" pins are the Grizzly bear page's "North-west of the Ferox Enclave"
    ("Bears", "fremennik_province_woods_outside_of_rellekka"): (
        "Bear Cub", "Woods outside of Rellekka", None, "the task page's bear cub pins there"),
    ("Bears", "great_kourend_north_of_lands_end"): (
        "Bear Cub", "North of Land's End", None, "the task page's bear cub pins there"),
    ("Bears", "great_kourend_farming_guild"): (
        "Black bear", "East of the Farming Guild", None, "the task page's black bear pins for the Farming Guild"),
    ("Bears", "west_of_lletya"): (
        "Grizzly bear", "Isafdar", [[2293, 3156, 0]], "the task page's grizzly bear pin west of Lletya"),
    ("Bears", "west_of_the_graveyard_of_shadows"): (
        "Grizzly bear", "North-west of the Ferox Enclave", None,
        "the task page's ten grizzly pins west of the Graveyard of Shadows are this spot's"),
    # The Guard (Prifddinas) page's "Prifddinas" spot has a pair of guards at each of the city's four gates (the
    # city's walls run about 3207-3321, 6023-6136): the pins Slayer_task/Elves shows at 3261,6026 and 3266,6026 are the
    # south gate's
    ("Elves", "prifddinas_south_gate"): (
        "Guard", "Prifddinas", [[3261, 6026, 0], [3266, 6026, 0]], "the pair of guards at the city's south gate"),
    ("Elves", "prifddinas_north_gate"): (
        "Guard", "Prifddinas", [[3261, 6133, 0], [3266, 6133, 0]], "the pair of guards at the city's north gate"),
    ("Elves", "prifddinas_west_gate"): (
        "Guard", "Prifddinas", [[3210, 6077, 0], [3210, 6082, 0]], "the pair of guards at the city's west gate"),
    ("Elves", "prifddinas_east_gate"): (
        "Guard", "Prifddinas", [[3318, 6077, 0], [3318, 6082, 0]], "the pair of guards at the city's east gate"),
}
# Guide places linked to a monster by hand from pins of the wiki's Slayer task page that no monster page in
# tools/data/wiki_monsters.json has (the monster pages lag the task page): (task, place key) -> (monster, points,
# evidence). The place gets the points.
PIN_PLACES = {
    # https://oldschool.runescape.wiki/w/Slayer_task/Bears: "South-east of Dark Warriors' Fortress", three grizzly
    # pins, "This location is in the Wilderness."
    ("Bears", "south_east_of_dark_warriors_fortress"): (
        "Grizzly bear", [[3075, 3608, 0], [3078, 3601, 0], [3083, 3597, 0]],
        "the task page's three grizzly bear pins there"),
}
# Guide places that are no place for the task's monsters, left out: (task, place key) -> evidence
DROP_PLACES = {
    # https://oldschool.runescape.wiki/w/Slayer_task/Bears: "South of the Demonic Ruins (Callisto's Den)", its only pin
    # "Callisto's Den Entrance"; Callisto has his lair (boss_callistos_den), and no bear page has a spawn there
    ("Bears", "demonic_ruins"): "the way into Callisto's Den, which is Callisto's lair (boss_callistos_den)",
}
# https://oldschool.runescape.wiki/w/Ruins_of_Tapoyauik: "after completion of which the ruins become populated ... Cave
# crawler, post-quest ... Ice warrior, post-quest ... Frost nagua ... only on bottom floor post-quest"; the chilled
# jellies are by the lift platform, used "after completion of The Heart of Darkness". (The frost crabs aren't marked
# post-quest, so the Crabs place keeps the guide's gate.)
HEART_OF_DARKNESS = {"requirements": {"questsFinished": ["THE_HEART_OF_DARKNESS"]}}
SHADOW_DUNGEON = {
    # https://oldschool.runescape.wiki/w/Shadow_Dungeon: "the dungeon used during Desert Treasure I ... To be able to
    # see the ladder, players are required to wear the ring of visibility or the ring of shadows"
    "requirements": {"questsStarted": ["DESERT_TREASURE_I"]},
    "note": "Wear a ring of visibility (from Desert Treasure I) or a ring of shadows to see the ladder, east of "
            "Baxtorian Falls.",
}
# Gates, notes and names the guide rows lack, each checked on the OSRS Wiki: (task, place key) -> {"requirements":
# added to the place's, "note": said after the place's note, "label": the place's name instead}. A key may be a wiki
# place's (wiki_...). Slayer levels are boostable (https://oldschool.runescape.wiki/w/Temporary_skill_boost/Slayer:
# "Players can boost the Slayer skill in order to be able to kill higher-level Slayer monsters").
PLACE_OVERRIDES = {
    # https://oldschool.runescape.wiki/w/Brutal_black_dragon: "slaylvl = 77"; they are the task's only monster there
    ("Black dragons", "catacombs_of_kourend"): {
        "requirements": {"skills": {"SLAYER": 77}, "boostable": ["SLAYER"]},
        "note": "The brutal black dragons need 77 Slayer (boosts count).",
    },
    # https://oldschool.runescape.wiki/w/Araxyte: "slaylvl = 92"; the cave's only spiders are araxytes
    ("Spiders", "morytania_spider_cave"): {
        "requirements": {"skills": {"SLAYER": 92}, "boostable": ["SLAYER"]},
        "note": "The araxytes need 92 Slayer (boosts count).",
    },
    # https://oldschool.runescape.wiki/w/Tarn%27s_Lair: "The Haunted Mine quest is required to access Tarn's Lair"
    # (the Abandoned Mine spot, tarns_lair_abandoned_mine, is outside the lair and keeps the guide's gate)
    ("Skeletons", "tarns_lair"): {"requirements": {"questsFinished": ["HAUNTED_MINE"]}},
    ("Terror dogs", "tarns_lair"): {"requirements": {"questsFinished": ["HAUNTED_MINE"]}},
    ("Cave crawlers", "ruins_of_tapoyauik"): HEART_OF_DARKNESS,
    ("Jellies", "ruins_of_tapoyauik"): HEART_OF_DARKNESS,
    ("Ice warriors", "ruins_of_tapoyauik"): HEART_OF_DARKNESS,
    ("Lesser Nagua", "ruins_of_tapoyauik"): HEART_OF_DARKNESS,
    # https://oldschool.runescape.wiki/w/Slayer_task/Wyrms: "Before partially completing Fallen From Grace, only the
    # wyrmlings on the island's surface are accessible" (the adults and strykewyrms get a cavern place: SPLIT_PLACES)
    ("Wyrms", "wyrmscraig"): {"note": "Only the wyrmlings are on the surface."},
    # https://oldschool.runescape.wiki/w/Wyrmscraig_Cavern: "accessible after partial completion of Fallen From
    # Grace"; this place's mountain trolls are the wiki's "Wyrmscraig Cavern" spot (PLACE_ALIASES)
    ("Trolls", "wyrmscraig"): {
        "requirements": {"questsStarted": ["FALLEN_FROM_GRACE"]},
        "note": "The mountain trolls are in the Wyrmscraig Cavern, open after part of Fallen From Grace.",
    },
    # https://oldschool.runescape.wiki/w/Earth_warrior: "This area can only be accessed via the monkey bars, requiring
    # level 15 Agility"
    ("Earth warriors", "edgeville_dungeon"): {"requirements": {"skills": {"AGILITY": 15}}},
    # https://oldschool.runescape.wiki/w/Vyrewatch_Sentinel: "can be fought after completing the Sins of the Father
    # quest" (the other vampyres of Darkmeyer are there during the quest; VARIANT_REQUIREMENTS)
    ("Vampyres", "darkmeyer"): {"note": "Vyrewatch Sentinels only after Sins of the Father is finished."},
    # Mature_custodian_stalker "slaylvl = 67", Elder_custodian_stalker "slaylvl = 76" (Juvenile 54, the task's own
    # level); VARIANT_REQUIREMENTS
    ("Custodian stalkers", "stalker_den"): {
        "note": "Mature custodian stalkers need 67 Slayer and elder ones 76 (boosts count).",
    },
    # https://oldschool.runescape.wiki/w/Iceberg: "It can only be accessed by those who have gone halfway through Cold
    # War. Players can travel back to the iceberg after the quest is completed by talking to Larry on the dock
    # north-east of Rellekka"; the Icelord page's only spot is "Iceberg"
    ("Ice warriors", "wiki_iceberg"): {
        "requirements": {"questsStarted": ["COLD_WAR"]},
        "note": "Needs part of Cold War. Larry's boat from the dock north-east of Rellekka.",
    },
    # https://oldschool.runescape.wiki/w/Mogre_Camp: "an underwater area accessed during and after saving Pirate Pete
    # for Recipe for Disaster ... the player must equip a fishbowl helmet and a diving apparatus, or a medallion of the
    # deep, and weigh less than 28 kilograms, and speak to Murphy at Port Khazard"
    ("Crabs", "wiki_mogre_camp"): {
        "requirements": {"questsStarted": ["RECIPE_FOR_DISASTER__PIRATE_PETE"]},
        "note": "Underwater, from the Pirate Pete part of Recipe for Disaster: wear a fishbowl helmet and diving "
                "apparatus (or a medallion of the deep), weigh under 28 kg, and talk to Murphy at Port Khazard.",
    },
    ("Skeletons", "wiki_shadow_dungeon"): SHADOW_DUNGEON,
    ("Dogs", "wiki_shadow_dungeon"): SHADOW_DUNGEON,
    # https://oldschool.runescape.wiki/w/Slayer_task/Red_dragons: "Brimhaven Dungeon requires at least 30 Agility";
    # https://oldschool.runescape.wiki/w/Brimhaven_Dungeon: "To get further in the dungeon (Black Demons and beyond),
    # you will need at least a Woodcutting level of 34"
    ("Red dragons", "brimhaven_dungeon"): {
        "note": "The red dragons are past the black demons: 34 Woodcutting for the vines, or 30 Agility for the "
                "shortcuts.",
    },
    # https://oldschool.runescape.wiki/w/Slayer_task/Blue_dragons: "Taverley Dungeon requires a dusty key or level 70
    # Agility to access"; Taverley_Dungeon: "Obstacle pipe between the entrance and blue dragons, requires 70 Agility"
    ("Blue dragons", "taverley_dungeon"): {
        "note": "Needs a dusty key (from Velrak in the dungeon) or 70 Agility for the pipe shortcut.",
    },
    # The wiki's name for the cluster (SPOT_PLACES): it is south-east of the Bone Yard, not south-west
    ("Green dragons", "south_west_of_the_bone_yard"): {"label": "East of the Bone Yard Hunter area"},
    ("Scorpions", "stonecutter_outpost_temple_east_of_colossal_wyrm_remains"): {
        "label": "Avium Savannah (SW of Stonecutter Outpost)",
        "note": "Multi-combat cannon spot (Quetzal whistle to Colossal Wyrm Remains, or fairy ring AJP).",
    },
    # Caged / fenced enclosures where standard melee cannot reach the monsters (skipped by Go to nearest)
    ("Bears", "ardougne_zoo"): {
        "rangedMagicOnly": True,
        "note": "Behind a zoo fence: Ranged, Magic, or halberd only (no standard melee).",
    },
    ("Birds", "wiki_ardougne_zoo"): {
        "rangedMagicOnly": True,
        "note": "Behind a zoo fence: Ranged, Magic, or halberd only (no standard melee).",
    },
    ("Hill giants", "ardougne_zoo"): {
        "rangedMagicOnly": True,
        "note": "Behind a zoo fence: Ranged, Magic, or halberd only (no standard melee).",
    },
    ("Lesser demons", "cage_on_the_top_floor_of_kourend_castle"): {
        "rangedMagicOnly": True,
        "note": "Inside a cage: Ranged or Magic only (no melee).",
    },
    ("Lesser demons", "cage_on_the_top_floor_of_wizards_tower"): {
        "rangedMagicOnly": True,
        "note": "Inside a cage: Ranged or Magic only (no melee).",
    },
    ("Monkeys", "ardougne_zoo"): {
        "rangedMagicOnly": True,
        "note": "Behind a zoo fence: Ranged, Magic, cannon, or halberd only (no standard melee).",
    },
    ("Scorpions", "ardougne_zoo"): {
        "rangedMagicOnly": True,
        "note": "Behind a zoo fence: Ranged, Magic, or halberd only (no standard melee).",
    },
    ("Wolves", "ardougne_zoo"): {
        "rangedMagicOnly": True,
        "note": "Behind a zoo fence: Ranged, Magic, or halberd only (no standard melee).",
    },
}
# A monster that needs more than its place does, on the variant (the place's note says it too): (task, monster) ->
# requirements
VARIANT_REQUIREMENTS = {
    ("Custodian stalkers", "Mature custodian stalker"): {"skills": {"SLAYER": 67}, "boostable": ["SLAYER"]},
    ("Custodian stalkers", "Elder custodian stalker"): {"skills": {"SLAYER": 76}, "boostable": ["SLAYER"]},
    ("Vampyres", "Vyrewatch Sentinel"): {"questsFinished": ["SINS_OF_THE_FATHER"]},
}
# Variant-specific "Bring" drawer text when a task's monsters have different item/gear requirements (e.g. Sulphur
# Lizards in Karuulm don't use ice coolers, Baby dragons don't breathe dragonfire, Feral Vampyres don't need a flail):
# (task, monster) -> text shown in the Bring drawer when that monster is selected.
_SILVER_VAMPYRE_BRING = ("Mandatory: a silver weapon (e.g. Wolfbane, Silverlight, silver bolts, or Ivandis/Blisterwood "
                         "flail), or any weapon at half damage with Efaritay's aid.")
_TIER3_VAMPYRE_BRING = ("Mandatory: a tier 3 vampyre weapon (Ivandis flail, Blisterwood flail/sickle/stakes, Hallowed "
                        "flail, or Sunspear). Efaritay's aid and a Slayer helmet do not cover them.")
_ICE_TROLL_BRING = "Neitiznot shield recommended to reduce ranged damage from ice troll females; cannon recommended."
_REVENANT_BRING = ("Strongly recommended: charged bracelet of ethereum to reduce revenant damage, plus Wilderness "
                   "escape supplies.")
_GORILLA_BRING = ("Gear switch (2 combat styles, e.g. melee + ranged) since they switch protection prayers; demonbane "
                  "weapons (Arclight/Emberlight, Scorching bow) shine here.")
VARIANT_BRING = {
    ("Lizards", "Sulphur Lizard"): "No ice coolers needed. Wear boots of stone, boots of brimstone, or granite boots "
                                   "for the hot Karuulm floor (not needed with the Elite Kourend & Kebos Diary).",
    ("Lizards", "Grimy Lizard"): "No ice coolers or desert heat protection needed (found in Neypotzli / Tonali Cavern; "
                                 "requires 44 Slayer).",
    ("Vampyres", "Feral Vampyre"): "No special weapon needed - Feral vampyres take normal damage from any weapon.",
    ("Vampyres", "Vampyre Juvenile"): _SILVER_VAMPYRE_BRING,
    ("Vampyres", "Vampyre Juvinate"): _SILVER_VAMPYRE_BRING,
    ("Vampyres", "Vyrewatch"): _TIER3_VAMPYRE_BRING,
    ("Vampyres", "Vyrewatch Sentinel"): _TIER3_VAMPYRE_BRING + " Vyre noble outfit needed to enter Darkmeyer.",
    ("Vampyres", "Venator"): _TIER3_VAMPYRE_BRING,
    ("Black dragons", "Baby black dragon"): "None - baby dragons do not breathe dragonfire.",
    ("Blue dragons", "Baby blue dragon"): "None - baby dragons do not breathe dragonfire.",
    ("Red dragons", "Baby red dragon"): "None - baby dragons do not breathe dragonfire.",
    ("Metal dragons", "Adamant dragon"): "Mandatory: dragonfire protection (super antifire + anti-dragon/dragonfire "
                                         "shield) and antipoison/anti-venom for their poison attack.",
    ("Metal dragons", "Rune dragon"): "Mandatory: dragonfire protection (super antifire + anti-dragon/dragonfire "
                                      "shield) and insulated boots to reduce their lightning attack.",
    ("Wyrms", "Wyrm"): "Wear boots of stone, boots of brimstone, or granite boots in Karuulm Slayer Dungeon (not "
                       "needed with the Elite Kourend & Kebos Diary or in Wyrmscraig Cavern).",
    ("Wyrms", "Wyrmling"): "None - no hot-floor hazard in Neypotzli or Wyrmscraig.",
    ("Lizardmen", "Lizardman shaman"): "Mandatory: Shayzien armour tier 5 (or Slayer helmet (i) after the Hard Kourend "
                                       "& Kebos Diary) to block acid spits, plus antipoison.",
    ("Lizardmen", "Lizardman"): "None required; antipoison useful. Xeric's talisman speeds travel to Kebos.",
    ("Lizardmen", "Lizardman brute"): "None required; antipoison useful. Xeric's talisman speeds travel to Kebos.",
    ("Warped creatures", "Warped Terrorbird"): "Mandatory: a crystal chime in your inventory to hurt them, plus "
                                               "earmuffs or a Slayer helmet to halve their max hit.",
    ("Warped creatures", "Warped Tortoise"): "Mandatory: a crystal chime in your inventory to hurt them (earmuffs are "
                                             "only needed for Warped Terrorbirds).",
    ("Ogres", "Mogre"): "Mandatory: fishing explosives to lure mogres from ominous fishing spots.",
    ("Ogres", "Zogre"): "Brutal arrows or Crumble Undead / Magic recommended (normal weapons deal reduced damage); "
                        "bring Relicym's balm or antipoison for disease.",
    ("Ogres", "Skogre"): "Brutal arrows or Crumble Undead / Magic recommended (normal weapons deal reduced damage); "
                         "bring Relicym's balm or antipoison for disease.",
    ("Rats", "Brine rat"): "Mandatory: spade to dig into the Brine Rat Cavern (after Olaf's Quest).",
    ("Black demons", "Demonic gorilla"): _GORILLA_BRING,
    ("Monkeys", "Demonic gorilla"): _GORILLA_BRING,
    ("Greater demons", "Tormented Demon"): "Gear switch (2 combat styles) since they switch protection prayers; "
                                           "demonbane weapons (Emberlight, Scorching bow, Purging staff) and a heavy "
                                           "slow weapon for shield-drop punishes shine here.",
    ("Trolls", "Mountain troll"): "None mandatory; cannon recommended.",
    ("Trolls", "Ice troll"): _ICE_TROLL_BRING,
    ("Trolls", "Ice troll runt"): _ICE_TROLL_BRING,
    ("Trolls", "Ice troll female"): _ICE_TROLL_BRING,
    ("Trolls", "Ice troll male"): _ICE_TROLL_BRING,
    ("Trolls", "Ice troll grunt"): _ICE_TROLL_BRING,
    ("Trolls", "Frenzied ice troll runt"): _ICE_TROLL_BRING,
    ("Trolls", "Frenzied ice troll female"): _ICE_TROLL_BRING,
    ("Trolls", "Frenzied ice troll male"): _ICE_TROLL_BRING,
    ("Trolls", "Frenzied ice troll grunt"): _ICE_TROLL_BRING,
    ("Ghosts", "Ghost"): "None mandatory (Ectoplasmator gives Prayer XP on kills).",
    ("Ghosts", "Forgotten Soul"): "None mandatory (Ectoplasmator gives Prayer XP on kills).",
    ("Ghosts", "Tortured soul"): "None mandatory (Ectoplasmator gives Prayer XP on kills).",
    ("Ghosts", "Revenant imp"): _REVENANT_BRING,
    ("Ghosts", "Revenant goblin"): _REVENANT_BRING,
    ("Ghosts", "Revenant pyrefiend"): _REVENANT_BRING,
    ("Ghosts", "Revenant hobgoblin"): _REVENANT_BRING,
    ("Ghosts", "Revenant cyclops"): _REVENANT_BRING,
    ("Ghosts", "Revenant hellhound"): _REVENANT_BRING,
    ("Ghosts", "Revenant demon"): _REVENANT_BRING,
    ("Ghosts", "Revenant ork"): _REVENANT_BRING,
    ("Ghosts", "Revenant dark beast"): _REVENANT_BRING,
    ("Ghosts", "Revenant knight"): _REVENANT_BRING,
    ("Ghosts", "Revenant dragon"): _REVENANT_BRING,
}
# Variant-specific combat metadata overrides when a monster differs fundamentally from its parent task's generic
# advice (e.g. Tormented Demons and Demonic Gorillas switch between melee/ranged/magic and protection prayers, so
# showing Greater/Black demons' "Protect from Melee", "melee (slash)", or "barrage" is misleading):
# (task, monster) -> {"attackStyle": ..., "style": ..., "hidePrayer": True}
_MULTI_SWITCH_ATTACK = "Melee, ranged and magic (switches attack styles and protection prayers)"
_REV_ATTACK = "Melee, ranged and magic (rapid mixed combat styles)"
VARIANT_COMBAT = {
    ("Greater demons", "Tormented Demon"): {
        "attackStyle": _MULTI_SWITCH_ATTACK,
        "style": "Melee, ranged or magic (2 styles)",
        "hidePrayer": True,
    },
    ("Black demons", "Demonic gorilla"): {
        "attackStyle": _MULTI_SWITCH_ATTACK,
        "style": "Melee or ranged (2 styles)",
        "hidePrayer": True,
    },
    ("Monkeys", "Demonic gorilla"): {
        "attackStyle": _MULTI_SWITCH_ATTACK,
        "style": "Melee or ranged (2 styles)",
        "hidePrayer": True,
    },
    ("Monkeys", "Tortured gorilla"): {
        "attackStyle": "Melee, ranged and magic",
        "hidePrayer": True,
    },
    ("Ghosts", "Revenant imp"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant goblin"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant pyrefiend"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant hobgoblin"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant cyclops"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant hellhound"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant demon"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant ork"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant dark beast"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant knight"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
    ("Ghosts", "Revenant dragon"): {"attackStyle": _REV_ATTACK, "hidePrayer": True},
}
# Mandatory Slayer equipment, finishers, and protective gear by (task, monster) -> tuple of CarryItem keys.
# Dragonfire & icy breath are already added in carry_for(); Karuulm hot-floor boots are also added dynamically in
# CarryItem.suggest() for any Konar task assigned solely to Karuulm Slayer Dungeon (unless Elite Kourend Diary is done).
VARIANT_MANDATORY_CARRY = {
    # Finishers and Slayer tools (never covered by Slayer helmet)
    ("Gargoyles", "Gargoyle"): ("rockHammer",),
    ("Gargoyles", "Marble gargoyle"): ("rockHammer",),
    ("Gargoyles", "Grotesque Guardians"): ("rockHammer",),
    ("Lizards", "Small Lizard"): ("iceCooler",),
    ("Lizards", "Desert Lizard"): ("iceCooler",),
    ("Lizards", "Lizard"): ("iceCooler",),
    ("Lizards", "Sulphur Lizard"): ("bootsOfStone",),
    ("Rockslugs", "Rockslug"): ("bagOfSalt",),
    ("Rockslugs", "Giant rockslug"): ("bagOfSalt",),
    ("Mutated zygomites", "Zygomite"): ("fungicideSpray",),
    ("Mutated zygomites", "Ancient Zygomite"): ("fungicideSpray",),
    ("Mogres", "Mogre"): ("fishingExplosive",),
    ("Ogres", "Mogre"): ("fishingExplosive",),
    ("Molanisks", "Molanisk"): ("slayerBell",),
    ("Warped creatures", "Warped Terrorbird"): ("crystalChime", "earmuffs"),
    ("Warped creatures", "Warped Tortoise"): ("crystalChime",),
    ("Warped creatures", "Mutated Terrorbird"): ("crystalChime", "earmuffs"),
    ("Warped creatures", "Mutated Tortoise"): ("crystalChime",),
    ("Harpie bug swarms", "Harpie Bug Swarm"): ("bugLantern",),
    # Protective gear (not covered by Slayer helmet)
    ("Basilisks", "Basilisk"): ("mirrorShield",),
    ("Basilisks", "Basilisk Knight"): ("mirrorShield",),
    ("Basilisks", "Monstrous basilisk"): ("mirrorShield",),
    ("Basilisks", "Basilisk Sentinel"): ("mirrorShield",),
    ("Cockatrice", "Cockatrice"): ("mirrorShield",),
    ("Cockatrice", "Moonlight Cockatrice"): ("mirrorShield",),
    ("Cockatrice", "Cockathrice"): ("mirrorShield",),
    ("Cave horrors", "Cave horror"): ("witchwoodIcon",),
    ("Cave horrors", "Cave abomination"): ("witchwoodIcon",),
    ("Fever spiders", "Fever spider"): ("slayerGloves",),
    ("Killerwatts", "Killerwatt"): ("insulatedBoots",),
    ("Metal dragons", "Rune dragon"): ("insulatedBoots",),
    ("Drakes", "Drake"): ("bootsOfStone",),
    ("Drakes", "Guardian Drake"): ("bootsOfStone",),
    ("Hydras", "Hydra"): ("bootsOfStone",),
    ("Hydras", "Alchemical Hydra"): ("bootsOfStone",),
    ("Hydras", "Colossal Hydra"): ("bootsOfStone",),
    # Protective headgear (covered by any Slayer helmet)
    ("Aberrant spectres", "Aberrant spectre"): ("nosePeg",),
    ("Aberrant spectres", "Deviant spectre"): ("nosePeg",),
    ("Aberrant spectres", "Abhorrent spectre"): ("nosePeg",),
    ("Aberrant spectres", "Repugnant spectre"): ("nosePeg",),
    ("Banshees", "Banshee"): ("earmuffs",),
    ("Banshees", "Twisted Banshee"): ("earmuffs",),
    ("Banshees", "Screaming banshee"): ("earmuffs",),
    ("Banshees", "Screaming twisted banshee"): ("earmuffs",),
    ("Dust devils", "Dust devil"): ("facemask",),
    ("Dust devils", "Choke devil"): ("facemask",),
    ("Smoke devils", "Smoke devil"): ("facemask",),
    ("Smoke devils", "Nuclear smoke devil"): ("facemask",),
    ("Smoke devils", "Thermonuclear smoke devil"): ("facemask",),
    ("Wall beasts", "Wall beast"): ("spinyHelmet",),
    ("Wall beasts", "Hole in the wall"): ("spinyHelmet",),
}
# Exact non-zero flat armour values from the OSRS Wiki infobox_monster bucket (modifies melee & ranged hitsplats;
# magic attacks intentionally ignore flat armour). Negative values add flat damage to every successful hitsplat.
VARIANT_FLAT_ARMOUR = {
    "Sulphur Nagua": -4,
    "Frost Nagua": -4,
    "Earthen Nagua": -4,
    "Amoxliatl": -2,
    "Gargoyle": -2,
    "Grotesque Guardians": -1,
    "Drake": 2,
    "Guardian Drake": 3,
    "Wyrm": 1,
    "Shadow Wyrm": 2,
    "Grimy Lizard": -2,
    "Sulphur Lizard": -1,
    "Shade": -3,
    "Loar Shade": -3,
    "Phrin Shade": -3,
    "Riyl Shade": -3,
    "Asyn Shade": -3,
    "Fiyr Shade": -3,
    "Urium Shade": -3,
    "Armoured zombie": 1,
    "Lizardman brute": -2,
    "Locust rider": -2,
    "Otherworldly being": -2,
    "Jungle spider": -2,
    "Giant rockslug": 2,
    "Mutated Terrorbird": -2,
    "Mutated Tortoise": 1,
    "Skeleton thug": 1,
}
# A place split in two by which monsters are where: (task, place key) -> the new place's key, label, the monsters that
# move to it, what it needs beyond the place, and its note
SPLIT_PLACES = {
    # https://oldschool.runescape.wiki/w/Slayer_task/Wyrms: "completing the required portions of the quest unlocks
    # access to the Wyrmscraig Cavern, where adult wyrms and Lava Strykewyrms can be found"; Wyrmscraig_Cavern: "A
    # Slayer ring can teleport to the cavern, after completion of Fallen From Grace"
    ("Wyrms", "wyrmscraig"): {
        "key": "wyrmscraig_cavern",
        "label": "Wyrmscraig Cavern",
        "monsters": ["Wyrm", "Lava Strykewyrm"],
        "requirements": {"questsStarted": ["FALLEN_FROM_GRACE"]},
        "note": "Under Wyrmscraig, open after part of Fallen From Grace; a slayer ring teleports there once the quest "
                "is done.",
    },
}
# Where the wiki's superior_of names a monster that isn't one of the task's (any case):
# https://oldschool.runescape.wiki/w/Ancient_Custodian: "a chance of spawning upon the death of an elder Custodian
# stalker"
SUPERIOR_OF = {"Ancient Custodian": "Elder custodian stalker"}

# Guide places no monster of the task lives at, as far as the bundled wiki data knows, with the evidence (reviewed by
# hand). link_unmatched marks only these NO_MONSTER; any other unmatched place, or one of these that matches, fails
# the build, so a matching regression can't hide behind the mark. Where nothing more is said: the guide row has no
# point to match by distance, and no task monster's wiki page has a spawn spot named like it or near it.
NONE_NAMED = "no task monster's wiki page has a spawn spot named like it, and the guide row has no point"
NO_MONSTER_PLACES = {
    ("Bears", "north_east_of_tyras_camp_instanced"): NONE_NAMED + " (an instance)",
    ("Bears", "prifddinas_outside_the_city"): NONE_NAMED,
    ("Bears", "south_of_prifddinas_instanced"): NONE_NAMED + " (an instance)",
    ("Bears", "south_of_the_western_ruins"): NONE_NAMED,
    ("Elves", "prifddinas_market_place"): "the elf pages name only \"Prifddinas\" (the Guard page), not the market, "
                                          "and the guide row has no point",
    ("Elves", "mourner_headquarters_downstairs"): "the Mourner page names the \"Mourner Tunnels\", not the "
                                                  "headquarters, and the guide row has no point",
    ("Elves", "tower_of_voices"): NONE_NAMED,
    ("Scorpions", "scorpion_pit_cave"): "the cave's scorpions are Scorpia's offspring, which are only listed at "
                                        "Scorpia's lair (AT_LAIR), and the guide row has no point",
    ("Skeletons", "wizards_tower"): NONE_NAMED,
    ("Spiders", "south_of_callisto"): NONE_NAMED + " in the Wilderness",
    ("Trolls", "enchanted_valley"): NONE_NAMED,
    ("Vampyres", "burgh_de_rott"): "the vampyre pages' spots are \"West of\" and \"East of Burgh de Rott\", beside "
                                   "it, and the guide row has no point",
    ("Vampyres", "vampyrium"): "no vampyre page has a spawn spot named like it or near its entrance (3494,3464)",
    ("Zombies", "harmony_island_underground"): "the zombie pages name \"Harmony Island\" and \"Harmony Island "
                                               "Church\", not the underground, and the guide row has no point",
    ("Zombies", "south_of_the_graveyard_of_heroes"): NONE_NAMED,
}


def link_spot_places(task_name, places, variants, wiki, unroutable):
    """Links the SPOT_PLACES of this task to their monster and gives an empty place the spot's points (on both lists
    when the key is on both). Fails on an entry whose monster, spot or points aren't in the wiki data, or whose place
    is linked already and has points. Changes places and variants in place."""
    by_key = {}
    for pl in places:
        by_key.setdefault(pl["key"], []).append(pl)
    by_name = {v["name"]: v for v in variants}
    for (task, key), (monster, spot, points, _) in SPOT_PLACES.items():
        if task != task_name or key not in by_key:
            continue
        v = by_name.get(monster)
        if not v:
            raise SystemExit(f"SPOT_PLACES {task} / {key}: no monster {monster!r} on the task")
        empty = [pl for pl in by_key[key] if not pl["points"] and not pl["wildernessPoints"] and key not in unroutable]
        # A place that is linked already and has its points needs no entry
        if any(key in x["places"] for x in variants) and not empty:
            raise SystemExit(f"SPOT_PLACES {task} / {key}: already linked, with points; remove the entry")
        pages = {x["page_name"] for x in task_monsters(task_name, wiki).get(monster, [])}
        found = [pt for loc, pts in spawn_groups(pages, wiki) if loc == spot for pt in pts]
        if not found or points and any(pt not in found for pt in points):
            raise SystemExit(f"SPOT_PLACES {task} / {key}: {monster}'s wiki spot {spot!r} doesn't have those points")
        v["places"] = sorted(set(v["places"]) | {key})
        give_points(empty, points or found)


def give_points(places, pts):
    """Sets each place's points and wildernessPoints from pts. Changes places in place."""
    pts = sorted(pts)
    for pl in places:
        pl["points"] = [pt for pt in pts if not in_wilderness(pt)]
        pl["wildernessPoints"] = [pt for pt in pts if in_wilderness(pt)]


def link_pin_places(task_name, places, variants):
    """Links the PIN_PLACES of this task to their monster and gives the place the pins. Fails on an entry whose monster
    isn't on the task, or whose place has points or a monster already. Changes places and variants in place."""
    by_name = {v["name"]: v for v in variants}
    for (task, key), (monster, points, _) in PIN_PLACES.items():
        here = [pl for pl in places if pl["key"] == key]
        if task != task_name or not here:
            continue
        v = by_name.get(monster)
        if not v:
            raise SystemExit(f"PIN_PLACES {task} / {key}: no monster {monster!r} on the task")
        if any(key in x["places"] for x in variants) or any(pl["points"] or pl["wildernessPoints"] for pl in here):
            raise SystemExit(f"PIN_PLACES {task} / {key}: the place has a monster or points already; remove the entry")
        v["places"] = sorted(set(v["places"]) | {key})
        give_points(here, points)


def copy_twin_points(entries, wild_entries, unroutable):
    """Gives a place with no point the points of its same-key twin on the other list (Krystilia's "Eastern Ruins" and
    the normal list's "Ruins (east) (Wilderness)"); her list only takes the Wilderness points. Changes the places in
    place."""
    for here, there, wild_only in ((wild_entries, entries, True), (entries, wild_entries, False)):
        for pl in here:
            if pl["points"] or pl["wildernessPoints"] or pl["key"] in unroutable or pl.get("source") == BOSS_SOURCE:
                continue
            twin = next((t for t in there if t["key"] == pl["key"] and (t["wildernessPoints"] or not wild_only and
                                                                        t["points"])), None)
            if twin:
                pl["wildernessPoints"] = list(twin["wildernessPoints"])
                pl["points"] = [] if wild_only else list(twin["points"])


def split_places(task_name, entries, variants):
    """Makes the SPLIT_PLACES of this task: a copy of the place, right after it, with the named monsters moved to it.
    Fails on a monster that isn't at the place. Returns the new entries list; changes variants in place."""
    out = []
    for pl in entries:
        out.append(pl)
        split = SPLIT_PLACES.get((task_name, pl["key"]))
        if not split:
            continue
        new = dict(pl, key=split["key"], label=split["label"], points=list(pl["points"]),
                   wildernessPoints=list(pl["wildernessPoints"]),
                   requirements=requirements(pl.get("requirements"), split.get("requirements")))
        new["note"] = split.get("note") or pl.get("note")
        new = {k: v for k, v in new.items() if v is not None}
        for name in split["monsters"]:
            v = next((x for x in variants if x["name"] == name), None)
            if not v or pl["key"] not in v["places"]:
                raise SystemExit(f"SPLIT_PLACES {task_name} / {pl['key']}: {name!r} isn't at the place")
            v["places"] = sorted((set(v["places"]) - {pl["key"]}) | {split["key"]})
        out.append(new)
    return out


def apply_place_overrides(task_name, places):
    """Adds each PLACE_OVERRIDES entry of this task to its places (both lists): requirements merged, the note said
    after the place's own, the label replaced. Changes places in place."""
    for pl in places:
        o = PLACE_OVERRIDES.get((task_name, pl["key"]))
        if not o:
            continue
        req = requirements(pl.get("requirements"), o.get("requirements"))
        if req:
            pl["requirements"] = req
        if o.get("note"):
            pl["note"] = " ".join(n for n in (pl.get("note"), o["note"]) if n)
        if o.get("label"):
            pl["label"] = o["label"]
        if o.get("rangedMagicOnly"):
            pl["rangedMagicOnly"] = True


def variant_fixes(task_name, variants):
    """VARIANT_REQUIREMENTS, VARIANT_BRING and SUPERIOR_OF, and a superior's base named as the task names it (the
    wiki's "Lava strykewyrm" is the task's "Lava Strykewyrm"). Changes variants in place."""
    names = {v["name"].lower(): v["name"] for v in variants}
    for v in variants:
        req = VARIANT_REQUIREMENTS.get((task_name, v["name"]))
        if req:
            v["requirements"] = requirements(req)
        bring = VARIANT_BRING.get((task_name, v["name"]))
        if bring:
            v["bring"] = bring
        combat_override = VARIANT_COMBAT.get((task_name, v["name"]))
        if combat_override:
            if combat_override.get("attackStyle"):
                v["attackStyle"] = combat_override["attackStyle"]
            if combat_override.get("style"):
                v["style"] = combat_override["style"]
            if combat_override.get("hidePrayer"):
                v["hidePrayer"] = True
        mandatory_carry = VARIANT_MANDATORY_CARRY.get((task_name, v["name"]))
        if mandatory_carry:
            existing = list(v.get("carry", []))
            existing_keys = {c["item"] for c in existing}
            extra = [{"item": key} for key in mandatory_carry if key not in existing_keys]
            if extra:
                v["carry"] = extra + existing
        fa = VARIANT_FLAT_ARMOUR.get(v["name"])
        if fa and v.get("combat") is not None:
            v["combat"]["flatArmour"] = fa
        if v.get("superiorOf"):
            base = SUPERIOR_OF.get(v["name"], v["superiorOf"])
            v["superiorOf"] = names.get(base.lower(), base)


def link_unmatched(task_name, places, variants):
    """Guide places that no monster's spawns or spot names matched (an empty "Heroes' Guild (basement)"-style row of
    the wiki's Slayer task table, or a spot the monster pages name another way).

    The guide's table says the task's monsters are there, so a task with one regular monster gets it (Werewolves at
    Canifis, Rockslugs in the Crypt of Tonali). With several, which one is a guess: the place is marked NO_MONSTER and
    the panel says the data doesn't know (Elves at the Prifddinas gates, Bears west of Lletya: no elf or bear page's
    spawn spot is named or placed there). Changes both lists in place.
    """
    regular = [v for v in variants if not v["superior"] and not v["boss"]]
    for pl in places:
        if pl.get("source") == BOSS_SOURCE or any(pl["key"] in v["places"] for v in variants):
            continue
        if len(regular) == 1:
            regular[0]["places"] = sorted(set(regular[0]["places"]) | {pl["key"]})
        elif regular and (task_name, pl["key"]) in NO_MONSTER_PLACES:
            pl[NO_MONSTER] = True
            pl[NO_MONSTER_WHY] = NO_MONSTER_PLACES[(task_name, pl["key"])]


# Spawn spots fill_from_spawns doesn't take points from, and extra_spot makes no place of: an instance Shortest Path
# can't path into ("North-east Karamja (Instanced)"), spawns only there during a quest ("Digsite Dungeon (During The
# Dig Site)", "Cabin Fever quest (deck)", the "Cabin Fever Boats" at 1800,4800, which are the quest's ships), or spawns
# the wiki says no one can reach ("Crandor and Karamja Dungeon (Unreachable)")
NOT_A_GO_SPOT = re.compile(r"\binstanced?\b|\bduring\b|\bquest \(|^cabin fever\b|\bunreachable\b", re.IGNORECASE)


def fill_from_spawns(task_name, places, variants, wiki, wilderness_list, unroutable):
    """Gives a place with no map point the spawn points of its monsters' wiki spots named like it (find_by_name, the
    same name only), so Go can path there: Blue dragons in the "Heroes' Guild (basement)" (the wiki's "Heroes' Guild
    Basement"), the demonic gorillas' "Crash Site Cavern". Only a monster linked to the place gives points, and not
    from an instance or a quest-only spot (NOT_A_GO_SPOT). A looser
    word match ("Dark Altar", "Mount Karuulm") can name several places, so it stays a link without points. Places
    whose entrance Shortest Path can't path to (unroutable: keys) and boss lairs are left as they are. With
    wilderness_list (Krystilia's list, or a task only she gives), only Wilderness points count. Changes places in
    place; returns the keys of the places that got points.
    """
    if not wiki:
        return []
    empty = [pl for pl in places if (not pl["points"] and not pl["wildernessPoints"]
                                     or (task_name, pl["key"]) in SPAWNS_OVER_ENTRANCE)
             and pl.get("source") != BOSS_SOURCE and pl["key"] not in unroutable]
    index = place_index(empty)[0]
    found, monsters = {}, task_monsters(task_name, wiki)
    for v in variants:
        if v["superior"] or v["boss"]:
            continue
        versions = monsters.get(v["name"], [])
        for loc, pts in spawn_groups({x["page_name"] for x in versions}, wiki):
            key = find_by_name(index, loc) if loc and not NOT_A_GO_SPOT.search(loc) else None
            if key and key in v["places"] and (v["name"], key) not in NOT_AT:
                pts = [pt for pt in pts if in_wilderness(pt) or not wilderness_list]
                spot = found.setdefault(key, [])
                spot += [pt for pt in pts if pt not in spot]
    filled = []
    for pl in empty:
        pts = sorted(found.get(pl["key"], []))
        if pts:
            pl["points"] = [pt for pt in pts if not in_wilderness(pt)]
            pl["wildernessPoints"] = [pt for pt in pts if in_wilderness(pt)]
            filled.append(pl["key"])
    return filled


def validate(tasks, wiki=None, all_points=None):
    """Fail the build on values the plugin can't show, instead of breaking the panel in game, and on override entries
    that no longer do anything (a task, place or monster they name is gone)."""
    problems = []
    for t in tasks:
        regular = [v for v in t.get("variants", []) if not v["superior"] and not v["boss"]]
        if not regular:
            problems.append(f'{t["name"]}: no regular monster')
        names = {v["name"] for v in t.get("variants", [])}
        for v in t.get("variants", []):
            if v.get("superiorOf") and v["superiorOf"] not in names:
                problems.append(f'{t["name"]} / {v["name"]}: superiorOf {v["superiorOf"]!r} is not a monster of the '
                                f'task; add it to SUPERIOR_OF')
        lists = {"locations": t["locations"], "wildernessLocations": t["wildernessLocations"]}
        for here, there in (("locations", "wildernessLocations"), ("wildernessLocations", "locations")):
            for pl in lists[here]:
                if pl["points"] or pl["wildernessPoints"] or pl.get("source") == BOSS_SOURCE:
                    continue
                if any(tw["key"] == pl["key"] and (tw["wildernessPoints"] or here == "locations" and tw["points"])
                       for tw in lists[there]):
                    problems.append(f'{t["name"]} / {pl["key"]}: no point, but its twin on the other list has some')
                # A place with no point shows with the Wilderness setting off; one in the Wilderness mustn't
                known = (all_points or {}).get(pl["key"], [])
                if here == "locations" and known and all(in_wilderness(pt) for pt in known) and not pl.get(NO_MONSTER):
                    problems.append(f'{t["name"]} / {pl["key"]}: no point, though the place is in the Wilderness')
        for v in t.get("variants", []):
            w = v.get("weakness")
            if w and w["element"] not in ELEMENTS:
                problems.append(f'{t["name"]} / {v["name"]}: weakness element {w["element"]!r}')
            for c in v.get("carry", []):
                if c["item"] not in CARRY_KEYS:
                    problems.append(f'{t["name"]} / {v["name"]}: carry item {c["item"]!r}')
            for a in v.get("attackTypes", []):
                if a not in ATTACK_TYPES:
                    problems.append(f'{t["name"]} / {v["name"]}: attack type {a!r}')
        prayer = (t.get("info") or {}).get("protectionPrayer")
        if prayer and PRAYER_SWITCHING.search(prayer):
            problems.append(f'{t["name"]}: prayer-switching advice {prayer!r}; add it to PRAYER_REWRITES')
        places = {pl["key"]: pl for pl in t["locations"] + t["wildernessLocations"]}
        for v in t.get("variants", []):
            if not v["boss"]:
                continue
            lairs = [places.get(k) for k in v["places"]]
            if len(lairs) != 1 or not lairs[0] or lairs[0].get("source") != BOSS_SOURCE:
                problems.append(f'{t["name"]} / {v["name"]}: a boss needs exactly one place, its lair: {v["places"]}')
            elif not lairs[0]["points"] and not lairs[0]["wildernessPoints"]:
                problems.append(f'{t["name"]} / {v["name"]}: its lair has no point for Go')
        regular = [v for v in t.get("variants", []) if not v["superior"] and not v["boss"]]
        for pl in places.values():
            linked = any(pl["key"] in v["places"] for v in t.get("variants", []))
            if pl.get("source") != BOSS_SOURCE and regular and not linked and not pl.get(NO_MONSTER):
                problems.append(f'{t["name"]} / {pl["key"]}: no monster lives here and it isn\'t in NO_MONSTER_PLACES')
            if pl.get(NO_MONSTER) and (linked or len(regular) < 2):
                problems.append(f'{t["name"]} / {pl["key"]}: marked {NO_MONSTER} but a monster is known')
            # Never prayer advice for a boss (plugin hub rules): not even in a lair's note
            if pl.get("source") == BOSS_SOURCE and re.search(r"\bpray", pl.get("note") or "", re.IGNORECASE):
                problems.append(f'{t["name"]} / {pl["key"]}: prayer advice in a boss lair note')
        for key in [k for task, k in NO_MONSTER_PLACES if task == t["name"]]:
            if not places.get(key, {}).get(NO_MONSTER):
                problems.append(f'{t["name"]} / {key}: in NO_MONSTER_PLACES but a monster is linked or it is gone')
        found = {v["name"] for v in t.get("variants", []) if v["boss"]}
        for name, boss in bosses_of(t["name"]).items():
            if boss.get("display", name) not in found and (t["locations"] or BOSS_LAIRS[boss["lair"]].get("krystilia")):
                problems.append(f'{t["name"]} / {name}: in BOSSES but not in the wiki data for the task')
        for v in t.get("variants", []):
            if v["name"] in GWD_MINIONS | BOSS_FIGHT_MINIONS:
                problems.append(f'{t["name"]} / {v["name"]}: a boss fight\'s minion')
            if v["name"] in ONE_TIME_FIGHTS:
                problems.append(f'{t["name"]} / {v["name"]}: a one-time quest fight')
    names = {t["name"] for t in tasks}
    problems += [f"NO_MONSTER_PLACES / {task}: no such task" for task, _ in NO_MONSTER_PLACES if task not in names]
    by_task = {t["name"]: t for t in tasks}
    for (task, key), (monster, *_) in SPOT_PLACES.items():
        t = by_task.get(task)
        if not t or not any(v["name"] == monster and key in v["places"] for v in t.get("variants", [])):
            problems.append(f"SPOT_PLACES / {task} / {key}: not linked to {monster} (gone from the task?)")
    for name, boss in BOSSES.items():
        problems += [f"BOSSES / {name}: no task {task!r}" for task in boss["tasks"] if task not in names]
        problems += [f"BOSSES / {name}: no master {m!r}" for m in boss.get("masters", []) + boss.get("notMasters", [])
                     if m not in MASTERS]
        if boss["lair"] not in BOSS_LAIRS:
            problems.append(f"BOSSES / {name}: no lair {boss['lair']!r}")
    for lair_id, lair in BOSS_LAIRS.items():
        req = lair.get("requirements") or {}
        problems += [f"BOSS_LAIRS / {lair_id}: boostable {s!r} isn't a needed skill" for s in req.get("boostable", [])
                     if s not in req.get("skills", {})]
        problems += [f"BOSS_LAIRS / {lair_id}: unknown diary {d!r}" for d in req.get("diaries", []) if d not in DIARIES]
        if "SLAYER" in req.get("skills", {}) and ("SLAYER" in req.get("boostable", [])) == (lair_id in
                                                                                           UNBOOSTABLE_SLAYER_LAIRS):
            problems.append(f"BOSS_LAIRS / {lair_id}: Slayer must be boostable unless the wiki says it can't be "
                            f"(UNBOOSTABLE_SLAYER_LAIRS)")
        if re.search(r"\bkey per kill\b", lair.get("note") or "", re.IGNORECASE):
            problems.append(f"BOSS_LAIRS / {lair_id}: 'key per kill' (Obor/Bryophyta respawn without a key)")
    for name, lair_id in AT_LAIR.items():
        if lair_id not in BOSS_LAIRS:
            problems.append(f"AT_LAIR / {name}: no lair {lair_id!r}")
    problems += stale_overrides(tasks, wiki)
    if problems:
        raise SystemExit("Invalid data:\n  " + "\n  ".join(problems))


def stale_overrides(tasks, wiki):
    """Override entries that name a task, place or monster the data doesn't have (so they do nothing)."""
    problems = []
    by_task = {t["name"]: t for t in tasks}
    keys = {t["name"]: {pl["key"] for pl in t["locations"] + t["wildernessLocations"]} for t in tasks}
    monsters = {t["name"]: {v["name"] for v in t["variants"]} for t in tasks}
    every_key = set().union(*keys.values())
    for table, entries in (("PLACE_OVERRIDES", PLACE_OVERRIDES), ("PIN_PLACES", PIN_PLACES),
                           ("SPAWNS_OVER_ENTRANCE", SPAWNS_OVER_ENTRANCE)):
        problems += [f"{table} / {task} / {key}: no such place on the task" for task, key in entries
                     if key not in keys.get(task, ())]
    problems += [f"NO_MONSTER_PLACES / {task} / {key}: no such place on the task" for task, key in NO_MONSTER_PLACES
                 if task in keys and key not in keys[task]]
    for (task, key), split in SPLIT_PLACES.items():
        if split["key"] not in keys.get(task, ()):
            problems.append(f"SPLIT_PLACES / {task} / {key}: no such place on the task")
    for (task, key) in DROP_PLACES:
        if task not in by_task:
            problems.append(f"DROP_PLACES / {task}: no such task")
        elif key in keys[task]:
            problems.append(f"DROP_PLACES / {task} / {key}: still on the task")
    for table, entries in (("VARIANT_REQUIREMENTS", VARIANT_REQUIREMENTS), ("VARIANT_BRING", VARIANT_BRING),
                           ("VARIANT_COMBAT", VARIANT_COMBAT), ("VARIANT_MANDATORY_CARRY", VARIANT_MANDATORY_CARRY)):
        problems += [f"{table} / {task} / {name}: no such monster on the task" for task, name in entries
                     if name not in monsters.get(task, ())]
    all_monsters = {name for names_set in monsters.values() for name in names_set}
    problems += [f"VARIANT_FLAT_ARMOUR / {name}: no such monster" for name in VARIANT_FLAT_ARMOUR
                 if name not in all_monsters]
    for (task, key), (name, *_) in PIN_PLACES.items():
        if name not in monsters.get(task, ()):
            problems.append(f"PIN_PLACES / {task} / {key}: no monster {name!r} on the task")
    for name, base in SUPERIOR_OF.items():
        if not any(v["name"] == name and v.get("superiorOf") == base for t in tasks for v in t["variants"]):
            problems.append(f"SUPERIOR_OF / {name}: no such superior with base {base!r}")
    # A guide place a boss lair replaces is matched (and needs its NOT_AT) before it goes
    replaced = {lair["replaces"] for lair in BOSS_LAIRS.values() if lair.get("replaces")}
    for name, key in NOT_AT:
        if not any(name in monsters[t] and (key in keys[t] or key in replaced) for t in by_task):
            problems.append(f"NOT_AT / {name} / {key}: no task has both")
    for table, entries in (("PLACE_ALIASES", PLACE_ALIASES), ("PLACE_NOTES", PLACE_NOTES),
                           ("NEAR_UNDERGROUND_WIDE", NEAR_UNDERGROUND_WIDE)):
        problems += [f"{table} / {key}: no such place" for key in entries if key not in every_key]
    for task, entries in (("CATEGORY_ALIASES", CATEGORY_ALIASES), ("PRAYER_REWRITES", PRAYER_REWRITES),
                          ("INFO_ALIASES", INFO_ALIASES)):
        problems += [f"{task} / {name}: no such task" for name in entries
                     if name not in {n.lower() for n in by_task}]
    for (task, key), o in PLACE_OVERRIDES.items():
        req = o.get("requirements") or {}
        if "SLAYER" in req.get("skills", {}) and "SLAYER" not in req.get("boostable", []):
            problems.append(f"PLACE_OVERRIDES / {task} / {key}: a monster's Slayer level is boostable")
        unknown = set(o) - {"requirements", "note", "label", "rangedMagicOnly"}
        if unknown:
            problems.append(f"PLACE_OVERRIDES / {task} / {key}: unknown fields {sorted(unknown)}")
    if wiki:
        names = {m["name"] for m in wiki["monsters"]}
        # (Not GWD_MINIONS: a safety net for bodyguards the wiki may put in a task's category, mostly not there now)
        for table, entries in (("ONE_TIME_FIGHTS", ONE_TIME_FIGHTS), ("BOSS_FIGHT_MINIONS", BOSS_FIGHT_MINIONS),
                               ("AT_LAIR", AT_LAIR), ("SUPERIOR_OF", SUPERIOR_OF)):
            problems += [f"{table} / {name}: no such wiki monster" for name in entries if name not in names]
        spots = wiki.get("spawn_locations", {})
        problems += [f"NOT_A_TASK_SPOT / {page} / {spot}: no such wiki spot" for page, spot in NOT_A_TASK_SPOT
                     if not any(loc == spot for loc, _ in spots.get(page, []))]
        locs = {name_keys(loc)[0] for groups in spots.values() for loc, _ in groups if loc}
        problems += [f"{table} / {key}: no wiki spot is named so" for table, entries in
                     (("WIKI_ACCESS", WIKI_ACCESS), ("WIKI_SPOT_NOTES", WIKI_SPOT_NOTES),
                      ("OWN_CARD_SPOTS", OWN_CARD_SPOTS)) for key in entries
                     if key not in locs]
    return problems


def main(src):
    data = json.loads(Path(src).read_text())
    info = load_info(Path(src).parent)
    wiki = json.loads(WIKI.read_text()) if WIKI.exists() else None
    if not wiki:
        print(f"No {WIKI}; run tools/fetch_wiki_monsters.py for monster variants")
    locations = {l["key"]: l for l in data["locations"]}
    wild = {t["taskId"]: t for t in data["wildernessTaskLocations"]}
    all_points = place_points(data, locations)
    # Guide places by name, so a wiki-spawn place with the same name can borrow their access facts
    guide = by_name((locations[key]["label"], locations[key]) for key in sorted(locations))

    normal = {t["taskId"]: t for t in data["taskLocations"]}

    tasks = []
    # Some of Krystilia's tasks only appear in her Wilderness list, so walk the union of both
    for tid in sorted(set(normal) | set(wild)):
        # Wilderness-only names come title-cased ("Black Knights"); match the normal list's "Black knights"
        t = normal.get(tid) or {"taskId": tid, "task": wild[tid]["task"].capitalize(), "locations": []}
        entries = []
        for key in t["locations"]:
            loc = locations[key]
            per_task = next((x for x in loc.get("tasks", []) if x["taskId"] == tid), {})
            notes = [n for n in (loc.get("note"), access_note(loc.get("access")), per_task.get("note"),
                                 access_note(per_task.get("access")), PLACE_NOTES.get(key)) if n]
            entries.append(place(loc["label"], key, per_task.get("spots"), loc.get("entrance"), {
                "areaId": loc.get("areaId"),
                "combat": per_task.get("combat") or loc.get("combat"),
                "cannon": per_task.get("cannon") or loc.get("cannon"),
                "note": " ".join(notes) or None,
                "requirements": requirements(loc.get("access"), per_task.get("access")),
            }, loc.get("entranceRoutable")))
        wild_entries = []
        for p in wild.get(tid, {}).get("places", []):
            # Wilderness places often share a key with a normal place; borrow its facts and access
            loc = locations.get(p["key"], {})
            per_task = next((x for x in loc.get("tasks", []) if x["taskId"] == tid), {})
            notes = [n for n in (loc.get("note"), access_note(loc.get("access")), per_task.get("note"),
                                 PLACE_NOTES.get(p["key"])) if n]
            wild_entries.append(place(p["label"], p["key"], p.get("spots"), p.get("entrance"), {
                "combat": p.get("combat") or per_task.get("combat") or loc.get("combat"),
                "cannon": p.get("cannon") or per_task.get("cannon") or loc.get("cannon"),
                "note": " ".join(notes) or None,
                "requirements": requirements(loc.get("access"), per_task.get("access")),
            }, p.get("entranceRoutable", loc.get("entranceRoutable"))))
        # Guide places that are no place for the task's monsters (DROP_PLACES)
        for key in [k for task, k in DROP_PLACES if task == t["task"]]:
            if not any(pl["key"] == key for pl in entries + wild_entries):
                raise SystemExit(f'DROP_PLACES {t["task"]} / {key}: no such place on the task')
            entries = [pl for pl in entries if pl["key"] != key]
            wild_entries = [pl for pl in wild_entries if pl["key"] != key]
        # Monsters that live away from every listed place get places of their own, from their wiki spawns. Spawns in
        # the Wilderness stay in wildernessPoints (shown with the Wilderness setting), and go on Krystilia's list
        # too when she gives the task; a task only she gives gets only those.
        krystilia_only = tid not in normal
        her_list = bool(wild_entries)
        extras, joined = wiki_places(t["task"], entries + wild_entries, wiki, all_points, krystilia_only, guide)
        for extra in extras:
            wild_note = extra.pop(WILD_NOTE, None)
            if not krystilia_only:
                entries.append(extra)
            # Only onto a list she has: an empty one makes the panel fall back to the normal places' Wilderness spawns
            if extra["wildernessPoints"] and (her_list or krystilia_only):
                wild_entries.append(dict(extra, points=[], **(wild_note or {})))
        # Each boss that counts gets its lair, after the other places. A Wilderness lair goes on Krystilia's list too
        # when the boss counts for her; a task only she gives gets only those.
        guide_here = {key: locations[key] for key in t["locations"]}
        lairs, lair_keys = lair_places(t["task"], guide_here, {pl["key"] for pl in entries + wild_entries})
        for lair_id, lair in lairs:
            her_lair = lair["wildernessPoints"] and BOSS_LAIRS[lair_id].get("krystilia")
            if not krystilia_only:
                entries.append(lair)
            if her_lair and (her_list or krystilia_only):
                wild_entries.append(dict(lair, points=[]))
            elif krystilia_only:
                lair_keys = {name: key for name, key in lair_keys.items() if key != lair["key"]}
        variants = variants_for(t["task"], entries + wild_entries, wiki, all_points, krystilia_only, joined, lair_keys)
        # A guide place that only stood for a boss's lair gives way to the lair
        for lair_id in sorted({BOSSES[name]["lair"] for name in lair_keys}):
            gone = BOSS_LAIRS[lair_id].get("replaces")
            if gone and any(pl["key"] == gone for pl in entries + wild_entries):
                users = [v["name"] for v in variants if gone in v["places"]]
                if users or t.get("recommended") == gone:
                    raise SystemExit(f'{t["task"]}: the {lair_id} lair can\'t replace {gone}; it\'s used by {users}')
                entries = [pl for pl in entries if pl["key"] != gone]
                wild_entries = [pl for pl in wild_entries if pl["key"] != gone]
        unroutable = {key for key, loc in locations.items() if loc.get("entranceRoutable") is False}
        link_spot_places(t["task"], entries + wild_entries, variants, wiki, unroutable)
        link_pin_places(t["task"], entries + wild_entries, variants)
        link_unmatched(t["task"], entries + wild_entries, variants)
        fill_from_spawns(t["task"], entries, variants, wiki, krystilia_only, unroutable)
        fill_from_spawns(t["task"], wild_entries, variants, wiki, True, unroutable)
        copy_twin_points(entries, wild_entries, unroutable)
        entries = split_places(t["task"], entries, variants)
        wild_entries = split_places(t["task"], wild_entries, variants)
        apply_place_overrides(t["task"], entries + wild_entries)
        variant_fixes(t["task"], variants)
        tasks.append({
            "taskId": tid,
            "name": t["task"],
            "recommended": t.get("recommended"),
            "locations": entries,
            "wildernessLocations": wild_entries,
            "info": task_info(info, t["task"]),
            "variants": variants,
        })

    tasks.sort(key=lambda x: x["name"].lower())
    out = {
        "about": "Generated by tools/build_slayer_locations.py from Slayer Sensei's slayer_areas.json "
                 "(OSRS Wiki, CC BY-NC-SA 3.0; RuneLite world map data, BSD-2) and OSRS Wiki monster data "
                 "(CC BY-NC-SA 3.0). Points are [x, y, plane].",
        "tasks": tasks,
    }
    validate(tasks, wiki, all_points)
    OUT.write_text(json.dumps(out, separators=(",", ":")))
    every = [l for t in tasks for l in t["locations"] + t["wildernessLocations"]]
    routable = sum(1 for l in every if l["points"] or l["wildernessPoints"])
    total = len(every)
    with_info = sum(1 for t in tasks if t["info"])
    with_variants = sum(1 for t in tasks if any(not v["superior"] for v in t["variants"]))
    print(f"{with_variants} tasks with variants, {sum(len(t['variants']) for t in tasks)} variants in all")
    print(f"{len(tasks)} tasks ({with_info} with gear info), {total} locations ({routable} with map points) -> {OUT}")
    from_wiki = sum(1 for l in every if l.get("source") == WIKI_SOURCE)
    print(f"{from_wiki} of those places made from monsters' wiki spawns")
    lairs = sum(1 for l in every if l.get("source") == BOSS_SOURCE)
    print(f"{lairs} boss lairs for {sum(1 for t in tasks for v in t['variants'] if v['boss'])} bosses")
    for problem in left_out_bosses(tasks, wiki):
        print(f"Note: {problem} is in the wiki's Bosses category but not in BOSSES, so it isn't listed")
    for problem in unplaced(tasks):
        print(f"Warning: {problem} has no place")


def unplaced(tasks):
    """'Task / monster' for every regular monster or boss no place was found for."""
    return [f'{t["name"]} / {v["name"]}' for t in tasks for v in t["variants"]
            if not v["superior"] and not v["places"]]


def left_out_bosses(tasks, wiki):
    """'Task / monster' for each wiki boss in a task's category that BOSSES doesn't list for it (to review)."""
    out = []
    for t in tasks if wiki else []:
        category = CATEGORY_ALIASES.get(t["name"].lower(), t["name"].lower())
        for m in wiki["monsters"]:
            cats = [c.lower() for c in m.get("slayer_category", [])]
            if (category in cats and "bosses" in cats and m["name"] not in bosses_of(t["name"])
                    and m.get("combat_level") and not NOT_A_TASK_KILL.search(m["name"])):
                item = f'{t["name"]} / {m["name"]}'
                if item not in out:
                    out.append(item)
    return out


if __name__ == "__main__":
    main(sys.argv[1])
