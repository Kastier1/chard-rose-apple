# Changelog

All notable changes to **Slayer Atlas** are documented in this file.

## [Unreleased]

## [1.2.4] - 2026-12-31

### Added
- **Twinflame staff, Elemental amulets, Chaos gauntlets & Smoke battlestaff in Magic DPS** ([`#59`](https://github.com/Kastier1/chard-rose-apple/pull/59)):
  - **Twinflame staff**: 6-tick Standard cast speed, `+10%` Standard spellbook accuracy & damage, and exact twin-cast second hit (`floor(40% × first hit)`) on Bolt, Blast, and Wave spells.
  - **Elemental amulet** (`+2` base max hit to all Standard elemental spells) and single-element amulets (**Amulet of air / water / earth / fire**, `+2` to matching element), applied before `% magic damage`, Slayer helm, and elemental weakness so it scales with all of them, and automatically compared against Occult necklace in *Recommended*.
  - **Chaos gauntlets** (`+3` base max hit on Bolt spells), **Smoke battlestaff** / **Mystic smoke staff** (`+10%` Standard accuracy & damage), and matching **Tome of fire / water / earth** comparison in *Recommended*.

## [1.2.3] - 2026-12-31

### Added
- **DPS accuracy pack** ([`#57`](https://github.com/Kastier1/chard-rose-apple/pull/57)):
  - **Charged Wilderness weapons**: applies the `+50%` accuracy and damage bonus for `Viggora's`/`Ursine chainmace`, `Craw's`/`Webweaver bow`, and `Thammaron's`/`Accursed sceptre` (powered and autocast `(a)`) on Wilderness-only trips (Krystilia tasks, Revenants, Wilderness bosses) in both the Slayer tab and Loadout tab.
  - **Flat armour & twin multi-hit weapons**: bundled OSRS Wiki `flat_armour` stats for 28 Slayer monsters (Sulphur/Frost/Earthen Nagua `-4`, Amoxliatl `-2`, Gargoyles `-2`, Shades `-3`, Drakes `+2`/`+3`, Wyrms `+1`/`+2`, etc.), applied to every melee and ranged hitsplat (ignored by magic per OSRS rules), plus twin multi-hit modeling for `Sulphur blades`, `Glacial temotli`, `Earthbound tecpatl`, and `Torag's hammers`.
  - **Ancient Magicks & Virtus robes**: evaluates Burst/Blitz/Barrage single-target casts on non-powered staves (5 ticks, including with Harmonised nightmare staff) with Virtus robes' `+3%` per piece Ancient Magicks damage bonus.

## [1.2.2] - 2026-12-24

### Added
- **Mandatory Slayer items in `Carry` & `Tag task gear`** ([`#55`](https://github.com/Kastier1/chard-rose-apple/pull/55)): surfaces required Slayer finishers, tools, and protective gear (Rock hammer / Granite hammer, Ice coolers on desert lizards only, Bag of salt, charged Fungicide spray, Fishing explosive, Slayer bell, Crystal chime, Lit bug lantern, Mirror shield / V's shield, Witchwood icon, Slayer gloves, Insulated boots, Karuulm Boots of stone / brimstone / granite boots with Elite Kourend Diary awareness, plus Nose peg / Earmuffs / Facemask / Spiny helmet automatically ticked by any Slayer helmet) with an orange `N required missing` indicator and automatic inclusion (deduplicated against worn/recommended gear) in the 1-click `slayer-task` Bank Tag tab.

## [1.2.1] - 2026-12-23

### Added
- **Arceuus Demonbane spells & Purging staff in Magic DPS** ([`#52`](https://github.com/Kastier1/chard-rose-apple/pull/52)): ranks Inferior, Superior, and Dark Demonbane (with Mark of Darkness at 59+ Magic and Purging staff doubling) against demonic targets in both the Slayer tab's *Best with what you have* and the **Loadout** tab.

### Fixed
- **Conflicting elemental weakness percentages in `Bring` drawer** ([`#53`](https://github.com/Kastier1/chard-rose-apple/pull/53)): stripped task-wide elemental spell weakness clauses from `Bring` notes when a monster variant is selected (matching `Weakness`), so variants like Choke devils (25% air) and Greater demons / Tormented Demons never contradict their own `Weak to` row.
- **Tormented Demon & multi-style variant combat info** ([`#51`](https://github.com/Kastier1/chard-rose-apple/pull/51)): expanded wiki `attack_style: ['All']` so Tormented Demons display melee, ranged, and magic in `Hits with` and `They attack with`, updated `Attack` chips for Tormented Demons and Demonic gorillas instead of inheriting Greater/Black demons' barrage/single-style notes, and hid single-style `Pray` advice for dynamic prayer-switching variants (Tormented Demons, Demonic gorillas, Tortured gorillas, and Revenants).

## [1.2.0] - 2026-12-21

### Added
- **Goal-aware `Go to recommended` & live Slayer/quest gating** ([`#42`](https://github.com/Kastier1/chard-rose-apple/pull/42)):
  - `Go to recommended` and default monster selection now respect your active training goal (e.g., cannonable spots like Feral Vampyres for Slayer Points; multi-combat spots for Burst/Barrage) and skip variants whose requirements you don't meet yet.
  - Filters locked Slayer masters out of `Plan for` by default when logged in, with a **Show locked masters** toggle.
  - Gates variant-dependent Money Making / Bossing tasks by quest and Slayer level (`Dragon Slayer II`, `Monkey Madness II`, `While Guthix Sleeps`, `Sins of the Father`, `The Fremennik Exiles`, `91 Slayer`) and surfaces them under **Can't get yet** when unmet.
  - Dims locked monster variants in the Slayer tab table with a `Locked: needs ...` tooltip.
- **Smart Slayer bracelets in Carry suggestions** ([`#43`](https://github.com/Kastier1/chard-rose-apple/pull/43)): suggests **Bracelet of slaughter** for top `DO` tasks and Hunt targets, or **Expeditious bracelet** for `Slayer Points` and quick-filler (`FINE`) tasks, with automatic inventory/worn ticks.
- **One-click `Tag task gear` Bank Tag tab** ([`#44`](https://github.com/Kastier1/chard-rose-apple/pull/44)): populates a dedicated `slayer-task` Bank Tag tab from the **Loadout** tab with your recommended 11-slot combat gear on the top row(s) and your owned Carry items on the row below, sets the tab icon to the recommended weapon, saves an 8-column layout, and opens the tab when your bank is open.
- **Persistent Slayer task history & personal averages** ([`#45`](https://github.com/Kastier1/chard-rose-apple/pull/45)): stores your last 100 completed Slayer tasks per account (`RSProfile`), displays a personal average line under live progress on repeat tasks (`Your avg (4 tasks): 18 min · 24k XP/h · 610k GP`), and adds a collapsible **Task history** drawer to the Slayer tab.
- **Slayer Points shopping calculator** ([`#46`](https://github.com/Kastier1/chard-rose-apple/pull/46)): totals remaining un-set blocks + any missing target unlock cost against your live Slayer points in the **Goal** tab, showing either `ready!` or how many points and ~Mazchna/Turael tasks you still need.

### Changed
- **Repo & docs cleanup** ([`#47`](https://github.com/Kastier1/chard-rose-apple/pull/47)): removed obsolete pre-release docs, renamed Gradle `rootProject.name` to `slayer-atlas`, added verified Gradle 8.10 wrapper SHA-256 checksum, and refreshed `README.md` with v1.2 screenshots and documentation.

### Fixed
- **Variant-specific `Bring` drawer**: selecting a specific monster variant (e.g., *Sulphur Lizard* or *Grimy Lizard* without ice coolers, *Feral Vampyre* without a flail, *Baby dragons* without dragonfire protection, *Lizardman shaman*, *Demonic gorilla*, *Tormented Demon*, *Rune/Adamant dragons*, *Warped Tortoise* vs *Warped Terrorbird*) now shows that variant's own item/gear requirements instead of generic task-wide text.
- **Unreachable Shortest Path dungeon routes**: replaced unwalkable solid-object entrance tiles with walkable inside-dungeon spawn points (`Skeletons` in Catacombs of Kourend, bottom-floor Karuulm Slayer Dungeon tasks, Iorwerth Dungeon, Charred Dungeon, Uzer Mastaba) and exact walkable transport tiles (Mount Karuulm elevator, Baxtorian Falls whirlpool, Isle of Souls Dungeon, Waterbirth Island Dungeon, Kalphite Cave, Western Gryphon Dungeon, Callisto's Den, Web Chasm) so Shortest Path routes cleanly instead of reporting "Destination could not be reached".

## [1.1.0] - 2026-12-20

### Added
- **Loadout tab** replacing the dedicated Combat tab ([`58bd2d9`](https://github.com/Kastier1/chard-rose-apple/commit/58bd2d9)):
  - Live **Equipped now** 11-slot OSRS equipment grid (including Dizana's quiver ammo) with live DPS, max hit, accuracy %, attack speed, approximate time-to-kill, active bonuses, and mandatory Slayer gear warnings.
  - **Potions** and **Prayer** checkboxes to compare boosted vs AFK unboosted DPS.
  - **Pin to compare** button to snapshot your currently worn gear and compare DPS live as you swap setups at the bank.
  - **Recommended (your gear)** 11-slot equipment grid across **Best**, **Melee**, **Ranged**, and **Magic**, outlining already-equipped slots in green and pieces to swap in from your bank in orange.
  - **Bank tab organizer** tucked into a collapsible drawer at the bottom of the Loadout tab (collapsed by default; all tag & layout settings also live in the plugin settings).
- **Hunt Specific Task** training goal ([`bc6ff21`](https://github.com/Kastier1/chard-rose-apple/commit/bc6ff21), [`#39`](https://github.com/Kastier1/chard-rose-apple/pull/39)):
  - Instant search bar to filter and pick any assignable Slayer task (e.g., *Lizardmen*, *Hydras*, *Basilisks*).
  - Ranks masters that assign your target by exact roll chance, generates an optimal block list, surfaces required Slayer reward unlocks (such as *Reptile got ripped* or *Basilocked*), and shows live Do / Quick filler / Skip / Block / Switch master verdicts on the Slayer tab.
  - **Do fast tasks for points** toggle (on by default) mixes in quick Slayer Points filler tasks so you sustain points and keep your streak, or uncheck for pure target-only / Turael-skipping mode.
- **High Alchemy** Carry suggestion ([`bc6ff21`](https://github.com/Kastier1/chard-rose-apple/commit/bc6ff21)): suggests bringing alchs when a monster frequently drops high-alch gear (2,000+ GP HA, >= 1/15 kills) and ticks automatically for Nature runes in your inventory or Rune pouch / Divine rune pouch, Explorer's ring 4, or a charged Bryophyta's staff.
- **Heavy bonesack** Carry suggestion ([`0c99922`](https://github.com/Kastier1/chard-rose-apple/commit/0c99922)): suggests the Heavy bonesack (closed or open, inventory or cape slot) for monsters that always drop valuable bones (dragons, wyverns, Dagannoth Kings, Vorkath, Hydras, Wyrms, Drakes, Frost/Lava dragons).
- **Live Slayer reward unlocks & per-master block lists** in the Goal tab ([`0371af7`](https://github.com/Kastier1/chard-rose-apple/commit/0371af7)): reads all Slayer task unlocks (including *I Wildy More Slayer* and *Stop the Wyvern*) and each master's real block slots, marks already-set blocks `set`, compares current vs planned odds, and flags good tasks to **Unblock for this goal**.
- **Persisted Slayer master selection per goal** ([`e4d275e`](https://github.com/Kastier1/chard-rose-apple/commit/e4d275e)): remembers which master you selected under *Plan for* for each training goal across goal switches, relogs, and client restarts.
- Added **CHANGELOG.md** ([`#38`](https://github.com/Kastier1/chard-rose-apple/pull/38)).

### Changed
- **Collapsible `Found at` drawer** ([`#40`](https://github.com/Kastier1/chard-rose-apple/pull/40)): collapses long location lists (4+ places or > 80 characters, such as Wolves) into a 1-line clickable drawer (`Found at  13 places (...)`) so **Go to recommended** and **Go to nearest** stay in view.
- Upgraded **Profit / Bossing** to **Money Making / Bossing** ([`bc6ff21`](https://github.com/Kastier1/chard-rose-apple/commit/bc6ff21)): added `Metal dragons` (Rune/Adamant dragons) and `Warped creatures`, plus expanded steady GP/alch notes and Nieve mid-level guidance.

## [1.0.0] - 2026-12-20

Initial official release on the RuneLite Plugin Hub ([`runelite/plugin-hub#22677`](https://github.com/runelite/plugin-hub/pull/22677)).

### Added
- **Training Goal tab** ([`#37`](https://github.com/Kastier1/chard-rose-apple/pull/37)):
  - Goal advisor for *Magic: Burst / Barrage*, *Fast Slayer XP*, *Slayer Points*, and *Profit / Bossing* with per-master task weights, exact Mortimer 2/3-choice and Konar location math, 7 block slots (auto-detected from Quest Points + Elite Lumbridge Diary), live Slayer points, quest/diary checks, and **Slayer** tab Do / Skip / Block verdicts.
  - **Mazchna & Turael point boosting** guidance with live streak milestone callouts (10th / 50th / 100th / 250th / 1000th tasks and Elite Kourend Diary bonus).
- **Slayer task panel polish, DPS ranking & By Set bank layout** ([`#23`](https://github.com/Kastier1/chard-rose-apple/pull/23)):
  - **Best with what you have** owned-gear DPS ranking (bank + inventory + worn) using OSRS Wiki combat math (Slayer helmet/Salve, demonbane/dragonbane/vampyrebane/keris/leaf-bladed, Crystal armour, Twisted bow, Tumeken's shadow, Fang, Scythe, Dual macuahuitl, Eclipse atlatl, elemental weaknesses).
  - **Carry** suggestions (dragonfire & wyvern icy breath protection, Bonecrusher, Ash sanctifier, Ectoplasmator, Herb sack, Seed box, Gem bag, Soul bearer, Looting bag).
  - Boss variants & lairs, live task progress tracker (kills/hr, XP/hr, superiors, GE/HA loot value), per-account panel memory, Shortest Path integration, and **By set** bank tag layout.
- **Go to recommended** routing button alongside **Go to nearest** and caged-spot filtering ([`0ff936e`](https://github.com/Kastier1/chard-rose-apple/commit/0ff936e), [`87e9c19`](https://github.com/Kastier1/chard-rose-apple/commit/87e9c19)).
- Renamed plugin to **Slayer Atlas** with custom Plugin Hub icon, sidebar icon, and README screenshots ([`595b173`](https://github.com/Kastier1/chard-rose-apple/commit/595b173), [`7946b7c`](https://github.com/Kastier1/chard-rose-apple/commit/7946b7c), [`0abf8b8`](https://github.com/Kastier1/chard-rose-apple/commit/0abf8b8)).
- **Slayer monster variants, drops, and Collection Log tracking** ([`#2`](https://github.com/Kastier1/chard-rose-apple/pull/2)).
- Initial combat gear Bank Tags organizer (`By style` and `By slot` layouts, `::gearsort`, `::gearadd`, Auto layout) and review fixes ([`#1`](https://github.com/Kastier1/chard-rose-apple/pull/1)).
