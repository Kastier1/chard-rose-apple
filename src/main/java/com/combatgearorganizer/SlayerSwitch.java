package com.combatgearorganizer;

import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;

/**
 * Starts and stops the Slayer side of the plugin as its setting says, always on the Swing thread (the EDT).
 *
 * <p>Starting builds the Slayer panel, and Swing components must be made and changed on the EDT. RuneLite starts and
 * stops plugins there, but it fires ConfigChanged on whichever thread changed the setting (a profile switch is not the
 * EDT), so {@link #update()} hands the work to the EDT. That also puts every start and stop on one thread, in order:
 * two quick changes can't both see "stopped" and start twice.
 *
 * <p>{@link #isStarted()} is read on the client thread every tick. The flag is volatile and set after start ran, so a
 * thread that sees it set also sees everything start set up.
 */
final class SlayerSwitch
{
	private final BooleanSupplier wanted;
	private final Runnable start;
	private final Runnable stop;
	private final Runnable changed;
	private volatile boolean started;
	/**
	 * Whether the plugin is running. An update queued on the EDT by a setting change can run after the plugin shut
	 * down; it must not start the Slayer side then, or the next start-up would find it "started" and never show it.
	 */
	private boolean active;

	/**
	 * @param wanted  whether the setting asks for the Slayer side
	 * @param start   starts it (builds its panel); run on the EDT
	 * @param stop    stops it; run on the EDT
	 * @param changed after a start or stop, on the EDT: put the new panel (or none) in the side panel
	 */
	SlayerSwitch(BooleanSupplier wanted, Runnable start, Runnable stop, Runnable changed)
	{
		this.wanted = wanted;
		this.start = start;
		this.stop = stop;
		this.changed = changed;
	}

	/** Whether the Slayer side is running. Any thread. */
	boolean isStarted()
	{
		return started;
	}

	/** The setting may have changed: start or stop to match, on the EDT. Any thread. */
	void update()
	{
		if (SwingUtilities.isEventDispatchThread())
		{
			apply();
		}
		else
		{
			SwingUtilities.invokeLater(this::apply);
		}
	}

	/** The plugin started: start the Slayer side if its setting says so. On the EDT, where RuneLite starts plugins. */
	void startUp()
	{
		active = true;
		update();
	}

	/** The plugin is shutting down: stop if running. On the EDT, where RuneLite stops plugins. */
	void shutDown()
	{
		active = false;
		if (started)
		{
			stop.run();
			started = false;
		}
	}

	private void apply()
	{
		boolean want = active && wanted.getAsBoolean();
		if (want && !started)
		{
			start.run();
			started = true;
		}
		else if (!want && started)
		{
			stop.run();
			started = false;
		}
		else
		{
			return;
		}
		changed.run();
	}
}
