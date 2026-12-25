package com.combatgearorganizer.slayer;

import com.combatgearorganizer.slayer.goals.GoalAdvisor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import lombok.Getter;
import net.runelite.api.gameval.ItemID;
import net.runelite.client.game.ItemVariationMapping;

/**
 * Mandatory Slayer gear/tools plus protection, prayer and storage items worth an inventory slot on a task. Which ones
 * apply to a monster comes from the bundled data (see tools/build_slayer_locations.py, carry_for and
 * VARIANT_MANDATORY_CARRY); Karuulm hot-floor boots, Slayer bracelets, and the looting bag are added dynamically.
 */
@Getter
public enum CarryItem
{
	// Mandatory Slayer finishers and tools (never covered by Slayer helmet)
	ROCK_HAMMER("rockHammer", "Rock hammer",
		"Required to finish Gargoyles at low HP (Rock hammer, Rock thrownhammer, or Granite hammer)",
		true, ItemID.SLAYER_ROCK_HAMMER,
		ItemID.SLAYER_ROCK_HAMMER, ItemID.SLAYER_ROCK_THROWNHAMMER, ItemID.GRANITE_HAMMER),
	ICE_COOLER("iceCooler", "Ice cooler",
		"Required to finish Desert Lizards at low HP",
		true, ItemID.SLAYER_ICY_WATER, ItemID.SLAYER_ICY_WATER),
	BAG_OF_SALT("bagOfSalt", "Bag of salt",
		"Required to finish Rockslugs at low HP",
		true, ItemID.SLAYER_BAG_OF_SALT, ItemID.SLAYER_BAG_OF_SALT),
	FUNGICIDE_SPRAY("fungicideSpray", "Fungicide spray",
		"Required to finish Mutated zygomites at low HP (must have charges)",
		true, ItemID.SLAYER_SPRAY_PUMP_10,
		ItemID.SLAYER_SPRAY_PUMP_10, ItemID.SLAYER_SPRAY_PUMP_9, ItemID.SLAYER_SPRAY_PUMP_8,
		ItemID.SLAYER_SPRAY_PUMP_7, ItemID.SLAYER_SPRAY_PUMP_6, ItemID.SLAYER_SPRAY_PUMP_5,
		ItemID.SLAYER_SPRAY_PUMP_4, ItemID.SLAYER_SPRAY_PUMP_3, ItemID.SLAYER_SPRAY_PUMP_2,
		ItemID.SLAYER_SPRAY_PUMP_1),
	FISHING_EXPLOSIVE("fishingExplosive", "Fishing explosive",
		"Required to lure Mogres from ominous fishing spots",
		true, ItemID.FISHING_EXPLOSIVE, ItemID.FISHING_EXPLOSIVE),
	SLAYER_BELL("slayerBell", "Slayer bell",
		"Required to lure Molanisks off the cavern walls",
		true, ItemID.MOLANISK_BELL, ItemID.MOLANISK_BELL),
	CRYSTAL_CHIME("crystalChime", "Crystal chime",
		"Required in your inventory to damage Warped creatures",
		true, ItemID.CRYSTAL_CHIME, ItemID.CRYSTAL_CHIME),
	BUG_LANTERN("bugLantern", "Lit bug lantern",
		"Required (lit) to damage Harpie Bug Swarms",
		true, ItemID.SLAYER_BUGLAN_ON, ItemID.SLAYER_BUGLAN_ON),
	// Mandatory Slayer protective gear (not covered by Slayer helmet)
	MIRROR_SHIELD("mirrorShield", "Mirror shield",
		"Required to block stat-draining gaze (Mirror shield or V's shield; Slayer helmet does not cover this)",
		true, ItemID.SLAYER_MIRROR_SHIELD, ItemID.SLAYER_MIRROR_SHIELD, ItemID.V_SHIELD),
	WITCHWOOD_ICON("witchwoodIcon", "Witchwood icon",
		"Required to block Cave horrors' scream (Slayer helmet does not cover this)",
		true, ItemID.WITCHWOOD_ICON, ItemID.WITCHWOOD_ICON),
	SLAYER_GLOVES("slayerGloves", "Slayer gloves",
		"Blocks Fever spiders' disease and HP damage (Slayer helmet does not cover this)",
		true, ItemID.DEAL_SLAYER_GLOVES, ItemID.DEAL_SLAYER_GLOVES),
	INSULATED_BOOTS("insulatedBoots", "Insulated boots",
		"Reduces electrical/lightning damage (Slayer helmet does not cover this)",
		true, ItemID.SLAYER_BOOTS, ItemID.SLAYER_BOOTS),
	BOOTS_OF_STONE("bootsOfStone", "Boots of stone",
		"Required for the hot Karuulm Slayer Dungeon floor (Boots of stone, Boots of brimstone, or Granite boots)",
		true, ItemID.BOOTS_OF_STONE, ItemID.BOOTS_OF_STONE, ItemID.BOOTS_OF_BRIMSTONE, ItemID.GRANITE_BOOTS),
	// Mandatory Slayer headgear (covered by any Slayer helmet)
	NOSE_PEG("nosePeg", "Nose peg",
		"Required against Aberrant spectres' stench (any Slayer helmet covers this)",
		true, ItemID.SLAYER_NOSEPEG, with(ItemID.SLAYER_NOSEPEG, Shields.SLAYER_HELMETS)),
	EARMUFFS("earmuffs", "Earmuffs",
		"Blocks sonic scream / halves Warped Terrorbird max hit (any Slayer helmet covers this)",
		true, ItemID.SLAYER_EARMUFFS, with(ItemID.SLAYER_EARMUFFS, Shields.SLAYER_HELMETS)),
	FACEMASK("facemask", "Facemask",
		"Required against Dust and Smoke devils (any Slayer helmet covers this)",
		true, ItemID.SLAYER_FACEMASK, with(ItemID.SLAYER_FACEMASK, Shields.SLAYER_HELMETS)),
	SPINY_HELMET("spinyHelmet", "Spiny helmet",
		"Required against Wall beasts (any Slayer helmet covers this)",
		true, ItemID.WALLBEAST_SPIKE_HELMET, with(ItemID.WALLBEAST_SPIKE_HELMET, Shields.SLAYER_HELMETS)),
	// Dragonfire rules from the wiki's Dragonfire page. Either a shield or a potion ticks it: they stack, and super
	// antifire alone blocks a normal dragon's fire. Vorkath's fire still hits up to 60 through super antifire alone and
	// 10 through a shield with a regular antifire; only a shield with super antifire blocks it. The Nightmare Zone
	// shield and the Last Man Standing dragonfire shield are their item's variations; the mounted shield isn't worn, so
	// it's left out.
	DRAGONFIRE("dragonfire", "Dragonfire", "Bring an anti-dragon shield and/or an antifire potion.\nSuper antifire on its"
		+ " own, or a shield with any antifire, blocks a normal dragon's fire fully.\nVorkath needs a shield and super"
		+ " antifire together.\nKing Black Dragon needs a shield (super antifire alone won't block its special breaths)",
		true, ItemID.ANTIDRAGONBREATHSHIELD, with(Shields.BOTH_BREATHS,
		ItemID.ANTIDRAGONBREATHSHIELD, ItemID.NZONE_ANTIDRAGONSHIELD,
		// Antifire, antifire mix, extended antifire (and mix), super antifire (and mix), extended super (and mix)
		ItemID._4DOSE1ANTIDRAGON, ItemID._3DOSE1ANTIDRAGON, ItemID._2DOSE1ANTIDRAGON, ItemID._1DOSE1ANTIDRAGON,
		ItemID.BRUTAL_2DOSE1ANTIDRAGON, ItemID.BRUTAL_1DOSE1ANTIDRAGON,
		ItemID._4DOSE2ANTIDRAGON, ItemID._3DOSE2ANTIDRAGON, ItemID._2DOSE2ANTIDRAGON, ItemID._1DOSE2ANTIDRAGON,
		ItemID.BRUTAL_2DOSE2ANTIDRAGON, ItemID.BRUTAL_1DOSE2ANTIDRAGON,
		ItemID._4DOSE3ANTIDRAGON, ItemID._3DOSE3ANTIDRAGON, ItemID._2DOSE3ANTIDRAGON, ItemID._1DOSE3ANTIDRAGON,
		ItemID.BRUTAL_2DOSE3ANTIDRAGON, ItemID.BRUTAL_1DOSE3ANTIDRAGON,
		ItemID._4DOSE4ANTIDRAGON, ItemID._3DOSE4ANTIDRAGON, ItemID._2DOSE4ANTIDRAGON, ItemID._1DOSE4ANTIDRAGON,
		ItemID.BRUTAL_2DOSE4ANTIDRAGON, ItemID.BRUTAL_1DOSE4ANTIDRAGON)),
	// Wyverns' icy breath: only these shields cut it to 10; an anti-dragon shield and antifire potions do nothing
	WYVERN_SHIELD("wyvernShield", "Icy breath", "Wear an elemental, mind, dragonfire shield, dragonfire ward or ancient"
		+ " wyvern shield.\nAn anti-dragon shield or antifire potion doesn't help.\nOnly the ancient wyvern shield stops"
		+ " the freeze",
		true, ItemID.WYVERN_SHIELD, with(Shields.BOTH_BREATHS, ItemID.ELEMENTAL_SHIELD, ItemID.ELEMENTAL_MIND_SHIELD)),
	BONECRUSHER("bonecrusher", "Bonecrusher", "Crushes the bones they always drop, for Prayer XP",
		false, ItemID.BONECRUSHER, ItemID.BONECRUSHER, ItemID.BONECRUSHER_NECKLACE),
	HEAVY_BONESACK("heavyBonesack", "Heavy bonesack",
		"Stores up to 28 valuable bones (open to auto-collect); can be worn in the cape slot",
		false, ItemID.HEAVY_BONESACK, ItemID.HEAVY_BONESACK, ItemID.HEAVY_BONESACK_OPEN),
	ASH_SANCTIFIER("ashSanctifier", "Ash sanctifier", "Scatters the demonic ashes they always drop, for Prayer XP",
		false, ItemID.ASH_SANCTIFIER, ItemID.ASH_SANCTIFIER),
	ECTOPLASMATOR("ectoplasmator", "Ectoplasmator", "Spectral: Prayer XP for each kill",
		false, ItemID.SOUL_WARS_ECTOPLASMATOR, ItemID.SOUL_WARS_ECTOPLASMATOR),
	HERB_SACK("herbSack", "Herb sack", "Grimy herbs",
		false, ItemID.SLAYER_HERB_SACK, ItemID.SLAYER_HERB_SACK, ItemID.SLAYER_HERB_SACK_OPEN,
		ItemID.SLAYER_HERB_SACK_SILK, ItemID.SLAYER_HERB_SACK_SILK_OPEN),
	SEED_BOX("seedBox", "Seed box", "Seeds",
		false, ItemID.SEED_BOX, ItemID.SEED_BOX, ItemID.SEED_BOX_OPEN),
	// The gem sack is a gem bag combined with a gem tote, and holds the same gems
	GEM_BAG("gemBag", "Gem bag", "Uncut gems",
		false, ItemID.GEM_BAG, ItemID.GEM_BAG, ItemID.GEM_BAG_OPEN, ItemID.GEM_SACK, ItemID.GEM_SACK_OPEN),
	SOUL_BEARER("soulBearer", "Soul bearer", "Ensouled heads",
		false, ItemID.ARCEUUS_SOULBEARER, ItemID.ARCEUUS_SOULBEARER),
	// High Level Alchemy: Nature runes (including inside a rune pouch), Bryophyta's staff (charged), or Explorer's ring 4
	HIGH_ALCHEMY("highAlchemy", "High Alchemy", "Valuable alchables",
		false, ItemID.NATURERUNE, ItemID.NATURERUNE, ItemID.LUMBRIDGE_RING_ELITE, ItemID.NATURE_STAFF_CHARGED),
	BRACELET_OF_SLAUGHTER(null, "Bracelet of slaughter", "25% chance a kill doesn't count - extends top tasks for your goal",
		false, ItemID.BRACELET_OF_SLAUGHTER, ItemID.BRACELET_OF_SLAUGHTER),
	EXPEDITIOUS_BRACELET(null, "Expeditious bracelet", "25% chance a kill counts as two - finishes point/filler tasks faster",
		false, ItemID.EXPEDITIOUS_BRACELET, ItemID.EXPEDITIOUS_BRACELET),
	LOOTING_BAG(null, "Looting bag", "Holds loot in the Wilderness",
		false, ItemID.LOOTING_BAG, ItemID.LOOTING_BAG, ItemID.LOOTING_BAG_OPEN);

	/** The key in the bundled data; null for items the plugin adds itself. */
	private final String key;
	private final String displayName;
	/**
	 * Why it's worth bringing. For drop-based items, what drops; for protection, what blocks the attack, one sentence
	 * per line ("\n").
	 */
	private final String reason;
	/** True for mandatory Slayer tools, finishers, and protective gear; false for optional convenience items. */
	private final boolean required;
	/** The picture to show. */
	private final int iconId;
	/** Every version that counts as carrying it (open, silklined, necklace, gem sack, each shield and potion dose). */
	private final int[] itemIds;

	/** Shared item ID sets in a holder so enum constants can reference them during construction. */
	private static final class Shields
	{
		static final int[] BOTH_BREATHS = {
			ItemID.DRAGONFIRE_SHIELD, ItemID.DRAGONFIRE_SHIELD_UNCHARGED, ItemID.BR_DRAGONFIRE_SHIELD,
			ItemID.DRAGONFIRE_WARD, ItemID.DRAGONFIRE_WARD_UNCHARGED,
			ItemID.WYVERN_SHIELD, ItemID.WYVERN_SHIELD_UNCHARGED,
		};
		/** Every Slayer helmet variant (normal, imbued, recolored, Leagues), from RuneLite's item variation mapping. */
		static final int[] SLAYER_HELMETS = ItemVariationMapping.getVariations(ItemID.SLAYER_HELM)
			.stream().mapToInt(Integer::intValue).toArray();
	}

	private static int[] with(int[] shared, int... more)
	{
		return IntStream.concat(IntStream.of(shared), IntStream.of(more)).toArray();
	}

	private static int[] with(int first, int[] more)
	{
		return IntStream.concat(IntStream.of(first), IntStream.of(more)).toArray();
	}

	CarryItem(String key, String displayName, String reason, boolean required, int iconId, int... itemIds)
	{
		this.key = key;
		this.displayName = displayName;
		this.reason = reason;
		this.required = required;
		this.iconId = iconId;
		this.itemIds = itemIds;
	}

	public static CarryItem byKey(String key)
	{
		for (CarryItem item : values())
		{
			if (item.key != null && item.key.equals(key))
			{
				return item;
			}
		}
		return null;
	}

	/** Which of these items are among the given item ids (inventory and worn). */
	public static Set<CarryItem> carried(Collection<Integer> ids)
	{
		Set<Integer> itemIds = new HashSet<>(ids);
		Set<CarryItem> carried = EnumSet.noneOf(CarryItem.class);
		for (CarryItem item : values())
		{
			for (int id : item.itemIds)
			{
				if (itemIds.contains(id))
				{
					carried.add(item);
					break;
				}
			}
		}
		return carried;
	}

	/** A suggestion for the panel: the item and its tooltip. */
	@lombok.Value
	public static class Suggestion
	{
		CarryItem item;
		String tooltip;
	}

	/**
	 * What to bring for this monster, in a stable order. The looting bag is added when every place shown is in the
	 * Wilderness. Unknown keys in the data are skipped.
	 */
	public static List<Suggestion> suggest(List<SlayerLocationData.Carry> carry, boolean wildernessOnly)
	{
		return suggest(carry, wildernessOnly, null);
	}

	/**
	 * What to bring for this monster, in a stable order. Also suggests a Bracelet of slaughter (for top DO tasks) or
	 * Expeditious bracelet (for Slayer Points tasks and FINE/filler tasks) when a training goal verdict is active.
	 */
	public static List<Suggestion> suggest(List<SlayerLocationData.Carry> carry, boolean wildernessOnly,
		GoalAdvisor.Verdict verdict)
	{
		return suggest(carry, wildernessOnly, false, false, verdict);
	}

	/**
	 * What to bring for this monster, in a stable order (mandatory items first). Adds {@link #BOOTS_OF_STONE} when
	 * every place for the trip is in Karuulm Slayer Dungeon, and omits it when the player has completed the Elite
	 * Kourend &amp; Kebos Diary.
	 */
	public static List<Suggestion> suggest(List<SlayerLocationData.Carry> carry, boolean wildernessOnly,
		boolean karuulmOnly, boolean kourendElite, GoalAdvisor.Verdict verdict)
	{
		CarryItem bracelet = braceletFor(verdict);
		List<Suggestion> out = new ArrayList<>();
		for (CarryItem item : values())
		{
			if (item == BOOTS_OF_STONE)
			{
				if (kourendElite)
				{
					continue;
				}
				boolean inData = carry != null && carry.stream().anyMatch(c -> item.key.equals(c.getItem()));
				if (karuulmOnly || inData)
				{
					out.add(new Suggestion(item, item.displayName + ": " + item.reason));
				}
				continue;
			}
			if (item == LOOTING_BAG)
			{
				if (wildernessOnly)
				{
					out.add(new Suggestion(item, item.displayName + ": " + item.reason));
				}
				continue;
			}
			if (item == BRACELET_OF_SLAUGHTER || item == EXPEDITIOUS_BRACELET)
			{
				if (item == bracelet)
				{
					out.add(new Suggestion(item, item.displayName + ": " + item.reason));
				}
				continue;
			}
			if (carry == null || item.key == null)
			{
				continue;
			}
			for (SlayerLocationData.Carry c : carry)
			{
				if (item.key.equals(c.getItem()))
				{
					String why = c.getPer() != null
						? item.reason + " drop about " + (c.getPer() <= 1 ? "every kill" : "1 in " + c.getPer() + " kills")
						: item.reason;
					if (item == HIGH_ALCHEMY)
					{
						why += "\nBring Nature runes (or Rune pouch / Explorer's ring 4) and fire runes";
					}
					out.add(new Suggestion(item, item.displayName + ": " + why));
					break;
				}
			}
		}
		return out;
	}

	/** Which Slayer bracelet suits the active training goal verdict, or null when none applies. */
	public static CarryItem braceletFor(GoalAdvisor.Verdict verdict)
	{
		if (verdict == null || verdict.getKind() == GoalAdvisor.Verdict.Kind.SKIP
			|| verdict.getKind() == GoalAdvisor.Verdict.Kind.BLOCK)
		{
			return null;
		}
		String text = verdict.getText() == null ? "" : verdict.getText();
		if (text.startsWith("Slayer Points:") || verdict.getKind() == GoalAdvisor.Verdict.Kind.FINE)
		{
			return EXPEDITIOUS_BRACELET;
		}
		return BRACELET_OF_SLAUGHTER;
	}
}
