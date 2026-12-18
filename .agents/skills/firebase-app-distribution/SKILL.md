---
name: firebase-app-distribution
description: >-
  Publish a signed release APK of App Lock (com.applock.pixel) to Firebase App Distribution.
  Use this skill when the user asks to publish, deploy, release, or upload the Android app to Firebase.
---

# Firebase App Distribution Release

Публикация выполняется строго одним скриптом (без ручных шагов):

```powershell
python .agents/scripts/release.py
```

> **Windows sandbox note:** запускай с `BypassSandbox: true`, так как внутри скрипта вызываются `gradlew.bat` (нужен `JAVA_HOME`) и `appDistributionUploadRelease` (нужна сеть и учётные данные Firebase).
