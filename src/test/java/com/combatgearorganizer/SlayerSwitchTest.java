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

		// On, then the plugin shuts down: one stop
		wanted.set(true);
		slayer.update();
		drainSwing();
		SwingUtilities.invokeAndWait(slayer::shutDown);
		assertEquals(2, stops.get());
		assertFalse(slayer.isStarted());
	}
}
