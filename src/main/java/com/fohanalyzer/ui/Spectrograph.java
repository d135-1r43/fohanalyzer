package com.fohanalyzer.ui;

import com.fohanalyzer.dsp.RingDetector;
import com.fohanalyzer.dsp.SpectrogramBuffer;
import javafx.geometry.Rectangle2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * The spectrograph: per-band display levels over time, newest at the top,
 * brightness is level. Where the mic is ringing, a glowing red trace runs over
 * it, back to where the ring began and whichever source is shown.
 *
 * <p>
 * Rows come from the levels the RTA already computed — no second FFT — and are
 * recorded whatever the view, so switching to the spectrograph shows the past
 * straight away. Drawing is one image, one row of pixels per row of history, a
 * few pixels per band, scaled onto the plot. Levels are interpolated between
 * bands before they are coloured, so the map reads as a surface, not as tiles.
 * The image mirrors the buffer's ring: a tick writes only the new rows, and the
 * scroll is the two blits either side of the head, rather than thousands of
 * rectangles filled every frame. It is only repainted whole when the source or
 * the colour range changes, or the history was cleared.
 */
final class Spectrograph
{
	/**
	 * Rows across the whole history. At 10 s this is about one per frame; at 60
	 * s one every 200 ms, still finer than the plot is tall.
	 */
	static final int ROWS = 300;

	/** dB either side of zero the transfer (mic − solo) is mapped across. */
	static final double DIFF_RANGE = 24;

	private static final int LUT_SIZE = 256;
	private static final int[] LUT = buildLut();

	/** Pixels per band across the image. */
	private static final int OVERSAMPLE = 6;

	/** Half the width of the glow around a ring, in pixels on screen. */
	private static final double GLOW = 13;

	private final SpectrogramBuffer buffer = new SpectrogramBuffer(ROWS);

	private final RingDetector rings = new RingDetector();

	private double pending = 0;

	private WritableImage image;
	private int[] rowPixels;
	private double[] rowLevels;
	private long drawnWritten = -1;
	private int drawnGeneration = -1;
	private int drawnSource = -1;
	private double drawnFloor = Double.NaN;
	private double drawnCeiling = Double.NaN;

	/**
	 * Darkest to brightest: the plot background, through navy and blue to cyan
	 * and an icy white. Cool throughout, so the red of a ring is the only warm
	 * thing on the map.
	 */
	private static int[] buildLut()
	{
		double[][] stops = {
			{ 0, 8, 11, 17 },
			{ 0.35, 15, 27, 62 },
			{ 0.6, 24, 72, 142 },
			{ 0.8, 40, 150, 205 },
			{ 0.93, 140, 220, 240 },
			{ 1, 240, 252, 255 } };
		int[] lut = new int[LUT_SIZE];
		for (int i = 0; i < LUT_SIZE; i++)
		{
			double t = i / (double)(LUT_SIZE - 1);
			int k = 1;
			while (k < stops.length - 1 && t > stops[k][0])
				k++;
			double[] a = stops[k - 1];
			double[] b = stops[k];
			double u = (t - a[0]) / (b[0] - a[0]);
			int r = (int)Math.round(a[1] + (b[1] - a[1]) * u);
			int g = (int)Math.round(a[2] + (b[2] - a[2]) * u);
			int bl = (int)Math.round(a[3] + (b[3] - a[3]) * u);
			lut[i] = 0xff000000 | r << 16 | g << 8 | bl;
		}
		return lut;
	}

	/** The colour at {@code t} in 0…1 along the map, for the rail's key. */
	static Color color(double t)
	{
		int argb = LUT[(int)Math.round(Math.clamp(t, 0, 1) * (LUT_SIZE - 1))];
		return Color.rgb(argb >> 16 & 0xff, argb >> 8 & 0xff, argb & 0xff);
	}

	/**
	 * Record the current levels, as many rows as {@code dt} seconds are worth
	 * at the history's row interval. A stall longer than the whole history
	 * writes at most one history's worth.
	 *
	 * @param rawMic
	 *            the mic bands before averaging and smoothing, to find rings in
	 */
	void record(int frac, float[] rawMic, float[] mic, float[] solo, int historySec, double dt)
	{
		if (buffer.configure(frac, mic.length, historySec))
		{
			pending = 0;
			rings.reset();
		}
		rings.update(rawMic, frac, dt);

		double rowSec = historySec / (double)ROWS;
		pending += Math.max(0, dt);
		int rows = 0;
		while (pending >= rowSec && rows < ROWS)
		{
			pending -= rowSec;
			buffer.push(mic, solo);
			rows++;
		}
		if (rows == ROWS) pending = 0;
		if (rows > 0) markRings(rows, rowSec);
	}

	/**
	 * Mark the rings in the {@code fresh} rows just pushed. One only now
	 * confirmed is marked back to its start, so its whole trace shows.
	 */
	private void markRings(int fresh, double rowSec)
	{
		for (int i = 0; i < buffer.bands(); i++)
		{
			if (!rings.ringing(i)) continue;

			boolean known = buffer.size() > fresh && buffer.ringing(fresh)[i];
			int rows = known ? fresh : Math.max(fresh, (int)Math.ceil(rings.heldSec(i) / rowSec));
			buffer.markRinging(i, rows);
		}
	}

	/**
	 * Draw the history from {@code y} down {@code h} pixels, each band placed
	 * on the plot's frequency axis. The caller clips to the plot.
	 */
	void draw(GraphicsContext g, double y, double h, double plotW, double[] centers, int frac,
		int source, double floor, double ceiling)
	{
		int bands = buffer.bands();
		if (bands != centers.length || bands < 1) return;
		update(source, floor, ceiling);

		// Each band spans its own fractional octave, centre ± half a step.
		double half = Math.pow(2, 1.0 / (2 * frac));
		double x0 = Draw.fX(centers[0] / half, plotW);
		double x1 = Draw.fX(centers[bands - 1] * half, plotW);
		double rowH = h / ROWS;
		int head = buffer.head();
		int upper = ROWS - head;

		double imageW = image.getWidth();
		g.setImageSmoothing(true);
		g.drawImage(image, 0, head, imageW, upper, x0, y, x1 - x0, upper * rowH);
		if (head > 0) g.drawImage(image, 0, 0, imageW, head, x0, y + upper * rowH, x1 - x0, head * rowH);
	}

	/**
	 * One ring as it is drawn: over which rows, and around which frequency. A
	 * tone on the edge of two bands is found in both, and is still one ring.
	 */
	private static final class Trace
	{
		int newest;
		int oldest;
		int lastBand;
		double logSum;
		int bandCount;

		double freq()
		{
			return Math.exp(logSum / bandCount);
		}
	}

	/** The rings in the history, low to high. */
	private List<Trace> traces(double[] centers)
	{
		List<Trace> out = new ArrayList<>();
		for (int i = 0; i < buffer.bands(); i++)
		{
			int age = 0;
			while (age < buffer.size())
			{
				if (!buffer.ringing(age)[i])
				{
					age++;
					continue;
				}

				int newest = age;
				while (age < buffer.size() && buffer.ringing(age)[i])
					age++;
				addRun(out, i, newest, age - 1, Math.log(centers[i]));
			}
		}
		return out;
	}

	private static void addRun(List<Trace> traces, int band, int newest, int oldest, double logFreq)
	{
		Trace into = null;
		for (Trace t : traces)
		{
			boolean overlaps = newest <= t.oldest && oldest >= t.newest;
			if (overlaps && band - t.lastBand <= 1) into = t;
		}
		if (into == null)
		{
			into = new Trace();
			into.newest = newest;
			into.oldest = oldest;
			traces.add(into);
		}

		into.newest = Math.min(into.newest, newest);
		into.oldest = Math.max(into.oldest, oldest);
		into.lastBand = band;
		into.logSum += logFreq;
		into.bandCount++;
	}

	/**
	 * Draw the rings over the history: a bright core in a soft glow, tagged
	 * with its frequency. One still ringing burns brighter than one that is
	 * over.
	 */
	void drawRings(GraphicsContext g, double y, double h, double plotW, double[] centers)
	{
		if (buffer.bands() != centers.length) return;
		double rowH = h / ROWS;
		List<Trace> traces = traces(centers);

		for (Trace t : traces)
		{
			double x = Draw.fX(t.freq(), plotW);
			double top = y + t.newest * rowH;
			double bottom = y + (t.oldest + 1) * rowH;
			Draw.drawRingTrace(g, x, top, bottom, GLOW, t.newest == 0);
		}

		// Tags last, over every trace, and only where there is room for one.
		List<Rectangle2D> placed = new ArrayList<>();
		for (Trace t : traces)
		{
			Rectangle2D box = Draw.ringTagBox(t.freq(), y + t.newest * rowH, y, h, plotW);
			if (placed.stream().anyMatch(box::intersects)) continue;
			placed.add(box);
			Draw.drawRingTag(g, t.freq(), box, t.newest == 0);
		}
	}

	/** Bring the image up to date: the new rows, or all of it when stale. */
	private void update(int source, double floor, double ceiling)
	{
		int bands = buffer.bands();
		int width = bands * OVERSAMPLE;
		boolean whole = image == null || (int)image.getWidth() != width
			|| drawnGeneration != buffer.generation()
			|| source != drawnSource || floor != drawnFloor || ceiling != drawnCeiling
			|| buffer.written() - drawnWritten >= ROWS;

		if (image == null || (int)image.getWidth() != width)
		{
			image = new WritableImage(width, ROWS);
			rowPixels = new int[width];
			rowLevels = new double[bands];
		}

		PixelWriter pw = image.getPixelWriter();
		int fresh = whole ? ROWS : (int)(buffer.written() - drawnWritten);
		for (int age = 0; age < fresh; age++)
		{
			if (age < buffer.size())
			{
				fillRow(buffer.mic(age), buffer.solo(age), source, floor, ceiling);
				pw.setPixels(0, buffer.slot(age), width, 1, PixelFormat.getIntArgbInstance(), rowPixels, 0, width);
			}
			else
			{
				// Older than anything recorded: the slot of a row yet to come.
				java.util.Arrays.fill(rowPixels, LUT[0]);
				int slot = Math.floorMod(buffer.head() + age, ROWS);
				pw.setPixels(0, slot, width, 1, PixelFormat.getIntArgbInstance(), rowPixels, 0, width);
			}
		}

		drawnWritten = buffer.written();
		drawnGeneration = buffer.generation();
		drawnSource = source;
		drawnFloor = floor;
		drawnCeiling = ceiling;
	}

	private void fillRow(float[] mic, float[] solo, int source, double floor, double ceiling)
	{
		// A range drawn inverted or empty has no meaning; keep at least a dB.
		double span = Math.max(1, ceiling - floor);
		for (int i = 0; i < rowLevels.length; i++)
		{
			rowLevels[i] = switch (source)
			{
				case AppState.SPECTRO_SOLO -> (solo[i] - floor) / span;
				case AppState.SPECTRO_DIFF -> (mic[i] - solo[i] + DIFF_RANGE) / (2 * DIFF_RANGE);
				default -> (mic[i] - floor) / span;
			};
		}

		for (int px = 0; px < rowPixels.length; px++)
		{
			// Position in bands: a band's level sits at its middle.
			double pos = (px + 0.5) / OVERSAMPLE - 0.5;
			int i = (int)Math.floor(pos);
			double t = cubic(level(i - 1), level(i), level(i + 1), level(i + 2), pos - i);
			rowPixels[px] = LUT[(int)(Math.clamp(t, 0, 1) * (LUT_SIZE - 1))];
		}
	}

	/** The row's level in band {@code i}, the end ones repeated outwards. */
	private double level(int i)
	{
		return rowLevels[Math.clamp(i, 0, rowLevels.length - 1)];
	}

	/**
	 * Catmull-Rom between {@code b} and {@code c}: smooth, and through both.
	 */
	private static double cubic(double a, double b, double c, double d, double u)
	{
		return b + 0.5 * u * (c - a + u * (2 * a - 5 * b + 4 * c - d + u * (3 * (b - c) + d - a)));
	}
}
