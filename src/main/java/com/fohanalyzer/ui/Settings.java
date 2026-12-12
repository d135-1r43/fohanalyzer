package com.fohanalyzer.ui;

import javafx.beans.property.IntegerProperty;
import javafx.beans.property.StringProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Set;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/**
 * Persists the parts of {@link AppState} an engineer would resent re-entering:
 * SPL calibration and venue limit, the selected inputs and their trim, and the
 * analysis/view options.
 *
 * <p>
 * Backed by {@link Preferences}, so there is no dependency and no file format
 * of our own to version. Stored values are validated on the way in — the store
 * outlives the build that wrote it and can be edited by hand, so a stale or
 * nonsensical entry falls back to the built-in default rather than putting the
 * UI in a state its controls cannot represent.
 */
public final class Settings
{
	private static final Logger log = LoggerFactory.getLogger(Settings.class);

	/**
	 * The one calibration offset of builds before calibrations were per input;
	 * read once to migrate it, then removed.
	 */
	private static final String SPL_OFFSET = "splOffset";
	private static final String CALIBRATIONS = "splCalibrations";
	private static final String CAL_REF_SPL = "calRefSpl";
	private static final String SHOW_SPL = "showSpl";
	private static final String LEQ_WINDOW = "leqWindow";
	private static final String SPL_LIMIT_ON = "splLimitOn";
	private static final String SPL_LIMIT = "splLimit";
	private static final String MIC_CHAN = "micChan";
	private static final String SOLO_CHAN = "soloChan";
	private static final String MIC_CHAN_IDX = "micChanIdx";
	private static final String SOLO_CHAN_IDX = "soloChanIdx";
	private static final String SOLO_STEREO = "soloStereo";
	private static final String SOLO_TRIM = "soloTrim";
	private static final String FRAC = "frac";
	private static final String SMOOTHING = "smoothing";
	private static final String AVG_N = "avgN";
	private static final String PEAK_HOLD = "peakHold";
	private static final String MARKERS = "markers";
	private static final String MARKER_SOURCE = "markerSource";
	private static final String SHOW_TRANSFER = "showTransfer";
	private static final String SHOW_PIANO = "showPiano";
	private static final String VIEW = "view";
	private static final String SPECTRO_SOURCE = "spectroSource";
	private static final String SPECTRO_HISTORY = "spectroHistory";
	private static final String SPECTRO_FLOOR = "spectroFloor";
	private static final String SPECTRO_CEILING = "spectroCeiling";
	private static final String MCP_ENABLED = "mcpEnabled";
	private static final String MCP_PORT = "mcpPort";
	private static final String PREFS_X = "prefsWinX";
	private static final String PREFS_Y = "prefsWinY";
	private static final String PREFS_W = "prefsWinW";
	private static final String PREFS_H = "prefsWinH";

	/**
	 * A window smaller than this cannot show its controls; larger is absurd.
	 */
	private static final double MIN_WIN = 320;
	private static final double MAX_WIN = 10000;

	/**
	 * Values the Resolution / Averaging segmented controls can actually
	 * display.
	 */
	private static final Set<Integer> FRACTIONS = Set.of(1, 3, 6, 12, 24);
	private static final Set<Integer> AVERAGES = Set.of(1, 2, 4, 8, 16);
	private static final Set<String> MARKER_SOURCES = Set.of("mic", "solo");
	private static final Set<Integer> VIEWS = Set.of(AppState.VIEW_RTA, AppState.VIEW_SPLIT,
		AppState.VIEW_SPECTROGRAPH);
	private static final Set<Integer> SPECTRO_SOURCES = Set.of(AppState.SPECTRO_MIC, AppState.SPECTRO_SOLO,
		AppState.SPECTRO_DIFF);
	private static final Set<Integer> SPECTRO_HISTORIES = Set.of(10, 30, 60);

	/**
	 * Unprivileged ports only: below 1024 needs root on macOS and Linux, so the
	 * server could never bind there.
	 */
	public static final int MIN_PORT = 1024;
	public static final int MAX_PORT = 65535;

	/** Range accepted for a calibration offset. */
	public static final double MIN_SPL_OFFSET = -200;
	public static final double MAX_SPL_OFFSET = 200;

	private final Preferences prefs;
	/**
	 * A single offset from an older build still waiting for a live mic to land
	 * on; NaN once migrated or if there was none.
	 */
	private double legacyOffset = Double.NaN;

	public Settings()
	{
		this(Preferences.userNodeForPackage(AppState.class));
	}

	/**
	 * Test seam: run against a throwaway node instead of the real user store.
	 */
	Settings(Preferences prefs)
	{
		this.prefs = prefs;
	}

	/**
	 * Restore stored values into {@code state}, then keep the store in step as
	 * they change.
	 *
	 * <p>
	 * Call <em>after</em> the audio devices have been enumerated: a saved live
	 * input is only restored when its interface is actually present.
	 */
	public void bind(AppState state)
	{
		restore(state);
		persist(state);
	}

	/** Force pending writes to disk. Worth calling on window close. */
	public void flush()
	{
		try
		{
			prefs.flush();
		}
		catch (BackingStoreException e)
		{
			log.warn("could not flush settings", e);
		}
	}

	/**
	 * Forget every stored value and put {@code state} back to the built-in
	 * defaults.
	 */
	public void reset(AppState state)
	{
		// Read the defaults off a fresh AppState rather than repeating them
		// here, so they cannot drift from the field initialisers.
		AppState d = new AppState();
		legacyOffset = Double.NaN;
		state.calibrations.clear();
		state.splOffset.set(d.splOffset.get());
		state.calRefSpl.set(d.calRefSpl.get());
		state.showSpl.set(d.showSpl.get());
		state.leqWindow.set(d.leqWindow.get());
		state.splLimitOn.set(d.splLimitOn.get());
		state.splLimit.set(d.splLimit.get());
		state.frac.set(d.frac.get());
		state.smoothing.set(d.smoothing.get());
		state.avgN.set(d.avgN.get());
		state.peakHold.set(d.peakHold.get());
		state.markers.set(d.markers.get());
		state.markerSource.set(d.markerSource.get());
		state.showTransfer.set(d.showTransfer.get());
		state.showPiano.set(d.showPiano.get());
		state.view.set(d.view.get());
		state.spectroSource.set(d.spectroSource.get());
		state.spectroHistory.set(d.spectroHistory.get());
		state.spectroFloor.set(d.spectroFloor.get());
		state.spectroCeiling.set(d.spectroCeiling.get());
		state.micChanIdx.set(d.micChanIdx.get());
		state.soloChanIdx.set(d.soloChanIdx.get());
		state.soloStereo.set(d.soloStereo.get());
		state.soloTrim.set(d.soloTrim.get());
		state.micChan.set(d.micChan.get());
		state.soloChan.set(d.soloChan.get());
		state.mcpEnabled.set(d.mcpEnabled.get());
		state.mcpPort.set(d.mcpPort.get());

		// Wipe last: if bind() has run, the assignments above have already
		// fired their listeners and written the defaults back, so clearing
		// first would not leave the store empty. An empty store also means a
		// future change to a default is picked up instead of being shadowed by
		// a value we wrote out explicitly.
		try
		{
			prefs.clear();
			prefs.flush();
		}
		catch (BackingStoreException e)
		{
			log.warn("could not clear settings", e);
		}
	}

	// ---- window geometry --------------------------------------------------

	/** Where a window was last left. All four values or none. */
	public record WindowBounds(double x, double y, double w, double h)
	{
	}

	/**
	 * Bounds of the preferences window, or {@code null} when nothing usable is
	 * stored.
	 *
	 * <p>
	 * A stored size outside {@link #MIN_WIN} … {@link #MAX_WIN} is treated as
	 * nothing stored: the window would open unusably small or absurdly large,
	 * and the default is a better answer than honouring it. Whether the
	 * position is still on a screen is the caller's business — this class has
	 * no view of the displays.
	 */
	public WindowBounds prefsWindow()
	{
		double w = prefs.getDouble(PREFS_W, Double.NaN);
		double h = prefs.getDouble(PREFS_H, Double.NaN);
		double x = prefs.getDouble(PREFS_X, Double.NaN);
		double y = prefs.getDouble(PREFS_Y, Double.NaN);
		if (!Double.isFinite(x) || !Double.isFinite(y)) return null;
		if (!inRange(w) || !inRange(h)) return null;
		return new WindowBounds(x, y, w, h);
	}

	/** Remembers where the preferences window was left. */
	public void putPrefsWindow(double x, double y, double w, double h)
	{
		if (!Double.isFinite(x) || !Double.isFinite(y) || !inRange(w) || !inRange(h)) return;
		prefs.putDouble(PREFS_X, x);
		prefs.putDouble(PREFS_Y, y);
		prefs.putDouble(PREFS_W, w);
		prefs.putDouble(PREFS_H, h);
	}

	private static boolean inRange(double v)
	{
		return Double.isFinite(v) && v >= MIN_WIN && v <= MAX_WIN;
	}

	// ---- restore ----------------------------------------------------------

	private void restore(AppState st)
	{
		// Each property's current value is its own default, so AppState stays
		// the single source of truth for what "unset" means.
		st.calibrations.setAll(Calibration.decode(prefs.get(CALIBRATIONS, null), MIN_SPL_OFFSET,
			MAX_SPL_OFFSET));
		double legacy = clamp(prefs.getDouble(SPL_OFFSET, 0), MIN_SPL_OFFSET, MAX_SPL_OFFSET, 0);
		legacyOffset = legacy != 0 ? legacy : Double.NaN;
		st.calRefSpl.set(clamp(prefs.getDouble(CAL_REF_SPL, st.calRefSpl.get()), 0, 200,
			st.calRefSpl.get()));
		st.smoothing.set(clamp(prefs.getDouble(SMOOTHING, st.smoothing.get()), 0, 0.95,
			st.smoothing.get()));
		st.splLimit.set(clamp(prefs.getDouble(SPL_LIMIT, st.splLimit.get()), AppState.SPL_LIMIT_MIN,
			AppState.SPL_LIMIT_MAX, st.splLimit.get()));
		st.splLimitOn.set(prefs.getBoolean(SPL_LIMIT_ON, st.splLimitOn.get()));
		st.soloTrim.set(clamp(prefs.getDouble(SOLO_TRIM, st.soloTrim.get()), -AppState.SOLO_TRIM_MAX,
			AppState.SOLO_TRIM_MAX, st.soloTrim.get()));
		// A store from before this setting existed has no entry for it; keep
		// the meter of whoever had already calibrated rather than hiding it on
		// them after an update.
		st.showSpl.set(prefs.getBoolean(SHOW_SPL,
			st.showSpl.get() || !Double.isNaN(legacyOffset) || !st.calibrations.isEmpty()));

		int frac = prefs.getInt(FRAC, st.frac.get());
		if (FRACTIONS.contains(frac)) st.frac.set(frac);
		int avg = prefs.getInt(AVG_N, st.avgN.get());
		if (AVERAGES.contains(avg)) st.avgN.set(avg);
		String marker = prefs.get(MARKER_SOURCE, st.markerSource.get());
		if (MARKER_SOURCES.contains(marker)) st.markerSource.set(marker);
		int view = prefs.getInt(VIEW, st.view.get());
		if (VIEWS.contains(view)) st.view.set(view);
		int spectroSource = prefs.getInt(SPECTRO_SOURCE, st.spectroSource.get());
		if (SPECTRO_SOURCES.contains(spectroSource)) st.spectroSource.set(spectroSource);
		int leqWindow = prefs.getInt(LEQ_WINDOW, st.leqWindow.get());
		if (AppState.LEQ_WINDOWS.contains(leqWindow)) st.leqWindow.set(leqWindow);
		int history = prefs.getInt(SPECTRO_HISTORY, st.spectroHistory.get());
		if (SPECTRO_HISTORIES.contains(history)) st.spectroHistory.set(history);
		st.spectroFloor.set(clamp(prefs.getDouble(SPECTRO_FLOOR, st.spectroFloor.get()),
			AppState.SPECTRO_FLOOR_MIN, AppState.SPECTRO_FLOOR_MAX, st.spectroFloor.get()));
		st.spectroCeiling.set(clamp(prefs.getDouble(SPECTRO_CEILING, st.spectroCeiling.get()),
			AppState.SPECTRO_CEILING_MIN, AppState.SPECTRO_CEILING_MAX, st.spectroCeiling.get()));

		st.peakHold.set(prefs.getBoolean(PEAK_HOLD, st.peakHold.get()));
		st.markers.set(prefs.getBoolean(MARKERS, st.markers.get()));
		st.showTransfer.set(prefs.getBoolean(SHOW_TRANSFER, st.showTransfer.get()));
		st.showPiano.set(prefs.getBoolean(SHOW_PIANO, st.showPiano.get()));
		st.soloStereo.set(prefs.getBoolean(SOLO_STEREO, st.soloStereo.get()));

		int port = prefs.getInt(MCP_PORT, st.mcpPort.get());
		if (isValidPort(port)) st.mcpPort.set(port);
		st.mcpEnabled.set(prefs.getBoolean(MCP_ENABLED, st.mcpEnabled.get()));

		restoreSource(st, true);
		restoreSource(st, false);
		migrateLegacyOffset(st);
	}

	/**
	 * Restore one source selection. A stored {@code live:<deviceId>} only
	 * survives if that interface is plugged in — moving between rigs is the
	 * normal case, not an error — so a missing device silently leaves the
	 * simulated preset selected rather than pointing the UI at a line that
	 * cannot be opened.
	 */
	private void restoreSource(AppState st, boolean isMic)
	{
		String saved = prefs.get(isMic ? MIC_CHAN : SOLO_CHAN, null);
		if (saved == null || saved.isBlank()) return;

		boolean available = saved.startsWith("live:")
			? st.audioDevices.stream().anyMatch(d -> saved.equals("live:" + d.id()))
			: presets(isMic).stream().anyMatch(p -> p.id().equals(saved));
		if (!available) return;

		StringProperty chan = isMic ? st.micChan : st.soloChan;
		IntegerProperty idx = isMic ? st.micChanIdx : st.soloChanIdx;
		chan.set(saved);
		// Only the lower bound is knowable here; the channel count arrives when
		// the line opens, and MainApp clamps against it then.
		idx.set(Math.max(0, prefs.getInt(isMic ? MIC_CHAN_IDX : SOLO_CHAN_IDX, 0)));
	}

	/**
	 * Give the single offset of an older build to the live mic input in use, so
	 * nobody loses a calibration on upgrade. Until a live mic is selected it
	 * stays stored and waits; an input already calibrated keeps its own.
	 */
	private void migrateLegacyOffset(AppState st)
	{
		if (Double.isNaN(legacyOffset) || !st.isMicLive()) return;

		// The date it was made was never stored.
		if (st.micCalibration() == null) st.calibrate(legacyOffset, Double.NaN, null);
		legacyOffset = Double.NaN;
		prefs.remove(SPL_OFFSET);
		flush();
	}

	private void putCalibrations(String encoded)
	{
		// A Preferences value holds 8 KB: around a hundred inputs. Past that
		// the
		// new one is kept for this run and the stored list is left as it was.
		if (encoded.length() > Preferences.MAX_VALUE_LENGTH)
		{
			log.warn("too many SPL calibrations to store ({} characters); the newest is not saved",
				encoded.length());
			return;
		}
		prefs.put(CALIBRATIONS, encoded);
	}

	public static boolean isValidPort(int port)
	{
		return port >= MIN_PORT && port <= MAX_PORT;
	}

	private static List<InputPreset> presets(boolean isMic)
	{
		return isMic ? AppState.MIC_INPUTS : AppState.SOLO_INPUTS;
	}

	private static double clamp(double v, double lo, double hi, double fallback)
	{
		if (!Double.isFinite(v) || v < lo || v > hi) return fallback;
		return v;
	}

	// ---- persist ----------------------------------------------------------

	private void persist(AppState st)
	{
		// Calibration is user-initiated, rare, and the most expensive to redo,
		// so it is flushed the moment it changes rather than waiting for the
		// periodic sync.
		st.calibrations.addListener((javafx.collections.ListChangeListener<Calibration>)c -> {
			if (st.calibrations.isEmpty()) prefs.remove(CALIBRATIONS);
			else
				putCalibrations(Calibration.encode(st.calibrations));
			flush();
		});
		st.micChan.addListener((o, a, v) -> migrateLegacyOffset(st));
		st.micChanIdx.addListener((o, a, v) -> migrateLegacyOffset(st));
		st.calRefSpl.addListener((o, a, v) -> {
			prefs.putDouble(CAL_REF_SPL, v.doubleValue());
			flush();
		});

		// The rest change often enough (slider drags) that flushing each time
		// would be wasteful; Preferences syncs periodically and on a clean
		// exit, and MainApp flushes on window close.
		st.micChan.addListener((o, a, v) -> prefs.put(MIC_CHAN, v));
		st.soloChan.addListener((o, a, v) -> prefs.put(SOLO_CHAN, v));
		st.micChanIdx.addListener((o, a, v) -> prefs.putInt(MIC_CHAN_IDX, v.intValue()));
		st.soloChanIdx.addListener((o, a, v) -> prefs.putInt(SOLO_CHAN_IDX, v.intValue()));
		st.soloStereo.addListener((o, a, v) -> prefs.putBoolean(SOLO_STEREO, v));
		st.soloTrim.addListener((o, a, v) -> prefs.putDouble(SOLO_TRIM, v.doubleValue()));
		st.frac.addListener((o, a, v) -> prefs.putInt(FRAC, v.intValue()));
		st.smoothing.addListener((o, a, v) -> prefs.putDouble(SMOOTHING, v.doubleValue()));
		st.avgN.addListener((o, a, v) -> prefs.putInt(AVG_N, v.intValue()));
		st.peakHold.addListener((o, a, v) -> prefs.putBoolean(PEAK_HOLD, v));
		st.markers.addListener((o, a, v) -> prefs.putBoolean(MARKERS, v));
		st.markerSource.addListener((o, a, v) -> prefs.put(MARKER_SOURCE, v));
		st.showTransfer.addListener((o, a, v) -> prefs.putBoolean(SHOW_TRANSFER, v));
		st.showPiano.addListener((o, a, v) -> prefs.putBoolean(SHOW_PIANO, v));
		st.view.addListener((o, a, v) -> prefs.putInt(VIEW, v.intValue()));
		st.spectroSource.addListener((o, a, v) -> prefs.putInt(SPECTRO_SOURCE, v.intValue()));
		st.spectroHistory.addListener((o, a, v) -> prefs.putInt(SPECTRO_HISTORY, v.intValue()));
		st.spectroFloor.addListener((o, a, v) -> prefs.putDouble(SPECTRO_FLOOR, v.doubleValue()));
		st.spectroCeiling.addListener((o, a, v) -> prefs.putDouble(SPECTRO_CEILING, v.doubleValue()));
		st.showSpl.addListener((o, a, v) -> prefs.putBoolean(SHOW_SPL, v));
		st.leqWindow.addListener((o, a, v) -> prefs.putInt(LEQ_WINDOW, v.intValue()));
		st.splLimitOn.addListener((o, a, v) -> prefs.putBoolean(SPL_LIMIT_ON, v));
		st.splLimit.addListener((o, a, v) -> prefs.putDouble(SPL_LIMIT, v.doubleValue()));
		st.mcpEnabled.addListener((o, a, v) -> prefs.putBoolean(MCP_ENABLED, v));
		st.mcpPort.addListener((o, a, v) -> prefs.putInt(MCP_PORT, v.intValue()));
	}
}
