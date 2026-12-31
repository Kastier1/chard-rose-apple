package com.combatgearorganizer.dps;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What a weapon does beyond its bonuses, by item name (lower case). Each value is from the item's OSRS Wiki page;
 * the page is named next to it.
 */
final class WeaponRules
{
	private WeaponRules()
	{
	}

	/** An accuracy and damage bonus in percent, e.g. 70 and 70 for Arclight against demons. */
	static final class Bane
	{
		final int accuracy;
		final int damage;
		/** Added to the slayer helmet's bonus instead of multiplying it (dragon hunter crossbow, scorching bow). */
		final boolean addsToSlayerHelm;
		final String label;

		Bane(int accuracy, int damage, boolean addsToSlayerHelm, String label)
		{
			this.accuracy = accuracy;
			this.damage = damage;
			this.addsToSlayerHelm = addsToSlayerHelm;
			this.label = label;
		}
	}

	// "Arclight", "Emberlight": +70% accuracy and damage against demons. "Darklight", "Silverlight": +60% accuracy and
	// damage (each item's page; the "Demonbane weapons" summary only mentions damage, the item pages both).
	// "Burning claws": +5% accuracy and damage. "Scorching bow": +30% accuracy and damage, added to the slayer
	// helmet (i)'s bonus.
	private static final Bane ARCLIGHT = new Bane(70, 70, false, "demonbane");
	private static final Bane DARKLIGHT = new Bane(60, 60, false, "demonbane");
	private static final Bane BURNING_CLAWS = new Bane(5, 5, false, "demonbane");
	private static final Bane SCORCHING_BOW = new Bane(30, 30, true, "demonbane");
	// "Dragon hunter lance": +20% accuracy and damage, times the slayer helmet or salve. "Dragon hunter crossbow":
	// +30% accuracy, +25% damage, added to the slayer helmet (i)'s bonus, times a salve amulet's.
	// "Dragon hunter wand": +75% accuracy, +40% damage, times the slayer helmet (i).
	private static final Bane LANCE = new Bane(20, 20, false, "dragonbane");
	private static final Bane DH_CROSSBOW = new Bane(30, 25, true, "dragonbane");
	private static final Bane DH_WAND = new Bane(75, 40, false, "dragonbane");
	// "Vampyre (attribute)": the weapons that harm tier 3 vampyres, with their bonuses against every vampyre
	private static final Object[][] VAMPYREBANE = {
		{"blisterwood sickle", new Bane(5, 15, false, "vampyrebane")},
		{"ivandis flail", new Bane(0, 20, false, "vampyrebane")},
		{"blisterwood flail", new Bane(5, 25, false, "vampyrebane")},
		{"hallowed flail", new Bane(25, 25, false, "vampyrebane")},
		{"sunspear", new Bane(25, 50, false, "vampyrebane")},
		{"blisterwood stake", new Bane(25, 25, false, "vampyrebane")},
	};
	private static final Set<String> SLASH_ONLY = immutableSet("slash");
	private static final Set<String> CRUSH_ONLY = immutableSet("crush");
	private static final Set<String> STAB_SLASH = immutableSet("stab", "slash");
	private static final Set<String> STAB_CRUSH = immutableSet("stab", "crush");
	private static final Set<String> SLASH_CRUSH = immutableSet("slash", "crush");
	/** "Silver weaponry": weapons that harm tier 2 vampyres (and do 10% more to tier 1), but not tier 3. */
	private static final String[] SILVER = {
		"blessed axe", "rod of ivandis", "silver sickle", "emerald sickle", "enchanted emerald sickle", "ruby sickle",
		"enchanted ruby sickle", "diamond sickle", "enchanted diamond sickle", "silverlight", "darklight", "arclight",
		"emberlight", "wolfbane",
	};
	/** "Silver weaponry": silver weapons do 10% more damage to tier 1 vampyres. */
	static final int SILVER_TIER1_DAMAGE = 10;

	/** The demonbane bonus of a melee or ranged weapon, or null. */
	static Bane demonbane(String name)
	{
		String n = lower(name);
		if (n.startsWith("arclight") || n.startsWith("emberlight"))
		{
			return ARCLIGHT;
		}
		if (n.startsWith("darklight") || n.startsWith("silverlight"))
		{
			return DARKLIGHT;
		}
		if (n.startsWith("burning claws"))
		{
			return BURNING_CLAWS;
		}
		if (n.startsWith("scorching bow"))
		{
			return SCORCHING_BOW;
		}
		return null;
	}

	/** The dragonbane bonus of a weapon, or null. */
	static Bane dragonbane(String name)
	{
		String n = lower(name);
		if (n.startsWith("dragon hunter lance"))
		{
			return LANCE;
		}
		if (n.startsWith("dragon hunter crossbow"))
		{
			return DH_CROSSBOW;
		}
		if (n.startsWith("dragon hunter wand"))
		{
			return DH_WAND;
		}
		return null;
	}

	/** Bonus against vampyres of a weapon that harms tier 3 vampyres, or null. */
	static Bane vampyrebane(String name)
	{
		String n = lower(name);
		for (Object[] w : VAMPYREBANE)
		{
			if (n.startsWith((String) w[0]))
			{
				return (Bane) w[1];
			}
		}
		return null;
	}

	static boolean isSilver(String name)
	{
		return startsWithAny(lower(name), SILVER);
	}

	/** "Keris": +33.33% (4/3) damage against kalphites and scabarites, and 1 in 51 hits deal triple. */
	static boolean isKeris(String name)
	{
		return lower(name).startsWith("keris");
	}

	/** "Keris partisan of breaching": also +33.33% (4/3) accuracy against kalphites and scabarites. */
	static boolean isKerisBreaching(String name)
	{
		return lower(name).startsWith("keris partisan of breaching");
	}

	/** "Leaf-bladed weapons": the only melee weapons that harm turoth and kurask. */
	static boolean isLeafBladed(String name)
	{
		return lower(name).startsWith("leaf-bladed");
	}

	/** "Leaf-bladed battleaxe": +17.5% damage against turoth and kurask. */
	static boolean isLeafBladedBattleaxe(String name)
	{
		return lower(name).startsWith("leaf-bladed battleaxe");
	}

	/** "Osmumten's fang": rolls accuracy twice on stab, and hits between 15% and 85% of its max hit. */
	static boolean isFang(String name)
	{
		return lower(name).startsWith("osmumten's fang");
	}

	/** "Scythe of Vitur": charged scythes hit 2x2 twice and 3x3+ three times; uncharged only hits once. */
	static boolean isScythe(String name)
	{
		String n = lower(name);
		if (n.contains("(uncharged)"))
		{
			return false;
		}
		return n.startsWith("scythe of vitur") || n.startsWith("holy scythe of vitur")
			|| n.startsWith("sanguine scythe of vitur");
	}

	/** "Dual macuahuitl": splits its max hit over two hits; the second only lands if the first did. */
	static boolean isDualMacuahuitl(String name)
	{
		return lower(name).startsWith("dual macuahuitl");
	}

	/**
	 * "Multi-hit weapons": twin melee weapons that roll two independent hitsplats splitting the combined max hit
	 * (floor(max/2) and ceil(max/2)), doubling the effect of flat armour.
	 */
	static boolean isTwinMelee(String name)
	{
		String n = lower(name);
		return n.startsWith("sulphur blades") || n.startsWith("glacial temotli")
			|| n.startsWith("earthbound tecpatl") || n.startsWith("torag's hammers");
	}

	/**
	 * Charged Wilderness weapons (+50% accuracy and damage against NPCs in the Wilderness, multiplicative with Slayer
	 * helmet / Salve amulet). Uncharged versions ("(u)", "(au)") do not receive the bonus.
	 */
	static boolean isWildernessWeapon(String name)
	{
		String n = lower(name);
		if (n.endsWith("(u)") || n.endsWith("(au)"))
		{
			return false;
		}
		return n.startsWith("viggora's chainmace") || n.startsWith("ursine chainmace")
			|| n.startsWith("craw's bow") || n.startsWith("webweaver bow")
			|| n.startsWith("thammaron's sceptre") || n.startsWith("accursed sceptre");
	}

	/** "Virtus robes": each piece gives an extra +3% magic damage specifically to Ancient Magicks. */
	static boolean isVirtusPiece(String name)
	{
		String n = lower(name);
		return n.startsWith("virtus mask") || n.startsWith("virtus robe top") || n.startsWith("virtus robe bottom");
	}

	/** "Colossal blade": +2 max hit per tile of the monster's size, up to 5 tiles. */
	static boolean isColossalBlade(String name)
	{
		return lower(name).startsWith("colossal blade");
	}

	/** "Eclipse atlatl": its max hit comes from Strength and melee strength bonus, its accuracy from Ranged. */
	static boolean isAtlatl(String name)
	{
		return lower(name).startsWith("eclipse atlatl");
	}

	static boolean isTwistedBow(String name)
	{
		return lower(name).startsWith("twisted bow");
	}

	static boolean isDarkBow(String name)
	{
		return lower(name).startsWith("dark bow");
	}

	static boolean isBowfa(String name)
	{
		return lower(name).startsWith("bow of faerdhinen");
	}

	/** "Crystal armour": per-piece bonus for Bow of faerdhinen (helm +5%/+2.5%, body +15%/+7.5%, legs +10%/+5%). */
	static boolean isCrystalHelm(String name)
	{
		return lower(name).startsWith("crystal helm") && !lower(name).contains("(inactive)");
	}

	static boolean isCrystalBody(String name)
	{
		return lower(name).startsWith("crystal body") && !lower(name).contains("(inactive)");
	}

	static boolean isCrystalLegs(String name)
	{
		return lower(name).startsWith("crystal legs") && !lower(name).contains("(inactive)");
	}

	/** Matching element for Tome of fire/water/earth (+10% damage to that element's standard spells), or null. */
	static String tomeElement(String name)
	{
		String n = lower(name);
		if (n.contains("(empty)"))
		{
			return null;
		}
		if (n.startsWith("tome of fire"))
		{
			return "fire";
		}
		if (n.startsWith("tome of water"))
		{
			return "water";
		}
		if (n.startsWith("tome of earth"))
		{
			return "earth";
		}
		return null;
	}

	static boolean isMirrorShield(String name)
	{
		String n = lower(name);
		return n.startsWith("mirror shield") || n.startsWith("v's shield");
	}

	static boolean isWyvernShield(String name)
	{
		String n = lower(name);
		return n.startsWith("elemental shield") || n.startsWith("mind shield")
			|| n.startsWith("dragonfire shield") || n.startsWith("dragonfire ward")
			|| n.startsWith("ancient wyvern shield");
	}

	static boolean isWitchwoodIcon(String name)
	{
		return lower(name).startsWith("witchwood icon");
	}

	/** Whether this weapon is a powered staff (casts only its built-in spell, never Standard spellbook). */
	static boolean isPoweredStaff(String name)
	{
		String n = lower(name);
		if (n.endsWith("(a)") || n.endsWith("(au)"))
		{
			return false;
		}
		return n.startsWith("tumeken's shadow")
			|| n.startsWith("sanguinesti staff") || n.startsWith("holy sanguinesti staff")
			|| n.startsWith("trident of the swamp") || n.startsWith("uncharged toxic trident")
			|| n.startsWith("trident of the seas") || n.startsWith("uncharged trident")
			|| n.startsWith("accursed sceptre") || n.startsWith("eye of ayak")
			|| n.startsWith("thammaron's sceptre") || n.startsWith("warped sceptre");
	}

	static boolean isTumekensShadow(String name)
	{
		return lower(name).startsWith("tumeken's shadow");
	}

	/** "Harmonised nightmare staff": standard spells take 4 ticks instead of 5. */
	static boolean isHarmonisedStaff(String name)
	{
		return lower(name).startsWith("harmonised nightmare staff");
	}

	/**
	 * "Twinflame staff": 6-tick cast speed, +10% accuracy and damage on Standard spellbook spells, and fires a second
	 * hit for floor(40% of the first hit) on Bolt, Blast and Wave spells.
	 */
	static boolean isTwinflameStaff(String name)
	{
		return lower(name).startsWith("twinflame staff");
	}

	/** "Smoke battlestaff" / "Mystic smoke staff": +10% accuracy and damage on Standard spellbook spells. */
	static boolean isSmokeStaff(String name)
	{
		String n = lower(name);
		return n.startsWith("smoke battlestaff") || n.startsWith("mystic smoke staff");
	}

	/** "Chaos gauntlets": +3 base max hit on Bolt spells (added before magic damage and elemental weakness). */
	static boolean isChaosGauntlets(String name)
	{
		return lower(name).startsWith("chaos gauntlets");
	}

	/**
	 * "Elemental amulet" (+2 base max hit to all Standard elemental spells) and single-element amulets ("Amulet of
	 * air/water/earth/fire", +2 to matching element). Added before magic damage and elemental weakness.
	 */
	static int elementalAmuletBonus(String name, String element)
	{
		if (element == null)
		{
			return 0;
		}
		String n = lower(name);
		if (n.startsWith("elemental amulet") || n.startsWith("amulet of " + element))
		{
			return 2;
		}
		return 0;
	}

	/** Whether this neck item is an Elemental amulet or one of the four single-element amulets. */
	static boolean isElementalAmulet(String name)
	{
		String n = lower(name);
		return n.startsWith("elemental amulet") || n.startsWith("amulet of air")
			|| n.startsWith("amulet of water") || n.startsWith("amulet of earth") || n.startsWith("amulet of fire");
	}

	/** "Purging staff": doubles Arceuus Demonbane accuracy (+20%/+40% -> +40%/+80%) and Mark of Darkness damage (+25% -> +50%). */
	static boolean isPurgingStaff(String name)
	{
		return lower(name).startsWith("purging staff");
	}

	/** "Magic Dart": the staves that can cast it. */
	static boolean castsMagicDart(String name)
	{
		return startsWithAny(lower(name), new String[]{"slayer's staff", "staff of the dead", "toxic staff of the dead",
			"staff of light", "staff of balance"});
	}

	/** "Magic Dart": cast from a Slayer's staff (e) on a task monster it hits harder. */
	static boolean isEnchantedSlayerStaff(String name)
	{
		return lower(name).startsWith("slayer's staff (e)");
	}

	/**
	 * The base max hit of a powered staff's built-in spell at this (visible) Magic level, from the wiki's "Maximum
	 * magic hit" table of magic-scaling sources; 0 when it isn't a powered staff. Autocast versions ("(a)") cast
	 * spellbook spells instead.
	 */
	static int poweredStaffBase(String name, int magic)
	{
		String n = lower(name);
		if (n.endsWith("(a)") || n.endsWith("(au)"))
		{
			return 0;
		}
		if (n.startsWith("tumeken's shadow"))
		{
			return magic / 3 + 1;
		}
		if (n.startsWith("sanguinesti staff") || n.startsWith("holy sanguinesti staff"))
		{
			return magic / 3;
		}
		if (n.startsWith("trident of the swamp") || n.startsWith("uncharged toxic trident"))
		{
			return magic / 3 - 2;
		}
		if (n.startsWith("trident of the seas") || n.startsWith("uncharged trident"))
		{
			return magic / 3 - 5;
		}
		if (n.startsWith("accursed sceptre") || n.startsWith("eye of ayak"))
		{
			return magic / 3 - 6;
		}
		if (n.startsWith("thammaron's sceptre"))
		{
			return magic / 3 - 8;
		}
		if (n.startsWith("warped sceptre"))
		{
			return (8 * magic + 96) / 37;
		}
		return 0;
	}

	/**
	 * The melee attack types the weapon's category has a style for ("Weapons/Categories" and "Combat Options"), for the
	 * categories where a bonus shows in a type the weapon can't attack with: scythes and 2h swords have no stab, axes no
	 * stab, flails and hammers only crush, whips only slash, halberds no crush, pickaxes no slash. Null when any type with a bonus will do.
	 */
	static Set<String> meleeTypes(String name)
	{
		String n = lower(name);
		if (n.contains("whip") || n.contains("abyssal tentacle"))
		{
			return SLASH_ONLY;
		}
		if (n.startsWith("verac's flail"))
		{
			return STAB_CRUSH;
		}
		if (n.contains("flail") || n.contains("hammer") || n.contains("maul") || n.contains("bludgeon"))
		{
			return CRUSH_ONLY;
		}
		if (n.contains("halberd"))
		{
			return STAB_SLASH;
		}
		if (n.contains("pickaxe"))
		{
			return STAB_CRUSH;
		}
		if (n.contains("scythe") || n.contains("godsword") || n.contains("2h sword") || n.startsWith("colossal blade")
			|| n.startsWith("saradomin sword") || n.contains("axe"))
		{
			return SLASH_CRUSH;
		}
		return null;
	}

	/**
	 * Whether this weapon has an Aggressive (+3 str) stance on {@code type}. Whips, spears/hastas, and stab on
	 * Dragon hunter lance / Dual macuahuitl only offer Accurate (+3 atk) or Controlled (+1/+1).
	 */
	static boolean hasAggressive(String name, String type)
	{
		String n = lower(name);
		if (n.contains("whip") || n.contains("abyssal tentacle") || n.contains("spear") || n.contains("hasta"))
		{
			return false;
		}
		if ("stab".equals(type) && (n.startsWith("dragon hunter lance") || n.startsWith("dual macuahuitl")))
		{
			return false;
		}
		return true;
	}

	/** Whether this weapon has a Controlled (+1 atk / +1 str) stance on {@code type}. */
	static boolean hasControlled(String name, String type)
	{
		String n = lower(name);
		if (n.contains("whip") || n.contains("abyssal tentacle") || n.contains("spear") || n.contains("hasta"))
		{
			return true;
		}
		return "stab".equals(type) && n.startsWith("dual macuahuitl");
	}

	private static Set<String> immutableSet(String... types)
	{
		return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(types)));
	}

	static boolean isSlayerHelm(String name)
	{
		String n = lower(name);
		return n.contains("slayer helmet") || n.startsWith("black mask");
	}

	static boolean isSalve(String name)
	{
		return lower(name).startsWith("salve amulet");
	}

	/** "(i)" and "(ei)" versions also work for ranged and magic. */
	static boolean isImbued(String name)
	{
		String n = lower(name);
		return n.contains("(i)") || n.contains("(ei)");
	}

	/** Salve amulet (e) and (ei) give 20% instead of 16.67%. */
	static boolean isEnchantedSalve(String name)
	{
		String n = lower(name);
		return n.contains("(e)") || n.contains("(ei)");
	}

	static String lower(String name)
	{
		return name == null ? "" : name.toLowerCase(Locale.ROOT).trim();
	}

	static boolean startsWithAny(String n, String[] prefixes)
	{
		for (String p : prefixes)
		{
			if (n.startsWith(p))
			{
				return true;
			}
		}
		return false;
	}
}
