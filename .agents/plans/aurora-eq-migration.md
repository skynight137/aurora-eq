# Aurora EQ migration plan

---

Version: 1.0
Last updated: 2026-08-19
Status: In progress
Owner: Replit Agent

---

## Problem

The current repository is based on the Auto Click Android template, while the
desired product is the archived Aurora EQ application. The migration must keep
the template's release hygiene and support utilities without leaving Auto Click
identity or behavior in the shipped app.

## Proposed solution

1. Replace the template app source and resources with the archived Aurora EQ
   source, preserving the current repository's Gradle, release, signing, and
   verification infrastructure.
2. Move the archived package to `com.auroraeq.app`, update app labels and
   provider authorities, and set the release version to `1.0.0`.
3. Add the template's manual release-page update action and bounded diagnostic
   export to Aurora EQ Settings, using Aurora EQ release metadata and app
   identity.
4. Add focused unit coverage for identity/configuration and diagnostic export
   behavior, then run formatting and the debug unit test suite.

## Non-goals

- No automatic APK installation or background updater.
- No server, account, analytics, or cloud audio/preset sync.
- No system-wide logcat capture or preset contents in exported diagnostics.
- No replacement of Aurora EQ's audio engine or UI design.

## Acceptance criteria

### Identity and release

- Given a release build, when its manifest is inspected, then the application
  ID is `com.auroraeq.app`.
- Given the project version is read by Gradle, then it resolves to `1.0.0`.
- Given the app is displayed to a user, then its label is Aurora EQ rather than
  Auto Click.

### Migration

- Given the app starts, when the launcher activity is opened, then Aurora EQ's
  main navigation and audio service are used.
- Given the archived package is no longer present, then all app-owned source
  references resolve through `com.auroraeq.app`.

### Update and log features

- Given the user opens Aurora EQ Settings and chooses Check for updates, when a
  browser is available, then the Aurora EQ GitHub Releases page opens.
- Given the user chooses Export app log, when a destination is selected, then a
  text report is written containing bounded app events and device/APK metadata.
- Given the diagnostic report is exported, then it excludes preset contents,
  system-wide logcat, and URL credentials.
- Given the destination cannot be written or no browser can handle the action,
  then the app shows a recoverable error and remains usable.

## Verification

- Run Spotless checks.
- Run `:app:testDebugUnitTest`.
- Run a debug APK assembly when resources or manifest changes require packaging
  verification.