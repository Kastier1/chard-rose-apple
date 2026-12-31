# Slayer Atlas

[![Build](https://github.com/Kastier1/chard-rose-apple/actions/workflows/build.yml/badge.svg)](https://github.com/Kastier1/chard-rose-apple/actions/workflows/build.yml) · [Changelog](CHANGELOG.md)

All-in-one RuneLite Slayer companion and combat gear bank tag organizer: goal-aware task routes with Shortest Path (`Go to recommended` & `Go to nearest`), live **Loadout** DPS, recommended gear grid & one-click `slayer-task` Bank Tag tab, persistent task history & personal averages, superiors, drops & collection log, training goals (Burst/Barrage, Fast XP, Mazchna/Turael point boosting, Money Making / Bossing, Hunt Specific Task) with live unlock/block/quest gating and a Slayer Points shopping calculator, and automatic Bank Tags layout.

## Screenshots

| Slayer task (goal-aware & bracelets) | Slayer task (drops & Carry) | Loadout tab (live DPS & swaps) | Goal: Hunt Specific Task |
| :---: | :---: | :---: | :---: |
| ![Slayer task Vampyres with Expeditious bracelet](docs/screenshots/slayer-vampyres.png) | ![Slayer task Wyrms](docs/screenshots/slayer-wyrms.png) | ![Loadout tab live DPS and recommended swaps](docs/screenshots/loadout-tab.png) | ![Hunt Specific Task Lizardmen goal panel](docs/screenshots/goal-hunt.png) |

| Goal: Money Making / Bossing | Goal: Slayer Points | Goal: Magic (Burst / Barrage) | Slayer task (Mazchna do) |
| :---: | :---: | :---: | :---: |
| ![Money Making / Bossing goal panel](docs/screenshots/goal-money.png) | ![Slayer Points goal panel](docs/screenshots/goal-points.png) | ![Magic Burst / Barrage goal panel](docs/screenshots/goal-magic.png) | ![Slayer task Pyrefiends](docs/screenshots/slayer-tab.png) |

![One-click slayer-task Bank Tag tab with recommended gear and Carry items](docs/screenshots/task-bank-tag.jpg)

![Combat tag organized by gear set alongside the bank organizer sidebar](docs/screenshots/combat-tab.jpg)

## Combat gear bank tag organizer

Automatically arranges your combat gear **bank tag tab** into a clean, predictable layout.

It reads every item in your tag, works out what each item is for from its equipment bonuses, and writes a
Bank Tags *layout* so the tab looks like this (default "Combat style" grouping):

```
Melee    | weapons → shields → helms → bodies → legs → gloves → boots → capes → amulets → rings → ammo
(blank)
Ranged   | same slot order
(blank)
Magic    | same slot order
(blank)
Prayer   | prayer-bonus gear with no offensive stats or penalties
Utility  | void, slayer helmets, black masks, salve amulets, and other equipables (teleport jewellery, graceful…)
Supplies | non-equipables you've tagged (potions, food, runes…), alphabetical
```

Within each slot the item with the most damage comes first (strength counts double, defence only breaks ties).
It's a rough ordering from bonuses, not a DPS calculation: weapons like the Twisted bow, Tumeken's shadow and
Scythe of Vitur get a fixed bonus because their strength isn't in their stats.

Switch **Group by** to *Equipment slot* if you'd rather have one row-block per slot (all weapons together,
all helms together, …), each ordered melee → ranged → magic.

Switch it to *Gear set* to line up your armour sets: armour slots are rows (helms, bodies, legs, gloves, boots) and
each set is one column, so Bandos, Karil's or Ahrim's reads straight down, with the set's own weapon under it. For
example:

```
-                     Dharok's helm         Karil's coif          Ahrim's hood          Helm of neitiznot
Bandos chestplate     Dharok's platebody    Karil's leathertop    Ahrim's robetop       Fighter torso
Bandos tassets        Dharok's platelegs    Karil's leatherskirt  Ahrim's robeskirt
-                     -                     -                     -                     Barrows gloves
-                     Dharok's greataxe     Karil's crossbow      Ahrim's staff
(blank)
other weapons, shields, capes, amulets, rings, ammo and supplies: one row block each, as with Equipment slot
```

- Sets are found from item names (charged and degraded versions count), from a table in `GearSets.java`: Barrows,
  Bandos, Armadyl, Torva, Masori, Virtus, Ancestral, Inquisitor's, Justiciar, void, the moon sets, Sunfire fanatic,
  Proselyte, Crystal, Obsidian, d'hide and blessed d'hide, rune / dragon / god armour, Mystic, Infinity, Lunar,
  Dagon'hai, Elder chaos, Ghostly, Graceful, Spirit angler and others.
- Melee sets come first, then ranged, then magic (a set's style is that of most of its pieces), strongest first.
- A set's own weapon or shield (Barrows weapons, the moon sets' weapons, Inquisitor's mace, Void knight mace, Lunar
  staff, a d'hide shield) goes in the set's column, under its armour. It needs the set to have a column (armour for
  two slots); otherwise it stays with the other weapons.
- A set needs armour for two different slots. Armour in no set, or of a set with armour for only one slot in the
  tab, goes to the right of the sets in its own row. So does a weaker second piece for a slot a set already has (a
  second void helm): the set's column takes the strongest piece for each slot.
- More than 8 sets wrap into another block of rows below. Odd armour sits beside the last block of sets when all of
  its columns fit in the bank's 8; otherwise it starts a block of its own below, so its helms stay in one row (it
  wraps again only past 8 odd pieces for one slot).
- Adding a weapon (even the set's own), jewellery or an odd piece of armour never moves a set to another column. It
  can add a row, which moves the rows below down: the first set weapon adds a weapons row, odd gloves a gloves row. A
  new set, or a set getting stronger or changing style (a stronger piece of another style replacing one in its
  column), can move it and the sets that come after it.

## Usage

1. Make sure the built-in **Bank Tags** plugin is enabled.
2. Put your gear in a tag (default name: `combat`, change it in the plugin config), either by tagging items in the
   bank as usual, or by wearing a setup and typing `::gearadd`.
3. Open the tag tab and pick **Auto layout: Combat gear** from its menu (right-click the tab, where *Disable
   layout* is). You get a preview with **Keep** / **Undo**.
   Or type `::gearsort` (or press the configured hotkey), which saves straight away; `::gearsort undo` puts the
   previous layout back.

### Loadout tab & bank tab organizer

Click the plugin's button in the side bar and pick **Loadout** (next to **Slayer** and **Goal**). There you can:

- see your **Equipped now** 11-slot gear grid and live DPS against your current task's selected monster (including max
  hit, accuracy, attack speed, approximate time-to-kill, and active bonuses like Slayer helmet, Salve, demonbane, or
  elemental weakness);
- toggle **Potions** and **Prayer** on or off to check both boosted and AFK unboosted DPS;
- click **Pin to compare** to snapshot your current gear, then swap gear at the bank to see the live DPS gain or loss
  between setups;
- view the full 11-slot **Recommended (your gear)** loadout across **Best**, **Melee**, **Ranged**, or **Magic** —
  slots you're already wearing are outlined in green and pieces to swap in from your bank are highlighted in orange;
- click **Tag task gear** to populate and lay out a dedicated `slayer-task` Bank Tag tab with your recommended 11-slot
  gear on the top rows and your owned **Carry** items (antifire, herb sack, heavy bonesack, bonecrusher, etc.) on the
  row below — and open the tab immediately when your bank is open;
- expand the **Bank tab organizer** drawer at the bottom (collapsed by default; all tag & layout settings also live in
  the plugin config) to pick your **Bank tag**, choose *By style* / *By slot* / *By set*, click **Organize now**,
  **Undo**, or **Add worn gear**, and view the **Setup** checklist.

After `::gearsort` or the hotkey, the panel shows an **Undo** button, like `::gearsort undo`.

| Command | What it does |
| --- | --- |
| `::gearsort` | Organize the configured tag tab |
| `::gearsort <tag>` | Organize a different tag tab, e.g. `::gearsort slayer` |
| `::gearsort undo` | Put back the layout from before the last `::gearsort` (since the plugin started) |
| `::gearadd` | Tag everything you're wearing (any charge/degrade state); re-organizes too if that setting is on |
| `::gearadd <tag>` | Same, for another tag |

Nothing in your actual bank is moved — this only changes the Bank Tags layout for that tab, so you can still drag
items around afterwards. Re-sorting resets them, so use the Auto layout preview or `::gearsort undo` if you
change your mind. Items you untag drop out of the layout on the next sort.

## Config

- **Bank tag** – the tag tab to organize (default `combat`)
- **Group by** – combat style, equipment slot or gear set
- **Blank row between sections** – visual spacing between groups
- **Re-organize after ::gearadd** (off by default)
- **Organize hotkey**
- **Item value** – value items at their Grand Exchange price (default) or their high alchemy value. Used for
  every value the plugin shows, including a task's loot; changing it updates the panel straight away.
- **Task summary in chat** – when you finish a slayer task, also put the summary in your chat box (off by default).
- **Compact panel** – the slayer panel shows only the task, its progress, the route line and the places with their
  Go buttons; the monster details and drops are hidden (off by default).
- **Training goal** – what you want out of your slayer tasks (default none): *Magic: Burst / Barrage*,
  *Fast Slayer XP*, *Slayer Points*, *Money Making / Bossing*, or *Hunt Specific Task*. See *Training goal* below.
- **Block slots** – 0 (default) reads your real block slots automatically from Quest Points (1 per 50 up to 6) and
  the Elite Lumbridge & Draynor Diary (+1 = 7 max; Mortimer is always capped at 2). Set 1–7 to override for planning.

## Training goal

Pick a goal (**Magic: Burst / Barrage**, **Fast Slayer XP**, **Slayer Points**, **Money Making / Bossing**, or
**Hunt Specific Task**) in the side panel's **Goal** tab or the settings. In **Hunt Specific Task** mode, search for
any assignable Slayer task (such as *Lizardmen*, *Hydras*, or *Basilisks*) to rank the masters that assign it by exact
roll chance, generate an optimal block list, see required Slayer unlocks (like *Reptile got ripped* or *Basilocked*),
and choose whether to **do fast tasks for points** (keep your streak and fund skips with quick filler tasks) or
skip/Turael-skip everything else. The tab then shows:

- **Masters, best first** – for each master you can use (99 Slayer bypasses combat requirements), the share of tasks
  that suit the goal once you block the worst ones, and the net points per task done after skips (streak bonuses
  averaged in, plus 20 base points at Konar with the Elite Kourend & Kebos Diary).
- **Plan for** a master (the best one, or pick another; locked masters are hidden by default when logged in with a
  **Show locked masters** toggle): the tasks to **do** (best first, with the wiki's Slayer XP an hour), the **Plan
  cost** shopping calculator totaling your remaining un-set blocks + any missing target unlock against your live Slayer
  points (with Mazchna 49+1 and Turael 9+1 task estimates), the tasks to **block** (highest skip weight, up to your
  block slots), what's left to **skip**, reward unlocks to **leave locked**, and good tasks you **can't get yet**
  (including quest/Slayer-gated Money Making variants such as DS2 dragons, MM2 demonic gorillas, WGS tormented demons,
  SotF vyrewatch sentinels, and 91 Slayer Cerberus) and why.
- **Current task** – whether to do, skip or block it, with your current Slayer points in the tooltip. The Slayer tab
  shows the same line under your task.

Odds use each master's task weights from the wiki. Your real levels, quests, diaries, Slayer points, streaks,
reward unlocks (including *I Wildy More Slayer* and *Stop the Wyvern*), per-master block lists, and Mortimer task
count (2 choices, or 3 after 50 tasks, drawn without replacement) are read automatically when logged in. Already-set
blocks are marked `set`, and any good task for your goal that you currently have blocked is flagged under
**Unblock for this goal**. Konar's tasks only count for her places that suit the goal (each place is equally likely).
Advice only: nothing is skipped or blocked for you.

## How items are classified

Using RuneLite's item stats:

1. Void, slayer helmets, black masks and salve amulets → Utility, so they stay together whatever their bonuses.
2. A weapon with 10+ magic attack → Magic (staves have big melee bonuses, but they're magic weapons).
3. Otherwise the highest of melee (best attack + strength), ranged (ranged attack + ranged strength) and magic
   (magic attack + magic damage) wins.
4. Items with no offensive bonuses: penalises magic *and* ranged (rune platebody, Bandos) → Melee; penalises only
   magic → Ranged; prayer bonus → Prayer; otherwise Utility.

For items tagged "any version" (as `::gearadd` does), the version you own is laid out, not the first version in
RuneLite's list (which is often the broken or uncharged one).

## Slayer task panel

A side panel shows your current task, kills left, and every place you can do it.

- **Go** paths you to that place with the [Shortest Path](https://github.com/Skretzo/shortest-path) plugin.
  **Go to recommended** picks the best accessible spot for your active training goal (for example, cannonable spots
  when point boosting or multi-combat spots for Burst/Barrage), and **Go to nearest** sends every accessible place at
  once so Shortest Path picks the quickest to reach.
  Without Shortest Path, Go marks the place on your world map instead.
- After Go, a **route line** at the top says where you're headed ("On route to Catacombs of Kourend") with a
  **Cancel** button. It goes away when you arrive, when you set another path in Shortest Path, or when the task
  changes. Without Shortest Path it says "Marked on your world map", with a **Remove** button.
- The panel **remembers**, per account and across relogs, which drawers you opened, the monster you picked for each
  task, and the place you last chose with Go for each task (marked "Last time" when that task comes up again).
- **Konar**: only the place she assigned is shown.
- **Krystilia**: only her Wilderness places are shown, and the route is allowed through the Wilderness.
- **Other masters**: Wilderness places are hidden unless you turn on *Show Wilderness locations*.
- Places whose quests or skills you don't have yet are listed last with what you need, and **Go to nearest**
  skips them.
- Some places have no map point in the data yet; their Go button is greyed out.
- The **monster table** lists every monster that counts for the task, those at a listed place first. Variants whose
  quest or Slayer requirements you don't meet yet are dimmed with a tooltip explaining what you need, and the default
  selected monster respects both your unlocked requirements and your active training goal. A monster's
  *Found at* row names its places (collapsing automatically into a clickable drawer when a monster has 4+ places), or
  says "Not at any of the places below" (for example a Wilderness place while *Show Wilderness locations* is off) or
  "No place in the data yet". Long names go onto two lines, and the level and XP columns widen for wide ranges (the
  table shows XP ranges in whole numbers, "600-2.1k"; the card has the exact range).
- Clicking a monster in the table shows its details and brings the places that have it to the top of the list,
  with its name in orange on their cards. The other places follow in their usual order, and **Go to nearest** still
  picks from all of them.
- **Bosses** that count for the task (Vorkath on Blue dragons, K'ril Tsutsaroth and Skotizo on Greater demons,
  Cerberus on Hellhounds, Obor on Hill giants, Scurrius on Rats...) are rows of the table too, after the regular
  monsters, marked with a crown (the tooltip says "Boss"). Click one for its own card: level, hitpoints, XP, drops,
  what to carry, *Best with what you have* and *Found at*. There's no prayer advice while a boss is selected. Each boss
  has its lair as a place, listed last: its Go takes you to where you walk in (Vorkath's ice chunks on Ungael, the
  crawl-through cave to Cerberus' Lair, the God Wars Dungeon entrance), and the card shows what you still need (91
  Slayer for Cerberus, Dragon Slayer II for Vorkath). **Go to nearest** never picks a lair. A Wilderness lair is on
  Krystilia's list when the boss counts for her, and a lair counts as Konar's area where the wiki says it does. A boss
  that doesn't count for your master isn't listed (the King Black Dragon on a Krystilia task, Eldric the Ice King on
  any ice giant task but Vannaka's, a lair outside Konar's area), and its loot isn't counted as task loot. With *Show
  Wilderness locations* off, a Wilderness boss stays in the table and its *Found at* says to turn the setting on. A
  boss's card leaves out the task's advice for the regular monsters (the *Attack* row and the *Weakness*, *They attack
  with* and *Bring* notes). Levels the wiki says can be boosted say so ("91 Slayer (boostable)" for Cerberus; the
  same for the other Slayer bosses but the Kraken, which can't be boosted; 70 Hitpoints for K'ril's river) and a boosted level opens the lair: the card updates as soon as you drink or eat the
  boost, and again when it wears off. The Wilderness boss lairs need their Wilderness Diary on a normal task (medium for
  Callisto's Den, Vet'ion's Rest and the Silk Chasm; hard for Hunter's End, the Skeletal Tomb and the Web Chasm), and
  show as closed without it; their note says the 50,000 coin fee is paid once for all of them. A boss's *Found at*
  reminds you that **Go to nearest** skips boss lairs (use Go on the lair's card). The Grotesque Guardians' drops come
  from their own wiki page, and the Abyssal Sire lists the uniques that come out of the Unsired (at the Unsired's rate
  times theirs). The God Wars Dungeon bodyguards aren't listed: they're part of their general's fight, and nor is
  Kolodion, who can only be fought once, in the Mage Arena miniquest, or Porazdir, who only turns up for the Mage
  Arena II miniquest (or to reobtain an imbued Zamorak cape), so has no lair to go to.
- Monsters that live away from every place in the slayer location guide (tormented demons for Greater demons,
  ice spiders, penguins...) get a place of their own made from their OSRS Wiki spawn points, such as
  "Tormented Demon (Ancient Guthixian Temple)". Its card says so. If the wiki names the spot like one of the task's
  places (mithril dragons in the Ancient Cavern), the monster joins that place instead. A place named like a guide
  place elsewhere (Ancient Cavern) takes that place's quest and skill needs, and the temple needs While Guthix
  Sleeps; otherwise the card says the data has no access details.
  **Go to nearest** only uses these places when no guide place can be reached.
- **Drops** show as item pictures, with the stack size when a drop comes in a pile. Hover one for its drop rate,
  the better rate on task, whether it's in your collection log, and its value. Drops you haven't logged are faded
  with a dashed outline; logged ones have a small tick. Superiors show their notable drops the same way next to their monster.
  Drop names are matched to items in the first few seconds after you log in; until then they show as text.
- **Carry** suggests mandatory Slayer tools/protection plus prayer and storage items worth an inventory slot for the
  selected monster, highlights missing required items in orange, and ticks the ones you already have in your inventory
  or worn (and includes owned ones in **Tag task gear**):
  - **Mandatory Slayer tools & gear**: Rock hammer / Granite hammer (Gargoyles & Grotesque Guardians), Ice cooler (desert
    lizards only — not Sulphur/Grimy), Bag of salt (Rockslugs), charged Fungicide spray (Mutated zygomites), Fishing
    explosive (Mogres), Slayer bell (Molanisks), Crystal chime (Warped creatures), Lit bug lantern (Harpie bug swarms),
    Mirror shield / V's shield (Basilisks & Cockatrice), Witchwood icon (Cave horrors), Slayer gloves (Fever spiders),
    Insulated boots (Killerwatts & Rune dragons), Boots of stone / brimstone / granite boots (Karuulm Slayer Dungeon,
    omitted once Elite Kourend & Kebos Diary is complete), plus Nose peg / Earmuffs / Facemask / Spiny helmet (all
    ticked automatically by any Slayer helmet)
  - **Dragonfire** for dragons that breathe fire (not baby dragons or drakes, whose breath you can step away from):
    an anti-dragon shield (or dragonfire shield, dragonfire ward or ancient wyvern shield) or any antifire potion or
    mix ticks it. A shield with antifire, or super antifire on its own, blocks a normal dragon's fire fully;
    Vorkath needs a shield and super antifire together.
  - **Icy breath** for wyverns: only an elemental, mind, dragonfire or ancient wyvern shield ticks it. An
    anti-dragon shield and antifire potions don't help against it.
  - **Bonecrusher** (or bonecrusher necklace) when it always drops bones
  - **Heavy bonesack** (closed or open, in inventory or cape slot) when it always drops valuable bones (dragon, wyvern, dagannoth, hydra, wyrm, drake, frost/lava/superior dragon)
  - **Ash sanctifier** when it always drops demonic ashes (not Skotizo, whose ashes it doesn't take)
  - **Ectoplasmator** when it's spectral
  - **Herb sack** and **seed box** when herbs or seeds drop about once in 30 kills or more often
  - **Gem bag** (or gem sack) and **soul bearer** when uncut gems or ensouled heads drop about once in 50 kills or
    more often
  - **High Alchemy** when valuable alchable equipment (2,000+ GP high alch) drops about once in 15 kills or more often
    (ticked by Nature runes in your inventory or Rune pouch, Explorer's ring 4, or a charged Bryophyta's staff)
  - **Bracelet of slaughter** / **Expeditious bracelet** matched to your active training goal verdict (Slaughter to
    extend top `DO` tasks and Hunt targets; Expeditious to finish Slayer Points and quick-filler tasks faster)
  - **Looting bag** when every place shown is in the Wilderness

  Hover an item to see why, for example "Herb sack: Grimy herbs drop about 1 in 4 kills". The rules follow the
  OSRS Wiki, and the rates come from the bundled drop tables.
- **Best with what you have** names your best weapon per style (melee, ranged, magic) for the selected monster,
  with its expected damage per second and why, for example `Arclight 12.2 DPS (demonbane)` and under it
  `then Dual macuahuitl 10.4`. Hover a line for the max hit, hit chance, attack speed, ammo or spell, the slayer
  helmet or salve it assumes you wear, the rest of the gear it assumes, the next three weapons and the assumptions.
  - It uses the items in your bank from the last time you opened it (remembered per account, across relogs), plus
    your inventory and what you wear. Until you open your bank once it says "Open your bank once so the plugin can
    see your gear."
  - The maths is the OSRS Wiki's: max hit and accuracy against the monster's defence level and defence bonus for the
    attack type, its Magic level and magic defence for spells, and light, standard or heavy ranged defence for the
    ammo. Weapon speed comes from the item stats.
  - Fixed assumptions: your real levels with a super combat potion, ranging potion or magic potion, and Piety,
    Rigour or Augury; your other gear is your best piece per slot for that style (the same ranking as the bank
    tab); you're on task. Melee uses accurate or aggressive, whichever does more; ranged uses rapid; powered staves
    cast their own spell on accurate; other staves cast the best standard elemental spell (strike to surge) your
    Magic level allows, Arceuus Demonbane spells (with Mark of Darkness and Purging staff bonuses) against demons,
    Ancient Magicks burst/blitz/barrage spells (single-target, with Virtus robe bonuses), or Magic Dart from a staff
    that casts it. No special attacks, set effects, void, or bolt effects.
  - Monster bonuses: demonbane (Arclight and Emberlight +70%, Darklight and Silverlight +60%, burning claws +5%,
    scorching bow +30%, Arceuus Demonbane spells with Mark of Darkness and Purging staff doubling), dragonbane (dragon hunter lance +20%, crossbow +30% accuracy and +25% damage, wand +75% and +40%),
    elemental magic gear (Twinflame staff 6t +10% standard acc/dmg + 40% second hit on Bolt/Blast/Wave, Smoke
    battlestaff / Mystic smoke staff +10% standard acc/dmg, Elemental amulet & Amulets of air/water/earth/fire +2 base
    max hit, Chaos gauntlets +3 Bolt base max hit, and Tome of fire/water/earth +10%),
    charged Wilderness weapons (+50% accuracy and damage on Wilderness trips), flat armour on melee and ranged hitsplats
    (including twin multi-hit weapons: Sulphur blades, Glacial temotli, Earthbound tecpatl, Torag's hammers, Dual
    macuahuitl, Scythe of Vitur; magic ignores flat armour), the keris against kalphites, the leaf-bladed battleaxe against turoth and kurask, silver and blisterwood or
    Ivandis weapons against vampyres, Twisted bow scaling, Tumeken's shadow, the scythe's extra hits on big
    monsters, the dual macuahuitl's split hit and Osmumten's fang's double accuracy roll, and the spell's elemental
    weakness. A slayer helmet or black mask and a salve amulet don't stack: the salve's bonus replaces the
    helmet's, so the plugin wears whichever does more.
  - Weapons that can't hurt the monster are left out: only leaf-bladed weapons, broad arrows and bolts and Magic
    Dart for turoth and kurask; only silver weapons or silver bolts for tier 2 vampyres; only blisterwood and
    Ivandis weapons for tier 3. If none of yours of a style can, the line says what can.
- **Task progress & history** shows under the kill count: kills per hour, about how long is left, slayer XP gained,
  superiors seen, and the value of what task monsters dropped. Completed tasks (up to the last 100 per account) are
  saved automatically: whenever you roll a task you've completed before, a personal average line appears right under
  live progress (`Your avg (4 tasks): 18 min · 24k XP/h · 610k GP`), and a collapsible **Task history** drawer at the
  bottom of the Slayer tab lists your recent completions and overall totals. Kills are counted from the task count
  going down, so any way of killing counts. Only time while logged in counts, and a gap of 5 minutes or more without a
  kill is left out of the rate. If the plugin started mid-task, the panel says which count it started from. Progress
  and history are saved per account, so they survive relogs. When you finish, the panel shows a summary such as "Task
  done: 140 Abyssal demons in 24 min, 2 superiors, 1.2M loot" until your next task.

**Preview any task:** type `::slayertask abyssal demons` to see a task in the panel as if you had it, for example
to plan ahead or to try the panel out. Add a master to see it the way they give it: `::slayertask lava dragons
krystilia`. A banner says it's a preview; click **Stop** or type `::slayertask off` to go back to your task. A
preview changes nothing in the game: your real task's route stays as it was, and its progress keeps counting
underneath. A route you start from a preview's place card ends when you stop or change the preview.

The task is read from the game and RuneLite's built-in Slayer plugin. Location data is bundled (see NOTICE.md),
so the panel makes no network requests.

## Development

```bash
./gradlew run     # launches RuneLite with the plugin loaded
./gradlew test
```

Regenerate the slayer location data with
`python3 tools/build_slayer_locations.py path/to/slayer-sensei/src/main/resources/slayer_areas.json`.
Use the Slayer Sensei commit pinned in `.github/workflows/build.yml`.

Every pull request and push to `main` runs the tests, and checks that the bundled slayer data still matches what
the generator makes from the pinned inputs.
