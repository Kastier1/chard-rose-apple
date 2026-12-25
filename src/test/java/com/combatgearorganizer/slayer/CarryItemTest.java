package com.combatgearorganizer.slayer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemVariationMapping;
import org.junit.BeforeClass;
import org.junit.Test;

public class CarryItemTest
{
	private static SlayerLocationData data;

	@BeforeClass
	public static void load() throws Exception
	{
		try (Reader r = new InputStreamReader(SlayerHelper.class.getResourceAsStream("slayer_locations.json"), StandardCharsets.UTF_8))
		{
			data = new Gson().fromJson(r, SlayerLocationData.class);
		}
	}

	private static SlayerLocationData.Variant variant(String task, String name)
	{
		SlayerLocationData.TaskEntry t = data.findTask(-1, task);
		assertNotNull(task, t);
		return t.getVariants().stream().filter(v -> v.getName().equals(name)).findFirst()
			.orElseThrow(() -> new AssertionError(task + " / " + name));
	}

	private static Set<CarryItem> suggested(SlayerLocationData.Variant v, boolean wilderness)
	{
		return CarryItem.suggest(v.getCarry(), wilderness).stream().map(CarryItem.Suggestion::getItem)
			.collect(Collectors.toCollection(() -> EnumSet.noneOf(CarryItem.class)));
	}

	@Test
	public void everyCarryKeyInTheDataIsKnown()
	{
		for (SlayerLocationData.TaskEntry t : data.getTasks())
		{
			for (SlayerLocationData.Variant v : t.getVariants())
			{
				for (SlayerLocationData.Carry c : v.getCarry())
				{
					assertNotNull(t.getName() + " / " + v.getName() + ": " + c.getItem(), CarryItem.byKey(c.getItem()));
				}
			}
		}
	}

	@Test
	public void demonsGetTheAshSanctifier()
	{
		assertTrue(suggested(variant("Abyssal demons", "Abyssal demon"), false).contains(CarryItem.ASH_SANCTIFIER));
		assertTrue(suggested(variant("Greater demons", "Greater demon"), false).contains(CarryItem.ASH_SANCTIFIER));
		assertTrue(suggested(variant("Bloodveld", "Bloodveld"), false).contains(CarryItem.ASH_SANCTIFIER));
		assertFalse(suggested(variant("Abyssal demons", "Abyssal demon"), false).contains(CarryItem.BONECRUSHER));
	}

	@Test
	public void skotizoGetsNoAshSanctifier()
	{
		// The wiki: the sanctifier works on demonic ashes from every demon except Skotizo
		assertFalse(suggested(variant("Greater demons", "Skotizo"), false).contains(CarryItem.ASH_SANCTIFIER));
		assertFalse(suggested(variant("Black demons", "Skotizo"), false).contains(CarryItem.ASH_SANCTIFIER));
	}

	private static Integer per(SlayerLocationData.Variant v, String key)
	{
		return v.getCarry().stream().filter(c -> c.getItem().equals(key)).map(SlayerLocationData.Carry::getPer)
			.findFirst().orElse(null);
	}

	@Test
	public void versionsOfAMonsterAreNotAddedTogether()
	{
		// The abyssal demon page has two drop tables, each about 1 herb in 4 to 7 kills; added together they'd be 1 in 2
		Integer herbs = per(variant("Abyssal demons", "Abyssal demon"), "herbSack");
		assertNotNull(herbs);
		assertTrue("herbs 1 in " + herbs, herbs >= 3);
		// Each of the ankou's tables drops herbs about 1 in 33 kills: not worth a slot
		assertFalse(suggested(variant("Ankou", "Ankou"), false).contains(CarryItem.HERB_SACK));
	}

	@Test
	public void crystalTeleportSeedsDontNeedTheSeedBox()
	{
		// Elves drop crystal teleport seeds 25/128, but they aren't farming seeds
		assertFalse(suggested(variant("Elves", "Elf Archer"), false).contains(CarryItem.SEED_BOX));
	}

	@Test
	public void spectralBoneDroppersGetBoth()
	{
		Set<CarryItem> ankou = suggested(variant("Ankou", "Ankou"), false);
		assertTrue(ankou.contains(CarryItem.BONECRUSHER));
		assertTrue(ankou.contains(CarryItem.ECTOPLASMATOR));
		assertTrue(suggested(variant("Aberrant spectres", "Aberrant spectre"), false).contains(CarryItem.ECTOPLASMATOR));
	}

	@Test
	public void storageFromDropRates()
	{
		assertTrue(suggested(variant("Nechryael", "Nechryael"), false).contains(CarryItem.SEED_BOX));
		assertTrue(suggested(variant("Aberrant spectres", "Aberrant spectre"), false).contains(CarryItem.HERB_SACK));
		// Gargoyles need a rock hammer and drop frequent alchables, but no bones, ashes, herbs or seeds worth a slot
		assertEquals(EnumSet.of(CarryItem.ROCK_HAMMER, CarryItem.HIGH_ALCHEMY),
			suggested(variant("Gargoyles", "Gargoyle"), false));
		// Giant spiders drop no bones, ashes, herbs, seeds or valuable alchables
		assertTrue(suggested(variant("Spiders", "Giant spider"), false).isEmpty());
	}

	@Test
	public void highAlchemySuggestedForAlchTasks()
	{
		String[][] alchTasks = {
			{"Gargoyles", "Gargoyle"}, {"Nechryael", "Nechryael"}, {"Nechryael", "Greater Nechryael"},
			{"Dust devils", "Dust devil"}, {"Kurask", "Kurask"}, {"Wyrms", "Wyrm"}, {"Drakes", "Drake"},
			{"Lizardmen", "Lizardman shaman"}, {"Basilisks", "Basilisk Knight"}, {"Vampyres", "Vyrewatch Sentinel"},
			{"Hydras", "Alchemical Hydra"}, {"Skeletal wyverns", "Skeletal Wyvern"}, {"Metal dragons", "Rune dragon"},
			{"Black dragons", "Brutal black dragon"}, {"Smoke devils", "Smoke devil"}, {"Bloodveld", "Mutated Bloodveld"},
		};
		for (String[] m : alchTasks)
		{
			assertTrue(m[1], suggested(variant(m[0], m[1]), false).contains(CarryItem.HIGH_ALCHEMY));
		}
		String[][] nonAlch = {
			{"Abyssal demons", "Abyssal demon"}, {"Hellhounds", "Hellhound"}, {"Ankou", "Ankou"},
			{"Bloodveld", "Bloodveld"}, {"Fire giants", "Fire giant"}, {"Scorpions", "Scorpion"},
		};
		for (String[] m : nonAlch)
		{
			assertFalse(m[1], suggested(variant(m[0], m[1]), false).contains(CarryItem.HIGH_ALCHEMY));
		}
		// Nature runes, Explorer's ring 4 (free High Alchs) and charged Bryophyta's staff tick it
		assertEquals(EnumSet.of(CarryItem.HIGH_ALCHEMY),
			CarryItem.carried(Collections.singletonList(ItemID.NATURERUNE)));
		assertEquals(EnumSet.of(CarryItem.HIGH_ALCHEMY),
			CarryItem.carried(Collections.singletonList(ItemID.LUMBRIDGE_RING_ELITE)));
		assertEquals(EnumSet.of(CarryItem.HIGH_ALCHEMY),
			CarryItem.carried(Collections.singletonList(ItemID.NATURE_STAFF_CHARGED)));
		// Explorer's ring 3 only casts Low Alch, and uncharged Bryophyta's staff holds no nature runes
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.LUMBRIDGE_RING_HARD)).isEmpty());
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.NATURE_STAFF_UNCHARGED)).isEmpty());
	}

	@Test
	public void slayerBraceletsMatchGoalVerdict()
	{
		com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict barrageDo =
			new com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict(
				com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict.Kind.DO, "Burst / Barrage: do it", null);
		com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict huntDo =
			new com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict(
				com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict.Kind.DO, "Hunt Lizardmen: do it", null);
		com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict pointsDo =
			new com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict(
				com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict.Kind.DO, "Slayer Points: do it", null);
		com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict huntFiller =
			new com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict(
				com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict.Kind.FINE, "Hunt Lizardmen: quick filler", null);
		com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict skip =
			new com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict(
				com.combatgearorganizer.slayer.goals.GoalAdvisor.Verdict.Kind.SKIP, "Fast Slayer XP: skip (30 pts)", null);

		assertEquals(CarryItem.BRACELET_OF_SLAUGHTER, CarryItem.braceletFor(barrageDo));
		assertEquals(CarryItem.BRACELET_OF_SLAUGHTER, CarryItem.braceletFor(huntDo));
		assertEquals(CarryItem.EXPEDITIOUS_BRACELET, CarryItem.braceletFor(pointsDo));
		assertEquals(CarryItem.EXPEDITIOUS_BRACELET, CarryItem.braceletFor(huntFiller));
		assertNull(CarryItem.braceletFor(skip));
		assertNull(CarryItem.braceletFor(null));

		assertTrue(CarryItem.suggest(Collections.emptyList(), false, barrageDo).stream()
			.anyMatch(s -> s.getItem() == CarryItem.BRACELET_OF_SLAUGHTER));
		assertTrue(CarryItem.suggest(Collections.emptyList(), false, pointsDo).stream()
			.anyMatch(s -> s.getItem() == CarryItem.EXPEDITIOUS_BRACELET));
		assertEquals(EnumSet.of(CarryItem.EXPEDITIOUS_BRACELET),
			CarryItem.carried(Collections.singletonList(ItemID.EXPEDITIOUS_BRACELET)));
		assertEquals(EnumSet.of(CarryItem.BRACELET_OF_SLAUGHTER),
			CarryItem.carried(Collections.singletonList(ItemID.BRACELET_OF_SLAUGHTER)));
	}

	@Test
	public void lootingBagOnlyForWildernessPlaces()
	{
		SlayerLocationData.Variant demon = variant("Abyssal demons", "Abyssal demon");
		assertFalse(suggested(demon, false).contains(CarryItem.LOOTING_BAG));
		assertTrue(suggested(demon, true).contains(CarryItem.LOOTING_BAG));
	}

	@Test
	public void tooltipSaysHowOften()
	{
		SlayerLocationData.Carry herbs = new SlayerLocationData.Carry();
		herbs.setItem("herbSack");
		herbs.setPer(12);
		SlayerLocationData.Carry bones = new SlayerLocationData.Carry();
		bones.setItem("bonecrusher");
		SlayerLocationData.Carry unknown = new SlayerLocationData.Carry();
		unknown.setItem("fishBarrel");
		List<CarryItem.Suggestion> s = CarryItem.suggest(Arrays.asList(unknown, herbs, bones), false);
		assertEquals(2, s.size());
		// Fixed order: prayer items first
		assertEquals(CarryItem.BONECRUSHER, s.get(0).getItem());
		assertEquals("Herb sack: Grimy herbs drop about 1 in 12 kills", s.get(1).getTooltip());
	}

	@Test
	public void heavyBonesackSuggestedForValuableBonesOnly()
	{
		String[][] valuable = {
			{"Blue dragons", "Blue dragon"}, {"Blue dragons", "Vorkath"}, {"Black dragons", "King Black Dragon"},
			{"Skeletal wyverns", "Skeletal Wyvern"}, {"Fossil Island wyverns", "Ancient Wyvern"},
			{"Dagannoth", "Dagannoth Rex"}, {"Hydras", "Alchemical Hydra"}, {"Frost dragons", "Frost dragon"},
			{"Lava dragons", "Lava dragon"}, {"Drakes", "Drake"}, {"Wyrms", "Wyrm"}, {"Wyrms", "Lava Strykewyrm"},
		};
		for (String[] m : valuable)
		{
			assertTrue(m[1], suggested(variant(m[0], m[1]), false).contains(CarryItem.HEAVY_BONESACK));
		}
		String[][] cheap = {
			{"Ankou", "Ankou"}, {"Bats", "Bat"}, {"Blue dragons", "Baby blue dragon"},
			{"Wyrms", "Wyrmling"}, {"Gargoyles", "Gargoyle"},
		};
		for (String[] m : cheap)
		{
			assertFalse(m[1], suggested(variant(m[0], m[1]), false).contains(CarryItem.HEAVY_BONESACK));
		}
		// Both closed and open heavy bonesacks tick it; the cosmetic Rag and Bone Man II bonesack does not
		assertEquals(EnumSet.of(CarryItem.HEAVY_BONESACK),
			CarryItem.carried(Collections.singletonList(ItemID.HEAVY_BONESACK)));
		assertEquals(EnumSet.of(CarryItem.HEAVY_BONESACK),
			CarryItem.carried(Collections.singletonList(ItemID.HEAVY_BONESACK_OPEN)));
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.RAG_BONESACK)).isEmpty());
	}

	@Test
	public void carriedCountsEveryVersion()
	{
		assertEquals(EnumSet.of(CarryItem.BONECRUSHER, CarryItem.HERB_SACK),
			CarryItem.carried(Arrays.asList(ItemID.BONECRUSHER_NECKLACE, ItemID.SLAYER_HERB_SACK_SILK_OPEN, 995)));
		assertEquals(EnumSet.of(CarryItem.SEED_BOX), CarryItem.carried(Collections.singletonList(ItemID.SEED_BOX_OPEN)));
		// A gem sack holds the gem bag's gems
		assertEquals(EnumSet.of(CarryItem.GEM_BAG), CarryItem.carried(Collections.singletonList(ItemID.GEM_SACK_OPEN)));
		assertTrue(CarryItem.carried(Collections.emptyList()).isEmpty());
	}

	@Test
	public void dragonsGetDragonfireProtection()
	{
		String[][] dragons = {
			{"Blue dragons", "Blue dragon"}, {"Blue dragons", "Brutal blue dragon"}, {"Blue dragons", "Vorkath"},
			{"Black dragons", "Black dragon"}, {"Black dragons", "Brutal black dragon"},
			{"Black dragons", "King Black Dragon"}, {"Red dragons", "Red dragon"}, {"Green dragons", "Green dragon"},
			{"Lava dragons", "Lava dragon"}, {"Frost dragons", "Frost dragon"},
			{"Metal dragons", "Bronze dragon"}, {"Metal dragons", "Iron dragon"}, {"Metal dragons", "Steel dragon"},
			{"Metal dragons", "Mithril dragon"}, {"Metal dragons", "Adamant dragon"}, {"Metal dragons", "Rune dragon"},
		};
		for (String[] d : dragons)
		{
			Set<CarryItem> s = suggested(variant(d[0], d[1]), false);
			assertTrue(d[1], s.contains(CarryItem.DRAGONFIRE));
			assertFalse(d[1], s.contains(CarryItem.WYVERN_SHIELD));
		}
	}

	@Test
	public void wyvernsGetTheShieldOnlyNote()
	{
		String[][] wyverns = {
			{"Skeletal wyverns", "Skeletal Wyvern"}, {"Fossil Island wyverns", "Spitting Wyvern"},
			{"Fossil Island wyverns", "Taloned Wyvern"}, {"Fossil Island wyverns", "Long-tailed Wyvern"},
			{"Fossil Island wyverns", "Ancient Wyvern"},
		};
		for (String[] w : wyverns)
		{
			Set<CarryItem> s = suggested(variant(w[0], w[1]), false);
			assertTrue(w[1], s.contains(CarryItem.WYVERN_SHIELD));
			assertFalse(w[1], s.contains(CarryItem.DRAGONFIRE));
		}
	}

	@Test
	public void noProtectionForDrakesBabyDragonsOrOtherMonsters()
	{
		String[][] others = {
			// Drakes' breath counts as dragonfire on the wiki, but a step aside dodges it
			{"Drakes", "Drake"}, {"Drakes", "Guardian Drake"},
			// Baby dragons can't breathe fire
			{"Blue dragons", "Baby blue dragon"}, {"Black dragons", "Baby black dragon"},
			{"Wyrms", "Wyrm"}, {"Hydras", "Hydra"}, {"Abyssal demons", "Abyssal demon"},
			{"Revenants", "Revenant dragon"},
		};
		for (String[] o : others)
		{
			Set<CarryItem> s = suggested(variant(o[0], o[1]), false);
			assertFalse(o[1], s.contains(CarryItem.DRAGONFIRE));
			assertFalse(o[1], s.contains(CarryItem.WYVERN_SHIELD));
		}
	}

	@Test
	public void protectionComesFirstWithItsRule()
	{
		List<CarryItem.Suggestion> blue = CarryItem.suggest(variant("Blue dragons", "Blue dragon").getCarry(), false);
		assertEquals(CarryItem.DRAGONFIRE, blue.get(0).getItem());
		assertEquals("Dragonfire: Bring an anti-dragon shield and/or an antifire potion.\nSuper antifire on its own, or"
			+ " a shield with any antifire, blocks a normal dragon's fire fully.\nVorkath needs a shield and super antifire"
			+ " together.\nKing Black Dragon needs a shield (super antifire alone won't block its special breaths)",
			blue.get(0).getTooltip());
		// Vorkath (on blue dragon and zombie tasks) gets the same entry, whose tooltip names what blocks its fire
		for (String task : new String[]{"Blue dragons", "Zombies"})
		{
			List<CarryItem.Suggestion> vorkath = CarryItem.suggest(variant(task, "Vorkath").getCarry(), false);
			assertEquals(task, CarryItem.DRAGONFIRE, vorkath.get(0).getItem());
			assertTrue(vorkath.get(0).getTooltip().contains("Vorkath needs a shield and super antifire together"));
		}
		List<CarryItem.Suggestion> wyvern = CarryItem.suggest(variant("Skeletal wyverns", "Skeletal Wyvern").getCarry(), false);
		assertEquals(CarryItem.WYVERN_SHIELD, wyvern.get(0).getItem());
		assertTrue(wyvern.get(0).getTooltip(), wyvern.get(0).getTooltip().startsWith("Icy breath: Wear an elemental"));
		assertTrue(wyvern.get(0).getTooltip().contains("An anti-dragon shield or antifire potion doesn't help"));
	}

	@Test
	public void shieldOrPotionCountsForDragonfire()
	{
		// Either one ticks it
		assertEquals(EnumSet.of(CarryItem.DRAGONFIRE),
			CarryItem.carried(Collections.singletonList(ItemID.ANTIDRAGONBREATHSHIELD)));
		assertEquals(EnumSet.of(CarryItem.DRAGONFIRE),
			CarryItem.carried(Collections.singletonList(ItemID._1DOSE3ANTIDRAGON)));
		assertEquals(EnumSet.of(CarryItem.DRAGONFIRE),
			CarryItem.carried(Collections.singletonList(ItemID.BRUTAL_1DOSE4ANTIDRAGON)));
		assertEquals(EnumSet.of(CarryItem.DRAGONFIRE),
			CarryItem.carried(Arrays.asList(ItemID.ANTIDRAGONBREATHSHIELD, ItemID._4DOSE1ANTIDRAGON)));
		// The mounted shield in a player-owned house isn't worn
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.POH_TROPHY_ANTIDRAGONBREATH)).isEmpty());
		// Empty slots (-1), repeats and unrelated items don't matter
		assertEquals(EnumSet.of(CarryItem.DRAGONFIRE), CarryItem.carried(Arrays.asList(-1, ItemID._2DOSE2ANTIDRAGON,
			-1, ItemID._2DOSE2ANTIDRAGON, ItemID.ABYSSAL_WHIP)));
		assertTrue(CarryItem.carried(Arrays.asList(-1, -1, ItemID.ABYSSAL_WHIP)).isEmpty());
	}

	@Test
	public void breathProtectionKeysRoundTrip()
	{
		assertEquals(CarryItem.DRAGONFIRE, CarryItem.byKey("dragonfire"));
		assertEquals(CarryItem.WYVERN_SHIELD, CarryItem.byKey("wyvernShield"));
		assertNull(CarryItem.byKey("antifire"));
	}

	@Test
	public void onlyTheRightShieldsCountForIcyBreath()
	{
		assertEquals(EnumSet.of(CarryItem.WYVERN_SHIELD), CarryItem.carried(Collections.singletonList(ItemID.ELEMENTAL_SHIELD)));
		assertEquals(EnumSet.of(CarryItem.WYVERN_SHIELD), CarryItem.carried(Collections.singletonList(ItemID.ELEMENTAL_MIND_SHIELD)));
		// Dragonfire shields and wards, and the ancient wyvern shield, cover both
		for (int id : new int[]{ItemID.DRAGONFIRE_SHIELD, ItemID.DRAGONFIRE_SHIELD_UNCHARGED, ItemID.DRAGONFIRE_WARD,
			ItemID.DRAGONFIRE_WARD_UNCHARGED, ItemID.WYVERN_SHIELD, ItemID.WYVERN_SHIELD_UNCHARGED})
		{
			assertEquals(String.valueOf(id), EnumSet.of(CarryItem.DRAGONFIRE, CarryItem.WYVERN_SHIELD),
				CarryItem.carried(Collections.singletonList(id)));
		}
		// An anti-dragon shield or a super antifire potion does nothing against icy breath
		assertFalse(CarryItem.carried(Arrays.asList(ItemID.ANTIDRAGONBREATHSHIELD, ItemID._4DOSE3ANTIDRAGON))
			.contains(CarryItem.WYVERN_SHIELD));
	}

	@Test
	public void everyVersionOfTheShieldsAndPotionsCounts()
	{
		// RuneLite's item variation groups (item_variations.json in the client jar) list every version of an item
		Set<Integer> dragonfire = ids(CarryItem.DRAGONFIRE);
		for (int base : new int[]{ItemID.ANTIDRAGONBREATHSHIELD, ItemID.DRAGONFIRE_SHIELD, ItemID.DRAGONFIRE_WARD,
			ItemID.WYVERN_SHIELD, ItemID._4DOSE1ANTIDRAGON, ItemID.BRUTAL_2DOSE1ANTIDRAGON, ItemID._4DOSE2ANTIDRAGON,
			ItemID.BRUTAL_2DOSE2ANTIDRAGON, ItemID._4DOSE3ANTIDRAGON, ItemID.BRUTAL_2DOSE3ANTIDRAGON,
			ItemID._4DOSE4ANTIDRAGON, ItemID.BRUTAL_2DOSE4ANTIDRAGON})
		{
			Collection<Integer> versions = ItemVariationMapping.getVariations(base);
			assertTrue(base + " has versions", versions.size() > 1);
			for (int id : versions)
			{
				if (id != ItemID.POH_TROPHY_ANTIDRAGONBREATH)
				{
					assertTrue(base + ": " + id, dragonfire.contains(id));
				}
			}
		}
		Set<Integer> wyvern = ids(CarryItem.WYVERN_SHIELD);
		for (int base : new int[]{ItemID.DRAGONFIRE_SHIELD, ItemID.DRAGONFIRE_WARD, ItemID.WYVERN_SHIELD,
			ItemID.ELEMENTAL_SHIELD, ItemID.ELEMENTAL_MIND_SHIELD})
		{
			assertTrue(String.valueOf(base), wyvern.containsAll(ItemVariationMapping.getVariations(base)));
		}
		assertFalse(wyvern.contains(ItemID.ANTIDRAGONBREATHSHIELD));
		// Elemental and mind shields protect against icy breath only
		assertFalse(dragonfire.contains(ItemID.ELEMENTAL_SHIELD));
		assertFalse(dragonfire.contains(ItemID.ELEMENTAL_MIND_SHIELD));
	}

	@Test
	public void mandatorySlayerItemsMatchTheirVariantsAndRespectSlayerHelmetAndKourendElite()
	{
		// Gargoyles -> Rock hammer (rock hammer, rock thrownhammer, granite hammer all tick it)
		assertTrue(suggested(variant("Gargoyles", "Gargoyle"), false).contains(CarryItem.ROCK_HAMMER));
		assertTrue(suggested(variant("Gargoyles", "Grotesque Guardians"), false).contains(CarryItem.ROCK_HAMMER));
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.SLAYER_ROCK_HAMMER)).contains(CarryItem.ROCK_HAMMER));
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.SLAYER_ROCK_THROWNHAMMER)).contains(CarryItem.ROCK_HAMMER));
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.GRANITE_HAMMER)).contains(CarryItem.ROCK_HAMMER));

		// Lizards -> Ice cooler on desert lizards ONLY; Boots of stone on Sulphur Lizard; neither on Grimy Lizard
		assertTrue(suggested(variant("Lizards", "Desert Lizard"), false).contains(CarryItem.ICE_COOLER));
		assertFalse(suggested(variant("Lizards", "Sulphur Lizard"), false).contains(CarryItem.ICE_COOLER));
		assertTrue(suggested(variant("Lizards", "Sulphur Lizard"), false).contains(CarryItem.BOOTS_OF_STONE));
		assertFalse(suggested(variant("Lizards", "Grimy Lizard"), false).contains(CarryItem.ICE_COOLER));
		assertFalse(suggested(variant("Lizards", "Grimy Lizard"), false).contains(CarryItem.BOOTS_OF_STONE));

		// Empty fungicide spray (0) and unlit bug lantern do NOT tick
		assertTrue(suggested(variant("Mutated zygomites", "Zygomite"), false).contains(CarryItem.FUNGICIDE_SPRAY));
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.SLAYER_SPRAY_PUMP_1)).contains(CarryItem.FUNGICIDE_SPRAY));
		assertFalse(CarryItem.carried(Collections.singletonList(ItemID.SLAYER_SPRAY_PUMP_0)).contains(CarryItem.FUNGICIDE_SPRAY));
		assertTrue(suggested(variant("Harpie bug swarms", "Harpie Bug Swarm"), false).contains(CarryItem.BUG_LANTERN));
		assertTrue(CarryItem.carried(Collections.singletonList(ItemID.SLAYER_BUGLAN_ON)).contains(CarryItem.BUG_LANTERN));
		assertFalse(CarryItem.carried(Collections.singletonList(ItemID.SLAYER_BUGLAN_OFF)).contains(CarryItem.BUG_LANTERN));

		// Any Slayer helmet ticks Nose peg, Earmuffs, Facemask, Spiny helmet — but NOT Mirror shield / Witchwood icon / Rock hammer
		Set<CarryItem> fromHelm = CarryItem.carried(Collections.singletonList(ItemID.SLAYER_HELM_I_TWISTED));
		assertTrue(fromHelm.contains(CarryItem.NOSE_PEG));
		assertTrue(fromHelm.contains(CarryItem.EARMUFFS));
		assertTrue(fromHelm.contains(CarryItem.FACEMASK));
		assertTrue(fromHelm.contains(CarryItem.SPINY_HELMET));
		assertFalse(fromHelm.contains(CarryItem.MIRROR_SHIELD));
		assertFalse(fromHelm.contains(CarryItem.WITCHWOOD_ICON));
		assertFalse(fromHelm.contains(CarryItem.ROCK_HAMMER));
		assertFalse(fromHelm.contains(CarryItem.SLAYER_GLOVES));

		// Plain Black mask does NOT cover nose peg / facemask / earmuffs / spiny helmet
		assertFalse(CarryItem.carried(Collections.singletonList(ItemID.HARMLESS_BLACK_MASK)).contains(CarryItem.NOSE_PEG));

		// Karuulm-only Konar trip adds Boots of stone; Elite Kourend Diary omits it
		SlayerLocationData.Variant bloodveld = variant("Bloodveld", "Bloodveld");
		List<CarryItem.Suggestion> karuulm = CarryItem.suggest(bloodveld.getCarry(), false, true, false, null);
		assertTrue(karuulm.stream().anyMatch(s -> s.getItem() == CarryItem.BOOTS_OF_STONE));
		List<CarryItem.Suggestion> elite = CarryItem.suggest(bloodveld.getCarry(), false, true, true, null);
		assertFalse(elite.stream().anyMatch(s -> s.getItem() == CarryItem.BOOTS_OF_STONE));
		// Also omitted for Sulphur Lizard when Elite Kourend Diary is done
		List<CarryItem.Suggestion> sulphurElite = CarryItem.suggest(
			variant("Lizards", "Sulphur Lizard").getCarry(), false, false, true, null);
		assertFalse(sulphurElite.stream().anyMatch(s -> s.getItem() == CarryItem.BOOTS_OF_STONE));
	}

	private static Set<Integer> ids(CarryItem item)
	{
		return Arrays.stream(item.getItemIds()).boxed().collect(Collectors.toSet());
	}
}
