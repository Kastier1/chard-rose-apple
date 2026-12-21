package com.combatgearorganizer.slayer;

import com.combatgearorganizer.Bonuses;
import com.combatgearorganizer.CombatTabPanel;
import com.combatgearorganizer.GearSlot;
import com.combatgearorganizer.dps.GearPiece;
import com.combatgearorganizer.dps.Levels;
import com.combatgearorganizer.dps.OwnedGear;
import com.google.gson.Gson;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.ui.PluginPanel;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class LoadoutPanelTest
{
	private static SlayerLocationData data;

	@BeforeClass
	public static void load() throws Exception
	{
		System.setProperty("java.awt.headless", "true");
		try (Reader r = new InputStreamReader(SlayerHelper.class.getResourceAsStream("slayer_locations.json"),
			StandardCharsets.UTF_8))
		{
			data = new Gson().fromJson(r, SlayerLocationData.class);
		}
	}

	private static GearPiece whip()
	{
		return new GearPiece(ItemID.ABYSSAL_WHIP, "Abyssal whip", GearSlot.WEAPON, false,
			Bonuses.builder().slash(82).strength(82).attackSpeed(4).build());
	}

	private static GearPiece emberlight()
	{
		return new GearPiece(ItemID.EMBERLIGHT, "Emberlight", GearSlot.WEAPON, false,
			Bonuses.builder().stab(15).slash(52).strength(40).attackSpeed(4).build());
	}

	private static GearPiece slayerHelm()
	{
		return new GearPiece(ItemID.SLAYER_HELM_I, "Slayer helmet (i)", GearSlot.HEAD, false,
			Bonuses.builder().range(3).magic(3).build());
	}

	private static GearPiece dragonDefender()
	{
		return new GearPiece(12954, "Dragon defender", GearSlot.SHIELD, false,
			Bonuses.builder().stab(25).slash(24).crush(23).strength(6).build());
	}

	@Test
	public void loggedOutAndNoTaskStatesRenderCleanly() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			CombatTabPanel organizer = new CombatTabPanel(t -> { }, g -> { }, () -> { }, () -> { }, () -> { });
			LoadoutPanel p = new LoadoutPanel(null, organizer);
			assertTrue(text(p).contains(LoadoutPanel.LOGGED_OUT));
			assertFalse("Bank organizer drawer starts collapsed", p.isOrganizerExpanded());

			Map<GearSlot, GearPiece> worn = new EnumMap<>(GearSlot.class);
			worn.put(GearSlot.WEAPON, whip());
			p.update(new LoadoutPanel.State(true, SlayerTaskState.NONE, Collections.emptyList(), null,
				worn, null, new OwnedGear(true, Collections.singletonList(whip()), Levels.MAXED)));
			String all = text(p);
			assertTrue(all, all.contains("Equipped now"));
			assertTrue(all, all.contains("Melee +82 atk, +82 str"));
			assertTrue(all, all.contains("Get a Slayer task"));

			// Expanding the drawer reveals the bank organizer
			p.setOrganizerExpanded(true);
			assertTrue(p.isOrganizerExpanded());
			assertTrue(organizer.isShowing() || organizer.getParent().isVisible());
		});
	}

	@Test
	public void showsLiveDpsRecommendedSwapAndComparePin() throws Exception
	{
		SlayerLocationData.TaskEntry demons = data.findTask(-1, "Greater demons");
		assertNotNull(demons);
		SlayerTaskState task = new SlayerTaskState(demons.getTaskId(), demons.getName(), 120, 120,
			SlayerMasters.DURADEL, 0, null);
		List<GearPiece> bankAndWorn = Arrays.asList(whip(), emberlight(), slayerHelm(), dragonDefender());
		OwnedGear owned = new OwnedGear(true, bankAndWorn, Levels.MAXED);

		SwingUtilities.invokeAndWait(() ->
		{
			LoadoutPanel p = new LoadoutPanel(null, null);
			// Wearing only Abyssal whip; Emberlight + Slayer helmet (i) + Dragon defender sit in the bank
			Map<GearSlot, GearPiece> wornWhip = new EnumMap<>(GearSlot.class);
			wornWhip.put(GearSlot.WEAPON, whip());
			p.update(new LoadoutPanel.State(true, task, demons.getVariants(), "Greater demon",
				wornWhip, null, owned));

			String before = text(p);
			assertTrue(before, before.contains("Greater demons"));
			assertTrue(before, before.contains("Equipped now"));
			assertTrue(before, before.contains("Recommended (your gear)"));
			assertTrue(before, before.contains("Swap in:"));
			assertTrue(before, before.contains("Emberlight"));
			assertTrue(before, before.contains("Slayer helmet (i)"));
			assertTrue(before, before.contains("vs best"));

			// Pin the whip setup, then equip Emberlight + Slayer helmet (i) + Dragon defender -> live positive delta!
			JButton pin = button(p, LoadoutPanel.PIN_LABEL);
			pin.doClick(0);

			Map<GearSlot, GearPiece> wornBest = new EnumMap<>(GearSlot.class);
			wornBest.put(GearSlot.WEAPON, emberlight());
			wornBest.put(GearSlot.HEAD, slayerHelm());
			wornBest.put(GearSlot.SHIELD, dragonDefender());
			p.update(new LoadoutPanel.State(true, task, demons.getVariants(), "Greater demon",
				wornBest, null, owned));

			String after = text(p);
			assertTrue(after, after.contains("Best owned!"));
			assertTrue(after, after.contains("Already wearing this setup!"));
			assertTrue(after, after.contains("vs Abyssal whip"));
			assertTrue(after, after.contains("+"));

			// Turning off Potions and Prayer updates DPS cleanly
			double dpsWithBuffs = firstDps(after);
			for (JCheckBox cb : find(p, JCheckBox.class))
			{
				cb.doClick(0);
			}
			double dpsUnbuffed = firstDps(text(p));
			assertTrue("Unbuffed DPS (" + dpsUnbuffed + ") should be lower than buffed (" + dpsWithBuffs + ")",
				dpsUnbuffed < dpsWithBuffs);

			// Fits inside sidebar width and wraps every tooltip in HTML
			p.setSize(new Dimension(PluginPanel.PANEL_WIDTH - 20, 2000));
			p.doLayout();
			for (JComponent comp : find(p, JComponent.class))
			{
				String tip = comp.getToolTipText();
				if (tip != null)
				{
					assertTrue("unwrapped tooltip: " + tip, tip.startsWith("<html>"));
				}
			}
		});
	}

	@Test
	public void tagTaskGearButtonInvokesCallbackAndShowsStatus() throws Exception
	{
		SlayerLocationData.TaskEntry demons = data.findTask(-1, "Greater demons");
		assertNotNull(demons);
		SlayerTaskState task = new SlayerTaskState(demons.getTaskId(), demons.getName(), 120, 120,
			SlayerMasters.DURADEL, 0, null);
		List<GearPiece> bankAndWorn = Arrays.asList(whip(), emberlight(), slayerHelm(), dragonDefender());
		OwnedGear owned = new OwnedGear(true, bankAndWorn, Levels.MAXED);
		List<LoadoutPanel.TaskTagRequest> requests = new ArrayList<>();

		SwingUtilities.invokeAndWait(() ->
		{
			LoadoutPanel p = new LoadoutPanel(null, null, requests::add);
			Map<GearSlot, GearPiece> worn = new EnumMap<>(GearSlot.class);
			worn.put(GearSlot.WEAPON, whip());
			p.update(new LoadoutPanel.State(true, task, demons.getVariants(), "Greater demon",
				worn, null, owned));

			JButton tagBtn = button(p, LoadoutPanel.TAG_TASK_LABEL);
			tagBtn.doClick(0);
			assertEquals(1, requests.size());
			assertEquals("Greater demons", requests.get(0).getTaskName());
			assertEquals("Emberlight", requests.get(0).getRecommended().getName());

			p.showTagStatus("Tagged 4 items to 'slayer-task'.", false);
			assertTrue(text(p).contains("Tagged 4 items to 'slayer-task'."));
		});
	}

	private static double firstDps(String text)
	{
		for (String line : text.split("\n"))
		{
			if (line.trim().endsWith(" DPS"))
			{
				return Double.parseDouble(line.trim().replace(" DPS", ""));
			}
		}
		throw new AssertionError("No DPS line in:\n" + text);
	}

	private static JButton button(Container c, String label)
	{
		for (JButton b : find(c, JButton.class))
		{
			if (label.equals(b.getText()))
			{
				return b;
			}
		}
		throw new AssertionError("No button: " + label);
	}

	private static String text(Container c)
	{
		StringBuilder b = new StringBuilder();
		for (JLabel l : find(c, JLabel.class))
		{
			if (l.getText() != null && !l.getText().isEmpty())
			{
				b.append(l.getText().replaceAll("<[^>]+>", "")).append('\n');
			}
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
