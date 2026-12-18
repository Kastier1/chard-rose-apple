package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.CombatGearOrganizerConfig;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.slayer.SlayerPluginService;

/**
 * Feeds the Goal tab: reads the player's levels, diaries, quests, Slayer points, Mortimer count and current task on
 * the client thread, and hands the panel a new {@link GoalPanel.State} only when something it depends on changed.
 * Short-circuits when no training goal is picked so there is zero per-tick work while unused.
 */
@Slf4j
public class GoalWatch
{
	/** Refresh CS2 Quest.getState checks at most once every 25 ticks (and right after login). */
	private static final int QUEST_CHECK_INTERVAL = 25;

	@Inject
	private Client client;

	@Inject
	private CombatGearOrganizerConfig config;

	@Inject
	private ConfigManager configManager;

	@Inject
	private SlayerPluginService slayerPluginService;

	@Inject
	private Gson gson;

	/** Parsed once: turning the plugin off and on doesn't re-parse slayer_goals.json on the Swing thread. */
	private GoalData loadedData;
	private Set<String> trackedQuests = Collections.emptySet();
	private volatile GoalAdvisor advisor;
	private volatile GoalPanel panel;
	private volatile boolean active;
	/** Told what the goal says about the current task (null for nothing), on the Swing thread. */
	private Consumer<GoalAdvisor.Verdict> onVerdict = v -> { };
	/** Last state handed to the panel. Client thread. */
	private GoalPanel.State shown;
	/** Cached quest completion sets to avoid running CS2 scripts every tick. Client thread. */
	private boolean questsKnown;
	private Set<String> finishedQuests = Collections.emptySet();
	private Set<String> startedQuests = Collections.emptySet();
	private int questTicksLeft;
	private GameState lastGameState = GameState.UNKNOWN;

	/** Builds the panel. Null if the bundled data can't be read. Swing thread. */
	public GoalPanel start(Consumer<GoalAdvisor.Verdict> onVerdict)
	{
		this.onVerdict = onVerdict;
		shown = null;
		active = true;
		try
		{
			if (loadedData == null)
			{
				loadedData = GoalData.load(gson);
				trackedQuests = collectTrackedQuests(loadedData);
			}
			advisor = new GoalAdvisor(loadedData);
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Couldn't read the training goal data", e);
			advisor = null;
			panel = null;
			active = false;
			return null;
		}
		GoalPanel built = new GoalPanel(advisor, goal ->
			configManager.setConfiguration(CombatGearOrganizerConfig.GROUP, CombatGearOrganizerConfig.TRAINING_GOAL_KEY,
				goal));
		built.update(new GoalPanel.State(config.trainingGoal(), PlayerLevels.UNKNOWN, config.blockSlots(), 0, 0, null,
			null));
		panel = built;
		return built;
	}

	public void stop()
	{
		active = false;
		panel = null;
		advisor = null;
		shown = null;
		questsKnown = false;
		finishedQuests = Collections.emptySet();
		startedQuests = Collections.emptySet();
		questTicksLeft = 0;
	}

	/** Client thread. */
	public void onGameTick()
	{
		if (!active || config.trainingGoal() == TrainingGoal.NONE)
		{
			return;
		}
		update();
	}

	/** After a setting changed: the goal or block slots. Client thread. */
	public void onConfigChanged()
	{
		update();
	}

	/** Client thread. */
	public void update()
	{
		final GoalPanel p = panel;
		final GoalAdvisor adv = advisor;
		if (!active || p == null || adv == null)
		{
			return;
		}
		GoalPanel.State state = read(adv);
		if (state.equals(shown))
		{
			return;
		}
		shown = state;
		GoalAdvisor.Verdict verdict = state.getGoal() != TrainingGoal.NONE && state.getMasterId() > 0
			? adv.verdict(state.getGoal(), state.getLevels(), state.getBlockSlots(), state.getMasterId(),
				state.getTaskId(), state.getTaskName(), state.getKonarArea())
			: null;
		SwingUtilities.invokeLater(() ->
		{
			if (!active || panel != p)
			{
				return;
			}
			p.update(state);
			onVerdict.accept(verdict);
		});
	}

	private GoalPanel.State read(GoalAdvisor adv)
	{
		TrainingGoal goal = config.trainingGoal();
		int slots = config.blockSlots();
		GameState gs = client.getGameState();
		if (gs != GameState.LOGGED_IN)
		{
			if (gs == GameState.LOGIN_SCREEN)
			{
				questsKnown = false;
				finishedQuests = Collections.emptySet();
				startedQuests = Collections.emptySet();
				questTicksLeft = 0;
			}
			lastGameState = gs;
			return new GoalPanel.State(goal, PlayerLevels.UNKNOWN, slots, 0, 0, null, null);
		}
		if (goal == TrainingGoal.NONE)
		{
			lastGameState = gs;
			return new GoalPanel.State(goal, PlayerLevels.UNKNOWN, slots, 0, 0, null, null);
		}
		if (lastGameState != GameState.LOGGED_IN && lastGameState != GameState.LOADING)
		{
			questTicksLeft = 0;
		}
		lastGameState = gs;
		refreshQuestsIfDue();

		Player me = client.getLocalPlayer();
		int combat = me != null ? me.getCombatLevel() : -1;
		int qp = client.getVarpValue(VarPlayerID.QP);
		boolean lumbridgeElite = client.getVarbitValue(VarbitID.LUMBRIDGE_DIARY_ELITE_COMPLETE) == 1;
		boolean kourendElite = client.getVarbitValue(VarbitID.KOUREND_DIARY_ELITE_COMPLETE) == 1;
		int slayerPoints = client.getVarbitValue(VarbitID.SLAYER_POINTS);
		int slayerStreak = client.getVarbitValue(VarbitID.SLAYER_TASKS_COMPLETED);
		int wildernessStreak = client.getVarbitValue(VarbitID.SLAYER_WILDERNESS_TASKS_COMPLETED);
		int mortimerTasks = client.getVarpValue(VarPlayerID.SLAYER_MORTIMER_TASKS_COMPLETED);
		int autoSlots = PlayerLevels.blockSlotsFor(qp, lumbridgeElite);

		PlayerLevels levels = PlayerLevels.of(
			client.getRealSkillLevel(Skill.SLAYER),
			combat,
			sailing(),
			client.getRealSkillLevel(Skill.DEFENCE),
			client.getRealSkillLevel(Skill.MAGIC),
			client.getRealSkillLevel(Skill.FIREMAKING),
			kourendElite,
			mortimerTasks,
			slayerPoints,
			autoSlots,
			slayerStreak,
			wildernessStreak,
			questsKnown,
			finishedQuests,
			startedQuests);

		if (client.getVarpValue(VarPlayerID.SLAYER_COUNT) <= 0)
		{
			return new GoalPanel.State(goal, levels, slots, 0, 0, null, null);
		}
		int masterId = client.getVarbitValue(VarbitID.SLAYER_MASTER);
		int taskId = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
		String name = adv.getData().taskName(taskId);
		if (name == null || name.isEmpty())
		{
			name = slayerPluginService.getTask();
		}
		String area = client.getVarpValue(VarPlayerID.SLAYER_AREA) > 0 ? slayerPluginService.getTaskLocation() : null;
		return new GoalPanel.State(goal, levels, slots, masterId, taskId, name == null || name.isEmpty() ? null : name,
			area == null || area.isEmpty() ? null : area);
	}

	private void refreshQuestsIfDue()
	{
		if (questTicksLeft > 0)
		{
			questTicksLeft--;
			return;
		}
		questTicksLeft = QUEST_CHECK_INTERVAL;
		Set<String> finished = new HashSet<>();
		Set<String> started = new HashSet<>();
		for (String name : trackedQuests)
		{
			try
			{
				QuestState st = Quest.valueOf(name).getState(client);
				if (st == QuestState.FINISHED)
				{
					finished.add(name);
				}
				else if (st == QuestState.IN_PROGRESS)
				{
					started.add(name);
				}
			}
			catch (IllegalArgumentException e)
			{
				log.debug("Unknown quest {} in goal data", name);
			}
		}
		finishedQuests = finished;
		startedQuests = started;
		questsKnown = true;
	}

	private static Set<String> collectTrackedQuests(GoalData data)
	{
		Set<String> quests = new HashSet<>();
		quests.add("DESERT_TREASURE_I");
		for (GoalData.Master m : data.getMasters())
		{
			if (m.getQuestsFinished() != null)
			{
				quests.addAll(m.getQuestsFinished());
			}
			if (m.getQuestsStarted() != null)
			{
				quests.addAll(m.getQuestsStarted());
			}
			for (GoalData.Task t : m.getTasks())
			{
				if (t.getQuestsFinished() != null)
				{
					quests.addAll(t.getQuestsFinished());
				}
				if (t.getQuestsStarted() != null)
				{
					quests.addAll(t.getQuestsStarted());
				}
				if (t.getQuestsAny() != null)
				{
					quests.addAll(t.getQuestsAny());
				}
			}
		}
		return Collections.unmodifiableSet(quests);
	}

	/** Sailing by name, so the plugin still builds against a RuneLite without it. -1 when unknown. */
	private int sailing()
	{
		try
		{
			return client.getRealSkillLevel(Skill.valueOf("SAILING"));
		}
		catch (IllegalArgumentException e)
		{
			return -1;
		}
	}
}
