package com.fohanalyzer.ui;

import com.fohanalyzer.engine.Engine;
import com.fohanalyzer.engine.Zone;
import com.fohanalyzer.ui.controls.Trim;
import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;

import java.util.ArrayList;
import java.util.List;

/**
 * Canvas drawing routines against a JavaFX {@link GraphicsContext}. The plot
 * padding and the dB/frequency mappings are defined here.
 */
public final class Draw
{
	public static final double DB_TOP = -6;
	public static final double DB_BOT = -90;

	public static final double PAD_L = 50;
	public static final double PAD_R = 16;
	/** Room above the plot, for the frequency labels repeated there. */
	public static final double PAD_T = 26;
	public static final double PAD_B = 50;

	private static final double[] FREQ_MAJ_F = { 20, 50, 100, 200, 500, 1000, 2000, 5000, 10000, 20000 };
	private static final String[] FREQ_MAJ_L = { "20", "50", "100", "200", "500", "1k", "2k", "5k", "10k", "20k" };
	private static final Font RING_FONT = Fonts.mono(FontWeight.SEMI_BOLD, 11);
	private static final Color TF_LINE = Color.web("#b794f6");
	/**
	 * Gap between the plot's bottom edge and the piano, below the Hz labels.
	 */
	public static final double PIANO_GAP = 24;
	/** Height of the piano keys. */
	public static final double PIANO_H = 18;
	/** Room the piano takes from the plot: the keys, their labels, a gap. */
	public static final double PIANO_SPACE = PIANO_H + 18;
	/** MIDI notes of a grand piano's lowest and highest keys, A0 and C8. */
	static final int PIANO_LO = 21;
	static final int PIANO_HI = 108;
	private static final double[] FREQ_MIN = { 30, 40, 70, 300, 400, 700, 3000, 4000, 7000, 15000 };

	private Draw()
	{
	}

	public static double dbY(double v, double plotH)
	{
		return PAD_T + (DB_TOP - v) / (DB_TOP - DB_BOT) * plotH;
	}

	public static double fX(double f, double plotW)
	{
		return PAD_L + Engine.freqNorm(f) * plotW;
	}

	/**
	 * A dot with a soft halo. The halo is two translucent rings rather than a
	 * DropShadow: an effect on a canvas op is rendered through an offscreen
	 * pass of its own, every frame.
	 */
	private static void dot(GraphicsContext g, double x, double y, Color c)
	{
		g.setFill(c.deriveColor(0, 1, 1, 0.15));
		g.fillOval(x - 7, y - 7, 14, 14);
		g.setFill(c.deriveColor(0, 1, 1, 0.3));
		g.fillOval(x - 5, y - 5, 10, 10);
		g.setFill(c);
		g.fillOval(x - 3, y - 3, 6, 6);
	}

	private static void roundRect(GraphicsContext g, double x, double y, double w, double h, double r)
	{
		// GraphicsContext fillRoundRect/strokeRoundRect take arc width/height
		// (= 2r). Callers invoke fill/stroke directly; this helper just
		// centralises the radius.
		g.fillRoundRect(x, y, w, h, r * 2, r * 2);
	}

	/**
	 * Pins a label box's left edge inside the plot: {@code preferred} clamped
	 * to {@code [lo, hi]}, where {@code hi} is the rightmost edge that still
	 * leaves room for the box.
	 *
	 * <p>
	 * A label wider than the space between the axes inverts the two bounds, and
	 * {@link Math#clamp} rejects that with {@link IllegalArgumentException} — a
	 * per-frame throw in the render loop if the window is ever dragged that
	 * narrow. The left margin wins in that case, so the box starts at the axis
	 * and overflows to the right rather than being pushed off it.
	 */
	private static double pinLabel(double preferred, double lo, double hi)
	{
		return hi <= lo ? lo : Math.clamp(preferred, lo, hi);
	}

	public static void drawBackground(GraphicsContext g, double width, double height)
	{
		g.setFill(new LinearGradient(0, 0, 0, height, false, CycleMethod.NO_CYCLE,
			new Stop(0, Color.web("#0b1019")), new Stop(1, Color.web("#080b11"))));
		g.fillRect(0, 0, width, height);
	}

	public static void drawGrid(GraphicsContext g, double width, double plotW, double plotH)
	{
		drawDbGrid(g, width, plotH);
		drawFreqGrid(g, plotW, PAD_T, plotH);
		drawFreqLabels(g, plotW, PAD_T + plotH);
	}

	/**
	 * The dB lines and their labels on the left axis, over the RTA's height.
	 */
	public static void drawDbGrid(GraphicsContext g, double width, double plotH)
	{
		g.setLineWidth(1);
		g.setFont(Fonts.mono(11));
		g.setTextAlign(TextAlignment.RIGHT);
		g.setTextBaseline(VPos.CENTER);
		for (double db = DB_TOP; db >= DB_BOT; db -= 12)
		{
			double y = Math.round(dbY(db, plotH)) + 0.5;
			g.setStroke(Color.rgb(255, 255, 255, 0.05));
			g.strokeLine(PAD_L, y, width - PAD_R, y);
			g.setFill(Color.web("#4d5a6a"));
			g.fillText(fmtInt(db), PAD_L - 8, y);
		}
	}

	/** The frequency lines, from {@code top} down {@code h}. */
	public static void drawFreqGrid(GraphicsContext g, double plotW, double top, double h)
	{
		g.setLineWidth(1);
		g.setStroke(Color.rgb(255, 255, 255, 0.035));
		for (double fr : FREQ_MIN)
		{
			double x = Math.round(fX(fr, plotW)) + 0.5;
			g.strokeLine(x, top, x, top + h);
		}
		g.setStroke(Color.rgb(255, 255, 255, 0.08));
		for (double fr : FREQ_MAJ_F)
		{
			double x = Math.round(fX(fr, plotW)) + 0.5;
			g.strokeLine(x, top, x, top + h);
		}
	}

	/** The frequency labels, under the plot's bottom edge at {@code bottom}. */
	public static void drawFreqLabels(GraphicsContext g, double plotW, double bottom)
	{
		g.setFont(Fonts.mono(11));
		g.setTextAlign(TextAlignment.CENTER);
		g.setTextBaseline(VPos.TOP);
		g.setFill(Color.web("#6d7d8e"));
		for (int i = 0; i < FREQ_MAJ_F.length; i++)
		{
			double x = Math.round(fX(FREQ_MAJ_F[i], plotW)) + 0.5;
			g.fillText(FREQ_MAJ_L[i], x, bottom + 8);
		}
	}

	/** The frequency labels again, over the plot's top edge at {@code top}. */
	public static void drawFreqLabelsTop(GraphicsContext g, double plotW, double top)
	{
		g.setFont(Fonts.mono(11));
		g.setTextAlign(TextAlignment.CENTER);
		g.setTextBaseline(VPos.BOTTOM);
		g.setFill(Color.web("#6d7d8e"));
		for (int i = 0; i < FREQ_MAJ_F.length; i++)
		{
			double x = Math.round(fX(FREQ_MAJ_F[i], plotW)) + 0.5;
			g.fillText(FREQ_MAJ_L[i], x, top - 6);
		}
	}

	/**
	 * The spectrograph's time axis: {@code now} at the top, then every third
	 * (or, at 10 s, every half) of the history, with faint lines across.
	 */
	public static void drawTimeAxis(GraphicsContext g, double width, double top, double h, int historySec)
	{
		int divisions = historySec <= 10 ? 2 : 3;
		g.setLineWidth(1);
		g.setFont(Fonts.mono(11));
		g.setTextAlign(TextAlignment.RIGHT);
		for (int k = 0; k <= divisions; k++)
		{
			double y = Math.round(top + h * k / divisions) + 0.5;
			if (k > 0 && k < divisions)
			{
				g.setStroke(Color.rgb(255, 255, 255, 0.06));
				g.strokeLine(PAD_L, y, width - PAD_R, y);
			}
			// The end labels sit inside the band so they line up with its
			// edges.
			g.setTextBaseline(k == 0 ? VPos.TOP : k == divisions ? VPos.BOTTOM : VPos.CENTER);
			g.setFill(Color.web("#4d5a6a"));
			String label = k == 0 ? "now" : "−" + historySec * k / divisions + "s";
			g.fillText(label, PAD_L - 8, y);
		}
	}

	private static String fmtInt(double v)
	{
		return Long.toString(Math.round(v));
	}

	/** Per-band x positions and bar widths. */
	public record BarLayout(double[] xs, double[] barW)
	{
	}

	public static BarLayout computeBarLayout(double[] centers, double plotW)
	{
		int n = centers.length;
		double[] xs = new double[n];
		for (int i = 0; i < n; i++)
			xs[i] = fX(centers[i], plotW);
		double[] barW = new double[n];
		for (int i = 0; i < n; i++)
		{
			double left = i > 0 ? xs[i] - xs[i - 1] : xs[1] - xs[0];
			double right = i < n - 1 ? xs[i + 1] - xs[i] : xs[n - 1] - xs[n - 2];
			barW[i] = Math.min(left, right);
		}
		return new BarLayout(xs, barW);
	}

	/**
	 * One trace as bars under a single plot-high gradient.
	 *
	 * <p>
	 * Kept deliberately cheap for the GPU: plain {@code fillRect}s, which stay
	 * on the GPU, with one gradient per trace rather than one per bar, and no
	 * blend mode. An additive blend on a canvas costs an offscreen pass per
	 * bar, hundreds a frame at fine resolutions, which is what made the window
	 * lag. Batching the bars into one path is no better: a path is rasterised
	 * on the CPU.
	 */
	public static void drawBars(GraphicsContext g, float[] arr, double[] xs, double[] barW,
		double plotH, double baseY, int r, int gc, int b,
		double aTop, double aBot)
	{
		int n = arr.length;
		g.setFill(new LinearGradient(0, PAD_T, 0, baseY, false, CycleMethod.NO_CYCLE,
			new Stop(0, Color.rgb(r, gc, b, aTop)),
			new Stop(1, Color.rgb(r, gc, b, aBot))));
		for (int i = 0; i < n; i++)
		{
			double w = Math.max(1.5, barW[i] * 0.82);
			double y = dbY(arr[i], plotH);
			g.fillRect(xs[i] - w / 2, y, w, baseY - y);
		}

		g.setFill(Color.rgb(r, gc, b));
		for (int i = 0; i < n; i++)
		{
			double w = Math.max(1.5, barW[i] * 0.82);
			double y = dbY(arr[i], plotH);
			g.fillRect(xs[i] - w / 2, y - 1, w, 2.5);
		}
	}

	public static void drawHoldTicks(GraphicsContext g, float[] arr, double[] xs, double[] barW,
		double plotH, Color color)
	{
		g.setFill(color);
		for (int i = 0; i < arr.length; i++)
		{
			double w = Math.max(1.5, barW[i] * 0.82);
			g.fillRect(xs[i] - w / 2, dbY(arr[i], plotH) - 1, w, 2);
		}
	}

	/** Captured reference snapshot for the A/B ghost overlay. */
	public record Reference(double[] centers, float[] mic, float[] solo, String time)
	{
	}

	public static void drawReference(GraphicsContext g, Reference R, double plotW, double plotH,
		boolean micOn, boolean soloOn)
	{
		if (micOn) ghost(g, R.centers(), R.mic(), plotW, plotH, Color.rgb(120, 222, 242, 0.6));
		if (soloOn) ghost(g, R.centers(), R.solo(), plotW, plotH, Color.rgb(247, 200, 120, 0.6));
	}

	private static void ghost(GraphicsContext g, double[] centers, float[] vals,
		double plotW, double plotH, Color color)
	{
		g.setLineWidth(1.5);
		g.setStroke(color);
		g.setLineDashes(5, 4);
		g.beginPath();
		for (int i = 0; i < centers.length; i++)
		{
			double x = fX(centers[i], plotW);
			double y = dbY(vals[i], plotH);
			if (i == 0) g.moveTo(x, y);
			else
				g.lineTo(x, y);
		}
		g.stroke();
		g.setLineDashes(null);
	}

	/**
	 * How much of the transfer curve to show at {@code f}: nothing at the edges
	 * of the plot, where a measurement mic no longer measures, rising to full
	 * between 50 Hz and 12 kHz.
	 */
	static double transferEdgeFade(double f)
	{
		double lo = smoothstep(Math.log(20), Math.log(50), Math.log(f));
		double hi = 1 - smoothstep(Math.log(12000), Math.log(20000), Math.log(f));
		return lo * hi;
	}

	/**
	 * How strongly a transfer of {@code db} is highlighted: hardly where mic
	 * and solo agree, fully from 6 dB apart.
	 */
	static double transferEmphasis(double db)
	{
		return smoothstep(1, 6, Math.abs(db));
	}

	private static double smoothstep(double a, double b, double x)
	{
		double t = Math.clamp((x - a) / (b - a), 0.0, 1.0);
		return t * t * (3 - 2 * t);
	}

	/**
	 * The transfer curve, {@code tf − trim} per band. Its alpha follows the
	 * frequency along a horizontal gradient: faded out at the plot's edges, and
	 * faint where the curve sits on 0 dB, so only the deviations stand out.
	 */
	public static void drawTransferCurve(GraphicsContext g, double[] centers, double[] tf, double trim,
		double width, double plotW, double plotH)
	{
		int n = centers.length;
		if (tf.length != n || n < 2) return;

		double tfRange = 24;
		double midY = PAD_T + plotH / 2;
		double half = (plotH / 2) * 0.8;

		g.setStroke(Color.rgb(183, 148, 246, 0.16));
		g.setLineWidth(1);
		g.setLineDashes(6, 6);
		g.strokeLine(PAD_L, midY, width - PAD_R, midY);
		g.setLineDashes(null);

		double x0 = fX(centers[0], plotW);
		double x1 = fX(centers[n - 1], plotW);
		double span = x1 - x0;
		double[] xs = new double[n];
		double[] ys = new double[n];
		List<Stop> line = new ArrayList<>(n);
		List<Stop> glow = new ArrayList<>(n);
		List<Stop> fill = new ArrayList<>(n);

		for (int i = 0; i < n; i++)
		{
			double d = tf[i] - trim;
			xs[i] = fX(centers[i], plotW);
			ys[i] = midY - Math.clamp(d, -tfRange, tfRange) / tfRange * half;

			double edge = transferEdgeFade(centers[i]);
			double emph = transferEmphasis(d);
			double pos = Math.clamp((xs[i] - x0) / span, 0.0, 1.0);
			line.add(new Stop(pos, TF_LINE.deriveColor(0, 1, 1, edge * (0.22 + 0.68 * emph))));
			glow.add(new Stop(pos, TF_LINE.deriveColor(0, 1, 1, edge * 0.14 * emph)));
			fill.add(new Stop(pos, TF_LINE.deriveColor(0, 1, 1, edge * 0.12 * emph)));
		}

		// The area between the curve and 0 dB, so a deviation reads as a
		// region rather than just a line.
		g.beginPath();
		g.moveTo(xs[0], midY);
		for (int i = 0; i < n; i++)
			g.lineTo(xs[i], ys[i]);
		g.lineTo(xs[n - 1], midY);
		g.closePath();
		g.setFill(new LinearGradient(x0, 0, x1, 0, false, CycleMethod.NO_CYCLE, fill));
		g.fill();

		g.beginPath();
		g.moveTo(xs[0], ys[0]);
		for (int i = 1; i < n; i++)
			g.lineTo(xs[i], ys[i]);

		// The glow is a wider translucent stroke under the line, not a
		// DropShadow, which renders through an offscreen pass every frame.
		g.setStroke(new LinearGradient(x0, 0, x1, 0, false, CycleMethod.NO_CYCLE, glow));
		g.setLineWidth(6);
		g.stroke();
		g.setStroke(new LinearGradient(x0, 0, x1, 0, false, CycleMethod.NO_CYCLE, line));
		g.setLineWidth(1.6);
		g.stroke();
	}

	public static void drawTransferLabels(GraphicsContext g, double width, double plotW, double plotH)
	{
		double tfRange = 24;
		double midY = PAD_T + plotH / 2;
		double half = (plotH / 2) * 0.8;

		g.setFont(Fonts.mono(10));
		g.setTextAlign(TextAlignment.RIGHT);
		g.setTextBaseline(VPos.CENTER);

		int[] ds = { 24, 12, 0, -12, -24 };
		String[] ls = { "+24", "+12", "0", "−12", "−24" };

		for (int i = 0; i < ds.length; i++)
		{
			double y = midY - ds[i] / tfRange * half;
			g.setFill(Color.rgb(183, 148, 246, 0.7));
			g.fillText(ls[i], width - PAD_R - 6, y);
		}

		g.setTextAlign(TextAlignment.LEFT);
		g.setFill(Color.rgb(183, 148, 246, 0.9));
		g.setFont(Fonts.mono(FontWeight.SEMI_BOLD, 9));
		g.fillText("TRANSFER · MIC − SOLO  (dB)", PAD_L + 8, PAD_T + 11);
	}

	private record Peak(int i, double v, double prom, double f)
	{
	}

	public static void drawPeakMarkers(GraphicsContext g, float[] src, double[] centers,
		double plotW, double plotH, double width, Color col)
	{
		int n = src.length;
		List<Peak> peaks = new ArrayList<>();
		for (int i = 2; i < n - 2; i++)
		{
			if (src[i] > src[i - 1] && src[i] >= src[i + 1]
				&& src[i] > src[i - 2] && src[i] > src[i + 2])
			{
				double local = (src[i - 2] + src[i + 2]) / 2;
				double prom = src[i] - local;
				if (prom > 3.5) peaks.add(new Peak(i, src[i], prom, centers[i]));
			}
		}
		peaks.sort((a, b) -> Double.compare(b.v, a.v));
		Font labelFont = Fonts.mono(FontWeight.SEMI_BOLD, 11);
		for (int k = 0; k < Math.min(3, peaks.size()); k++)
		{
			Peak pk = peaks.get(k);
			double x = fX(pk.f, plotW);
			double y = dbY(pk.v, plotH);
			g.setFill(Color.web("#e9fb9b"));
			g.fillOval(x - 3.5, y - 3.5, 7, 7);
			g.setStroke(col);
			g.setLineWidth(1.5);
			g.strokeOval(x - 3.5, y - 3.5, 7, 7);
			String fl = pk.f >= 1000
				? String.format(java.util.Locale.US, "%." + (pk.f >= 10000 ? 0 : 1) + "f", pk.f / 1000) + "k"
				: Long.toString(Math.round(pk.f));
			String label = fl + " · " + Engine.noteName(pk.f);
			g.setFont(labelFont);
			double tw = Fonts.width(labelFont, label);
			double bx = x - tw / 2 - 6;
			bx = pinLabel(bx, PAD_L + 2, width - PAD_R - tw - 12);
			double by = Math.max(PAD_T + 2, y - 26);
			g.setFill(Color.rgb(8, 11, 17, 0.9));
			roundRect(g, bx, by, tw + 12, 17, 4);
			g.setStroke(Color.rgb(233, 251, 155, 0.5));
			g.setLineWidth(1);
			g.strokeRoundRect(bx, by, tw + 12, 17, 8, 8);
			g.setFill(Color.web("#e9fb9b"));
			g.setTextAlign(TextAlignment.LEFT);
			g.setTextBaseline(VPos.CENTER);
			g.fillText(label, bx + 6, by + 9);
		}
	}

	/**
	 * A ring's trace down the spectrograph. The glow is a gradient across a
	 * capsule, not an effect, for the reason given at {@link #dot}.
	 */
	static void drawRingTrace(GraphicsContext g, double x, double top, double bottom, double glow, boolean live)
	{
		double strength = live ? 1 : 0.6;
		Color red = Color.web("#ff3b4e");
		g.setFill(new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
			new Stop(0, red.deriveColor(0, 1, 1, 0)),
			new Stop(0.3, red.deriveColor(0, 1, 1, 0.16 * strength)),
			new Stop(0.5, red.deriveColor(0, 1, 1, 0.75 * strength)),
			new Stop(0.7, red.deriveColor(0, 1, 1, 0.16 * strength)),
			new Stop(1, red.deriveColor(0, 1, 1, 0))));
		roundRect(g, x - glow, top, glow * 2, bottom - top, glow);

		g.setFill(live ? red : red.deriveColor(0, 1, 1, 0.85));
		roundRect(g, x - 1.75, top, 3.5, bottom - top, 1.75);
		if (!live) return;

		g.setFill(Color.web("#ffe3e5"));
		roundRect(g, x - 0.6, top, 1.2, bottom - top, 0.6);
	}

	/**
	 * Where a ring's tag goes: right of the trace's newest end, or left of it
	 * at the plot's edge.
	 */
	static Rectangle2D ringTagBox(double freq, double traceTop, double top, double h, double plotW)
	{
		double x = fX(freq, plotW);
		double w = Fonts.width(RING_FONT, ringLabel(freq)) + 14;
		double bx = x + 9 + w > PAD_L + plotW - 2 ? x - 9 - w : x + 9;
		double by = pinLabel(traceTop + 5, top + 5, top + h - 23);
		return new Rectangle2D(bx, by, w, 18);
	}

	/** The tag: solid while it rings, outlined once it is over. */
	static void drawRingTag(GraphicsContext g, double freq, Rectangle2D box, boolean live)
	{
		double bx = box.getMinX();
		double by = box.getMinY();
		g.setFill(live ? Color.web("#ff3b4e") : Color.rgb(8, 11, 17, 0.82));
		roundRect(g, bx, by, box.getWidth(), box.getHeight(), 9);
		if (!live)
		{
			g.setStroke(Color.rgb(255, 91, 96, 0.6));
			g.setLineWidth(1);
			g.strokeRoundRect(bx, by, box.getWidth(), box.getHeight(), 18, 18);
		}

		g.setFont(RING_FONT);
		g.setFill(live ? Color.web("#180405") : Color.web("#ff9a9f"));
		g.setTextAlign(TextAlignment.LEFT);
		g.setTextBaseline(VPos.CENTER);
		g.fillText(ringLabel(freq), bx + 7, by + 9.5);
	}

	/** One decimal at most: the band centre is no more precise than that. */
	private static String ringLabel(double freq)
	{
		return Engine.fmtShort(freq) + " · " + Engine.noteName(freq);
	}

	public static void drawLocateLine(GraphicsContext g, double locateFreq, double width,
		double plotW, double plotH)
	{
		double x = fX(locateFreq, plotW);
		if (x < PAD_L || x > width - PAD_R) return;
		g.setStroke(Color.rgb(255, 91, 96, 0.85));
		g.setLineWidth(1.5);
		g.setLineDashes(4, 3);
		g.strokeLine(x, PAD_T, x, PAD_T + plotH);
		g.setLineDashes(null);
		String lab = locateFreq >= 1000
			? String.format(java.util.Locale.US, "%." + (locateFreq >= 10000 ? 1 : 2) + "f", locateFreq / 1000) + "k"
			: Long.toString(Math.round(locateFreq));
		Font f = Fonts.mono(FontWeight.SEMI_BOLD, 11);
		g.setFont(f);
		double tw = Fonts.width(f, lab);
		double bx = x - tw / 2 - 6;
		bx = pinLabel(bx, PAD_L, width - PAD_R - tw - 12);
		g.setFill(Color.rgb(255, 91, 96, 0.94));
		roundRect(g, bx, PAD_T + 2, tw + 12, 17, 4);
		g.setFill(Color.web("#180405"));
		g.setTextAlign(TextAlignment.LEFT);
		g.setTextBaseline(VPos.CENTER);
		g.fillText(lab, bx + 6, PAD_T + 11);
	}

	/** Mouse position relative to the canvas, with an inside flag. */
	public record Mouse(double x, double y, boolean inside)
	{
	}

	private record Line(String t, Color c)
	{
	}

	public static void drawHoverTooltip(GraphicsContext g, Mouse mouse, double[] centers, double[] xs,
		float[] dispMic, float[] dispSolo, double soloTrim, double width, double plotW,
		double plotH, boolean micOn, boolean soloOn)
	{
		double mx = mouse.x();
		double my = mouse.y();

		if (mx <= PAD_L || mx >= width - PAD_R || my <= PAD_T || my >= PAD_T + plotH) return;
		int n = centers.length;
		double f = Engine.normFreq(Math.clamp((mx - PAD_L) / plotW, 0, 1));
		int idx = 0;
		double best = 1e9;
		for (int i = 0; i < n; i++)
		{
			double d = Math.abs(centers[i] - f);
			if (d < best)
			{
				best = d;
				idx = i;
			}
		}
		double cx = xs[idx];
		g.setStroke(Color.rgb(255, 255, 255, 0.22));
		g.setLineWidth(1);
		g.strokeLine(cx, PAD_T, cx, PAD_T + plotH);
		double micV = dispMic[idx];
		double soloV = dispSolo[idx];
		if (micOn) dot(g, cx, dbY(micV, plotH), Color.web("#22d3ee"));
		if (soloOn) dot(g, cx, dbY(soloV, plotH), Color.web("#f5a524"));
		String fl = centers[idx] >= 1000
			? String.format(java.util.Locale.US, "%." + (centers[idx] >= 10000 ? 1 : 2) + "f", centers[idx] / 1000) + " kHz"
			: Math.round(centers[idx]) + " Hz";
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(fl + "  " + Engine.noteName(centers[idx]), Color.web("#e7eef6")));
		if (micOn) lines.add(new Line("MIC  " + fmt1(micV) + " dB", Color.web("#22d3ee")));
		// An offset trace must not be read as the level the bus is at.
		String trim = soloTrim != 0 ? "  (trim " + Trim.fmtDb(soloTrim) + ")" : "";
		if (soloOn) lines.add(new Line("SOLO " + fmt1(soloV) + " dB" + trim, Color.web("#f5a524")));
		if (micOn && soloOn)
		{
			double d = micV - soloV;
			lines.add(new Line("Δ    " + (d >= 0 ? "+" : "") + fmt1(d) + " dB", Color.web("#a3e635")));
		}
		Font font = Fonts.mono(11);
		g.setFont(font);
		double bw = 0;
		for (Line l : lines)
			bw = Math.max(bw, Fonts.width(font, l.t()));
		bw += 18;
		double bh = lines.size() * 16 + 10;
		double bx = cx + 12;
		if (bx + bw > width - PAD_R) bx = cx - bw - 12;
		double by = my - bh - 10;
		if (by < PAD_T) by = my + 14;
		g.setFill(Color.rgb(10, 14, 21, 0.94));
		roundRect(g, bx, by, bw, bh, 6);
		g.setStroke(Color.rgb(255, 255, 255, 0.14));
		g.setLineWidth(1);
		g.strokeRoundRect(bx, by, bw, bh, 12, 12);
		g.setTextAlign(TextAlignment.LEFT);
		g.setTextBaseline(VPos.TOP);
		for (int i = 0; i < lines.size(); i++)
		{
			g.setFill(lines.get(i).c());
			g.fillText(lines.get(i).t(), bx + 9, by + 7 + i * 16);
		}
	}

	static boolean isBlackKey(int midi)
	{
		int pc = Math.floorMod(midi, 12);
		return pc == 1 || pc == 3 || pc == 6 || pc == 8 || pc == 10;
	}

	/**
	 * x of MIDI note {@code m}, fractional notes included; A4 = 69 = 440 Hz.
	 */
	static double midiX(double m, double plotW)
	{
		return fX(440 * Math.pow(2, (m - 69) / 12), plotW);
	}

	/**
	 * A piano keyboard across the whole frequency axis, each key at its pitch.
	 * A black key covers its own semitone; a white key its own and half of each
	 * black neighbour, so the white keys tile without gaps and every key is
	 * centred on its note. Keys cut by the plot's edges are clipped there. Keys
	 * beyond a grand piano's 88, A0 to C8, are drawn darker. Under the keys,
	 * every C is labelled with its octave; the key under the mouse
	 * ({@code hoverF}, NaN for none) is lit and labelled with its note.
	 */
	public static void drawPiano(GraphicsContext g, double plotW, double top, double hoverF)
	{
		double left = PAD_L;
		double right = PAD_L + plotW;
		int lo = (int)Math.floor(freqMidi(Engine.FMIN));
		int hi = (int)Math.ceil(freqMidi(Engine.FMAX));
		int hover = Double.isNaN(hoverF) ? Integer.MIN_VALUE : (int)Math.round(freqMidi(hoverF));
		Color lit = Color.web("#22d3ee");

		g.save();
		g.beginPath();
		g.rect(left, top, plotW, PIANO_H);
		g.clip();
		g.setLineWidth(1);

		for (int m = lo; m <= hi; m++)
		{
			if (isBlackKey(m)) continue;
			double x0 = Math.round(midiX(isBlackKey(m - 1) ? m - 1 : m - 0.5, plotW));
			double x1 = Math.round(midiX(isBlackKey(m + 1) ? m + 1 : m + 0.5, plotW));
			g.setFill(m == hover ? lit.deriveColor(0, 1, 1, 0.85)
				: onGrand(m) ? Color.rgb(196, 205, 216, 0.55) : Color.rgb(196, 205, 216, 0.16));
			g.fillRect(x0, top, x1 - x0, PIANO_H);
			g.setStroke(Color.web("#080b11"));
			g.strokeLine(x1 - 0.5, top, x1 - 0.5, top + PIANO_H);
		}

		for (int m = lo; m <= hi; m++)
		{
			if (!isBlackKey(m)) continue;
			double x0 = midiX(m - 0.45, plotW);
			double x1 = midiX(m + 0.45, plotW);
			g.setFill(m == hover ? lit : onGrand(m) ? Color.web("#141a23") : Color.web("#0d1118"));
			g.fillRect(x0, top, x1 - x0, PIANO_H * 0.6);
		}
		g.restore();

		// The labels sit under the keys, where they have an octave of room
		// each instead of a key's width, and are kept inside the plot.
		g.setFont(Fonts.mono(9));
		g.setTextAlign(TextAlignment.CENTER);
		g.setTextBaseline(VPos.TOP);
		double labelY = top + PIANO_H + 3;
		double half = 10;
		double hoverX = hover == Integer.MIN_VALUE ? Double.NaN
			: Math.clamp(midiX(hover, plotW), left + half, right - half);

		for (int m = lo; m <= hi; m++)
		{
			if (Math.floorMod(m, 12) != 0) continue;
			g.setFill(onGrand(m) ? Color.web("#6d7d8e") : Color.web("#3a4552"));
			double x = midiX(m, plotW);
			if (x < left + half || x > right - half) continue;
			if (Math.abs(x - hoverX) < 2 * half + 4) continue;
			g.fillText("C" + (Math.floorDiv(m, 12) - 1), x, labelY);
		}
		if (!Double.isNaN(hoverX))
		{
			g.setFill(lit);
			g.fillText(Engine.noteName(hoverF), hoverX, labelY);
		}
	}

	/** Whether MIDI note {@code m} is one of a grand piano's 88 keys. */
	static boolean onGrand(int m)
	{
		return m >= PIANO_LO && m <= PIANO_HI;
	}

	/** MIDI note number of {@code f}, fractional; A4 = 69 = 440 Hz. */
	static double freqMidi(double f)
	{
		return 69 + 12 * Math.log(f / 440) / Math.log(2);
	}

	public static void drawZoneStrip(GraphicsContext g, double plotW, double plotH, double width, double height)
	{
		double zy = PAD_T + plotH + 24;
		double zh = 14;

		g.setFont(Fonts.mono(FontWeight.SEMI_BOLD, 8.5));
		for (Zone z : Engine.ZONES)
		{
			double x0 = fX(Math.max(Engine.FMIN, z.f0()), plotW);
			double x1 = fX(Math.min(Engine.FMAX, z.f1()), plotW);
			g.setGlobalAlpha(0.85);
			g.setFill(Color.web(z.colorHex()));
			g.fillRect(x0, zy, x1 - x0 - 1.5, zh);
			g.setGlobalAlpha(1);
			if (x1 - x0 > 36)
			{
				g.setFill(Color.rgb(0, 0, 0, 0.55));
				g.setTextAlign(TextAlignment.CENTER);
				g.setTextBaseline(VPos.CENTER);
				g.fillText(z.name(), (x0 + x1) / 2, zy + zh / 2 + 0.5);
			}
		}
	}

	private static String fmt1(double v)
	{
		return String.format(java.util.Locale.US, "%.1f", v);
	}
}
