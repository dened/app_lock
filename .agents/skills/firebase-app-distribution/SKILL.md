---
name: firebase-app-distribution
description: >-
  Publish a signed release APK of App Lock (com.applock.pixel) to Firebase App Distribution.
  Use this skill when the user asks to publish, deploy, release, or upload the Android app to Firebase.
---

# Firebase App Distribution Release

Publishes a signed release APK of `com.applock.pixel` to Firebase project `applock-7e785` (tester group `personal`).

## Pre-flight Checks

1. **Release signing files**: Verify `keystore.properties` and `release-key.jks` exist in the repository root.
2. **Firebase authentication**: Verify either `firebase-service-account.json` exists in the repository root or a Firebase CLI session exists at `$env:USERPROFILE\.config\configstore\firebase-tools.json`.
   - If neither is present, authenticate once via `npx firebase-tools login`.
3. **Version bump**: `versionCode` in [version.properties](../../version.properties) is automatically incremented on release builds (`assembleRelease`, `bundleRelease`, `appDistributionUploadRelease`); pass `-PskipVersionBump=true` to skip bumping, and update `VERSION_NAME` in [version.properties](../../version.properties) when changing the release version name.

## Steps

1. Run unit tests, build the signed release APK (with R8/ProGuard), and upload to Firebase App Distribution:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleRelease appDistributionUploadRelease
   ```
   To include custom release notes:
   ```powershell
   .\gradlew.bat testDebugUnitTest assembleRelease appDistributionUploadRelease -PreleaseNotes="Описание изменений"
   ```
   > **Windows sandbox note:** `gradlew.bat` requires access to `JAVA_HOME` (outside the workspace) and `appDistributionUploadRelease` requires network access and Firebase credentials in `%USERPROFILE%`. Run the command with `BypassSandbox: true` if sandboxed execution cannot access `JAVA_HOME` or network.

## Validation

- Confirm the command exits with code `0` and prints `BUILD SUCCESSFUL`.
- Extract and share the **Firebase Console** release URL and **tester sharing** URL printed under `> Task :app:appDistributionUploadRelease`.
