package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.slayer.SlayerLocationData;
import com.combatgearorganizer.slayer.SlayerMasters;
import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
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
			assertEquals(m.getMaster(), id == SlayerMasters.MORTIMER ? 2 : 7, m.getBlockSlots());
			Set<String> seen = new HashSet<>();
			for (GoalData.Task t : m.getTasks())
			{
				assertTrue(m.getMaster() + " " + t.getTask(), t.getWeight() > 0);
				assertTrue(m.getMaster() + " lists " + t.getTask() + " twice", seen.add(t.getTask()));
			}
		}
		assertEquals(2, data.master(SlayerMasters.MORTIMER).getBlockSlots());
		assertEquals(2, data.master(SlayerMasters.MORTIMER).getChoices());
		assertEquals(100, data.master(SlayerMasters.MORTIMER).getSkipCost());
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
				assertTrue(g.getKey() + " " + r.getTask(), assigned.contains(r.getTask()));
				assertTrue(g.getKey() + " " + r.getTask(), GoalAdvisor.Rating.of(r.getRating()).isDo());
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
	public void blocksRaiseTheChanceAndHonorSevenSlots()
	{
		for (TrainingGoal goal : TrainingGoal.values())
		{
			if (goal == TrainingGoal.NONE)
			{
				continue;
			}
			for (GoalAdvisor.MasterPlan p : advisor.plans(goal, MAXED, 7))
			{
				int slots = Math.min(7, p.getMaster().getBlockSlots());
				assertTrue(p.getBlocks().size() <= slots);
				assertTrue(p.getDoChance() + EPS >= p.getDoChanceNoBlocks());
				double sum = p.getDoTasks().stream().mapToDouble(GoalAdvisor.TaskOdds::getChance).sum()
					+ p.getSkips().stream().mapToDouble(GoalAdvisor.TaskOdds::getChance).sum();
				if (sum > 0)
				{
					assertEquals(p.getMaster().getMaster(), 1, sum, 1e-6);
				}
			}
		}
		// 7 slots with Elite Lumbridge Diary actually blocks 7 tasks at Duradel (not clamped to 6)
		GoalAdvisor.MasterPlan duradel7 = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, MAXED, 7);
		assertEquals(7, duradel7.getBlocks().size());
	}

	@Test
	public void duradelWithSixBlocksByHand()
	{
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, MAXED, 6);
		// Duradel's pool without unlock tasks: 327 - 5 - 8 - 7 - 12 - 7 - 10 - 8 - 10 - 8 - 8 = 244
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
	public void mortimerOffersTwoOrThreeDistinctChoicesWithoutReplacement()
	{
		GoalAdvisor.MasterPlan p2 = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.MORTIMER, MAXED, 6);
		assertEquals(2, p2.getBlocks().size());
		assertEquals(2, p2.getChoices());
		double single = p2.getDoTasks().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum()
			/ (double) (p2.getDoTasks().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum()
			+ p2.getSkips().stream().mapToInt(GoalAdvisor.TaskOdds::getWeight).sum());
		// Sampling without replacement strictly increases hit chance over with-replacement 1 - (1 - p)^2
		double withReplacement = 1 - (1 - single) * (1 - single);
		assertTrue(p2.getDoChance() > withReplacement);
		assertEquals(-100 * (1 - p2.getDoChance()) / p2.getDoChance(), p2.getNetPoints(), EPS);

		PlayerLevels mortimer50 = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 50, 500, 7, false,
			Collections.emptySet(), Collections.emptySet());
		GoalAdvisor.MasterPlan p3 = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.MORTIMER, mortimer50, 0);
		assertEquals(3, p3.getChoices());
		assertTrue(p3.getDoChance() > p2.getDoChance());
	}

	@Test
	public void ninetyNineSlayerBypassesMasterCombatRequirements()
	{
		PlayerLevels pure99 = PlayerLevels.of(99, 75, 1, 1, 94, 50);
		assertTrue(advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, pure99, 6).isUsable());
		assertTrue(advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.MORTIMER, pure99, 6).isUsable());

		PlayerLevels low = PlayerLevels.of(60, 90, 1, 70, 94, 50);
		GoalAdvisor.MasterPlan duradel = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, low, 6);
		assertFalse(duradel.isUsable());
		assertEquals("Needs 100 combat", duradel.getWhyNot());
		GoalAdvisor.MasterPlan nieve = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.NIEVE, low, 6);
		assertTrue(nieve.isUsable());
		assertTrue(nieve.getLeftOut().stream().anyMatch(l -> l.getTask().equals("Smoke devils") && l.getWhy().equals("Needs 93 Slayer")));
		assertTrue(nieve.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Nechryael")));
	}

	@Test
	public void questsAndDiariesAndAutoSlotsAreApplied()
	{
		// No Dragon Slayer I started -> dragon tasks leave Duradel's pool (no Metal dragons in blocks!)
		PlayerLevels noDs1 = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 420,
			PlayerLevels.blockSlotsFor(300, true), true, Collections.singleton("SHILO_VILLAGE"), Collections.emptySet());
		GoalAdvisor.MasterPlan duradel = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, noDs1, 0);
		assertTrue(duradel.isUsable());
		assertTrue(duradel.getBlocks().stream().noneMatch(b -> b.getTask().equals("Metal dragons")));
		assertEquals(7, GoalAdvisor.effectiveBlockSlots(0, noDs1));

		// Elite Kourend Diary raises Konar's base points from 18 to 20
		GoalAdvisor.MasterPlan konarBase = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.KONAR, MAXED, 6);
		GoalAdvisor.MasterPlan konarElite = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.KONAR, noDs1, 6);
		assertEquals(18, konarBase.getBasePoints());
		assertEquals(20, konarElite.getBasePoints());
	}

	@Test
	public void krystiliaIncludesWildernessCaveBarrageTasksAndIgnoresCombat()
	{
		PlayerLevels lowCombat = PlayerLevels.of(99, 3, 1, 1, 94, 1);
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.KRYSTILIA, lowCombat, 6);
		assertTrue(p.isUsable());
		assertTrue(p.getDoTasks().stream().anyMatch(t -> t.getTask().equals("Bandits")));
		assertTrue(p.getDoTasks().stream().anyMatch(t -> t.getTask().equals("Greater demons")));
		assertTrue(p.getDoTasks().stream().anyMatch(t -> t.getTask().equals("Black demons")));
		// Bandits are only rated for Krystilia
		assertTrue(advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.NIEVE, MAXED, 6).getDoTasks().stream()
			.noneMatch(t -> t.getTask().equals("Bandits")));
	}

	@Test
	public void verdictsAndKonarPlaces()
	{
		GoalAdvisor.Verdict smoke = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.DURADEL, 95, "Smoke devils");
		assertEquals(GoalAdvisor.Verdict.Kind.DO, smoke.getKind());
		assertTrue(smoke.getText(), smoke.getText().contains("do it (150k XP/h)"));

		GoalAdvisor.Verdict metal = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.DURADEL, 127, "Metal dragons");
		assertEquals(GoalAdvisor.Verdict.Kind.BLOCK, metal.getKind());
		assertTrue(metal.getText(), metal.getText().contains("skip (30 pts), or block"));

		GoalAdvisor.Verdict elves = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.DURADEL, 56, "Elves");
		assertEquals(GoalAdvisor.Verdict.Kind.SKIP, elves.getKind());

		GoalAdvisor.Verdict fire = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.DURADEL, 16, "Fire giants");
		assertEquals(GoalAdvisor.Verdict.Kind.FINE, fire.getKind());

		assertNull(advisor.verdict(TrainingGoal.NONE, MAXED, 6, SlayerMasters.DURADEL, 95, "Smoke devils"));
		assertNull("Turael doesn't give smoke devils", advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.TURAEL, 95, null));

		// Konar counts only her barrage places, and Fire giants (6/7 bad places = 7.71 skip weight) can be blocked
		GoalAdvisor.Verdict tower = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.KONAR, 52, "Nechryael", "Slayer Tower");
		assertEquals(GoalAdvisor.Verdict.Kind.SKIP, tower.getKind());
		GoalAdvisor.Verdict catacombs = advisor.verdict(TrainingGoal.ICE_BARRAGE, MAXED, 6, SlayerMasters.KONAR, 52, "Nechryael",
			"Catacombs of Kourend");
		assertEquals(GoalAdvisor.Verdict.Kind.DO, catacombs.getKind());
	}

	@Test
	public void unknownLevelsMeetEverything()
	{
		GoalAdvisor.MasterPlan p = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, PlayerLevels.UNKNOWN, 6);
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
