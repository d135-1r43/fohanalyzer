<p align="center">
  <img src="docs/logo.png" alt="" width="112">
</p>

<h1 align="center">FOHanalyzer</h1>

<p align="center">
  A native desktop analyser for Front-of-House sound engineers.<br>
  The <b>measurement mic</b> against the console <b>solo bus</b> on an RTA and a
  spectrograph, ring-out assist, and an SPL meter held against the venue limit.
</p>

<p align="center">
  <a href="https://github.com/d135-1r43/fohanalyzer-java/actions/workflows/build.yml">
    <img src="https://github.com/d135-1r43/fohanalyzer-java/actions/workflows/build.yml/badge.svg" alt="Build status">
  </a>
  <img src="https://img.shields.io/badge/Java-25%20LTS-orange" alt="Java 25 LTS">
  <img src="https://img.shields.io/badge/UI-JavaFX-blue" alt="JavaFX">
  <img src="https://img.shields.io/badge/licence-GPL--3.0--or--later-green" alt="GPL-3.0-or-later">
</p>

<p align="center">
  <img src="docs/screenshot.png" alt="The analyzer window in its split view: the action strip above the dual spectrum plot, the spectrograph with a glowing red trace where the mic is ringing at 2.5 kHz and the piano keyboard under it, and the rail with source levels, the SPL meter against its venue limit, and the logged rings" width="100%">
</p>

## What it does

- **Two traces, one plot.** A measurement-mic trace (cyan) over a console solo-bus trace
  (amber), so room response and source signal are read against each other rather than in
  turn.
- **Ring-out assist.** With a live mic, *Detect ring* reports the actual ringing
  fundamental — not the band centre a peak marker rounds to — and suggests a cut.
- **SPL metering.** Calibrate against a known reference level and the readout is real dB
  SPL rather than dBFS. Each interface and channel keeps its own calibration, so moving
  between rigs brings the right offset along, and an input never calibrated reads dBFS
  rather than borrowing another's. The meter shows the Leq over a window you choose (10 s to 60 min),
  the Fast level, and the maximum and peak since a reset, and logs every second of the
  session to a CSV under `~/Documents/FOHanalyzer/SPL logs`. Nothing is weighted yet, so the
  figures are labelled Z (`LZeq`, `LZF`, `LZpeak`).
- **Venue SPL limit.** Set a limit in Preferences and the Leq turns amber within 3 dB of it
  and red above it. The meter adds a bar with the limit marked, the time spent over it since
  the last reset, and a 30-minute trend. With no limit set none of this is shown.
- **Peak hold, peak markers, transfer curve.** Overlays for what the plot did while you were
  not looking, and for the mic − solo difference, smoothed and faint where the two agree.
- **Piano keyboard.** Keys along the frequency axis at their pitch, so a peak can be named as
  a note; the 88 of a grand are lit, the rest darker. Preferences → Display turns it off.
- **Reference capture.** A dashed ghost of both traces, to A/B before against after EQ.
- **Spectrograph.** A scrolling time × frequency view of the mic, the solo bus or their
  difference, on the RTA's frequency axis — alone or split under the RTA. A ring shows as a
  bright vertical line that builds before it is obvious by ear; once it has stayed for 2 s it
  gets a glowing red trace, tagged with its frequency and note. The located ring is marked down through the history.
- **1/1 to 1/24 octave** resolution, with smoothing and frame averaging.
- **AI assistant access (MCP).** An optional, read-only MCP server lets a harness such as
  Claude Code read the ring-out history, the readout history and the current band levels,
  and turn them into mixing tips.
- **Runs on real hardware or simulated presets** — the simulator means the whole app is
  usable without an interface plugged in.

## Install

Grab the `.dmg` and drag FOHanalyzer to Applications — it ships its own Java runtime, so
**no JDK or Maven is needed** on the machine that runs it.

macOS will ask for microphone permission the first time you select a live input; that is the
measurement mic and console feeds, and without it the analyser has nothing to read.

> The bundle is ad-hoc signed, not notarised, so Gatekeeper refuses the first launch on
> another Mac. To allow it, either clear the quarantine flag:
>
> ```bash
> xattr -dr com.apple.quarantine /Applications/FOHanalyzer.app
> ```
>
> or open it once, then go to **System Settings → Privacy & Security** and press
> **Open Anyway** next to the warning. Older guides say to right-click the app and choose
> *Open* — macOS 15 removed that shortcut, so on 15 and later the two routes above are the
> only ones. A Developer ID signature plus notarisation would remove the step entirely, and
> needs a paid Apple Developer account.

## Development

Needs **JDK 25+** (the current LTS; built and tested on Temurin 25) and **Maven 3.9+**.

```bash
mvn javafx:run   # run
mvn test         # test
```

`mvn test` and `mvn package` work even when `JAVA_HOME` points at an older JDK: the pom
selects an installed JDK 25+ as a toolchain and hands it to the compiler and the test JVM.
Running and packaging the app are not covered — `mvn javafx:run` reads the JavaFX jars inside
the JVM running Maven, and `jpackage` bundles whichever runtime it is invoked from — so for
those, put `JAVA_HOME` on 25 yourself:

```bash
export JAVA_HOME=$(/usr/libexec/java_home -v 25)   # macOS
```

The JUnit suites (`EngineTest`, `SignalStateTest`, `AudioDspTest`, `SettingsTest`) cover the
band math, note naming, formatting, simulation, averaging/smoothing/peak-hold/voicing, the
spectral (FFT/band/RMS) logic, and the settings store.

### Building the bundle

```bash
./scripts/package-mac.sh            # target/dist/FOHanalyzer-<version>.dmg
./scripts/package-mac.sh app-image  # just the .app — faster when iterating
```

Needs `JAVA_HOME` on JDK 25+; the script checks both `jpackage` and Maven's own JVM up front
and stops with the fix rather than producing a bundle that cannot load its own classes. The
script collects the runtime jars, renders the icon from the
in-app logo via `com.fohanalyzer.dev.IconRenderer`, and runs `jpackage`. See
[Packaging notes](#packaging-notes) for why it looks the way it does. CI runs the same script
on every push and attaches the `.dmg`; a semver tag publishes it as a release.

### Code style

The style is the Eclipse formatter profile in [`formatter/java.xml`](formatter/java.xml),
shared with the `nuusroom` project so both use one house style: tabs at width 4, braces on
their own line, and comments wrapped at 80 columns.

```bash
mvn formatter:format   # apply it
```

It is enforced, not suggested: `formatter-maven-plugin`'s `validate` goal runs in the
`validate` phase, so **any build fails if a source file is not formatted** — including
`mvn test` and `mvn package`.

One quirk worth knowing when writing comments: the profile sets `join_line_comments=false`,
so the formatter *splits* an over-long `//` line but never rejoins the remainder. A comment
wrapped for a wider margin ends up ragged, and an over-long trailing comment turns into a
deeply indented staircase. Keep `//` lines inside the 80-column budget (counting the tab
indent), and put a long comment on its own line above the statement rather than trailing it.

## How it works

| Package | Responsibility |
|---|---|
| `engine` | Frequency math, note names, formatting, signal simulation |
| `dsp` | Per-band averaging, smoothing, peak hold, stats |
| `audio` | Java Sound capture + TarsosDSP FFT and pitch detection, device enumeration |
| `ui` | JavaFX canvas rendering + render loop, app shell, control rail, preferences |
| `mcp` | Analyzer history, MCP tools, and the embedded HTTP server that serves them |
| `ui.controls` | Toggle, Segmented, Meter, SourceCard, ChannelSelect, Logo |

| Dependency | For | Licence |
|---|---|---|
| [JavaFX](https://openjfx.io) | UI toolkit and canvas | GPLv2 + Classpath Exception |
| [TarsosDSP](https://github.com/JorenSix/TarsosDSP) `core` | FFT, window functions, YIN pitch detection | **GPL-3.0** |
| [SLF4J](https://www.slf4j.org) api + simple | Logging | MIT |
| [MCP Java SDK](https://github.com/modelcontextprotocol/java-sdk) (+ Jackson, Reactor) | MCP protocol and Streamable HTTP transport | MIT (Apache-2.0) |
| [Jetty](https://jetty.org) 12 server + ee11 servlet | Hosts the MCP servlet on localhost | EPL-2.0 / **Apache-2.0** |
| JUnit 5 | Tests only | EPL-2.0 |

### Audio capture

Live input is captured from a `javax.sound.sampled.TargetDataLine` on a daemon thread
into a 16384-sample ring buffer. Each frame, the latest window is Blackman-windowed and
transformed with TarsosDSP (`be.tarsos.dsp.util.fft.FFT` + `BlackmanWindow`); per-bin
magnitude is normalised by the FFT size and converted to dBFS. Choose a live device per
source in *Preferences*; multi-channel interfaces expose a channel stepper there. The rail
keeps a read-only line naming what each source is set to. SPL metering appears when the
measurement mic is a live input, and is calibrated from *Preferences* too.

TarsosDSP is not on Maven Central; the POM adds the author's repository
(`https://mvn.0110.be/releases`) and pulls `be.tarsos.dsp:core`, which has no transitive
dependencies. **It is GPL-3.0**, which is stricter than the rest of this project's
dependency set and is what fixes the licence below.

Only the `core` module is used. The `jvm` module's `AudioDispatcher` is deliberately not
used for capture: it consumes a mono stream, which would give up the per-channel selection
this app needs on multi-channel interfaces (Scarlett 18i20, Behringer Wing, …).

### See, set, do

Every readout and control has one home, chosen by what you do with it:

- **See: the rail.** Each live readout once — the mic and solo levels and what feeds them,
  the loudest band, the SPL meter, the logged rings, and what the plot is computed with.
  Nothing in it is a control; a setting the rail depends on is shown as text (`trim
  −44.0 dB`, `LZeq · 5 min`). Clicking a logged ring locates it on the plot.
- **Set: Preferences (⌘,).** Every setting, one page per area: sources and solo trim, SPL
  calibration, Leq window, venue limit and logs, display (marker source, spectrograph), analysis
  (resolution, smoothing, averaging), the MCP server, and resetting saved settings.
- **Do: the strip above the plot.** What gets pressed during a show: RTA / Split /
  Spectro, which traces and overlays are drawn, *Capture reference*, *Detect ring*, and a
  *Reset* menu (peak hold, SPL, ring log, reference).

The header shows only the wordmark and the status (LIVE, sample rate, clock). Nothing in
Preferences is a commit step: the controls bind straight to the shared state that is
persisted anyway, so there is no OK/Cancel and nothing to apply.

<p align="center">
  <img src="docs/preferences.png" alt="The preferences window on its SPL meter page: the calibration per input, the Leq window and the venue limit" width="500">
</p>

### Saved settings

SPL calibration, the selected inputs and channels, and the analysis/view options persist
between launches via `java.util.prefs.Preferences` — no config file of our own, no
dependency. SPL calibrations are kept per interface and channel, and a calibration from a
build that had only one is moved onto the first live mic it finds. Calibration is flushed to
disk the moment it changes, since it is the expensive thing to redo; the rest ride the periodic sync plus a flush on window close.

Stored values are validated on the way in: a resolution or averaging setting the segmented
controls cannot display, or a smoothing value outside the slider's range, falls back to the
default rather than putting the UI in an unrepresentable state.

A saved `live:<device>` input is only restored if that interface is actually present —
moving between rigs is the normal case, so a missing device quietly leaves the simulated
preset selected instead of pointing at a line that cannot be opened. A channel index saved
against an 18-in interface is clamped when it reopens on a 2-in one. *Reset saved settings*
in *Preferences → General* clears everything back to defaults.

The preferences window is not resizable: dragging an edge in used to hide controls with
nothing to say they were there. Its width is fixed and its height is measured from the
content, re-measured whenever that content changes — choosing another page, or picking a
multi-channel live input that adds a channel stepper and a mono/stereo row, and the window
follows.

It remembers its position, restored onto the stage rather than the scene — what was saved
is the outer window and includes the title bar, so feeding it back into the scene would add
that bar again on every launch. A position that no longer lands on any display is ignored,
which is the normal case for a laptop carried between rigs.

### Ring-out assist

With a **live** measurement mic, *Detect ring* in the strip above the plot runs TarsosDSP's `FastYin` over
the newest audio and logs the actual ringing fundamental, rather than the band centre the
peak markers round to. Four consecutive 2048-sample blocks are estimated independently and
the median is logged, so one glitched block cannot shift the frequency you go on to notch.
The suggested cut comes from how far the loudest band stands above the mic average. The
button is hidden while the mic is a simulated preset; the rail lists the logged rings.

### MCP server

*Preferences → AI assistant (MCP)* turns on an MCP server inside the running app, at
`http://127.0.0.1:8765/mcp` by default. It is off until switched on, binds to loopback
only, and rejects requests whose `Origin` or `Host` is not local, so a web page open in a
browser cannot reach it. The section shows the setup for the assistant you pick, with the
port filled in:

- **Claude Code** — run this, then start a new session:

  ```sh
  claude mcp add --transport http fohanalyzer http://127.0.0.1:8765/mcp
  ```

- **Claude Desktop** — its config file only launches local servers over stdio, so the
  [`mcp-remote`](https://www.npmjs.com/package/mcp-remote) bridge (needs Node.js) relays to
  the URL. Open *Settings → Developer → Edit Config*, add the entry under `mcpServers`, and
  restart Claude:

  ```json
  {
    "mcpServers": {
      "fohanalyzer": {
        "command": "npx",
        "args": ["-y", "mcp-remote", "http://127.0.0.1:8765/mcp"]
      }
    }
  }
  ```

- **ChatGPT** (desktop or web) — ChatGPT calls MCP servers from OpenAI's side, so it cannot
  reach `127.0.0.1` directly. OpenAI's
  [Secure MCP Tunnel](https://developers.openai.com/api/docs/guides/secure-mcp-tunnels)
  bridges that: run `tunnel-client` on this computer with
  `--mcp-server-url http://127.0.0.1:8765/mcp`, then add the tunnel in ChatGPT under
  *Plugins → Add custom MCP server → Connection: Tunnel*. It needs a ChatGPT workspace the
  tunnel is associated with. Do not expose the port through a public tunnel instead: the
  server has no authentication, and it rejects non-local `Host` headers anyway.

It is Streamable HTTP rather than stdio because the app stays open for the whole show and
the assistant attaches to it, rather than launching it. Three read-only tools, each
returning `structuredContent` against a declared `outputSchema`:

| Tool | Returns |
|---|---|
| `get_ring_events` | Every ring logged with *Detect* this session (up to 500): frequency, note, zone, GEQ band, suggested cut |
| `get_stats_history` | Once-a-second readouts for up to the last 30 minutes, and the frequencies that were loudest most often |
| `get_band_snapshot` | The per-band mic and solo levels on screen now, and their transfer |

Every sample says whether it came from a live input or the simulator, so simulated data is
never mistaken for a measurement. The history lives in memory only and starts empty each
launch; it is independent of the rail's six-entry feedback log, which can be cleared by
hand.

### Typography

Readouts, axis labels, and badges are set in **IBM Plex Mono**; UI text is set in
**Barlow**. Both families ship in `resources/com/fohanalyzer/fonts` (OFL-1.1, licences
included) and `Fonts.install()` registers them with JavaFX before the stylesheet is applied.
Without that step the app silently fell back to Helvetica Neue and Menlo.

Barlow stands in for **Saira** — the squarish technical grotesque the design calls for —
because Saira is only published as a variable font and JavaFX 21 could not select an axis
instance. That was measured against JavaFX 21 and has not been re-checked since the move to
26 — if it now resolves a named instance, the stand-in is no longer necessary. Saira is kept
next in the CSS stack for anyone who has it installed locally.
Regular and Bold are bundled per family; the SemiBold (600) faces are available from the
upstream font projects if the headings want a lighter weight.

### Version and logging

The version in the header chip and the rail footer is read from the jar manifest's
`Implementation-Version`, which `maven-jar-plugin` writes from the POM, so what is on screen
cannot drift from what the build stamped on the bundle. A run straight from `target/classes`
has no manifest and reports `dev`.

Logging goes through SLF4J with the `simple` binding — this app writes a handful of warnings
and dev-aid lines, so a full backend buys nothing, and both artifacts are MIT rather than
adding another licence to reconcile. `simplelogger.properties` trims the output to level,
short class name, and message.

### Implementation notes

- Audio devices are enumerated once at launch; there is no hot-plug notification.
- The Blackman window comes from TarsosDSP, which uses the symmetric definition
  (`cos(2πi/(N−1))`) rather than the periodic one (`cos(2πi/N)`). At the 16384-point window
  in use the two differ by ~1 part in 16k — far below the display resolution — and the
  spectral tests hold. The FFT itself is single- rather than double-precision for the same reason.
- Broadband RMS stays hand-rolled: TarsosDSP's `SilenceDetector.soundPressureLevel` divides
  energy by the buffer length instead of its square root, so it would not agree with the RMS
  the SPL readout is calibrated against.
- The SPL meter (`dsp.LeqMeter`) is fed every captured sample on the audio thread, not the
  readout's 16384-sample RMS: an Leq is the energy of everything in the window, and a
  reading taken a few times a second would miss what falls between. Energy is kept in
  100 ms buckets for an hour, so switching the window recomputes rather than restarts. The
  Fast level is the IEC 61672 125 ms exponential average of the squared signal.
- The UI components (Toggle/Segmented/Meter) have no unit tests — those controls are trivial
  and JavaFX UI testing would add disproportionate setup. Core logic is fully tested.

### Packaging notes

The app is deliberately **not** modular. `com.fohanalyzer.Main` is a plain launcher that
calls `Application.launch` on `MainApp`, which lets JavaFX run from the classpath. That
sidesteps the usual `jlink` dead end: TarsosDSP is an automatic module, and `jlink` refuses
to link those, so a modular build would have needed a synthesised `module-info` for a
third-party jar.

Because the app is non-modular, `jpackage` cannot infer what the runtime needs, so the
modules are listed explicitly. Two are easy to miss: **`java.desktop`** carries
`javax.sound.sampled`, without which there is no audio capture at all, and **`java.prefs`**
backs the saved settings. The resulting image is 7 modules, ~79 MB, giving an 88 MB `.app`
that compresses to a ~37 MB `.dmg`.

Two macOS specifics the script handles:

- **Microphone usage description.** macOS 10.14+ denies mic access unless `Info.plist` says
  why the app wants it. `jpackage` on JDK 25 writes a generic sentence and offers no flag for
  arbitrary keys, so the script rewrites the key with the real reason — that text is the
  prompt the user has to agree to.
- **Re-signing.** Editing `Info.plist` invalidates the ad-hoc signature `jpackage` applies,
  and arm64 macOS will not launch an unsigned bundle, so the script re-signs ad-hoc
  afterwards.

`jpackage` also takes only a numeric `X[.Y[.Z]]` app version and rejects a `-SNAPSHOT`
suffix, so the script hands it the stripped number and renames the `.dmg` back afterwards —
the file still says which build it came from.

The icon is rendered from the same `Logo` vector used in the header, at every size
`iconutil` wants, rather than downscaled from one bitmap — the bars are thin and resampling
turns the 16px variant to mush. It is also where [`docs/logo.png`](docs/logo.png) comes from.

### Dev aids

**CSS hot reload.** `FOH_DEV=true mvn javafx:run` watches
`src/main/resources/com/fohanalyzer/theme.css` and re-applies it to the running window on
save, so padding/colour/font work does not need a restart. Off by default — no watcher
thread exists in a normal run.

It reloads by copying the stylesheet to a fresh temp file and pointing the scene at that.
JavaFX keys its parsed-stylesheet cache on the URL string, so re-adding the same path — even
after `clear()` — can hand back the stale parse; a filename it has never seen sidesteps the
cache instead of relying on undocumented invalidation.

**Render probe.** `PROBE=true mvn javafx:run` boots the app, snapshots the window at twice
its size to `target/probe-full.png` after ~2 s, and exits — handy for headless visual checks.
Pass a number for a longer delay (`PROBE=20`), e.g. to snapshot *after* a hot reload, and
`PROBE_PREFS=<page>` to also snapshot that Preferences page (0 is Sources) to
`target/probe-prefs.png`.

**Demo mode.** `FOH_DEMO=true` starts with a show in progress instead of the stored settings
and real inputs: named live inputs, a calibrated SPL meter partway through its window, two
logged rings, one of them building on the mic, a reference, and a venue limit with half an hour of Leq behind it, in the split
view. The screenshots in this file and on the website are
`FOH_DEMO=true PROBE=13 PROBE_PREFS=1 mvn -q javafx:run`, with the main shot cropped to
2732×1640.

## Licence

**GPL-3.0-or-later** — see [LICENSE](LICENSE). The choice is dictated by
[TarsosDSP](https://github.com/JorenSix/TarsosDSP), which is GPL-3.0: linking against it
means anything distributed here has to be GPL-compatible too.

The bundled fonts are **not** covered by that licence and keep their own:
IBM Plex Mono (© IBM Corp.) and Barlow (© The Barlow Project Authors) are both
[SIL Open Font License 1.1](https://openfontlicense.org), with the licence texts included
in `src/main/resources/com/fohanalyzer/fonts`. The OFL permits bundling them with an
application regardless of that application's own licence.
