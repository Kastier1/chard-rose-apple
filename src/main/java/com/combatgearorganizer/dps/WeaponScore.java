package com.combatgearorganizer.dps;

import com.combatgearorganizer.GearSlot;
import com.combatgearorganizer.GearStyle;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Value;
import lombok.With;

/** One owned weapon's expected damage against a monster, and why. */
@Value
@AllArgsConstructor
public class WeaponScore
{
	GearStyle style;
	int itemId;
	String name;
	double dps;
	/** Max hit of one attack (the first hit for multi-hit weapons). */
	int maxHit;
	double hitChance;
	/** Ticks per attack, after the attack style. */
	int speed;
	/** How it attacks: "slash", "crush", "Rune arrow", "Fire Surge", "built-in spell"... */
	String using;
	/** Target-specific bonuses that apply: "demonbane", "dragonbane", "salve (ei)", "water weakness"... */
	List<String> effects;
	/** The slayer helmet, black mask or salve amulet worn with it, or null. */
	String slayerItem;
	/** The other items the score assumes are worn (not the weapon or ammo), head first as on the equipment screen. */
	@With
	List<String> gear;
	/** Full equipment map (all worn slots including weapon and ammo) that produced this score. */
	@With
	Map<GearSlot, GearPiece> slots;

	public WeaponScore(GearStyle style, int itemId, String name, double dps, int maxHit, double hitChance, int speed,
		String using, List<String> effects, String slayerItem, List<String> gear)
	{
		this(style, itemId, name, dps, maxHit, hitChance, speed, using, effects, slayerItem, gear,
			Collections.emptyMap());
	}
}
