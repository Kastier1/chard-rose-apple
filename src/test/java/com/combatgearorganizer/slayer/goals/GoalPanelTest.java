package com.combatgearorganizer.slayer.goals;

import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GoalPanelTest
{
	private static GoalAdvisor advisor;

	@BeforeClass
	public static void load() throws Exception
	{
		advisor = new GoalAdvisor(GoalData.load(new Gson()));
	}

	@Test
	public void noGoalAsksForOne() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			assertTrue(text(p).contains(GoalPanel.PICK_A_GOAL));
		});
	}

	@Test
	public void showsTheCurrentTaskAndTheBestMastersPlan() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, PlayerLevels.of(99, 126, 99, 99, 99, 99), 6, 5, 127,
				"Metal dragons", null));
			String all = text(p);
			assertTrue(all, all.contains("Metal dragons: skip (30 points), or block it"));
			assertTrue(all, all.contains("Duradel"));
			assertTrue(all, all.contains("Block (100 points each)"));
			assertTrue(all, all.contains("Smoke devils"));
			assertFalse("no picker text while a goal is set", all.contains(GoalPanel.PICK_A_GOAL));
		});
	}

	@Test
	public void loggedOutSaysLevelsAreAssumed() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, PlayerLevels.UNKNOWN, 6, 0, 0, null, null));
			assertTrue(text(p).contains(GoalPanel.LOGGED_OUT));
		});
	}

	@Test
	public void pickingAGoalReportsIt() throws Exception
	{
		AtomicReference<TrainingGoal> picked = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, picked::set);
			// Drawing the state doesn't count as the player picking
			p.update(new GoalPanel.State(TrainingGoal.NONE, PlayerLevels.UNKNOWN, 6, 0, 0, null, null));
			assertNull(picked.get());
			find(p, javax.swing.JComboBox.class).get(0).setSelectedItem(TrainingGoal.ICE_BARRAGE);
		});
		assertEquals(TrainingGoal.ICE_BARRAGE, picked.get());
	}

	@Test
	public void everyMasterCanBeShown() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, PlayerLevels.of(70, 90, 1, 70, 94, 1), 6, 0, 0, null,
				null));
			@SuppressWarnings("unchecked")
			javax.swing.JComboBox<String> masters = find(p, javax.swing.JComboBox.class).get(1);
			for (int i = 0; i < masters.getItemCount(); i++)
			{
				String name = masters.getItemAt(i).replaceFirst(" .*", "");
				masters.setSelectedIndex(i);
				assertEquals(name, masters.getSelectedItem().toString().replaceFirst(" .*", ""));
			}
		});
	}

	private static String text(Container c)
	{
		StringBuilder b = new StringBuilder();
		for (JLabel l : find(c, JLabel.class))
		{
			b.append(l.getText().replaceAll("<[^>]+>", "")).append('\n');
		}
		return b.toString();
	}

	@SuppressWarnings("unchecked")
	private static <T> List<T> find(Container c, Class<T> type)
	{
		List<T> out = new ArrayList<>();
		for (Component k : c.getComponents())
		{
			if (type.isInstance(k))
			{
				out.add((T) k);
			}
			if (k instanceof Container)
			{
				out.addAll(find((Container) k, type));
			}
		}
		return out;
	}
}
