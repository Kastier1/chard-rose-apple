package com.combatgearorganizer.slayer.goals;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import lombok.EqualsAndHashCode;

/**
 * The levels a task or master can need: "slayer", "combat", "sailing", "defence", "magic", "firemaking". Unknown
 * levels (logged out) count as met, so the advice then assumes the player can get every task.
 */
@EqualsAndHashCode
public final class PlayerLevels
{
	public static final PlayerLevels UNKNOWN = new PlayerLevels(Collections.emptyMap());

	private final Map<String, Integer> levels;

	private PlayerLevels(Map<String, Integer> levels)
	{
		this.levels = levels;
	}

	public static PlayerLevels of(int slayer, int combat, int sailing, int defence, int magic, int firemaking)
	{
		Map<String, Integer> m = new HashMap<>();
		m.put("slayer", slayer);
		m.put("combat", combat);
		m.put("sailing", sailing);
		m.put("defence", defence);
		m.put("magic", magic);
		m.put("firemaking", firemaking);
		return new PlayerLevels(Collections.unmodifiableMap(m));
	}

	public boolean isKnown()
	{
		return !levels.isEmpty();
	}

	/** The player's level in {@code skill}, or -1 when unknown. */
	public int get(String skill)
	{
		Integer l = levels.get(skill);
		return l == null ? -1 : l;
	}

	/** Whether the player has {@code needed} in {@code skill}; true when the level is unknown or nothing is needed. */
	public boolean has(String skill, int needed)
	{
		int l = get(skill);
		return needed <= 0 || l < 0 || l >= needed;
	}
}
