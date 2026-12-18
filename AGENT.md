# AGENT.md — Инструкция для AI-агентов

> **Зона ответственности:** Это полностью твой проект. Ты несёшь полную ответственность за чистоту архитектуры, качество и читаемость кода, отсутствие регрессий и постоянную работоспособность сборки и тестов. Относись к кодовой базе как владелец: не оставляй мёртвого кода, дублирования, сломанных тестов или непроверенных изменений.

---

## 1. Обзор проекта

- **Название:** App Lock (`com.applock.pixel`)
- **Назначение:** Android-приложение для блокировки выбранных приложений (мгновенная блокировка по биометрии / графическому ключу и временные ограничения / родительский контроль с математическими и memory-заданиями).
- **Стек:**
  - Kotlin `2.1.20`, AGP `8.9.1`, Java `17`
  - `minSdk = 33`, `targetSdk = 36`, `compileSdk = 36`
  - Jetpack Compose (BOM `2025.04.00`), Material 3, Navigation Compose
  - `androidx.biometric`, `androidx.datastore:datastore-preferences`, `kotlinx-serialization-json`
  - Юнит-тесты: JUnit 4, `kotlinx-coroutines-test`
  - Инструментальные тесты: AndroidX Test Runner

---

## 2. Структура репозитория

```text
app/src/
├── main/
│   ├── AndroidManifest.xml
│   ├── java/com/applock/pixel/
│   │   ├── AppLockApplication.kt              # Application-класс
│   │   ├── MainActivity.kt                    # Главная точка входа UI
│   │   ├── data/
│   │   │   └── AppLockRepository.kt           # Хранение настроек и правил (DataStore)
│   │   ├── domain/
│   │   │   ├── MathProblemGenerator.kt        # Генератор математических задач
│   │   │   └── MemoryGameEngine.kt            # Логика игры на память
│   │   ├── service/
│   │   │   ├── AppLockAccessibilityService.kt # Отслеживание запуска приложений
│   │   │   ├── LockSessionManager.kt          # Управление активными сессиями разблокировки
│   │   │   └── UsageTimerManager.kt           # Таймеры и лимиты использования
│   │   └── ui/
│   │       ├── InstalledAppsLoader.kt         # Загрузка списка установленных приложений
│   │       ├── components/
│   │       │   └── PatternLockView.kt         # Графический ключ
│   │       ├── lock/
│   │       │   ├── LockActivity.kt            # Экран блокировки поверх целевого приложения
│   │       │   ├── BiometricHelper.kt         # Биометрическая аутентификация
│   │       │   ├── BiometricPatternLockScreen.kt
│   │       │   ├── MathChallengeScreen.kt
│   │       │   └── MemoryChallengeScreen.kt
│   │       └── screens/
│   │           ├── OnboardingScreen.kt
│   │           ├── InstantLockTab.kt
│   │           ├── TimedLockTab.kt
│   │           └── SettingsTab.kt
│   └── res/                                   # Ресурсы, adaptive & mipmap иконки, strings, xml
├── test/java/com/applock/pixel/               # Локальные юнит-тесты
│   ├── data/TimedAppRuleTest.kt
│   ├── domain/MathProblemGeneratorTest.kt
│   ├── domain/MemoryGameEngineTest.kt
│   └── service/UsageTimerManagerTest.kt
└── androidTest/java/com/applock/pixel/        # Интеграционные тесты
    ├── BlockingAndTimedGamesIntegrationTest.kt
    ├── GameSettingsIntegrationTest.kt
    └── TestHelpers.kt
```

Конфигурация версий зависимостей и плагинов вынесена в `gradle/libs.versions.toml`.

---

## 3. Сборка, тесты и проверка

Перед завершением любой задачи с кодом обязательно проверяй сборку и тесты:

- **Юнит-тесты:**
  ```powershell
  .\gradlew.bat testDebugUnitTest
  ```
- **Debug-сборка:**
  ```powershell
  .\gradlew.bat assembleDebug
  ```
- **Release-сборка (с R8/ProGuard и подписью):**
  ```powershell
  .\gradlew.bat assembleRelease
  ```
- **Инструментальные тесты (при наличии подключённого устройства/эмулятора):**
  ```powershell
  .\gradlew.bat connectedDebugAndroidTest
  ```

> **Примечание по среде Windows / Gradle:** для запуска `gradlew.bat` требуется доступ к `JAVA_HOME` (JDK 17 / Android Studio JBR).

---

## 4. Подпись релиза и публикация в Firebase App Distribution

- **Подпись релиза:**
  - Конфигурация читается из `keystore.properties` и `release-key.jks` в корне проекта (оба файла в `.gitignore`, **никогда не коммить их**).
  - При `assembleRelease` включены `isMinifyEnabled = true` и `isShrinkResources = true`.
- **Firebase App Distribution:**
  - Firebase-проект: `AppLock` (`applock-7e785`)
  - Android App ID: `1:604097260233:android:597fffdc224eac5e5a7b18`
  - Группа тестировщиков по умолчанию: `personal`
  - Плагин `com.google.firebase.appdistribution` (`5.3.1`) настроен в `app/build.gradle.kts`.
  - Авторизация при загрузке: через локальную сессию Firebase CLI (`npx firebase-tools login`) или через файл сервисного аккаунта `firebase-service-account.json` в корне проекта (добавлен в `.gitignore`).
  - **Публикация новой релизной сборки (строго через скрипт):**
    ```powershell
    python .agents/scripts/release.py
    ```
    Скрипт автоматически вычисляет новую версию по `## Unreleased` в `CHANGELOG.md` (добавлены фичи `### Added` → повышение minor; иначе → повышение patch; major не меняется), переносит изменения в `## X.Y.Z - YYYY-MM-DD`, обновляет `VERSION_NAME` в `version.properties`, запускает `testDebugUnitTest`, `assembleRelease` (с автоинкрементом `VERSION_CODE`) и `appDistributionUploadRelease` с передачей чейнджлога релиза, после чего коммитит `CHANGELOG.md` и `version.properties`.
  - **Ведение `CHANGELOG.md`:**
    - До момента релиза все изменения добавляются в раздел `## Unreleased` по подразделам: `### Added`, `### Behaviour changes`, `### Changed`, `### Fixed`, `### Documentation`, `### Performance`, `### Platforms`.
  - **Важно:** `versionCode` и `versionName` хранятся в `version.properties` в корне проекта; `versionCode` автоматически увеличивается на `+1` при запуске release-сборки (`assembleRelease`, `bundleRelease`, `appDistributionUploadRelease`), если не передан `-PskipVersionBump=true`. Firebase App Distribution требует наличие реальной иконки приложения в APK (`@mipmap/ic_launcher`, а не системной `@android:drawable/...`).

---

## 5. Правила разработки и стандарты качества

1. **Чистота кода:**
   - Не дублируй логику — выноси общие части в хелперы или переиспользуемые компоненты.
   - Держи функции короткими и с понятной ответственностью; разделяй UI (Compose), доменную логику (`domain`), сервисы (`service`) и хранение данных (`data`).
   - Не оставляй неиспользуемые импорты, закомментированный код и временные заглушки.
2. **Безопасность и секреты:**
   - Никогда не коммить `keystore.properties`, `*.jks`, `*.keystore`, `firebase-service-account.json` и любые токены/ключи.
3. **Надёжность сервисов блокировки:**
   - `AppLockAccessibilityService` и `LockActivity` работают с системными разрешениями (`SYSTEM_ALERT_WINDOW`, `BIND_ACCESSIBILITY_SERVICE`, `QUERY_ALL_PACKAGES`). Любые изменения в них проверяй особенно аккуратно, чтобы не сломать перехват запуска и жизненный цикл `LockActivity` (`singleInstance`, `noHistory`, `excludeFromRecents`).
4. **Проверка перед отчётом:**
   - После изменений запускай `testDebugUnitTest` и `assembleDebug` (а при изменениях манифеста/ресурсов/релизной конфигурации — также `assembleRelease`).
