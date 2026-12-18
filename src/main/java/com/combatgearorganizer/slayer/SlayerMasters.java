package com.combatgearorganizer.slayer;

/**
 * Slayer master ids as stored in the SLAYER_MASTER varbit.
 */
public final class SlayerMasters
{
	public static final int TURAEL = 1;
	public static final int MAZCHNA = 2;
	public static final int VANNAKA = 3;
	public static final int CHAELDAR = 4;
	public static final int DURADEL = 5;
	public static final int NIEVE = 6;
	public static final int KRYSTILIA = 7;
	public static final int KONAR = 8;
	public static final int SPRIA = 9;
	public static final int MORTIMER = 10;

	private SlayerMasters()
	{
	}

	/** The master's id for a name such as "konar", "steve", "kuradal", or "aya" (any case); 0 if unknown. */
	public static int idForName(String name)
	{
		if (name == null)
		{
			return 0;
		}
		String n = name.trim().toLowerCase(java.util.Locale.ROOT);
		if (n.equals("aya"))
		{
			return TURAEL;
		}
		if (n.equals("kuradal"))
		{
			return DURADEL;
		}
		if (n.equals("steve"))
		{
			return NIEVE;
		}
		if (n.equals("konar quo maten"))
		{
			return KONAR;
		}
		for (int id = 1; id <= 10; id++)
		{
			String master = name(id);
			if (master != null && master.equalsIgnoreCase(n))
			{
				return id;
			}
		}
		return 0;
	}

	public static String name(int id)
	{
		switch (id)
		{
			case 1:
				return "Turael";
			case 2:
				return "Mazchna";
			case 3:
				return "Vannaka";
			case 4:
				return "Chaeldar";
			case 5:
				return "Duradel";
			case 6:
				return "Nieve";
			case KRYSTILIA:
				return "Krystilia";
			case KONAR:
				return "Konar";
			case 9:
				return "Spria";
			case 10:
				return "Mortimer";
			default:
				return null;
		}
	}
}
