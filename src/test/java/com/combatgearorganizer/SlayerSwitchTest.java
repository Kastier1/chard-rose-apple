package com.combatgearorganizer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.Test;

/**
 * Deep review: a profile switch fires ConfigChanged off the Swing thread, and the plugin built the Slayer panel right
 * there, with an unsynchronised started flag. SlayerSwitch moves every start and stop to the Swing thread.
 */
public class SlayerSwitchTest
{
	private final AtomicBoolean wanted = new AtomicBoolean(true);
	private final AtomicInteger starts = new AtomicInteger();
	private final AtomicInteger stops = new AtomicInteger();
	private final List<String> offSwing = Collections.synchronizedList(new ArrayList<>());
	private final List<String> calls = Collections.synchronizedList(new ArrayList<>());

	private final SlayerSwitch slayer = new SlayerSwitch(wanted::get,
		() -> record("start", starts), () -> record("stop", stops), () -> record("changed", null));

	private void record(String what, AtomicInteger count)
	{
		if (!SwingUtilities.isEventDispatchThread())
		{
			offSwing.add(what);
		}
		calls.add(what);
		if (count != null)
		{
			count.incrementAndGet();
		}
	}

	private static void drainSwing() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
	}

	/** The plugin starts (on the EDT, as RuneLite does) with the Slayer setting off; then the setting turns on. */
	@org.junit.Before
	public void pluginRunning() throws Exception
	{
		wanted.set(false);
		SwingUtilities.invokeAndWait(slayer::startUp);
		wanted.set(true);
	}

	@Test
	public void aChangeOffTheSwingThreadStartsOnIt() throws Exception
	{
		Thread profileSwitch = new Thread(slayer::update);
		profileSwitch.start();
		profileSwitch.join();
		drainSwing();
		assertEquals(1, starts.get());
		assertTrue(slayer.isStarted());
		assertEquals(Collections.emptyList(), offSwing);
		assertEquals(java.util.Arrays.asList("start", "changed"), calls);
	}

	@Test
	public void manyChangesAtOnceStartOnce() throws Exception
	{
		int threads = 8;
		CountDownLatch go = new CountDownLatch(1);
		List<Thread> all = new ArrayList<>();
		for (int i = 0; i < threads; i++)
		{
			Thread t = new Thread(() ->
			{
				try
				{
					go.await();
				}
				catch (InterruptedException e)
				{
					return;
				}
				slayer.update();
			});
			t.start();
			all.add(t);
		}
		go.countDown();
		for (Thread t : all)
		{
			t.join();
		}
		drainSwing();
		assertEquals(1, starts.get());
		assertEquals(Collections.emptyList(), offSwing);
	}

	@Test
	public void turningItOffStopsOnTheSwingThreadAndShutDownStopsOnce() throws Exception
	{
		slayer.update();
		drainSwing();
		wanted.set(false);
		Thread change = new Thread(slayer::update);
		change.start();
		change.join();
		drainSwing();
		assertEquals(1, stops.get());
		assertFalse(slayer.isStarted());

		// Off already: an unchanged setting does nothing, and shutting down doesn't stop again
		slayer.update();
		drainSwing();
		SwingUtilities.invokeAndWait(slayer::shutDown);
		assertEquals(1, stops.get());
		assertEquals(Collections.emptyList(), offSwing);

		// The plugin starts again with the setting on: it starts; then the plugin shuts down: one stop
		wanted.set(true);
		SwingUtilities.invokeAndWait(slayer::startUp);
		assertEquals(2, starts.get());
		SwingUtilities.invokeAndWait(slayer::shutDown);
		assertEquals(2, stops.get());
		assertFalse(slayer.isStarted());
	}

	/**
	 * Review: a setting change off the EDT queues an update; if the plugin shuts down before it runs, it must not start
	 * the Slayer side on a stopped plugin, and the next start-up must start it and show its panel.
	 */
	@Test
	public void anUpdateQueuedBeforeShutDownDoesNothingAfterIt() throws Exception
	{
		CountDownLatch holding = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		// Hold the EDT, as a long task would, so what comes next queues up in a known order
		SwingUtilities.invokeLater(() ->
		{
			holding.countDown();
			try
			{
				release.await();
			}
			catch (InterruptedException e)
			{
				Thread.currentThread().interrupt();
			}
		});
		holding.await();
		SwingUtilities.invokeLater(slayer::shutDown); // RuneLite stops the plugin...
		Thread change = new Thread(slayer::update); // ...and a profile switch's setting change arrives just after
		change.start();
		change.join();
		release.countDown();
		drainSwing();
		assertFalse(slayer.isStarted());
		assertEquals(0, starts.get());

		// Starting the plugin again starts the Slayer side and shows its panel
		SwingUtilities.invokeAndWait(slayer::startUp);
		assertTrue(slayer.isStarted());
		assertEquals(1, starts.get());
		assertEquals(java.util.Arrays.asList("start", "changed"), calls);
		assertEquals(Collections.emptyList(), offSwing);
	}
}
