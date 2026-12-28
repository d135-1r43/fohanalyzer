package com.fohanalyzer.dsp;

import java.util.Arrays;

/**
 * Tells the bands that are ringing from the ones that are merely loud. Feedback
 * is a narrow tone that stays: it stands clear of the bands around it, and it
 * neither moves nor dies away. Programme fails one of the two — a kick or a
 * snare is wide and gone at once, a melody moves on, a struck note decays.
 *
 * <p>
 * A note held steady for longer than {@link #CONFIRM_SEC} looks the same from
 * here and is reported too.
 *
 * <p>
 * Feed it the bands as analysed, before averaging and smoothing: the slow
 * release would bridge the very gaps that give a repeated note away.
 */
public final class RingDetector
{
	/** Seconds a tone has to stay before it counts as ringing. */
	public static final double CONFIRM_SEC = 2;

	/** dB a band has to stand above the median of its surroundings. */
	public static final double PROMINENCE_DB = 10;

	/** dBFS below which nothing is reported: hum and fans in a quiet room. */
	public static final double FLOOR_DB = -70;

	/** dB below its own recent level at which a tone counts as gone. */
	private static final double DROP_DB = 6;
	/** Seconds of drop tolerated, so a single odd frame ends nothing. */
	private static final double DROP_GRACE_SEC = 0.1;
	/**
	 * Seconds a tone may be buried by its surroundings while its own level
	 * holds. A snare hit does that for as long as it is in the FFT window.
	 */
	private static final double MASK_GRACE_SEC = 0.6;
	/** Time constant of the recent level a drop is measured against. */
	private static final double LEVEL_TAU = 1;

	/**
	 * The surroundings, in octaves either side: from beyond the tone's own
	 * skirt out to where the spectrum may well be a different story.
	 */
	private static final double NEAR_OCT = 1.0 / 6;
	private static final double FAR_OCT = 2.0 / 3;
	/** Bands either side to compare with when they are wider than that. */
	private static final int MIN_NEIGHBOURS = 2;

	/** dB by which a band may trail the one next to it and still be the top. */
	private static final double TOP_TOLERANCE_DB = 1;

	private double[] held = new double[0];
	private double[] missed = new double[0];
	private double[] level = new double[0];
	private float[] around = new float[0];

	/**
	 * Advance by {@code dt} seconds. A change of band count starts over.
	 */
	public void update(float[] bands, int frac, double dt)
	{
		int n = bands.length;
		if (held.length != n)
		{
			held = new double[n];
			missed = new double[n];
			level = new double[n];
			around = new float[n];
		}
		if (dt <= 0) return;

		for (int i = 0; i < n; i++)
		{
			boolean dropped = held[i] > 0 && bands[i] < level[i] - DROP_DB;
			if (!dropped && standsOut(bands, i, frac))
			{
				level[i] = held[i] > 0
					? level[i] + (bands[i] - level[i]) * (1 - Math.exp(-dt / LEVEL_TAU))
					: bands[i];
				held[i] += dt;
				missed[i] = 0;
				continue;
			}
			if (held[i] == 0) continue;

			held[i] += dt;
			missed[i] += dt;
			if (missed[i] > (dropped ? DROP_GRACE_SEC : MASK_GRACE_SEC)) forget(i);
		}
	}

	private boolean standsOut(float[] bands, int i, int frac)
	{
		float v = bands[i];
		if (v < FLOOR_DB) return false;
		if (i > 0 && bands[i - 1] > v + TOP_TOLERANCE_DB) return false;
		if (i < bands.length - 1 && bands[i + 1] > v + TOP_TOLERANCE_DB) return false;

		int near = (int)Math.floor(NEAR_OCT * frac) + 1;
		int far = Math.max(near + MIN_NEIGHBOURS - 1, (int)Math.round(FAR_OCT * frac));
		int count = 0;
		for (int d = near; d <= far; d++)
		{
			if (i - d >= 0) around[count++] = bands[i - d];
			if (i + d < bands.length) around[count++] = bands[i + d];
		}
		if (count == 0) return false;

		Arrays.sort(around, 0, count);
		return v - around[count / 2] >= PROMINENCE_DB;
	}

	private void forget(int i)
	{
		held[i] = 0;
		missed[i] = 0;
	}

	/** Whether band {@code i} is ringing now. */
	public boolean ringing(int i)
	{
		return held[i] >= CONFIRM_SEC;
	}

	/**
	 * Seconds the tone in band {@code i} has been there; 0 when there is none.
	 */
	public double heldSec(int i)
	{
		return held[i];
	}

	/** Forget every tone. */
	public void reset()
	{
		Arrays.fill(held, 0);
		Arrays.fill(missed, 0);
	}
}
