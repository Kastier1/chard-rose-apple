package com.combatgearorganizer.slayer;

import com.combatgearorganizer.Bonuses;
import com.combatgearorganizer.GearSlot;
import com.combatgearorganizer.GearStyle;
import com.combatgearorganizer.dps.GearPiece;
import com.combatgearorganizer.dps.WeaponScore;
import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.runelite.api.gameval.ItemID;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class TaskBankTagTest
{
	private static SlayerLocationData data;

	@BeforeClass
	public static void load() throws Exception
	{
		try (Reader r = new InputStreamReader(SlayerHelper.class.getResourceAsStream("slayer_locations.json"),
			StandardCharsets.UTF_8))
		{
			data = new Gson().fromJson(r, SlayerLocationData.class);
		}
	}

	@Test
	public void collectsGearAndOwnedCarryItemsIntoCleanTwoSectionLayout()
	{
		SlayerLocationData.TaskEntry wyrms = data.findTask(-1, "Wyrms");
		assertNotNull(wyrms);
		SlayerLocationData.Variant wyrm = wyrms.getVariants().stream()
			.filter(v -> "Wyrm".equals(v.getName()))
			.findFirst().orElse(null);
		assertNotNull(wyrm);

		int dragonDefenderId = 12954;
		Map<GearSlot, GearPiece> slots = new EnumMap<>(GearSlot.class);
		slots.put(GearSlot.HEAD, piece(ItemID.SLAYER_HELM_I, "Slayer helmet (i)", GearSlot.HEAD));
		slots.put(GearSlot.WEAPON, piece(ItemID.ABYSSAL_WHIP, "Abyssal whip", GearSlot.WEAPON));
		slots.put(GearSlot.SHIELD, piece(dragonDefenderId, "Dragon defender", GearSlot.SHIELD));
		WeaponScore rec = new WeaponScore(GearStyle.MELEE, ItemID.ABYSSAL_WHIP, "Abyssal whip", 8.5, 45, 0.85, 4,
			"slash", Collections.emptyList(), "Slayer helmet (i)", Collections.emptyList(), slots);

		// Player owns Heavy bonesack (open) and Nature runes, but NOT Bonecrusher
		Set<Integer> owned = new HashSet<>(Arrays.asList(
			ItemID.SLAYER_HELM_I, ItemID.ABYSSAL_WHIP, dragonDefenderId,
			ItemID.HEAVY_BONESACK_OPEN, ItemID.NATURERUNE));

		TaskBankTag.Result result = TaskBankTag.build(rec, wyrm, false, owned);

		assertEquals(Arrays.asList(ItemID.SLAYER_HELM_I, ItemID.ABYSSAL_WHIP, dragonDefenderId),
			result.getGearIds());
		assertTrue("Includes owned Heavy bonesack (open)", result.getCarryIds().contains(ItemID.HEAVY_BONESACK_OPEN));
		assertFalse("Does not include unowned Bonecrusher", result.getCarryIds().contains(ItemID.BONECRUSHER));
		assertEquals("Tab icon uses the recommended weapon", ItemID.ABYSSAL_WHIP, result.getIconId());

		// 3 gear items on row 0, carry items start cleanly at index 8 (row 1)
		int[] layout = result.getLayout();
		assertEquals(ItemID.SLAYER_HELM_I, layout[0]);
		assertEquals(ItemID.ABYSSAL_WHIP, layout[1]);
		assertEquals(dragonDefenderId, layout[2]);
		assertEquals(-1, layout[3]);
		assertEquals(-1, layout[7]);
		assertEquals(result.getCarryIds().get(0).intValue(), layout[TaskBankTag.BANK_COLUMNS]);
	}

	@Test
	public void doesNotDuplicateItemAlreadyInRecommendedGear()
	{
		SlayerLocationData.TaskEntry blueDragons = data.findTask(-1, "Blue dragons");
		assertNotNull(blueDragons);
		SlayerLocationData.Variant dragon = blueDragons.getVariants().get(0);

		Map<GearSlot, GearPiece> slots = new EnumMap<>(GearSlot.class);
		slots.put(GearSlot.WEAPON, piece(ItemID.ABYSSAL_WHIP, "Abyssal whip", GearSlot.WEAPON));
		slots.put(GearSlot.SHIELD, piece(ItemID.DRAGONFIRE_SHIELD, "Dragonfire shield", GearSlot.SHIELD));
		WeaponScore rec = new WeaponScore(GearStyle.MELEE, ItemID.ABYSSAL_WHIP, "Abyssal whip", 7.0, 40, 0.8, 4,
			"slash", Collections.emptyList(), null, Collections.emptyList(), slots);

		Set<Integer> owned = new HashSet<>(Arrays.asList(ItemID.ABYSSAL_WHIP, ItemID.DRAGONFIRE_SHIELD));
		TaskBankTag.Result result = TaskBankTag.build(rec, dragon, false, owned);

		assertEquals(2, result.getGearIds().size());
		assertFalse("Dragonfire shield is already in gear row, not duplicated in carry row",
			result.getCarryIds().contains(ItemID.DRAGONFIRE_SHIELD));
	}

	@Test
	public void tagsMandatorySlayerItemsAndSkipsHeadgearCoveredBySlayerHelm()
	{
		// Gargoyles: tags owned Rock hammer into carry row
		SlayerLocationData.TaskEntry gargoyles = data.findTask(-1, "Gargoyles");
		SlayerLocationData.Variant gargoyle = gargoyles.getVariants().stream()
			.filter(v -> "Gargoyle".equals(v.getName())).findFirst().orElse(null);
		assertNotNull(gargoyle);
		Map<GearSlot, GearPiece> slots = new EnumMap<>(GearSlot.class);
		slots.put(GearSlot.HEAD, piece(ItemID.SLAYER_HELM_I, "Slayer helmet (i)", GearSlot.HEAD));
		slots.put(GearSlot.WEAPON, piece(ItemID.ABYSSAL_WHIP, "Abyssal whip", GearSlot.WEAPON));
		WeaponScore rec = new WeaponScore(GearStyle.MELEE, ItemID.ABYSSAL_WHIP, "Abyssal whip", 8.0, 42, 0.85, 4,
			"slash", Collections.emptyList(), "Slayer helmet (i)", Collections.emptyList(), slots);
		Set<Integer> owned = new HashSet<>(Arrays.asList(
			ItemID.SLAYER_HELM_I, ItemID.ABYSSAL_WHIP, ItemID.SLAYER_ROCK_HAMMER, ItemID.SLAYER_NOSEPEG));

		TaskBankTag.Result gargResult = TaskBankTag.build(rec, gargoyle, false, false, false, owned);
		assertTrue("Includes owned Rock hammer", gargResult.getCarryIds().contains(ItemID.SLAYER_ROCK_HAMMER));

		// Aberrant spectres: Slayer helmet (i) is already in gear row, so Nose peg is NOT duplicated in carry row
		SlayerLocationData.TaskEntry spectres = data.findTask(-1, "Aberrant spectres");
		SlayerLocationData.Variant spectre = spectres.getVariants().get(0);
		TaskBankTag.Result spectreResult = TaskBankTag.build(rec, spectre, false, false, false, owned);
		assertFalse("Slayer helm already covers Nose peg", spectreResult.getCarryIds().contains(ItemID.SLAYER_NOSEPEG));

		// Without Slayer helmet in gear row, owned Nose peg IS tagged
		Map<GearSlot, GearPiece> noHelmSlots = new EnumMap<>(GearSlot.class);
		noHelmSlots.put(GearSlot.WEAPON, piece(ItemID.ABYSSAL_WHIP, "Abyssal whip", GearSlot.WEAPON));
		WeaponScore noHelmRec = new WeaponScore(GearStyle.MELEE, ItemID.ABYSSAL_WHIP, "Abyssal whip", 7.0, 38, 0.8, 4,
			"slash", Collections.emptyList(), null, Collections.emptyList(), noHelmSlots);
		TaskBankTag.Result noHelmResult = TaskBankTag.build(noHelmRec, spectre, false, false, false, owned);
		assertTrue("Tags Nose peg when no Slayer helmet is in gear", noHelmResult.getCarryIds().contains(ItemID.SLAYER_NOSEPEG));

		// Karuulm task tags Boots of stone unless Elite Kourend Diary is complete
		SlayerLocationData.TaskEntry drakes = data.findTask(-1, "Drakes");
		SlayerLocationData.Variant drake = drakes.getVariants().get(0);
		Set<Integer> withBoots = new HashSet<>(Arrays.asList(
			ItemID.SLAYER_HELM_I, ItemID.ABYSSAL_WHIP, ItemID.BOOTS_OF_BRIMSTONE));
		assertTrue(TaskBankTag.build(rec, drake, false, true, false, withBoots).getCarryIds()
			.contains(ItemID.BOOTS_OF_BRIMSTONE));
		assertFalse(TaskBankTag.build(rec, drake, false, true, true, withBoots).getCarryIds()
			.contains(ItemID.BOOTS_OF_BRIMSTONE));
	}

	@Test
	public void handlesEmptyInputsGracefully()
	{
		TaskBankTag.Result empty = TaskBankTag.build(null, null, false, Collections.emptySet());
		assertTrue(empty.getAllIds().isEmpty());
		assertEquals(0, empty.getLayout().length);
		assertEquals(-1, empty.getIconId());
	}

	private static GearPiece piece(int id, String name, GearSlot slot)
	{
		return new GearPiece(id, name, slot, false, Bonuses.builder().build());
	}
}
