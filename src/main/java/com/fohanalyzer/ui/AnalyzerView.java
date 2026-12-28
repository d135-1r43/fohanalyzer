package com.fohanalyzer.ui;

import com.fohanalyzer.audio.AudioSource;
import com.fohanalyzer.dev.Demo;
import com.fohanalyzer.dsp.LeqMeter;
import com.fohanalyzer.dsp.SignalState;
import com.fohanalyzer.dsp.Stats;
import com.fohanalyzer.dsp.TransferCurve;
import com.fohanalyzer.engine.Engine;
import com.fohanalyzer.engine.Voice;
import com.fohanalyzer.mcp.AnalyzerHistory;
import javafx.animation.AnimationTimer;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;

/**
 * The analyzer plot: a resizable {@link Canvas} driven by an
 * {@link AnimationTimer}. Reads everything it needs from {@link AppState}.
 */
public final class AnalyzerView extends Region
{
	// 22 ms, i.e. ~45 Hz
	private static final double FRAME_SEC = 0.022;
	/** Gap between the RTA and the spectrograph in the split view. */
	private static final double SPLIT_GAP = 14;
	/** Share of the split view's height the RTA gets. */
	private static final double SPLIT_RTA_SHARE = 0.55;

	private final AppState state;
	private final boolean demo = Demo.enabled();
	private final Canvas canvas = new Canvas();
	private final SignalState sig = new SignalState();
	private final TransferCurve transfer = new TransferCurve();
	private final Spectrograph spectrograph = new Spectrograph();

	private long t0Nanos = 0;
	private long lastFrameNanos = 0;
	private double lastT = -1;
	private double lastReport = 0;
	private int lastCapture = 0;
	private int holdResetStamp = 0;

	private double mouseX;
	private double mouseY;
	private boolean mouseInside;

	public AnalyzerView(AppState state)
	{
		this.state = state;
		getChildren().add(canvas);

		canvas.setOnMouseMoved(e -> {
			mouseX = e.getX();
			mouseY = e.getY();
			mouseInside = true;
		});
		canvas.setOnMousePressed(e -> {
			mouseX = e.getX();
			mouseY = e.getY();
			mouseInside = true;
		});
		canvas.setOnMouseExited(e -> mouseInside = false);

		AnimationTimer timer = new AnimationTimer()
		{
			@Override
			public void handle(long now)
			{
				if (t0Nanos == 0) t0Nanos = now;
				if (now - lastFrameNanos < FRAME_SEC * 1e9) return;
				lastFrameNanos = now;
				frame((now - t0Nanos) / 1e9);
			}
		};
		timer.start();
	}

	@Override
	protected void layoutChildren()
	{
		double w = getWidth();
		double h = getHeight();
		canvas.setWidth(w);
		canvas.setHeight(h);
	}

	/**
	 * Live bands from {@code src}, or {@code null} to fall back to the
	 * simulation. Anything that is not a full trace counts as absent: this runs
	 * on the pulse, and an exception here loses the whole frame — every bar,
	 * grid line and label — not just the source that misbehaved.
	 */
	private static float[] liveBands(AudioSource src, double[] centers, int frac)
	{
		float[] bands = src != null ? src.readBands(centers, frac) : null;
		return bands != null && bands.length == centers.length ? bands : null;
	}

	private void frame(double t)
	{
		double width = canvas.getWidth();
		double height = canvas.getHeight();

		if (width <= 0 || height <= 0) return;
		GraphicsContext g = canvas.getGraphicsContext2D();
		double plotW = width - Draw.PAD_L - Draw.PAD_R;
		boolean piano = state.showPiano.get();
		double plotH = height - Draw.PAD_T - Draw.PAD_B - (piano ? Draw.PIANO_SPACE : 0);
		if (plotW <= 0 || plotH <= 0) return;

		g.clearRect(0, 0, width, height);

		int frac = state.frac.get();
		double[] centers = Engine.bandCenters(frac);
		sig.ensureBands(frac, centers.length);

		int holdReset = state.holdReset.get();
		if (holdReset != holdResetStamp)
		{
			holdResetStamp = holdReset;
			sig.resetHold();
		}

		float[] liveMic = liveBands(state.micSource, centers, frac);
		float[] liveSolo = liveBands(state.soloSource, centers, frac);
		Engine.SimFrame sim = liveMic != null && liveSolo != null ? null : Engine.sample(centers, t);

		Voice mvc = liveMic != null ? Voice.NEUTRAL : state.micVoice();
		Voice svc = liveSolo != null ? Voice.NEUTRAL : state.soloVoice();

		sig.setSoloTrim(state.soloTrim.get());
		float[] rawMic = liveMic != null ? liveMic : sim.mic();
		if (demo && liveMic == null) Demo.addRing(centers, frac, t, rawMic);
		sig.update(rawMic,
			liveSolo != null ? liveSolo : sim.solo(),
			mvc, svc, centers, state.smoothing.get(), state.avgN.get());

		// Recorded whatever the view, so switching to it shows the past.
		double dt = lastT < 0 ? 0 : t - lastT;
		lastT = t;
		spectrograph.record(frac, rawMic, sig.dispMic, sig.trimSolo, state.spectroHistory.get(), dt);
		transfer.update(sig.dispMic, sig.dispSolo, centers, dt);

		if (t - lastReport > 0.12)
		{
			lastReport = t;
			Stats s = sig.getStats(centers);
			if (state.micSource != null) s = s.withMicRms(state.micSource.readRMS());
			state.stats.set(s);

			boolean micLive = liveMic != null;
			boolean soloLive = liveSolo != null;
			// An offset of 0 is what the preferences window reports as not
			// calibrated, so there is no SPL to hand out then.
			Double spl = s.micRmsDbfs() != null && state.splOffset.get() != 0
				? s.micRmsDbfs() + state.splOffset.get()
				: null;
			state.history.recordStats(s, spl, spl != null ? leq() : null, micLive, soloLive);
			state.history.recordBands(frac, centers, sig.dispMic, sig.dispSolo, micLive, soloLive);
		}

		int captureNonce = state.captureNonce.get();
		if (captureNonce != lastCapture)
		{
			lastCapture = captureNonce;
			if (captureNonce > 0)
			{
				state.reference.set(new Draw.Reference(
					centers.clone(), sig.dispMic.clone(), sig.trimSolo.clone(),
					java.time.LocalTime.now().toString().substring(0, 5)));
				state.showReference.set(true);
			}
		}

		boolean micOn = state.micOn.get();
		boolean soloOn = state.soloOn.get();

		int view = state.view.get();
		boolean rtaShown = view != AppState.VIEW_SPECTROGRAPH;
		boolean spectroShown = view != AppState.VIEW_RTA;
		double rtaH = switch (view)
		{
			case AppState.VIEW_SPLIT -> Math.round((plotH - SPLIT_GAP) * SPLIT_RTA_SHARE);
			case AppState.VIEW_SPECTROGRAPH -> 0;
			default -> plotH;
		};
		double specTop = view == AppState.VIEW_SPLIT ? Draw.PAD_T + rtaH + SPLIT_GAP : Draw.PAD_T;
		double specH = Draw.PAD_T + plotH - specTop;

		Draw.drawBackground(g, width, height);
		if (rtaShown && rtaH > 0) drawRta(g, centers, width, plotW, rtaH, micOn, soloOn);
		if (spectroShown && specH > 0) drawSpectrograph(g, centers, frac, width, plotW, specTop, specH);
		Draw.drawFreqLabelsTop(g, plotW, Draw.PAD_T);
		Draw.drawFreqLabels(g, plotW, Draw.PAD_T + plotH);
		if (piano) Draw.drawPiano(g, plotW, Draw.PAD_T + plotH + Draw.PIANO_GAP, hoverFreq(plotW));

		// The located ring runs down the RTA and the spectrograph both, so it
		// can be followed back through the history.
		Double locate = state.locateFreq.get();
		if (locate != null) Draw.drawLocateLine(g, locate, width, plotW, plotH);
		if (mouseInside && rtaShown && rtaH > 0)
		{
			double[] xs = Draw.computeBarLayout(centers, plotW).xs();
			Draw.drawHoverTooltip(g, new Draw.Mouse(mouseX, mouseY, true), centers, xs,
				sig.dispMic, sig.trimSolo, state.soloTrim.get(), width, plotW, rtaH, micOn, soloOn);
		}
		Draw.drawZoneStrip(g, plotW, plotH + (piano ? Draw.PIANO_SPACE : 0), width, height);
	}

	/** The frequency under the mouse, or NaN when it is not over the plot. */
	private double hoverFreq(double plotW)
	{
		double n = (mouseX - Draw.PAD_L) / plotW;
		return mouseInside && n >= 0 && n <= 1 ? Engine.normFreq(n) : Double.NaN;
	}

	/** The SPL meter's Leq in dB SPL, for the MCP history; null before any. */
	private AnalyzerHistory.Leq leq()
	{
		int window = state.leqWindow.get();
		LeqMeter.Reading r = state.leq.reading(window);
		if (!Double.isFinite(r.leqDb())) return null;

		double limit = state.activeSplLimit();
		return new AnalyzerHistory.Leq(r.leqDb() + state.splOffset.get(), window, r.integratedSeconds(),
			Double.isFinite(limit) ? limit : null);
	}

	private void drawRta(GraphicsContext g, double[] centers, double width, double plotW, double rtaH,
		boolean micOn, boolean soloOn)
	{
		boolean showTransfer = state.showTransfer.get();

		Draw.drawDbGrid(g, width, rtaH);
		Draw.drawFreqGrid(g, plotW, Draw.PAD_T, rtaH);

		Draw.BarLayout layout = Draw.computeBarLayout(centers, plotW);
		double[] xs = layout.xs();
		double[] barW = layout.barW();
		double baseY = Draw.PAD_T + rtaH;
		double aT = showTransfer ? 0.3 : 0.5;
		double aB = showTransfer ? 0.05 : 0.07;
		boolean tfShown = showTransfer && micOn && soloOn;

		g.save();
		g.beginPath();
		g.rect(Draw.PAD_L, Draw.PAD_T, plotW, rtaH);
		g.clip();

		if (soloOn) Draw.drawBars(g, sig.trimSolo, xs, barW, rtaH, baseY, 245, 165, 36, aT, aB);
		if (micOn) Draw.drawBars(g, sig.dispMic, xs, barW, rtaH, baseY, 34, 211, 238, aT, aB);
		if (state.peakHold.get())
		{
			if (soloOn) Draw.drawHoldTicks(g, sig.trimHoldSolo, xs, barW, rtaH, Color.rgb(245, 165, 36, 0.85));
			if (micOn) Draw.drawHoldTicks(g, sig.holdMic, xs, barW, rtaH, Color.rgb(34, 211, 238, 0.9));
		}
		Draw.Reference ref = state.reference.get();
		if (ref != null && state.showReference.get()) Draw.drawReference(g, ref, plotW, rtaH, micOn, soloOn);
		if (tfShown) Draw.drawTransferCurve(g, centers, transfer.values(), state.soloTrim.get(), width, plotW,
			rtaH);

		g.restore();

		if (tfShown) Draw.drawTransferLabels(g, width, plotW, rtaH);
		if (state.markers.get())
		{
			boolean solo = "solo".equals(state.markerSource.get());
			float[] src = solo ? sig.trimSolo : sig.dispMic;
			boolean on = solo ? soloOn : micOn;
			Color col = solo ? Color.web("#f5a524") : Color.web("#22d3ee");
			if (on) Draw.drawPeakMarkers(g, src, centers, plotW, rtaH, width, col);
		}
	}

	private void drawSpectrograph(GraphicsContext g, double[] centers, int frac, double width, double plotW,
		double top, double h)
	{
		g.save();
		g.beginPath();
		g.rect(Draw.PAD_L, top, plotW, h);
		g.clip();

		spectrograph.draw(g, top, h, plotW, centers, frac, state.spectroSource.get(),
			state.spectroFloor.get(), state.spectroCeiling.get());
		Draw.drawFreqGrid(g, plotW, top, h);
		spectrograph.drawRings(g, top, h, plotW, centers);

		g.restore();

		Draw.drawTimeAxis(g, width, top, h, state.spectroHistory.get());
	}
}
