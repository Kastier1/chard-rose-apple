package com.combatgearorganizer.slayer.goals;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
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
	static final String LOGGED_OUT = "Log in to use your levels. Until then every task counts as one you can get.";
	static final String UNLOCKS_LEFT_OUT = "Tasks that need a reward unlock are left out: the panel can't see your "
		+ "unlocks yet. Quests are assumed done.";
	static final String TURAEL_TIP = "Skips cost more points than the tasks earn. Swapping a task at Turael is free but "
		+ "resets your task streak.";

	static final String RANKING_NOTE = "Share of tasks to do, and points left per task done after paying for skips.";

	static final Color DO_COLOR = new Color(110, 200, 90);
	static final Color FINE_COLOR = new Color(200, 200, 110);
	static final Color SKIP_COLOR = new Color(255, 152, 31);
	static final Color BLOCK_COLOR = new Color(230, 80, 60);
	/** Secondary text: about 6:1 on the panel background, where ColorScheme.MEDIUM_GRAY_COLOR is under 2:1. */
	static final Color MUTED_COLOR = new Color(150, 150, 150);
	private static final int TEXT_WIDTH = 150;

	/** What the advice depends on. */
	@Value
	public static class State
	{
		public static final State NONE = new State(TrainingGoal.NONE, PlayerLevels.UNKNOWN, 6, 0, 0, null, null);

		TrainingGoal goal;
		PlayerLevels levels;
		int blockSlots;
		/** The current task's master (SLAYER_MASTER varbit), 0 when there's no task. */
		int masterId;
		int taskId;
		String taskName;
		/** Where Konar sent the player, or null. */
		String konarArea;
	}

	private final GoalAdvisor advisor;
	private final JComboBox<TrainingGoal> goalBox = new JComboBox<>(TrainingGoal.values());
	private final JComboBox<String> masterBox = new JComboBox<>();
	private final JPanel content = new JPanel();
	private State state = State.NONE;
	/** The master the player picked to look at, or null for the best one. */
	private String pickedMaster;
	private boolean updating;

	public GoalPanel(GoalAdvisor advisor, Consumer<TrainingGoal> onGoalPicked)
	{
		this.advisor = advisor;
		setLayout(new BorderLayout());
		setOpaque(false);

		JPanel top = new JPanel();
		top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
		top.setOpaque(false);
		top.add(title("Training goal"));
		goalBox.setAlignmentX(LEFT_ALIGNMENT);
		goalBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, goalBox.getPreferredSize().height));
		goalBox.setToolTipText("What you want out of your slayer tasks. Also in the plugin settings.");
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
		add(top, BorderLayout.NORTH);

		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setOpaque(false);
		add(content, BorderLayout.CENTER);

		masterBox.setAlignmentX(LEFT_ALIGNMENT);
		masterBox.setToolTipText("Look at another master's plan");
		masterBox.addActionListener(e ->
		{
			if (!updating)
			{
				String picked = (String) masterBox.getSelectedItem();
				pickedMaster = picked == null ? null : picked.replaceFirst(" .*", "");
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
		if (state.getGoal() != this.state.getGoal())
		{
			pickedMaster = null;
		}
		this.state = state;
		draw();
	}

	State getState()
	{
		return state;
	}

	private void draw()
	{
		updating = true;
		try
		{
			goalBox.setSelectedItem(state.getGoal());
			content.removeAll();
			if (state.getGoal() == TrainingGoal.NONE)
			{
				content.add(wrapped(PICK_A_GOAL, ColorScheme.LIGHT_GRAY_COLOR));
				return;
			}
			List<GoalAdvisor.MasterPlan> plans = advisor.plans(state.getGoal(), state.getLevels(), state.getBlockSlots());
			if (plans.isEmpty())
			{
				content.add(wrapped("No data for this goal.", SKIP_COLOR));
				return;
			}
			drawCurrentTask();
			drawRanking(plans);
			GoalAdvisor.MasterPlan shown = plans.get(0);
			for (GoalAdvisor.MasterPlan p : plans)
			{
				if (p.getMaster().getMaster().equals(pickedMaster))
				{
					shown = p;
				}
			}
			masterBox.removeAllItems();
			for (GoalAdvisor.MasterPlan p : plans)
			{
				masterBox.addItem(p.getMaster().getMaster() + (p == plans.get(0) ? " (best)" : ""));
			}
			masterBox.setSelectedIndex(plans.indexOf(shown));
			masterBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, masterBox.getPreferredSize().height));
			content.add(Box.createVerticalStrut(8));
			content.add(section("Plan for"));
			content.add(masterBox);
			content.add(Box.createVerticalStrut(4));
			drawPlan(shown);
			content.add(Box.createVerticalStrut(8));
			content.add(wrapped(state.getLevels().isKnown() ? UNLOCKS_LEFT_OUT : LOGGED_OUT + " " + UNLOCKS_LEFT_OUT,
				MUTED_COLOR));
		}
		finally
		{
			updating = false;
			revalidate();
			repaint();
		}
	}

	private void drawCurrentTask()
	{
		if (state.getMasterId() <= 0)
		{
			return;
		}
		GoalAdvisor.Verdict v = advisor.verdict(state.getGoal(), state.getLevels(), state.getBlockSlots(),
			state.getMasterId(), state.getTaskId(), state.getTaskName(), state.getKonarArea());
		if (v == null)
		{
			return;
		}
		content.add(section("Current task"));
		JLabel l = wrapped((state.getTaskName() == null ? "" : state.getTaskName() + ": ")
			+ v.getText().replaceFirst("^[^:]*: ", ""), colorOf(v.getKind()));
		l.setToolTipText(v.getTooltip());
		content.add(l);
		content.add(Box.createVerticalStrut(8));
	}

	private void drawRanking(List<GoalAdvisor.MasterPlan> plans)
	{
		content.add(section("Masters, best first"));
		content.add(wrapped(RANKING_NOTE, MUTED_COLOR));
		int shown = 0;
		for (GoalAdvisor.MasterPlan p : plans)
		{
			if (p.isUsable() && p.getDoChance() <= 0)
			{
				continue;
			}
			if (shown++ >= 6)
			{
				break;
			}
			String name = p.getMaster().getMaster();
			if (!p.isUsable())
			{
				JLabel l = line(name + ": " + p.getWhyNot().replaceFirst("^Needs", "needs"),
					MUTED_COLOR);
				content.add(l);
				continue;
			}
			JLabel l = line(name + ": " + GoalAdvisor.percent(p.getDoChance()) + " of tasks" + pointsShort(p),
				shown == 1 ? DO_COLOR : ColorScheme.LIGHT_GRAY_COLOR);
			l.setToolTipText(rankingTip(p));
			content.add(l);
		}
	}

	private static String pointsShort(GoalAdvisor.MasterPlan p)
	{
		return p.getNetPoints() == null ? "" : ", " + signed(p.getNetPoints()) + " pts";
	}

	private String rankingTip(GoalAdvisor.MasterPlan p)
	{
		String choices = p.getMaster().getChoices() > 1 ? " (one of " + p.getMaster().getChoices() + " offered)" : "";
		return "<html>Chance a task" + choices + " suits " + state.getGoal().getLabel() + ": "
			+ GoalAdvisor.percent(p.getDoChance()) + " with " + p.getBlocks().size() + " blocks, "
			+ GoalAdvisor.percent(p.getDoChanceNoBlocks()) + " without.<br>"
			+ (p.getNetPoints() == null ? "" : "Points per task you do, less the skips: " + signed(p.getNetPoints()))
			+ "</html>";
	}

	private void drawPlan(GoalAdvisor.MasterPlan p)
	{
		GoalData.Master m = p.getMaster();
		if (!p.isUsable())
		{
			content.add(wrapped(p.getWhyNot() + " to get tasks from " + m.getMaster() + ".", SKIP_COLOR));
		}
		if (p.getNote() != null)
		{
			content.add(wrapped(p.getNote(), ColorScheme.LIGHT_GRAY_COLOR));
			content.add(Box.createVerticalStrut(4));
		}
		content.add(wrapped(GoalAdvisor.percent(p.getDoChance()) + " of tasks suit the goal after blocking ("
			+ GoalAdvisor.percent(p.getDoChanceNoBlocks()) + " before). About "
			+ (Double.isInfinite(p.getSkipsPerTask()) ? "every task" : String.format(Locale.ROOT, "%.1f", p.getSkipsPerTask())
			+ " skips") + " for each task you do.", ColorScheme.LIGHT_GRAY_COLOR));
		if (p.getNetPoints() != null)
		{
			String earn = m.getPoints() > 0
				? "+" + Math.round(m.getPoints() * advisor.getData().getPointsStreakFactor()) + " a task with streak bonuses"
				: "no base points (only his task modifiers)";
			content.add(wrapped("Points: " + earn + ", " + m.getSkipCost() + " a skip, so " + signed(p.getNetPoints())
				+ " for each task you do.", p.getNetPoints() < 0 ? SKIP_COLOR : ColorScheme.LIGHT_GRAY_COLOR));
			if (p.getNetPoints() < 0 && m.getId() != 10)
			{
				content.add(wrapped(TURAEL_TIP, MUTED_COLOR));
			}
		}

		content.add(Box.createVerticalStrut(6));
		content.add(section("Do (" + GoalAdvisor.percent(p.getDoChance()) + ")"));
		if (p.getDoTasks().isEmpty())
		{
			content.add(line("None you can get yet", MUTED_COLOR));
		}
		for (GoalAdvisor.TaskOdds t : p.getDoTasks())
		{
			String share = t.getShare() < 1 ? ", " + GoalAdvisor.percent(t.getShare()) + " of her places" : "";
			JLabel l = line(t.getTask() + "  " + GoalAdvisor.percent(t.getChance()) + share
				+ (t.getXpHour() == null ? "" : "  " + t.getXpHour() + "/h"),
				t.getRating() == GoalAdvisor.Rating.OK ? FINE_COLOR : DO_COLOR);
			l.setToolTipText(tip(t.getRating().name().charAt(0) + t.getRating().name().substring(1).toLowerCase(Locale.ROOT)
				+ (t.getNote() == null ? "" : ". " + t.getNote())));
			content.add(l);
		}

		content.add(Box.createVerticalStrut(6));
		content.add(section("Block (" + m.getBlockCost() + " points each)"));
		if (p.getBlocks().isEmpty())
		{
			content.add(line("Nothing to block", MUTED_COLOR));
		}
		for (GoalAdvisor.TaskOdds t : p.getBlocks())
		{
			JLabel l = line(t.getTask() + "  " + GoalAdvisor.percent(t.getChance()), BLOCK_COLOR);
			l.setToolTipText("Weight " + t.getWeight() + ": " + GoalAdvisor.percent(t.getChance()) + " of "
				+ m.getMaster() + "'s tasks before blocking");
			content.add(l);
		}

		content.add(Box.createVerticalStrut(6));
		content.add(section("Skip (" + m.getSkipCost() + " points each)"));
		String skips = p.getSkips().stream().map(GoalAdvisor.TaskOdds::getTask).collect(Collectors.joining(", "));
		JLabel skipLabel = wrapped(skips.isEmpty() ? "Nothing left to skip" : skips, SKIP_COLOR);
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

	private static JLabel line(String text, Color color)
	{
		JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(color);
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
