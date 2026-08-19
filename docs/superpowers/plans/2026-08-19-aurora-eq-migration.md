# Aurora EQ Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Complete the `aurora-eq` migration on the current `auto-click` base with
the exact Aurora EQ identity/version and verified manual update and share-sheet
log-export flows.

**Architecture:** Keep Aurora EQ's existing Compose/audio-service architecture.
Reuse the template's declarative Gradle/release conventions only for identity,
release-page configuration, and diagnostics support. Keep update handling
manual and keep log sharing behind the existing app-private `FileProvider`.

**Tech Stack:** Kotlin, Gradle Kotlin DSL, Android SDK 37, Jetpack Compose
Material 3, Android `FileProvider`, JVM unit tests with JUnit/Robolectric.

**Spec:** `docs/superpowers/specs/2026-08-19-aurora-eq-migration-design.md`

**Status:** Completed on 2026-08-19. The migration identity, manual support
flows, local diagnostic boundary, tests, and documentation were verified
against the current repository state.

## Global Constraints

- Application ID and namespace must be `com.auroraeq.app`.
- Debug builds must retain the `.debug` suffix, producing `com.auroraeq.app.debug`.
- The baseline version must be `1.0.0`.
- Check for updates must open the configured GitHub Releases page manually.
- Export log must use the Android share sheet with a read-only `FileProvider` URI.
- Do not restore Auto Click accessibility-service or floating-overlay behavior.
- Do not add an updater API, backend, account system, telemetry, Crashlytics, or system logcat export.
- Preserve the local-only privacy boundary: no preset contents, tap coordinates, credentials, or system-wide logcat in exported logs.
- Source the repository environment helper before Gradle verification.

---

## Task 1: Audit the partial migration and lock the identity contract

**Files:**
- Inspect: `b9150d73045344d57bf0228a91c20f6f62f6b88d..HEAD`
- Modify only if the audit finds drift: `app/build.gradle.kts`
- Modify only if the audit finds drift: `app/gradle.properties`
- Modify only if the audit finds drift: `app/src/main/AndroidManifest.xml`
- Modify only if the audit finds drift: `gradle.properties`
- Modify only if the audit finds drift: `README.md`
- Modify only if the audit finds drift: `docs/README.md`
- Modify only if the audit finds drift: `docs/releasing.md`

**Interfaces:**
- Consumes: the approved spec and the current partial migration.
- Produces: a consistent identity/version/release configuration for later tests.

- [x] **Step 1: Scan for template identity and unsupported Auto Click remnants**

Run:

```bash
rg -n -i \
  'com\.autoclick|Auto Click|AccessibilityService|FloatingButtonService|dispatchGesture|applicationId|namespace|versionName|release.repository|RELEASE_PAGE_URL|Aurora EQ|auroraeq' \
  app README.md docs gradle.properties app/gradle.properties settings.gradle.kts
```

Expected: all application references are Aurora EQ references; no Auto Click
service/overlay implementation remains in the app; any generic template
references are limited to historical/design documentation.

- [x] **Step 2: Verify the exact Gradle identity and version values**

Confirm these declarations exist:

```kotlin
android {
    namespace = "com.auroraeq.app"

    defaultConfig {
        applicationId = "com.auroraeq.app"
        versionName = version.toString()
    }
}
```

And confirm `app/gradle.properties` contains exactly:

```properties
version = 1.0.0
```

If any value differs, update only the affected declaration and preserve the
existing debug suffix and release signing behavior.

- [x] **Step 3: Verify manifest/provider identity**

Confirm `app/src/main/AndroidManifest.xml` uses `.EqApplication`, `.MainActivity`,
`.service.GlobalEqService`, and the provider authority
`com.auroraeq.app.fileprovider`. Confirm `app/src/main/res/xml/file_paths.xml`
exposes only the intended `logs/` and `exports/` paths.

- [x] **Step 4: Run the configuration-only Gradle check**

Run:

```bash
source .bin/env.sh
./gradlew :app:tasks --no-daemon
```

Expected: Gradle evaluates successfully without release-signing errors for a
non-release task.

- [x] **Step 5: Commit the audit/configuration result**

If changes were required:

```bash
git add app/build.gradle.kts app/gradle.properties app/src/main/AndroidManifest.xml \
  gradle.properties README.md docs/README.md docs/releasing.md
git commit -m "chore: align Aurora EQ migration identity"
```

If no changes were required, record the audit result in the implementation
handoff and do not create an empty commit.

## Task 2: Make manual update and log-share actions testable

**Files:**
- Create if needed: `app/src/main/java/com/auroraeq/app/util/SupportIntents.kt`
- Modify: `app/src/main/java/com/auroraeq/app/presentation/settings/SettingsScreen.kt`
- Test: `app/src/test/java/com/auroraeq/app/util/SupportIntentsTest.kt`

**Interfaces:**
- Consumes: `BuildConfig.RELEASE_PAGE_URL`, `AppLog.currentLogFile()`, and the
  existing `com.auroraeq.app.fileprovider` authority.
- Produces: pure intent builders that the Settings UI invokes:
  `buildReleasePageIntent(url: String): Intent` and
  `buildLogShareIntent(uri: Uri): Intent`.

- [x] **Step 1: Write failing intent-builder tests**

Create focused JVM tests with assertions equivalent to:

```kotlin
class SupportIntentsTest {
    @Test
    fun `release intent opens configured page`() {
        val intent = buildReleasePageIntent("https://github.com/example/aurora-eq/releases")

        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals(
            Uri.parse("https://github.com/example/aurora-eq/releases"),
            intent.data,
        )
    }

    @Test
    fun `log share intent carries a read-only text attachment`() {
        val uri = Uri.parse("content://com.auroraeq.app.fileprovider/logs/current")
        val intent = buildLogShareIntent(uri)

        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("text/plain", intent.type)
        assertEquals(uri, intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
```

Use the repository's existing Android/JVM test conventions if the test
environment requires an explicit `@Config` or Android parcelable compatibility
helper.

- [x] **Step 2: Run the focused tests to confirm the missing interface**

Run:

```bash
source .bin/env.sh
./gradlew :app:testDebugUnitTest --tests com.auroraeq.app.util.SupportIntentsTest
```

Expected: FAIL because the builders do not exist yet, or because the current
implementation does not expose the required contract.

- [x] **Step 3: Implement the minimal builders**

Add the smallest pure functions needed:

```kotlin
fun buildReleasePageIntent(url: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(url))

fun buildLogShareIntent(uri: Uri): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
```

Do not put context access, Toasts, or file lookup into this utility.

- [x] **Step 4: Route Settings through the builders**

In `SettingsScreen.kt`:

- Replace the inline release `Intent` construction with
  `buildReleasePageIntent(BuildConfig.RELEASE_PAGE_URL)`.
- Preserve the existing `try/catch` and Toast for browsers that cannot handle
  the URI.
- Replace the inline log-share `Intent` construction with
  `buildLogShareIntent(uri)`.
- Preserve the existing no-log Toast and `Intent.createChooser(...)`.
- Preserve the exact Aurora EQ `FileProvider` authority.

- [x] **Step 5: Run the focused tests again**

Run:

```bash
source .bin/env.sh
./gradlew :app:testDebugUnitTest --tests com.auroraeq.app.util.SupportIntentsTest
```

Expected: PASS.

- [x] **Step 6: Commit the support-flow seam**

```bash
git add app/src/main/java/com/auroraeq/app/util/SupportIntents.kt \
  app/src/main/java/com/auroraeq/app/presentation/settings/SettingsScreen.kt \
  app/src/test/java/com/auroraeq/app/util/SupportIntentsTest.kt
git commit -m "feat: verify Aurora EQ support intents"
```

## Task 3: Verify and harden local app-log behavior

**Files:**
- Modify only if tests expose a real gap: `app/src/main/java/com/auroraeq/app/util/AppLog.kt`
- Test: `app/src/test/java/com/auroraeq/app/util/AppLogTest.kt`
- Inspect: `app/src/main/java/com/auroraeq/app/EqApplication.kt`
- Inspect: `app/src/main/res/xml/file_paths.xml`

**Interfaces:**
- Consumes: `AppLog.init(Context)`, `AppLog.i/w/e/crash(...)`, and
  `AppLog.currentLogFile()`.
- Produces: a bounded app-private log file shareable through the Settings
  share intent without exposing unrelated app-private files.

- [x] **Step 1: Write tests for initialization and privacy boundaries**

Add tests that verify:

1. After initializing with a temporary/Robolectric application context,
   `AppLog.currentLogFile()` is null until an entry is written.
2. A normal entry creates a file under the app-private `files/logs/` directory.
3. The file includes the app-owned message and level/tag format.
4. The file does not contain preset JSON or credentials when those strings are
   not passed to `AppLog`.
5. `file_paths.xml` does not expose the entire files directory; only `logs/`
   and `exports/` are configured.

Reset or isolate the singleton state between tests using the repository's
existing test strategy; do not add a production reset API solely for tests.
If the singleton prevents reliable isolation, make the smallest package-visible
test seam and document why it is needed.

- [x] **Step 2: Run the new log tests before implementation changes**

Run:

```bash
source .bin/env.sh
./gradlew :app:testDebugUnitTest --tests com.auroraeq.app.util.AppLogTest
```

Expected: PASS if the current implementation already satisfies the contract;
otherwise FAIL at the first unmet assertion.

- [x] **Step 3: Fix only demonstrated log gaps**

If a test fails, preserve these invariants while fixing it:

- Maximum current log size remains bounded by the existing rotation policy.
- Logging failures never crash the app.
- `init` remains idempotent.
- Crash logging still chains to the platform default uncaught-exception
  handler.
- No system logcat collection is introduced.

- [x] **Step 4: Run the full JVM test suite**

Run:

```bash
source .bin/env.sh
./gradlew :app:testDebugUnitTest
```

Expected: PASS for all existing Aurora EQ tests plus the new log/export tests.

- [x] **Step 5: Commit only if log code/tests changed**

```bash
git add app/src/main/java/com/auroraeq/app/util/AppLog.kt \
  app/src/test/java/com/auroraeq/app/util/AppLogTest.kt \
  app/src/main/res/xml/file_paths.xml
git commit -m "test: verify Aurora EQ app log export boundary"
```

## Task 4: Normalize documentation and verify the packaged artifact

**Files:**
- Modify: `README.md`
- Modify: `docs/README.md`
- Modify if needed: `docs/releasing.md`
- Modify if needed: `replit.md`
- Inspect: `app/build.gradle.kts`
- Inspect: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: the finalized build/release configuration and support flows.
- Produces: documentation that accurately describes Aurora EQ 1.0.0 and its
  manual update/share behavior.

- [x] **Step 1: Scan documentation for stale template claims**

Run:

```bash
rg -n -i \
  'Auto Click|auto-click|com\.autoclick|Accessibility Service|floating button|overlay|automatic updater|system logcat|app log|Check for updates|1\.0\.0|com\.auroraeq\.app' \
  README.md docs replit.md
```

Remove or correct only stale claims. Keep the documented privacy boundary and
manual APK installation flow.

- [x] **Step 2: Build the debug artifact**

Run:

```bash
source .bin/env.sh
./gradlew :app:assembleDebug
```

Expected: successful build with an Aurora EQ debug APK under
`app/build/outputs/apk/debug/`.

- [x] **Step 3: Verify package and version metadata**

Run:

```bash
apkanalyzer manifest application-id app/build/outputs/apk/debug/*.apk
apkanalyzer manifest version-name app/build/outputs/apk/debug/*.apk
```

Expected:

```text
com.auroraeq.app.debug
1.0.0
```

If `apkanalyzer` is unavailable, use the Android SDK's equivalent package
inspection command and record the exact command/output used.

- [x] **Step 4: Run formatting and final tests**

Run:

```bash
source .bin/env.sh
./gradlew :app:spotlessCheck :app:testDebugUnitTest
```

Expected: formatting and all JVM tests pass.

- [x] **Step 5: Commit documentation and final migration state**

```bash
git add README.md docs/README.md docs/releasing.md replit.md
git commit -m "docs: finalize Aurora EQ migration guidance"
```

If no documentation changed, do not create an empty commit.

## Final completion checklist

- [x] `com.auroraeq.app` is the release identity and
  `com.auroraeq.app.debug` is the debug identity.
- [x] Version is exactly `1.0.0`.
- [x] No Auto Click accessibility/overlay behavior was restored.
- [x] Check for updates opens the configured releases page and fails with a
  user-facing Toast when no handler exists.
- [x] Export log opens a chooser with a `text/plain` read-only content URI.
- [x] No-log export shows a user-facing Toast.
- [x] Log storage remains local, bounded, and limited to app-owned events.
- [x] `:app:testDebugUnitTest` passes.
- [x] `:app:assembleDebug` passes.
- [x] `:app:spotlessCheck` passes.
- [x] The generated APK reports package `com.auroraeq.app.debug` and version
  `1.0.0`.