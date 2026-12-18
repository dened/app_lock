## Unreleased

### Changed

- Replaced `CHANGELOG.jsonc` with `CHANGELOG.md` using `## Unreleased` and
  categorized subsections (`Added`, `Behaviour changes`, `Changed`, `Fixed`,
  `Documentation`, `Performance`, `Platforms`).
- Updated `.agents/hooks/changelog-reminder.py` to classify repository changes
  into `## Unreleased` subsections, and removed
  `.agents/hooks/append-changelog.py`.
- Added single-command release script `.agents/scripts/release.py` to compute
  minor/patch version bumps from `## Unreleased`, update `CHANGELOG.md` and
  `version.properties`, run tests/build/upload, and commit release metadata.
- Updated `app/build.gradle.kts` to automatically read Firebase App
  Distribution release notes for `VERSION_NAME` from `CHANGELOG.md`.

### Documentation

- Updated `.agents/skills/firebase-app-distribution/SKILL.md` and `AGENT.md`
  for the single-command release workflow.

## 1.0.1 - 2026-12-18

### Added

- Adaptive math practice (`MathFactProgress`, weighted problem selection in
  `MathProblemGenerator`) and updated math challenge UI in
  `MathChallengeScreen`.
- Game launch controls in `SettingsTab`, `MainActivity`, and `LockActivity`,
  with unit and instrumentation tests (`MathChallengeScreenTest`,
  `MathProblemGeneratorTest`).
- Global lock master switch (`lockingEnabled`, default `false`) with
  `MasterLockSwitchBanner`, session reset on `ON_STOP`, and bypass of parent
  authentication when locking is disabled.

### Changed

- Automated `versionCode` increment in `version.properties` on release builds
  (`assembleRelease`, `bundleRelease`, `appDistributionUploadRelease`).

### Fixed

- Timed lock session tracking for Google Gemini (`ForegroundPackageResolver`,
  retaining active session across `googlequicksearchbox` windows, ignoring
  `VolumeDialog`, and handling `assistant.surfaces.voice`).

## 1.0.0 - 2026-12-17

Initial release of App Lock (`com.applock.pixel`).

### Added

- Instant app lock via biometric prompt or 3x3 pattern lock (`LockActivity`,
  `BiometricPatternLockScreen`) and timed parental control with math and
  memory challenges (`MathChallengeScreen`, `MemoryChallengeScreen`).
- `AppLockAccessibilityService` and `UsageTimerManager` for foreground package
  detection, per-app timers, and Google Gemini (`com.google.android.apps.bard`)
  resolution.
- Configurable settings in `SettingsTab` (math addend limits/counts, memory
  grid dimensions with `🎁` bonus tile on odd counts, edge-to-edge layout with
  `WindowInsets.safeDrawing`).
- Release signing configuration, R8/ProGuard minification, Firebase App
  Distribution, Firebase Analytics, and Crashlytics (`AppDiagnostics`).
