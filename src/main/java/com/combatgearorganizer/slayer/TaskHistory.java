package com.combatgearorganizer.slayer;

import com.combatgearorganizer.ItemValueMode;
import com.combatgearorganizer.ItemValues;
import com.google.gson.Gson;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import lombok.Value;

/**
 * Per-account history of the player's last {@value #MAX_ENTRIES} completed Slayer tasks (newest first). Saved as JSON
 * under {@code RSProfile} so personal task averages and recent completions persist across relogs.
 */
public class TaskHistory
{
	public static final int MAX_ENTRIES = 100;
	/** SLAYER_TARGET value for boss tasks; boss tasks share one id so they match by name instead. */
	private static final int BOSS_TASK_ID = 98;

	private List<Entry> entries = new ArrayList<>();

	public TaskHistory()
	{
	}

	private TaskHistory(List<Entry> entries)
	{
		this.entries = entries;
	}

	/** One completed Slayer task. All fields are JSON-serializable primitives / Strings. */
	@Value
	public static class Entry
	{
		int taskId;
		String taskName;
		int masterId;
		int kills;
		long activeMillis;
		long xp;
		int superiors;
		long lootGe;
		long lootHa;
		long completedAt;

		public static Entry from(TaskProgress progress, int masterId, long completedAt)
		{
			String name = progress.getTaskName() != null && !progress.getTaskName().isEmpty()
				? progress.getTaskName()
				: "Task #" + progress.getTaskId();
			return new Entry(
				progress.getTaskId(),
				name,
				masterId,
				progress.getKills(),
				progress.getActiveMillis(),
				progress.getXp(),
				progress.getSuperiors(),
				progress.getLootGe(),
				progress.getLootHa(),
				completedAt
			);
		}

		public long loot(ItemValueMode mode)
		{
			return mode == ItemValueMode.HIGH_ALCHEMY ? lootHa : lootGe;
		}

		/** Matches by non-boss taskId when both are known, otherwise by case-insensitive task name. */
		public boolean matches(int otherTaskId, String otherTaskName)
		{
			if (taskId > 0 && otherTaskId > 0 && taskId != BOSS_TASK_ID && otherTaskId != BOSS_TASK_ID)
			{
				return taskId == otherTaskId;
			}
			return taskName != null && otherTaskName != null && taskName.equalsIgnoreCase(otherTaskName);
		}
	}

	/** Aggregated stats over a slice of completed tasks (either one task type or all history). */
	@Value
	public static class Stats
	{
		public static final Stats EMPTY = new Stats(0, 0, 0, 0, 0, 0);

		int tasks;
		int totalKills;
		long totalMillis;
		long totalXp;
		int totalSuperiors;
		long totalLoot;

		public long avgMillis()
		{
			return tasks > 0 ? totalMillis / tasks : 0;
		}

		public long avgXpPerHour()
		{
			return totalMillis > 0 && totalXp > 0 ? Math.round(totalXp * 3_600_000.0 / totalMillis) : 0;
		}

		public long avgLoot()
		{
			return tasks > 0 ? totalLoot / tasks : 0;
		}

		/** "Your avg (4 tasks): 18 min · 24k XP/h · 610k GP" — omits parts with no recorded data. */
		public String personalAvgLine()
		{
			if (tasks <= 0)
			{
				return null;
			}
			List<String> parts = new ArrayList<>();
			long avgMs = avgMillis();
			if (avgMs > 0)
			{
				parts.add(TaskProgress.duration(avgMs));
			}
			long xpHr = avgXpPerHour();
			if (xpHr > 0)
			{
				parts.add(formatCompact(xpHr) + " XP/h");
			}
			long loot = avgLoot();
			if (loot > 0)
			{
				parts.add(ItemValues.format(loot) + " GP");
			}
			String label = "Your avg (" + tasks + (tasks == 1 ? " task" : " tasks") + ")";
			if (parts.isEmpty())
			{
				return label + ": " + Math.round((double) totalKills / tasks) + " kills";
			}
			return label + ": " + String.join(" \u00b7 ", parts);
		}

		/** "12 tasks · 1,420 kills · 3 superiors · 4.8M GP" for the Task history drawer header. */
		public String overallSummary()
		{
			if (tasks <= 0)
			{
				return "";
			}
			NumberFormat fmt = NumberFormat.getIntegerInstance(Locale.ENGLISH);
			List<String> parts = new ArrayList<>();
			parts.add(tasks + (tasks == 1 ? " task" : " tasks"));
			if (totalKills > 0)
			{
				parts.add(fmt.format(totalKills) + " kills");
			}
			if (totalSuperiors > 0)
			{
				parts.add(totalSuperiors + (totalSuperiors == 1 ? " superior" : " superiors"));
			}
			if (totalLoot > 0)
			{
				parts.add(ItemValues.format(totalLoot) + " GP");
			}
			return String.join(" \u00b7 ", parts);
		}

		/** Detailed multi-line tooltip for the personal average line. */
		public String personalTooltip()
		{
			NumberFormat fmt = NumberFormat.getIntegerInstance(Locale.ENGLISH);
			StringBuilder sb = new StringBuilder();
			sb.append("Based on your last ").append(tasks).append(tasks == 1 ? " completed task" : " completed tasks");
			sb.append(" (").append(fmt.format(totalKills)).append(" total kills");
			if (totalSuperiors > 0)
			{
				sb.append(", ").append(totalSuperiors).append(totalSuperiors == 1 ? " superior" : " superiors");
			}
			sb.append(").");
			if (totalXp > 0)
			{
				sb.append("\nTotal Slayer XP: ").append(fmt.format(totalXp));
			}
			if (totalLoot > 0)
			{
				sb.append("\nTotal loot: ").append(ItemValues.format(totalLoot)).append(" GP");
			}
			return sb.toString();
		}
	}

	/** Records a newly completed task at the front and trims history to {@link #MAX_ENTRIES}. */
	public void record(Entry entry)
	{
		if (entry == null || entry.getKills() <= 0)
		{
			return;
		}
		if (entries == null)
		{
			entries = new ArrayList<>();
		}
		entries.add(0, entry);
		while (entries.size() > MAX_ENTRIES)
		{
			entries.remove(entries.size() - 1);
		}
	}

	public List<Entry> getEntries()
	{
		return entries == null ? Collections.emptyList() : Collections.unmodifiableList(entries);
	}

	public boolean isEmpty()
	{
		return entries == null || entries.isEmpty();
	}

	/** Immutable copy safe to hand across to the Swing thread. */
	public TaskHistory snapshot()
	{
		if (isEmpty())
		{
			return new TaskHistory(Collections.emptyList());
		}
		return new TaskHistory(Collections.unmodifiableList(new ArrayList<>(entries)));
	}

	/** Personal stats across past completions of the given task. */
	public Stats statsFor(int taskId, String taskName, ItemValueMode mode)
	{
		if (isEmpty())
		{
			return Stats.EMPTY;
		}
		int tasks = 0;
		int kills = 0;
		long millis = 0;
		long xp = 0;
		int superiors = 0;
		long loot = 0;
		for (Entry e : entries)
		{
			if (e != null && e.matches(taskId, taskName))
			{
				tasks++;
				kills += e.getKills();
				millis += Math.max(0, e.getActiveMillis());
				xp += Math.max(0, e.getXp());
				superiors += Math.max(0, e.getSuperiors());
				loot += Math.max(0, e.loot(mode));
			}
		}
		return tasks == 0 ? Stats.EMPTY : new Stats(tasks, kills, millis, xp, superiors, loot);
	}

	/** Overall stats across every stored task in history. */
	public Stats overall(ItemValueMode mode)
	{
		if (isEmpty())
		{
			return Stats.EMPTY;
		}
		int tasks = 0;
		int kills = 0;
		long millis = 0;
		long xp = 0;
		int superiors = 0;
		long loot = 0;
		for (Entry e : entries)
		{
			if (e != null)
			{
				tasks++;
				kills += e.getKills();
				millis += Math.max(0, e.getActiveMillis());
				xp += Math.max(0, e.getXp());
				superiors += Math.max(0, e.getSuperiors());
				loot += Math.max(0, e.loot(mode));
			}
		}
		return tasks == 0 ? Stats.EMPTY : new Stats(tasks, kills, millis, xp, superiors, loot);
	}

	public String toJson(Gson gson)
	{
		return gson.toJson(this);
	}

	public static TaskHistory fromJson(Gson gson, String json)
	{
		if (json == null || json.isEmpty())
		{
			return new TaskHistory();
		}
		try
		{
			TaskHistory loaded = gson.fromJson(json, TaskHistory.class);
			if (loaded == null || loaded.entries == null)
			{
				return new TaskHistory();
			}
			List<Entry> clean = new ArrayList<>();
			for (Entry e : loaded.entries)
			{
				if (e != null && e.getKills() > 0)
				{
					clean.add(e);
					if (clean.size() >= MAX_ENTRIES)
					{
						break;
					}
				}
			}
			return new TaskHistory(clean);
		}
		catch (RuntimeException e)
		{
			return new TaskHistory();
		}
	}

	private static String formatCompact(long value)
	{
		if (value >= 1_000_000)
		{
			return String.format(Locale.ROOT, "%.1fM", value / 1_000_000.0);
		}
		if (value >= 1_000)
		{
			return Math.round(value / 1_000.0) + "k";
		}
		return String.valueOf(value);
	}
}
