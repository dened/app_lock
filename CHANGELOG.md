## Unreleased

## 1.10.0 - 2026-12-26

### Added

- На веб-панели (`web/`) в карточке «Текущее состояние» добавлено отображение оставшегося времени до блокировки приложения (с плавным обратным отсчётом и прогресс-баром), текущего шага и повтора согласно активному профилю блокировки, а также следующей мини-игры с возможностью её замены (`SET_NEXT_GAME`).
- В Android-приложении добавлены предвыбор `nextGameType` в `ActiveLockState` (Room v5, `MIGRATION_4_5`), обработка команды `RemoteCommand.SetNextGame` и синхронизация `activeState` в Firestore (`FirebaseSyncManager`, `LockProfileRepository`, `AppLockApplication`).
- В онбординг (`OnboardingScreen`) и статус службы в `SettingsTab` добавлены проверка/запрос отключения оптимизации батареи (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) и подсказка с переходом в «Запуск приложений» для устройств Huawei / Honor (`DevicePermissionHelpers`).

## 1.9.0 - 2026-12-25

### Added

- Встроенное автообновление приложения через Firebase Hosting (`AppUpdateManager`, `UpdateBanner`, кнопка «Проверить обновления» в `SettingsTab`, `FileProvider` + `REQUEST_INSTALL_PACKAGES` и автоматическая публикация `version.json` и `app-release.apk` в `release.py`).

## 1.8.0 - 2026-12-25

### Added

- Удалённый запуск мини-игр с настраиваемыми параметрами (например, Мемо 3×3, «Что звучало?» с 3 звуками и 5 звёздами, Арифметика, «Что изменилось?», «Музыкальные зверята») и отправка текстовых сообщений на экран устройства с крупным шрифтом и прогрессбаром до автоматического скрытия (`RemoteCommand`, `RemoteCommandMapper`, `RemoteMessageScreen`, `FirebaseSyncManager`, `LockActivity`, вкладка «Удалённое действие» в веб-панели `web/`).

## 1.7.0 - 2026-12-25

### Added

- Удалённое управление профилями, активным профилем, включением/выключением блокировки и облачной статистикой через Cloud Firestore и Firebase Auth (`FirebaseSyncManager`, `RemoteProfileMapper`, `RemoteStatsMapper`, `RemoteControlCard` в `SettingsTab`), с раздельными настройками для каждого устройства (`deviceId`) и автоматическим закрытием `LockActivity` при удалённом отключении блокировки.
- Веб-панель управления на Firebase Hosting (`web/`, `firebase.json`, `.firebaserc`, `firestore.rules`) с авторизацией, переключением устройств, мгновенным вкл/выкл блокировки, редактором профилей и вкладкой «Статистика».

## 1.6.1 - 2026-12-25

### Changed

- Кнопки запуска мини-игр в `SettingsTab` перенесены из отдельной карточки «Запуск игр» непосредственно в карточку настроек каждой соответствующей игры.

### Fixed

- Во вкладках «Доступные» и «Таймер» (`AvailableAppsTab`, `TimedLockTab`, `MainActivity`) шапка с переключателем блокировки, карточкой активного профиля, описанием и строкой поиска перенесена внутрь `LazyColumn`, чтобы на планшетах оставалось достаточно места для списка приложений при прокрутке.
- При запуске мини-игр из настроек (`EXTRA_LAUNCHED_FROM_SETTINGS`) нажатие «Назад» и завершение игры возвращают пользователя обратно в настройки через `finish()` без сворачивания приложения на домашний экран (`goHome()`) и без изменения состояния активного профиля блокировки.
- Исправлена последовательность проигрывания звуков и синхронизация переключения фаз интерфейса (`LISTENING` → `CHOOSING` → `CORRECT`/`WRONG`) в мини-игре «Что звучало?» (включая последовательности из 3 звуков) через `SoundPoolAudioPlayer` и `WhatSoundedChallengeScreen`, а также добавлено проигрывание звука карточки при её нажатии во время игры.

## 1.6.0 - 2026-12-24

### Added

- Подробные экраны настроек для всех 5 мини-игр (`GameSettingsComponents`, `MemorySettingsScreen`, `WhatChangedSettingsScreen`, `MusicalAnimalsSettingsScreen`, `WhatSoundedSettingsScreen`, расширенный `MathSettingsScreen`), модель `MemorySettings` с обратной совместимостью с `memoryColumns`/`memoryRows`, управление весами типов и адаптивным подбором в Арифметике, предпросмотром/задержками/категориями в Мемо, таймингами/вариантами/категориями/правилом повтора в «Что изменилось?», набором животных/правилами цепочки/ошибок/таймингами в «Музыкальных животных», ручным уровнем/кастомной сложностью/группами звуков/таймингами/подсказкой в «Что звучало?», а также юнит-тесты `AllGamesSettingsTest`.
- Опциональный чекбокс «Добавить в разблокированные» на экране `BiometricPatternLockScreen` с учётом высоты в `calculatePatternLockLayout`.

## 1.5.0 - 2026-12-23

### Added

- Профили блокировки (сценарный движок State Machine): `LockProfile`, `LockStage`, `GameSelector` (`Fixed` / `Weighted` с нормализацией до 100%), `ResetPolicy` (`Daily` / `Cooldown` / `Manual`), пресеты («Мягкий старт», «Убывающий интервал», «Только арифметика»), таблицы Room v4 (`lock_profiles`, `lock_stages`, `active_lock_state`, схема `4.json`), `LockProfileRepository`, Compose-конструктор (`ProfilesListScreen`, `ProfileEditorScreen`, `StageEditorBottomSheet`) и интеграционные тесты (`LockProfileStateIntegrationTest`, `TimerBehaviorIntegrationTest`).

### Behaviour changes

- Один активный профиль блокировки и один общий таймер на весь список ожидания; финальная блокировка (`isHardLocked`) снимается родителем (графический ключ / биометрия) с полным сбросом сценария на шаг 0.
- После выключения экрана таймер ставится на паузу и **не возобновляется** при включении экрана (`ACTION_SCREEN_ON`) — отсчёт продолжается только при повторном открытии приложения из списка ожидания.
- Приложения, разблокированные родителем (`MODE_INSTANT`), остаются разблокированными **5 минут** при переключении окон/приложений (при `ACTION_SCREEN_OFF` сбрасываются сразу).

## 1.4.0 - 2026-12-23

### Added

- Вкладка **«Аналитика»** в `StatsTab` по `tz_statistika.md`: расчёт метрик за 7/30 дней и всё время (`StatsAnalytics`: точность с 1-й попытки, достигнутый уровень ≥80% на ≥10 заданиях, медианное время ответа, доля угадываний и брошенных, среднее время до разблокировки, частые ошибки, фильтры по сложности/типу задания, подсказка упростить при >30% угадываний/брошенных), график точности и уровня по неделям на Compose `Canvas`, экспорт CSV по RFC-4180 (`StatsExporter`) и очистка с подтверждением.
- Мини-игра **«Что звучало?»** (`WHAT_SOUNDED`): 20 реальных CC0 OGG-звуков и 20 3D-иллюстраций Fluent UI Emoji (MIT) в `SoundCatalog` и `assets/sounds.json` (статическая привязка `R.raw.*` / `R.drawable.*`, подтверждена сохранность всех 40 ресурсов в сжатом R8 release APK), 5 уровней сложности (1–2–4–похожие/разные–последовательности из 2 и 3 звуков), авто-сложность через `AdaptiveDifficultyEngine` (окно 10 заданий), анимированное ухо с волнами, палец-подсказка при первом запуске, мягкая подсветка без штрафов и резких звуков, настройки в `SettingsTab`, сохранение состояния, запись статистики, юнит- и Compose UI-тесты.
- Мини-игра **«Музыкальные животные»** (`MUSICAL_ANIMALS`): 6 животных (собака, кошка, корова, лягушка, петух, овца) с реальными CC0 OGG-звуками (нормализованными по громкости) и 3D-иллюстрациями Fluent UI Emoji (MIT), раскладки для 3–6 животных (2×3 / 3×2 в альбоме), цепочки 2–6 звуков без >2 повторов подряд, повтор той же цепочки после 1-й ошибки и новая после 2-й без потери звёзд, кнопка «Ещё раз», живое отслеживание громкости медиа (`VOLUME_CHANGED_ACTION`), настройки в `SettingsTab`, сохранение состояния, запись статистики, юнит- и Compose UI-тесты.
- Мини-игра **«Что изменилось?»** (`WHAT_CHANGED`): 3–6 предметов из `EmojiCatalog` (без повторов и похожих `visualGroup`), 3 типа заданий (`Пропало`, `Поменялось местами`, `Заменили`) без 3 одинаковых подряд, шторка 1,5 с, сравнение «Было/Стало» при ошибке без потери звёзд, настройки в `SettingsTab`, сохранение состояния при повороте/сворачивании, запись событий в `challenge_task_records`, юнит- и Compose UI-тесты.
- Фундамент для новых мини-игр и расширенной статистики: `ChallengeType` + `ChallengeRegistry`, каталог эмодзи `EmojiCatalog` (56 эмодзи с `visualGroup`), общий `jsonSaver`, переиспользуемые UI-компоненты (`ChallengeScreenScaffold`, `StarsProgressRow`, `ReplaySoundButton`, `SoundMutedIndicator`), аудио-слой `GameAudioPlayer` / `SoundPoolAudioPlayer`, движок авто-сложности `AdaptiveDifficultyEngine` (окно последних 10 заданий) и `PendingChallenge.statePayloadJson`.
- Миграция базы данных Room v2 → v3 (`MIGRATION_2_3`, `exportSchema = true`, схема `3.json`): добавлена таблица `challenge_task_records` и поля сессии (`isUnlocked`, `abandonedCount`, `tasksCount`, `difficultySnapshotJson`), а выход по кнопке «Назад» из челленджа фиксирует незавершённую сессию без сброса блокировки.
- Debug-сборка использует отдельный `applicationId` с суффиксом `.dev` (`com.applock.pixel.dev`), название `App Lock DEV`, отдельное приложение в Firebase (`google-services.json`) и визуальный бейдж `DEV` в интерфейсе и Crashlytics (`build_type`, `app_id`).

### Behaviour changes

- Вкладка «Сразу» заменена на «Доступные» с инвертированной логикой переключателей: по умолчанию все приложения заблокированы, включаются только те, которые можно запускать без ограничений (со взаимным исключением со списком ожидания).
- Таймер списка ожидания стал общим и независимым от текущего приложения: стартует при запуске любого приложения из списка ожидания, не сбрасывается и не останавливается при смене окон или сворачивании, ставится на паузу при выключении экрана (без сброса), возобновляется при включении и сбрасывается после прохождения челенджа; индивидуальные интервал и типы заданий для каждого приложения сохранены.

## 1.3.0 - 2026-12-22

### Behaviour changes

- Мгновенная блокировка («Сразу») теперь работает по модели списка исключений (`instantUnlockedPackages`): по умолчанию все приложения, включая новые установленные, блокируются сразу, кроме явно разрешённых родителем и приложений с правилом таймера.

### Added

- Статистика Мемо: сохранение и отображение количества переворотов карточек и идеального числа переворотов (`totalPairs * 2`, без учёта бонусной карточки-подарка) в карточке сессии истории.
- Статистика Математики: сохранение решённых примеров сессии (в том числе в `PendingChallenge`) и отображение их под сворачиваемым спойлером «Примеры (N)» в карточке сессии истории с отметкой ошибок.
- Миграция базы данных Room v1 → v2 (`MIGRATION_1_2`) для новых полей `memoryFlipsCount`, `memoryIdealFlips`, `mathProblemsJson`.
- Full-screen tablet layouts for portrait and landscape windows: adaptive navigation rail on medium/expanded windows, centered content width limits, two-pane math challenge on wide windows, and a height/width-aware memory board that always fits without scrolling.
- Session snapshots in `PendingChallenge`: in-progress memory board, session start time, and math session solved/error counters survive rotation, resizing and lock-screen relaunch.
- Unit tests for adaptive layout/board sizing and pending-challenge session snapshots.

### Changed

- Biometric prompts and settings use neutral «Биометрия» wording; both strong and weak device biometrics remain allowed for face-capable tablets.
- Onboarding copy no longer names a specific phone model.
- Settings refresh the accessibility-service status when returning to the screen.
- Increased the maximum memory game column count from 6 to 8 (up to 8x8 boards) in engine, repository and settings, and expanded the emoji pool from 30 to 40 unique emojis.

### Fixed

- Rotation or window resizing no longer asks for the parent key again when settings were already unlocked, and no longer resets the memory board, session timer or math session counters.
- Removed the forced portrait orientation from `LockActivity`.
- Pattern lock screen now keeps the complete 3x3 grid visible in short landscape windows (side-by-side layout) and scales it down for large font scales or very short windows instead of requiring a scroll that conflicts with pattern drawing.

### Documentation

- Documented the supported full-screen tablet scope and explicitly excluded multi-window, split-screen, freeform/desktop windows, DeX, simultaneously visible protected apps, foldable hinge postures and cross-profile (work/personal profile) use.

## 1.2.0 - 2026-12-20

### Added

- Statistics screen (`StatsTab`) with a dedicated bottom navigation tab showing:
  - completed mini-game session history (`ChallengeSessionRecord` stored in Room
    `challenge_sessions` table with no cap): start time, game type, target app,
    duration, and math solved/error counts;
  - per-math-fact statistics (`MathFactProgressEntity` stored in Room
    `math_fact_progress` table with no cap): shown count, total solved count,
    and rolling accuracy over the last 5 attempts with visual indicators and
    sorting chips.
- One-time migration of legacy `MATH_PROGRESS_JSON` from DataStore to Room.
- Unit tests (`MathFactProgressUpdaterTest`, `StatsFormatterTest`).

## 1.1.0 - 2026-12-19

### Added

- Dedicated Math Challenge Settings screen (`MathSettingsScreen`) opened from
  `SettingsTab` with checkbox selection for exercise types (`ADDITION` default,
  `DOUBLING`, `MISSING_ADDEND`), per-type addend counts (2..5), per-slot number
  selection (1..20) with presets, configurable `DOUBLING` max number (2..50),
  and dynamic `MISSING_ADDEND` question mark positions (`MathChallengeSettings`,
  `MathProblemGenerator`, `AppLockRepository`, `PendingChallenge`,
  `MathChallengeScreen`, `LockActivity`), with unit and Compose UI tests
  (`MathChallengeSettingsTest`, `FormatNumberSetTest`, `MathSettingsScreenTest`).
- Persisted pending timed-lock challenges per package (`PendingChallenge`,
  `PendingChallengeResolver`, `AppLockRepository`, `LockActivity`,
  `MathChallengeScreen`) so closing or killing the lock screen or target app
  does not re-roll the challenge mode or math problem, with unit and
  instrumentation tests (`PendingChallengeTest`,
  `PendingChallengeIntegrationTest`).

### Changed

- Replaced `CHANGELOG.jsonc` with `CHANGELOG.md` using `## Unreleased

### Added

- На веб-панели (`web/`) в карточке «Текущее состояние» добавлено отображение оставшегося времени до блокировки приложения (с плавным обратным отсчётом и прогресс-баром), текущего шага и повтора согласно активному профилю блокировки, а также следующей мини-игры с возможностью её замены (`SET_NEXT_GAME`).
- В Android-приложении добавлены предвыбор `nextGameType` в `ActiveLockState` (Room v5, `MIGRATION_4_5`), обработка команды `RemoteCommand.SetNextGame` и синхронизация `activeState` в Firestore (`FirebaseSyncManager`, `LockProfileRepository`, `AppLockApplication`).
- В онбординг (`OnboardingScreen`) и статус службы в `SettingsTab` добавлены проверка/запрос отключения оптимизации батареи (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) и подсказка с переходом в «Запуск приложений» для устройств Huawei / Honor (`DevicePermissionHelpers`).` and
  categorized subsections (`Added`, `Behaviour changes`, `Changed`, `Fixed`,
  `Documentation`, `Performance`, `Platforms`).
- Updated `.agents/hooks/changelog-reminder.py` to classify repository changes
  into `## Unreleased

### Added

- На веб-панели (`web/`) в карточке «Текущее состояние» добавлено отображение оставшегося времени до блокировки приложения (с плавным обратным отсчётом и прогресс-баром), текущего шага и повтора согласно активному профилю блокировки, а также следующей мини-игры с возможностью её замены (`SET_NEXT_GAME`).
- В Android-приложении добавлены предвыбор `nextGameType` в `ActiveLockState` (Room v5, `MIGRATION_4_5`), обработка команды `RemoteCommand.SetNextGame` и синхронизация `activeState` в Firestore (`FirebaseSyncManager`, `LockProfileRepository`, `AppLockApplication`).
- В онбординг (`OnboardingScreen`) и статус службы в `SettingsTab` добавлены проверка/запрос отключения оптимизации батареи (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) и подсказка с переходом в «Запуск приложений» для устройств Huawei / Honor (`DevicePermissionHelpers`).` subsections, and removed
  `.agents/hooks/append-changelog.py`.
- Added single-command release script `.agents/scripts/release.py` to compute
  minor/patch version bumps from `## Unreleased

### Added

- На веб-панели (`web/`) в карточке «Текущее состояние» добавлено отображение оставшегося времени до блокировки приложения (с плавным обратным отсчётом и прогресс-баром), текущего шага и повтора согласно активному профилю блокировки, а также следующей мини-игры с возможностью её замены (`SET_NEXT_GAME`).
- В Android-приложении добавлены предвыбор `nextGameType` в `ActiveLockState` (Room v5, `MIGRATION_4_5`), обработка команды `RemoteCommand.SetNextGame` и синхронизация `activeState` в Firestore (`FirebaseSyncManager`, `LockProfileRepository`, `AppLockApplication`).
- В онбординг (`OnboardingScreen`) и статус службы в `SettingsTab` добавлены проверка/запрос отключения оптимизации батареи (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) и подсказка с переходом в «Запуск приложений» для устройств Huawei / Honor (`DevicePermissionHelpers`).`, update `CHANGELOG.md` and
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
