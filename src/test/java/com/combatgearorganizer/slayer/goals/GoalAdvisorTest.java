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
			if (goal != TrainingGoal.NONE && !goal.isDynamic())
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
	public void mazchnaBoostingBlocksWikiSlowTasksAndRanksCleanly()
	{
		GoalAdvisor.MasterPlan p7 = advisor.plan(TrainingGoal.SLAYER_POINTS, SlayerMasters.MAZCHNA, MAXED, 7);
		assertEquals(7, p7.getBlocks().size());
		Set<String> blocked = p7.getBlocks().stream().map(GoalAdvisor.TaskOdds::getTask).collect(Collectors.toSet());
		assertTrue(blocked.contains("Shades"));
		assertTrue(blocked.contains("Mogres"));
		assertTrue(blocked.contains("Wall beasts"));
		assertTrue(blocked.contains("Killerwatts"));
		assertTrue(blocked.contains("Rockslugs"));
		assertTrue(blocked.contains("Cockatrice"));
		assertTrue(blocked.contains("Cave slimes"));
		assertEquals(1.0, p7.getDoChance(), EPS);
		assertEquals(0.0, p7.getSkipsPerTask(), EPS);
		assertTrue(p7.getNetPoints() > 10.0);
		assertNotNull(p7.getNote());
		assertTrue(p7.getNote().contains("660 pts/50"));

		// With 6 slots, only Killerwatts (lowest weight among the 7) remains as a skip
		GoalAdvisor.MasterPlan p6 = advisor.plan(TrainingGoal.SLAYER_POINTS, SlayerMasters.MAZCHNA, MAXED, 6);
		assertEquals(1, p6.getSkips().size());
		assertEquals("Killerwatts", p6.getSkips().get(0).getTask());
		assertTrue(p6.getNetPoints() > 9.0);
	}

	@Test
	public void boostingCalloutTracksStreakMilestonesAndDiaries()
	{
		// Logged out: overview
		GoalAdvisor.BoostingCallout loggedOut = advisor.boostingCallout(PlayerLevels.UNKNOWN, 0);
		assertFalse(loggedOut.isMilestone());
		assertFalse(loggedOut.isWarning());
		assertTrue(loggedOut.getText().contains("49 Mazchna"));

		// Tasks 1-4 give 0 points
		PlayerLevels streak2 = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 100, 7, 2, 0, false,
			Collections.emptySet(), Collections.emptySet());
		GoalAdvisor.BoostingCallout early = advisor.boostingCallout(streak2, 0);
		assertTrue(early.isWarning());
		assertTrue(early.getText().contains("tasks 1-4 give 0 pts"));

		// 10th task offers Konar (90 pts) or Mazchna (30 pts) for 49+1
		PlayerLevels streak9 = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 100, 7, 9, 0, false,
			Collections.emptySet(), Collections.emptySet());
		GoalAdvisor.BoostingCallout tenth = advisor.boostingCallout(streak9, 0);
		assertTrue(tenth.isMilestone());
		assertFalse(tenth.isWarning());
		assertTrue(tenth.getText(), tenth.getText().contains("#10 (5x)"));
		assertTrue(tenth.getText(), tenth.getText().contains("Konar (90 pts)"));
		assertTrue(tenth.getText(), tenth.getText().contains("Mazchna (30 pts)"));

		// 50th task with Elite Kourend Diary -> 300 pts at Konar
		PlayerLevels streak49Elite = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 7, 49, 12, false,
			Collections.emptySet(), Collections.emptySet());
		GoalAdvisor.BoostingCallout fiftieth = advisor.boostingCallout(streak49Elite, 0);
		assertTrue(fiftieth.isMilestone());
		assertFalse(fiftieth.isWarning());
		assertTrue(fiftieth.getText(), fiftieth.getText().contains("#50 (15x): go to Konar for 300 pts!"));
		assertTrue(fiftieth.getTooltip(), fiftieth.getTooltip().contains("690 pts/50"));
		assertTrue(fiftieth.getTooltip(), fiftieth.getTooltip().contains("Wilderness streak: 12"));

		// Active Turael task on #50 warns about 0 pts; active Konar task confirms +300 pts
		GoalAdvisor.BoostingCallout turael50 = advisor.boostingCallout(streak49Elite, SlayerMasters.TURAEL);
		assertTrue(turael50.isMilestone());
		assertTrue(turael50.isWarning());
		assertTrue(turael50.getText(), turael50.getText().contains("0 pts"));
		GoalAdvisor.BoostingCallout konar50 = advisor.boostingCallout(streak49Elite, SlayerMasters.KONAR);
		assertTrue(konar50.isMilestone());
		assertFalse(konar50.isWarning());
		assertTrue(konar50.getText(), konar50.getText().contains("+300 pts"));

		// Filler task shows actual upcoming milestone numbers (and deduplicates when next 10th is also 50th)
		PlayerLevels streak44 = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 500, 7, 44, 0, false,
			Collections.emptySet(), Collections.emptySet());
		GoalAdvisor.BoostingCallout filler44 = advisor.boostingCallout(streak44, 0);
		assertFalse(filler44.isMilestone());
		assertTrue(filler44.getText(), filler44.getText().contains("5 to #50"));
		assertFalse(filler44.getText(), filler44.getText().contains("#10"));
		assertTrue(filler44.getText(), filler44.getText().contains("Mazchna"));

		PlayerLevels streak103 = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 500, 7, 103, 0, false,
			Collections.emptySet(), Collections.emptySet());
		GoalAdvisor.BoostingCallout filler103 = advisor.boostingCallout(streak103, 0);
		assertTrue(filler103.getText(), filler103.getText().contains("6 to #110, 46 to #150"));

		// Low combat player (60 combat, can't use Konar/Chaeldar) falls back to Vannaka (8 * 15 = 120 pts)
		PlayerLevels lowCombat49 = PlayerLevels.of(40, 60, 1, 40, 67, 50, false, 0, 100, 3, 49, 0, true,
			Collections.singleton("PRIEST_IN_PERIL"), Collections.emptySet());
		GoalAdvisor.BoostingCallout low50 = advisor.boostingCallout(lowCombat49, 0);
		assertTrue(low50.getText(), low50.getText().contains("Vannaka for 120 pts!"));
	}

	@Test
	public void liveUnlocksAndPerMasterBlockListsAreApplied()
	{
		// 1. Live unlocks: Hot stuff adds TzHaar to Duradel, Stop the Wyvern removes Fossil Island wyverns,
		// and turning I Wildy More Slayer OFF removes Krystilia's 4 extra barrage tasks.
		Set<String> unlocks = new HashSet<>(java.util.Arrays.asList("Hot stuff", PlayerLevels.STOP_THE_WYVERN));
		Map<Integer, Set<Integer>> blocks = new HashMap<>();
		// Block Metal dragons (127, recommended) and Dust devils (49, a BEST barrage task!) at Duradel
		blocks.put(SlayerMasters.DURADEL, new HashSet<>(java.util.Arrays.asList(127, 49)));

		PlayerLevels live = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 7, 50, 0, false,
			Collections.emptySet(), Collections.emptySet(), true, unlocks, blocks);

		GoalAdvisor.MasterPlan duradel = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.DURADEL, live, 0);
		assertTrue(duradel.isLiveBlocksKnown());
		assertTrue("TzHaar unlocked via Hot stuff",
			duradel.getDoTasks().stream().anyMatch(t -> t.getTask().equals("TzHaar")));
		assertTrue("Fossil Island wyverns removed by Stop the Wyvern",
			duradel.getSkips().stream().noneMatch(t -> t.getTask().equals("Fossil Island wyverns"))
				&& duradel.getBlocks().stream().noneMatch(t -> t.getTask().equals("Fossil Island wyverns")));
		assertEquals("Metal dragons matched in recommended blocks", 1, duradel.getMatchedBlocks());
		assertEquals("Dust devils flagged to unblock", 1, duradel.getBlockedDoTasks().size());
		assertEquals("Dust devils", duradel.getBlockedDoTasks().get(0).getTask());
		assertTrue("Plan improves odds over current blocks", duradel.getDoChance() > duradel.getCurrentDoChance());

		// Krystilia without "I Wildy More Slayer" toggled on moves Dust devils to leftOut with free toggle hint
		GoalAdvisor.MasterPlan krystiliaOff = advisor.plan(TrainingGoal.ICE_BARRAGE, SlayerMasters.KRYSTILIA, live, 0);
		assertTrue(krystiliaOff.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Dust devils")));
		assertTrue(krystiliaOff.getLeftOut().stream()
			.anyMatch(l -> l.getTask().equals("Dust devils") && l.getWhy().contains("free")));
	}

	@Test
	public void huntSpecificTaskRanksMastersAndSurfacesUnlocks()
	{
		// 1. Hunting Lizardmen with sustainPoints=true (default): only the 4 masters that assign Lizardmen,
		// ranked by exact target roll chance (idealChance), with quick filler tasks rated OK so points stay healthy!
		List<GoalAdvisor.MasterPlan> lizardPlans = advisor.plans(TrainingGoal.HUNT_TASK, "Lizardmen", true, MAXED, 6);
		assertEquals(4, lizardPlans.size());
		Set<String> lizardMasters = lizardPlans.stream().map(p -> p.getMaster().getMaster()).collect(Collectors.toSet());
		assertTrue(lizardMasters.contains("Konar"));
		assertTrue(lizardMasters.contains("Duradel"));
		assertTrue(lizardMasters.contains("Nieve"));
		assertTrue(lizardMasters.contains("Chaeldar"));
		for (int i = 1; i < lizardPlans.size(); i++)
		{
			assertTrue(lizardPlans.get(i - 1).getIdealChance() >= lizardPlans.get(i).getIdealChance());
		}
		GoalAdvisor.MasterPlan best = lizardPlans.get(0);
		assertEquals("Lizardmen", best.getDoTasks().get(0).getTask());
		assertEquals(GoalAdvisor.Rating.BEST, best.getDoTasks().get(0).getRating());
		assertTrue("Quick point-sustaining fillers should be included as OK",
			best.getDoTasks().stream().anyMatch(t -> t.getRating() == GoalAdvisor.Rating.OK));
		assertEquals(6, best.getBlocks().size());
		assertTrue(best.getBlocks().stream().noneMatch(b -> b.getTask().equals("Lizardmen")));
		assertEquals("Reptile got ripped", best.getTargetUnlockNeeded());

		// Pure target-only mode (sustainPoints=false): ONLY Lizardmen in Do, much lower netPoints
		GoalAdvisor.MasterPlan pureOnly = advisor.plan(TrainingGoal.HUNT_TASK, "Lizardmen", false,
			best.getMaster().getId(), MAXED, 6);
		assertEquals(1, pureOnly.getDoTasks().size());
		assertEquals("Lizardmen", pureOnly.getDoTasks().get(0).getTask());
		assertTrue("Doing quick fillers should give much better net points than skipping everything else",
			best.getNetPoints() > pureOnly.getNetPoints() + 100);

		// With Reptile got ripped unlocked, targetUnlockNeeded clears
		PlayerLevels unlocked = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 7, 50, 0, false,
			Collections.emptySet(), Collections.emptySet(), true,
			Collections.singleton("Reptile got ripped"), Collections.emptyMap());
		GoalAdvisor.MasterPlan duradelUnlocked = advisor.plan(TrainingGoal.HUNT_TASK, "Lizardmen", true,
			SlayerMasters.DURADEL, unlocked, 0);
		assertNull(duradelUnlocked.getTargetUnlockNeeded());
		assertEquals("Lizardmen", duradelUnlocked.getDoTasks().get(0).getTask());

		// Live verdicts: target -> DO, quick filler -> FINE ("quick filler"), heaviest slow -> BLOCK, wrong master -> switch
		GoalAdvisor.Verdict vDo = advisor.verdict(TrainingGoal.HUNT_TASK, "Lizardmen", true, unlocked, 0,
			SlayerMasters.DURADEL, 90, "Lizardmen", null);
		assertEquals(GoalAdvisor.Verdict.Kind.DO, vDo.getKind());
		assertTrue(vDo.getText(), vDo.getText().contains("Hunt Lizardmen: do it"));

		GoalAdvisor.Verdict vFiller = advisor.verdict(TrainingGoal.HUNT_TASK, "Lizardmen", true, unlocked, 0,
			SlayerMasters.DURADEL, 27, "Black dragons", null);
		assertEquals(GoalAdvisor.Verdict.Kind.FINE, vFiller.getKind());
		assertTrue(vFiller.getText(), vFiller.getText().contains("quick filler"));

		GoalAdvisor.Verdict vBlock = advisor.verdict(TrainingGoal.HUNT_TASK, "Lizardmen", true, unlocked, 0,
			SlayerMasters.DURADEL, 127, "Metal dragons", null);
		assertEquals(GoalAdvisor.Verdict.Kind.BLOCK, vBlock.getKind());

		GoalAdvisor.Verdict vWrongMaster = advisor.verdict(TrainingGoal.HUNT_TASK, "Lizardmen", true, unlocked, 0,
			SlayerMasters.TURAEL, 8, "Bats", null);
		assertEquals(GoalAdvisor.Verdict.Kind.SKIP, vWrongMaster.getKind());
		assertTrue(vWrongMaster.getText(), vWrongMaster.getText().contains("switch master"));
		assertTrue(vWrongMaster.getTooltip(), vWrongMaster.getTooltip().contains("doesn't assign Lizardmen"));

		// 2. Hunting Hydras: only Konar and Mortimer; low Slayer level marks Hydras as Can't get yet (idealChance == 0)
		List<GoalAdvisor.MasterPlan> hydraPlans = advisor.plans(TrainingGoal.HUNT_TASK, "Hydras", true,
			PlayerLevels.of(80, 126, 99, 99, 99, 99), 6);
		assertEquals(2, hydraPlans.size());
		assertEquals(0.0, hydraPlans.get(0).getIdealChance(), EPS);
		assertTrue(hydraPlans.get(0).getLeftOut().stream()
			.anyMatch(l -> l.getTask().equals("Hydras") && l.getWhy().equals("Needs 95 Slayer")));

		// 3. Hunting Basilisks without Basilocked: masters that don't require Basilocked rank ahead when logged in
		PlayerLevels noBasilocked = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 7, 50, 0, false,
			Collections.emptySet(), Collections.emptySet(), true, Collections.emptySet(), Collections.emptyMap());
		List<GoalAdvisor.MasterPlan> basiliskPlans = advisor.plans(TrainingGoal.HUNT_TASK, "Basilisks", true,
			noBasilocked, 0);
		assertNull("First master should not require Basilocked when player doesn't have it",
			basiliskPlans.get(0).getTargetUnlockNeeded());
		assertTrue(basiliskPlans.stream().anyMatch(p -> "Basilocked".equals(p.getTargetUnlockNeeded())));
	}

	@Test
	public void profitGoalGatesVariantDependentTasksByQuestAndSlayerLevel()
	{
		// 75 Slayer with Shilo Village + DS1 + Priest in Peril, but NO MM2, DS2, WGS, SotF, or 91 Slayer
		Set<String> basicQuests = new HashSet<>(java.util.Arrays.asList("SHILO_VILLAGE", "DRAGON_SLAYER_I", "PRIEST_IN_PERIL"));
		PlayerLevels midLevel = PlayerLevels.of(75, 105, 1, 75, 80, 70, false, 0, 300, 6, 30, 0, true,
			basicQuests, basicQuests);
		GoalAdvisor.MasterPlan duradel = advisor.plan(TrainingGoal.PROFIT, SlayerMasters.DURADEL, midLevel, 0);
		// Hellhounds (91 Slayer Cerberus), Black demons (MM2), Greater demons (WGS), Blue/Metal dragons (DS2)
		// should NOT be recommended as DO tasks for this mid-level account; they appear under Can't get yet!
		assertTrue(duradel.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Hellhounds")));
		assertTrue(duradel.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Black demons")));
		assertTrue(duradel.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Greater demons")));
		assertTrue(duradel.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Blue dragons")));
		assertTrue(duradel.getDoTasks().stream().noneMatch(t -> t.getTask().equals("Metal dragons")));
		// Gargoyles (75 Slayer, no quest lock) SHOULD still be recommended!
		assertTrue(duradel.getDoTasks().stream().anyMatch(t -> t.getTask().equals("Gargoyles")));
		assertTrue(duradel.getLeftOut().stream().anyMatch(l -> l.getTask().equals("Hellhounds")
			&& l.getWhy().contains("91 Slayer")));
		assertTrue(duradel.getLeftOut().stream().anyMatch(l -> l.getTask().equals("Black demons")
			&& l.getWhy().contains("Monkey Madness II")));
		assertTrue(duradel.getLeftOut().stream().anyMatch(l -> l.getTask().equals("Blue dragons")
			&& l.getWhy().contains("Dragon Slayer II")));
	}

	@Test
	public void percentFormatting()
	{
		assertEquals("31%", GoalAdvisor.percent(0.314));
		assertEquals("0.5%", GoalAdvisor.percent(0.005));
		assertEquals("0%", GoalAdvisor.percent(0));
	}

	@Test
	public void shoppingPlanTotalsRemainingBlocksAndUnlockAgainstLivePoints()
	{
		// Hunting Lizardmen at Duradel without Reptile got ripped (75 pts) and with 2 of 6 blocks already set
		GoalAdvisor.MasterPlan base = advisor.plan(TrainingGoal.HUNT_TASK, "Lizardmen", true,
			SlayerMasters.DURADEL, MAXED, 6);
		Set<Integer> alreadyBlocked = new HashSet<>();
		alreadyBlocked.add(base.getBlocks().get(0).getTaskId());
		alreadyBlocked.add(base.getBlocks().get(1).getTaskId());
		Map<Integer, Set<Integer>> liveBlocks = Collections.singletonMap(SlayerMasters.DURADEL, alreadyBlocked);

		// Short on points (100 pts vs 4 remaining blocks * 100 + 75 unlock = 475 pts -> deficit 375 pts)
		PlayerLevels shortPts = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 100, 6, 50, 0, false,
			Collections.emptySet(), Collections.emptySet(), true, Collections.emptySet(), liveBlocks);
		GoalAdvisor.MasterPlan planShort = advisor.plan(TrainingGoal.HUNT_TASK, "Lizardmen", true,
			SlayerMasters.DURADEL, shortPts, 0);
		GoalAdvisor.ShoppingPlan shopShort = advisor.shoppingPlan(planShort, shortPts);
		assertEquals(4, shopShort.getBlocksRemaining());
		assertEquals(400, shopShort.getBlockPoints());
		assertEquals("Reptile got ripped", shopShort.getUnlockNeeded());
		assertEquals(75, shopShort.getUnlockPoints());
		assertEquals(475, shopShort.getTotalCost());
		assertEquals(375, shopShort.getDeficit());
		assertTrue(shopShort.getMazchnaTasks() > 0);
		assertTrue(shopShort.summaryLine(), shopShort.summaryLine().contains("Plan cost: 475 pts (need 375 more"));
		assertTrue(shopShort.tooltip(), shopShort.tooltip().contains("Reptile got ripped"));

		// Enough points -> ready!
		PlayerLevels rich = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 600, 6, 50, 0, false,
			Collections.emptySet(), Collections.emptySet(), true, Collections.emptySet(), liveBlocks);
		GoalAdvisor.ShoppingPlan shopReady = advisor.shoppingPlan(
			advisor.plan(TrainingGoal.HUNT_TASK, "Lizardmen", true, SlayerMasters.DURADEL, rich, 0), rich);
		assertEquals(0, shopReady.getDeficit());
		assertTrue(shopReady.summaryLine(), shopReady.summaryLine().contains("ready!"));

		// All blocks already set + unlock owned -> nothing left to buy (summaryLine is null)
		Set<Integer> allBlocked = base.getBlocks().stream().map(GoalAdvisor.TaskOdds::getTaskId)
			.collect(Collectors.toSet());
		PlayerLevels done = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 50, 6, 50, 0, false,
			Collections.emptySet(), Collections.emptySet(), true,
			Collections.singleton("Reptile got ripped"),
			Collections.singletonMap(SlayerMasters.DURADEL, allBlocked));
		GoalAdvisor.ShoppingPlan shopDone = advisor.shoppingPlan(
			advisor.plan(TrainingGoal.HUNT_TASK, "Lizardmen", true, SlayerMasters.DURADEL, done, 0), done);
		assertEquals(0, shopDone.getTotalCost());
		assertNull(shopDone.summaryLine());
	}
}
