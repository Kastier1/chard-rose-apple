package com.combatgearorganizer.slayer.goals;

import com.combatgearorganizer.slayer.SlayerMasters;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;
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
		System.setProperty("java.awt.headless", "true");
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
			PlayerLevels lvls = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 420, 7, false,
				Collections.emptySet(), Collections.emptySet());
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, lvls, 0, SlayerMasters.DURADEL, 127,
				"Metal dragons", null));
			String all = text(p);
			assertTrue(all, all.contains("Metal dragons: skip (30 pts), or block"));
			assertTrue(all, all.contains("7 block slots (auto) - 420 pts"));
			assertTrue(all, all.contains("Block (100 points each)"));
			assertTrue(all, all.contains("Krystilia"));
			assertTrue(all, all.contains("Duradel"));
			assertTrue(all, all.contains("Dust devils"));
			assertFalse("no picker text while a goal is set", all.contains(GoalPanel.PICK_A_GOAL));
		});
	}

	@Test
	public void remembersPickedMasterPerGoalAcrossSwitchesAndRestarts() throws Exception
	{
		java.util.Map<TrainingGoal, String> saved = new java.util.EnumMap<>(TrainingGoal.class);
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { }, saved::get, saved::put);
			PlayerLevels lvls = PlayerLevels.of(99, 126, 99, 99, 99, 99);
			p.update(new GoalPanel.State(TrainingGoal.SLAYER_POINTS, lvls, 7, 0, 0, null, null));
			@SuppressWarnings("unchecked")
			List<javax.swing.JComboBox> boxes = find(p, javax.swing.JComboBox.class);
			@SuppressWarnings("unchecked")
			javax.swing.JComboBox<String> masters = boxes.get(boxes.size() - 1);
			for (int i = 0; i < masters.getItemCount(); i++)
			{
				if (masters.getItemAt(i).startsWith("Mazchna"))
				{
					masters.setSelectedIndex(i);
					break;
				}
			}
			assertEquals("Mazchna", saved.get(TrainingGoal.SLAYER_POINTS));

			// Switch to another goal and back -> Mazchna stays selected for Slayer Points
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, lvls, 7, 0, 0, null, null));
			p.update(new GoalPanel.State(TrainingGoal.SLAYER_POINTS, lvls, 7, 0, 0, null, null));
			assertTrue(masters.getSelectedItem().toString().startsWith("Mazchna"));

			// Fresh panel (simulating RuneLite restart) restores Mazchna from saved config
			GoalPanel restarted = new GoalPanel(advisor, g -> { }, saved::get, saved::put);
			restarted.update(new GoalPanel.State(TrainingGoal.SLAYER_POINTS, lvls, 7, 0, 0, null, null));
			@SuppressWarnings("unchecked")
			List<javax.swing.JComboBox> rBoxes = find(restarted, javax.swing.JComboBox.class);
			@SuppressWarnings("unchecked")
			javax.swing.JComboBox<String> restartedMasters = rBoxes.get(rBoxes.size() - 1);
			assertTrue(restartedMasters.getSelectedItem().toString().startsWith("Mazchna"));
		});
	}

	@Test
	public void showsLiveBlockProgressAndUnblockAlerts() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			java.util.Map<Integer, java.util.Set<Integer>> blocks = new java.util.HashMap<>();
			blocks.put(SlayerMasters.DURADEL, new java.util.HashSet<>(java.util.Arrays.asList(127, 49)));
			PlayerLevels live = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 500, 6, 12, 0, false,
				Collections.emptySet(), Collections.emptySet(), true,
				Collections.singleton("Hot stuff"), blocks);
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, live, 0, SlayerMasters.DURADEL, 127,
				"Metal dragons", null));
			// Switch master box to Duradel
			@SuppressWarnings("unchecked")
			List<javax.swing.JComboBox> dBoxes = find(p, javax.swing.JComboBox.class);
			@SuppressWarnings("unchecked")
			javax.swing.JComboBox<String> masters = dBoxes.get(dBoxes.size() - 1);
			for (int i = 0; i < masters.getItemCount(); i++)
			{
				if (masters.getItemAt(i).startsWith("Duradel"))
				{
					masters.setSelectedIndex(i);
					break;
				}
			}
			String all = text(p);
			assertTrue(all, all.contains("Unblock for this goal"));
			assertTrue(all, all.contains("Dust devils"));
			assertTrue(all, all.contains("Block (100 pts - 1/6 set)"));
			assertTrue(all, all.contains(GoalPanel.LIVE_DATA_NOTE));
		});
	}

	@Test
	public void showsLiveMilestoneCalloutForSlayerPoints() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			PlayerLevels streak49 = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 7, 49, 0, false,
				Collections.emptySet(), Collections.emptySet());
			p.update(new GoalPanel.State(TrainingGoal.SLAYER_POINTS, streak49, 0, 0, 0, null, null));
			String all = text(p);
			assertTrue(all, all.contains("Point boosting"));
			assertTrue(all, all.contains("Next task is #50 (15x): go to Konar for 300 pts!"));
			assertTrue(all, all.contains("Mazchna"));
		});
	}

	@Test
	public void warnsWhenMagicIsBelow94ForBarrage() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, PlayerLevels.of(75, 100, 1, 70, 82, 50), 0, 0, 0,
				null, null));
			assertTrue(text(p).contains("use Ice Burst until 94 Magic"));
		});
	}

	@Test
	public void loggedOutSaysLevelsAreAssumed() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, PlayerLevels.UNKNOWN, 0, 0, 0, null, null));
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
			p.update(new GoalPanel.State(TrainingGoal.NONE, PlayerLevels.UNKNOWN, 0, 0, 0, null, null));
			assertNull(picked.get());
			find(p, javax.swing.JComboBox.class).get(0).setSelectedItem(TrainingGoal.SLAYER_XP);
		});
		assertEquals(TrainingGoal.SLAYER_XP, picked.get());
	}

	@Test
	public void huntSpecificTaskShowsTargetPickerAndUnlockNotice() throws Exception
	{
		AtomicReference<String> pickedTarget = new AtomicReference<>();
		AtomicReference<Boolean> pickedSustain = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { }, g -> null, (g, m) -> { }, pickedTarget::set,
				pickedSustain::set);
			PlayerLevels locked = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 6, 50, 0, false,
				Collections.emptySet(), Collections.emptySet(), true, Collections.emptySet(), Collections.emptyMap());
			p.update(new GoalPanel.State(TrainingGoal.HUNT_TASK, locked, 0, SlayerMasters.DURADEL, 90,
				"Lizardmen", null, "Lizardmen", true));
			String all = text(p);
			assertTrue(all, all.contains("Target task"));
			assertTrue(all, all.contains("Reptile got ripped"));
			assertTrue(all, all.contains("Lizardmen: do it"));
			assertTrue(all, all.contains("quick fillers"));
			assertTrue(all, all.contains("Metal dragons"));

			// Typing into the search bar filters tasks and clicking a match picks it
			javax.swing.JTextField search = find(p, javax.swing.JTextField.class).get(0);
			search.setText("hyd");
			List<javax.swing.JButton> matchButtons = find(p, javax.swing.JButton.class);
			javax.swing.JButton hydrasBtn = matchButtons.stream().filter(b -> "Hydras".equals(b.getText()))
				.findFirst().orElseThrow(() -> new AssertionError("Missing Hydras search match"));
			hydrasBtn.doClick(0);
			assertEquals("Hydras", pickedTarget.get());
			assertEquals("", search.getText());

			// Toggling "Do fast tasks for points" reports the change
			javax.swing.JCheckBox sustain = find(p, javax.swing.JCheckBox.class).get(0);
			assertTrue(sustain.isSelected());
			sustain.doClick(0);
			assertEquals(Boolean.FALSE, pickedSustain.get());

			// Once unlocked, the unlock warning disappears
			PlayerLevels unlocked = PlayerLevels.of(99, 126, 99, 99, 99, 99, true, 0, 500, 6, 50, 0, false,
				Collections.emptySet(), Collections.emptySet(), true,
				Collections.singleton("Reptile got ripped"), Collections.emptyMap());
			p.update(new GoalPanel.State(TrainingGoal.HUNT_TASK, unlocked, 0, SlayerMasters.DURADEL, 90,
				"Lizardmen", null, "Lizardmen", true));
			assertFalse(text(p).contains("currently locked"));
		});
	}

	@Test
	public void masterDropdownHidesLockedMastersUntilToggled() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			// 50 combat, 40 Slayer, no Shilo Village / Lost City -> cannot use Duradel, Mortimer, Nieve, Konar, Chaeldar
			PlayerLevels low = PlayerLevels.of(40, 50, 1, 40, 50, 50, false, 0, 100, 3, 10, 0, true,
				Collections.singleton("PRIEST_IN_PERIL"), Collections.emptySet());
			p.update(new GoalPanel.State(TrainingGoal.SLAYER_POINTS, low, 0, 0, 0, null, null));
			@SuppressWarnings("unchecked")
			List<javax.swing.JComboBox> boxes = find(p, javax.swing.JComboBox.class);
			@SuppressWarnings("unchecked")
			javax.swing.JComboBox<String> masters = boxes.get(boxes.size() - 1);
			for (int i = 0; i < masters.getItemCount(); i++)
			{
				assertFalse("Locked Duradel should be hidden by default", masters.getItemAt(i).startsWith("Duradel"));
			}
			// Toggling "Show locked masters" reveals them
			javax.swing.JCheckBox showLocked = find(p, javax.swing.JCheckBox.class).stream()
				.filter(cb -> "Show locked masters".equals(cb.getText())).findFirst()
				.orElseThrow(() -> new AssertionError("Missing Show locked masters checkbox"));
			showLocked.doClick(0);
			boolean foundLockedDuradel = false;
			for (int i = 0; i < masters.getItemCount(); i++)
			{
				if (masters.getItemAt(i).startsWith("Duradel"))
				{
					foundLockedDuradel = true;
				}
			}
			assertTrue("Duradel should appear once Show locked masters is checked", foundLockedDuradel);
		});
	}

	@Test
	public void everyGoalAndMasterRendersWithinSidebarWidthAndWrapsTooltips() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			for (TrainingGoal goal : TrainingGoal.values())
			{
				if (goal == TrainingGoal.NONE)
				{
					continue;
				}
				p.update(new GoalPanel.State(goal, PlayerLevels.of(99, 126, 99, 99, 99, 99), 7,
					SlayerMasters.DURADEL, 127, "Metal dragons", null));
				p.setSize(new Dimension(PluginPanel.PANEL_WIDTH - 20, 2000));
				p.doLayout();
				@SuppressWarnings("unchecked")
				List<javax.swing.JComboBox> boxes = find(p, javax.swing.JComboBox.class);
				@SuppressWarnings("unchecked")
				javax.swing.JComboBox<String> masters = boxes.get(boxes.size() - 1);
				for (int i = 0; i < masters.getItemCount(); i++)
				{
					String name = masters.getItemAt(i).replaceFirst(" .*", "");
					masters.setSelectedIndex(i);
					assertEquals(name, masters.getSelectedItem().toString().replaceFirst(" .*", ""));
					// Every non-null tooltip must be HTML-wrapped so it doesn't stretch across the monitor
					for (JLabel label : find(p, JLabel.class))
					{
						String tip = label.getToolTipText();
						if (tip != null)
						{
							assertTrue("unwrapped tooltip: " + tip, tip.startsWith("<html>"));
						}
					}
				}
			}
		});
	}

	@Test
	public void rendersShoppingPlanCostReadyAndDeficitLines() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			GoalPanel p = new GoalPanel(advisor, g -> { });
			PlayerLevels shortPts = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 120, 5, 50, 0, false,
				Collections.emptySet(), Collections.emptySet(), true, Collections.emptySet(), Collections.emptyMap());
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, shortPts, 0, SlayerMasters.DURADEL, 0, null, null));
			String deficitText = text(p);
			assertTrue(deficitText, deficitText.contains("Plan cost:"));
			assertTrue(deficitText, deficitText.contains("need"));
			assertTrue(deficitText, deficitText.contains("Mazchna"));

			PlayerLevels readyPts = PlayerLevels.of(99, 126, 99, 99, 99, 99, false, 0, 1200, 5, 50, 0, false,
				Collections.emptySet(), Collections.emptySet(), true, Collections.emptySet(), Collections.emptyMap());
			p.update(new GoalPanel.State(TrainingGoal.ICE_BARRAGE, readyPts, 0, SlayerMasters.DURADEL, 0, null, null));
			String readyText = text(p);
			assertTrue(readyText, readyText.contains("Plan cost:"));
			assertTrue(readyText, readyText.contains("ready!"));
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
