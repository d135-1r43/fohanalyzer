package com.fohanalyzer.ui;

import com.fohanalyzer.audio.AudioDevice;
import com.fohanalyzer.audio.AudioSource;
import com.fohanalyzer.dsp.LeqMeter;
import com.fohanalyzer.dsp.SplLimit;
import com.fohanalyzer.dsp.Stats;
import com.fohanalyzer.engine.Voice;
import com.fohanalyzer.mcp.AnalyzerHistory;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.time.LocalDate;
import java.util.List;

/**
 * All shared, observable application state. The control rail mutates these; the
 * analyzer view reads them.
 */
public final class AppState
{
	public static final List<InputPreset> MIC_INPUTS = List.of(
		new InputPreset("ch32", "Ch 32 · Meas Mic", 0, 0),
		new InputPreset("ch31", "Ch 31 · Meas Mic", -1.5, 0.3),
		new InputPreset("rta", "RTA Input", 1, -0.4),
		new InputPreset("usb", "USB Rtn 1", -0.5, 0.6),
		new InputPreset("aes", "AES50-A 24", 0.5, -0.2));

	public static final List<InputPreset> SOLO_INPUTS = List.of(
		new InputPreset("pfl", "Solo Bus · PFL", 0, 0),
		new InputPreset("main", "Main L/R", 1.5, -0.4),
		new InputPreset("mono", "Mono / Sub", 1, -1.5),
		new InputPreset("mtx1", "Matrix 1-2", -1, -0.2),
		new InputPreset("aux4", "Aux 4 · Mon Wedge", -2, 0.5));

	// Visibility & analysis controls
	public final BooleanProperty micOn = new SimpleBooleanProperty(true);
	public final BooleanProperty soloOn = new SimpleBooleanProperty(true);
	public final IntegerProperty frac = new SimpleIntegerProperty(12);
	public final DoubleProperty smoothing = new SimpleDoubleProperty(0.62);
	public final IntegerProperty avgN = new SimpleIntegerProperty(4);
	public final BooleanProperty peakHold = new SimpleBooleanProperty(false);
	public final IntegerProperty holdReset = new SimpleIntegerProperty(0);
	public final BooleanProperty markers = new SimpleBooleanProperty(true);
	public final StringProperty markerSource = new SimpleStringProperty("mic");
	public final BooleanProperty showTransfer = new SimpleBooleanProperty(false);
	/**
	 * A piano keyboard under the frequency axis, so notes can be found by eye.
	 */
	public final BooleanProperty showPiano = new SimpleBooleanProperty(true);

	// Plot view: the RTA, the spectrograph, or both stacked
	public static final int VIEW_RTA = 0;
	public static final int VIEW_SPLIT = 1;
	public static final int VIEW_SPECTROGRAPH = 2;
	public static final int SPECTRO_MIC = 0;
	public static final int SPECTRO_SOLO = 1;
	public static final int SPECTRO_DIFF = 2;
	/** Bounds of the spectrograph's colour range controls, in dBFS. */
	public static final double SPECTRO_FLOOR_MIN = -120;
	public static final double SPECTRO_FLOOR_MAX = -20;
	public static final double SPECTRO_CEILING_MIN = -70;
	public static final double SPECTRO_CEILING_MAX = 0;
	/**
	 * Stays on the RTA until switched, so nobody's plot changes under them on
	 * an update.
	 */
	public final IntegerProperty view = new SimpleIntegerProperty(VIEW_RTA);
	public final IntegerProperty spectroSource = new SimpleIntegerProperty(SPECTRO_MIC);
	/** Seconds of history the spectrograph spans, top to bottom. */
	public final IntegerProperty spectroHistory = new SimpleIntegerProperty(30);
	/** dBFS drawn darkest and brightest on the spectrograph. */
	public final DoubleProperty spectroFloor = new SimpleDoubleProperty(-80);
	public final DoubleProperty spectroCeiling = new SimpleDoubleProperty(-10);

	// Source / channel selection ("live:<deviceId>" or a preset id)
	public final StringProperty micChan = new SimpleStringProperty("ch32");
	public final StringProperty soloChan = new SimpleStringProperty("pfl");
	public final IntegerProperty micChanIdx = new SimpleIntegerProperty(0);
	public final IntegerProperty soloChanIdx = new SimpleIntegerProperty(0);
	public final IntegerProperty micChanCount = new SimpleIntegerProperty(1);
	public final IntegerProperty soloChanCount = new SimpleIntegerProperty(1);
	/**
	 * Read the solo bus as a stereo pair — the selected channel and the one
	 * above it — merged to one trace. A solo bus usually is stereo; the
	 * measurement mic is not, so this is deliberately solo-only.
	 */
	public final BooleanProperty soloStereo = new SimpleBooleanProperty(false);
	/**
	 * dB added to the solo trace after analysis, so it can be compared with the
	 * mic by eye and the transfer curve's 0 dB line means something. The mic
	 * and solo bus arrive at whatever level the console gives them, often 10–20
	 * dB apart.
	 */
	public final DoubleProperty soloTrim = new SimpleDoubleProperty(0);
	/** Furthest the solo trim goes either way. */
	public static final double SOLO_TRIM_MAX = 60;

	// Ring-out / reference / overlays
	public final IntegerProperty captureNonce = new SimpleIntegerProperty(0);
	public final ObjectProperty<Draw.Reference> reference = new SimpleObjectProperty<>(null);
	public final BooleanProperty showReference = new SimpleBooleanProperty(true);
	public final ObservableList<FeedbackEntry> feedbackLog = FXCollections.observableArrayList();
	public final ObjectProperty<Double> locateFreq = new SimpleObjectProperty<>(null);
	/**
	 * What the last Detect ring found, or why it found nothing; empty before
	 * one.
	 */
	public final StringProperty detectStatus = new SimpleStringProperty("");

	// Readouts / SPL
	public final ObjectProperty<Stats> stats = new SimpleObjectProperty<>(new Stats(0, -90, -90, -90, -90, 0, null));
	/**
	 * The calibration offset of the mic input in use: 0 is not calibrated.
	 * Loaded from {@link #calibrations} whenever the mic input changes, and a
	 * nudge to it is written back to that input's calibration.
	 */
	public final DoubleProperty splOffset = new SimpleDoubleProperty(0);
	/** Every input calibrated so far, one per interface and channel. */
	public final ObservableList<Calibration> calibrations = FXCollections.observableArrayList();
	/** Set while {@link #splOffset} is being loaded, not changed by hand. */
	private boolean loadingOffset;
	public final DoubleProperty calRefSpl = new SimpleDoubleProperty(94);
	/**
	 * Show the SPL readout in the main window. Off by default: uncalibrated it
	 * is only dBFS under an SPL label, and most rigs have no calibrated mic.
	 * Calibrating switches it on.
	 */
	public final BooleanProperty showSpl = new SimpleBooleanProperty(false);

	/** Leq windows the SPL meter offers, in seconds. */
	public static final List<Integer> LEQ_WINDOWS = List.of(10, 60, 300, 900, 3600);
	/**
	 * {@code "LZeq · 5 min"}: what an Leq over {@code windowSeconds} is, with
	 * the weighting and window that make it mean something.
	 */
	public static String leqLabel(int windowSeconds)
	{
		return "L" + LeqMeter.WEIGHTING + "eq · " + windowLabel(windowSeconds);
	}

	/** {@code 10 -> "10 s"}, {@code 300 -> "5 min"}. */
	public static String windowLabel(int seconds)
	{
		return seconds < 60 ? seconds + " s" : seconds / 60 + " min";
	}

	/** Seconds the SPL meter's Leq is taken over. */
	public final IntegerProperty leqWindow = new SimpleIntegerProperty(300);
	/**
	 * Integrates the live mic. Thread-safe: fed from the capture thread, read
	 * from the FX thread and the MCP server's.
	 */
	public final LeqMeter leq = new LeqMeter();
	/**
	 * Hold the Leq against a venue limit. Off by default: without one the meter
	 * shows nothing about limits at all.
	 */
	public final BooleanProperty splLimitOn = new SimpleBooleanProperty(false);
	/**
	 * The venue limit in dB SPL, weighted and windowed like the Leq it is
	 * compared with.
	 */
	public final DoubleProperty splLimit = new SimpleDoubleProperty(100);
	/** Range of the limit stepper. */
	public static final double SPL_LIMIT_MIN = 60;
	public static final double SPL_LIMIT_MAX = 140;
	/** How long the Leq has been over the limit since the meter's reset. */
	public final SplLimit.TimeOver timeOverLimit = new SplLimit.TimeOver();

	/**
	 * The limit the Leq is held against right now: set, and on a calibrated
	 * meter, since a limit in dB SPL means nothing against dBFS. NaN otherwise.
	 */
	public double activeSplLimit()
	{
		return splLimitOn.get() && splOffset.get() != 0 ? splLimit.get() : Double.NaN;
	}

	/** Where this session's SPL log is being written, once it is. */
	public final StringProperty splLogFile = new SimpleStringProperty(null);

	public final ObservableList<AudioDevice> audioDevices = FXCollections.observableArrayList();

	// MCP server: off unless the engineer turns it on, loopback only
	public static final int DEFAULT_MCP_PORT = 8765;
	public final BooleanProperty mcpEnabled = new SimpleBooleanProperty(false);
	public final IntegerProperty mcpPort = new SimpleIntegerProperty(DEFAULT_MCP_PORT);
	/** What the server is doing, in words, for the preferences window. */
	public final StringProperty mcpStatus = new SimpleStringProperty("");

	/** What the MCP tools read. Thread-safe; written from the FX thread. */
	public final AnalyzerHistory history = new AnalyzerHistory();

	// Live capture sources (plain, non-observable)
	public AudioSource micSource;
	public AudioSource soloSource;

	public AppState()
	{
		micChan.addListener((o, a, b) -> loadCalibration());
		micChanIdx.addListener((o, a, b) -> loadCalibration());
		calibrations.addListener((javafx.collections.ListChangeListener<Calibration>)c -> loadCalibration());
		splOffset.addListener((o, a, b) -> {
			if (loadingOffset) return;
			Calibration cal = micCalibration();
			// A nudge moves the calibration it is nudging. Zero would read as
			// not calibrated; clearing is its own action.
			if (cal != null && b.doubleValue() != 0) put(cal.withOffset(b.doubleValue()));
		});
	}

	/** The interface the mic is on, or null for a simulated input. */
	public String micDeviceId()
	{
		return isMicLive() ? micChan.get().substring("live:".length()) : null;
	}

	/** The calibration of the mic input in use, or null if it has none. */
	public Calibration micCalibration()
	{
		String id = micDeviceId();
		if (id == null) return null;

		int channel = micChanIdx.get();
		return calibrations.stream().filter(c -> c.isFor(id, channel)).findFirst().orElse(null);
	}

	/**
	 * Calibrate the mic input in use to {@code offsetDb}, against a reference
	 * of {@code refDb} (NaN if not known) on {@code date}. Nothing for a
	 * simulated input.
	 */
	public void calibrate(double offsetDb, double refDb, LocalDate date)
	{
		String id = micDeviceId();
		if (id == null) return;

		String name = audioDevices.stream().filter(d -> d.id().equals(id)).findFirst()
			.map(AudioDevice::label).orElse(id);
		put(new Calibration(id, micChanIdx.get(), name, offsetDb, date, refDb));
	}

	/** Forget the calibration of the mic input in use. */
	public void clearCalibration()
	{
		Calibration cal = micCalibration();
		if (cal != null) calibrations.remove(cal);
	}

	/** Add {@code cal}, or replace the one of the same input in its place. */
	private void put(Calibration cal)
	{
		for (int i = 0; i < calibrations.size(); i++)
		{
			if (calibrations.get(i).isFor(cal.deviceId(), cal.channel()))
			{
				calibrations.set(i, cal);
				return;
			}
		}
		calibrations.add(cal);
	}

	/**
	 * The offset of the input in use, or none: an input never inherits
	 * another's calibration.
	 */
	private void loadCalibration()
	{
		Calibration cal = micCalibration();
		loadingOffset = true;
		try
		{
			splOffset.set(cal != null ? cal.offsetDb() : 0);
		}
		finally
		{
			loadingOffset = false;
		}
	}

	public boolean isMicLive()
	{
		return micChan.get().startsWith("live:");
	}

	public boolean isSoloLive()
	{
		return soloChan.get().startsWith("live:");
	}

	public Voice micVoice()
	{
		return MIC_INPUTS.stream().filter(p -> p.id().equals(micChan.get()))
			.findFirst().map(InputPreset::voice).orElse(Voice.NEUTRAL);
	}

	public Voice soloVoice()
	{
		return SOLO_INPUTS.stream().filter(p -> p.id().equals(soloChan.get()))
			.findFirst().map(InputPreset::voice).orElse(Voice.NEUTRAL);
	}

	public String signalStatus()
	{
		boolean m = isMicLive();
		boolean s = isSoloLive();

		if (m && s) return "live signal";
		if (m) return "mic live · solo simulated";
		if (s) return "mic simulated · solo live";

		return "simulated signal";
	}
}
