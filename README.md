# Aurora EQ

[![Release](https://img.shields.io/github/v/release/xi-mobiles/aurora-eq)](https://github.com/xi-mobiles/aurora-eq/releases)
[![Build](https://github.com/xi-mobiles/aurora-eq/actions/workflows/build_pull_request.yml/badge.svg)](https://github.com/xi-mobiles/aurora-eq/actions/workflows/build_pull_request.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

Aurora EQ is an Android system-wide audio equalizer with a liquid-glass
interface. It attaches a configurable processing chain to the shared output
audio session through an Android foreground service.

The app does not read on-screen content or provide an online account service.
Audio and preset configuration stay on the device unless the user explicitly
exports a preset or app log.

## Features

- Configure preamp, HPF, sub shelf, 31-band EQ, air shelf, LPF, compressor,
  limiter, output gain, spatial processing, and Android media volume.
- Enable or bypass each processing stage independently, with linked or
  independent left/right controls where supported.
- Reset all live processing stages to their defaults without changing system
  volume or saved presets.
- Keep processing active through a foreground service and show engine attachment
  and device capability status in Settings, with a resume action when needed.
- Save, rename, delete, apply, share, import, and export full signal-chain JSON
  presets.
- Import [AutoEq](https://github.com/jaakkopasanen/AutoEq) headphone correction
  presets (ParametricEQ or GraphicEQ text), converted onto the 31-band EQ with
  the AutoEq preamp kept for headroom. Imported presets carry an "AutoEq" label
  in the Presets list, and the last applied preset (manual, automatic profile,
  or automation) is marked "Active".
- Built-in genre curves (Flat, Bass, Vocal, Jazz, Classic, Rock, Pop) in the
  EQ menu: they set only the EQ bands plus preamp compensation, never the
  other stages (Presets stays for full-chain user/AutoEq snapshots). The
  active genre is marked and unmarks when a band is edited manually.
- Autopilot EQ (optional, off by default, toggle in the EQ menu): band gains
  adapt within ±3 dB to the live output spectrum (Visualizer on session 0;
  needs microphone permission, no audio is recorded or stored). The EQ menu
  shows the effective gain and live offset under each band; offsets are never
  saved into your curve, and turning it off restores your own curve.
  Some devices do not expose the output mix; then autopilot reports no signal
  and leaves your curve untouched.
- Automatic profiles: assign a preset per app detected playing (media session,
  needs notification access), applied with debounce when the playing app
  changes.
- Toggle the EQ stage from a Quick Settings tile or home-screen widget without
  opening the app.
- Persist the live signal-chain configuration locally in app storage.
- Export the local app-owned log for troubleshooting; it is not uploaded
  automatically.
- Open the Aurora EQ GitHub Releases page to check for manual updates.

HPF, LPF, and shelf stages are implemented as gain contours blended into the
31-band EQ because Android does not provide the required native filter effects
to a non-root application. System-wide processing is best-effort through audio
session 0, so coverage varies by device, Android version, manufacturer, and
audio path. Dynamics Processing stages require a compatible device; Spatial
uses the platform Virtualizer where available.

## Automation intents

Tasker, MacroDroid, and similar automation apps can control Aurora EQ with
broadcast intents, including while the UI is closed:

| Action | Extras | Effect |
| --- | --- | --- |
| `com.auroraeq.app.APPLY_PRESET` | `preset_name` (String) | Applies the saved preset with that name (case-insensitive) |
| `com.auroraeq.app.SET_EQ_ENABLED` | `enabled` (Boolean) | Enables or disables the EQ stage |
| `com.auroraeq.app.TOGGLE_EQ` | — | Toggles the EQ stage |

In Tasker: *Send Intent* with action `com.auroraeq.app.APPLY_PRESET`, target
*Broadcast Receiver*, and extra `preset_name:HD 600`. Via adb:

```sh
adb shell am broadcast -a com.auroraeq.app.APPLY_PRESET --es preset_name "HD 600"
adb shell am broadcast -a com.auroraeq.app.SET_EQ_ENABLED --ez enabled false
adb shell am broadcast -a com.auroraeq.app.TOGGLE_EQ
```

The receiver is exported so automation apps can reach it. Its surface is
deliberately minimal: only apply-preset-by-name and EQ on/off/toggle — it
cannot read presets or settings, change gains, or touch other stages. Any
app on the device can send these broadcasts; that is the tradeoff of
automation support.

## Permissions and privacy

Aurora EQ uses the `MODIFY_AUDIO_SETTINGS` audio permission, vibration,
notification, and foreground-service permissions for its audio processing
service. The audio permission is required for Android to create the platform
effects used by the processing chain. It does not request an
Accessibility Service and does not read screen text or collect personal data.

The `INTERNET` permission is used for exactly one thing: when the user taps
**Check for updates** in Settings, the app queries the GitHub Releases API
(`api.github.com/repos/xi-mobiles/aurora-eq/releases`) once to compare the
newest release on the chosen update channel (Stable, or Beta including dev
prereleases) with the installed one. No other feature uses the
network, nothing is checked in the background, and no personal data is sent.

Preset JSON files exported through Android's file picker contain audio-stage
settings. Protect exported files if they contain sensitive listening
configuration.

The optional app log export contains bounded app-owned events plus device and APK
metadata. It does not include preset contents, tap coordinates, credentials, or
system-wide logcat. Export is explicit and stays in memory until the user saves
the text file through Android's file picker.

## Requirements

For users:

- Android 8.0 or newer (API 26+).
- Notification permission recommended for visible service status.

For development:

- JDK 24.
- Android SDK platform 37.
- Android SDK Build Tools installed and available to Gradle.
- Node.js and npm for release tooling.

## Build and run

Clone the repository and build the debug APK:

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/AuroraEQ-debug.apk
```

The debug application ID is `com.auroraeq.app.debug`. Install it from Android
Studio or with a connected device:

```bash
./gradlew :app:installDebug
```

Development Gradle commands use the persistent daemon for faster repeat runs.

## Verification

For Kotlin/source-only changes, run the focused JVM test task:

```bash
./gradlew :app:testDebugUnitTest
```

The JVM tests cover diagnostics, preset validation, UI helpers, and other pure
application logic. When a change affects Android resources, dependency
resolution, or packaging, also run the relevant build task:

```bash
./gradlew :app:assembleDebug
```

Add or update tests alongside behavior changes.

## Releases

Releases use Conventional Commits and semantic-release:

```text
dev  ──> prerelease
main ──> stable release
```

The release pipeline:

1. Calculates the next version from commit messages.
2. Updates `app/gradle.properties` and the changelog.
3. Builds and signs `AuroraEQ-<version>.apk`.
4. Publishes the APK, detached signature, and release metadata to GitHub.

The app does not update itself silently. The **Check for updates** action
in Settings queries the GitHub Releases API once and reports whether a newer
version exists on the chosen channel (Stable | Beta); **Download & install**
then downloads the release APK in-app with progress and opens the system
installer, where the user confirms. The release page stays available too. [Obtainium](https://github.com/ImranR98/Obtainium) users can add
this repository (`https://github.com/xi-mobiles/aurora-eq`) as a GitHub source;
release APK assets are named `AuroraEQ-<version>.apk`. `app-release.json` is published metadata for release tooling and
distribution records; the app does not fetch or parse it.

Release builds require the configured Android signing keystore and release
secrets. See [docs/releasing.md](docs/releasing.md) for the complete release
process and local verification commands.

The release repository is declared by `release.repository` in
`gradle.properties`.

## Contributing

Development happens on the `dev` branch. For substantial changes, open an issue
before implementation, keep commits focused, use Conventional Commit messages,
and include tests and verification details in the pull request.

See [CONTRIBUTING.md](CONTRIBUTING.md) for the contribution guidelines.

## License

See [LICENSE](LICENSE).