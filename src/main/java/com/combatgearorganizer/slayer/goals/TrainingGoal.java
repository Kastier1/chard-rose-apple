package com.combatgearorganizer.slayer.goals;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * What the player wants out of their slayer tasks. Each goal rates every task (see slayer_goals.json), and
 * {@link GoalAdvisor} turns that into a master to use, tasks to block and tasks to skip. Issue #35's goals (points,
 * XP, profit, target tasks) are meant to be added here as more ratings over the same master data.
 */
@Getter
@RequiredArgsConstructor
public enum TrainingGoal
{
	NONE("none", "None"),
	ICE_BARRAGE("iceBarrage", "Magic: Ice Barrage");

	private final String key;
	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
