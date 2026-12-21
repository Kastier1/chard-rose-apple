package com.combatgearorganizer.slayer;

import com.combatgearorganizer.ItemValueMode;
import com.combatgearorganizer.ItemValues;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.util.Collections;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TaskHistoryTest
{
	private final Gson gson = new Gson();

	@Test
	public void recordsNewestFirstAndCapsAtMaxEntries()
	{
		TaskHistory h = new TaskHistory();
		for (int i = 1; i <= TaskHistory.MAX_ENTRIES + 15; i++)
		{
			h.record(new TaskHistory.Entry(41, "Abyssal demons", SlayerMasters.DURADEL,
				150, 20 * 60_000L, 22_500, 1, 500_000, 200_000, i * 1000L));
		}
		assertEquals(TaskHistory.MAX_ENTRIES, h.getEntries().size());
		assertEquals((TaskHistory.MAX_ENTRIES + 15) * 1000L, h.getEntries().get(0).getCompletedAt());
		assertEquals(16_000L, h.getEntries().get(TaskHistory.MAX_ENTRIES - 1).getCompletedAt());
	}

	@Test
	public void computesPersonalTaskAveragesAndOverallTotals()
	{
		TaskHistory h = new TaskHistory();
		h.record(new TaskHistory.Entry(41, "Abyssal demons", SlayerMasters.DURADEL,
			200, 20 * 60_000L, 30_000, 2, 1_200_000, 300_000, 1000L));
		h.record(new TaskHistory.Entry(41, "Abyssal demons", SlayerMasters.DURADEL,
			160, 16 * 60_000L, 24_000, 0, 800_000, 200_000, 2000L));
		h.record(new TaskHistory.Entry(12, "Gargoyles", SlayerMasters.DURADEL,
			140, 15 * 60_000L, 14_700, 1, 600_000, 500_000, 3000L));

		TaskHistory.Stats abbyGe = h.statsFor(41, "Abyssal demons", ItemValueMode.GRAND_EXCHANGE);
		assertEquals(2, abbyGe.getTasks());
		assertEquals(360, abbyGe.getTotalKills());
		assertEquals(18 * 60_000L, abbyGe.avgMillis());
		assertEquals(90_000L, abbyGe.avgXpPerHour());
		assertEquals(1_000_000L, abbyGe.avgLoot());
		String line = abbyGe.personalAvgLine();
		assertNotNull(line);
		assertTrue(line, line.contains("Your avg (2 tasks):"));
		assertTrue(line, line.contains("18 min"));
		assertTrue(line, line.contains("90k XP/h"));
		assertTrue(line, line.contains(ItemValues.format(1_000_000L) + " GP"));

		TaskHistory.Stats abbyHa = h.statsFor(41, "Abyssal demons", ItemValueMode.HIGH_ALCHEMY);
		assertEquals(250_000L, abbyHa.avgLoot());

		TaskHistory.Stats overall = h.overall(ItemValueMode.GRAND_EXCHANGE);
		assertEquals(3, overall.getTasks());
		assertEquals(500, overall.getTotalKills());
		assertEquals(3, overall.getTotalSuperiors());
		assertEquals(2_600_000L, overall.getTotalLoot());
		assertTrue(overall.overallSummary().contains("3 tasks"));
		assertTrue(overall.overallSummary().contains("500 kills"));
		assertTrue(overall.overallSummary().contains("3 superiors"));

		assertNull(h.statsFor(99, "Smoke devils", ItemValueMode.GRAND_EXCHANGE).personalAvgLine());
	}

	@Test
	public void bossTasksMatchByNameNotSharedBossId()
	{
		TaskHistory h = new TaskHistory();
		h.record(new TaskHistory.Entry(98, "Vorkath", SlayerMasters.DURADEL,
			35, 30 * 60_000L, 26_250, 0, 4_500_000, 800_000, 1000L));
		h.record(new TaskHistory.Entry(98, "Zulrah", SlayerMasters.DURADEL,
			25, 25 * 60_000L, 12_500, 0, 3_000_000, 500_000, 2000L));

		assertEquals(1, h.statsFor(98, "Vorkath", ItemValueMode.GRAND_EXCHANGE).getTasks());
		assertEquals(1, h.statsFor(98, "Zulrah", ItemValueMode.GRAND_EXCHANGE).getTasks());
		assertEquals(0, h.statsFor(98, "Cerberus", ItemValueMode.GRAND_EXCHANGE).getTasks());
	}

	@Test
	public void roundTripsThroughJsonAndHandlesCorruptInput()
	{
		TaskHistory h = new TaskHistory();
		TaskProgress p = TaskProgress.start(41, "Abyssal demons", 10, 10, 0L);
		p.addXp(1500);
		p.addSuperior();
		p.addLoot(125_000, 40_000);
		p.finish(60_000L);
		h.record(TaskHistory.Entry.from(p, SlayerMasters.DURADEL, 9999L));

		TaskHistory restored = TaskHistory.fromJson(gson, h.toJson(gson));
		assertEquals(1, restored.getEntries().size());
		TaskHistory.Entry e = restored.getEntries().get(0);
		assertEquals("Abyssal demons", e.getTaskName());
		assertEquals(10, e.getKills());
		assertEquals(1500, e.getXp());
		assertEquals(1, e.getSuperiors());
		assertEquals(125_000, e.getLootGe());
		assertEquals(40_000, e.getLootHa());

		assertTrue(TaskHistory.fromJson(gson, null).isEmpty());
		assertTrue(TaskHistory.fromJson(gson, "not json").isEmpty());
	}

	@Test
	public void panelShowsPersonalAverageAndHistoryDrawer() throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		TaskHistory h = new TaskHistory();
		h.record(new TaskHistory.Entry(41, "Abyssal demons", SlayerMasters.DURADEL,
			150, 18 * 60_000L, 22_500, 1, 610_000, 200_000, 1000L));

		SwingUtilities.invokeAndWait(() ->
		{
			SlayerPanel panel = new SlayerPanel(null, l -> { }, ls -> { }, () -> { });
			panel.setHistory(h.snapshot(), ItemValueMode.GRAND_EXCHANGE);
			panel.showNoTask(null);
			String noTaskText = allText(panel);
			assertTrue(noTaskText, noTaskText.contains("Task history (1)"));

			SlayerTaskState state = new SlayerTaskState(41, "Abyssal demons", 140, 140,
				SlayerMasters.DURADEL, 0, null);
			panel.showTask(state, null, Collections.emptyList(), Collections.emptyList(),
				true, true, CollectionLog.Snapshot.EMPTY, DropItems.EMPTY, null);
			String taskText = allText(panel);
			assertTrue(taskText, taskText.contains("Your avg (1 task):"));
			assertTrue(taskText, taskText.contains("18 min"));
			assertTrue(taskText, taskText.contains("Task history (1)"));

			// Preview mode hides personal averages
			panel.setPreview(true, () -> { });
			panel.showTask(state, null, Collections.emptyList(), Collections.emptyList(),
				true, true, CollectionLog.Snapshot.EMPTY, DropItems.EMPTY, null);
			assertFalse(allText(panel).contains("Your avg (1 task):"));
		});
	}

	private static String allText(Container c)
	{
		StringBuilder sb = new StringBuilder();
		for (Component comp : c.getComponents())
		{
			if (comp instanceof JLabel && ((JLabel) comp).getText() != null)
			{
				sb.append(((JLabel) comp).getText().replaceAll("<[^>]+>", "")).append('\n');
			}
			if (comp instanceof Container)
			{
				sb.append(allText((Container) comp));
			}
		}
		return sb.toString();
	}
}
