package com.combatgearorganizer.slayer;

import com.combatgearorganizer.GearSlot;
import com.combatgearorganizer.dps.GearPiece;
import com.combatgearorganizer.dps.WeaponScore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Value;

/**
 * Builds the item list and 8-column bank layout for the one-click {@code slayer-task} Bank Tag tab: recommended
 * 11-slot combat gear in the top rows, followed by owned Carry items (antifire, herb sack, bonecrusher, etc.) on the
 * next row.
 */
public final class TaskBankTag
{
	public static final String TAG_NAME = "slayer-task";
	static final int BANK_COLUMNS = 8;

	private static final List<GearSlot> SLOT_ORDER = Arrays.asList(
		GearSlot.HEAD,
		GearSlot.CAPE,
		GearSlot.NECK,
		GearSlot.AMMO,
		GearSlot.WEAPON,
		GearSlot.BODY,
		GearSlot.SHIELD,
		GearSlot.LEGS,
		GearSlot.HANDS,
		GearSlot.FEET,
		GearSlot.RING
	);

	private TaskBankTag()
	{
	}

	@Value
	public static class Result
	{
		List<Integer> gearIds;
		List<Integer> carryIds;
		List<Integer> allIds;
		int iconId;
		int[] layout;
	}

	/**
	 * Collects recommended gear item IDs and owned Carry item IDs for the given monster variant, and arranges them into
	 * a clean 8-column Bank Tags layout (gear rows first, owned Carry items on their own row below).
	 */
	public static Result build(WeaponScore recommended, SlayerLocationData.Variant variant,
		boolean wildernessOnly, Set<Integer> ownedItemIds)
	{
		return build(recommended, variant, wildernessOnly, false, false, ownedItemIds);
	}

	/**
	 * Collects recommended gear item IDs and owned Carry item IDs (including mandatory Slayer items) for the given
	 * monster variant, and arranges them into a clean 8-column Bank Tags layout. Skips any Carry item already satisfied
	 * by a piece in the recommended gear rows (for example, Slayer helmet covering nose peg/facemask/earmuffs/spiny
	 * helmet, or Dragonfire shield covering dragonfire protection).
	 */
	public static Result build(WeaponScore recommended, SlayerLocationData.Variant variant,
		boolean wildernessOnly, boolean karuulmOnly, boolean kourendElite, Set<Integer> ownedItemIds)
	{
		Set<Integer> owned = ownedItemIds == null ? Collections.emptySet() : ownedItemIds;
		Set<Integer> gearSet = new LinkedHashSet<>();
		int iconId = -1;

		if (recommended != null && recommended.getSlots() != null)
		{
			Map<GearSlot, GearPiece> slots = recommended.getSlots();
			GearPiece weapon = slots.get(GearSlot.WEAPON);
			if (weapon != null && weapon.getItemId() > 0)
			{
				iconId = weapon.getItemId();
			}
			for (GearSlot slot : SLOT_ORDER)
			{
				GearPiece piece = slots.get(slot);
				if (piece != null && piece.getItemId() > 0)
				{
					gearSet.add(piece.getItemId());
					if (iconId <= 0)
					{
						iconId = piece.getItemId();
					}
				}
			}
			for (GearPiece piece : slots.values())
			{
				if (piece != null && piece.getItemId() > 0)
				{
					gearSet.add(piece.getItemId());
					if (iconId <= 0)
					{
						iconId = piece.getItemId();
					}
				}
			}
		}

		Set<Integer> carrySet = new LinkedHashSet<>();
		if (variant != null)
		{
			for (CarryItem.Suggestion suggestion : CarryItem.suggest(variant.getCarry(), wildernessOnly,
				karuulmOnly, kourendElite, null))
			{
				if (alreadyInGear(suggestion.getItem(), gearSet))
				{
					continue;
				}
				Integer ownedCarryId = firstOwnedId(suggestion.getItem(), owned);
				if (ownedCarryId != null && !gearSet.contains(ownedCarryId))
				{
					carrySet.add(ownedCarryId);
					if (iconId <= 0)
					{
						iconId = ownedCarryId;
					}
				}
			}
		}

		List<Integer> gearIds = new ArrayList<>(gearSet);
		List<Integer> carryIds = new ArrayList<>(carrySet);
		List<Integer> allIds = new ArrayList<>(gearIds.size() + carryIds.size());
		allIds.addAll(gearIds);
		allIds.addAll(carryIds);

		return new Result(gearIds, carryIds, allIds, iconId, buildLayout(gearIds, carryIds));
	}

	/** True when any item satisfying {@code item} is already included in the recommended gear rows. */
	private static boolean alreadyInGear(CarryItem item, Set<Integer> gearSet)
	{
		if (item == null || gearSet.isEmpty())
		{
			return false;
		}
		for (int id : item.getItemIds())
		{
			if (gearSet.contains(id))
			{
				return true;
			}
		}
		return false;
	}

	/** Picks the concrete version of a CarryItem that the player owns (bank, worn, or inventory), or null. */
	static Integer firstOwnedId(CarryItem item, Set<Integer> owned)
	{
		if (item == null || owned == null || owned.isEmpty())
		{
			return null;
		}
		for (int id : item.getItemIds())
		{
			if (owned.contains(id))
			{
				return id;
			}
		}
		return null;
	}

	/** Places gear items in the first row(s) and carry items on a fresh row directly underneath. */
	static int[] buildLayout(List<Integer> gearIds, List<Integer> carryIds)
	{
		if (gearIds.isEmpty() && carryIds.isEmpty())
		{
			return new int[0];
		}
		if (carryIds.isEmpty())
		{
			int[] out = new int[gearIds.size()];
			for (int i = 0; i < gearIds.size(); i++)
			{
				out[i] = gearIds.get(i);
			}
			return out;
		}
		if (gearIds.isEmpty())
		{
			int[] out = new int[carryIds.size()];
			for (int i = 0; i < carryIds.size(); i++)
			{
				out[i] = carryIds.get(i);
			}
			return out;
		}

		int gearRows = (gearIds.size() + BANK_COLUMNS - 1) / BANK_COLUMNS;
		int carryStart = gearRows * BANK_COLUMNS;
		int[] out = new int[carryStart + carryIds.size()];
		Arrays.fill(out, -1);
		for (int i = 0; i < gearIds.size(); i++)
		{
			out[i] = gearIds.get(i);
		}
		for (int i = 0; i < carryIds.size(); i++)
		{
			out[carryStart + i] = carryIds.get(i);
		}
		return out;
	}
}
