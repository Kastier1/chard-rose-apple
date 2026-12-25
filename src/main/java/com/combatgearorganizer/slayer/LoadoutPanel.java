package com.combatgearorganizer.slayer;

import com.combatgearorganizer.Bonuses;
import com.combatgearorganizer.GearSlot;
import com.combatgearorganizer.GearStyle;
import com.combatgearorganizer.dps.GearPiece;
import com.combatgearorganizer.dps.GearRanking;
import com.combatgearorganizer.dps.OwnedGear;
import com.combatgearorganizer.dps.Target;
import com.combatgearorganizer.dps.WeaponRanker;
import com.combatgearorganizer.dps.WeaponScore;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import lombok.Value;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;

/**
 * The Loadout tab of the side panel: shows the player's currently equipped gear and live DPS against the current
 * Slayer task, lets them pin a setup to compare alternatives, displays the full recommended 11-slot loadout from their
 * own gear (highlighting pieces to swap in), and keeps the Bank tab organizer tucked in a collapsible drawer at the
 * bottom. Swing thread only.
 */
public class LoadoutPanel extends JPanel
{
	static final String LOGGED_OUT = "Log in to see your equipped gear, live DPS and recommended loadout.";
	static final String NO_TASK = "Get a Slayer task (or type ::slayertask <name>) to see live DPS and recommended gear.";
	static final String NO_COMBAT_DATA = "No defence stats in the data for this monster.";
	static final String PIN_LABEL = "Pin to compare";
	static final String UPDATE_PIN_LABEL = "Update pin";
	static final String CLEAR_PIN_LABEL = "Clear";
	static final String TAG_TASK_LABEL = "Tag task gear";
	static final String ORGANIZER_DRAWER = "Bank tab organizer";

	static final Color GOOD_COLOR = new Color(110, 200, 90);
	static final Color SWAP_COLOR = new Color(255, 152, 31);
	static final Color WORSE_COLOR = new Color(230, 80, 60);
	static final Color MUTED_COLOR = new Color(150, 150, 150);
	private static final Color TILE_BG = ColorScheme.DARKER_GRAY_COLOR;
	private static final Color TILE_BORDER = new Color(68, 68, 68);
	private static final Color EMPTY_BORDER = new Color(48, 48, 48);
	private static final int TEXT_WIDTH = 152;
	private static final int TILE_W = 42;
	private static final int TILE_H = 36;

	/** The 11 OSRS Worn Equipment slots positioned in the classic 3x5 paperdoll layout: {slot, col, row}. */
	private static final Object[][] PAPERDOLL = {
		{GearSlot.HEAD, 1, 0, "Head"},
		{GearSlot.CAPE, 0, 1, "Cape"},
		{GearSlot.NECK, 1, 1, "Neck"},
		{GearSlot.AMMO, 2, 1, "Ammo"},
		{GearSlot.WEAPON, 0, 2, "Wep"},
		{GearSlot.BODY, 1, 2, "Body"},
		{GearSlot.SHIELD, 2, 2, "Shld"},
		{GearSlot.LEGS, 1, 3, "Legs"},
		{GearSlot.HANDS, 0, 4, "Hand"},
		{GearSlot.FEET, 1, 4, "Feet"},
		{GearSlot.RING, 2, 4, "Ring"},
	};

	public enum StyleFilter
	{
		BEST("Best", null),
		MELEE("Melee", GearStyle.MELEE),
		RANGED("Range", GearStyle.RANGED),
		MAGIC("Magic", GearStyle.MAGIC);

		private final String label;
		private final GearStyle style;

		StyleFilter(String label, GearStyle style)
		{
			this.label = label;
			this.style = style;
		}

		public String getLabel()
		{
			return label;
		}

		public GearStyle getStyle()
		{
			return style;
		}
	}

	/** Immutable snapshot pushed from the client thread whenever worn gear, bank gear, levels or task changes. */
	@Value
	public static class State
	{
		public static final State LOGGED_OUT = new State(false, SlayerTaskState.NONE, Collections.emptyList(),
			null, Collections.emptyMap(), null, OwnedGear.NONE, false);

		boolean loggedIn;
		SlayerTaskState task;
		List<SlayerLocationData.Variant> variants;
		/** Monster variant selected on the Slayer tab (or null for default). */
		String selectedVariant;
		Map<GearSlot, GearPiece> worn;
		GearPiece quiverAmmo;
		OwnedGear ownedGear;
		/** True when every place for this task/trip is in the Wilderness (enables +50% Wilderness weapons). */
		boolean wildernessOnly;

		public State(boolean loggedIn, SlayerTaskState task, List<SlayerLocationData.Variant> variants,
			String selectedVariant, Map<GearSlot, GearPiece> worn, GearPiece quiverAmmo, OwnedGear ownedGear)
		{
			this(loggedIn, task, variants, selectedVariant, worn, quiverAmmo, ownedGear, false);
		}

		public State(boolean loggedIn, SlayerTaskState task, List<SlayerLocationData.Variant> variants,
			String selectedVariant, Map<GearSlot, GearPiece> worn, GearPiece quiverAmmo, OwnedGear ownedGear,
			boolean wildernessOnly)
		{
			this.loggedIn = loggedIn;
			this.task = task;
			this.variants = variants;
			this.selectedVariant = selectedVariant;
			this.worn = worn;
			this.quiverAmmo = quiverAmmo;
			this.ownedGear = ownedGear;
			this.wildernessOnly = wildernessOnly;
		}
	}

	/** Payload handed to the plugin when the player clicks "Tag task gear". */
	@Value
	public static class TaskTagRequest
	{
		String taskName;
		SlayerLocationData.Variant variant;
		WeaponScore recommended;
	}

	/** Pinned equipped snapshot for live A/B loadout comparisons. */
	@Value
	private static class PinnedSetup
	{
		String label;
		Map<GearSlot, GearPiece> worn;
		GearPiece quiverAmmo;
	}

	private final SlayerIcons icons;
	private final JComponent bankOrganizer;
	private final Consumer<TaskTagRequest> onTagTaskGear;
	private final JPanel body = new JPanel();
	private final JPanel drawerHolder = new JPanel(new BorderLayout());
	private final JLabel drawerArrow = new JLabel();
	private final JComboBox<String> variantBox = new JComboBox<>();
	private final JCheckBox potionsBox = new JCheckBox("Potions", true);
	private final JCheckBox prayerBox = new JCheckBox("Prayer", true);

	private State state = State.LOGGED_OUT;
	private String lastTaskKey;
	private String lastSlayerSelected;
	private String activeVariant;
	private StyleFilter styleFilter = StyleFilter.BEST;
	private PinnedSetup pinned;
	private String tagStatus;
	private boolean tagStatusIsError;
	private boolean organizerExpanded;
	private boolean updating;

	/**
	 * @param icons         loads OSRS item sprites; may be null in headless tests
	 * @param bankOrganizer the CombatTabPanel tucked inside the collapsible drawer at the bottom; may be null
	 */
	public LoadoutPanel(SlayerIcons icons, JComponent bankOrganizer)
	{
		this(icons, bankOrganizer, null);
	}

	/**
	 * @param icons         loads OSRS item sprites; may be null in headless tests
	 * @param bankOrganizer the CombatTabPanel tucked inside the collapsible drawer at the bottom; may be null
	 * @param onTagTaskGear invoked when the player clicks "Tag task gear" to populate the slayer-task Bank Tag tab
	 */
	public LoadoutPanel(SlayerIcons icons, JComponent bankOrganizer, Consumer<TaskTagRequest> onTagTaskGear)
	{
		this.icons = icons;
		this.bankOrganizer = bankOrganizer;
		this.onTagTaskGear = onTagTaskGear;

		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
		setOpaque(false);

		variantBox.setAlignmentX(LEFT_ALIGNMENT);
		variantBox.setPrototypeDisplayValue("Greater Nechryael");
		variantBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, variantBox.getPreferredSize().height));
		variantBox.setToolTipText(tip("Pick which monster on your task to calculate DPS against."));
		variantBox.addActionListener(e ->
		{
			if (!updating && variantBox.getSelectedItem() != null)
			{
				activeVariant = variantBox.getSelectedItem().toString();
				draw();
			}
		});

		for (JCheckBox cb : new JCheckBox[]{potionsBox, prayerBox})
		{
			cb.setOpaque(false);
			cb.setFont(FontManager.getRunescapeSmallFont());
			cb.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
			cb.setFocusPainted(false);
			cb.addActionListener(e ->
			{
				if (!updating)
				{
					draw();
				}
			});
		}
		potionsBox.setToolTipText(tip("Assume Super combat / Ranging / Magic potion boosts."));
		prayerBox.setToolTipText(tip("Assume your best offensive prayer (Piety / Rigour / Augury when unlocked)."));

		body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
		body.setOpaque(false);
		body.setAlignmentX(LEFT_ALIGNMENT);
		add(body);

		if (bankOrganizer != null)
		{
			add(Box.createVerticalStrut(10));
			add(buildOrganizerDrawer());
		}

		draw();
	}

	/** Updates the panel with fresh game state. Swing thread only. */
	public void update(State next)
	{
		State incoming = next == null ? State.LOGGED_OUT : next;
		if (incoming.equals(this.state))
		{
			return;
		}
		String taskKey = incoming.getTask().hasTask()
			? PanelMemory.taskKey(incoming.getTask().getTaskId(), incoming.getTask().getName()) : null;
		boolean taskChanged = !Objects.equals(taskKey, lastTaskKey);
		boolean slayerSelectionChanged = !Objects.equals(incoming.getSelectedVariant(), lastSlayerSelected);
		lastTaskKey = taskKey;
		lastSlayerSelected = incoming.getSelectedVariant();
		if (taskChanged || slayerSelectionChanged)
		{
			activeVariant = incoming.getSelectedVariant();
			tagStatus = null;
		}
		this.state = incoming;
		draw();
	}

	/** Shows a status line beneath "Tag task gear" (e.g. "Tagged 11 items to 'slayer-task'"). Swing thread only. */
	public void showTagStatus(String message, boolean error)
	{
		this.tagStatus = message;
		this.tagStatusIsError = error;
		draw();
	}

	/** Syncs the variant when the player clicks a different monster on the Slayer tab. Swing thread only. */
	public void setSelectedVariant(String variantName)
	{
		if (Objects.equals(variantName, lastSlayerSelected))
		{
			return;
		}
		lastSlayerSelected = variantName;
		activeVariant = variantName;
		draw();
	}

	/** Expands or collapses the Bank tab organizer drawer at the bottom. */
	public void setOrganizerExpanded(boolean expanded)
	{
		if (bankOrganizer == null || organizerExpanded == expanded)
		{
			return;
		}
		organizerExpanded = expanded;
		syncOrganizerDrawer();
		revalidate();
		repaint();
	}

	boolean isOrganizerExpanded()
	{
		return organizerExpanded;
	}

	State getState()
	{
		return state;
	}

	private JPanel buildOrganizerDrawer()
	{
		JPanel wrapper = new JPanel();
		wrapper.setLayout(new BoxLayout(wrapper, BoxLayout.Y_AXIS));
		wrapper.setOpaque(false);
		wrapper.setAlignmentX(LEFT_ALIGNMENT);
		wrapper.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(55, 55, 55)));

		JPanel header = new JPanel(new BorderLayout(4, 0));
		header.setOpaque(false);
		header.setAlignmentX(LEFT_ALIGNMENT);
		header.setBorder(new EmptyBorder(6, 0, 4, 0));
		header.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
		drawerArrow.setFont(FontManager.getRunescapeBoldFont());
		drawerArrow.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		header.add(drawerArrow, BorderLayout.WEST);

		JLabel hint = new JLabel("Settings in config");
		hint.setFont(FontManager.getRunescapeSmallFont());
		hint.setForeground(MUTED_COLOR);
		hint.setHorizontalAlignment(SwingConstants.RIGHT);
		header.add(hint, BorderLayout.EAST);
		header.setToolTipText(tip("Expand to organize your combat bank tag tab. Tag & layout settings are also in plugin config."));
		header.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				setOrganizerExpanded(!organizerExpanded);
			}
		});
		header.setMaximumSize(new Dimension(Integer.MAX_VALUE, header.getPreferredSize().height));
		wrapper.add(header);

		drawerHolder.setOpaque(false);
		drawerHolder.setAlignmentX(LEFT_ALIGNMENT);
		drawerHolder.setBorder(new EmptyBorder(4, 0, 0, 0));
		drawerHolder.add(bankOrganizer, BorderLayout.NORTH);
		wrapper.add(drawerHolder);

		syncOrganizerDrawer();
		return wrapper;
	}

	private void syncOrganizerDrawer()
	{
		drawerArrow.setText((organizerExpanded ? "v " : "> ") + ORGANIZER_DRAWER);
		drawerHolder.setVisible(organizerExpanded);
	}

	private void draw()
	{
		updating = true;
		try
		{
			body.removeAll();
			if (!state.isLoggedIn())
			{
				body.add(title("Loadout"));
				body.add(wrapped(LOGGED_OUT, ColorScheme.LIGHT_GRAY_COLOR));
				return;
			}

			List<SlayerLocationData.Variant> eligible = countableVariants();
			SlayerLocationData.Variant selected = pickVariant(eligible);
			Target target = selected != null ? GearUp.target(selected, state.isWildernessOnly()) : null;

			if (!state.getTask().hasTask())
			{
				body.add(title("Equipped now"));
				body.add(Box.createVerticalStrut(4));
				body.add(equipmentGrid(state.getWorn(), null, null));
				body.add(Box.createVerticalStrut(6));
				drawWornBonusSummary();
				body.add(Box.createVerticalStrut(6));
				body.add(wrapped(NO_TASK, MUTED_COLOR));
				return;
			}

			// Task + monster selector
			body.add(title(state.getTask().getName()));
			if (eligible.size() > 1)
			{
				variantBox.removeAllItems();
				for (SlayerLocationData.Variant v : eligible)
				{
					variantBox.addItem(v.getName());
				}
				if (selected != null)
				{
					variantBox.setSelectedItem(selected.getName());
				}
				body.add(variantBox);
				body.add(Box.createVerticalStrut(4));
			}
			else if (selected != null && !selected.getName().equalsIgnoreCase(state.getTask().getName()))
			{
				body.add(wrapped(selected.getName(), ColorScheme.LIGHT_GRAY_COLOR));
				body.add(Box.createVerticalStrut(2));
			}

			// Potions & Prayer toggles
			JPanel toggles = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
			toggles.setOpaque(false);
			toggles.setAlignmentX(LEFT_ALIGNMENT);
			toggles.add(potionsBox);
			toggles.add(prayerBox);
			toggles.setMaximumSize(new Dimension(Integer.MAX_VALUE, toggles.getPreferredSize().height));
			body.add(toggles);
			body.add(Box.createVerticalStrut(6));

			if (target == null)
			{
				body.add(section("Equipped now"));
				body.add(equipmentGrid(state.getWorn(), null, null));
				body.add(Box.createVerticalStrut(4));
				body.add(wrapped(NO_COMBAT_DATA, MUTED_COLOR));
				return;
			}

			boolean potions = potionsBox.isSelected();
			boolean prayer = prayerBox.isSelected();
			OwnedGear owned = state.getOwnedGear();
			WeaponRanker.EquippedResult equipped = WeaponRanker.evaluateEquipped(state.getWorn(),
				state.getQuiverAmmo(), owned, target, potions, prayer);
			GearRanking ranking = WeaponRanker.rank(owned, target, potions, prayer);
			WeaponScore overallBest = bestAcrossStyles(ranking);

			drawEquippedSection(equipped, overallBest, selected, target, owned, potions, prayer);
			body.add(Box.createVerticalStrut(10));
			drawRecommendedSection(ranking, equipped.getScore(), owned, selected);
		}
		finally
		{
			updating = false;
			revalidate();
			repaint();
		}
	}

	private void drawEquippedSection(WeaponRanker.EquippedResult equipped, WeaponScore overallBest,
		SlayerLocationData.Variant variant, Target target, OwnedGear owned, boolean potions, boolean prayer)
	{
		body.add(section("Equipped now"));
		WeaponScore eq = equipped.getScore();
		if (eq != null)
		{
			String badge = "";
			Color badgeColor = MUTED_COLOR;
			if (overallBest != null)
			{
				double diff = eq.getDps() - overallBest.getDps();
				if (diff >= -0.05)
				{
					badge = "Best owned!";
					badgeColor = GOOD_COLOR;
				}
				else
				{
					badge = String.format(Locale.ROOT, "%.1f vs best", diff);
					badgeColor = SWAP_COLOR;
				}
			}
			body.add(pairRow(GearUp.dps(eq.getDps()) + " DPS", badge,
				badgeColor == GOOD_COLOR ? GOOD_COLOR : Color.WHITE, badgeColor,
				equippedTooltip(eq, potions, prayer)));
			body.add(wrapped(statsLine(eq, variant), ColorScheme.LIGHT_GRAY_COLOR));
			String fx = effectsLine(eq);
			if (fx != null)
			{
				body.add(wrapped(fx, GOOD_COLOR));
			}
		}
		if (equipped.getWarning() != null)
		{
			body.add(wrapped(equipped.getWarning(), SWAP_COLOR));
		}
		body.add(Box.createVerticalStrut(4));
		Map<GearSlot, GearPiece> shownWorn = eq != null && !eq.getSlots().isEmpty() ? eq.getSlots() : state.getWorn();
		body.add(equipmentGrid(shownWorn, null, null));
		body.add(Box.createVerticalStrut(4));
		drawCompareControls(eq, target, owned, potions, prayer);
	}

	private void drawCompareControls(WeaponScore eq, Target target, OwnedGear owned, boolean potions, boolean prayer)
	{
		JPanel bar = new JPanel(new GridBagLayout());
		bar.setOpaque(false);
		bar.setAlignmentX(LEFT_ALIGNMENT);
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;

		JButton pinBtn = new JButton(pinned == null ? PIN_LABEL : UPDATE_PIN_LABEL);
		pinBtn.setFont(FontManager.getRunescapeSmallFont());
		pinBtn.setFocusPainted(false);
		pinBtn.setToolTipText(tip("Save your currently equipped gear, then swap gear at the bank to compare DPS live."));
		pinBtn.addActionListener(e ->
		{
			GearPiece wep = state.getWorn().get(GearSlot.WEAPON);
			String label = wep != null ? wep.getName() : "Unarmed";
			Map<GearSlot, GearPiece> copy = new EnumMap<>(GearSlot.class);
			copy.putAll(state.getWorn());
			pinned = new PinnedSetup(label, Collections.unmodifiableMap(copy), state.getQuiverAmmo());
			draw();
		});
		bar.add(pinBtn, c);

		if (pinned != null)
		{
			c.weightx = 0;
			c.insets = new Insets(0, 4, 0, 0);
			JButton clearBtn = new JButton(CLEAR_PIN_LABEL);
			clearBtn.setFont(FontManager.getRunescapeSmallFont());
			clearBtn.setFocusPainted(false);
			clearBtn.addActionListener(e ->
			{
				pinned = null;
				draw();
			});
			bar.add(clearBtn, c);
		}
		bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, bar.getPreferredSize().height));
		body.add(bar);

		if (pinned != null && eq != null)
		{
			WeaponRanker.EquippedResult pinRes = WeaponRanker.evaluateEquipped(pinned.getWorn(),
				pinned.getQuiverAmmo(), owned, target, potions, prayer);
			WeaponScore pinScore = pinRes.getScore();
			if (pinScore != null)
			{
				double diff = eq.getDps() - pinScore.getDps();
				String pct = pinScore.getDps() > 0
					? String.format(Locale.ROOT, " (%+.0f%%)", diff / pinScore.getDps() * 100.0) : "";
				String line;
				Color color;
				if (Math.abs(diff) < 0.05)
				{
					line = "Same DPS as pinned (" + pinned.getLabel() + ")";
					color = MUTED_COLOR;
				}
				else
				{
					line = String.format(Locale.ROOT, "%+.1f DPS%s vs %s (%s)",
						diff, pct, pinned.getLabel(), GearUp.dps(pinScore.getDps()));
					color = diff > 0 ? GOOD_COLOR : WORSE_COLOR;
				}
				JLabel cmp = wrapped(line, color);
				cmp.setToolTipText(tip("Pinned (" + pinned.getLabel() + "): " + GearUp.dps(pinScore.getDps())
					+ " DPS, max " + pinScore.getMaxHit() + ", " + Math.round(pinScore.getHitChance() * 100)
					+ "% hit.\nEquipped (" + eq.getName() + "): " + GearUp.dps(eq.getDps()) + " DPS, max "
					+ eq.getMaxHit() + ", " + Math.round(eq.getHitChance() * 100) + "% hit."));
				body.add(Box.createVerticalStrut(2));
				body.add(cmp);
			}
		}
	}

	private void drawRecommendedSection(GearRanking ranking, WeaponScore equipped, OwnedGear owned,
		SlayerLocationData.Variant selected)
	{
		body.add(section("Recommended (your gear)"));
		JPanel styleBar = new JPanel(new GridLayout(1, StyleFilter.values().length, 2, 0));
		styleBar.setOpaque(false);
		styleBar.setAlignmentX(LEFT_ALIGNMENT);
		for (StyleFilter sf : StyleFilter.values())
		{
			JButton b = new JButton(sf.getLabel());
			b.setFont(FontManager.getRunescapeSmallFont());
			b.setMargin(new Insets(2, 2, 2, 2));
			b.setFocusPainted(false);
			boolean active = sf == styleFilter;
			b.setForeground(active ? ColorScheme.BRAND_ORANGE : ColorScheme.LIGHT_GRAY_COLOR);
			b.setBorder(BorderFactory.createLineBorder(active ? ColorScheme.BRAND_ORANGE : TILE_BORDER, 1));
			b.setBackground(TILE_BG);
			b.setOpaque(true);
			b.addActionListener(e ->
			{
				if (styleFilter != sf)
				{
					styleFilter = sf;
					tagStatus = null;
					draw();
				}
			});
			styleBar.add(b);
		}
		styleBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, styleBar.getPreferredSize().height));
		body.add(styleBar);
		body.add(Box.createVerticalStrut(4));

		WeaponScore rec = pickRecommended(ranking);
		if (rec == null)
		{
			String why = styleFilter.getStyle() != null ? ranking.cannotHarm(styleFilter.getStyle()) : null;
			if (why == null && owned.getPieces().isEmpty())
			{
				why = owned.isBankSeen() ? GearUp.NO_WEAPONS : GearUp.OPEN_BANK;
			}
			body.add(wrapped(why != null ? why : "No usable weapon found for this style.", MUTED_COLOR));
			return;
		}

		String deltaText = "";
		Color deltaColor = MUTED_COLOR;
		if (equipped != null)
		{
			double diff = rec.getDps() - equipped.getDps();
			if (diff > 0.05)
			{
				deltaText = String.format(Locale.ROOT, "+%.1f vs worn", diff);
				deltaColor = GOOD_COLOR;
			}
			else if (diff < -0.05)
			{
				deltaText = String.format(Locale.ROOT, "%.1f vs worn", diff);
				deltaColor = SWAP_COLOR;
			}
			else
			{
				deltaText = "Matches worn";
				deltaColor = GOOD_COLOR;
			}
		}
		body.add(pairRow(GearUp.dps(rec.getDps()) + " DPS", deltaText, Color.WHITE, deltaColor,
			GearUp.tooltip(Collections.singletonList(rec))));
		body.add(wrapped(statsLine(rec, null), ColorScheme.LIGHT_GRAY_COLOR));
		String fx = effectsLine(rec);
		if (fx != null)
		{
			body.add(wrapped(fx, GOOD_COLOR));
		}
		body.add(Box.createVerticalStrut(4));

		Map<GearSlot, GearPiece> eqSlots = equipped != null && !equipped.getSlots().isEmpty()
			? equipped.getSlots() : state.getWorn();
		body.add(equipmentGrid(rec.getSlots(), eqSlots, rec));
		body.add(Box.createVerticalStrut(4));

		List<String> swaps = diffSwaps(rec.getSlots(), eqSlots);
		if (swaps.isEmpty())
		{
			body.add(wrapped("Already wearing this setup!", GOOD_COLOR));
		}
		else
		{
			JLabel swapLabel = wrapped("Swap in: " + String.join(", ", swaps), SWAP_COLOR);
			swapLabel.setToolTipText(tip("Highlighted in orange above. Green slots already match what you're wearing."));
			body.add(swapLabel);
		}
		if (!owned.isBankSeen())
		{
			body.add(Box.createVerticalStrut(2));
			body.add(wrapped(GearUp.OPEN_BANK, MUTED_COLOR));
		}
		if (onTagTaskGear != null)
		{
			body.add(Box.createVerticalStrut(6));
			JButton tagBtn = new JButton(TAG_TASK_LABEL);
			tagBtn.setFont(FontManager.getRunescapeSmallFont());
			tagBtn.setFocusPainted(false);
			tagBtn.setAlignmentX(LEFT_ALIGNMENT);
			tagBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, tagBtn.getPreferredSize().height));
			tagBtn.setToolTipText(tip("Tag this recommended gear and your owned Carry items into the '"
				+ TaskBankTag.TAG_NAME + "' Bank Tag tab, and open it if your bank is open."));
			tagBtn.addActionListener(e -> onTagTaskGear.accept(
				new TaskTagRequest(state.getTask().getName(), selected, rec)));
			body.add(tagBtn);
			if (tagStatus != null && !tagStatus.isEmpty())
			{
				body.add(Box.createVerticalStrut(2));
				body.add(wrapped(tagStatus, tagStatusIsError ? SWAP_COLOR : GOOD_COLOR));
			}
		}
	}

	private JPanel equipmentGrid(Map<GearSlot, GearPiece> slots, Map<GearSlot, GearPiece> compareTo,
		WeaponScore recScore)
	{
		JPanel outer = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 0));
		outer.setOpaque(false);
		outer.setAlignmentX(LEFT_ALIGNMENT);

		JPanel grid = new JPanel(new GridBagLayout());
		grid.setOpaque(false);
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(2, 2, 2, 2);

		for (Object[] cell : PAPERDOLL)
		{
			GearSlot slot = (GearSlot) cell[0];
			c.gridx = (Integer) cell[1];
			c.gridy = (Integer) cell[2];
			String shortName = (String) cell[3];
			GearPiece piece = slots == null ? null : slots.get(slot);
			GearPiece wornPiece = compareTo == null ? null : compareTo.get(slot);
			grid.add(slotTile(slot, shortName, piece, wornPiece, compareTo != null, recScore), c);
		}
		outer.add(grid);
		outer.setMaximumSize(new Dimension(Integer.MAX_VALUE, outer.getPreferredSize().height));
		return outer;
	}

	private JLabel slotTile(GearSlot slot, String shortName, GearPiece piece, GearPiece wornPiece,
		boolean isRecommended, WeaponScore recScore)
	{
		JLabel tile = new JLabel("", SwingConstants.CENTER);
		tile.setOpaque(true);
		tile.setBackground(TILE_BG);
		Dimension size = new Dimension(TILE_W, TILE_H);
		tile.setPreferredSize(size);
		tile.setMinimumSize(size);
		tile.setMaximumSize(size);

		boolean filled = piece != null && piece.getItemId() > 0;
		Color borderColor;
		if (!filled)
		{
			borderColor = EMPTY_BORDER;
			tile.setText(shortName);
			tile.setFont(FontManager.getRunescapeSmallFont());
			tile.setForeground(new Color(95, 95, 95));
		}
		else if (isRecommended)
		{
			boolean same = samePiece(piece, wornPiece);
			borderColor = same ? GOOD_COLOR : SWAP_COLOR;
		}
		else
		{
			borderColor = TILE_BORDER;
		}
		tile.setBorder(BorderFactory.createLineBorder(borderColor, 1));

		if (filled)
		{
			if (icons != null)
			{
				icons.setItem(tile, piece.getItemId(), 1);
			}
			else
			{
				tile.setText(shortName);
				tile.setFont(FontManager.getRunescapeSmallFont());
				tile.setForeground(Color.WHITE);
			}
			tile.setToolTipText(tip(pieceTooltip(slot, piece, wornPiece, isRecommended)));
		}
		else
		{
			String emptyNote = slotName(slot) + ": empty";
			if (isRecommended && slot == GearSlot.SHIELD && recScore != null
				&& recScore.getSlots().get(GearSlot.WEAPON) != null
				&& recScore.getSlots().get(GearSlot.WEAPON).isTwoHanded())
			{
				emptyNote = "Shield: 2-handed weapon";
			}
			tile.setToolTipText(tip(emptyNote));
		}
		return tile;
	}

	private static boolean samePiece(GearPiece a, GearPiece b)
	{
		if (a == null || b == null)
		{
			return a == null && b == null;
		}
		return a.getItemId() == b.getItemId() || Objects.equals(a.getName(), b.getName());
	}

	private static List<String> diffSwaps(Map<GearSlot, GearPiece> rec, Map<GearSlot, GearPiece> worn)
	{
		List<String> swaps = new ArrayList<>();
		if (rec == null)
		{
			return swaps;
		}
		for (Object[] cell : PAPERDOLL)
		{
			GearSlot slot = (GearSlot) cell[0];
			GearPiece wanted = rec.get(slot);
			if (wanted != null && wanted.getItemId() > 0 && !samePiece(wanted, worn == null ? null : worn.get(slot)))
			{
				swaps.add(wanted.getName());
			}
		}
		return swaps;
	}

	private void drawWornBonusSummary()
	{
		int slash = 0, stab = 0, crush = 0, str = 0, range = 0, rStr = 0, magic = 0;
		float mDmg = 0;
		for (GearPiece p : state.getWorn().values())
		{
			Bonuses b = p.getBonuses();
			stab += b.getStab();
			slash += b.getSlash();
			crush += b.getCrush();
			str += b.getStrength();
			range += b.getRange();
			rStr += b.getRangedStrength();
			magic += b.getMagic();
			mDmg += b.getMagicDamage();
		}
		int bestMeleeAtk = Math.max(stab, Math.max(slash, crush));
		body.add(wrapped(String.format(Locale.ROOT, "Melee +%d atk, +%d str · Range +%d, +%d str · Magic +%d, +%.0f%%",
			bestMeleeAtk, str, range, rStr, magic, mDmg), ColorScheme.LIGHT_GRAY_COLOR));
	}

	private List<SlayerLocationData.Variant> countableVariants()
	{
		List<SlayerLocationData.Variant> out = new ArrayList<>();
		if (state.getVariants() != null)
		{
			for (SlayerLocationData.Variant v : state.getVariants())
			{
				if (!v.isSuperior())
				{
					out.add(v);
				}
			}
		}
		return out;
	}

	private SlayerLocationData.Variant pickVariant(List<SlayerLocationData.Variant> eligible)
	{
		if (eligible.isEmpty())
		{
			return null;
		}
		if (activeVariant != null)
		{
			for (SlayerLocationData.Variant v : eligible)
			{
				if (v.getName().equals(activeVariant))
				{
					return v;
				}
			}
		}
		return eligible.get(0);
	}

	private WeaponScore bestAcrossStyles(GearRanking ranking)
	{
		WeaponScore best = null;
		for (GearStyle style : WeaponRanker.STYLES)
		{
			List<WeaponScore> list = ranking.best(style);
			if (!list.isEmpty() && (best == null || list.get(0).getDps() > best.getDps()))
			{
				best = list.get(0);
			}
		}
		return best;
	}

	private WeaponScore pickRecommended(GearRanking ranking)
	{
		if (styleFilter == StyleFilter.BEST)
		{
			return bestAcrossStyles(ranking);
		}
		List<WeaponScore> list = ranking.best(styleFilter.getStyle());
		return list.isEmpty() ? null : list.get(0);
	}

	private static String statsLine(WeaponScore s, SlayerLocationData.Variant variant)
	{
		StringBuilder sb = new StringBuilder();
		sb.append("Max ").append(s.getMaxHit())
			.append(" · ").append(Math.round(s.getHitChance() * 100)).append("% hit")
			.append(" · ").append(s.getSpeed()).append("t");
		if (s.getUsing() != null && !s.getUsing().isEmpty())
		{
			sb.append(" (").append(s.getUsing()).append(')');
		}
		if (variant != null && variant.getHitpoints() != null && variant.getHitpoints().length > 0 && s.getDps() > 0)
		{
			int hp = variant.getHitpoints()[0];
			if (hp > 0)
			{
				double ttk = hp / s.getDps();
				sb.append(String.format(Locale.ROOT, " · ~%.0fs/kill", ttk));
			}
		}
		return sb.toString();
	}

	private static String effectsLine(WeaponScore s)
	{
		List<String> parts = new ArrayList<>();
		if (s.getSlayerItem() != null)
		{
			parts.add(s.getSlayerItem());
		}
		parts.addAll(s.getEffects());
		return parts.isEmpty() ? null : String.join(", ", parts);
	}

	private static String equippedTooltip(WeaponScore eq, boolean potions, boolean prayer)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(eq.getName()).append(": ").append(GearUp.dps(eq.getDps())).append(" DPS\n");
		sb.append("Max hit ").append(eq.getMaxHit()).append(", ")
			.append(Math.round(eq.getHitChance() * 100)).append("% accuracy, ")
			.append(eq.getSpeed()).append(eq.getSpeed() == 1 ? " tick" : " ticks")
			.append(" (").append(eq.getUsing()).append(")\n");
		sb.append("On task, ").append(potions ? "potted" : "no potions").append(", ")
			.append(prayer ? "offensive prayer on" : "no prayer").append('.');
		return sb.toString();
	}

	private static String pieceTooltip(GearSlot slot, GearPiece piece, GearPiece wornPiece, boolean isRecommended)
	{
		StringBuilder sb = new StringBuilder();
		sb.append(slotName(slot)).append(": ").append(piece.getName());
		Bonuses b = piece.getBonuses();
		List<String> stats = new ArrayList<>();
		int maxMelee = Math.max(b.getStab(), Math.max(b.getSlash(), b.getCrush()));
		if (maxMelee != 0)
		{
			stats.add("Melee atk +" + maxMelee);
		}
		if (b.getStrength() != 0)
		{
			stats.add("Str +" + b.getStrength());
		}
		if (b.getRange() != 0)
		{
			stats.add("Range +" + b.getRange());
		}
		if (b.getRangedStrength() != 0)
		{
			stats.add("R.Str +" + b.getRangedStrength());
		}
		if (b.getMagic() != 0)
		{
			stats.add("Magic +" + b.getMagic());
		}
		if (b.getMagicDamage() != 0)
		{
			stats.add(String.format(Locale.ROOT, "M.Dmg +%.1f%%", b.getMagicDamage()));
		}
		if (!stats.isEmpty())
		{
			sb.append('\n').append(String.join(", ", stats));
		}
		if (isRecommended)
		{
			if (samePiece(piece, wornPiece))
			{
				sb.append("\nAlready equipped");
			}
			else
			{
				sb.append("\nSwap in (wearing: ").append(wornPiece != null ? wornPiece.getName() : "empty").append(')');
			}
		}
		return sb.toString();
	}

	private static String slotName(GearSlot slot)
	{
		String s = slot.name().toLowerCase(Locale.ROOT);
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static JPanel pairRow(String left, String right, Color leftColor, Color rightColor, String tooltip)
	{
		JPanel row = new JPanel(new GridBagLayout());
		row.setOpaque(false);
		row.setAlignmentX(LEFT_ALIGNMENT);
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = 0;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		c.anchor = GridBagConstraints.WEST;

		JLabel l = new JLabel(left);
		l.setFont(FontManager.getRunescapeBoldFont());
		l.setForeground(leftColor);
		row.add(l, c);

		c.weightx = 0;
		c.anchor = GridBagConstraints.EAST;
		JLabel r = new JLabel(right);
		r.setFont(FontManager.getRunescapeSmallFont());
		r.setForeground(rightColor);
		r.setHorizontalAlignment(SwingConstants.RIGHT);
		r.setBorder(new EmptyBorder(0, 6, 0, 0));
		row.add(r, c);

		if (tooltip != null)
		{
			String html = tip(tooltip);
			row.setToolTipText(html);
			l.setToolTipText(html);
			r.setToolTipText(html);
		}
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
		return row;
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
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(color);
		label.setAlignmentX(LEFT_ALIGNMENT);
		return label;
	}

	private static String tip(String text)
	{
		return "<html><body style='width:220px'>" + escape(text).replace("\n", "<br>") + "</body></html>";
	}

	private static String escape(String s)
	{
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
	}
}
