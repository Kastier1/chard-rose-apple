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

out = []
for m, rows in raw.items():
    mid, pts, blk, skip, slots = meta[m]
    tasks = []
    for n, w, r in rows:
        nm = find(n)
        e = {'task': nm, 'taskId': names.get(nm, 0), 'weight': w}
        e.update(req(r))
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
    for t, r, xp, n, ms in rows:
        e = {'task': t, 'rating': r, 'note': n}
        if xp:
            e['xpHour'] = xp
        if ms:
            e['masters'] = ms
        if konar_map and t in konar_map:
            e['konarPlaces'] = {'good': konar_map[t][0], 'total': konar_map[t][1]}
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
    # Turael / Spria boosting fast tasks
    ('Birds', best, None, 'Turael boosting: chickens in seconds.', ['Turael', 'Spria']),
    ('Cows', best, None, 'Turael boosting: Lumbridge cows in seconds.', ['Turael', 'Spria']),
    ('Goblins', best, None, 'Turael boosting: Lumbridge goblins in seconds.', ['Turael', 'Spria']),
    ('Rats', best, None, 'Turael boosting: Varrock / Lumbridge rats in seconds.', ['Turael', 'Spria']),
    ('Spiders', best, None, 'Turael boosting: Lumbridge spiders in seconds.', ['Turael', 'Spria']),
    ('Monkeys', best, None, 'Turael boosting: Karamja monkeys in seconds.', ['Turael', 'Spria']),
    ('Bats', best, None, 'Turael boosting: Silvarea / Taverley bats.', ['Turael', 'Spria']),
    ('Ghosts', best, None, 'Turael boosting: Catacombs / Stronghold ghosts.', ['Turael', 'Spria']),
    ('Skeletons', best, None, 'Turael boosting: Edgeville / Catacombs skeletons.', ['Turael', 'Spria']),
    ('Zombies', best, None, 'Turael boosting: Edgeville / Draynor zombies.', ['Turael', 'Spria']),
    ('Bears', good, None, 'Turael boosting: south of Legends Guild.', ['Turael', 'Spria']),
    ('Dwarves', good, None, 'Turael boosting: Ice Mountain / Falador.', ['Turael', 'Spria']),
    ('Dogs', good, None, 'Turael boosting: McGrubors Wood / Nardah jackals.', ['Turael', 'Spria']),
    ('Scorpions', good, None, 'Turael boosting: Al Kharid mine.', ['Turael', 'Spria']),
    ('Wolves', good, None, 'Turael boosting: White Wolf Mountain.', ['Turael', 'Spria']),
    ('Crawling hands', good, None, 'Turael boosting: Slayer Tower ground floor.', ['Turael', 'Spria']),
    ('Banshees', good, None, 'Turael boosting: Slayer Tower / Catacombs.', ['Turael', 'Spria']),
    ('Cave bugs', good, None, 'Turael boosting: Lumbridge Swamp Caves.', ['Turael', 'Spria']),
    ('Cave crawlers', good, None, 'Turael boosting: Fremennik Slayer Dungeon.', ['Turael', 'Spria']),
    ('Cave slimes', good, None, 'Turael boosting: Lumbridge Swamp Caves.', ['Turael', 'Spria']),
    ('Minotaurs', good, None, 'Turael boosting: Stronghold of Security.', ['Turael', 'Spria']),
    ('Sourhogs', good, None, 'Turael boosting: Draynor sourhog cave.', ['Turael', 'Spria']),
]

profit_rows = [
    ('Hydras', best, None, 'Alchemical Hydra: top Slayer GP/h (~3M+/h).', ['Konar', 'Mortimer']),
    ('Araxytes', best, None, 'Araxxor: Noxious halberd pieces and Araxyte fang.', None),
    ('Blue dragons', best, None, 'Vorkath: consistent ~3M+/h GP.', None),
    ('Black demons', best, None, 'Demonic gorillas: Zenyte shards.', None),
    ('Greater demons', best, None, 'Tormented Demons (Synapses / Burning claws) or Kril Tsutsaroth.', None),
    ('Hellhounds', best, None, 'Cerberus: Primordial/Pegasian/Eternal crystals.', None),
    ('Revenants', best, None, 'Revenant Caves: high GP/h + Wildy weapons (Wilderness risk).', ['Krystilia']),
    ('Bears', best, None, 'Callisto / Artio: Voidwaker hilt & drops.', ['Krystilia']),
    ('Spiders', best, None, 'Venenatis / Spindel: Voidwaker gem & drops.', ['Krystilia']),
    ('Skeletons', best, None, 'Vetion / Calvarion: Voidwaker blade & drops.', ['Krystilia']),
    ('Aviansies', good, None, 'Kreearra (Armadyl GWD): needs Watch the birdie unlock.', None),
    ('Abyssal demons', good, None, 'Abyssal Sire or regular whips + superior heart chance.', None),
    ('Gargoyles', good, None, 'High alchables or Grotesque Guardians.', None),
    ('Nechryael', good, None, 'Catacombs Greater nechryael: strong alchs and seeds.', None),
    ('Dust devils', good, None, 'Profitable barrage task with alchs and runes.', None),
    ('Cave kraken', good, None, 'Kraken boss: very AFK profit.', None),
    ('Smoke devils', good, None, 'Thermonuclear smoke devil or barrage for Occult necklaces.', None),
    ('Dagannoth', good, None, 'Dagannoth Kings: Berserker/Archer/Seers rings.', None),
    ('Kalphite', good, None, 'Kalphite Queen: decent alchs and head/pet.', None),
    ('Lizardmen', good, None, 'Lizardman shamans: Dragon warhammer (needs Reptile got ripped).', None),
    ('Vampyres', good, None, 'Vyrewatch Sentinels: AFK Blood shards (needs Actual Vampyre Slayer).', None),
    ('Basilisks', good, None, 'Basilisk Knights: Basilisk jaw (needs Basilocked).', None),
    ('Black dragons', ok, None, 'Brutal black dragons (Catacombs) or King Black Dragon.', None),
    ('Skeletal wyverns', ok, None, 'Steady alchs and Draconic visage chance.', None),
    ('Wyrms', ok, None, 'Consistent bones and alchs.', None),
    ('Drakes', ok, None, 'Drake tooth/claw and steady alchs.', None),
    ('Kurask', ok, None, 'Steady herbs, seeds and alchs.', None),
    ('Frost dragons', ok, None, 'High-value dragon bones and drops (87 Sailing).', None),
    ('Bosses', ok, None, 'Boss Slayer: pick profitable bosses (needs Like a boss).', None),
]

goals = [
    build_goal(
        'iceBarrage',
        'Magic: Burst / Barrage',
        ice_rows,
        {
            'Konar': 'Konar picks the place, each equally likely. Barrage tasks only count in multicombat places like Catacombs of Kourend; chances allow for that.',
            'Krystilia': 'All tasks are in the Wilderness. Toggle "I Wildy More Slayer" ON for free to get abyssal demons, dust devils, jellies and nechryael. In Wilderness Slayer Cave Blood Barrage helps sustain.',
            'Mortimer': 'Offers 2 tasks to choose from (3 after 50 Mortimer tasks). Skips cost 100 points and Turael cannot swap his tasks.',
        },
        [
            'https://oldschool.runescape.wiki/w/Slayer_training#Task_summary',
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
            'Turael': 'Turael boosting: do 9 fast tasks at Turael/Aya, then every 10th/50th/100th task at Konar or Duradel for streak bonuses.',
            'Krystilia': 'Highest base points (25/task, separate Wilderness streak) — great for farming points without risking your normal streak.',
            'Konar': '18 pts/task (20 with Elite Kourend Diary) plus Brimstone keys; top choice for 10th/50th/100th milestone tasks.',
        },
        ['https://oldschool.runescape.wiki/w/Slayer_reward_point'],
    ),
    build_goal(
        'profit',
        'Profit / Bossing',
        profit_rows,
        {
            'Konar': 'Only master who assigns Hydras (Alchemical Hydra, 95 Slayer) plus Brimstone keys on every task.',
            'Duradel': 'Best weights for Araxxor, Vorkath, Tormented Demons, Demonic Gorillas, Cerberus and Sire.',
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
