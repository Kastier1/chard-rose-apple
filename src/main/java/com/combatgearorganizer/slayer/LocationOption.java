package com.combatgearorganizer.slayer;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Value;

/**
 * One place the player can do their current task, ready to show in the panel.
 */
@Value
@AllArgsConstructor
public class LocationOption
{
	String key;
	String label;
	boolean recommended;
	/** True when every target is in the Wilderness. */
	boolean wilderness;
	/** True when some targets are in the Wilderness. */
	boolean touchesWilderness;
	String combat;
	String cannon;
	String note;
	/** Points to path to, as [x, y, plane]. Empty when the data has no map point for this place yet. */
	List<int[]> targets;
	/** Quests and skills the player still needs to get in. Empty when they can go. */
	List<String> missingRequirements;
	/** True for a place made from one monster's wiki spawns rather than the slayer location guide. */
	boolean fromWiki;
	/** True for a boss's lair. "Go to nearest" never picks one. */
	boolean bossLair;
	/** True for a caged/fenced spot where standard melee cannot reach the monsters. */
	boolean rangedMagicOnly;

	public LocationOption(String key, String label, boolean recommended, boolean wilderness, boolean touchesWilderness,
		String combat, String cannon, String note, List<int[]> targets, List<String> missingRequirements,
		boolean fromWiki, boolean bossLair)
	{
		this(key, label, recommended, wilderness, touchesWilderness, combat, cannon, note, targets, missingRequirements,
			fromWiki, bossLair, false);
	}

	public boolean isRoutable()
	{
		return !targets.isEmpty();
	}

	public boolean isAccessible()
	{
		return missingRequirements.isEmpty();
	}
}
