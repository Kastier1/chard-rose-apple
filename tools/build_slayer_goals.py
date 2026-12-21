"""Builds slayer_goals.json: each slayer master's task weights and costs, and the training goals' task ratings.

Usage: python3 tools/build_slayer_goals.py src/main/resources/com/combatgearorganizer/slayer/slayer_locations.json \
           src/main/resources/com/combatgearorganizer/slayer/slayer_goals.json

Reads tools/data/wiki_master_tasks.json (rows copied from the OSRS Wiki task tables) and maps the wiki's task names
onto the bundled task names and ids. No network calls. The goal ratings below cite the wiki pages they come from.
Master facts (points per task, block and skip costs, block slots, entry requirements): the wiki's "Slayer master",
"Slayer reward point", "Slayer Rewards" and "Mortimer" pages.
"""
import json, os, re, sys

loc = json.load(open(sys.argv[1]))
names = {t['name']: t['taskId'] for t in loc['tasks']}
HERE = os.path.dirname(os.path.abspath(__file__))
raw = json.load(open(os.path.join(HERE, 'data', 'wiki_master_tasks.json')))['masters']

special = {
    'dog slayer task': 'Dogs', 'dog_(disambiguation)': 'Dogs', 'monkey_(monster)': 'Monkeys',
    'flesh crawler': 'Fleshcrawlers', 'zygomites': 'Mutated zygomites', 'boss#boss_slayer': 'Bosses',
    'wilderness boss': 'Bosses', 'venators': 'Venators', 'harpie bug swarm': 'Harpie bug swarms',
    'cave kraken': 'Cave kraken', 'cave krakens': 'Cave kraken', 'kalphite': 'Kalphite', 'kalphites': 'Kalphite',
    'dwarves': 'Dwarves', 'elves': 'Elves', 'werewolf': 'Werewolves', 'wolf': 'Wolves', 'suqah': 'Suqahs',
    'jelly': 'Jellies', 'hydra': 'Hydras', 'scabarites': 'Scabarites', 'lesser nagua': 'Lesser Nagua',
    'turoth': 'Turoth', 'kurask': 'Kurask', 'tzhaar': 'TzHaar', 'nechryael': 'Nechryael',
    'bloodveld': 'Bloodveld', 'bloodvelds': 'Bloodveld', 'dagannoth': 'Dagannoth', 'ankou': 'Ankou',
    'crabs': 'Crabs', 'lizardmen': 'Lizardmen', 'catablepon': 'Catablepon', 'cockatrice': 'Cockatrice',
    'aviansie': 'Aviansies', 'dark beast': 'Dark beasts', 'cave bug': 'Cave bugs', 'rockslug': 'Rockslugs',
    'icefiend': 'Icefiends', 'shades': 'Shades', 'ghouls': 'Ghouls', 'mammoth': 'Mammoths',
    'black knight': 'Black knights', 'hill giant': 'Hill giants',
}
low = {n.lower(): n for n in names}


def find(w):
    k = w.lower()
    if k in special:
        return special[k]
    for c in (k, k + 's', k + 'es', re.sub('y$', 'ies', k), re.sub('f$', 'ves', k)):
        if c in low:
            return low[c]
    raise SystemExit('no match ' + w)


# Exact RuneLite Quest enum names for task-gating quests (checked when logged in).
QUEST_FINISHED = [
    ('A Porcine of Interest', 'A_PORCINE_OF_INTEREST'),
    ('Bone Voyage', 'BONE_VOYAGE'),
    ('Cabin Fever', 'CABIN_FEVER'),
    ('Death Plateau', 'DEATH_PLATEAU'),
    ('Death to the Dorgeshuun', 'DEATH_TO_THE_DORGESHUUN'),
    ('Elemental Workshop I', 'ELEMENTAL_WORKSHOP_I'),
    ('Ernest the Chicken', 'ERNEST_THE_CHICKEN'),
    ('Haunted Mine', 'HAUNTED_MINE'),
    ('Horror from the Deep', 'HORROR_FROM_THE_DEEP'),
    ("Legends' Quest", 'LEGENDS_QUEST'),
    ('Lost City', 'LOST_CITY'),
    ("Olaf's Quest", 'OLAFS_QUEST'),
    ('Perilous Moons', 'PERILOUS_MOONS'),
    ('Regicide', 'REGICIDE'),
    ('Royal Trouble', 'ROYAL_TROUBLE'),
    ('Shadows of Custodia', 'SHADOWS_OF_CUSTODIA'),
    ('Skippy and the Mogres', 'SKIPPY_AND_THE_MOGRES'),
    ('Song of the Elves', 'SONG_OF_THE_ELVES'),
    ('The Blood Moon Rises', 'THE_BLOOD_MOON_RISES'),
    ('The Path of Glouphrie', 'THE_PATH_OF_GLOUPHRIE'),
    ('Troubled Tortugans', 'TROUBLED_TORTUGANS'),
]
QUEST_STARTED = [
    ('Contact!', 'CONTACT'),
    ('Desert Treasure I', 'DESERT_TREASURE_I'),
    ('Dragon Slayer I', 'DRAGON_SLAYER_I'),
    ('Lunar Diplomacy', 'LUNAR_DIPLOMACY'),
    ("Mourning's End Part II", 'MOURNINGS_END_PART_II'),
    ('Rum Deal', 'RUM_DEAL'),
]


def req(t):
    d = {}
    for sk in ('Slayer', 'Combat', 'Sailing', 'Defence', 'Magic', 'Firemaking'):
        m = re.search(sk + r' (\d+)', t)
        if m:
            d[sk.lower()] = int(m.group(1))
    m = re.search(r'nlocked the (.+?) ability', t)
    if m:
        d['unlock'] = m.group(1)
    q = re.sub(r'(Slayer|Combat|Sailing|Defence|Magic|Firemaking) \d+,?\s*', '', t)
    q = re.sub(r',?\s*[Uu]nlocked the .+? ability', '', q).strip(' ,')
    if q:
        d['note'] = q[0].upper() + q[1:]
        finished, started = [], []
        if 'Priest in Peril or Fairytale II' in q:
            # Either Priest in Peril finished OR Fairytale II started unlocks Abyssal demons
            d['questsAny'] = ['PRIEST_IN_PERIL', 'FAIRYTALE_II__CURE_A_QUEEN']
        elif 'Priest in Peril' in q:
            finished.append('PRIEST_IN_PERIL')
        for label, enum_name in QUEST_FINISHED:
            if label in q:
                finished.append(enum_name)
        for label, enum_name in QUEST_STARTED:
            if label in q:
                started.append(enum_name)
        if finished:
            d['questsFinished'] = sorted(set(finished))
        if started:
            d['questsStarted'] = sorted(set(started))
    return d


# (id, basePoints, blockCost, skipCost, maxBlockSlots)
# Post-Aug 2025 Summer Sweep-Up rework: up to 6 slots from 300 QP + 1 from Elite Lumbridge & Draynor Diary = 7 max
# per standard master; Mortimer is capped at 2. Konar earns 20 pts (instead of 18) with Elite Kourend & Kebos Diary.
meta = {
    'Turael': (1, 0, 40, 30, 7),
    'Spria': (9, 0, 40, 30, 7),
    'Mazchna': (2, 6, 50, 30, 7),
    'Vannaka': (3, 8, 60, 30, 7),
    'Chaeldar': (4, 10, 70, 30, 7),
    'Konar': (8, 18, 80, 30, 7),
    'Nieve': (6, 12, 90, 30, 7),
    'Duradel': (5, 15, 100, 30, 7),
    'Krystilia': (7, 25, 100, 30, 7),
    'Mortimer': (10, 0, 120, 100, 2),
}
masterReq = {
    'Turael': {},
    'Spria': {'questsFinished': ['A_PORCINE_OF_INTEREST']},
    'Mazchna': {'combat': 20, 'questsFinished': ['PRIEST_IN_PERIL']},
    'Vannaka': {'combat': 40},
    'Chaeldar': {'combat': 70, 'questsFinished': ['LOST_CITY']},
    'Konar': {'combat': 75},
    'Nieve': {'combat': 85},
    'Duradel': {'combat': 100, 'slayer': 50, 'questsFinished': ['SHILO_VILLAGE']},
    'Krystilia': {},
    'Mortimer': {'combat': 100, 'slayer': 70, 'questsStarted': ['FALLEN_FROM_GRACE']},
}

WILDY_EXTRA_TASKS = {'Abyssal demons', 'Dust devils', 'Jellies', 'Nechryael'}

out = []
for m, rows in raw.items():
    mid, pts, blk, skip, slots = meta[m]
    tasks = []
    for n, w, r in rows:
        nm = find(n)
        e = {'task': nm, 'taskId': names.get(nm, 0), 'weight': w}
        e.update(req(r))
        if m == 'Krystilia' and nm in WILDY_EXTRA_TASKS and 'unlock' not in e:
            e['unlock'] = 'I Wildy More Slayer'
        tasks.append(e)
    tasks.sort(key=lambda e: e['task'])
    req_info = dict(masterReq[m])
    o = {
        'master': m, 'id': mid, 'points': pts, 'blockCost': blk, 'skipCost': skip, 'blockSlots': slots,
        'requires': {k: v for k, v in req_info.items() if isinstance(v, int)},
        'tasks': tasks,
    }
    if 'questsFinished' in req_info:
        o['questsFinished'] = req_info['questsFinished']
    if 'questsStarted' in req_info:
        o['questsStarted'] = req_info['questsStarted']
    if m == 'Mortimer':
        o['choices'] = 2
    out.append(o)
out.sort(key=lambda o: o['id'])
masters = out
missing = [t['task'] for o in out for t in o['tasks'] if t['taskId'] == 0]
assert set(missing) <= {'Bosses', 'Venators'}, missing
print({o['master']: (len(o['tasks']), sum(t['weight'] for t in o['tasks'])) for o in out})


# --- training goals ---
best, good, ok = 'best', 'good', 'ok'

# Konar rolls one of a task's places with equal chance (wiki Konar quo Maten, Mod Ash).
# Barrage only suits the multicombat places named here; total is all her places for the task.
konar_barrage = {
    'Smoke devils': (['Smoke Devil Dungeon'], 1),
    'Dust devils': (['Catacombs of Kourend', 'Smoke Dungeon'], 2),
    'Nechryael': (['Catacombs of Kourend'], 3),
    'Abyssal demons': (['Catacombs of Kourend'], 3),
    'Ankou': (['Catacombs of Kourend'], 3),
    'Jellies': (['Catacombs of Kourend'], 3),
    'Fire giants': (['Catacombs of Kourend'], 7),
}


def build_goal(key, name, rows, master_notes, sources, konar_map=None):
    tasks = []
    for row in rows:
        t, r, xp, n, ms = row[:5]
        extra = row[5] if len(row) > 5 else None
        e = {'task': t, 'rating': r, 'note': n}
        if xp:
            e['xpHour'] = xp
        if ms:
            e['masters'] = ms
        if konar_map and t in konar_map:
            e['konarPlaces'] = {'good': konar_map[t][0], 'total': konar_map[t][1]}
        if extra:
            e.update(extra)
        tasks.append(e)
    return {'key': key, 'name': name, 'tasks': tasks, 'masterNotes': master_notes, 'sources': sources}


ice_rows = [
    ('Smoke devils', best, '150k', 'Smoke Devil Dungeon. The fastest Slayer XP on the wiki task list.', None),
    ('Dust devils', best, '100-110k', 'Catacombs of Kourend, Smoke Dungeon, or Wilderness Slayer Cave.', None),
    ('Nechryael', best, '100k', 'Greater nechryael in the Catacombs of Kourend, or Wilderness Slayer Cave.', None),
    ('Abyssal demons', good, '80k', 'Catacombs of Kourend or Wilderness Slayer Cave. Smoke Barrage avoids teleports.', None),
    ('Ankou', good, '55k', 'Catacombs of Kourend or Wilderness Slayer Cave. Drops do not cover runes.', None),
    ('Jellies', good, None, 'Warped jellies in the Catacombs of Kourend, or Wilderness Slayer Cave.', None),
    ('Greater demons', good, None, 'Wilderness Slayer Cave: multi-combat cannon + barrage.', ['Krystilia']),
    ('Black demons', good, None, 'Wilderness Slayer Cave: multi-combat cannon + barrage.', ['Krystilia']),
    ('Lesser demons', ok, None, 'Wilderness Slayer Cave: multi-combat cannon + barrage.', ['Krystilia']),
    ('Hellhounds', ok, None, 'Wilderness Slayer Cave: multi-combat cannon + barrage.', ['Krystilia']),
    ('Ice giants', ok, None, 'Wilderness Slayer Cave: multi-combat barrage.', ['Krystilia']),
    ('Moss giants', ok, None, 'Wilderness Slayer Cave: multi-combat barrage.', ['Krystilia']),
    ('Fire giants', ok, '40k', 'Catacombs of Kourend. Wiki: do for Magic XP, otherwise skip.', ['Vannaka', 'Chaeldar', 'Konar', 'Nieve', 'Duradel']),
    ('Araxytes', ok, None, 'Can be stacked diagonally, though Venator bow is preferred.', None),
    ('TzHaar', ok, '100k', 'Inner Mor Ul Rek with Blood Barrage (needs Fire cape + Hot stuff unlock).', None),
    ('Bandits', ok, None, 'Bandit Camp: barrage the level 130 bandits.', ['Krystilia']),
]

xp_rows = [
    ('Smoke devils', best, '150k', 'Smoke Devil Dungeon: cannon + barrage. Top Slayer XP/h.', None),
    ('Dust devils', best, '100-110k', 'Catacombs of Kourend or Smoke Dungeon: barrage.', None),
    ('Nechryael', best, '100k', 'Catacombs of Kourend or Wilderness Slayer Cave: barrage.', None),
    ('Araxytes', best, '90k', 'Araxyte Lair with Venator bow or diagonal barrage stacking.', None),
    ('Dagannoth', best, '85k', 'Lighthouse or Catacombs of Kourend: cannon / Venator bow.', None),
    ('Kalphite', best, '80k', 'Kalphite Cave: cannon Kalphite Soldiers or Workers.', None),
    ('Abyssal demons', good, '80k', 'Catacombs of Kourend or Wilderness Slayer Cave: Smoke/Ice Barrage.', None),
    ('Bloodveld', good, '65k', 'Meiyerditch Laboratories: cannon + Venator bow.', None),
    ('Suqahs', good, '60k', 'Lunar Isle: cannon north-west of the bank.', None),
    ('Trolls', good, '55k', 'Jatizso Ice trolls: cannon with Fremennik shield.', None),
    ('Ankou', good, '55k', 'Fast barrage task (expeditious bracelet).', None),
    ('TzHaar', good, '100k', 'Fight Caves (Jad) or inner Mor Ul Rek barrage (needs Hot stuff unlock).', None),
    ('Dark beasts', good, None, 'Quick task with expeditious bracelet; free points.', None),
    ('Black dragons', good, None, 'Baby black dragons in Taverley Dungeon: very fast task.', None),
    ('Jellies', ok, None, 'Warped jellies in Catacombs of Kourend: barrage.', None),
    ('Hellhounds', ok, None, 'Catacombs or Wilderness Slayer Cave: Venator / cannon.', None),
    ('Greater demons', ok, None, 'Wilderness Slayer Cave cannon + barrage, or Chasm of Fire.', ['Krystilia', 'Duradel', 'Nieve']),
    ('Black demons', ok, None, 'Wilderness Slayer Cave cannon + barrage.', ['Krystilia']),
    ('Scabarites', ok, None, 'Sophanem Dungeon cannon.', None),
]

points_rows = [
    ('Black dragons', best, None, 'Baby black dragons (10-20 kills): fastest task for points.', None),
    ('Dark beasts', best, None, 'Short task (10-20 kills) with expeditious bracelet.', None),
    ('Ankou', best, None, 'Very short task with expeditious bracelet.', None),
    ('Kalphite', best, None, 'Kalphite workers with cannon: minutes per task.', None),
    ('Dagannoth', best, None, 'Lighthouse cannon: fast completion.', None),
    ('Smoke devils', best, None, 'Fast barrage + cannon task.', None),
    ('Dust devils', best, None, 'Fast barrage task.', None),
    ('Suqahs', best, None, 'Lunar Isle cannon: fast completion.', None),
    ('Trolls', best, None, 'Ice trolls cannon: fast completion.', None),
    ('Blue dragons', good, None, 'Baby blue dragons in Taverley Dungeon: quick task.', None),
    ('Nechryael', good, None, 'Fast barrage task.', None),
    ('TzHaar', good, None, 'Pick Jad and leave the cave immediately for a free instant skip.', None),
    ('Bloodveld', good, None, 'Fast with cannon or Venator bow in Meiyerditch Lab.', None),
    ('Fire giants', ok, None, 'Fast with cannon in Waterfall / Stronghold Slayer Cave.', None),
    ('Hellhounds', ok, None, 'Fast with cannon in Stronghold / Wilderness Cave.', None),
    ('Greater demons', ok, None, 'Fast with cannon in Chasm of Fire / Wilderness Cave.', None),
    ('Black demons', ok, None, 'Fast with cannon in Chasm of Fire / Wilderness Cave.', None),
    ('Abyssal demons', ok, None, 'Fast barrage task in Catacombs or Wilderness Cave.', None),
    ('Araxytes', ok, None, 'Fast with Venator bow.', None),
    ('Cave kraken', ok, None, 'Short AFK task.', None),
    # Turael / Spria / Mazchna boosting tasks (wiki "Slayer reward point#Point boosting" & "#Mazchna boosting")
    # Mazchna's 7 unrated tasks (Shades, Mogres, Rockslugs, Cockatrice, Cave slimes, Wall beasts, Killerwatts)
    # become his 50-pt block list — matching the wiki's "Consider blocking" recommendations.
    ('Birds', best, None, 'Turael boosting: Lumbridge / Kebos / Morytania chickens with cannon.', ['Turael', 'Spria']),
    ('Cows', best, None, 'Turael boosting: Lumbridge cow field with cannon (Cowbell amulet).', ['Turael', 'Spria']),
    ('Goblins', best, None, 'Turael boosting: Lumbridge goblins with cannon (Cowbell amulet).', ['Turael', 'Spria']),
    ('Rats', best, None, 'Turael boosting: Lumbridge / Varrock Sewers rats with cannon.', ['Turael', 'Spria']),
    ('Spiders', best, None, 'Turael boosting: Lumbridge giant spiders with cannon.', ['Turael', 'Spria']),
    ('Monkeys', best, None, 'Turael boosting: Karamja (CKR) or Ardougne Zoo with cannon.', ['Turael', 'Spria']),
    ('Scorpions', best, None, 'Avium Savannah (AJP / Quetzal) multi-combat cannon, or Al Kharid mine.', ['Turael', 'Spria', 'Mazchna']),
    ('Zombies', best, None, 'Undead cows & chickens west of Ectofuntus (Ectophial / ALQ), cannonable.', ['Turael', 'Spria', 'Mazchna']),
    ('Skeletons', best, None, 'Edgeville Dungeon (DKR / Paddewwa) or Digsite Zarosian Temple, cannonable.', ['Turael', 'Spria', 'Mazchna']),
    ('Bats', best, None, 'Near Limestone Mine (Digsite pendant / Earth Altar), cannonable.', ['Turael', 'Spria', 'Mazchna']),
    ('Bears', best, None, 'Ardougne Mine (BLR / Quest cape), cannonable.', ['Turael', 'Spria', 'Mazchna']),
    ('Dogs', best, None, 'Kharidian Desert jackals (Nardah / DLQ), cannonable.', ['Turael', 'Spria', 'Mazchna']),
    ('Wolves', best, None, 'Stronghold of Security (Skull sceptre) or White Wolf Mountain, cannonable.', ['Turael', 'Spria', 'Mazchna']),
    ('Dwarves', good, None, 'White Wolf Tunnel (Taverley teleport), cannonable.', ['Turael', 'Spria']),
    ('Minotaurs', good, None, 'Stronghold of Security (Skull sceptre), cannonable.', ['Turael', 'Spria']),
    ('Sourhogs', good, None, 'Draynor sourhog cave (reinforced goggles).', ['Turael', 'Spria']),
    ('Catablepon', good, None, 'Stronghold of Security (Skull sceptre): cannonable; Magic works well.', ['Mazchna']),
    ('Fleshcrawlers', good, None, 'Stronghold of Security (Skull sceptre): cannonable; low Magic defence.', ['Mazchna']),
    ('Hill giants', good, None, 'Giant Pit (DJR): safespot walls so cannon hits multiple giants.', ['Mazchna']),
    ('Hobgoblins', good, None, 'Hobgoblin Peninsula (AIQ / Crafting Guild), cannonable.', ['Mazchna']),
    ('Ice warriors', good, None, 'Asgarnian Ice Dungeon (Giantsoul amulet / AIQ), cannonable.', ['Mazchna']),
    ('Lizards', good, None, 'Sulphur lizards in Karuulm (Rada\'s 3 / CIR): cannonable, no ice coolers.', ['Mazchna']),
    ('Pyrefiends', good, None, 'Isle of Souls (BJP), cannonable.', ['Mazchna']),
    ('Vampyres', good, None, 'West of Burgh de Rott (Morytania legs 3), cannonable.', ['Mazchna']),
    ('Ghosts', good, None, 'Catacombs of Kourend (Xeric\'s Heart): multi-combat.', ['Turael', 'Spria', 'Mazchna']),
    ('Ghouls', good, None, 'Salve Graveyard (Salve Graveyard teleport / CKS): quick low-HP kills.', ['Mazchna']),
    ('Banshees', good, None, 'Slayer Tower (Slayer ring / CKS): earmuffs or Slayer helmet.', ['Turael', 'Spria', 'Mazchna']),
    ('Crawling hands', good, None, 'Slayer Tower ground floor (Slayer ring / CKS): fast one-shots.', ['Turael', 'Spria', 'Mazchna']),
    ('Crabs', ok, None, 'Avium Savannah sand crabs (AJP): multi-combat, not cannonable.', ['Mazchna']),
    ('Cave bugs', ok, None, 'Dorgesh-Kaan South Dungeon (AJQ, 15 spawns, faster than Lumbridge); light source.', ['Turael', 'Spria', 'Mazchna']),
    ('Cave crawlers', ok, None, 'Fremennik Slayer Dungeon (Slayer ring / AJR) or Dorgesh-Kaan (AJQ); poisonous.', ['Turael', 'Spria', 'Mazchna']),
    ('Cave slimes', ok, None, 'Dorgesh-Kaan South Dungeon (AJQ) or Lumbridge Swamp; poisonous + light source.', ['Turael', 'Spria']),
]

profit_rows = [
    ('Hydras', best, None, 'Alchemical Hydra: top Slayer GP/h (~3M+/h).', ['Konar', 'Mortimer']),
    ('Araxytes', best, None, 'Araxxor: Noxious halberd pieces and Araxyte fang.', None),
    ('Blue dragons', best, None, 'Vorkath: consistent ~3M+/h GP.', None, {'requiresQuest': 'DRAGON_SLAYER_II'}),
    ('Black demons', best, None, 'Demonic gorillas: Zenyte shards.', None, {'requiresQuest': 'MONKEY_MADNESS_II'}),
    ('Greater demons', best, None, 'Tormented Demons (Synapses / Burning claws) or Kril Tsutsaroth.', None, {'requiresQuest': 'WHILE_GUTHIX_SLEEPS'}),
    ('Hellhounds', best, None, 'Cerberus: Primordial/Pegasian/Eternal crystals.', None, {'requiresSlayer': 91}),
    ('Revenants', best, None, 'Revenant Caves: high GP/h + Wildy weapons (Wilderness risk).', ['Krystilia']),
    ('Bears', best, None, 'Callisto / Artio: Voidwaker hilt & drops.', ['Krystilia']),
    ('Spiders', best, None, 'Venenatis / Spindel: Voidwaker gem & drops.', ['Krystilia']),
    ('Skeletons', best, None, 'Vetion / Calvarion: Voidwaker blade & drops.', ['Krystilia']),
    ('Aviansies', good, None, 'Kreearra (Armadyl GWD): needs Watch the birdie unlock.', None),
    ('Abyssal demons', good, None, 'Abyssal Sire or regular whips + superior heart chance.', None),
    ('Gargoyles', good, None, 'Consistent high alchs (~600k-1M/h), or Grotesque Guardians.', None),
    ('Nechryael', good, None, 'Catacombs Greater nechryael: strong high alchs, runes and seeds (~800k+/h).', None),
    ('Dust devils', good, None, 'Profitable burst/barrage task with steady high alchs and runes.', None),
    ('Cave kraken', good, None, 'Kraken boss: very AFK profit and alchs.', None),
    ('Smoke devils', good, None, 'Thermonuclear smoke devil or barrage for Occult necklaces and alchs.', None),
    ('Dagannoth', good, None, 'Dagannoth Kings: Berserker/Archer/Seers rings and noted bones.', None),
    ('Kalphite', good, None, 'Kalphite Queen: decent alchs and head/pet.', None),
    ('Lizardmen', good, None, 'Lizardman shamans: Dragon warhammer + alchs (needs Reptile got ripped).', None),
    ('Vampyres', good, None, 'Vyrewatch Sentinels: AFK Blood shards + alchs (needs Actual Vampyre Slayer).', None, {'requiresQuest': 'SINS_OF_THE_FATHER'}),
    ('Basilisks', good, None, 'Basilisk Knights: Basilisk jaw + alchs (needs Basilocked).', None, {'requiresQuest': 'THE_FREMENNIK_EXILES'}),
    ('Black dragons', ok, None, 'Brutal black dragons (Catacombs, strong alchs/hides) or King Black Dragon.', None),
    ('Metal dragons', ok, None, 'Rune & Adamant dragons: steady high alchs, dragon limbs and metal lumps.', None, {'requiresQuest': 'DRAGON_SLAYER_II'}),
    ('Skeletal wyverns', ok, None, 'Steady high alchs, bones and Draconic visage chance.', None),
    ('Wyrms', ok, None, 'Consistent bones and high alchs (bring alch runes).', None),
    ('Drakes', ok, None, 'Drake tooth/claw and steady high alchs.', None),
    ('Kurask', ok, None, 'Steady high alchs, herbs, seeds and Leaf-bladed battleaxe.', None),
    ('Warped creatures', ok, None, 'Warped tortoises/terrorbirds: Warped sceptre and steady alchs.', None),
    ('Frost dragons', ok, None, 'High-value dragon bones and alchs (87 Sailing).', None),
    ('Bosses', ok, None, 'Boss Slayer: pick profitable bosses (needs Like a boss).', None),
]

goals = [
    build_goal(
        'iceBarrage',
        'Magic: Burst / Barrage',
        ice_rows,
        {
            'Konar': 'Konar picks the place, each equally likely. Barrage tasks only count in multicombat places like Catacombs of Kourend; chances allow for that.',
            'Krystilia': 'All tasks are in the Wilderness. Toggle "I Wildy More Slayer" ON for free for abyssal demons, dust devils, jellies and nechryael. Use Blighted ancient ice sacks, Accursed sceptre (+50% dmg) and Blood Barrage to sustain.',
            'Mortimer': 'Offers 2 tasks to choose from (3 after 50 Mortimer tasks). Skips cost 100 points and Turael cannot swap his tasks.',
        },
        [
            'https://oldschool.runescape.wiki/w/Slayer_training#Task_summary',
            'https://oldschool.runescape.wiki/w/Pay-to-play_Magic_training#Slayer',
            'https://oldschool.runescape.wiki/w/Mortimer/Strategies',
            'https://oldschool.runescape.wiki/w/Krystilia/Strategies',
            'Slayer task/<task> pages',
        ],
        konar_map=konar_barrage,
    ),
    build_goal(
        'slayerXp',
        'Fast Slayer XP',
        xp_rows,
        {
            'Duradel': 'Best overall master for fast barrage + cannon XP tasks.',
            'Krystilia': 'Wilderness Slayer Cave cannon + barrage tasks give top XP with PKer risk. Toggle "I Wildy More Slayer" ON for free.',
            'Mortimer': 'Every task has a superior variant (best for Imbued heart + XP modifiers), but skips cost 100 pts.',
        },
        ['https://oldschool.runescape.wiki/w/Slayer_training#Task_summary'],
    ),
    build_goal(
        'slayerPoints',
        'Slayer Points',
        points_rows,
        {
            'Mazchna': 'Mazchna boosting (6 pts/task, 50-pt blocks): do 49 Mazchna tasks + 50th at Konar for 660 pts/50 tasks (690 with Elite Kourend), or take Mazchna on every 10th task while Turael boosting (+120 pts/50). Bring Expeditious bracelets, a cannon and Lunar NPC Contact (67 Magic).',
            'Turael': 'Turael boosting: do 9 fast tasks at Turael/Aya with Expeditious bracelets, a cannon and Lunar NPC Contact, then every 10th/50th/100th at Konar (or Mazchna on 10ths and Konar on 50ths).',
            'Krystilia': 'Highest base points (25/task, separate Wilderness streak) — great for farming points without risking your normal streak.',
            'Konar': '18 pts/task (20 with Elite Kourend Diary) plus Brimstone keys; top choice for 10th/50th/100th milestone tasks.',
        },
        [
            'https://oldschool.runescape.wiki/w/Slayer_reward_point#Point_boosting',
            'https://oldschool.runescape.wiki/w/Slayer_reward_point#Mazchna_boosting',
        ],
    ),
    build_goal(
        'profit',
        'Money Making / Bossing',
        profit_rows,
        {
            'Konar': 'Only master who assigns Hydras (Alchemical Hydra, 95 Slayer) plus Brimstone keys on every task.',
            'Duradel': 'Best weights for Araxxor, Vorkath, Tormented Demons, Demonic Gorillas, Cerberus, Sire and Rune dragons.',
            'Nieve': 'Strong mid-level money makers (Gargoyles, Nechryael, Dust devils, Kurask, Wyrms, Demonic gorillas).',
            'Krystilia': 'Best for Revenants, Wilderness bosses (Voidwaker pieces) and Larran keys.',
        },
        ['https://oldschool.runescape.wiki/w/Slayer_training#Task_summary'],
    ),
]

about = (
    'Slayer master task lists, weights, requirements, block and skip costs from the OSRS Wiki master pages and '
    '"<master>/Slayer assignments" pages, and Slayer reward point; goal ratings from the pages in each goal\'s sources. '
    'Read 2026-12-12. CC BY-NC-SA 3.0, see NOTICE.md.'
)
assigned = {t['task'] for o in masters for t in o['tasks']}
bad = [(g['key'], r['task']) for g in goals for r in g['tasks'] if r['task'] not in assigned]
assert not bad, f'Unmatched rated tasks: {bad}'
json.dump({'about': about, 'pointsStreakFactor': 1.775, 'masters': masters, 'goals': goals}, open(sys.argv[2], 'w'), indent='\t')
