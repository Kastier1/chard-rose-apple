package com.combatgearorganizer.slayer.goals;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/**
 * The player's levels, diaries, quests, Slayer points, streaks, Mortimer count, auto-detected block slots, real Slayer
 * reward unlocks and per-master block lists. Unknown values (logged out) count as met so the panel can still plan for
 * a maxed/quested account.
 */
@EqualsAndHashCode
public final class PlayerLevels
{
	/** Free toggle unlock on Krystilia (assumed ON when logged out so logged-out planning stays useful). */
	public static final String WILDY_MORE_SLAYER = "I Wildy More Slayer";
	/** Permanent 500-pt Fossil Island wyvern toggle (removes Fossil Island wyverns without using a block slot). */
	public static final String STOP_THE_WYVERN = "Stop the Wyvern";

	public static final PlayerLevels UNKNOWN = new PlayerLevels(Collections.emptyMap(), false, 0, -1, -1, -1, -1,
		false, Collections.emptySet(), Collections.emptySet(), false, Collections.emptySet(), Collections.emptyMap());

	private final Map<String, Integer> levels;
	@Getter
	private final boolean kourendElite;
	@Getter
	private final int mortimerTasks;
	/** Current Slayer points, or -1 when unknown. */
	@Getter
	private final int slayerPoints;
	/** Auto-detected block slots (min(6, QP / 50) + Elite Lumbridge), or -1 when unknown. */
	@Getter
	private final int autoBlockSlots;
	/** Completed normal Slayer task streak (SLAYER_TASKS_COMPLETED), or -1 when unknown. */
	@Getter
	private final int slayerStreak;
	/** Completed Wilderness Slayer task streak (SLAYER_WILDERNESS_TASKS_COMPLETED), or -1 when unknown. */
	@Getter
	private final int wildernessStreak;
	@Getter
	private final boolean questsKnown;
	private final Set<String> finishedQuests;
	private final Set<String> startedQuests;
	/** True when Slayer reward unlocks and per-master block lists were read from the logged-in client. */
	@Getter
	private final boolean unlocksKnown;
	private final Set<String> enabledUnlocks;
	/** Master id -> set of currently blocked taskIds (SLAYER_TARGET ids) read from per-master block varbits. */
	private final Map<Integer, Set<Integer>> blockedTaskIds;

	private PlayerLevels(Map<String, Integer> levels, boolean kourendElite, int mortimerTasks, int slayerPoints,
		int autoBlockSlots, int slayerStreak, int wildernessStreak, boolean questsKnown, Set<String> finishedQuests,
		Set<String> startedQuests, boolean unlocksKnown, Set<String> enabledUnlocks,
		Map<Integer, Set<Integer>> blockedTaskIds)
	{
		this.levels = levels;
		this.kourendElite = kourendElite;
		this.mortimerTasks = mortimerTasks;
		this.slayerPoints = slayerPoints;
		this.autoBlockSlots = autoBlockSlots;
		this.slayerStreak = slayerStreak;
		this.wildernessStreak = wildernessStreak;
		this.questsKnown = questsKnown;
		this.finishedQuests = finishedQuests;
		this.startedQuests = startedQuests;
		this.unlocksKnown = unlocksKnown;
		this.enabledUnlocks = enabledUnlocks;
		this.blockedTaskIds = blockedTaskIds;
	}

	public static PlayerLevels of(int slayer, int combat, int sailing, int defence, int magic, int firemaking)
	{
		return of(slayer, combat, sailing, defence, magic, firemaking, false, 0, -1, -1, -1, -1, false,
			Collections.emptySet(), Collections.emptySet(), false, Collections.emptySet(), Collections.emptyMap());
	}

	public static PlayerLevels of(int slayer, int combat, int sailing, int defence, int magic, int firemaking,
		boolean kourendElite, int mortimerTasks, int slayerPoints, int autoBlockSlots, boolean questsKnown,
		Set<String> finishedQuests, Set<String> startedQuests)
	{
		return of(slayer, combat, sailing, defence, magic, firemaking, kourendElite, mortimerTasks, slayerPoints,
			autoBlockSlots, -1, -1, questsKnown, finishedQuests, startedQuests, false, Collections.emptySet(),
			Collections.emptyMap());
	}

	public static PlayerLevels of(int slayer, int combat, int sailing, int defence, int magic, int firemaking,
		boolean kourendElite, int mortimerTasks, int slayerPoints, int autoBlockSlots, int slayerStreak,
		int wildernessStreak, boolean questsKnown, Set<String> finishedQuests, Set<String> startedQuests)
	{
		return of(slayer, combat, sailing, defence, magic, firemaking, kourendElite, mortimerTasks, slayerPoints,
			autoBlockSlots, slayerStreak, wildernessStreak, questsKnown, finishedQuests, startedQuests, false,
			Collections.emptySet(), Collections.emptyMap());
	}

	public static PlayerLevels of(int slayer, int combat, int sailing, int defence, int magic, int firemaking,
		boolean kourendElite, int mortimerTasks, int slayerPoints, int autoBlockSlots, int slayerStreak,
		int wildernessStreak, boolean questsKnown, Set<String> finishedQuests, Set<String> startedQuests,
		boolean unlocksKnown, Set<String> enabledUnlocks, Map<Integer, Set<Integer>> blockedTaskIds)
	{
		Map<String, Integer> m = new HashMap<>();
		m.put("slayer", slayer);
		m.put("combat", combat);
		m.put("sailing", sailing);
		m.put("defence", defence);
		m.put("magic", magic);
		m.put("firemaking", firemaking);
		Map<Integer, Set<Integer>> blocksCopy = new HashMap<>();
		if (blockedTaskIds != null)
		{
			for (Map.Entry<Integer, Set<Integer>> e : blockedTaskIds.entrySet())
			{
				blocksCopy.put(e.getKey(), Collections.unmodifiableSet(new HashSet<>(e.getValue())));
			}
		}
		return new PlayerLevels(
			Collections.unmodifiableMap(m),
			kourendElite,
			Math.max(0, mortimerTasks),
			slayerPoints,
			autoBlockSlots,
			slayerStreak,
			wildernessStreak,
			questsKnown,
			Collections.unmodifiableSet(new HashSet<>(finishedQuests)),
			Collections.unmodifiableSet(new HashSet<>(startedQuests)),
			unlocksKnown,
			Collections.unmodifiableSet(new HashSet<>(enabledUnlocks)),
			Collections.unmodifiableMap(blocksCopy));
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

	/** Whether a quest (by RuneLite Quest enum name) is finished; true when quests aren't known (logged out). */
	public boolean isQuestFinished(String questEnum)
	{
		return !questsKnown || finishedQuests.contains(questEnum);
	}

	/** Whether a quest is started or finished; true when quests aren't known (logged out). */
	public boolean isQuestStarted(String questEnum)
	{
		return !questsKnown || startedQuests.contains(questEnum) || finishedQuests.contains(questEnum);
	}

	/**
	 * Whether a Slayer reward unlock is enabled. When logged out ({@code !unlocksKnown}), paid unlocks default to
	 * false while the free "I Wildy More Slayer" toggle defaults to true so logged-out Krystilia planning stays useful.
	 */
	public boolean hasUnlock(String unlock)
	{
		if (!unlocksKnown)
		{
			return WILDY_MORE_SLAYER.equals(unlock);
		}
		return enabledUnlocks.contains(unlock);
	}

	/** Whether "Stop the Wyvern" is toggled on (removes Fossil Island wyverns without using a block slot). */
	public boolean isStopTheWyvern()
	{
		return unlocksKnown && enabledUnlocks.contains(STOP_THE_WYVERN);
	}

	/** Currently blocked taskIds (SLAYER_TARGET ids) for {@code masterId}, or empty when unknown or none blocked. */
	public Set<Integer> blockedTasksFor(int masterId)
	{
		return blockedTaskIds.getOrDefault(masterId, Collections.emptySet());
	}

	/** Auto-detected block slots from Quest Points (1 per 50 up to 6) + Elite Lumbridge & Draynor Diary (+1 = 7 max). */
	public static int blockSlotsFor(int questPoints, boolean lumbridgeElite)
	{
		int fromQp = Math.max(0, Math.min(6, questPoints / 50));
		return fromQp + (lumbridgeElite ? 1 : 0);
	}
}
