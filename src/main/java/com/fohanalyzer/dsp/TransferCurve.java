package com.fohanalyzer.dsp;

import java.util.Arrays;

/**
 * The transfer curve, mic minus solo, calmed for display. The raw per-band
 * difference of two live spectra flickers by several dB from frame to frame, so
 * it is smoothed twice: across frequency, over a Gaussian a sixth of an octave
 * wide, and over time, with a time constant long enough to read the shape of
 * the room and short enough that an EQ move still shows within a second.
 *
 * <p>
 * The solo trim is left out: it is a constant offset, so the caller subtracts
 * it at draw time and a trim change shows at once instead of easing in.
 */
public final class TransferCurve
{
	/** Seconds for the curve to cover about 63 % of a step. */
	public static final double TAU = 0.7;

	/** Width (sigma) of the smoothing across frequency, in octaves. */
	public static final double SIGMA_OCT = 1.0 / 6;

	private double[] smoothed = new double[0];
	private double[] spectral = new double[0];
	private boolean primed = false;

	/**
	 * Advances the curve by {@code dt} seconds towards {@code mic − solo}. The
	 * first call after a change of band count takes the target as is.
	 */
	public void update(float[] mic, float[] solo, double[] centers, double dt)
	{
		int n = centers.length;
		if (smoothed.length != n)
		{
			smoothed = new double[n];
			spectral = new double[n];
			primed = false;
		}

		smoothAcross(mic, solo, centers);

		if (!primed)
		{
			System.arraycopy(spectral, 0, smoothed, 0, n);
			primed = true;
			return;
		}

		double k = dt > 0 ? 1 - Math.exp(-dt / TAU) : 0;
		for (int i = 0; i < n; i++)
			smoothed[i] += (spectral[i] - smoothed[i]) * k;
	}

	private void smoothAcross(float[] mic, float[] solo, double[] centers)
	{
		int n = centers.length;
		double reach = 3 * SIGMA_OCT;

		for (int i = 0; i < n; i++)
		{
			double li = Math.log(centers[i]) / Math.log(2);
			double sum = 0;
			double wSum = 0;

			for (int j = i; j >= 0; j--)
			{
				double d = li - Math.log(centers[j]) / Math.log(2);
				if (d > reach) break;
				double w = Math.exp(-0.5 * (d / SIGMA_OCT) * (d / SIGMA_OCT));
				sum += w * (mic[j] - solo[j]);
				wSum += w;
			}
			for (int j = i + 1; j < n; j++)
			{
				double d = Math.log(centers[j]) / Math.log(2) - li;
				if (d > reach) break;
				double w = Math.exp(-0.5 * (d / SIGMA_OCT) * (d / SIGMA_OCT));
				sum += w * (mic[j] - solo[j]);
				wSum += w;
			}
			spectral[i] = sum / wSum;
		}
	}

	/** The smoothed mic − solo per band, untrimmed; empty before any update. */
	public double[] values()
	{
		return smoothed;
	}

	/** Forgets the history, so the next update starts fresh. */
	public void reset()
	{
		Arrays.fill(smoothed, 0);
		primed = false;
	}
}
