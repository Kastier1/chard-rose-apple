package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.slayer.SlayerMasters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Value;

/**
 * Turns a training goal into advice: for each slayer master, how likely an assignment is a task worth doing for the
 * goal once the worst tasks are blocked, which to block, which to do and which to skip, and what the skips cost in
 * points. Pure logic, no client calls.
 *
 * <p>The model: a master picks a task from those the player can get, with chance weight / total weight (wiki "Task
 * weight"). Blocked tasks leave the pool. Every task the goal doesn't rate is skipped (plus bad Konar locations for
 * partial-share tasks), so blocking the tasks with the highest skip weight raises the chance most. Konar picks a place
 * equally likely, so a task counts only for the share of its places that suit the goal. Mortimer offers 2 (or 3 after
 * 50 tasks) distinct tasks without replacement. 99 Slayer bypasses master combat requirements. Konar earns 20 base
 * points with the Elite Kourend &amp; Kebos Diary.
 */
public final class GoalAdvisor
{
	/** Default block slots when logged out and config is set to automatic (0). */
	public static final int DEFAULT_LOGGED_OUT_SLOTS = 6;
	/** Konar's base points with the Elite Kourend & Draynor/Kebos Diary (up from 18). */
	static final int KONAR_ELITE_POINTS = 20;
	/** Mortimer tasks needed to unlock his 3rd task choice. */
	static final int MORTIMER_THREE_CHOICES_TASKS = 50;
	/** SLAYER_TARGET id for Fossil Island wyverns (removed by "Stop the Wyvern"). */
	static final int FOSSIL_ISLAND_WYVERNS_TASK_ID = 106;
	/** Default task pre-selected when switching to Hunt Specific Task. */
	public static final String DEFAULT_HUNT_TASK = "Lizardmen";

	public enum Rating
	{
		BEST, GOOD, OK, SKIP;

		static Rating of(String s)
		{
			if (s == null)
			{
				return SKIP;
			}
			switch (s.toLowerCase(Locale.ROOT))
			{
				case "best":
					return BEST;
				case "good":
					return GOOD;
				case "ok":
					return OK;
				default:
					return SKIP;
			}
		}

		/** Worth doing for the goal (best, good or ok). */
		public boolean isDo()
		{
			return this != SKIP;
		}
	}

	/** One task in a master's pool, with its chance per assignment after the plan's blocks. */
	@Value
	public static class TaskOdds
	{
		String task;
		int taskId;
		int weight;
		/** Chance per assignment, 0..1; for a blocked task, the chance it had before the blocks. */
		double chance;
		Rating rating;
		/** The goal's XP an hour for it ("100k"), or null. */
		String xpHour;
		/** Why it's rated so, or null. */
		String note;
		/** Share of assignments of it that suit the goal: below 1 when Konar can send you somewhere that doesn't. */
		double share;
	}

	/** A task the player can't be given yet, and why. */
	@Value
	public static class LeftOut
	{
		String task;
		String why;
		Rating rating;
		/** It needs a Slayer reward unlock (not a level or quest). */
		boolean unlock;
	}

	@Value
	public static class MasterPlan
	{
		GoalData.Master master;
		/** False when the player lacks the master's own requirements. */
		boolean usable;
		/** Why it isn't usable, or null. */
		String whyNot;
		/** Effective base points per task (20 for Konar with Elite Kourend Diary). */
		int basePoints;
		/** Effective task choices offered (1, or 2/3 for Mortimer). */
		int choices;
		/** Chance an assignment (or one of Mortimer's choices) is a task to do, after the blocks. */
		double doChance;
		/** As {@link #doChance}, counting only best and good tasks. */
		double idealChance;
		/** Chance before any blocks, to show what blocking gains. */
		double doChanceNoBlocks;
		/** True when live unlocks and per-master block lists were read from the logged-in client. */
		boolean liveBlocksKnown;
		/** Currently blocked taskIds at this master (empty when logged out or none set). */
		Set<Integer> currentBlockedIds;
		/** How many of {@link #blocks} are already blocked at this master. */
		int matchedBlocks;
		/** Chance an assignment suits the goal with the player's current block list right now. */
		double currentDoChance;
		/** Good tasks for this goal that are currently blocked at this master and should be unblocked. */
		List<TaskOdds> blockedDoTasks;
		/** Tasks to block, highest skip weight first. */
		List<TaskOdds> blocks;
		/** Tasks to do, best rating first, then most likely. */
		List<TaskOdds> doTasks;
		/** Tasks left to skip after the blocks, most likely first. */
		List<TaskOdds> skips;
		List<LeftOut> leftOut;
		/** Skips expected for each task done. */
		double skipsPerTask;
		/**
		 * Points gained per task done, streak bonuses averaged in, less the expected skips' cost. Null when no task
		 * suits the goal. Mortimer's base points are 0: his come from task modifiers, which this leaves out.
		 */
		Double netPoints;
		/** The goal's note for this master, or null. */
		String note;
		/**
		 * When hunting a specific task that requires a Slayer reward unlock (or toggling off Stop the Wyvern) that
		 * isn't currently enabled, names that unlock; null otherwise. The plan still models the odds assuming it is
		 * unlocked so the player can compare masters and see the right block list.
		 */
		String targetUnlockNeeded;
	}

	/** What to do with the current task. */
	@Value
	public static class Verdict
	{
		public enum Kind
		{
			DO, FINE, SKIP, BLOCK
		}

		Kind kind;
		String text;
		String tooltip;
	}

	/** Live streak-aware point boosting advice (wiki "Slayer reward point#Point boosting" & "#Mazchna boosting"). */
	@Value
	public static class BoostingCallout
	{
		String text;
		String tooltip;
		boolean milestone;
		boolean warning;
	}

	private final GoalData data;

	public GoalAdvisor(GoalData data)
	{
		this.data = data;
	}

	public GoalData getData()
	{
		return data;
	}

	/**
	 * Effective block slot budget: {@code configuredSlots} when positive; otherwise the player's auto-detected slots
	 * from QP + Elite Lumbridge Diary when logged in, or {@link #DEFAULT_LOGGED_OUT_SLOTS} when logged out.
	 */
	public static int effectiveBlockSlots(int configuredSlots, PlayerLevels levels)
	{
		if (configuredSlots > 0)
		{
			return configuredSlots;
		}
		return levels.getAutoBlockSlots() >= 0 ? levels.getAutoBlockSlots() : DEFAULT_LOGGED_OUT_SLOTS;
	}

	/**
	 * Plans for every master, best first: those the player can use, by points left per task done after paying for
	 * the skips, then by the chance a task suits.
	 */
	public List<MasterPlan> plans(TrainingGoal goal, PlayerLevels levels, int blockSlots)
	{
		return plans(goal, null, true, levels, blockSlots);
	}

	public List<MasterPlan> plans(TrainingGoal goal, String targetTask, PlayerLevels levels, int blockSlots)
	{
		return plans(goal, targetTask, true, levels, blockSlots);
	}

	/**
	 * Plans for every relevant master, best first. For {@link TrainingGoal#HUNT_TASK}, only masters that assign
	 * {@code targetTask} are included, ranked by highest chance of rolling that target task ({@code idealChance}),
	 * with ready masters before masters needing an unlock when live unlocks are known.
	 *
	 * @param sustainPoints for {@link TrainingGoal#HUNT_TASK}: when true, fast point-earning tasks are rated OK as
	 *                      quick fillers to sustain Slayer points; when false, everything except the target is skipped.
	 */
	public List<MasterPlan> plans(TrainingGoal goal, String targetTask, boolean sustainPoints, PlayerLevels levels,
		int blockSlots)
	{
		List<MasterPlan> out = new ArrayList<>();
		String huntTarget = goal == TrainingGoal.HUNT_TASK ? normalizeTarget(targetTask) : null;
		GoalData.Goal g = resolveGoal(goal, huntTarget, sustainPoints);
		if (g == null)
		{
			return out;
		}
		for (GoalData.Master m : data.getMasters())
		{
			if (huntTarget != null && !assignsTask(m, huntTarget))
			{
				continue;
			}
			out.add(plan(g, m, levels, blockSlots, huntTarget));
		}
		if (huntTarget != null)
		{
			boolean liveUnlocks = levels.isUnlocksKnown();
			out.sort(Comparator.comparing((MasterPlan p) -> !p.isUsable())
				.thenComparing(p -> p.getIdealChance() <= 0)
				.thenComparing(p -> liveUnlocks && p.getTargetUnlockNeeded() != null)
				.thenComparing(Comparator.comparingDouble(MasterPlan::getIdealChance).reversed())
				.thenComparing(Comparator.comparingDouble((MasterPlan p) -> p.getNetPoints() == null
					? Double.NEGATIVE_INFINITY : p.getNetPoints()).reversed()));
		}
		else
		{
			out.sort(Comparator.comparing((MasterPlan p) -> !p.isUsable())
				.thenComparing(p -> p.getNetPoints() == null)
				.thenComparing(Comparator.comparingDouble((MasterPlan p) -> p.getNetPoints() == null ? 0 : p.getNetPoints())
					.reversed())
				.thenComparing(Comparator.comparingDouble(MasterPlan::getDoChance).reversed()));
		}
		return out;
	}

	public MasterPlan plan(TrainingGoal goal, int masterId, PlayerLevels levels, int blockSlots)
	{
		return plan(goal, null, true, masterId, levels, blockSlots);
	}

	public MasterPlan plan(TrainingGoal goal, String targetTask, int masterId, PlayerLevels levels, int blockSlots)
	{
		return plan(goal, targetTask, true, masterId, levels, blockSlots);
	}

	public MasterPlan plan(TrainingGoal goal, String targetTask, boolean sustainPoints, int masterId,
		PlayerLevels levels, int blockSlots)
	{
		String huntTarget = goal == TrainingGoal.HUNT_TASK ? normalizeTarget(targetTask) : null;
		GoalData.Goal g = resolveGoal(goal, huntTarget, sustainPoints);
		GoalData.Master m = data.master(masterId);
		return g == null || m == null ? null : plan(g, m, levels, blockSlots, huntTarget);
	}

	/**
	 * What to do with the task {@code taskId} (or {@code taskName} when the id is 0 or unknown) from master
	 * {@code masterId}. Null when there's no goal, or the master or task isn't in the data.
	 */
	public Verdict verdict(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
		String taskName)
	{
		return verdict(goal, null, true, levels, blockSlots, masterId, taskId, taskName, null);
	}

	/** As above; {@code konarArea} is where Konar sent the player, or null. */
	public Verdict verdict(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
		String taskName, String konarArea)
	{
		return verdict(goal, null, true, levels, blockSlots, masterId, taskId, taskName, konarArea);
	}

	/** As above; {@code targetTask} is the hunted task when {@code goal == TrainingGoal.HUNT_TASK}, or null. */
	public Verdict verdict(TrainingGoal goal, String targetTask, PlayerLevels levels, int blockSlots, int masterId,
		int taskId, String taskName, String konarArea)
	{
		return verdict(goal, targetTask, true, levels, blockSlots, masterId, taskId, taskName, konarArea);
	}

	/** As above, with {@code sustainPoints} controlling whether quick filler tasks count as FINE while hunting. */
	public Verdict verdict(TrainingGoal goal, String targetTask, boolean sustainPoints, PlayerLevels levels,
		int blockSlots, int masterId, int taskId, String taskName, String konarArea)
	{
		String huntTarget = goal == TrainingGoal.HUNT_TASK ? normalizeTarget(targetTask) : null;
		GoalData.Goal resolved = resolveGoal(goal, huntTarget, sustainPoints);
		MasterPlan plan = plan(goal, huntTarget, sustainPoints, masterId, levels, blockSlots);
		if (plan == null || resolved == null)
		{
			return null;
		}
		GoalData.Master m = plan.getMaster();
		String label = huntTarget != null ? "Hunt " + huntTarget : goal.getLabel().replaceFirst("^[^:]*: ", "");
		if (huntTarget != null && !assignsTask(m, huntTarget))
		{
			List<MasterPlan> alternatives = plans(goal, huntTarget, sustainPoints, levels, blockSlots);
			String tryMasters = alternatives.stream().limit(3).map(p -> p.getMaster().getMaster())
				.collect(Collectors.joining(", "));
			String tip = m.getMaster() + " doesn't assign " + huntTarget + "."
				+ (tryMasters.isEmpty() ? "" : " Try " + tryMasters + ".");
			return new Verdict(Verdict.Kind.SKIP, label + ": switch master", tip);
		}
		GoalData.Task task = find(m, taskId, taskName);
		if (task == null)
		{
			return null;
		}
		GoalData.Rated rated = rated(resolved, m, task.getTask());
		String missingRated = missingRated(rated, levels);
		Rating rating = missingRated != null ? Rating.SKIP : Rating.of(rated == null ? null : rated.getRating());
		String note = rated == null ? null : rated.getNote();
		String xp = rated == null || rated.getXpHour() == null ? "" : " (" + rated.getXpHour() + " XP/h)";
		String ptsNote = levels.getSlayerPoints() >= 0
			? " You have " + levels.getSlayerPoints() + " Slayer points." : "";
		GoalData.KonarPlaces places = rated == null || m.getId() != SlayerMasters.KONAR ? null : rated.getKonarPlaces();
		if (places != null && konarArea != null && !konarArea.isEmpty() && !places.isGood(konarArea))
		{
			return new Verdict(Verdict.Kind.SKIP, label + ": skip (" + m.getSkipCost() + " pts)",
				konarArea + " is not a barrage place for this task. Good Konar places: "
					+ String.join(", ", places.getGood()) + "." + ptsNote);
		}
		boolean block = plan.getBlocks().stream().anyMatch(b -> b.getTask().equals(task.getTask()));
		String notTarget = huntTarget != null ? "Not " + huntTarget + ". " : "Not " + article(label) + " task. ";
		if (block)
		{
			String skip = "skip (" + m.getSkipCost() + " pts)";
			String tip = (rating.isDo() ? "Most places for this task are skips. " : notTarget)
				+ "Worth blocking at " + m.getMaster() + " (" + m.getBlockCost() + " points) if you have a slot."
				+ ptsNote;
			return new Verdict(Verdict.Kind.BLOCK, label + ": " + skip + ", or block", tip);
		}
		switch (rating)
		{
			case BEST:
			case GOOD:
				return new Verdict(Verdict.Kind.DO, label + ": do it" + xp, note);
			case OK:
				if (huntTarget != null)
				{
					return new Verdict(Verdict.Kind.FINE, label + ": quick filler", note);
				}
				return new Verdict(Verdict.Kind.FINE, label + ": fine, not ideal" + xp, note);
			default:
				String skip = "skip (" + m.getSkipCost() + " pts)";
				return new Verdict(Verdict.Kind.SKIP, label + ": " + skip,
					notTarget.trim() + ptsNote);
		}
	}

	/** Normalizes a hunt target task name to a valid assignable task (falling back to {@link #DEFAULT_HUNT_TASK}). */
	public String normalizeTarget(String targetTask)
	{
		if (targetTask != null && !targetTask.trim().isEmpty())
		{
			String trimmed = targetTask.trim();
			for (String name : data.allTaskNames())
			{
				if (name.equalsIgnoreCase(trimmed))
				{
					return name;
				}
			}
		}
		for (String name : data.allTaskNames())
		{
			if (name.equalsIgnoreCase(DEFAULT_HUNT_TASK))
			{
				return name;
			}
		}
		List<String> all = data.allTaskNames();
		return all.isEmpty() ? DEFAULT_HUNT_TASK : all.get(0);
	}

	private GoalData.Goal resolveGoal(TrainingGoal goal, String huntTarget, boolean sustainPoints)
	{
		if (goal == null || goal == TrainingGoal.NONE)
		{
			return null;
		}
		if (goal == TrainingGoal.HUNT_TASK)
		{
			return huntGoal(huntTarget != null ? huntTarget : normalizeTarget(null), sustainPoints);
		}
		return data.goal(goal);
	}

	private GoalData.Goal huntGoal(String targetTask, boolean sustainPoints)
	{
		GoalData.Goal g = new GoalData.Goal();
		g.setKey(TrainingGoal.HUNT_TASK.getKey());
		g.setName("Hunt " + targetTask);
		List<GoalData.Rated> tasks = new ArrayList<>();
		GoalData.Rated target = new GoalData.Rated();
		target.setTask(targetTask);
		target.setRating("best");
		target.setNote(sustainPoints
			? "Your target task. Do quick filler tasks to sustain Slayer points, block the heaviest slow tasks, and skip the rest."
			: "Your target task. Block the heaviest other tasks and skip or Turael-skip the rest.");
		tasks.add(target);
		if (sustainPoints)
		{
			GoalData.Goal pointsGoal = data.goal(TrainingGoal.SLAYER_POINTS);
			if (pointsGoal != null)
			{
				for (GoalData.Rated r : pointsGoal.getTasks())
				{
					Rating rr = Rating.of(r.getRating());
					if ((rr == Rating.BEST || rr == Rating.GOOD) && !r.getTask().equalsIgnoreCase(targetTask))
					{
						GoalData.Rated filler = new GoalData.Rated();
						filler.setTask(r.getTask());
						filler.setRating("ok");
						filler.setMasters(r.getMasters());
						filler.setNote("Quick filler for points while hunting " + targetTask
							+ (r.getNote() != null ? ". " + r.getNote() : "."));
						tasks.add(filler);
					}
				}
			}
		}
		g.setTasks(Collections.unmodifiableList(tasks));
		Map<String, String> notes = new HashMap<>();
		notes.put("Konar", "Konar assigns a specific location on every task (plus Brimstone keys).");
		notes.put("Krystilia", "Wilderness tasks only. Swapping a Krystilia task at Turael resets only your Wilderness streak (normal streak stays intact).");
		notes.put("Mortimer", "Offers 2 task choices (3 after 50 tasks), which boosts target odds, but skips cost 100 pts and Turael cannot swap.");
		g.setMasterNotes(notes);
		return g;
	}

	private static boolean assignsTask(GoalData.Master m, String taskName)
	{
		for (GoalData.Task t : m.getTasks())
		{
			if (t.getTask().equalsIgnoreCase(taskName))
			{
				return true;
			}
		}
		return false;
	}

	private static String article(String phrase)
	{
		if (phrase == null || phrase.isEmpty())
		{
			return "a";
		}
		char c = Character.toLowerCase(phrase.charAt(0));
		return (c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u' ? "an " : "a ") + phrase;
	}

	private static GoalData.Task find(GoalData.Master m, int taskId, String taskName)
	{
		for (GoalData.Task t : m.getTasks())
		{
			if (taskId > 0 && t.getTaskId() == taskId)
			{
				return t;
			}
		}
		if (taskName != null)
		{
			for (GoalData.Task t : m.getTasks())
			{
				if (t.getTask().equalsIgnoreCase(taskName.trim()))
				{
					return t;
				}
			}
		}
		return null;
	}

	private static GoalData.Rated rated(GoalData.Goal g, GoalData.Master m, String task)
	{
		for (GoalData.Rated r : g.getTasks())
		{
			if (r.getTask().equals(task) && (r.getMasters().isEmpty() || r.getMasters().contains(m.getMaster())))
			{
				return r;
			}
		}
		return null;
	}

	private MasterPlan plan(GoalData.Goal g, GoalData.Master m, PlayerLevels levels, int configuredSlots,
		String huntTarget)
	{
		// In OSRS, 99 Slayer bypasses combat level requirements for all Slayer masters
		boolean ninetyNineSlayer = levels.isKnown() && levels.get("slayer") >= 99;
		int reqCombat = ninetyNineSlayer ? 0 : m.getRequires().getOrDefault("combat", 0);
		int reqSlayer = m.getRequires().getOrDefault("slayer", 0);
		String whyNot = missingMaster(levels, reqCombat, reqSlayer, m.getQuestsFinished(), m.getQuestsStarted());

		List<GoalData.Task> pool = new ArrayList<>();
		List<LeftOut> leftOut = new ArrayList<>();
		boolean krystilia = m.getId() == SlayerMasters.KRYSTILIA;
		String targetUnlockNeeded = null;
		for (GoalData.Task t : m.getTasks())
		{
			GoalData.Rated rawRated = rated(g, m, t.getTask());
			Rating rawRating = Rating.of(rawRated == null ? null : rawRated.getRating());
			String missingVariantReq = missingRated(rawRated, levels);
			Rating rating = missingVariantReq != null ? Rating.SKIP : rawRating;
			boolean isHuntTarget = huntTarget != null && t.getTask().equals(huntTarget);
			if (t.getTaskId() == FOSSIL_ISLAND_WYVERNS_TASK_ID && levels.isStopTheWyvern())
			{
				if (isHuntTarget)
				{
					targetUnlockNeeded = PlayerLevels.STOP_THE_WYVERN;
				}
				else
				{
					continue;
				}
			}
			if (t.getUnlock() != null && !levels.hasUnlock(t.getUnlock()))
			{
				if (isHuntTarget)
				{
					// Include the hunted task in odds calculations so the player can still compare masters and see
					// the optimal block list, while surfacing the required unlock clearly in the UI.
					targetUnlockNeeded = t.getUnlock();
				}
				else
				{
					String unlockWhy = PlayerLevels.WILDY_MORE_SLAYER.equals(t.getUnlock())
						? "Toggle \"I Wildy More Slayer\" ON (free)"
						: "Needs the " + t.getUnlock() + " unlock";
					leftOut.add(new LeftOut(t.getTask(), unlockWhy, rawRating, true));
					continue;
				}
			}
			// Krystilia ignores combat level (wiki "Slayer master")
			String why = missingTask(levels, krystilia ? 0 : t.getCombat(), t.getSlayer(), t.getSailing(),
				t.getDefence(), t.getMagic(), t.getFiremaking(), t.getQuestsFinished(), t.getQuestsStarted(),
				t.getQuestsAny());
			if (why != null)
			{
				leftOut.add(new LeftOut(t.getTask(), why, rawRating, false));
				continue;
			}
			if (missingVariantReq != null && rawRating.isDo())
			{
				// The master CAN assign this base task, but the player doesn't have the quest/Slayer level for the
				// goal-worthy variant (e.g. Cerberus, Vorkath, Demonic gorillas): treat as SKIP in pool and surface why.
				leftOut.add(new LeftOut(t.getTask(), missingVariantReq, rawRating, false));
			}
			pool.add(t);
		}

		int total = pool.stream().mapToInt(GoalData.Task::getWeight).sum();
		// Rank block candidates by skip weight: pure SKIP tasks have skipWeight = weight; partial-share OK tasks
		// (like Konar Fire giants with 6/7 bad locations) have skipWeight = weight * (1 - share).
		List<GoalData.Task> blockCandidates = new ArrayList<>();
		for (GoalData.Task t : pool)
		{
			Rating rating = effectiveRating(g, m, t.getTask(), levels);
			double share = shareOf(g, m, t, levels);
			if (!rating.isDo() || (rating == Rating.OK && share < 0.5))
			{
				blockCandidates.add(t);
			}
		}
		blockCandidates.sort(Comparator.comparingDouble((GoalData.Task t) -> skipWeight(g, m, t, levels)).reversed()
			.thenComparing(GoalData.Task::getTask));
		int slots = Math.max(0, Math.min(effectiveBlockSlots(configuredSlots, levels), m.getBlockSlots()));
		List<GoalData.Task> blocked = blockCandidates.subList(0, Math.min(slots, blockCandidates.size()));
		Set<GoalData.Task> blockedSet = new HashSet<>(blocked);
		int blockedWeight = blocked.stream().mapToInt(GoalData.Task::getWeight).sum();
		int left = total - blockedWeight;

		List<TaskOdds> blocks = new ArrayList<>();
		for (GoalData.Task t : blocked)
		{
			blocks.add(odds(g, m, t, total, levels));
		}
		List<TaskOdds> doTasks = new ArrayList<>();
		List<TaskOdds> skips = new ArrayList<>();
		List<GoalData.Task> remainingPool = new ArrayList<>();
		for (GoalData.Task t : pool)
		{
			if (blockedSet.contains(t))
			{
				continue;
			}
			remainingPool.add(t);
			TaskOdds o = odds(g, m, t, left, levels);
			if (o.getRating().isDo())
			{
				doTasks.add(o);
			}
			else
			{
				skips.add(o);
			}
		}
		doTasks.sort(Comparator.comparing(TaskOdds::getRating).thenComparing(
			Comparator.comparingDouble(TaskOdds::getChance).reversed()).thenComparing(TaskOdds::getTask));
		skips.sort(Comparator.comparingDouble(TaskOdds::getChance).reversed().thenComparing(TaskOdds::getTask));
		leftOut.sort(Comparator.comparing(LeftOut::getTask));

		int choices = m.getId() == SlayerMasters.MORTIMER && levels.getMortimerTasks() >= MORTIMER_THREE_CHOICES_TASKS
			? 3 : Math.max(1, m.getChoices());
		double doChance = chanceOfGood(remainingPool, g, m, choices, false, levels);
		double idealChance = chanceOfGood(remainingPool, g, m, choices, true, levels);
		double noBlocks = chanceOfGood(pool, g, m, choices, false, levels);

		boolean liveBlocksKnown = levels.isUnlocksKnown();
		Set<Integer> currentBlockedIds = liveBlocksKnown
			? levels.blockedTasksFor(m.getId()) : Collections.emptySet();
		int matchedBlocks = 0;
		for (TaskOdds b : blocks)
		{
			if (b.getTaskId() > 0 && currentBlockedIds.contains(b.getTaskId()))
			{
				matchedBlocks++;
			}
		}
		List<TaskOdds> blockedDoTasks = new ArrayList<>();
		List<GoalData.Task> currentPool = new ArrayList<>();
		for (GoalData.Task t : pool)
		{
			boolean isCurrentlyBlocked = liveBlocksKnown && t.getTaskId() > 0
				&& currentBlockedIds.contains(t.getTaskId());
			if (isCurrentlyBlocked)
			{
				TaskOdds o = odds(g, m, t, total, levels);
				if (o.getRating().isDo())
				{
					blockedDoTasks.add(o);
				}
			}
			else
			{
				currentPool.add(t);
			}
		}
		blockedDoTasks.sort(Comparator.comparing(TaskOdds::getRating).thenComparing(TaskOdds::getTask));
		double currentDoChance = liveBlocksKnown ? chanceOfGood(currentPool, g, m, choices, false, levels) : noBlocks;

		double skipsPerTask = doChance <= 0 ? Double.POSITIVE_INFINITY : (1 - doChance) / doChance;
		int basePoints = m.getId() == SlayerMasters.KONAR && levels.isKourendElite()
			? KONAR_ELITE_POINTS : m.getPoints();
		Double net = null;
		if (doChance > 0)
		{
			net = basePoints * data.getPointsStreakFactor() - m.getSkipCost() * skipsPerTask;
		}
		return new MasterPlan(m, whyNot == null, whyNot, basePoints, choices, doChance, idealChance, noBlocks,
			liveBlocksKnown, currentBlockedIds, matchedBlocks, currentDoChance,
			Collections.unmodifiableList(blockedDoTasks),
			Collections.unmodifiableList(blocks), Collections.unmodifiableList(doTasks),
			Collections.unmodifiableList(skips), Collections.unmodifiableList(leftOut), skipsPerTask, net,
			g.getMasterNotes().get(m.getMaster()), targetUnlockNeeded);
	}

	/**
	 * Exact probability that at least one of {@code choices} distinct tasks offered from {@code pool} (drawn without
	 * replacement proportional to weight) suits the goal.
	 */
	private double chanceOfGood(List<GoalData.Task> pool, GoalData.Goal g, GoalData.Master m, int choices,
		boolean idealOnly, PlayerLevels levels)
	{
		int n = pool.size();
		if (n == 0)
		{
			return 0;
		}
		int[] weights = new int[n];
		double[] miss = new double[n];
		int total = 0;
		for (int i = 0; i < n; i++)
		{
			GoalData.Task t = pool.get(i);
			weights[i] = t.getWeight();
			total += weights[i];
			Rating r = effectiveRating(g, m, t.getTask(), levels);
			boolean counts = idealOnly ? (r == Rating.BEST || r == Rating.GOOD) : r.isDo();
			double goodShare = counts ? shareOf(g, m, t, levels) : 0;
			miss[i] = 1.0 - goodShare;
		}
		if (total <= 0)
		{
			return 0;
		}
		if (choices <= 1 || n == 1)
		{
			double goodWeight = 0;
			for (int i = 0; i < n; i++)
			{
				goodWeight += weights[i] * (1.0 - miss[i]);
			}
			return goodWeight / total;
		}
		if (choices == 2 || n == 2)
		{
			double missAll = 0;
			for (int i = 0; i < n; i++)
			{
				if (miss[i] == 0)
				{
					continue;
				}
				double p1 = (double) weights[i] / total * miss[i];
				int rem = total - weights[i];
				if (rem <= 0)
				{
					missAll += p1;
					continue;
				}
				double miss2 = 0;
				for (int j = 0; j < n; j++)
				{
					if (j != i && miss[j] > 0)
					{
						miss2 += weights[j] * miss[j];
					}
				}
				missAll += p1 * (miss2 / rem);
			}
			return Math.max(0, Math.min(1, 1.0 - missAll));
		}
		// choices == 3 (Mortimer after 50 tasks): exact sum over ordered triples of distinct tasks
		double missAll = 0;
		for (int i = 0; i < n; i++)
		{
			if (miss[i] == 0)
			{
				continue;
			}
			double p1 = (double) weights[i] / total * miss[i];
			int rem1 = total - weights[i];
			for (int j = 0; j < n; j++)
			{
				if (j == i || miss[j] == 0)
				{
					continue;
				}
				double p2 = p1 * weights[j] / rem1 * miss[j];
				int rem2 = rem1 - weights[j];
				double miss3 = 0;
				for (int k = 0; k < n; k++)
				{
					if (k != i && k != j && miss[k] > 0)
					{
						miss3 += weights[k] * miss[k];
					}
				}
				missAll += p2 * (miss3 / rem2);
			}
		}
		return Math.max(0, Math.min(1, 1.0 - missAll));
	}

	private double shareOf(GoalData.Goal g, GoalData.Master m, GoalData.Task t, PlayerLevels levels)
	{
		GoalData.Rated r = rated(g, m, t.getTask());
		if (r == null || missingRated(r, levels) != null)
		{
			return 0;
		}
		return r.getKonarPlaces() != null && m.getId() == SlayerMasters.KONAR ? r.getKonarPlaces().share() : 1;
	}

	private double skipWeight(GoalData.Goal g, GoalData.Master m, GoalData.Task t, PlayerLevels levels)
	{
		Rating rating = effectiveRating(g, m, t.getTask(), levels);
		if (!rating.isDo())
		{
			return t.getWeight();
		}
		return t.getWeight() * (1.0 - shareOf(g, m, t, levels));
	}

	private TaskOdds odds(GoalData.Goal g, GoalData.Master m, GoalData.Task t, int total, PlayerLevels levels)
	{
		GoalData.Rated r = rated(g, m, t.getTask());
		boolean unlocked = r != null && missingRated(r, levels) == null;
		double share = unlocked && r.getKonarPlaces() != null && m.getId() == SlayerMasters.KONAR
			? r.getKonarPlaces().share() : 1;
		return new TaskOdds(t.getTask(), t.getTaskId(), t.getWeight(), total <= 0 ? 0 : (double) t.getWeight() / total,
			unlocked ? Rating.of(r.getRating()) : Rating.SKIP, unlocked ? r.getXpHour() : null,
			unlocked ? r.getNote() : null, share);
	}

	private static Rating effectiveRating(GoalData.Goal g, GoalData.Master m, String task, PlayerLevels levels)
	{
		GoalData.Rated r = rated(g, m, task);
		if (r == null || missingRated(r, levels) != null)
		{
			return Rating.SKIP;
		}
		return Rating.of(r.getRating());
	}

	/** Missing quest or Slayer requirement for a goal-specific monster variant, or null when met/unknown. */
	private static String missingRated(GoalData.Rated r, PlayerLevels levels)
	{
		if (r == null)
		{
			return null;
		}
		List<String> parts = new ArrayList<>();
		if (r.getRequiresSlayer() > 0 && !levels.has("slayer", r.getRequiresSlayer()))
		{
			parts.add(r.getRequiresSlayer() + " Slayer");
		}
		if (r.getRequiresQuest() != null && !r.getRequiresQuest().isEmpty() && !levels.isQuestFinished(r.getRequiresQuest()))
		{
			parts.add(questLabel(r.getRequiresQuest()));
		}
		return parts.isEmpty() ? null : "Needs " + String.join(", ", parts);
	}

	/** "Needs 85 Slayer, 100 combat", or null when the player has them all. */
	private static String missingMaster(PlayerLevels l, int combat, int slayer, List<String> questsFinished,
		List<String> questsStarted)
	{
		return missingTask(l, combat, slayer, 0, 0, 0, 0, questsFinished, questsStarted, Collections.emptyList());
	}

	private static String missingTask(PlayerLevels l, int combat, int slayer, int sailing, int defence, int magic,
		int firemaking, List<String> questsFinished, List<String> questsStarted, List<String> questsAny)
	{
		List<String> parts = new ArrayList<>();
		if (!l.has("slayer", slayer))
		{
			parts.add(slayer + " Slayer");
		}
		if (!l.has("combat", combat))
		{
			parts.add(combat + " combat");
		}
		if (!l.has("sailing", sailing))
		{
			parts.add(sailing + " Sailing");
		}
		if (!l.has("defence", defence))
		{
			parts.add(defence + " Defence");
		}
		if (!l.has("magic", magic))
		{
			parts.add(magic + " Magic");
		}
		if (!l.has("firemaking", firemaking))
		{
			parts.add(firemaking + " Firemaking");
		}
		if (questsFinished != null)
		{
			for (String q : questsFinished)
			{
				if (!l.isQuestFinished(q))
				{
					parts.add(questLabel(q));
				}
			}
		}
		if (questsStarted != null)
		{
			for (String q : questsStarted)
			{
				if (!l.isQuestStarted(q))
				{
					parts.add(questLabel(q) + " (started)");
				}
			}
		}
		if (questsAny != null && !questsAny.isEmpty())
		{
			boolean any = false;
			for (String q : questsAny)
			{
				if ("PRIEST_IN_PERIL".equals(q) ? l.isQuestFinished(q) : l.isQuestStarted(q))
				{
					any = true;
					break;
				}
			}
			if (!any)
			{
				parts.add(questLabel(questsAny.get(0)));
			}
		}
		return parts.isEmpty() ? null : "Needs " + String.join(", ", parts);
	}

	private static String questLabel(String enumName)
	{
		if ("PRIEST_IN_PERIL".equals(enumName))
		{
			return "Priest in Peril";
		}
		if ("DRAGON_SLAYER_I".equals(enumName))
		{
			return "Dragon Slayer I";
		}
		if ("DESERT_TREASURE_I".equals(enumName))
		{
			return "Desert Treasure I";
		}
		if ("MOURNINGS_END_PART_II".equals(enumName))
		{
			return "Mourning's End Part II";
		}
		if ("ELEMENTAL_WORKSHOP_I".equals(enumName))
		{
			return "Elemental Workshop I";
		}
		if ("DRAGON_SLAYER_II".equals(enumName))
		{
			return "Dragon Slayer II";
		}
		if ("MONKEY_MADNESS_II".equals(enumName))
		{
			return "Monkey Madness II";
		}
		if ("WHILE_GUTHIX_SLEEPS".equals(enumName))
		{
			return "While Guthix Sleeps";
		}
		if ("SINS_OF_THE_FATHER".equals(enumName))
		{
			return "Sins of the Father";
		}
		if ("THE_FREMENNIK_EXILES".equals(enumName))
		{
			return "The Fremennik Exiles";
		}
		String[] words = enumName.replace("__", " ").split("_");
		StringBuilder sb = new StringBuilder();
		for (String w : words)
		{
			if (w.isEmpty())
			{
				continue;
			}
			if (sb.length() > 0)
			{
				sb.append(' ');
			}
			sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
		}
		return sb.toString();
	}

	/**
	 * Live streak-aware point boosting callout: tells the player when their next task is a 10th/50th/100th/250th/1000th
	 * milestone (and how many points their best milestone master awards), warns during tasks 1-4 (0 pts), and summarizes
	 * Mazchna 49+1 vs Turael 9+1 boosting loops.
	 */
	public BoostingCallout boostingCallout(PlayerLevels levels, int currentMasterId)
	{
		int konarPts = levels.isKourendElite() ? KONAR_ELITE_POINTS : 18;
		int mazchna49Plus1 = 45 * 6 + 4 * 30 + konarPts * 15;
		String loopsTip = "Mazchna 49+1: 49 Mazchna tasks + 50th at Konar = " + mazchna49Plus1
			+ " pts/50 tasks (50-pt blocks). Turael + Mazchna: 9 Turael + 10th Mazchna + 50th Konar (+120 pts/50 vs "
			+ "pure Turael). Classic Turael 9+1: 9 Turael + 10th/50th Konar. Use Expeditious bracelets, a cannon and "
			+ "Lunar NPC Contact (67 Magic).";
		if (levels.getWildernessStreak() > 0)
		{
			loopsTip += " Wilderness streak: " + levels.getWildernessStreak() + " (tracked separately by Krystilia).";
		}

		if (!levels.isKnown() || levels.getSlayerStreak() < 0)
		{
			return new BoostingCallout(
				"Boosting: 49 Mazchna + 50th Konar (" + mazchna49Plus1 + " pts/50), or 9 Turael + 10th Konar.",
				loopsTip, false, false);
		}

		int streak = levels.getSlayerStreak();
		int next = streak + 1;
		if (next <= 4)
		{
			int needed = 4 - streak;
			return new BoostingCallout(
				"Streak " + streak + ": tasks 1-4 give 0 pts. Rush " + needed + " quick "
					+ (needed == 1 ? "task" : "tasks") + " at Turael/Aya first.",
				loopsTip, false, true);
		}

		GoalData.Master best = bestMilestoneMaster(levels);
		int bestBase = best == null ? 0 : effectiveBasePoints(best, levels);
		String bestName = best == null ? "Konar" : best.getMaster();
		boolean mazchnaUsable = isMasterUsable(data.master(SlayerMasters.MAZCHNA), levels);
		int mult = milestoneMultiplier(next);
		boolean onNormalTask = currentMasterId > 0 && currentMasterId != SlayerMasters.KRYSTILIA;

		if (mult >= 5)
		{
			int bestPts = bestBase * mult;
			if (onNormalTask)
			{
				GoalData.Master cur = data.master(currentMasterId);
				int curBase = cur == null ? 0 : effectiveBasePoints(cur, levels);
				String curName = cur == null ? "current master" : cur.getMaster();
				if (curBase == 0)
				{
					return new BoostingCallout(
						"Task #" + next + " (" + mult + "x) is at " + curName + " (0 pts) - " + bestName
							+ " gives " + bestPts + " pts.",
						loopsTip, true, true);
				}
				return new BoostingCallout(
					"Task #" + next + " (" + mult + "x) at " + curName + ": +" + (curBase * mult) + " pts on completion.",
					loopsTip, true, false);
			}
			if (mult == 5 && mazchnaUsable && best != null && best.getId() != SlayerMasters.MAZCHNA)
			{
				return new BoostingCallout(
					"Next task is #" + next + " (5x): " + bestName + " (" + bestPts + " pts), or Mazchna (30 pts) for 49+1.",
					loopsTip, true, false);
			}
			return new BoostingCallout(
				"Next task is #" + next + " (" + mult + "x): go to " + bestName + " for " + bestPts + " pts!",
				loopsTip, true, false);
		}

		int nextTen = ((streak / 10) + 1) * 10;
		int nextFifty = ((streak / 50) + 1) * 50;
		int fillersToTen = nextTen - streak - 1;
		int fillersToFifty = nextFifty - streak - 1;
		String countdown = nextTen == nextFifty
			? fillersToFifty + " to #" + nextFifty
			: fillersToTen + " to #" + nextTen + ", " + fillersToFifty + " to #" + nextFifty;
		String fillerTarget = mazchnaUsable ? "Mazchna (6 pts) or Turael/Aya" : "Turael/Aya";
		return new BoostingCallout(
			"Streak " + streak + " (" + countdown + "): boost at " + fillerTarget + ".",
			loopsTip, false, false);
	}

	static int milestoneMultiplier(int taskNumber)
	{
		if (taskNumber < 5)
		{
			return 0;
		}
		if (taskNumber % 1000 == 0)
		{
			return 50;
		}
		if (taskNumber % 250 == 0)
		{
			return 35;
		}
		if (taskNumber % 100 == 0)
		{
			return 25;
		}
		if (taskNumber % 50 == 0)
		{
			return 15;
		}
		if (taskNumber % 10 == 0)
		{
			return 5;
		}
		return 1;
	}

	private int effectiveBasePoints(GoalData.Master m, PlayerLevels levels)
	{
		return m.getId() == SlayerMasters.KONAR && levels.isKourendElite() ? KONAR_ELITE_POINTS : m.getPoints();
	}

	private boolean isMasterUsable(GoalData.Master m, PlayerLevels levels)
	{
		if (m == null)
		{
			return false;
		}
		boolean ninetyNineSlayer = levels.isKnown() && levels.get("slayer") >= 99;
		int reqCombat = ninetyNineSlayer ? 0 : m.getRequires().getOrDefault("combat", 0);
		int reqSlayer = m.getRequires().getOrDefault("slayer", 0);
		return missingMaster(levels, reqCombat, reqSlayer, m.getQuestsFinished(), m.getQuestsStarted()) == null;
	}

	private GoalData.Master bestMilestoneMaster(PlayerLevels levels)
	{
		GoalData.Master best = null;
		int bestPts = -1;
		for (GoalData.Master m : data.getMasters())
		{
			if (m.getId() == SlayerMasters.KRYSTILIA || m.getId() == SlayerMasters.MORTIMER)
			{
				continue;
			}
			if (!isMasterUsable(m, levels))
			{
				continue;
			}
			int pts = effectiveBasePoints(m, levels);
			if (pts > bestPts)
			{
				bestPts = pts;
				best = m;
			}
		}
		return best;
	}

	private static final Map<String, Integer> UNLOCK_COSTS = buildUnlockCosts();

	private static Map<String, Integer> buildUnlockCosts()
	{
		Map<String, Integer> costs = new HashMap<>();
		costs.put("Seeing red", 50);
		costs.put("Warped Reality", 60);
		costs.put("Reptile got ripped", 75);
		costs.put("Actual Vampyre Slayer", 80);
		costs.put("Basilocked", 80);
		costs.put("Watch the birdie", 80);
		costs.put("Lured In", 80);
		costs.put("Wings Spread", 80);
		costs.put("Hot stuff", 100);
		costs.put("Like a boss", 200);
		costs.put(PlayerLevels.WILDY_MORE_SLAYER, 0);
		costs.put(PlayerLevels.STOP_THE_WYVERN, 0);
		return Collections.unmodifiableMap(costs);
	}

	/** Point cost of a Slayer reward unlock (0 for free toggles or unknown unlocks). */
	public static int unlockCost(String unlockName)
	{
		return unlockName == null ? 0 : UNLOCK_COSTS.getOrDefault(unlockName, 0);
	}

	/** Point breakdown to finish setting up a master's recommended block list and any missing target unlock. */
	@Value
	public static class ShoppingPlan
	{
		int blocksRemaining;
		int blockCostEach;
		int blockPoints;
		String unlockNeeded;
		int unlockPoints;
		int totalCost;
		/** Player's current Slayer points, or -1 when logged out / unknown. */
		int currentPoints;
		int deficit;
		int mazchnaTasks;
		int turaelTasks;
		double mazchnaRate;
		double turaelRate;
		boolean mazchnaUsable;
		boolean liveBlocksKnown;

		/** One concise line for the Goal panel, or null when nothing remains to buy. */
		public String summaryLine()
		{
			if (totalCost <= 0)
			{
				return null;
			}
			if (currentPoints >= 0 && deficit == 0)
			{
				return "Plan cost: " + totalCost + " pts (you have " + currentPoints + " - ready!)";
			}
			String boostEstimate = mazchnaUsable
				? "~" + mazchnaTasks + " Mazchna " + (mazchnaTasks == 1 ? "task" : "tasks")
				: "~" + turaelTasks + " Turael " + (turaelTasks == 1 ? "task" : "tasks");
			if (currentPoints >= 0)
			{
				return "Plan cost: " + totalCost + " pts (need " + deficit + " more, " + boostEstimate + ")";
			}
			return "Plan cost: " + totalCost + " pts (" + boostEstimate + ")";
		}

		/** Detailed breakdown tooltip explaining block cost, unlock cost, and boosting rates. */
		public String tooltip()
		{
			List<String> parts = new ArrayList<>();
			if (blocksRemaining > 0)
			{
				parts.add(blocksRemaining + (blocksRemaining == 1 ? " block" : " blocks")
					+ " x " + blockCostEach + " pts = " + blockPoints + " pts"
					+ (liveBlocksKnown ? " left to set" : ""));
			}
			if (unlockPoints > 0 && unlockNeeded != null)
			{
				parts.add("\"" + unlockNeeded + "\" unlock = " + unlockPoints + " pts");
			}
			StringBuilder sb = new StringBuilder();
			sb.append(String.join(" + ", parts));
			if (parts.size() > 1)
			{
				sb.append(" (").append(totalCost).append(" pts total)");
			}
			sb.append('.');
			if (currentPoints >= 0)
			{
				sb.append("\nYou have ").append(currentPoints).append(" Slayer points");
				if (deficit > 0)
				{
					sb.append(" (short ").append(deficit).append(" pts).");
				}
				else
				{
					sb.append(" - enough to buy everything now.");
				}
			}
			if (deficit > 0)
			{
				sb.append("\nEstimates: ");
				if (mazchnaUsable)
				{
					sb.append("Mazchna 49+1 (~").append(String.format(Locale.ROOT, "%.1f", mazchnaRate))
						.append(" pts/task) = ~").append(mazchnaTasks).append(" tasks; ");
				}
				sb.append("Turael 9+1 (~").append(String.format(Locale.ROOT, "%.1f", turaelRate))
					.append(" pts/task) = ~").append(turaelTasks).append(" tasks.");
			}
			return sb.toString();
		}
	}

	/**
	 * Totals the Slayer points needed to set the remaining recommended blocks and buy any missing hunt target unlock,
	 * compared against the player's current points with Mazchna 49+1 / Turael 9+1 task estimates.
	 */
	public ShoppingPlan shoppingPlan(MasterPlan plan, PlayerLevels levels)
	{
		if (plan == null)
		{
			return new ShoppingPlan(0, 0, 0, null, 0, 0, -1, 0, 0, 0, 0, 0, false, false);
		}
		PlayerLevels lv = levels != null ? levels : PlayerLevels.UNKNOWN;
		int blocksRemaining = plan.isLiveBlocksKnown()
			? Math.max(0, plan.getBlocks().size() - plan.getMatchedBlocks())
			: plan.getBlocks().size();
		int blockCostEach = plan.getMaster().getBlockCost();
		int blockPoints = blocksRemaining * blockCostEach;

		String unlockNeeded = plan.getTargetUnlockNeeded();
		int unlockPoints = unlockCost(unlockNeeded);
		if (unlockPoints <= 0)
		{
			unlockNeeded = null;
			unlockPoints = 0;
		}
		int totalCost = blockPoints + unlockPoints;
		int currentPoints = lv.getSlayerPoints();
		int deficit = currentPoints >= 0 ? Math.max(0, totalCost - currentPoints) : totalCost;

		GoalData.Master bestMilestone = bestMilestoneMaster(lv);
		int milestoneBase = bestMilestone == null ? 18 : effectiveBasePoints(bestMilestone, lv);
		boolean mazchnaUsable = isMasterUsable(data.master(SlayerMasters.MAZCHNA), lv);
		// 50-task Mazchna 49+1 cycle: 45 normal Mazchna (6 pts) + 4x 10th Mazchna (30 pts) + 50th milestone (15x)
		double mazchnaRate = (45 * 6 + 4 * 30 + 15 * milestoneBase) / 50.0;
		// 50-task Turael 9+1 cycle: 45 Turael (0 pts) + 4x 10th milestone (5x) + 50th milestone (15x)
		double turaelRate = (35 * milestoneBase) / 50.0;

		int mazchnaTasks = deficit > 0 && mazchnaRate > 0 ? (int) Math.ceil(deficit / mazchnaRate) : 0;
		int turaelTasks = deficit > 0 && turaelRate > 0 ? (int) Math.ceil(deficit / turaelRate) : 0;
		return new ShoppingPlan(blocksRemaining, blockCostEach, blockPoints, unlockNeeded, unlockPoints, totalCost,
			currentPoints, deficit, mazchnaTasks, turaelTasks, mazchnaRate, turaelRate, mazchnaUsable,
			plan.isLiveBlocksKnown());
	}

	/** "12%" or "0.5%". */
	public static String percent(double chance)
	{
		double pc = chance * 100;
		if (pc > 0 && pc < 1)
		{
			return String.format(Locale.ROOT, "%.1f%%", pc);
		}
		return Math.round(pc) + "%";
	}
}
