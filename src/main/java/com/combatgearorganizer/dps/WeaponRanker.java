package com.combatgearorganizer.dps;

import com.combatgearorganizer.Bonuses;
import com.combatgearorganizer.GearClassifier;
import com.combatgearorganizer.GearSlot;
import com.combatgearorganizer.GearStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ranks the player's own weapons against one monster, per combat style, by expected damage per second.
 *
 * <p>Fixed assumptions (shown in the panel's tooltip): the player's real levels with a super combat potion, ranging
 * potion or magic potion, and Piety, Rigour or Augury; the rest of their gear is their best piece per slot for that
 * style by the bank tab's ranking ({@link GearClassifier#power}), with a slayer helmet, black mask or salve amulet
 * swapped in when that gives more damage; on a slayer task. Melee uses whichever of accurate or aggressive does more,
 * ranged uses rapid, powered staves use accurate. Spellbook staves cast the best standard elemental spell (strike to
 * surge), Arceuus Demonbane spell (with Mark of Darkness and Purging staff bonus against demons), Ancient Magicks
 * combat spell (with Virtus robe bonus), or Magic Dart from a staff that casts it. Models flat armour (melee and
 * ranged, including twin multi-hit weapons) and charged Wilderness weapons (+50% on Wilderness trips). No special
 * attacks, set effects, void, or bolt effects.
 */
public final class WeaponRanker
{
	public static final List<GearStyle> STYLES = Collections.unmodifiableList(
		Arrays.asList(GearStyle.MELEE, GearStyle.RANGED, GearStyle.MAGIC));

	static final String LEAFY = "Only leaf-bladed weapons, broad arrows and bolts, and Magic Dart hurt it.";
	static final String VAMPYRE_2 = "Only silver weapons or silver bolts hurt it.";
	static final String VAMPYRE_3 = "Only blisterwood and Ivandis weapons hurt it.";
	static final String NO_MAGIC_VAMPYRE = "Spells don't hurt it.";
	static final String NO_AMMO = "No ammo that fits your bows and crossbows.";
	static final String NO_MELEE_REACH = "Melee can't reach it.";
	static final String NEEDS_MIRROR_SHIELD = "Needs a mirror shield or V's shield (no 2H weapons).";
	static final String NEEDS_WYVERN_SHIELD = "Needs an elemental, mind, dragonfire or wyvern shield (no 2H weapons).";

	private static final Set<GearSlot> OTHER_SLOTS = Collections.unmodifiableSet(EnumSet.of(
		GearSlot.SHIELD, GearSlot.HEAD, GearSlot.BODY, GearSlot.LEGS,
		GearSlot.HANDS, GearSlot.FEET, GearSlot.CAPE, GearSlot.NECK, GearSlot.RING));

	/** The equipment screen's order, for listing the gear a score assumes. */
	private static final GearSlot[] SHOWN_ORDER = {GearSlot.HEAD, GearSlot.CAPE, GearSlot.NECK, GearSlot.BODY,
		GearSlot.SHIELD, GearSlot.LEGS, GearSlot.HANDS, GearSlot.FEET, GearSlot.RING};

	// Prayers ("Maximum melee hit", "Damage per second/Ranged", "Damage per second/Magic")
	private static final int PIETY_ATTACK_NUM = 120;
	private static final int PIETY_STRENGTH_NUM = 123;
	private static final int CHIVALRY_ATTACK_NUM = 115;
	private static final int CHIVALRY_STRENGTH_NUM = 118;
	private static final int ULTIMATE_STRENGTH_NUM = 115;
	private static final int RIGOUR_ATTACK_NUM = 120;
	private static final int RIGOUR_STRENGTH_NUM = 123;
	private static final int EAGLE_EYE_NUM = 115;
	private static final int AUGURY_ACCURACY_NUM = 125;
	/** Augury adds 4% magic damage ("Maximum magic hit", prayer bonus). */
	private static final int AUGURY_DAMAGE_PCT = 4;
	private static final int MYSTIC_MIGHT_ACCURACY_NUM = 115;
	private static final int MYSTIC_MIGHT_DAMAGE_PCT = 2;
	private static final int PERCENT = 100;
	/** Attack styles: accurate or aggressive add 3 to the effective level; controlled adds 1 to both. */
	private static final int STANCE = 3;
	private static final int CONTROLLED_STANCE = 1;
	/** "Damage per second/Magic": accurate on a powered staff adds 2. */
	private static final int POWERED_STAFF_ACCURATE = 2;
	/** Spellbook spells take 5 ticks, whatever the staff ("Damage per second/Magic": 3 seconds). */
	private static final int SPELL_SPEED = 5;
	private static final int HARMONISED_SPELL_SPEED = 4;
	/** "Twinflame staff": standard spells cast at 6 ticks with +10% acc/dmg and a 40% second hit on Bolt/Blast/Wave. */
	private static final int TWINFLAME_SPELL_SPEED = 6;
	/** Weapons with no speed in the item data are treated as 4-tick weapons. */
	private static final int DEFAULT_SPEED = 4;
	/** Dragon darts, assumed loaded in a blowpipe when the player has no darts ("Ammunition": +35 str, +25 atk). */
	private static final int ASSUMED_DART_STRENGTH = 35;
	private static final int ASSUMED_DART_ATTACK = 25;
	/** "Keris": 1 in 51 hits on a kalphite deal triple damage. */
	private static final double KERIS_TRIPLE_CHANCE = 1.0 / 51;
	/** "Tumeken's shadow": triples worn magic attack and magic damage, damage capped at 100%. */
	private static final int SHADOW_MULTIPLIER = 3;

	private WeaponRanker()
	{
	}

	/** Result of evaluating the player's currently equipped gear against a target. */
	@lombok.Value
	public static class EquippedResult
	{
		/** Scored setup, or null when the equipped gear cannot harm the target. */
		WeaponScore score;
		/** Why the equipped setup cannot harm the target, or a safety warning (e.g. missing mirror shield); null when fine. */
		String warning;
	}

	/** Unarmed melee placeholder when no weapon is equipped. */
	private static final GearPiece UNARMED = new GearPiece(-1, "Unarmed", GearSlot.WEAPON, false,
		Bonuses.builder().attackSpeed(4).build());

	public static GearRanking rank(OwnedGear owned, Target target)
	{
		return rank(owned, target, true, true);
	}

	public static GearRanking rank(OwnedGear owned, Target target, boolean usePotions, boolean usePrayer)
	{
		Map<GearStyle, List<WeaponScore>> byStyle = new EnumMap<>(GearStyle.class);
		Map<GearStyle, String> cannotHarm = new EnumMap<>(GearStyle.class);
		List<GearPiece> pieces = owned.getPieces();
		List<GearPiece> helms = dedupBoostItems(pieces, GearSlot.HEAD, true);
		List<GearPiece> salves = target.is("undead") ? dedupBoostItems(pieces, GearSlot.NECK, false) : Collections.emptyList();
		boolean mirrorNeeded = needsMirrorShield(target);
		boolean wyvernNeeded = needsWyvernShield(target);
		boolean witchwoodNeeded = needsWitchwoodIcon(target);
		GearPiece mandatoryShield = mirrorNeeded ? bestMatching(pieces, GearSlot.SHIELD, WeaponRules::isMirrorShield)
			: wyvernNeeded ? bestMatching(pieces, GearSlot.SHIELD, WeaponRules::isWyvernShield) : null;
		GearPiece mandatoryNeck = witchwoodNeeded ? bestMatching(pieces, GearSlot.NECK, WeaponRules::isWitchwoodIcon) : null;
		boolean meleeBlocked = target.is("flying") || isKraken(target);
		// Hoist spell list and blowpipe dart lookup once per rank() call instead of per (weapon, helm, salve)
		int magicBoosted = usePotions ? CombatMath.magicPotion(owned.getLevels().getMagic()) : owned.getLevels().getMagic();
		List<StandardSpells.Spell> castableSpells = StandardSpells.castable(magicBoosted);
		GearPiece bestDart = bestDart(pieces);

		for (GearStyle style : STYLES)
		{
			Map<GearSlot, GearPiece> others = bestOthers(pieces, style);
			Map<GearSlot, GearPiece> atlatlOthers = style == GearStyle.RANGED ? bestAtlatlOthers(pieces) : null;
			applyMandatorySlots(others, mandatoryShield, mandatoryNeck);
			if (atlatlOthers != null)
			{
				applyMandatorySlots(atlatlOthers, mandatoryShield, mandatoryNeck);
			}
			List<Map<GearSlot, GearPiece>> spellbookOthers = style == GearStyle.MAGIC
				? magicOthersVariants(others, pieces, target, mandatoryNeck == null, mandatoryShield == null)
				: null;

			Map<String, WeaponScore> best = new LinkedHashMap<>();
			String reason = null;
			boolean anyWeapon = false;
			for (GearPiece weapon : pieces)
			{
				if (weapon.getSlot() != GearSlot.WEAPON
					|| GearClassifier.classify(weapon.getName(), GearSlot.WEAPON, weapon.getBonuses()) != style)
				{
					continue;
				}
				anyWeapon = true;
				if (style == GearStyle.MELEE && meleeBlocked)
				{
					reason = reason != null ? reason : NO_MELEE_REACH;
					continue;
				}
				if ((mirrorNeeded || wyvernNeeded) && weapon.isTwoHanded())
				{
					reason = reason != null ? reason : (mirrorNeeded ? NEEDS_MIRROR_SHIELD : NEEDS_WYVERN_SHIELD);
					continue;
				}
				List<Map<GearSlot, GearPiece>> candidateOthers;
				if (style == GearStyle.RANGED && WeaponRules.isAtlatl(weapon.getName()))
				{
					candidateOthers = Collections.singletonList(atlatlOthers);
				}
				else if (style == GearStyle.MAGIC && !WeaponRules.isPoweredStaff(weapon.getName()))
				{
					candidateOthers = spellbookOthers;
				}
				else
				{
					candidateOthers = Collections.singletonList(others);
				}
				// Hoist per-weapon ammo lookup outside the (helm, salve) loop
				GearPiece weaponAmmo = null;
				if (style == GearStyle.RANGED)
				{
					RangedAmmo.Kind k = RangedAmmo.kind(weapon.getName());
					if (k.needsAmmo())
					{
						weaponAmmo = bestAmmo(pieces, k, weapon.getName(), target);
					}
				}
				String[] why = new String[1];
				WeaponScore top = null;
				for (Map<GearSlot, GearPiece> weaponOthers : candidateOthers)
				{
					// Test (none, none), each helm alone, and each salve alone (salve and helm never stack)
					top = betterScore(top, score(style, weapon, weaponOthers, null, null, owned, target, weaponAmmo,
						bestDart, castableSpells, usePotions, usePrayer, why));
					for (GearPiece head : helms)
					{
						top = betterScore(top, score(style, weapon, weaponOthers, head, null, owned, target, weaponAmmo,
							bestDart, castableSpells, usePotions, usePrayer, why));
					}
					if (mandatoryNeck == null)
					{
						for (GearPiece neck : salves)
						{
							top = betterScore(top, score(style, weapon, weaponOthers, null, neck, owned, target, weaponAmmo,
								bestDart, castableSpells, usePotions, usePrayer, why));
						}
					}
				}
				if (top == null)
				{
					reason = reason != null ? reason : why[0];
					continue;
				}
				WeaponScore old = best.get(top.getName());
				if (old == null || top.getDps() > old.getDps())
				{
					best.put(top.getName(), top);
				}
			}
			List<WeaponScore> list = new ArrayList<>(best.values());
			list.sort(Comparator.comparingDouble(WeaponScore::getDps).reversed().thenComparing(WeaponScore::getName));
			byStyle.put(style, Collections.unmodifiableList(list));
			if (list.isEmpty() && anyWeapon && reason != null)
			{
				cannotHarm.put(style, reason);
			}
		}
		return new GearRanking(Collections.unmodifiableMap(byStyle), Collections.unmodifiableMap(cannotHarm));
	}

	/**
	 * Evaluates strictly what the player is currently wearing (plus Dizana's quiver ammo when applicable) against
	 * {@code target}, without swapping in any banked items.
	 */
	public static EquippedResult evaluateEquipped(Map<GearSlot, GearPiece> equipped, GearPiece quiverAmmo,
		OwnedGear owned, Target target, boolean usePotions, boolean usePrayer)
	{
		Map<GearSlot, GearPiece> worn = new EnumMap<>(GearSlot.class);
		if (equipped != null)
		{
			for (Map.Entry<GearSlot, GearPiece> e : equipped.entrySet())
			{
				if (e.getKey() != null && e.getKey() != GearSlot.NONE && e.getValue() != null)
				{
					worn.put(e.getKey(), e.getValue());
				}
			}
		}
		GearPiece weapon = worn.get(GearSlot.WEAPON);
		boolean unarmed = weapon == null;
		GearPiece effectiveWeapon = unarmed ? UNARMED : weapon;
		GearStyle style = unarmed ? GearStyle.MELEE
			: GearClassifier.classify(effectiveWeapon.getName(), GearSlot.WEAPON, effectiveWeapon.getBonuses());
		if (style != GearStyle.MELEE && style != GearStyle.RANGED && style != GearStyle.MAGIC)
		{
			style = GearStyle.MELEE;
		}
		if (style == GearStyle.MELEE && (target.is("flying") || isKraken(target)))
		{
			return new EquippedResult(null, NO_MELEE_REACH);
		}

		// Collect safety warning if mandatory defensive Slayer gear is missing
		String safetyWarning = null;
		GearPiece shield = worn.get(GearSlot.SHIELD);
		GearPiece neck = worn.get(GearSlot.NECK);
		if (needsMirrorShield(target) && (shield == null || !WeaponRules.isMirrorShield(shield.getName())))
		{
			safetyWarning = "Equip a mirror shield or V's shield!";
		}
		else if (needsWyvernShield(target) && (shield == null || !WeaponRules.isWyvernShield(shield.getName())))
		{
			safetyWarning = "Equip an elemental, mind, dragonfire or wyvern shield!";
		}
		else if (needsWitchwoodIcon(target) && (neck == null || !WeaponRules.isWitchwoodIcon(neck.getName())))
		{
			safetyWarning = "Equip a witchwood icon!";
		}

		// Build non-weapon/non-ammo slot map for bonus summing
		Map<GearSlot, GearPiece> others = new EnumMap<>(GearSlot.class);
		for (GearSlot slot : OTHER_SLOTS)
		{
			GearPiece p = worn.get(slot);
			if (p != null)
			{
				others.put(slot, p);
			}
		}
		if (effectiveWeapon.isTwoHanded())
		{
			others.remove(GearSlot.SHIELD);
		}

		GearPiece wornHead = others.get(GearSlot.HEAD);
		GearPiece headBoost = wornHead != null && WeaponRules.isSlayerHelm(wornHead.getName()) ? wornHead : null;
		GearPiece wornNeck = others.get(GearSlot.NECK);
		GearPiece neckBoost = wornNeck != null && WeaponRules.isSalve(wornNeck.getName()) ? wornNeck : null;
		GearStyle boostStyle = style == GearStyle.RANGED && WeaponRules.isAtlatl(effectiveWeapon.getName())
			? GearStyle.MELEE : style;
		SlayerBoost boost = slayerBoost(boostStyle, headBoost, neckBoost, target);

		GearPiece ammo = null;
		if (style == GearStyle.RANGED)
		{
			RangedAmmo.Kind kind = RangedAmmo.kind(effectiveWeapon.getName());
			if (kind.needsAmmo())
			{
				GearPiece slotAmmo = worn.get(GearSlot.AMMO);
				if (slotAmmo != null && RangedAmmo.fits(kind, effectiveWeapon.getName(), slotAmmo.getName()))
				{
					ammo = slotAmmo;
				}
				else if (quiverAmmo != null && RangedAmmo.fits(kind, effectiveWeapon.getName(), quiverAmmo.getName()))
				{
					ammo = quiverAmmo;
				}
			}
		}

		int magicBoosted = usePotions ? CombatMath.magicPotion(owned.getLevels().getMagic()) : owned.getLevels().getMagic();
		List<StandardSpells.Spell> castableSpells = StandardSpells.castable(magicBoosted);
		GearPiece bestDart = bestDart(owned.getPieces());

		List<String> effects = new ArrayList<>();
		if (boost.salve)
		{
			effects.add("salve");
		}
		String[] why = new String[1];
		WeaponScore score;
		switch (style)
		{
			case MELEE:
				score = melee(effectiveWeapon, others, boost, owned.getLevels(), target, usePotions, usePrayer, effects, why);
				break;
			case RANGED:
				score = ranged(effectiveWeapon, others, boost, owned, target, ammo, bestDart, usePotions, usePrayer, effects, why);
				break;
			default:
				score = magic(effectiveWeapon, others, boost, owned.getLevels(), target, castableSpells, usePotions, usePrayer,
					effects, why);
				break;
		}
		if (score == null)
		{
			return new EquippedResult(null, why[0] != null ? why[0] : safetyWarning);
		}
		List<String> gearNames = new ArrayList<>();
		for (GearSlot slot : SHOWN_ORDER)
		{
			GearPiece p = others.get(slot);
			if (p != null)
			{
				gearNames.add(p.getName());
			}
		}
		Map<GearSlot, GearPiece> fullSlots = new EnumMap<>(GearSlot.class);
		fullSlots.putAll(worn);
		if (ammo != null && !fullSlots.containsKey(GearSlot.AMMO))
		{
			fullSlots.put(GearSlot.AMMO, ammo);
		}
		return new EquippedResult(score.withGear(Collections.unmodifiableList(gearNames))
			.withSlots(Collections.unmodifiableMap(fullSlots)), safetyWarning);
	}

	private static WeaponScore betterScore(WeaponScore a, WeaponScore b)
	{
		if (b == null)
		{
			return a;
		}
		return a == null || b.getDps() > a.getDps() ? b : a;
	}

	private static void applyMandatorySlots(Map<GearSlot, GearPiece> worn, GearPiece shield, GearPiece neck)
	{
		if (shield != null)
		{
			worn.put(GearSlot.SHIELD, shield);
		}
		if (neck != null)
		{
			worn.put(GearSlot.NECK, neck);
		}
	}

	private static GearPiece bestMatching(List<GearPiece> pieces, GearSlot slot, java.util.function.Predicate<String> match)
	{
		GearPiece best = null;
		int bestPower = Integer.MIN_VALUE;
		for (GearPiece p : pieces)
		{
			if (p.getSlot() == slot && match.test(p.getName()))
			{
				int power = GearClassifier.power(GearStyle.MELEE, p.getName(), slot, p.getBonuses());
				if (best == null || power > bestPower || (power == bestPower && p.getItemId() < best.getItemId()))
				{
					best = p;
					bestPower = power;
				}
			}
		}
		return best;
	}

	/** Deduplicates recolored Slayer helmets or identical Salve amulets by effective tier + bonuses. */
	private static List<GearPiece> dedupBoostItems(List<GearPiece> pieces, GearSlot slot, boolean helm)
	{
		Map<String, GearPiece> unique = new LinkedHashMap<>();
		for (GearPiece p : pieces)
		{
			if (p.getSlot() != slot)
			{
				continue;
			}
			boolean match = helm ? WeaponRules.isSlayerHelm(p.getName()) : WeaponRules.isSalve(p.getName());
			if (!match)
			{
				continue;
			}
			String sig = WeaponRules.isImbued(p.getName()) + "|" + WeaponRules.isEnchantedSalve(p.getName())
				+ "|" + p.getBonuses();
			unique.putIfAbsent(sig, p);
		}
		return new ArrayList<>(unique.values());
	}

	private static boolean isKraken(Target t)
	{
		String n = WeaponRules.lower(t.getName());
		return "kraken".equals(n) || "cave kraken".equals(n);
	}

	private static boolean needsMirrorShield(Target t)
	{
		String n = WeaponRules.lower(t.getName());
		return n.contains("basilisk") || n.contains("cockatrice");
	}

	private static boolean needsWyvernShield(Target t)
	{
		return WeaponRules.lower(t.getName()).contains("wyvern");
	}

	private static boolean needsWitchwoodIcon(Target t)
	{
		return WeaponRules.lower(t.getName()).contains("cave horror");
	}

	/**
	 * The player's strongest piece for this style in every slot but weapon and ammo. Considers hybrid gear
	 * (Barrows gloves, Fury, Brimstone ring, etc.) for every style it contributes offence to, rather than requiring
	 * {@link GearClassifier#classify} to match the style.
	 */
	static Map<GearSlot, GearPiece> bestOthers(List<GearPiece> pieces, GearStyle style)
	{
		Map<GearSlot, GearPiece> best = new EnumMap<>(GearSlot.class);
		Map<GearSlot, Integer> power = new EnumMap<>(GearSlot.class);
		for (GearPiece p : pieces)
		{
			if (!OTHER_SLOTS.contains(p.getSlot())
				|| WeaponRules.isSlayerHelm(p.getName()) || WeaponRules.isSalve(p.getName()))
			{
				continue;
			}
			if (!helpsStyle(p, style))
			{
				continue;
			}
			int score = GearClassifier.power(style, p.getName(), p.getSlot(), p.getBonuses());
			Integer old = power.get(p.getSlot());
			if (old == null || score > old || (score == old && p.getItemId() < best.get(p.getSlot()).getItemId()))
			{
				best.put(p.getSlot(), p);
				power.put(p.getSlot(), score);
			}
		}
		return best;
	}

	/**
	 * Builds candidate non-weapon gear maps for spellbook magic weapons so items whose value comes from spell passives
	 * (Elemental amulets, Chaos gauntlets, matching elemental Tomes) are tested even when another piece has higher raw
	 * stats (like Occult necklace, Tormented bracelet, or Elidinis' ward).
	 */
	private static List<Map<GearSlot, GearPiece>> magicOthersVariants(Map<GearSlot, GearPiece> base,
		List<GearPiece> pieces, Target target, boolean allowNeckSwap, boolean allowShieldSwap)
	{
		List<Map<GearSlot, GearPiece>> variants = new ArrayList<>();
		variants.add(base);

		if (allowNeckSwap)
		{
			GearPiece elemNeck = bestElementalAmulet(pieces, target.getWeakElement());
			if (elemNeck != null && !elemNeck.equals(base.get(GearSlot.NECK)))
			{
				Map<GearSlot, GearPiece> withNeck = new EnumMap<>(base);
				withNeck.put(GearSlot.NECK, elemNeck);
				variants.add(withNeck);
			}
		}
		if (allowShieldSwap && target.getWeakElement() != null)
		{
			String weak = target.getWeakElement();
			GearPiece tome = bestMatching(pieces, GearSlot.SHIELD, n -> weak.equals(WeaponRules.tomeElement(n)));
			if (tome != null && !tome.equals(base.get(GearSlot.SHIELD)))
			{
				int count = variants.size();
				for (int i = 0; i < count; i++)
				{
					Map<GearSlot, GearPiece> withTome = new EnumMap<>(variants.get(i));
					withTome.put(GearSlot.SHIELD, tome);
					variants.add(withTome);
				}
			}
		}
		GearPiece chaos = bestMatching(pieces, GearSlot.HANDS, WeaponRules::isChaosGauntlets);
		if (chaos != null && !chaos.equals(base.get(GearSlot.HANDS)))
		{
			int count = variants.size();
			for (int i = 0; i < count; i++)
			{
				Map<GearSlot, GearPiece> withChaos = new EnumMap<>(variants.get(i));
				withChaos.put(GearSlot.HANDS, chaos);
				variants.add(withChaos);
			}
		}
		return variants;
	}

	private static GearPiece bestElementalAmulet(List<GearPiece> pieces, String weakElement)
	{
		GearPiece all = bestMatching(pieces, GearSlot.NECK, n -> WeaponRules.lower(n).startsWith("elemental amulet"));
		if (all != null)
		{
			return all;
		}
		if (weakElement != null)
		{
			GearPiece match = bestMatching(pieces, GearSlot.NECK,
				n -> WeaponRules.elementalAmuletBonus(n, weakElement) > 0);
			if (match != null)
			{
				return match;
			}
		}
		return bestMatching(pieces, GearSlot.NECK, WeaponRules::isElementalAmulet);
	}

	/** Whether a non-weapon piece contributes offensive stats (or belongs to) {@code style}. */
	private static boolean helpsStyle(GearPiece p, GearStyle style)
	{
		Bonuses b = p.getBonuses();
		switch (style)
		{
			case MELEE:
				return b.getStrength() > 0 || Math.max(b.getStab(), Math.max(b.getSlash(), b.getCrush())) > 0
					|| GearClassifier.classify(p.getName(), p.getSlot(), b) == GearStyle.MELEE;
			case RANGED:
				return b.getRangedStrength() > 0 || b.getRange() > 0;
			case MAGIC:
				return b.getMagicDamage() > 0 || b.getMagic() > 0 || WeaponRules.tomeElement(p.getName()) != null;
			default:
				return false;
		}
	}

	/** Best other slots for the Eclipse atlatl: maximizes melee strength bonus + ranged accuracy. */
	private static Map<GearSlot, GearPiece> bestAtlatlOthers(List<GearPiece> pieces)
	{
		Map<GearSlot, GearPiece> best = new EnumMap<>(GearSlot.class);
		Map<GearSlot, Integer> bestScore = new EnumMap<>(GearSlot.class);
		for (GearPiece p : pieces)
		{
			if (!OTHER_SLOTS.contains(p.getSlot())
				|| WeaponRules.isSlayerHelm(p.getName()) || WeaponRules.isSalve(p.getName()))
			{
				continue;
			}
			Bonuses b = p.getBonuses();
			int score = b.getStrength() * 3 + b.getRange();
			if (score <= 0)
			{
				continue;
			}
			Integer old = bestScore.get(p.getSlot());
			if (old == null || score > old || (score == old && p.getItemId() < best.get(p.getSlot()).getItemId()))
			{
				best.put(p.getSlot(), p);
				bestScore.put(p.getSlot(), score);
			}
		}
		return best;
	}

	/** What a slayer helmet, black mask or salve amulet adds for this style against this monster. */
	static final class SlayerBoost
	{
		static final SlayerBoost NONE = new SlayerBoost(null, false, 1, 1, 1, 1, 0);

		final String item;
		final boolean salve;
		final int accuracyNum;
		final int accuracyDen;
		final int damageNum;
		final int damageDen;
		/** Salve's magic damage, which is added to the magic damage bonus instead of multiplying. */
		final int magicDamagePct;

		SlayerBoost(String item, boolean salve, int accuracyNum, int accuracyDen, int damageNum, int damageDen,
			int magicDamagePct)
		{
			this.item = item;
			this.salve = salve;
			this.accuracyNum = accuracyNum;
			this.accuracyDen = accuracyDen;
			this.damageNum = damageNum;
			this.damageDen = damageDen;
			this.magicDamagePct = magicDamagePct;
		}

		boolean isHelm()
		{
			return item != null && !salve;
		}
	}

	/**
	 * "Salve amulet", "Slayer helmet", "Black mask", "Maximum ranged hit", "Maximum magic hit": the helmet or mask
	 * gives 7/6 to melee on task, and its imbued version 15% to ranged and magic. Salve amulets give 7/6 to melee
	 * against undead ((e): 20%), the imbued ones also 7/6 to ranged and 15% to magic ((ei): 20% to everything).
	 * The two don't stack: a salve that works for the style replaces the helmet's bonus.
	 */
	static SlayerBoost slayerBoost(GearStyle style, GearPiece helm, GearPiece salve, Target target)
	{
		if (salve != null && target.is("undead"))
		{
			boolean enchanted = WeaponRules.isEnchantedSalve(salve.getName());
			boolean imbued = WeaponRules.isImbued(salve.getName());
			if (style == GearStyle.MELEE)
			{
				return enchanted ? new SlayerBoost(salve.getName(), true, 6, 5, 6, 5, 0)
					: new SlayerBoost(salve.getName(), true, 7, 6, 7, 6, 0);
			}
			if (imbued && style == GearStyle.RANGED)
			{
				return enchanted ? new SlayerBoost(salve.getName(), true, 6, 5, 6, 5, 0)
					: new SlayerBoost(salve.getName(), true, 7, 6, 7, 6, 0);
			}
			if (imbued && style == GearStyle.MAGIC)
			{
				return enchanted ? new SlayerBoost(salve.getName(), true, 6, 5, 1, 1, 20)
					: new SlayerBoost(salve.getName(), true, 115, 100, 1, 1, 15);
			}
		}
		if (helm != null)
		{
			if (style == GearStyle.MELEE)
			{
				return new SlayerBoost(helm.getName(), false, 7, 6, 7, 6, 0);
			}
			if (WeaponRules.isImbued(helm.getName()))
			{
				return new SlayerBoost(helm.getName(), false, 115, 100, 115, 100, 0);
			}
		}
		return SlayerBoost.NONE;
	}

	/** The weapon's score with this head and neck in place of the usual ones (null: keep those); null if it can't hurt it. */
	private static WeaponScore score(GearStyle style, GearPiece weapon, Map<GearSlot, GearPiece> others, GearPiece head,
		GearPiece neck, OwnedGear owned, Target target, GearPiece weaponAmmo, GearPiece bestDart,
		List<StandardSpells.Spell> castableSpells, boolean usePotions, boolean usePrayer, String[] why)
	{
		Map<GearSlot, GearPiece> worn = new EnumMap<>(others);
		if (head != null)
		{
			worn.put(GearSlot.HEAD, head);
		}
		if (neck != null)
		{
			worn.put(GearSlot.NECK, neck);
		}
		if (weapon.isTwoHanded())
		{
			worn.remove(GearSlot.SHIELD);
		}
		// The atlatl gets the slayer helmet's and salve's melee bonus ("Eclipse atlatl")
		GearStyle boostStyle = style == GearStyle.RANGED && WeaponRules.isAtlatl(weapon.getName()) ? GearStyle.MELEE : style;
		SlayerBoost boost = slayerBoost(boostStyle, head, neck, target);
		if (boost.item == null && (head != null || neck != null))
		{
			// Wearing it for nothing: the usual piece is never worse
			return null;
		}
		List<String> effects = new ArrayList<>();
		if (boost.salve)
		{
			effects.add("salve");
		}
		WeaponScore score;
		switch (style)
		{
			case MELEE:
				score = melee(weapon, worn, boost, owned.getLevels(), target, usePotions, usePrayer, effects, why);
				break;
			case RANGED:
				score = ranged(weapon, worn, boost, owned, target, weaponAmmo, bestDart, usePotions, usePrayer, effects, why);
				break;
			default:
				score = magic(weapon, worn, boost, owned.getLevels(), target, castableSpells, usePotions, usePrayer, effects, why);
				break;
		}
		if (score == null)
		{
			return null;
		}
		List<String> gear = new ArrayList<>();
		for (GearSlot slot : SHOWN_ORDER)
		{
			GearPiece p = worn.get(slot);
			if (p != null)
			{
				gear.add(p.getName());
			}
		}
		Map<GearSlot, GearPiece> fullSlots = new EnumMap<>(GearSlot.class);
		fullSlots.putAll(worn);
		fullSlots.put(GearSlot.WEAPON, weapon);
		if (weaponAmmo != null)
		{
			fullSlots.put(GearSlot.AMMO, weaponAmmo);
		}
		return score.withGear(Collections.unmodifiableList(gear))
			.withSlots(Collections.unmodifiableMap(fullSlots));
	}

	private static WeaponScore melee(GearPiece weapon, Map<GearSlot, GearPiece> worn, SlayerBoost boost, Levels levels,
		Target t, boolean usePotions, boolean usePrayer, List<String> effects, String[] why)
	{
		String name = weapon.getName();
		WeaponRules.Bane vampyrebane = WeaponRules.vampyrebane(name);
		int tier = t.vampyreTier();
		if (t.is("leafy") && !WeaponRules.isLeafBladed(name))
		{
			why[0] = LEAFY;
			return null;
		}
		if (tier == 3 && vampyrebane == null)
		{
			why[0] = VAMPYRE_3;
			return null;
		}
		if (tier == 2 && vampyrebane == null && !WeaponRules.isSilver(name))
		{
			why[0] = VAMPYRE_2;
			return null;
		}

		Bonuses total = sum(worn.values(), weapon, null);
		List<WeaponRules.Bane> banes = new ArrayList<>();
		if (t.is("demon") && WeaponRules.demonbane(name) != null)
		{
			banes.add(WeaponRules.demonbane(name));
		}
		if (t.is("dragon") && WeaponRules.dragonbane(name) != null)
		{
			banes.add(WeaponRules.dragonbane(name));
		}
		if (tier > 0 && vampyrebane != null)
		{
			banes.add(vampyrebane);
		}
		else if (tier == 1 && WeaponRules.isSilver(name))
		{
			banes.add(new WeaponRules.Bane(0, WeaponRules.SILVER_TIER1_DAMAGE, false, "silver"));
		}
		boolean keris = t.is("kalphite") && WeaponRules.isKeris(name);
		boolean kerisBreaching = keris && WeaponRules.isKerisBreaching(name);
		boolean leafAxe = t.is("leafy") && WeaponRules.isLeafBladedBattleaxe(name);
		boolean wildyWeapon = t.isWilderness() && WeaponRules.isWildernessWeapon(name);
		banes.forEach(b -> addOnce(effects, b.label));
		if (wildyWeapon)
		{
			addOnce(effects, "wilderness");
		}
		if (keris)
		{
			effects.add("vs kalphites");
		}
		if (leafAxe)
		{
			effects.add("leaf-bladed");
		}

		int speed = speed(weapon);
		int attack = usePotions ? CombatMath.superCombat(levels.getAttack()) : levels.getAttack();
		int strength = usePotions ? CombatMath.superCombat(levels.getStrength()) : levels.getStrength();
		int prayAtk = usePrayer ? meleePrayerAttack(levels.getPrayer()) : PERCENT;
		int prayStr = usePrayer ? meleePrayerStrength(levels.getPrayer()) : PERCENT;
		WeaponScore best = null;
		for (String type : attackTypes(name, weapon.getBonuses()))
		{
			int bonus = "stab".equals(type) ? total.getStab() : "slash".equals(type) ? total.getSlash() : total.getCrush();
			int defBonus = "stab".equals(type) ? t.getDefStab() : "slash".equals(type) ? t.getDefSlash() : t.getDefCrush();
			long defence = CombatMath.defenceRoll(t.getDefenceLevel(), defBonus);
			// Try available stances for this weapon and attack type: Accurate (+3/0), Aggressive (0/+3), Controlled (+1/+1)
			List<int[]> stances = new ArrayList<>(3);
			stances.add(new int[]{STANCE, 0});
			if (WeaponRules.hasAggressive(name, type))
			{
				stances.add(new int[]{0, STANCE});
			}
			if (WeaponRules.hasControlled(name, type))
			{
				stances.add(new int[]{CONTROLLED_STANCE, CONTROLLED_STANCE});
			}
			for (int[] stance : stances)
			{
				int effAttack = CombatMath.effectiveLevel(attack, prayAtk, PERCENT, stance[0]);
				int effStrength = CombatMath.effectiveLevel(strength, prayStr, PERCENT, stance[1]);
				long roll = CombatMath.times(CombatMath.attackRoll(effAttack, bonus), boost.accuracyNum, boost.accuracyDen);
				int max = CombatMath.times(CombatMath.baseMaxHit(effStrength, total.getStrength()), boost.damageNum, boost.damageDen);
				for (WeaponRules.Bane b : banes)
				{
					roll = CombatMath.times(roll, PERCENT + b.accuracy, PERCENT);
					max = CombatMath.times(max, PERCENT + b.damage, PERCENT);
				}
				if (wildyWeapon)
				{
					roll = CombatMath.times(roll, 150, PERCENT);
					max = CombatMath.times(max, 150, PERCENT);
				}
				if (kerisBreaching)
				{
					roll = CombatMath.times(roll, 4, 3);
				}
				if (keris)
				{
					max = CombatMath.times(max, 4, 3);
				}
				if (leafAxe)
				{
					max = CombatMath.times(max, 1175, 1000);
				}
				if (WeaponRules.isColossalBlade(name))
				{
					max += 2 * Math.min(t.getSize(), 5);
				}
				boolean fang = WeaponRules.isFang(name);
				double hit = fang && "stab".equals(type) ? CombatMath.fangHitChance(roll, defence) : CombatMath.hitChance(roll, defence);
				int flatArmour = t.getFlatArmour();
				double average = meleeAverage(name, hit, max, t.getSize(), flatArmour);
				if (keris)
				{
					average *= 1 + 2 * KERIS_TRIPLE_CHANCE;
				}
				int shownMax = meleeDisplayedMax(name, max, flatArmour);
				double dps = CombatMath.dps(average, speed);
				if (best == null || dps > best.getDps())
				{
					best = new WeaponScore(GearStyle.MELEE, weapon.getItemId(), name, dps, shownMax, hit, speed, type,
						Collections.unmodifiableList(new ArrayList<>(effects)), boost.item, Collections.emptyList());
				}
			}
		}
		return best;
	}

	/** Average damage per attack for a melee weapon, with the multi-hit and damage-range weapons. */
	static double meleeAverage(String name, double hit, int max, int size)
	{
		return meleeAverage(name, hit, max, size, 0);
	}

	/** Average damage per attack for a melee weapon, applying {@code flatArmour} to every hitsplat. */
	static double meleeAverage(String name, double hit, int max, int size, int flatArmour)
	{
		if (WeaponRules.isScythe(name))
		{
			// One hit per tile of size, up to 3, each with half the max of the one before, each rolling accuracy
			int hits = Math.min(3, Math.max(1, size));
			double total = 0;
			int m = max;
			for (int i = 0; i < hits; i++)
			{
				total += CombatMath.averageHit(hit, m, flatArmour);
				m /= 2;
			}
			return total;
		}
		if (WeaponRules.isDualMacuahuitl(name))
		{
			// The first hit takes half (rounded down), the second the rest, and needs the first to land
			int first = max / 2;
			return CombatMath.averageHit(hit, first, flatArmour)
				+ hit * CombatMath.averageHit(hit, max - first, flatArmour);
		}
		if (WeaponRules.isTwinMelee(name))
		{
			// Twin weapons (Sulphur blades, Glacial temotli, Earthbound tecpatl, Torag's hammers): two independent hits
			int first = max / 2;
			return CombatMath.averageHit(hit, first, flatArmour) + CombatMath.averageHit(hit, max - first, flatArmour);
		}
		if (WeaponRules.isFang(name))
		{
			// Hits uniformly on [low, max - low] where low = floor(max * 0.15)
			int low = max * 15 / 100;
			int high = max - low;
			if (low == 0)
			{
				return CombatMath.averageHit(hit, high, flatArmour);
			}
			if (flatArmour == 0)
			{
				return hit * (low + high) / 2.0;
			}
			double sum = 0;
			for (int r = low; r <= high; r++)
			{
				sum += Math.max(0, r - flatArmour);
			}
			return hit * sum / (high - low + 1);
		}
		return CombatMath.averageHit(hit, max, flatArmour);
	}

	private static int meleeDisplayedMax(String name, int max, int flatArmour)
	{
		if (flatArmour == 0)
		{
			return max;
		}
		if (WeaponRules.isDualMacuahuitl(name) || WeaponRules.isTwinMelee(name))
		{
			int first = max / 2;
			return CombatMath.adjustedMaxHit(first, flatArmour) + CombatMath.adjustedMaxHit(max - first, flatArmour);
		}
		return CombatMath.adjustedMaxHit(max, flatArmour);
	}

	private static WeaponScore ranged(GearPiece weapon, Map<GearSlot, GearPiece> worn, SlayerBoost boost, OwnedGear owned,
		Target t, GearPiece precomputedAmmo, GearPiece precomputedDart, boolean usePotions, boolean usePrayer,
		List<String> effects, String[] why)
	{
		String name = weapon.getName();
		RangedAmmo.Kind kind = RangedAmmo.kind(name);
		WeaponRules.Bane vampyrebane = WeaponRules.vampyrebane(name);
		int tier = t.vampyreTier();
		if (tier == 3 && vampyrebane == null)
		{
			why[0] = VAMPYRE_3;
			return null;
		}
		GearPiece ammo = null;
		int extraStrength = 0;
		int extraAttack = 0;
		String using;
		if (kind.needsAmmo())
		{
			ammo = precomputedAmmo;
			if (ammo == null)
			{
				why[0] = t.is("leafy") ? LEAFY : tier == 2 ? VAMPYRE_2 : NO_AMMO;
				return null;
			}
			using = ammo.getName();
		}
		else if (kind == RangedAmmo.Kind.BLOWPIPE)
		{
			GearPiece dart = precomputedDart;
			extraStrength = dart != null ? dart.getBonuses().getRangedStrength() : ASSUMED_DART_STRENGTH;
			extraAttack = dart != null ? dart.getBonuses().getRange() : ASSUMED_DART_ATTACK;
			using = dart != null ? dart.getName() : "Dragon darts (assumed)";
		}
		else
		{
			using = kind == RangedAmmo.Kind.NO_AMMO ? "its own arrows" : name;
		}
		if (t.is("leafy") && (ammo == null || !RangedAmmo.isBroad(ammo.getName())))
		{
			why[0] = LEAFY;
			return null;
		}
		if (tier == 2 && vampyrebane == null && (ammo == null || !RangedAmmo.isSilver(ammo.getName())))
		{
			why[0] = VAMPYRE_2;
			return null;
		}

		Bonuses total = sum(worn.values(), weapon, ammo);
		int ranged = usePotions ? CombatMath.rangingPotion(owned.getLevels().getRanged()) : owned.getLevels().getRanged();
		int prayer = owned.getLevels().getPrayer();
		int prayAtk = usePrayer ? rangedPrayerAttack(prayer) : PERCENT;
		int prayStr = usePrayer ? rangedPrayerStrength(prayer) : PERCENT;
		// Rapid: no stance bonus, one tick faster
		int effAttack = CombatMath.effectiveLevel(ranged, prayAtk, PERCENT, 0);
		long roll = CombatMath.attackRoll(effAttack, total.getRange() + extraAttack);
		int max;
		if (WeaponRules.isAtlatl(name))
		{
			// "Eclipse atlatl": the boosted Strength level (a super combat potion) with Rigour's damage multiplier and
			// the melee strength bonus; the slayer helmet's or salve's melee bonus is picked in score()
			int strength = usePotions ? CombatMath.superCombat(owned.getLevels().getStrength())
				: owned.getLevels().getStrength();
			max = CombatMath.baseMaxHit(CombatMath.effectiveLevel(strength, prayStr, PERCENT, 0), total.getStrength());
		}
		else
		{
			int effStrength = CombatMath.effectiveLevel(ranged, prayStr, PERCENT, 0);
			max = CombatMath.baseMaxHit(effStrength, total.getRangedStrength() + extraStrength);
		}

		WeaponRules.Bane bane = null;
		if (t.is("demon") && WeaponRules.demonbane(name) != null)
		{
			bane = WeaponRules.demonbane(name);
		}
		else if (t.is("dragon") && WeaponRules.dragonbane(name) != null)
		{
			bane = WeaponRules.dragonbane(name);
		}
		else if (tier > 0 && vampyrebane != null)
		{
			bane = vampyrebane;
		}
		if (bane != null && bane.addsToSlayerHelm && boost.isHelm())
		{
			// The crossbow's and bow's bonuses add to the helmet's 15% instead of multiplying it
			roll = CombatMath.times(roll, 115 + bane.accuracy, PERCENT);
			max = CombatMath.times(max, 115 + bane.damage, PERCENT);
		}
		else
		{
			roll = CombatMath.times(roll, boost.accuracyNum, boost.accuracyDen);
			max = CombatMath.times(max, boost.damageNum, boost.damageDen);
			if (bane != null)
			{
				roll = CombatMath.times(roll, PERCENT + bane.accuracy, PERCENT);
				max = CombatMath.times(max, PERCENT + bane.damage, PERCENT);
			}
		}
		if (bane != null)
		{
			effects.add(bane.label);
		}
		if (WeaponRules.isBowfa(name))
		{
			int crystalAcc = 0;
			int crystalDmgTenths = 0;
			GearPiece h = worn.get(GearSlot.HEAD);
			GearPiece b = worn.get(GearSlot.BODY);
			GearPiece l = worn.get(GearSlot.LEGS);
			if (h != null && WeaponRules.isCrystalHelm(h.getName()))
			{
				crystalAcc += 5;
				crystalDmgTenths += 25;
			}
			if (b != null && WeaponRules.isCrystalBody(b.getName()))
			{
				crystalAcc += 15;
				crystalDmgTenths += 75;
			}
			if (l != null && WeaponRules.isCrystalLegs(l.getName()))
			{
				crystalAcc += 10;
				crystalDmgTenths += 50;
			}
			if (crystalAcc > 0)
			{
				roll = CombatMath.times(roll, PERCENT + crystalAcc, PERCENT);
				max = CombatMath.times(max, 1000 + crystalDmgTenths, 1000);
				effects.add("crystal armour");
			}
		}
		if (WeaponRules.isTwistedBow(name))
		{
			int magic = Math.max(t.getMagicLevel(), t.getMagicAttack());
			roll = (long) Math.floor(roll * CombatMath.twistedBowAccuracy(magic) / PERCENT);
			max = (int) Math.floor(max * CombatMath.twistedBowDamage(magic) / PERCENT);
		}
		if (t.isWilderness() && WeaponRules.isWildernessWeapon(name))
		{
			roll = CombatMath.times(roll, 150, PERCENT);
			max = CombatMath.times(max, 150, PERCENT);
			addOnce(effects, "wilderness");
		}
		if (tier == 1 && ammo != null && RangedAmmo.isSilver(ammo.getName()))
		{
			max = CombatMath.times(max, PERCENT + WeaponRules.SILVER_TIER1_DAMAGE, PERCENT);
			effects.add("silver");
		}
		if (t.is("leafy"))
		{
			effects.add("broad ammo");
		}

		long defence = CombatMath.defenceRoll(t.getDefenceLevel(), rangedDefence(t, kind.defence));
		double hit = CombatMath.hitChance(roll, defence);
		int flatArmour = t.getFlatArmour();
		double average = WeaponRules.isDarkBow(name)
			? 2 * CombatMath.averageHit(hit, max, flatArmour)
			: CombatMath.averageHit(hit, max, flatArmour);
		if ("kraken".equals(WeaponRules.lower(t.getName())))
		{
			// Kraken reduces ranged damage by 7/8
			average /= 8.0;
			effects.add("1/8 dmg");
		}
		int shownMax = flatArmour == 0 ? max : CombatMath.adjustedMaxHit(max, flatArmour);
		int speed = Math.max(1, speed(weapon) - 1);
		double dps = CombatMath.dps(average, speed);
		return new WeaponScore(GearStyle.RANGED, weapon.getItemId(), name, dps, shownMax, hit, speed, using,
			Collections.unmodifiableList(effects), boost.item, Collections.emptyList());
	}

	private static int rangedDefence(Target t, RangedAmmo.Defence d)
	{
		switch (d)
		{
			case LIGHT:
				return t.getDefLight();
			case HEAVY:
				return t.getDefHeavy();
			default:
				return t.getDefStandard();
		}
	}

	/** The strongest owned ammo the weapon can fire (and that can hurt this monster), or null. */
	static GearPiece bestAmmo(List<GearPiece> pieces, RangedAmmo.Kind kind, String weaponName, Target t)
	{
		GearPiece best = null;
		for (GearPiece p : pieces)
		{
			if (p.getSlot() != GearSlot.AMMO || !RangedAmmo.fits(kind, weaponName, p.getName()))
			{
				continue;
			}
			if (t.is("leafy") && !RangedAmmo.isBroad(p.getName()))
			{
				continue;
			}
			if (t.vampyreTier() == 2 && !RangedAmmo.isSilver(p.getName()))
			{
				continue;
			}
			if (best == null || betterAmmo(p, best))
			{
				best = p;
			}
		}
		return best;
	}

	private static boolean betterAmmo(GearPiece a, GearPiece b)
	{
		Bonuses x = a.getBonuses();
		Bonuses y = b.getBonuses();
		if (x.getRangedStrength() != y.getRangedStrength())
		{
			return x.getRangedStrength() > y.getRangedStrength();
		}
		if (x.getRange() != y.getRange())
		{
			return x.getRange() > y.getRange();
		}
		return a.getItemId() < b.getItemId();
	}

	private static GearPiece bestDart(List<GearPiece> pieces)
	{
		GearPiece best = null;
		for (GearPiece p : pieces)
		{
			if (p.getSlot() == GearSlot.WEAPON && RangedAmmo.isDart(p.getName()) && (best == null || betterAmmo(p, best)))
			{
				best = p;
			}
		}
		return best;
	}

	private static WeaponScore magic(GearPiece weapon, Map<GearSlot, GearPiece> worn, SlayerBoost boost, Levels levels,
		Target t, List<StandardSpells.Spell> castableSpells, boolean usePotions, boolean usePrayer, List<String> effects,
		String[] why)
	{
		String name = weapon.getName();
		int tier = t.vampyreTier();
		if (tier >= 2)
		{
			why[0] = tier == 3 ? VAMPYRE_3 : NO_MAGIC_VAMPYRE;
			return null;
		}
		int magic = usePotions ? CombatMath.magicPotion(levels.getMagic()) : levels.getMagic();
		boolean isPowered = WeaponRules.isPoweredStaff(name);
		int powered = isPowered ? WeaponRules.poweredStaffBase(name, magic) : 0;
		boolean shadow = isPowered && WeaponRules.isTumekensShadow(name);
		Bonuses total = sum(worn.values(), weapon, null);
		int magicAttack = total.getMagic() * (shadow ? SHADOW_MULTIPLIER : 1);
		double magicDamage = Math.min(100, total.getMagicDamage() * (shadow ? SHADOW_MULTIPLIER : 1));
		GearPiece shield = worn.get(GearSlot.SHIELD);
		String tomeElement = shield != null ? WeaponRules.tomeElement(shield.getName()) : null;
		GearPiece neck = worn.get(GearSlot.NECK);
		String neckName = neck != null ? neck.getName() : null;
		GearPiece hands = worn.get(GearSlot.HANDS);
		boolean chaosGauntlets = hands != null && WeaponRules.isChaosGauntlets(hands.getName());
		boolean twinflame = !isPowered && WeaponRules.isTwinflameStaff(name);
		boolean smokeStaff = !isPowered && WeaponRules.isSmokeStaff(name);
		// Of the dragonbane weapons only the wand is a magic weapon
		WeaponRules.Bane dragonbane = t.is("dragon") ? WeaponRules.dragonbane(name) : null;
		long defence = CombatMath.defenceRoll(t.getMagicLevel(), t.getDefMagic());

		List<Cast> casts = new ArrayList<>();
		if (isPowered)
		{
			if (t.is("leafy"))
			{
				why[0] = LEAFY;
				return null;
			}
			if (powered <= 0)
			{
				return null;
			}
			casts.add(new Cast("built-in spell", powered, null, speed(weapon), POWERED_STAFF_ACCURATE));
		}
		else
		{
			int spellSpeed = WeaponRules.isHarmonisedStaff(name) ? HARMONISED_SPELL_SPEED
				: twinflame ? TWINFLAME_SPELL_SPEED : SPELL_SPEED;
			if (!t.is("leafy"))
			{
				for (StandardSpells.Spell s : castableSpells)
				{
					String sName = s.getName();
					boolean bolt = sName.endsWith(" Bolt");
					boolean twinEligible = bolt || sName.endsWith(" Blast") || sName.endsWith(" Wave");
					casts.add(new Cast(sName, s.getMaxHit(), s.getElement(), spellSpeed, 0,
						false, false, true, bolt, twinEligible));
				}
				if (t.is("demon"))
				{
					StandardSpells.Spell db = StandardSpells.bestDemonbane(magic);
					if (db != null)
					{
						// Arceuus Demonbane spells are always 5 ticks (Harmonised/Twinflame only modify Standard spells)
						casts.add(new Cast(db.getName(), db.getMaxHit(), null, SPELL_SPEED, 0,
							true, false, false, false, false));
					}
				}
				StandardSpells.Spell ancient = StandardSpells.bestAncient(magic);
				if (ancient != null)
				{
					// Ancient Magicks are always 5 ticks (Harmonised/Twinflame only modify Standard spells)
					casts.add(new Cast(ancient.getName(), ancient.getMaxHit(), null, SPELL_SPEED, 0,
						false, true, false, false, false));
				}
			}
			if (WeaponRules.castsMagicDart(name))
			{
				int dart = StandardSpells.magicDart(magic, WeaponRules.isEnchantedSlayerStaff(name));
				if (dart > 0)
				{
					casts.add(new Cast("Magic Dart", dart, null, SPELL_SPEED, 0, false, false, true, false, false));
				}
			}
			if (casts.isEmpty())
			{
				why[0] = LEAFY;
				return null;
			}
		}

		int prayer = levels.getPrayer();
		int prayAcc = usePrayer ? magicPrayerAccuracy(prayer) : PERCENT;
		int prayDmgPct = usePrayer ? magicPrayerDamagePct(prayer) : 0;
		int dragonbaneDmgPct = dragonbane != null ? dragonbane.damage : 0;
		boolean wildyWeapon = t.isWilderness() && WeaponRules.isWildernessWeapon(name);
		int virtusAncientPct = 0;
		for (GearSlot slot : new GearSlot[]{GearSlot.HEAD, GearSlot.BODY, GearSlot.LEGS})
		{
			GearPiece p = worn.get(slot);
			if (p != null && WeaponRules.isVirtusPiece(p.getName()))
			{
				virtusAncientPct += 3;
			}
		}

		WeaponScore best = null;
		for (Cast cast : casts)
		{
			String spell = cast.name;
			int base = cast.baseMaxHit;
			String element = cast.element;
			int speed = cast.speed;
			int stance = cast.stance;
			int weakness = element != null && element.equals(t.getWeakElement()) ? t.getWeakPercent() : 0;
			boolean tomeBonus = element != null && element.equals(tomeElement);
			boolean demonbaneSpell = cast.demonbane;
			boolean ancientSpell = cast.ancient;
			boolean markOfDarkness = demonbaneSpell && magic >= StandardSpells.MARK_OF_DARKNESS_LEVEL;
			boolean purging = demonbaneSpell && WeaponRules.isPurgingStaff(name);
			boolean standardStaffBonus = cast.standard && (twinflame || smokeStaff);
			boolean twinHit = twinflame && cast.twinEligible;
			int elemAmulet = WeaponRules.elementalAmuletBonus(neckName, element);
			int chaosBonus = cast.bolt && chaosGauntlets ? 3 : 0;
			// "Maximum magic hit" Step 1: Chaos gauntlets (+3 on Bolt) and Elemental amulet (+2) add to base max hit
			int effectiveBase = base + elemAmulet + chaosBonus;

			int eff = CombatMath.effectiveMagicLevel(magic, prayAcc, PERCENT, stance);
			long roll = CombatMath.times(CombatMath.attackRoll(eff, magicAttack), boost.accuracyNum, boost.accuracyDen);
			if (wildyWeapon)
			{
				roll = CombatMath.times(roll, 150, PERCENT);
			}
			if (standardStaffBonus)
			{
				// "Twinflame staff", "Smoke battlestaff": +10% accuracy on Standard spellbook spells
				roll = CombatMath.times(roll, 110, PERCENT);
			}
			if (dragonbane != null)
			{
				roll = CombatMath.times(roll, PERCENT + dragonbane.accuracy, PERCENT);
			}
			if (demonbaneSpell)
			{
				// "Demonbane spells", "Mark of Darkness", "Purging staff":
				// +20% accuracy (+40% with Mark of Darkness); Purging staff doubles both (+40% / +80%).
				int accPct = (markOfDarkness ? 40 : 20) * (purging ? 2 : 1);
				roll = CombatMath.times(roll, PERCENT + accPct, PERCENT);
			}
			if (weakness > 0)
			{
				// "Elemental weakness": 1% more accuracy and damage per point
				roll = CombatMath.times(roll, PERCENT + weakness, PERCENT);
			}
			int virtusPct = ancientSpell ? virtusAncientPct : 0;
			int staffDmgPct = standardStaffBonus ? 10 : 0;
			// "Maximum magic hit" Step 2: UniqueStaffBonus (+10%), Dragon hunter wand (+40%), Virtus (+3%/piece) add before Slayer helm
			int max = (int) Math.floor(effectiveBase * (PERCENT + magicDamage + boost.magicDamagePct + prayDmgPct
				+ dragonbaneDmgPct + virtusPct + staffDmgPct) / PERCENT + 1e-9);
			if (boost.isHelm())
			{
				max = CombatMath.times(max, boost.damageNum, boost.damageDen);
			}
			if (wildyWeapon)
			{
				max = CombatMath.times(max, 150, PERCENT);
			}
			if (markOfDarkness)
			{
				// "Maximum magic hit", "Mark of Darkness", "Purging staff": +25% damage (+50% with Purging staff) after Slayer helm
				int dmgPct = purging ? 50 : 25;
				max = CombatMath.times(max, PERCENT + dmgPct, PERCENT);
			}
			if (tomeBonus)
			{
				max = CombatMath.times(max, 110, PERCENT);
			}
			max += effectiveBase * weakness / PERCENT;

			double hit = CombatMath.hitChance(roll, defence);
			double average;
			int shownMax;
			if (twinHit && max > 0)
			{
				// "Twinflame staff": second hit shares the first accuracy roll and deals floor(40% * firstHit)
				double sum = 0;
				for (int r = 0; r <= max; r++)
				{
					int d1 = r == 0 ? 1 : r;
					sum += d1 + (d1 * 2) / 5;
				}
				average = hit * (sum / (max + 1));
				shownMax = max + (max * 2) / 5;
			}
			else
			{
				average = CombatMath.averageHit(hit, max);
				shownMax = max;
			}
			double dps = CombatMath.dps(average, speed);
			if (best == null || dps > best.getDps())
			{
				List<String> fx = new ArrayList<>(effects);
				if (wildyWeapon)
				{
					addOnce(fx, "wilderness");
				}
				if (dragonbane != null)
				{
					fx.add(dragonbane.label);
				}
				if (demonbaneSpell)
				{
					if (markOfDarkness)
					{
						fx.add(purging ? "2x Mark of Darkness" : "Mark of Darkness");
					}
					else
					{
						fx.add(purging ? "2x demonbane" : "demonbane");
					}
				}
				if (twinHit)
				{
					fx.add("twinflame");
				}
				else if (standardStaffBonus)
				{
					fx.add("standard +10%");
				}
				if (elemAmulet > 0)
				{
					fx.add("elemental amulet");
				}
				if (chaosBonus > 0)
				{
					fx.add("chaos gauntlets");
				}
				if (virtusPct > 0)
				{
					fx.add("Virtus");
				}
				if (weakness > 0)
				{
					fx.add(element + " weakness");
				}
				best = new WeaponScore(GearStyle.MAGIC, weapon.getItemId(), name, dps, shownMax, hit, speed, spell,
					Collections.unmodifiableList(fx), boost.item, Collections.emptyList());
			}
		}
		return best;
	}

	private static int meleePrayerAttack(int prayer)
	{
		return prayer >= 70 ? PIETY_ATTACK_NUM : prayer >= 60 ? CHIVALRY_ATTACK_NUM : prayer >= 34 ? ULTIMATE_STRENGTH_NUM : PERCENT;
	}

	private static int meleePrayerStrength(int prayer)
	{
		return prayer >= 70 ? PIETY_STRENGTH_NUM : prayer >= 60 ? CHIVALRY_STRENGTH_NUM : prayer >= 31 ? ULTIMATE_STRENGTH_NUM : PERCENT;
	}

	private static int rangedPrayerAttack(int prayer)
	{
		return prayer >= 74 ? RIGOUR_ATTACK_NUM : prayer >= 44 ? EAGLE_EYE_NUM : PERCENT;
	}

	private static int rangedPrayerStrength(int prayer)
	{
		return prayer >= 74 ? RIGOUR_STRENGTH_NUM : prayer >= 44 ? EAGLE_EYE_NUM : PERCENT;
	}

	private static int magicPrayerAccuracy(int prayer)
	{
		return prayer >= 77 ? AUGURY_ACCURACY_NUM : prayer >= 45 ? MYSTIC_MIGHT_ACCURACY_NUM : PERCENT;
	}

	private static int magicPrayerDamagePct(int prayer)
	{
		return prayer >= 77 ? AUGURY_DAMAGE_PCT : prayer >= 45 ? MYSTIC_MIGHT_DAMAGE_PCT : 0;
	}

	/** One way a magic weapon can attack: built-in spell, standard spell, Arceuus Demonbane, Ancient Magicks, or Magic Dart. */
	private static final class Cast
	{
		final String name;
		final int baseMaxHit;
		/** For elemental weakness; null for spells that aren't elemental. */
		final String element;
		final int speed;
		final int stance;
		final boolean demonbane;
		final boolean ancient;
		final boolean standard;
		final boolean bolt;
		final boolean twinEligible;

		Cast(String name, int baseMaxHit, String element, int speed, int stance)
		{
			this(name, baseMaxHit, element, speed, stance, false, false, false, false, false);
		}

		Cast(String name, int baseMaxHit, String element, int speed, int stance, boolean demonbane, boolean ancient,
			boolean standard, boolean bolt, boolean twinEligible)
		{
			this.name = name;
			this.baseMaxHit = baseMaxHit;
			this.element = element;
			this.speed = speed;
			this.stance = stance;
			this.demonbane = demonbane;
			this.ancient = ancient;
			this.standard = standard;
			this.bolt = bolt;
			this.twinEligible = twinEligible;
		}
	}

	/**
	 * Stab, slash or crush: the types the weapon has a bonus in and a style for ({@link WeaponRules#meleeTypes}), or its
	 * best one when it has a bonus in none of them.
	 */
	static List<String> attackTypes(String name, Bonuses b)
	{
		java.util.Set<String> allowed = WeaponRules.meleeTypes(name);
		List<String> types = new ArrayList<>();
		int[] bonus = {b.getStab(), b.getSlash(), b.getCrush()};
		String[] names = {"stab", "slash", "crush"};
		for (int i = 0; i < 3; i++)
		{
			if (bonus[i] > 0 && (allowed == null || allowed.contains(names[i])))
			{
				types.add(names[i]);
			}
		}
		if (types.isEmpty())
		{
			int best = -1;
			for (int i = 0; i < 3; i++)
			{
				if ((allowed == null || allowed.contains(names[i])) && (best < 0 || bonus[i] > bonus[best]))
				{
					best = i;
				}
			}
			types.add(names[best]);
		}
		return types;
	}

	private static int speed(GearPiece weapon)
	{
		int s = weapon.getBonuses().getAttackSpeed();
		return s > 0 ? s : DEFAULT_SPEED;
	}

	private static void addOnce(List<String> list, String s)
	{
		if (!list.contains(s))
		{
			list.add(s);
		}
	}

	/** Every bonus added up: the worn pieces, the weapon and the ammo. */
	static Bonuses sum(Iterable<GearPiece> worn, GearPiece weapon, GearPiece ammo)
	{
		List<GearPiece> all = new ArrayList<>();
		worn.forEach(all::add);
		all.add(weapon);
		if (ammo != null)
		{
			all.add(ammo);
		}
		int stab = 0;
		int slash = 0;
		int crush = 0;
		int magic = 0;
		int range = 0;
		int strength = 0;
		int rangedStrength = 0;
		float magicDamage = 0;
		for (GearPiece p : all)
		{
			Bonuses b = p.getBonuses();
			stab += b.getStab();
			slash += b.getSlash();
			crush += b.getCrush();
			magic += b.getMagic();
			range += b.getRange();
			strength += b.getStrength();
			rangedStrength += b.getRangedStrength();
			magicDamage += b.getMagicDamage();
		}
		return Bonuses.builder().stab(stab).slash(slash).crush(crush).magic(magic).range(range).strength(strength)
			.rangedStrength(rangedStrength).magicDamage(magicDamage).build();
	}
}
