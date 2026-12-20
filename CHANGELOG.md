# Changelog

All notable changes to **Slayer Atlas** are documented in this file.

## [Unreleased]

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
