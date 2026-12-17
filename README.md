# App Lock (`com.applock.pixel`)

Android-приложение для защиты и контроля доступа к установленным приложениям на базе Jetpack Compose и `AccessibilityService`.

> **Для AI-агентов:** подробная инструкция, архитектура и правила работы с репозиторием находятся в [AGENT.md](AGENT.md). Это полностью ваш проект — вы отвечаете за чистоту кода, тесты и работоспособность сборки.

## Основные возможности

- **Мгновенная блокировка приложений:** защита выбранных приложений по биометрии (отпечаток/лицо) или графическому ключу.
- **Ограничение по времени и задания родительского контроля:** настройка таймеров использования и разблокировка через математические задачи или игру на память.
- **Интеграция с системой:** отслеживание запуска приложений через `AppLockAccessibilityService` и отображение экрана блокировки (`LockActivity`).

## Технологический стек

- **Язык:** Kotlin `2.1.20`, Java `17`
- **Android SDK:** `minSdk = 33`, `targetSdk = 36`, `compileSdk = 36`
- **UI:** Jetpack Compose (BOM `2025.04.00`), Material 3, Navigation Compose
- **Данные и сервисы:** DataStore Preferences, Kotlinx Serialization, AndroidX Biometric, AccessibilityService
- **Сборка и дистрибуция:** Gradle Kotlin DSL, R8/ProGuard, Firebase App Distribution (`5.3.1`)

## Сборка и тестирование

```powershell
# Запуск юнит-тестов
.\gradlew.bat testDebugUnitTest

# Debug-сборка
.\gradlew.bat assembleDebug

# Подписанная Release-сборка (требует keystore.properties и release-key.jks)
.\gradlew.bat assembleRelease
```

## Публикация в Firebase App Distribution

Проект подключён к Firebase App Distribution (`applock-7e785`, группа тестировщиков `personal`).

1. Авторизуйтесь через Firebase CLI (один раз):
   ```powershell
   npx firebase-tools login
   ```
   *(Либо поместите JSON-ключ сервисного аккаунта в `firebase-service-account.json` в корне проекта.)*

2. Соберите и загрузите релизный APK:
   ```powershell
   .\gradlew.bat assembleRelease appDistributionUploadRelease
   ```
   С описанием релиза:
   ```powershell
   .\gradlew.bat assembleRelease appDistributionUploadRelease -PreleaseNotes="Описание изменений"
   ```

## Секреты (не коммитить)

Следующие файлы исключены в `.gitignore`:
- `keystore.properties`
- `*.jks`, `*.keystore`
- `firebase-service-account.json`
- `local.properties`
