package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.slayer.SlayerLocationData;
import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GoalAdvisorTest
{
	private static final PlayerLevels MAXED = PlayerLevels.of(99, 126, 99, 99, 99, 99);
	private static final double EPS = 1e-9;

	private static GoalData data;
	private static GoalAdvisor advisor;
	private static SlayerLocationData locations;

	@BeforeClass
	public static void load() throws Exception
	{
		data = GoalData.load(new Gson());
		advisor = new GoalAdvisor(data);
		try (Reader r = new InputStreamReader(SlayerLocationData.class.getResourceAsStream("slayer_locations.json"),
			StandardCharsets.UTF_8))
		{
			locations = new Gson().fromJson(r, SlayerLocationData.class);
		}
	}

	@Test
	public void everyMasterIsInTheDataWithSaneNumbers()
	{
		assertEquals(10, data.getMasters().size());
		for (int id = 1; id <= 10; id++)
		{
			GoalData.Master m = data.master(id);
			assertNotNull("master " + id, m);
			assertTrue(m.getMaster(), m.getTasks().size() >= 20);
			assertTrue(m.getMaster(), m.getBlockCost() >= 40 && m.getBlockCost() <= 120);
			Set<String> seen = new HashSet<>();
			for (GoalData.Task t : m.getTasks())
			{
				assertTrue(m.getMaster() + " " + t.getTask(), t.getWeight() > 0);
				assertTrue(m.getMaster() + " lists " + t.getTask() + " twice", seen.add(t.getTask()));
			}
		}
		assertEquals(2, data.master(10).getBlockSlots());
		assertEquals(2, data.master(10).getChoices());
		assertEquals(100, data.master(10).getSkipCost());
	}

	@Test
	public void everyTaskMatchesABundledTaskByIdAndName()
	{
		Map<Integer, String> byId = new HashMap<>();
		for (SlayerLocationData.TaskEntry t : locations.getTasks())
		{
			byId.put(t.getTaskId(), t.getName());
		}
		for (GoalData.Master m : data.getMasters())
		{
			for (GoalData.Task t : m.getTasks())
			{
				if (t.getTaskId() == 0)
				{
					assertTrue(t.getTask(), t.getTask().equals("Bosses") || t.getTask().equals("Venators"));
					continue;
				}
				assertEquals(m.getMaster(), byId.get(t.getTaskId()), t.getTask());
			}
		}
	}

	@Test
	public void everyRatedTaskIsAssignedBySomeMaster()
	{
		Set<String> assigned = data.getMasters().stream().flatMap(m -> m.getTasks().stream())
			.map(GoalData.Task::getTask).collect(Collectors.toSet());
		for (GoalData.Goal g : data.getGoals())
		{
			for (GoalData.Rated r : g.getTasks())
			{
				assertTrue(r.getTask(), assigned.contains(r.getTask()));
				assertTrue(r.getTask(), GoalAdvisor.Rating.of(r.getRating()).isDo());
			}
		}
		for (TrainingGoal goal : TrainingGoal.values())
		{
			if (goal != TrainingGoal.NONE)
			{
				assertNotNull(goal.name(), data.goal(goal));
			}
		}
	}

	@Test
	public void blocksAreTheHeaviestSkipTasksAndRaiseTheChance()
	{
		for (GoalAdvisor.MasterPlan p : advisor.plans(TrainingGoal.ICE_BARRAGE, MAXED, 6))
		{
			int slots = Math.min(6, p.getMaster().getBlockSlots());
			assertTrue(p.getBlocks().size() <= slots);
			int lightestBlock = p.getBlocks().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).min().orElse(Integer.MAX_VALUE);
			for (GoalAdvisor.TaskOdds s : p.getSkips())
			{
				assertTrue(p.getMaster().getMaster() + " " + s.getTask(), s.getWeight() <= lightestBlock);
			}
			p.getBlocks().forEach(b -> assertFalse(b.getRating().isDo()));
			assertTrue(p.getDoChance() + EPS >= p.getDoChanceNoBlocks());
			// The chances left after blocking add up to one assignment
			double sum = p.getDoTasks().stream().mapToDouble(GoalAdvisor.TaskOdds::getChance).sum()
				+ p.getSkips().stream().mapToDouble(GoalAdvisor.TaskOdds::getChance).sum();
			if (sum > 0)
			{
				assertEquals(p.getMaster().getMaster(), 1, sum, 1e-6);
			}
		}
	}

	@Test
	public void duradelWithSixBlocksByHand()
	{
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, 5, MAXED, 6);
		// Duradel's pool without unlock tasks (Aquanites, Aviansie, Basilisks, Bosses, Gryphons, Lizardmen, Red dragons,
		// TzHaar, Vampyres, Warped creatures): 327 - 5 - 8 - 7 - 12 - 7 - 10 - 8 - 10 - 8 - 8 = 244
		// Barrage tasks: Abyssal 12, Ankou 5, Araxytes 10, Dust devils 5, Fire giants 7, Nechryael 9, Smoke devils 9 = 57
		// Blocked: Metal dragons 14, Dark beasts 11, Hellhounds 10, Black dragons 9, Dagannoth 9, Greater demons 9 = 62
		assertEquals(6, p.getBlocks().size());
		assertEquals("Metal dragons", p.getBlocks().get(0).getTask());
		assertEquals(57.0 / (244 - 62), p.getDoChance(), EPS);
		assertEquals(57.0 / 244, p.getDoChanceNoBlocks(), EPS);
		assertEquals(GoalAdvisor.Rating.BEST, p.getDoTasks().get(0).getRating());
		double perTask = 15 * data.getPointsStreakFactor();
		double skips = (1 - p.getDoChance()) / p.getDoChance();
		assertEquals(perTask - 30 * skips, p.getNetPoints(), EPS);
	}

	@Test
	public void mortimerOffersTwoChoices()
	{
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, 10, MAXED, 6);
		assertEquals(2, p.getBlocks().size());
		double single = p.getDoTasks().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum()
			/ (double) (p.getDoTasks().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum()
			+ p.getSkips().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum());
		assertEquals(1 - (1 - single) * (1 - single), p.getDoChance(), EPS);
		// No base points (his come from modifiers), and a skip costs 100
		assertEquals(-100 * (1 - p.getDoChance()) / p.getDoChance(), p.getNetPoints(), EPS);
		assertNotNull(p.getNote());
	}

	@Test
	public void levelsGateTasksAndMasters()
	{
		PlayerLevels low = PlayerLevels.of(60, 90, 1, 70, 94, 50);
		GoalAdvisor.MasterPlan duradel = advisor.plan(TrainingGoal.ICE_BARRAGE, 5, low, 6);
		assertFalse(duradel.isUsable());
		assertEquals("Needs 100 combat", duradel.getWhyNot());
		GoalAdvisor.MasterPlan nieve = advisor.plan(TrainingGoal.ICE_BARRAGE, 6, low, 6);
		assertTrue(nieve.isUsable());
		assertTrue(nieve.getLeftOut().stream().anyMatch(l -> l.getTask().equals("Smoke devils") && l.getWhy().equals("Needs 93 Slayer")));
		assertTrue(nieve.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Nechryael")));

		List<GoalAdvisor.MasterPlan> plans = advisor.plans(TrainingGoal.ICE_BARRAGE, low, 6);
		assertTrue(plans.get(0).isUsable());
		assertFalse(plans.get(plans.size() - 1).isUsable());
	}

	@Test
	public void krystiliaIgnoresCombatLevel()
	{
		PlayerLevels lowCombat = PlayerLevels.of(99, 3, 1, 1, 94, 1);
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, 7, lowCombat, 6);
		assertTrue(p.isUsable());
		assertTrue(p.getDoTasks().stream().anyMatch(t -> t.getTask().equals("Bandits")));
		// Bandits are only rated for Krystilia
		assertTrue(advisor.plan(TrainingGoal.ICE_BARRAGE, 6, MAXED, 6).getDoTasks().stream()
			.noneMatch(t -> t.getTask().equals("Bandits")));
	}

	@Test
	public void verdicts()
	{
		GoalAdvisor.Verdict smoke = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 5, 95, "Smoke devils");
		assertEquals(GoalAdvisor.Verdict.Kind.DO, smoke.getKind());
		assertEquals("Ice Barrage: do it (150k XP/h)", smoke.getText());

		GoalAdvisor.Verdict metal = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 5, 127, "Metal dragons");
		assertEquals(GoalAdvisor.Verdict.Kind.BLOCK, metal.getKind());
		assertEquals("Ice Barrage: skip (30 points), or block it", metal.getText());

		GoalAdvisor.Verdict elves = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 5, 56, "Elves");
		assertEquals(GoalAdvisor.Verdict.Kind.SKIP, elves.getKind());

		GoalAdvisor.Verdict fire = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 5, 16, "Fire giants");
		assertEquals(GoalAdvisor.Verdict.Kind.FINE, fire.getKind());

		assertNull(advisor.verdict(TrainingGoal.NONE, MAXED, 6, 5, 95, "Smoke devils"));
		assertNull("Turael doesn't give smoke devils", advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 1, 95, null));
	}

	@Test
	public void konarCountsOnlyHerBarragePlaces()
	{
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, 8, MAXED, 6);
		GoalAdvisor.TaskOdds fire = p.getDoTasks().stream().filter(t -> t.getTask().equals("Fire giants")).findFirst().get();
		assertEquals(1.0 / 7, fire.getShare(), EPS);
		GoalAdvisor.TaskOdds smoke = p.getDoTasks().stream().filter(t -> t.getTask().equals("Smoke devils")).findFirst().get();
		assertEquals(1, smoke.getShare(), EPS);
		double left = p.getDoTasks().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum()
			+ p.getSkips().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum();
		double doWeight = p.getDoTasks().stream().mapToDouble(t -> t.getWeight() * t.getShare()).sum();
		assertEquals(doWeight / left, p.getDoChance(), EPS);

		GoalAdvisor.Verdict tower = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 8, 52, "Nechryael", "Slayer Tower");
		assertEquals(GoalAdvisor.Verdict.Kind.SKIP, tower.getKind());
		GoalAdvisor.Verdict catacombs = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, 8, 52, "Nechryael",
			"Catacombs of Kourend");
		assertEquals(GoalAdvisor.Verdict.Kind.DO, catacombs.getKind());
		// Other masters don't pick places
		assertEquals(1, advisor.plan(TrainingGoal.ICE_BARRAGE, 5, MAXED, 6).getDoTasks().stream()
			.mapToDouble(GoalAdvisor.TaskOdds::getShare).min().getAsDouble(), EPS);
	}

	@Test
	public void unknownLevelsMeetEverything()
	{
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, 5, PlayerLevels.UNKNOWN, 6);
		assertTrue(p.isUsable());
		assertTrue(p.getLeftOut().stream().allMatch(GoalAdvisor.LeftOut::isUnlock));
	}

	@Test
	public void percentFormatting()
	{
		assertEquals("31%", GoalAdvisor.percent(0.314));
		assertEquals("0.5%", GoalAdvisor.percent(0.005));
		assertEquals("0%", GoalAdvisor.percent(0));
	}
}
