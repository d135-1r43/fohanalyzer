package com.fohanalyzer.dsp;

import com.fohanalyzer.engine.Engine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.function.DoubleFunction;

import static org.junit.jupiter.api.Assertions.*;

/** What counts as ringing, and what programme gets away with. */
class RingDetectorTest
{
	static final int FRAC = 12;
	static final int N = Engine.bandCenters(FRAC).length;
	static final int TONE = 60;
	static final double DT = 0.022;

	final RingDetector det = new RingDetector();

	static float[] tone(int band, float db)
	{
		float[] a = new float[N];
		Arrays.fill(a, -50);
		a[band] = db;
		return a;
	}

	void run(double seconds, DoubleFunction<float[]> bandsAt)
	{
		for (double t = 0; t < seconds; t += DT)
			det.update(bandsAt.apply(t), FRAC, DT);
	}

	boolean anyRinging()
	{
		for (int i = 0; i < N; i++)
			if (det.ringing(i)) return true;
		return false;
	}

	@Test
	void aSteadyNarrowToneRingsOnceConfirmed()
	{
		run(RingDetector.CONFIRM_SEC - 0.2, t -> tone(TONE, -30));
		assertFalse(anyRinging());

		run(0.4, t -> tone(TONE, -30));
		assertTrue(det.ringing(TONE));
		assertFalse(det.ringing(TONE - 1));
		assertFalse(det.ringing(TONE + 1));
		assertEquals(RingDetector.CONFIRM_SEC + 0.2, det.heldSec(TONE), 0.1);
	}

	@Test
	void aGrowingToneRings()
	{
		run(2.5, t -> tone(TONE, (float)(-38 + 10 * t)));
		assertTrue(det.ringing(TONE));
	}

	@Test
	void theRingEndsSoonAfterItIsNotchedOut()
	{
		run(3, t -> tone(TONE, -25));
		assertTrue(det.ringing(TONE));

		run(0.3, t -> tone(TONE, -37));
		assertFalse(det.ringing(TONE));
	}

	@Test
	void aSnareOverTheToneDoesNotInterruptIt()
	{
		run(3, t -> {
			float[] a = tone(TONE, -30);
			if (t % 1 < 0.35)
			{
				for (int i = 0; i < N; i++)
					a[i] = Math.max(a[i], -32);
			}
			return a;
		});
		assertTrue(det.ringing(TONE));
	}

	@Test
	void aRepeatedNoteIsNotARing()
	{
		run(6, t -> tone(TONE, t % 0.5 < 0.3 ? -30 : -50));
		assertFalse(anyRinging());
	}

	@Test
	void aMelodyIsNotARing()
	{
		run(6, t -> tone(TONE + 2 * ((int)(t / 0.8) % 4), -30));
		assertFalse(anyRinging());
	}

	@Test
	void aWideHumpIsNotARing()
	{
		float[] hump = tone(TONE, -30);
		for (int i = TONE - 8; i <= TONE + 8; i++)
			hump[i] = -30;
		run(4, t -> hump);
		assertFalse(anyRinging());
	}

	@Test
	void aToneInAQuietRoomIsNotARing()
	{
		float[] quiet = new float[N];
		Arrays.fill(quiet, -95);
		quiet[TONE] = (float)RingDetector.FLOOR_DB - 1;
		run(4, t -> quiet);
		assertFalse(anyRinging());
	}

	@Test
	void resetForgetsTheRing()
	{
		run(3, t -> tone(TONE, -30));
		det.reset();
		assertFalse(anyRinging());
	}

	@ParameterizedTest
	@ValueSource(ints = { 1, 3, 6, 12, 24 })
	void theSimulatedShowNeverRings(int frac)
	{
		double[] centers = Engine.bandCenters(frac);
		for (double t = 0; t < 60; t += DT)
		{
			det.update(Engine.sample(centers, t).mic(), frac, DT);
			for (int i = 0; i < centers.length; i++)
				assertFalse(det.ringing(i), centers[i] + " Hz at " + t + " s");
		}
	}
}
