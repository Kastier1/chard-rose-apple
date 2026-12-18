package com.combatgearorganizer.slayer.goals;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * What the player wants out of their slayer tasks. Each goal rates every task (see slayer_goals.json), and
 * {@link GoalAdvisor} turns that into a master to use, tasks to block and tasks to skip.
 */
@Getter
@RequiredArgsConstructor
public enum TrainingGoal
{
	NONE("none", "None"),
	ICE_BARRAGE("iceBarrage", "Magic: Burst / Barrage"),
	SLAYER_XP("slayerXp", "Fast Slayer XP"),
	SLAYER_POINTS("slayerPoints", "Slayer Points"),
	PROFIT("profit", "Profit / Bossing");

	private final String key;
	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
