package com.fohanalyzer.dsp;

import com.fohanalyzer.engine.Engine;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

/** Smoothing of mic − solo across frequency and over time. */
class TransferCurveTest
{
	static final double[] centers = Engine.bandCenters(24);
	static final int n = centers.length;

	static float[] fill(float v)
	{
		float[] a = new float[n];
		Arrays.fill(a, v);
		return a;
	}

	@Test
	void firstUpdateTakesTheDifferenceAsIs()
	{
		TransferCurve tf = new TransferCurve();
		tf.update(fill(-50), fill(-56), centers, 0.016);

		for (double v : tf.values())
			assertEquals(6, v, 1e-9);
	}

	@Test
	void followsAStepWithTheTimeConstant()
	{
		TransferCurve tf = new TransferCurve();
		tf.update(fill(-50), fill(-50), centers, 0.016);
		tf.update(fill(-40), fill(-50), centers, TransferCurve.TAU);

		assertEquals(10 * (1 - Math.exp(-1)), tf.values()[n / 2], 1e-9);
	}

	@Test
	void spreadsASingleBandSpikeOverItsNeighbours()
	{
		float[] mic = fill(-50);
		mic[n / 2] = -38;
		TransferCurve tf = new TransferCurve();
		tf.update(mic, fill(-50), centers, 0.016);

		double[] v = tf.values();
		assertTrue(v[n / 2] < 6, "the spike is flattened");
		assertTrue(v[n / 2 + 1] > 0.5, "and shared with the next band");
		assertEquals(0, v[0], 1e-9, "but not reaching far away");
	}

	@Test
	void restartsWhenTheBandCountChanges()
	{
		TransferCurve tf = new TransferCurve();
		tf.update(fill(-50), fill(-50), centers, 0.016);

		double[] fewer = Engine.bandCenters(3);
		float[] mic = new float[fewer.length];
		float[] solo = new float[fewer.length];
		Arrays.fill(mic, -40);
		Arrays.fill(solo, -50);
		tf.update(mic, solo, fewer, 0.016);

		assertEquals(fewer.length, tf.values().length);
		assertEquals(10, tf.values()[0], 1e-9);
	}
}
