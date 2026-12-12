package com.combatgearorganizer.slayer.goals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lombok.Value;

/**
 * Turns a training goal into advice: for each slayer master, how likely an assignment is a task worth doing for the
 * goal once the worst tasks are blocked, which to block, which to do and which to skip, and what the skips cost in
 * points. Pure logic, no client calls.
 *
 * <p>The model: a master picks a task from those the player can get, with chance weight / total weight (wiki "Task
 * weight"). Blocked tasks leave the pool. Every task the goal doesn't rate is skipped, so blocking the heaviest of
 * those raises the chance most. Konar also picks a place, each equally likely, so a task counts only for the share of
 * its places that suit the goal. Mortimer offers several tasks at once, so the chance one of them suits is
 * 1 - (1 - p)^choices. Quests and reward unlocks aren't read from the game: tasks that need an unlock are left out of
 * the pool, quest requirements are assumed done.
 */
public final class GoalAdvisor
{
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
		/** It needs a Slayer reward unlock (not a level). */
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
		/** Chance an assignment (or one of Mortimer's choices) is a task to do, after the blocks. */
		double doChance;
		/** As {@link #doChance}, counting only best and good tasks. */
		double idealChance;
		/** Chance before any blocks, to show what blocking gains. */
		double doChanceNoBlocks;
		/** Tasks to block, heaviest first. */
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

	private static final String KONAR = "Konar";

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
	 * Plans for every master, best first: those the player can use, by points left per task done after paying for
	 * the skips, then by the chance a task suits.
	 */
	public List<MasterPlan> plans(TrainingGoal goal, PlayerLevels levels, int blockSlots)
	{
		List<MasterPlan> out = new ArrayList<>();
		GoalData.Goal g = data.goal(goal);
		if (g == null)
		{
			return out;
		}
		for (GoalData.Master m : data.getMasters())
		{
			out.add(plan(g, m, levels, blockSlots));
		}
		// Net points fold in both how often a task suits (fewer skips) and what the master pays, so the top master
		// needs the fewest Turael swaps to keep going. Then the plain chance, for masters no task suits at all.
		out.sort(Comparator.comparing((MasterPlan p) -> !p.isUsable())
			.thenComparing(p -> p.getNetPoints() == null)
			.thenComparing(Comparator.comparingDouble((MasterPlan p) -> p.getNetPoints() == null ? 0 : p.getNetPoints())
				.reversed())
			.thenComparing(Comparator.comparingDouble(MasterPlan::getDoChance).reversed()));
		return out;
	}

	public MasterPlan plan(TrainingGoal goal, int masterId, PlayerLevels levels, int blockSlots)
	{
		GoalData.Goal g = data.goal(goal);
		GoalData.Master m = data.master(masterId);
		return g == null || m == null ? null : plan(g, m, levels, blockSlots);
	}

	/**
	 * What to do with the task {@code taskId} (or {@code taskName} when the id is 0 or unknown) from master
	 * {@code masterId}. Null when there's no goal, or the master or task isn't in the data.
	 */
	public Verdict verdict(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
		String taskName)
	{
		return verdict(goal, levels, blockSlots, masterId, taskId, taskName, null);
	}

	/** As above; {@code konarArea} is where Konar sent the player, or null. */
	public Verdict verdict(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
		String taskName, String konarArea)
	{
		MasterPlan plan = plan(goal, masterId, levels, blockSlots);
		if (plan == null)
		{
			return null;
		}
		GoalData.Task task = find(plan.getMaster(), taskId, taskName);
		if (task == null)
		{
			return null;
		}
		GoalData.Rated rated = rated(data.goal(goal), plan.getMaster(), task.getTask());
		Rating rating = Rating.of(rated == null ? null : rated.getRating());
		String label = goal.getLabel().replaceFirst("^[^:]*: ", "");
		String note = rated == null ? null : rated.getNote();
		String xp = rated == null || rated.getXpHour() == null ? "" : " (" + rated.getXpHour() + " XP/h)";
		GoalData.Master m = plan.getMaster();
		GoalData.KonarPlaces places = rated == null || !KONAR.equals(m.getMaster()) ? null : rated.getKonarPlaces();
		if (places != null && konarArea != null && !konarArea.isEmpty() && !places.isGood(konarArea))
		{
			return new Verdict(Verdict.Kind.SKIP, label + ": skip (" + m.getSkipCost() + " points)",
				konarArea + " isn't a place to barrage this task. Konar's good places for it: "
					+ String.join(", ", places.getGood()) + ".");
		}
		switch (rating)
		{
			case BEST:
			case GOOD:
				return new Verdict(Verdict.Kind.DO, label + ": do it" + xp, note);
			case OK:
				return new Verdict(Verdict.Kind.FINE, label + ": fine, not ideal" + xp, note);
			default:
				boolean block = plan.getBlocks().stream().anyMatch(b -> b.getTask().equals(task.getTask()));
				String skip = "skip (" + m.getSkipCost() + " points)";
				String tip = "Not a " + label + " task.";
				if (block)
				{
					return new Verdict(Verdict.Kind.BLOCK, label + ": " + skip + ", or block it",
						tip + " One of the tasks worth blocking at " + m.getMaster() + " (" + m.getBlockCost()
							+ " points) if you have a slot.");
				}
				return new Verdict(Verdict.Kind.SKIP, label + ": " + skip, tip);
		}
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

	private MasterPlan plan(GoalData.Goal g, GoalData.Master m, PlayerLevels levels, int blockSlots)
	{
		String whyNot = missing(levels, m.getRequires().getOrDefault("combat", 0),
			m.getRequires().getOrDefault("slayer", 0), 0, 0, 0, 0);

		List<GoalData.Task> pool = new ArrayList<>();
		List<LeftOut> leftOut = new ArrayList<>();
		boolean krystilia = "Krystilia".equals(m.getMaster());
		for (GoalData.Task t : m.getTasks())
		{
			Rating rating = Rating.of(ratingOf(g, m, t.getTask()));
			if (t.getUnlock() != null)
			{
				leftOut.add(new LeftOut(t.getTask(), "Needs the " + t.getUnlock() + " unlock", rating, true));
				continue;
			}
			// Krystilia ignores combat level (wiki "Slayer master")
			String why = missing(levels, krystilia ? 0 : t.getCombat(), t.getSlayer(), t.getSailing(), t.getDefence(),
				t.getMagic(), t.getFiremaking());
			if (why != null)
			{
				leftOut.add(new LeftOut(t.getTask(), why, rating, false));
				continue;
			}
			pool.add(t);
		}

		int total = pool.stream().mapToInt(GoalData.Task::getWeight).sum();
		List<GoalData.Task> skipTasks = new ArrayList<>();
		for (GoalData.Task t : pool)
		{
			if (!Rating.of(ratingOf(g, m, t.getTask())).isDo())
			{
				skipTasks.add(t);
			}
		}
		skipTasks.sort(Comparator.comparingInt(GoalData.Task::getWeight).reversed().thenComparing(GoalData.Task::getTask));
		int slots = Math.max(0, Math.min(blockSlots, m.getBlockSlots()));
		List<GoalData.Task> blocked = skipTasks.subList(0, Math.min(slots, skipTasks.size()));
		int blockedWeight = blocked.stream().mapToInt(GoalData.Task::getWeight).sum();
		int left = total - blockedWeight;

		List<TaskOdds> blocks = new ArrayList<>();
		for (GoalData.Task t : blocked)
		{
			blocks.add(odds(g, m, t, total));
		}
		List<TaskOdds> doTasks = new ArrayList<>();
		List<TaskOdds> skips = new ArrayList<>();
		double doWeight = 0;
		double idealWeight = 0;
		for (GoalData.Task t : pool)
		{
			if (blocked.contains(t))
			{
				continue;
			}
			TaskOdds o = odds(g, m, t, left);
			if (o.getRating().isDo())
			{
				doTasks.add(o);
				doWeight += t.getWeight() * o.getShare();
				if (o.getRating() != Rating.OK)
				{
					idealWeight += t.getWeight() * o.getShare();
				}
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

		int choices = Math.max(1, m.getChoices());
		double p = left <= 0 ? 0 : doWeight / left;
		double doChance = atLeastOne(p, choices);
		double idealChance = atLeastOne(left <= 0 ? 0 : idealWeight / left, choices);
		double noBlocks = atLeastOne(total <= 0 ? 0 : doWeight / total, choices);
		double skipsPerTask = doChance <= 0 ? Double.POSITIVE_INFINITY : (1 - doChance) / doChance;
		Double net = null;
		if (doChance > 0)
		{
			net = m.getPoints() * data.getPointsStreakFactor() - m.getSkipCost() * skipsPerTask;
		}
		return new MasterPlan(m, whyNot == null, whyNot, doChance, idealChance, noBlocks,
			Collections.unmodifiableList(blocks), Collections.unmodifiableList(doTasks),
			Collections.unmodifiableList(skips), Collections.unmodifiableList(leftOut), skipsPerTask, net,
			g.getMasterNotes().get(m.getMaster()));
	}

	private TaskOdds odds(GoalData.Goal g, GoalData.Master m, GoalData.Task t, int total)
	{
		GoalData.Rated r = rated(g, m, t.getTask());
		double share = r != null && r.getKonarPlaces() != null && KONAR.equals(m.getMaster())
			? r.getKonarPlaces().share() : 1;
		return new TaskOdds(t.getTask(), t.getTaskId(), t.getWeight(), total <= 0 ? 0 : (double) t.getWeight() / total,
			Rating.of(r == null ? null : r.getRating()), r == null ? null : r.getXpHour(), r == null ? null : r.getNote(),
			share);
	}

	private static String ratingOf(GoalData.Goal g, GoalData.Master m, String task)
	{
		GoalData.Rated r = rated(g, m, task);
		return r == null ? null : r.getRating();
	}

	static double atLeastOne(double p, int choices)
	{
		return 1 - Math.pow(1 - p, choices);
	}

	/** "Needs 85 Slayer, 100 combat", or null when the player has them all. */
	private static String missing(PlayerLevels l, int combat, int slayer, int sailing, int defence, int magic,
		int firemaking)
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
		return parts.isEmpty() ? null : "Needs " + String.join(", ", parts);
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
