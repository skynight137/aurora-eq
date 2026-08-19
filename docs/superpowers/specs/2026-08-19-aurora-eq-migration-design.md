# Aurora EQ Migration Design

## Goal

Complete the migration of the archived `aurora-eq` Android application onto the
current `auto-click` template base, preserving Aurora EQ's audio-processing
product behavior while aligning app identity, manual update support, and app-log
export with the current template's release and diagnostics conventions.

## Scope

The implementation continues from commit range
`b9150d73045344d57bf0228a91c20f6f62f6b88d..HEAD`. This migration was completed
on 2026-08-19; the specification remains as the historical design record.

In scope:

- Verify and normalize the Android application identity as `com.auroraeq.app`.
- Set the application version to `1.0.0` for the requested baseline release.
- Preserve the debug suffix as `com.auroraeq.app.debug`.
- Preserve Aurora EQ's audio engine, foreground service, Compose UI, preset
  storage, and local-only data model.
- Provide a manual **Check for updates** action that opens the configured
  GitHub Releases page.
- Provide an **Export log** action using Android's share sheet and a
  `FileProvider` content URI.
- Preserve the app-log privacy boundary and bounded local storage.
- Update tests and documentation affected by the migration.

Out of scope:

- Reintroducing Auto Click accessibility-service or floating-overlay features.
- Automatic update downloads, APK installation, or release API parsing.
- A backend, account system, telemetry service, Crashlytics integration, or
  system-wide logcat export.
- Rewriting Aurora EQ's audio-processing architecture.
- Changing preset schema or audio-stage behavior unless required to complete
  the migration safely.

## Design

### Migration boundary

The current repository is the target base. Aurora EQ code remains the product
implementation, and template infrastructure is reused only where it supplies
build, release, verification, and support patterns. Package names, imports,
manifest declarations, resource references, release configuration, and
documentation must agree on the Aurora EQ identity.

The accessibility-service and overlay portions of the Auto Click template are
not part of Aurora EQ and must not be restored.

### Application identity and release configuration

- The Android namespace and application ID are `com.auroraeq.app`.
- Debug builds use the existing `.debug` application ID suffix.
- The baseline version is `1.0.0`.
- Release URLs are generated from the validated `release.repository` Gradle
  property and exposed through `BuildConfig`.
- The APK and release documentation use Aurora EQ naming consistently.

### Manual update flow

The Settings screen opens `BuildConfig.RELEASE_PAGE_URL` with
`Intent.ACTION_VIEW`. This keeps update selection and APK installation under
the user's control. If no activity can handle the URI, the UI shows a
user-facing Toast. No network client or in-app updater is added.

### App-log export flow

`AppLog` initializes in `EqApplication` and writes app-owned entries to a
rotating file in private storage. Settings obtains the current log file,
creates a content URI using the Aurora EQ `FileProvider`, and starts a chooser
with:

- `Intent.ACTION_SEND`
- MIME type `text/plain`
- `Intent.EXTRA_STREAM` containing the content URI
- `Intent.FLAG_GRANT_READ_URI_PERMISSION`

If no log exists, the UI shows a short Toast rather than launching an empty
share operation. The exported content remains bounded and excludes preset
contents, tap coordinates, credentials, and system-wide logcat.

## Verification

The implementation must add or update focused JVM tests for pure log/export
behavior and any changed configuration helpers. It must run:

```bash
source .bin/env.sh
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Resource, manifest, dependency, or packaging changes require the debug APK
build in addition to unit tests. Verification must confirm the final package
and version values from the generated build artifacts or Gradle output.