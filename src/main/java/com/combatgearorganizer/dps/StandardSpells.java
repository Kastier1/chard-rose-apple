package com.combatgearorganizer.dps;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Value;

/**
 * Combat spells cast from spellbook staves, with levels and base max hits from the OSRS Wiki:
 * <ul>
 *   <li>Standard spellbook elemental spells (strike to surge) — within a tier, air, water and earth spells hit as hard
 *       as the highest one unlocked ("Maximum magic hit", base max damage note), so Wind Surge at 95 Magic hits 24
 *       like Fire Surge.</li>
 *   <li>Magic Dart (Standard spellbook, 50 Magic).</li>
 *   <li>Arceuus Demonbane spells (Inferior, Superior, Dark Demonbane) and Mark of Darkness (59 Magic).</li>
 *   <li>Ancient Magicks burst/blitz/barrage spells (single-target DPS).</li>
 * </ul>
 */
final class StandardSpells
{
	/** "Mark of Darkness": requires 59 Magic; boosts Demonbane spell accuracy (+20% -> +40%) and damage (+25%). */
	static final int MARK_OF_DARKNESS_LEVEL = 59;

	private StandardSpells()
	{
	}

	@Value
	static class Spell
	{
		String name;
		/** "air", "water", "earth" or "fire". */
		String element;
		int maxHit;
	}

	private static final String[] TIERS = {"Strike", "Bolt", "Blast", "Wave", "Surge"};
	private static final String[] SPELL_ELEMENTS = {"Wind", "Water", "Earth", "Fire"};
	private static final String[] ELEMENTS = {"air", "water", "earth", "fire"};
	/** [tier][element] Magic level needed. */
	private static final int[][] LEVELS = {
		{1, 5, 9, 13},
		{17, 23, 29, 35},
		{41, 47, 53, 59},
		{62, 65, 70, 75},
		{81, 85, 90, 95},
	};
	/** [tier][element] max hit of that spell. */
	private static final int[][] MAX_HITS = {
		{2, 4, 6, 8},
		{9, 10, 11, 12},
		{13, 14, 15, 16},
		{17, 18, 19, 20},
		{21, 22, 23, 24},
	};

	/** Every elemental spell this Magic level can cast, with the max hit it has at that level. */
	static List<Spell> castable(int magic)
	{
		List<Spell> out = new ArrayList<>();
		for (int t = 0; t < TIERS.length; t++)
		{
			int best = 0;
			for (int e = 0; e < ELEMENTS.length; e++)
			{
				if (magic >= LEVELS[t][e])
				{
					best = Math.max(best, MAX_HITS[t][e]);
				}
			}
			for (int e = 0; e < ELEMENTS.length; e++)
			{
				if (magic >= LEVELS[t][e])
				{
					out.add(new Spell(SPELL_ELEMENTS[e] + " " + TIERS[t], ELEMENTS[e], best));
				}
			}
		}
		return Collections.unmodifiableList(out);
	}

	/**
	 * Magic Dart ("Magic Dart", "Maximum magic hit"): floor(Magic / 10) + 10, or floor(Magic / 6) + 13 from a
	 * Slayer's staff (e) on a slayer task monster. Needs 50 Magic.
	 */
	static int magicDart(int magic, boolean enchantedOnTask)
	{
		if (magic < 50)
		{
			return 0;
		}
		return enchantedOnTask ? magic / 6 + 13 : magic / 10 + 10;
	}

	/**
	 * Highest Arceuus Demonbane spell this Magic level can cast ("Demonbane spells"): Dark Demonbane (82 Magic,
	 * base 30), Superior Demonbane (62 Magic, base 23), or Inferior Demonbane (44 Magic, base 16); null below 44.
	 */
	static Spell bestDemonbane(int magic)
	{
		if (magic >= 82)
		{
			return new Spell("Dark Demonbane", null, 30);
		}
		if (magic >= 62)
		{
			return new Spell("Superior Demonbane", null, 23);
		}
		if (magic >= 44)
		{
			return new Spell("Inferior Demonbane", null, 16);
		}
		return null;
	}

	/**
	 * Highest Ancient Magicks combat spell this Magic level can cast ("Ancient Magicks"): Ice Barrage (94, 30),
	 * Blood Barrage (92, 29), Smoke Barrage (86, 27), Ice Blitz (82, 26), Ice Burst (70, 22), or Blood Burst (68, 21).
	 */
	static Spell bestAncient(int magic)
	{
		if (magic >= 94)
		{
			return new Spell("Ice Barrage", null, 30);
		}
		if (magic >= 92)
		{
			return new Spell("Blood Barrage", null, 29);
		}
		if (magic >= 86)
		{
			return new Spell("Smoke Barrage", null, 27);
		}
		if (magic >= 82)
		{
			return new Spell("Ice Blitz", null, 26);
		}
		if (magic >= 70)
		{
			return new Spell("Ice Burst", null, 22);
		}
		if (magic >= 68)
		{
			return new Spell("Blood Burst", null, 21);
		}
		return null;
	}
}
