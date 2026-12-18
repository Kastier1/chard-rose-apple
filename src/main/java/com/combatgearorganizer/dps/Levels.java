package com.combatgearorganizer.dps;

import lombok.Value;

/** The player's real (unboosted) combat levels. */
@Value
public class Levels
{
	public static final Levels MAXED = new Levels(99, 99, 99, 99, 99);

	int attack;
	int strength;
	int ranged;
	int magic;
	int prayer;

	/** Real levels, with 99 for any the client couldn't read (0 or less). Assumes 99 Prayer. */
	public static Levels of(int attack, int strength, int ranged, int magic)
	{
		return of(attack, strength, ranged, magic, 99);
	}

	/** Real levels, with 99 for any the client couldn't read (0 or less). */
	public static Levels of(int attack, int strength, int ranged, int magic, int prayer)
	{
		return new Levels(orMax(attack), orMax(strength), orMax(ranged), orMax(magic), orMax(prayer));
	}

	private static int orMax(int level)
	{
		return level > 0 ? level : 99;
	}
}
