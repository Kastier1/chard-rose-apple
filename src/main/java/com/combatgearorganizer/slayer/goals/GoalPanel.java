package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.slayer.SlayerMasters;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import lombok.Value;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The Goal section of the side panel: pick a training goal, and see which slayer master suits it, what to block, what
 * to do and what to skip. Swing thread only; the advice comes from {@link GoalAdvisor}.
 */
public class GoalPanel extends JPanel
{
	static final String PICK_A_GOAL = "Pick what you want to train. The panel then says which slayer master to use, "
		+ "which tasks to block, which to do and which to skip.";
	static final String LOGGED_OUT = "Log in to use your levels, quests, diaries and block slots. Until then maxed "
		+ "stats and quests are assumed.";
	static final String UNLOCKS_LEFT_OUT = "Tasks that need a Slayer reward unlock are left out while logged out.";
	static final String LIVE_DATA_NOTE = "Uses your live levels, quests, diaries, unlocks and block lists.";
	static final String TURAEL_TIP = "Skips cost more points than the tasks earn. Swapping a task at Turael is free "
		+ "but resets your task streak.";
	static final String TURAEL_WILDY_TIP = "Skips cost more points than the tasks earn. Swapping a Krystilia task at "
		+ "Turael is free and only resets your Wilderness streak (your normal streak stays intact).";

	static final String RANKING_NOTE = "Share of tasks to do, and net points per task done after skips.";

	static final Color DO_COLOR = new Color(110, 200, 90);
	static final Color FINE_COLOR = new Color(200, 200, 110);
	static final Color SKIP_COLOR = new Color(255, 152, 31);
	static final Color BLOCK_COLOR = new Color(230, 80, 60);
	/** Secondary text: about 6:1 on the panel background, where ColorScheme.MEDIUM_GRAY_COLOR is under 2:1. */
	static final Color MUTED_COLOR = new Color(150, 150, 150);
	/** Fits cleanly inside RuneLite's 225px sidebar width (~205px inner width) after Swing's HTML scaling. */
	private static final int TEXT_WIDTH = 148;
	private static final int ROW_LEFT_WIDTH = 90;

	/** What the advice depends on. */
	@Value
	public static class State
	{
		public static final State NONE = new State(TrainingGoal.NONE, PlayerLevels.UNKNOWN, 0, 0, 0, null, null, null,
			true);

		TrainingGoal goal;
		PlayerLevels levels;
		/** Configured block slots: 0 = automatic from Quest Points + Elite Lumbridge Diary when logged in. */
		int blockSlots;
		/** The current task's master (SLAYER_MASTER varbit), 0 when there's no task. */
		int masterId;
		int taskId;
		String taskName;
		/** Where Konar sent the player, or null. */
		String konarArea;
		/** The hunted task name when {@link #goal} is {@link TrainingGoal#HUNT_TASK}, or null. */
		String targetTask;
		/** For {@link TrainingGoal#HUNT_TASK}: whether fast Slayer Points tasks count as quick fillers. */
		boolean huntSustainPoints;

		public State(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
			String taskName, String konarArea)
		{
			this(goal, levels, blockSlots, masterId, taskId, taskName, konarArea, null, true);
		}

		public State(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
			String taskName, String konarArea, String targetTask)
		{
			this(goal, levels, blockSlots, masterId, taskId, taskName, konarArea, targetTask, true);
		}

		public State(TrainingGoal goal, PlayerLevels levels, int blockSlots, int masterId, int taskId,
			String taskName, String konarArea, String targetTask, boolean huntSustainPoints)
		{
			this.goal = goal;
			this.levels = levels;
			this.blockSlots = blockSlots;
			this.masterId = masterId;
			this.taskId = taskId;
			this.taskName = taskName;
			this.konarArea = konarArea;
			this.targetTask = targetTask;
			this.huntSustainPoints = huntSustainPoints;
		}
	}

	private static final int MAX_SEARCH_MATCHES = 6;

	private final GoalAdvisor advisor;
	private final Function<TrainingGoal, String> savedMasterLoader;
	private final BiConsumer<TrainingGoal, String> onMasterPicked;
	private final Consumer<String> onTargetTaskPicked;
	private final Consumer<Boolean> onHuntSustainPicked;
	private final List<String> allTasks;
	private final JComboBox<TrainingGoal> goalBox = new JComboBox<>(TrainingGoal.values());
	private final JPanel huntControls = new JPanel();
	private final JTextField targetSearchField = new JTextField();
	private final JButton clearSearchButton = new JButton("x");
	private final JPanel targetResults = new JPanel();
	private final JComboBox<String> targetTaskBox = new JComboBox<>();
	private final JCheckBox sustainBox = new JCheckBox("Do fast tasks for points", true);
	private final JCheckBox showLockedMastersBox = new JCheckBox("Show locked masters", false);
	private final JComboBox<String> masterBox = new JComboBox<>();
	private final JPanel content = new JPanel();
	private State state = State.NONE;
	/** The master the player picked to look at for each goal, or null for the best one. */
	private final Map<TrainingGoal, String> pickedMasters = new EnumMap<>(TrainingGoal.class);
	private boolean updating;

	public GoalPanel(GoalAdvisor advisor, Consumer<TrainingGoal> onGoalPicked)
	{
		this(advisor, onGoalPicked, g -> null, (g, m) -> { }, t -> { }, s -> { });
	}

	public GoalPanel(GoalAdvisor advisor, Consumer<TrainingGoal> onGoalPicked,
		Function<TrainingGoal, String> savedMasterLoader, BiConsumer<TrainingGoal, String> onMasterPicked)
	{
		this(advisor, onGoalPicked, savedMasterLoader, onMasterPicked, t -> { }, s -> { });
	}

	public GoalPanel(GoalAdvisor advisor, Consumer<TrainingGoal> onGoalPicked,
		Function<TrainingGoal, String> savedMasterLoader, BiConsumer<TrainingGoal, String> onMasterPicked,
		Consumer<String> onTargetTaskPicked)
	{
		this(advisor, onGoalPicked, savedMasterLoader, onMasterPicked, onTargetTaskPicked, s -> { });
	}

	public GoalPanel(GoalAdvisor advisor, Consumer<TrainingGoal> onGoalPicked,
		Function<TrainingGoal, String> savedMasterLoader, BiConsumer<TrainingGoal, String> onMasterPicked,
		Consumer<String> onTargetTaskPicked, Consumer<Boolean> onHuntSustainPicked)
	{
		this.advisor = advisor;
		this.savedMasterLoader = savedMasterLoader;
		this.onMasterPicked = onMasterPicked;
		this.onTargetTaskPicked = onTargetTaskPicked;
		this.onHuntSustainPicked = onHuntSustainPicked;
		this.allTasks = advisor.getData().allTaskNames();
		setLayout(new BorderLayout());
		setOpaque(false);

		JPanel top = new JPanel();
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		top.setOpaque(false);
		top.add(title("Training goal"));
		goalBox.setAlignmentX(LEFT_ALIGNMENT);
		goalBox.setPrototypeDisplayValue(TrainingGoal.PROFIT);
		goalBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, goalBox.getPreferredSize().height));
		goalBox.setToolTipText(tip("What you want out of your slayer tasks. Also in the plugin settings."));
		goalBox.addActionListener(e ->
		{
			TrainingGoal g = (TrainingGoal) goalBox.getSelectedItem();
			if (!updating && g != null && g != state.getGoal())
			{
				onGoalPicked.accept(g);
			}
		});
		top.add(goalBox);
		top.add(Box.createVerticalStrut(6));

		// Hunt Specific Task controls stay in top (not content) so typing in the search box never loses focus
		buildHuntControls();
		top.add(huntControls);
		add(top, BorderLayout.NORTH);

		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setOpaque(false);
		add(content, BorderLayout.CENTER);

		showLockedMastersBox.setOpaque(false);
		showLockedMastersBox.setAlignmentX(LEFT_ALIGNMENT);
		showLockedMastersBox.setFont(FontManager.getRunescapeSmallFont());
		showLockedMastersBox.setForeground(MUTED_COLOR);
		showLockedMastersBox.setFocusPainted(false);
		showLockedMastersBox.setToolTipText(tip("Include Slayer masters whose Combat, Slayer or quest requirements you don't meet yet."));
		showLockedMastersBox.addActionListener(e ->
		{
			if (!updating)
			{
				draw();
			}
		});

		masterBox.setAlignmentX(LEFT_ALIGNMENT);
		masterBox.setPrototypeDisplayValue("Krystilia (best)");
		masterBox.setToolTipText(tip("Look at another master's plan (remembered per goal)"));
		masterBox.addActionListener(e ->
		{
			if (!updating && state.getGoal() != TrainingGoal.NONE)
			{
				String picked = (String) masterBox.getSelectedItem();
				String masterName = picked == null ? null : picked.replaceFirst(" .*", "");
				if (masterName != null)
				{
					pickedMasters.put(state.getGoal(), masterName);
					onMasterPicked.accept(state.getGoal(), masterName);
				}
				draw();
			}
		});
		draw();
	}

	public void update(State state)
	{
		if (state.equals(this.state))
		{
			return;
		}
		this.state = state;
		draw();
	}

	private String pickedMasterFor(TrainingGoal goal)
	{
		if (goal == TrainingGoal.NONE)
		{
			return null;
		}
		if (!pickedMasters.containsKey(goal))
		{
			String saved = savedMasterLoader.apply(goal);
			pickedMasters.put(goal, saved == null || saved.isEmpty() ? null : saved);
		}
		return pickedMasters.get(goal);
	}

	State getState()
	{
		return state;
	}

	private void buildHuntControls()
	{
		huntControls.setLayout(new BoxLayout(huntControls, BoxLayout.Y_AXIS));
		huntControls.setOpaque(false);
		huntControls.setAlignmentX(LEFT_ALIGNMENT);
		huntControls.add(section("Target task"));

		JPanel searchBar = new JPanel(new BorderLayout(2, 0));
		searchBar.setOpaque(false);
		searchBar.setAlignmentX(LEFT_ALIGNMENT);
		targetSearchField.setFont(FontManager.getRunescapeSmallFont());
		targetSearchField.setToolTipText(tip("Type to filter Slayer tasks (e.g. lizard, hydra, basilisk), then click a match or press Enter."));
		targetSearchField.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				refreshSearchMatches();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				refreshSearchMatches();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				refreshSearchMatches();
			}
		});
		targetSearchField.addActionListener(e ->
		{
			List<String> matches = filterTasks(targetSearchField.getText());
			if (!matches.isEmpty())
			{
				chooseTarget(matches.get(0));
			}
		});
		searchBar.add(targetSearchField, BorderLayout.CENTER);

		clearSearchButton.setFont(FontManager.getRunescapeSmallFont());
		clearSearchButton.setMargin(new Insets(1, 5, 1, 5));
		clearSearchButton.setFocusPainted(false);
		clearSearchButton.setVisible(false);
		clearSearchButton.setToolTipText(tip("Clear search"));
		clearSearchButton.addActionListener(e -> targetSearchField.setText(""));
		searchBar.add(clearSearchButton, BorderLayout.EAST);
		searchBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, targetSearchField.getPreferredSize().height + 2));
		huntControls.add(searchBar);
		huntControls.add(Box.createVerticalStrut(3));

		targetResults.setLayout(new BoxLayout(targetResults, BoxLayout.Y_AXIS));
		targetResults.setOpaque(false);
		targetResults.setAlignmentX(LEFT_ALIGNMENT);
		targetResults.setVisible(false);
		huntControls.add(targetResults);

		for (String taskName : allTasks)
		{
			targetTaskBox.addItem(taskName);
		}
		targetTaskBox.setAlignmentX(LEFT_ALIGNMENT);
		targetTaskBox.setPrototypeDisplayValue("Fossil Island wyverns");
		targetTaskBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, targetTaskBox.getPreferredSize().height));
		targetTaskBox.setToolTipText(tip("Selected target task (or use the search bar above to find one quickly)."));
		targetTaskBox.addActionListener(e ->
		{
			String picked = (String) targetTaskBox.getSelectedItem();
			if (!updating && state.getGoal() == TrainingGoal.HUNT_TASK && picked != null
				&& !picked.equals(advisor.normalizeTarget(state.getTargetTask())))
			{
				chooseTarget(picked);
			}
		});
		huntControls.add(targetTaskBox);
		huntControls.add(Box.createVerticalStrut(3));

		sustainBox.setOpaque(false);
		sustainBox.setAlignmentX(LEFT_ALIGNMENT);
		sustainBox.setFont(FontManager.getRunescapeSmallFont());
		sustainBox.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		sustainBox.setFocusPainted(false);
		sustainBox.setToolTipText(tip("Also do fast Slayer Points tasks (e.g. baby dragons, dark beasts, ankou, kalphite) "
			+ "so you earn Slayer points to pay for skips instead of burning points or Turael-skipping."));
		sustainBox.addActionListener(e ->
		{
			if (!updating && state.getGoal() == TrainingGoal.HUNT_TASK)
			{
				onHuntSustainPicked.accept(sustainBox.isSelected());
			}
		});
		huntControls.add(sustainBox);
		huntControls.add(Box.createVerticalStrut(6));
		huntControls.setVisible(false);
	}

	private void chooseTarget(String taskName)
	{
		pickedMasters.remove(TrainingGoal.HUNT_TASK);
		targetSearchField.setText("");
		onTargetTaskPicked.accept(taskName);
	}

	private void refreshSearchMatches()
	{
		String q = targetSearchField.getText();
		String trimmed = q == null ? "" : q.trim();
		clearSearchButton.setVisible(!trimmed.isEmpty());
		targetResults.removeAll();
		if (trimmed.isEmpty())
		{
			targetResults.setVisible(false);
			huntControls.revalidate();
			huntControls.repaint();
			return;
		}
		List<String> matches = filterTasks(trimmed);
		if (matches.isEmpty())
		{
			targetResults.add(wrapped("No matching tasks.", MUTED_COLOR));
		}
		else
		{
			int limit = Math.min(MAX_SEARCH_MATCHES, matches.size());
			for (int i = 0; i < limit; i++)
			{
				final String name = matches.get(i);
				JButton b = new JButton(name);
				b.setFont(FontManager.getRunescapeSmallFont());
				b.setHorizontalAlignment(SwingConstants.LEFT);
				b.setAlignmentX(LEFT_ALIGNMENT);
				b.setMargin(new Insets(2, 6, 2, 6));
				b.setFocusPainted(false);
				b.setMaximumSize(new Dimension(Integer.MAX_VALUE, b.getPreferredSize().height));
				b.addActionListener(e -> chooseTarget(name));
				targetResults.add(b);
			}
			if (matches.size() > limit)
			{
				targetResults.add(wrapped("+" + (matches.size() - limit) + " more - keep typing", MUTED_COLOR));
			}
		}
		targetResults.setVisible(true);
		huntControls.revalidate();
		huntControls.repaint();
	}

	List<String> filterTasks(String query)
	{
		String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty())
		{
			return Collections.emptyList();
		}
		List<String> starts = new ArrayList<>();
		List<String> contains = new ArrayList<>();
		for (String name : allTasks)
		{
			String lower = name.toLowerCase(Locale.ROOT);
			if (lower.startsWith(q))
			{
				starts.add(name);
			}
			else if (lower.contains(q))
			{
				contains.add(name);
			}
		}
		starts.addAll(contains);
		return starts;
	}

	private void draw()
	{
		updating = true;
		try
		{
			goalBox.setSelectedItem(state.getGoal());
			boolean hunting = state.getGoal() == TrainingGoal.HUNT_TASK;
			huntControls.setVisible(hunting);
			content.removeAll();
			if (state.getGoal() == TrainingGoal.NONE)
			{
				content.add(wrapped(PICK_A_GOAL, ColorScheme.LIGHT_GRAY_COLOR));
				return;
			}
			String huntTarget = hunting ? advisor.normalizeTarget(state.getTargetTask()) : null;
			if (hunting)
			{
				targetTaskBox.setSelectedItem(huntTarget);
				sustainBox.setSelected(state.isHuntSustainPoints());
			}
			List<GoalAdvisor.MasterPlan> plans = advisor.plans(state.getGoal(), huntTarget,
				state.isHuntSustainPoints(), state.getLevels(), state.getBlockSlots());
			if (plans.isEmpty())
			{
				content.add(wrapped("No data for this goal.", SKIP_COLOR));
				return;
			}
			drawAccountSummary();
			drawGoalWarnings();
			drawCurrentTask(huntTarget);
			drawRanking(plans, huntTarget);
			List<GoalAdvisor.MasterPlan> usablePlans = plans.stream().filter(GoalAdvisor.MasterPlan::isUsable)
				.collect(Collectors.toList());
			boolean hasLockedMasters = state.getLevels().isKnown() && usablePlans.size() < plans.size();
			List<GoalAdvisor.MasterPlan> selectable = hasLockedMasters && !showLockedMastersBox.isSelected()
				&& !usablePlans.isEmpty() ? usablePlans : plans;
			String pickedMaster = pickedMasterFor(state.getGoal());
			GoalAdvisor.MasterPlan shown = selectable.get(0);
			for (GoalAdvisor.MasterPlan p : selectable)
			{
				if (p.getMaster().getMaster().equals(pickedMaster))
				{
					shown = p;
				}
			}
			masterBox.removeAllItems();
			for (GoalAdvisor.MasterPlan p : selectable)
			{
				String suffix = p == selectable.get(0) ? " (best)" : (!p.isUsable() ? " (locked)" : "");
				masterBox.addItem(p.getMaster().getMaster() + suffix);
			}
			masterBox.setSelectedIndex(selectable.indexOf(shown));
			masterBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, masterBox.getPreferredSize().height));
			content.add(Box.createVerticalStrut(8));
			content.add(section("Plan for"));
			content.add(masterBox);
			if (hasLockedMasters)
			{
				content.add(showLockedMastersBox);
			}
			content.add(Box.createVerticalStrut(4));
			drawPlan(shown, huntTarget);
			content.add(Box.createVerticalStrut(8));
			String footer = state.getLevels().isUnlocksKnown()
				? LIVE_DATA_NOTE
				: (state.getLevels().isKnown() ? UNLOCKS_LEFT_OUT : LOGGED_OUT + " " + UNLOCKS_LEFT_OUT);
			content.add(wrapped(footer, MUTED_COLOR));
		}
		finally
		{
			updating = false;
			revalidate();
			repaint();
		}
	}

	/** Shows auto-detected block slots and live Slayer points when logged in. */
	private void drawAccountSummary()
	{
		PlayerLevels l = state.getLevels();
		if (!l.isKnown())
		{
			return;
		}
		int slots = GoalAdvisor.effectiveBlockSlots(state.getBlockSlots(), l);
		StringBuilder sb = new StringBuilder();
		sb.append(slots).append(" block ").append(slots == 1 ? "slot" : "slots");
		if (state.getBlockSlots() == 0 && l.getAutoBlockSlots() >= 0)
		{
			sb.append(" (auto)");
		}
		if (l.getSlayerPoints() >= 0)
		{
			sb.append(" - ").append(l.getSlayerPoints()).append(" pts");
		}
		JLabel lSummary = wrapped(sb.toString(), MUTED_COLOR);
		lSummary.setToolTipText(tip("Block slots come from your Quest Points (1 per 50 up to 6) + Elite Lumbridge Diary. "
			+ "Set Block slots in plugin settings to override for planning."));
		content.add(lSummary);
		content.add(Box.createVerticalStrut(4));
	}

	/** Warns when the player lacks Desert Treasure I / Magic levels, or shows live streak boosting advice. */
	private void drawGoalWarnings()
	{
		PlayerLevels l = state.getLevels();
		if (state.getGoal() == TrainingGoal.SLAYER_POINTS)
		{
			GoalAdvisor.BoostingCallout callout = advisor.boostingCallout(l, state.getMasterId());
			if (callout != null)
			{
				content.add(section("Point boosting"));
				Color color = callout.isWarning() ? SKIP_COLOR
					: (callout.isMilestone() ? DO_COLOR : ColorScheme.LIGHT_GRAY_COLOR);
				JLabel label = wrapped(callout.getText(), color);
				if (callout.getTooltip() != null)
				{
					label.setToolTipText(tip(callout.getTooltip()));
				}
				content.add(label);
				content.add(Box.createVerticalStrut(6));
			}
			return;
		}
		if (state.getGoal() != TrainingGoal.ICE_BARRAGE || !l.isKnown())
		{
			return;
		}
		if (l.isQuestsKnown() && !l.isQuestFinished("DESERT_TREASURE_I"))
		{
			content.add(wrapped("Needs Desert Treasure I for Ancient Magicks.", SKIP_COLOR));
			content.add(Box.createVerticalStrut(4));
		}
		int magic = l.get("magic");
		if (magic > 0 && magic < 70)
		{
			content.add(wrapped("Needs 70 Magic for Ice Burst (94 for Ice Barrage).", SKIP_COLOR));
			content.add(Box.createVerticalStrut(4));
		}
		else if (magic >= 70 && magic < 94)
		{
			content.add(wrapped("Magic " + magic + ": use Ice Burst until 94 Magic for Ice Barrage.", FINE_COLOR));
			content.add(Box.createVerticalStrut(4));
		}
	}

	private void drawCurrentTask(String huntTarget)
	{
		if (state.getMasterId() <= 0)
		{
			return;
		}
		GoalAdvisor.Verdict v = advisor.verdict(state.getGoal(), huntTarget, state.isHuntSustainPoints(),
			state.getLevels(), state.getBlockSlots(), state.getMasterId(), state.getTaskId(), state.getTaskName(),
			state.getKonarArea());
		if (v == null)
		{
			return;
		}
		content.add(section("Current task"));
		JLabel l = wrapped((state.getTaskName() == null ? "" : state.getTaskName() + ": ")
			+ v.getText().replaceFirst("^[^:]*: ", ""), colorOf(v.getKind()));
		if (v.getTooltip() != null)
		{
			l.setToolTipText(tip(v.getTooltip()));
		}
		content.add(l);
		content.add(Box.createVerticalStrut(8));
	}

	private void drawRanking(List<GoalAdvisor.MasterPlan> plans, String huntTarget)
	{
		content.add(section("Masters, best first"));
		String rankingNote = huntTarget != null
			? "Chance to roll " + huntTarget + ", and net points per task."
			: RANKING_NOTE;
		content.add(wrapped(rankingNote, MUTED_COLOR));
		int shown = 0;
		for (GoalAdvisor.MasterPlan p : plans)
		{
			double shownChance = huntTarget != null ? p.getIdealChance() : p.getDoChance();
			if (p.isUsable() && shownChance <= 0)
			{
				if (huntTarget == null)
				{
					continue;
				}
				if (shown++ >= 6)
				{
					break;
				}
				String reason = p.getLeftOut().stream()
					.filter(l -> l.getTask().equals(huntTarget))
					.map(l -> l.getWhy().replaceFirst("^Needs", "needs"))
					.findFirst().orElse("can't assign yet");
				content.add(wrapped(p.getMaster().getMaster() + ": " + reason, MUTED_COLOR));
				continue;
			}
			if (shown++ >= 6)
			{
				break;
			}
			String name = p.getMaster().getMaster();
			if (!p.isUsable())
			{
				content.add(wrapped(name + ": " + p.getWhyNot().replaceFirst("^Needs", "needs"), MUTED_COLOR));
				continue;
			}
			Color c = shown == 1 ? DO_COLOR : ColorScheme.LIGHT_GRAY_COLOR;
			String right = GoalAdvisor.percent(shownChance) + pointsShort(p);
			content.add(pairRow(name, right, c, rankingTip(p, huntTarget)));
		}
	}

	private static String pointsShort(GoalAdvisor.MasterPlan p)
	{
		return p.getNetPoints() == null ? "" : ", " + signed(p.getNetPoints()) + " pts";
	}

	private String rankingTip(GoalAdvisor.MasterPlan p, String huntTarget)
	{
		String choices = p.getChoices() > 1 ? " (best of " + p.getChoices() + " offered)" : "";
		String unlockNote = p.getTargetUnlockNeeded() != null
			? " Requires unlock: " + p.getTargetUnlockNeeded() + "." : "";
		if (huntTarget != null)
		{
			String fillers = state.isHuntSustainPoints()
				? " Total do rate with quick fillers: " + GoalAdvisor.percent(p.getDoChance()) + "."
				: "";
			return tip("Chance a task" + choices + " rolls " + huntTarget + ": "
				+ GoalAdvisor.percent(p.getIdealChance()) + " with " + p.getBlocks().size() + " blocks."
				+ fillers + unlockNote
				+ (p.getNetPoints() == null ? "" : " Net points per task done after skips: " + signed(p.getNetPoints()) + "."));
		}
		return tip("Chance a task" + choices + " suits " + state.getGoal().getLabel() + ": "
			+ GoalAdvisor.percent(p.getDoChance()) + " with " + p.getBlocks().size() + " blocks, "
			+ GoalAdvisor.percent(p.getDoChanceNoBlocks()) + " without." + unlockNote
			+ (p.getNetPoints() == null ? "" : " Net points per task done after skips: " + signed(p.getNetPoints()) + "."));
	}

	private void drawPlan(GoalAdvisor.MasterPlan p, String huntTarget)
	{
		GoalData.Master m = p.getMaster();
		if (!p.isUsable())
		{
			content.add(wrapped(p.getWhyNot() + " to get tasks from " + m.getMaster() + ".", SKIP_COLOR));
		}
		if (p.getTargetUnlockNeeded() != null)
		{
			String unlockText;
			if (PlayerLevels.WILDY_MORE_SLAYER.equals(p.getTargetUnlockNeeded()))
			{
				unlockText = "Toggle \"I Wildy More Slayer\" ON (free) at Krystilia to roll " + huntTarget + ".";
			}
			else if (PlayerLevels.STOP_THE_WYVERN.equals(p.getTargetUnlockNeeded()))
			{
				unlockText = "Toggle \"Stop the Wyvern\" OFF at a Slayer master to roll " + huntTarget + ".";
			}
			else if (p.isLiveBlocksKnown())
			{
				unlockText = "Buy the \"" + p.getTargetUnlockNeeded() + "\" unlock to roll " + huntTarget
					+ " at " + m.getMaster() + " (currently locked).";
			}
			else
			{
				unlockText = "Requires the \"" + p.getTargetUnlockNeeded() + "\" Slayer reward unlock at "
					+ m.getMaster() + ".";
			}
			content.add(wrapped(unlockText, SKIP_COLOR));
			content.add(Box.createVerticalStrut(4));
		}
		if (p.getNote() != null)
		{
			content.add(wrapped(p.getNote(), ColorScheme.LIGHT_GRAY_COLOR));
			content.add(Box.createVerticalStrut(4));
		}
		String skipsText = Double.isInfinite(p.getSkipsPerTask()) ? "every task"
			: String.format(Locale.ROOT, "%.1f", p.getSkipsPerTask()) + " skips";
		String summary;
		if (huntTarget != null)
		{
			String avgRolls = p.getIdealChance() > 0
				? " (~" + Math.max(1, Math.round(1.0 / p.getIdealChance())) + " tasks avg)"
				: "";
			if (state.isHuntSustainPoints())
			{
				summary = GoalAdvisor.percent(p.getIdealChance()) + " chance to roll " + huntTarget + avgRolls
					+ ". " + GoalAdvisor.percent(p.getDoChance()) + " total do rate with quick fillers (about "
					+ skipsText + " per task done).";
			}
			else
			{
				summary = GoalAdvisor.percent(p.getIdealChance()) + " chance to roll " + huntTarget + avgRolls
					+ " after blocking. Skipping everything else (~" + skipsText + " per target).";
			}
		}
		else if (p.isLiveBlocksKnown() && !p.getBlocks().isEmpty()
			&& p.getMatchedBlocks() == p.getBlocks().size() && p.getBlockedDoTasks().isEmpty())
		{
			summary = GoalAdvisor.percent(p.getDoChance()) + " of tasks suit the goal - all "
				+ p.getBlocks().size() + " recommended blocks are set! About " + skipsText + " for each task you do.";
		}
		else if (p.isLiveBlocksKnown() && !p.getCurrentBlockedIds().isEmpty())
		{
			summary = GoalAdvisor.percent(p.getCurrentDoChance()) + " with your current blocks ("
				+ GoalAdvisor.percent(p.getDoChance()) + " with the plan below). About " + skipsText
				+ " for each task you do.";
		}
		else
		{
			summary = GoalAdvisor.percent(p.getDoChance()) + " of tasks suit the goal after blocking ("
				+ GoalAdvisor.percent(p.getDoChanceNoBlocks()) + " before). About " + skipsText
				+ " for each task you do.";
		}
		content.add(wrapped(summary, ColorScheme.LIGHT_GRAY_COLOR));
		if (p.getNetPoints() != null)
		{
			String earn = p.getBasePoints() > 0
				? "+" + Math.round(p.getBasePoints() * advisor.getData().getPointsStreakFactor())
					+ " a task with streak bonuses"
				: (m.getId() == SlayerMasters.MORTIMER
					? "no base points (only his task modifiers)"
					: "0 base points (earn points on 10th/50th milestone tasks)");
			boolean losingPoints = Math.round(p.getNetPoints()) < 0;
			content.add(wrapped("Points: " + earn + ", " + m.getSkipCost() + " a skip, so " + signed(p.getNetPoints())
				+ " for each task you do.", losingPoints ? SKIP_COLOR : ColorScheme.LIGHT_GRAY_COLOR));
			if (losingPoints && m.getId() != SlayerMasters.MORTIMER)
			{
				content.add(wrapped(m.getId() == SlayerMasters.KRYSTILIA ? TURAEL_WILDY_TIP : TURAEL_TIP, MUTED_COLOR));
			}
		}
		GoalAdvisor.ShoppingPlan shop = advisor.shoppingPlan(p, state.getLevels());
		String shopLine = shop.summaryLine();
		if (shopLine != null)
		{
			Color shopColor = shop.getCurrentPoints() >= 0
				? (shop.getDeficit() == 0 ? DO_COLOR : SKIP_COLOR)
				: ColorScheme.LIGHT_GRAY_COLOR;
			JLabel shopLabel = wrapped(shopLine, shopColor);
			shopLabel.setToolTipText(tip(shop.tooltip()));
			content.add(Box.createVerticalStrut(3));
			content.add(shopLabel);
		}

		content.add(Box.createVerticalStrut(6));
		content.add(section("Do (" + GoalAdvisor.percent(p.getDoChance()) + ")"));
		if (p.getDoTasks().isEmpty())
		{
			content.add(wrapped("None you can get yet.", MUTED_COLOR));
		}
		for (GoalAdvisor.TaskOdds t : p.getDoTasks())
		{
			String left = t.getTask();
			String right = GoalAdvisor.percent(t.getChance())
				+ (t.getXpHour() == null ? "" : " " + t.getXpHour() + "/h");
			String shareNote = t.getShare() < 1
				? " Only " + GoalAdvisor.percent(t.getShare()) + " of Konar's places suit this goal." : "";
			String tooltip = tip(t.getRating().name().charAt(0) + t.getRating().name().substring(1).toLowerCase(Locale.ROOT)
				+ (t.getNote() == null ? "" : ". " + t.getNote()) + shareNote);
			content.add(pairRow(left, right, t.getRating() == GoalAdvisor.Rating.OK ? FINE_COLOR : DO_COLOR, tooltip));
		}

		if (!p.getBlockedDoTasks().isEmpty())
		{
			content.add(Box.createVerticalStrut(6));
			content.add(section("Unblock for this goal"));
			for (GoalAdvisor.TaskOdds t : p.getBlockedDoTasks())
			{
				String goalName = huntTarget != null ? "Hunt " + huntTarget : state.getGoal().getLabel();
				String tooltip = tip("Currently blocked at " + m.getMaster() + ", but " + t.getTask()
					+ " is a good task for " + goalName + ". Unblock it to free a slot.");
				content.add(pairRow(t.getTask(), "blocked", BLOCK_COLOR, tooltip));
			}
		}

		content.add(Box.createVerticalStrut(6));
		String blockHeader = p.isLiveBlocksKnown() && !p.getBlocks().isEmpty()
			? "Block (" + m.getBlockCost() + " pts - " + p.getMatchedBlocks() + "/" + p.getBlocks().size() + " set)"
			: "Block (" + m.getBlockCost() + " points each)";
		content.add(section(blockHeader));
		if (p.getBlocks().isEmpty())
		{
			content.add(wrapped("Nothing to block.", MUTED_COLOR));
		}
		for (GoalAdvisor.TaskOdds t : p.getBlocks())
		{
			boolean alreadySet = p.isLiveBlocksKnown() && t.getTaskId() > 0
				&& p.getCurrentBlockedIds().contains(t.getTaskId());
			String tooltip = tip((alreadySet ? "Already blocked at " + m.getMaster() + ". " : "")
				+ "Weight " + t.getWeight() + ": " + GoalAdvisor.percent(t.getChance()) + " of "
				+ m.getMaster() + "'s tasks before blocking.");
			content.add(pairRow(t.getTask(), alreadySet ? "set" : GoalAdvisor.percent(t.getChance()),
				alreadySet ? DO_COLOR : BLOCK_COLOR, tooltip));
		}

		content.add(Box.createVerticalStrut(6));
		content.add(section("Skip (" + m.getSkipCost() + " points each)"));
		String skips = p.getSkips().stream().map(GoalAdvisor.TaskOdds::getTask).collect(Collectors.joining(", "));
		JLabel skipLabel = wrapped(skips.isEmpty() ? "Nothing left to skip." : skips, SKIP_COLOR);
		skipLabel.setToolTipText(tip(p.getSkips().stream().map(t -> t.getTask() + " " + GoalAdvisor.percent(t.getChance()))
			.collect(Collectors.joining(", "))));
		content.add(skipLabel);

		String leaveLocked = p.getLeftOut().stream().filter(l -> l.isUnlock() && !l.getRating().isDo())
			.map(GoalAdvisor.LeftOut::getTask).collect(Collectors.joining(", "));
		if (!leaveLocked.isEmpty())
		{
			content.add(Box.createVerticalStrut(6));
			content.add(section("Leave locked"));
			content.add(wrapped(leaveLocked, ColorScheme.LIGHT_GRAY_COLOR));
		}
		List<GoalAdvisor.LeftOut> later = p.getLeftOut().stream().filter(l -> l.getRating().isDo())
			.collect(Collectors.toList());
		if (!later.isEmpty())
		{
			content.add(Box.createVerticalStrut(6));
			content.add(section("Can't get yet"));
			for (GoalAdvisor.LeftOut l : later)
			{
				content.add(wrapped(l.getTask() + ": " + l.getWhy().replaceFirst("^Needs", "needs"),
					MUTED_COLOR));
			}
		}
	}

	/** Compact two-column row that fits inside RuneLite's 225px sidebar width without horizontal clipping. */
	private static JPanel pairRow(String left, String right, Color color, String tooltip)
	{
		JPanel row = new JPanel(new GridBagLayout());
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);
		row.setBorder(new EmptyBorder(1, 0, 1, 0));
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		c.anchor = GridBagConstraints.WEST;
		JLabel leftLabel = new JLabel("<html><body style='width:" + ROW_LEFT_WIDTH + "px'>" + escape(left) + "</body></html>");
		leftLabel.setFont(FontManager.getRunescapeSmallFont());
		leftLabel.setForeground(color);
		row.add(leftLabel, c);

		c.weightx = 0;
		c.anchor = GridBagConstraints.EAST;
		JLabel rightLabel = new JLabel(right);
		rightLabel.setFont(FontManager.getRunescapeSmallFont());
		rightLabel.setForeground(color);
		rightLabel.setHorizontalAlignment(SwingConstants.RIGHT);
		rightLabel.setBorder(new EmptyBorder(0, 6, 0, 0));
		row.add(rightLabel, c);

		if (tooltip != null)
		{
			row.setToolTipText(tooltip);
			leftLabel.setToolTipText(tooltip);
			rightLabel.setToolTipText(tooltip);
		}
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
		return row;
	}

	public static Color colorOf(GoalAdvisor.Verdict.Kind kind)
	{
		switch (kind)
		{
			case DO:
				return DO_COLOR;
			case FINE:
				return FINE_COLOR;
			case BLOCK:
				return BLOCK_COLOR;
			default:
				return SKIP_COLOR;
		}
	}

	static String signed(double points)
	{
		long r = Math.round(points);
		return (r > 0 ? "+" : "") + r;
	}

	private static String tip(String text)
	{
		return "<html><body style='width:220px'>" + escape(text) + "</body></html>";
	}

	private static JLabel title(String text)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(Color.WHITE);
		label.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
		label.setAlignmentX(LEFT_ALIGNMENT);
		return label;
	}

	private static JLabel section(String text)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeBoldFont());
		label.setForeground(ColorScheme.BRAND_ORANGE);
		label.setBorder(BorderFactory.createEmptyBorder(0, 0, 2, 0));
		label.setAlignmentX(LEFT_ALIGNMENT);
		return label;
	}

	private static JLabel wrapped(String text, Color color)
	{
		JLabel label = new JLabel("<html><body style='width:" + TEXT_WIDTH + "px'>" + escape(text) + "</body></html>");
		Font font = FontManager.getRunescapeSmallFont();
		label.setFont(font);
		label.setForeground(color);
		label.setAlignmentX(LEFT_ALIGNMENT);
		return label;
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
