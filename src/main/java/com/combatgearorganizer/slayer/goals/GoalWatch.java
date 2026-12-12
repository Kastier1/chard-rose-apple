package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.CombatGearOrganizerConfig;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.function.Consumer;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.slayer.SlayerPluginService;

/**
 * Feeds the Goal tab: reads the levels and current task on the client thread each tick, and hands the panel a new
 * {@link GoalPanel.State} only when something it depends on changed. Also tells the Slayer tab what the goal says
 * about the current task.
 */
@Slf4j
public class GoalWatch
{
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

	private GoalAdvisor advisor;
	private GoalPanel panel;
	/** Told what the goal says about the current task (null for nothing), on the Swing thread. */
	private Consumer<GoalAdvisor.Verdict> onVerdict = v -> { };
	/** Last state handed to the panel. Client thread. */
	private GoalPanel.State shown;

	/** Builds the panel. Null if the bundled data can't be read. Swing thread. */
	public GoalPanel start(Consumer<GoalAdvisor.Verdict> onVerdict)
	{
		this.onVerdict = onVerdict;
		shown = null;
		try
		{
			advisor = new GoalAdvisor(GoalData.load(gson));
		}
		catch (IOException | RuntimeException e)
		{
			log.warn("Couldn't read the training goal data", e);
			advisor = null;
			panel = null;
			return null;
		}
		panel = new GoalPanel(advisor, goal ->
			configManager.setConfiguration(CombatGearOrganizerConfig.GROUP, CombatGearOrganizerConfig.TRAINING_GOAL_KEY,
				goal));
		panel.update(new GoalPanel.State(config.trainingGoal(), PlayerLevels.UNKNOWN, config.blockSlots(), 0, 0, null,
			null));
		return panel;
	}

	public void stop()
	{
		panel = null;
		advisor = null;
		shown = null;
	}

	/** Client thread. */
	public void onGameTick()
	{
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
		if (p == null || advisor == null)
		{
			return;
		}
		GoalPanel.State state = read();
		if (state.equals(shown))
		{
			return;
		}
		shown = state;
		GoalAdvisor.Verdict verdict = state.getMasterId() > 0
			? advisor.verdict(state.getGoal(), state.getLevels(), state.getBlockSlots(), state.getMasterId(),
				state.getTaskId(), state.getTaskName(), state.getKonarArea())
			: null;
		SwingUtilities.invokeLater(() ->
		{
			p.update(state);
			onVerdict.accept(verdict);
		});
	}

	private GoalPanel.State read()
	{
		TrainingGoal goal = config.trainingGoal();
		int slots = config.blockSlots();
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return new GoalPanel.State(goal, PlayerLevels.UNKNOWN, slots, 0, 0, null, null);
		}
		Player me = client.getLocalPlayer();
		int combat = me != null ? me.getCombatLevel() : -1;
		PlayerLevels levels = PlayerLevels.of(client.getRealSkillLevel(Skill.SLAYER), combat, sailing(),
			client.getRealSkillLevel(Skill.DEFENCE), client.getRealSkillLevel(Skill.MAGIC),
			client.getRealSkillLevel(Skill.FIREMAKING));
		if (client.getVarpValue(VarPlayerID.SLAYER_COUNT) <= 0)
		{
			return new GoalPanel.State(goal, levels, slots, 0, 0, null, null);
		}
		int masterId = client.getVarbitValue(VarbitID.SLAYER_MASTER);
		int taskId = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
		String name = slayerPluginService.getTask();
		String area = client.getVarpValue(VarPlayerID.SLAYER_AREA) > 0 ? slayerPluginService.getTaskLocation() : null;
		return new GoalPanel.State(goal, levels, slots, masterId, taskId, name == null || name.isEmpty() ? null : name,
			area == null || area.isEmpty() ? null : area);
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
