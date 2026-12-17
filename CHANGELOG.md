# Changelog и спецификация требований — App Lock (`com.applock.pixel`)

> Этот файл содержит полную историю постановки задачи, замечаний пользователя и всех доработок по всем беседам проекта, а также актуальную сводную спецификацию приложения. Назначение файла — позволить с нуля воссоздать приложение со всеми функциональными, UI/UX и инфраструктурными требованиями в случае утери исходного кода.

---

## Часть 1. Актуальная спецификация для воссоздания приложения (v1.0.0, `versionCode = 4`)

### 1.1. Платформа и стек
- **Целевое устройство / ОС:** Google Pixel 8 Pro (Android 17), совместимость с `minSdk = 33`, `compileSdk = 36`, `targetSdk = 36`.
- **Язык и UI:** Kotlin `2.1.20`, AGP `8.9.1`, Java `17`, Jetpack Compose (BOM `2025.04.00`), Material 3, Navigation Compose.
- **Хранение и аутентификация:** `androidx.datastore:datastore-preferences`, `kotlinx-serialization-json`, `androidx.biometric:biometric`.
- **Диагностика и дистрибуция:** Firebase BOM `33.12.0` (`firebase-analytics`, `firebase-crashlytics`), Firebase App Distribution Gradle plugin `5.3.1`, `google-services` `4.4.2`, `firebase-crashlytics` `3.0.3`.
- **Тестирование:** JUnit 4, `kotlinx-coroutines-test` (unit-тесты); AndroidX Test Runner + Compose UI Test + UIAutomator (интеграционные тесты).

### 1.2. Разрешения и системная архитектура
- **Разрешения в `AndroidManifest.xml`:**
  - `BIND_ACCESSIBILITY_SERVICE` (`AppLockAccessibilityService`) — отслеживание активного окна (`TYPE_WINDOW_STATE_CHANGED`) без фонового поллинга.
  - `SYSTEM_ALERT_WINDOW` — отображение экрана блокировки поверх других приложений.
  - `QUERY_ALL_PACKAGES` — получение списка всех установленных пользовательских приложений.
  - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — стабильная работа сервиса в фоне.
  - `USE_BIOMETRIC` — разблокировка по отпечатку пальца.
- **Изоляция экрана блокировки (`LockActivity`):**
  - Атрибуты: `launchMode="singleInstance"`, `excludeFromRecents="true"`, `noHistory="true"`.
  - Кнопка «Назад» (`BackHandler`) сворачивает заблокированное приложение на главный экран (`ACTION_MAIN` / `CATEGORY_HOME`), не позволяя обойти блокировку.
- **Сессии и таймеры:**
  - `UsageTimerManager` — учёт активного времени использования каждого приложения из списка №2.
  - `LockSessionManager` — управление активными сессиями разблокировки для списка №1.
  - `AppLockAccessibilityService` + `ForegroundPackageResolver`:
    - Сбрасывает `currentForegroundPackage` при показе собственного пакета (`LockActivity` / `MainActivity`), чтобы после прохождения игры таймер запускался повторно.
    - Игнорирует появление экранной клавиатуры (`inputmethod`) и панели громкости (`com.android.systemui` / `VolumeDialog`), чтобы они не сбрасывали таймер активного приложения.
    - Поддерживает **Google Gemini** (`com.google.android.apps.bard`), который открывается внутри оболочки `com.google.android.googlequicksearchbox`: маппит окна Gemini по маркерам класса (`robin`, `bard`, `gemini`, `assistant.surfaces.voice`) и удерживает сессию Gemini для всех внутренних диалогов/шторок `googlequicksearchbox` до выхода из Gemini.
    - Переоценивает текущее активное приложение при изменении `settingsFlow`.

### 1.3. Экраны и пользовательские требования
1. **Онбординг и защита самого приложения (`OnboardingScreen`, `MainActivity`):**
   - Пошаговая настройка: графический ключ 3×3 + биометрия (отпечаток), разрешение «Специальные возможности», разрешение «Поверх других окон», рекомендация отключить оптимизацию батареи.
   - Вход в `MainActivity` защищён родительским замком (отпечаток или графический ключ), **когда глобальная блокировка включена**; при сворачивании (`ON_STOP`) разблокировка сбрасывается. Когда глобальная блокировка выключена, вход в `MainActivity` свободный.
   - Над вкладками в `MainActivity` отображается глобальный переключатель (`MasterLockSwitchBanner`, по умолчанию выключен): при выключении все блокировки и таймеры отключаются с сохранением настроек приложений и сбросом активных сессий; при включении все настроенные правила активируются сразу.
2. **Вкладка «Мгновенная блокировка» (Список №1, `InstantLockTab`):**
   - Поиск и список установленных приложений с иконками.
   - **Сортировка:** приложения с активной галочкой/переключателем всегда отображаются **первыми в списке** (с сохранением порядка внутри групп).
   - При запуске отмеченного приложения сразу открывается `LockActivity` с `BiometricPrompt` и запасным графическим ключом 3×3.
3. **Вкладка «Таймер и задания» (Список №2, `TimedLockTab`):**
   - Список приложений с сортировкой: **отмеченные приложения первыми**.
   - Для каждого приложения задаётся интервал использования `N` минут и **чекбоксы** выбора заданий (можно выбрать «Арифметика», «Мемо» или **оба сразу** — тогда при каждом срабатывании таймера игра выбирается случайно). Кнопка сохранения блокируется, если не выбран ни один вариант.
4. **Мини-игра «Арифметика» (`MathChallengeScreen`, `MathProblemGenerator`):**
   - Настройки в `SettingsTab`: максимальное слагаемое (по умолчанию `7`), количество слагаемых (по умолчанию `2`), количество примеров для разблокировки (`1..5`, по умолчанию `3`).
   - Прогресс сверху в виде звёздочек (`1..5`).
   - Сверху пример (по умолчанию от `1 + 1` до `7 + 7`), снизу 4 кнопки с вариантами ответа.
   - При неверном ответе выдаётся новый случайный пример, уже заработанные звёздочки сохраняются.
   - Настройки применяются сразу с самого первого примера на экране.
5. **Мини-игра «Мемо» (`MemoryChallengeScreen`, `MemoryGameEngine`):**
   - Настройки в `SettingsTab`: количество столбцов (`2..6`, по умолчанию `5`) и строк (`2..8`, по умолчанию `6`).
   - Картинки — эмодзи (пул до 30 эмодзи), размер эмодзи занимает **80% пространства карточки**.
   - Плавная анимация переворота карточки.
   - Если общее количество карточек (`столбцы × строки`) **нечётное**, одна из плиток создаётся с подарком `🎁` (открывается без пары).
6. **Edge-to-Edge, статус-бар и вырез камеры (`MainActivity`, `LockActivity`, `OnboardingScreen`, все экраны):**
   - Фон приложения занимает 100% экрана (`enableEdgeToEdge`).
   - Светлый фон интерфейса, при этом иконки статус-бара и панели навигации принудительно **тёмные** (`windowLightStatusBar = true`, `SystemBarStyle.light`, `isAppearanceLightStatusBars = true`).
   - Весь контент располагается **строго ниже статус-бара и выреза фронтальной камеры** (`WindowInsets.safeDrawing`).

### 1.4. Инфраструктура сборки, релиза и аналитики
- **Подпись и версионирование:** `keystore.properties`, `release-key.jks` (в `.gitignore`), R8/shrinkResources для release. Версия хранится в `version.properties` (`VERSION_CODE` автоматически увеличивается на `+1` при `assembleRelease`, `bundleRelease`, `appDistributionUploadRelease`; отключается через `-PskipVersionBump=true`).
- **Firebase App Distribution:** проект `applock-7e785`, App ID `1:604097260233:android:597fffdc224eac5e5a7b18`, группа тестировщиков `personal`, автоматизация в `.agents/skills/firebase-app-distribution/SKILL.md`.
- **Аналитика и краш-репорты (`AppDiagnostics`):** `FirebaseAnalytics` + `FirebaseCrashlytics` с событиями `app_started`, `a11y_service_connected`, `a11y_window_event`, `timed_monitor_started`, `timed_monitor_stopped`, `timed_limit_reached`, `lock_launch_attempt`, `lock_launch_failed`, `lock_screen_shown`, `lock_unlocked`, `lock_cancelled_home`.
- **Документация проекта:** `AGENT.md` (инструкция и зона ответственности агента), `README.md`, `CHANGELOG.md`.

---

## Часть 2. Хронология постановки задачи, замечаний и доработок

### 1. Первичная постановка задачи и создание MVP
- **Дата / время:** 2026-12-17 10:19–10:30 UTC (беседа `1515d3de-62cc-4e36-a201-68d14d2f4029`)
- **Исходные требования пользователя:**
  - Создать нативное Android-приложение для Google Pixel 8 Pro (Android 17).
  - Два типа блокировки выбранных приложений:
    1. **Мгновенная блокировка при старте** (например, Telegram) — разблокировка по отпечатку пальца (в идеале) или графическому ключу, чтобы ребёнок случайно ничего не натыкал.
    2. **Родительский контроль по времени (`N` минут)** — во время работы с интервалом `N` минут показывать экран с заданием:
       - **Арифметика:** простое сложение (по умолчанию от `1 + 1` до `7 + 7`, настраивается макс. слагаемое и кол-во слагаемых), 4 варианта ответа, при ошибке — новое задание, настраиваемое число примеров `1..5` с прогрессом в виде звёздочек.
       - **Игра в Мемо:** сетка 5×6, карточки с эмодзи.
- **Уточнения и решения (план утверждён пользователем):**
  - Вход в само приложение защищён родительским замком.
  - При неверном ответе в арифметике выдаётся новый пример, заработанные звёздочки сохраняются.
  - Детекция запуска через `AccessibilityService` (`TYPE_WINDOW_STATE_CHANGED`), показ `LockActivity` поверх окон (`SYSTEM_ALERT_WINDOW`), DataStore для хранения настроек.
- **Реализация:** создан проект с нуля (`MainActivity`, `OnboardingScreen`, `InstantLockTab`, `TimedLockTab`, `SettingsTab`, `LockActivity`, `BiometricPatternLockScreen`, `MathChallengeScreen`, `MemoryChallengeScreen`, `AppLockAccessibilityService`, `UsageTimerManager`, `LockSessionManager`, `AppLockRepository`, unit-тесты и `app-debug.apk`).

---

### 2. Подготовка релизной сборки, подписи, Google Play и Git
- **Дата / время:** 2026-12-17 10:38–10:47 UTC (беседа `575bb94d-e24e-43be-84b0-60cd0b0339a3`)
- **Запрос пользователя:** собрать релизную версию на телефон, подготовить всё для будущей публикации в Google Play, создать Git-репозиторий и закоммитить изменения (кроме ключей и `keystore.properties`).
- **Доработки:**
  - Сгенерирован `release-key.jks` (RSA 2048, alias `app_lock`) и `keystore.properties`.
  - В `app/build.gradle.kts` подключены `signingConfigs.release`, `isMinifyEnabled = true`, `isShrinkResources = true`, `ndk { debugSymbolLevel = "FULL" }`.
  - Добавлен Gradle Wrapper (`gradlew.bat`, `gradlew`), проверены `assembleRelease` и `bundleRelease` (`.aab`).
  - Создан `.gitignore` (исключены `keystore.properties`, `*.jks`, `*.keystore`, `local.properties`, `build/`), создан первый коммит `ffc184e` в `master`.

---

### 3. Проблема с блокировкой Google Gemini (`com.google.android.apps.bard`)
- **Дата / время:** 2026-12-17 10:44–12:59 UTC (беседа `7f0f9bc0-3466-4178-9534-8199946d2c86`)
- **Замечание пользователя:** не блокируется приложение `com.google.android.apps.bard`, добавить проверку и логирование.
- **Причина:** `com.google.android.apps.bard` — лишь иконка-трамплин (stub), а реальные окна Gemini открываются внутри `com.google.android.googlequicksearchbox`.
- **Доработки:**
  - В `AppLockAccessibilityService.kt` добавлено логирование `AppLockA11yService` и метод `resolveEffectivePackage`, который подменяет `com.google.android.googlequicksearchbox` на `com.google.android.apps.bard`, если `className` содержит маркеры Gemini (`robin`, `bard`, `gemini`) и `bard` есть в списке блокировки.

---

### 4. Замена радиокнопок на чекбоксы для выбора мини-игр
- **Дата / время:** 2026-12-17 10:56–11:00 UTC (беседа `3c1b23b8-2aa5-402a-8494-1bbec2794c11`)
- **Замечание пользователя:** использовать в заданиях для разблокировки не `RadioButton`, а `Checkbox`, чтобы можно было выбрать обе игры и они запускались случайно.
- **Доработки:**
  - В `TimedAppRule` (`AppLockRepository.kt`) добавлено `challengeTypes: Set<ChallengeType>` и `resolvedChallengeTypes()` с обратной совместимостью со старым JSON.
  - В `TimedLockTab.kt` (`EditTimedRuleDialog`) радиокнопки заменены на `Checkbox`; кнопка «Сохранить» блокируется при пустом выборе.
  - В `AppLockAccessibilityService.kt` при срабатывании таймера игра выбирается случайно через `randomOrNull()`.
  - Добавлены unit-тесты в `TimedAppRuleTest.kt`.

---

### 5. Конфликт подписей при установке release поверх debug
- **Дата / время:** 2026-12-17 11:01 UTC (беседа `3f257562-bbe3-4491-950e-7a41590c4328`)
- **Замечание пользователя:** ошибка `INSTALL_FAILED_UPDATE_INCOMPATIBLE` при `adb install app-release.apk`.
- **Решение:** разъяснена необходимость предварительного `adb uninstall com.applock.pixel` перед переходом с debug-подписи на release-подпись.

---

### 6. Исправление повторной блокировки по времени и интеграционные тесты с видео
- **Дата / время:** 2026-12-17 13:01–13:13 UTC (беседа `6ebd6d2f-1df9-4348-81dd-c4d5ea8a4be2`)
- **Замечание пользователя:** не работает блокировка по времени и показ мини-игр; написать интеграционные тесты на основной функционал, настройки игры и смену игры, записать видео-доказательство.
- **Выявленные причины и исправления:**
  - При показе `LockActivity` / `MainActivity` не сбрасывался `currentForegroundPackage`, из-за чего после возврата из мини-игры проверка `pkg == currentForegroundPackage` пропускала повторный запуск таймера.
  - Появление экранной клавиатуры (`inputmethod`) сбрасывало таймер целевого приложения.
  - На первом экране `LockActivity` игнорировались сохранённые настройки игры (`mathMaxAddend`, `mathAddendCount`, `mathRequiredCount`).
  - Добавлена немедленная переоценка активного приложения при обновлении `settingsFlow`.
- **Тесты:** добавлены `BlockingAndTimedGamesIntegrationTest.kt`, `GameSettingsIntegrationTest.kt`, `TestHelpers.kt` (6/6 тестов пройдены на эмуляторе `Pixel_9a`, записано видео).

---

### 7. Настройка Firebase App Distribution, иконки приложения, `AGENT.md` и `README.md`
- **Дата / время:** 2026-12-17 13:03–13:23 UTC (беседа `9f01d1a0-d0f4-417c-9851-87ca8a6cd253`)
- **Запрос пользователя:** настроить публикацию релизной сборки в Firebase App Distribution для скачивания на телефон; создать `AGENT.md` и `README.md` и зафиксировать, что это полностью проект агента с его ответственностью за чистоту и работоспособность кода.
- **Доработки:**
  - В Firebase Console создан проект `AppLock` (`applock-7e785`), приложение `com.applock.pixel`, группа тестировщиков `personal` (`chuvasov.d@gmail.com`).
  - Подключён плагин `com.google.firebase.appdistribution` (`5.3.1`), настроена секция `firebaseAppDistribution` в `app/build.gradle.kts`, добавлен `firebase-service-account.json` в `.gitignore`.
  - Системная иконка `@android:drawable/ic_lock_lock` заменена на собственную adaptive/mipmap-иконку `@mipmap/ic_launcher` (требование App Distribution).
  - Выполнена первая тестовая загрузка релиза, созданы `AGENT.md` и `README.md`.

---

### 8. Блокировка установки Google Play Protect на телефоне
- **Дата / время:** 2026-12-17 13:25–13:26 UTC (беседа `5cd5a1fa-b994-432f-81a4-fc687c3203f8`)
- **Замечание пользователя:** Google Play Protect не даёт установить APK с телефона (приложены скриншоты).
- **Решение:** дана инструкция по временному отключению сканирования Play Protect при установке APK из Firebase App Distribution и снятию «Ограниченных настроек» (Restricted Settings) для `AccessibilityService` на Android 13+.

---

### 9. Доработки списков, игры «Мемо», отступов под камеру и статус-бара
- **Дата / время:** 2026-12-17 13:36–13:52 UTC (беседа `3efc2b36-4203-4f98-ab7e-d3bb4aa0572f`)
- **Замечания пользователя (пакет 1):**
  - В списках приложений отмеченные галочкой приложения должны идти первыми.
  - Добавить в настройки редактирование количества столбцов и строк для «Мемо»; при нечётном общем количестве карточек под одной плиткой должен быть подарок (`🎁`).
  - Игра «Мемо» должна учитывать область камеры сверху.
  - Добавить анимацию переворачивания карточки в «Мемо».
  - Эмодзи должны занимать 80% пространства карточки.
  - Написать тесты и сделать скриншоты для проверки.
- **Замечание пользователя (пакет 2, по скриншотам):**
  - Контент приложения заходит под статус-бар телефона — весь контент должен располагаться строго ниже статус-бара/камеры, при этом фон должен занимать всё доступное пространство, а статус-бар должен учитывать светлый фон и становиться тёмным.
- **Доработки:**
  - В `InstalledAppsLoader.kt` добавлен `filterAndSortApps`, применён в `InstantLockTab` и `TimedLockTab`.
  - В `AppLockRepository.kt` и `SettingsTab.kt` добавлены настройки `memoryColumns` (`2..6`) и `memoryRows` (`2..8`); в `MemoryGameEngine.kt` расширен пул эмодзи до 30 и добавлена плитка-подарок `🎁` при нечётном числе карточек; в `MemoryChallengeScreen.kt` реализована анимация переворота и размер эмодзи 80% карточки.
  - В `MainActivity.kt`, `LockActivity.kt` и `themes.xml` включены `enableEdgeToEdge` со светлым стилем панелей (`windowLightStatusBar = true`, `isAppearanceLightStatusBars = true`), а на всех экранах применены `WindowInsets.safeDrawing` при полноэкранном фоне.
  - Добавлены unit-тесты (`InstalledAppsLoaderTest.kt`, `MemoryGameEngineTest.kt`) и инструментальные тесты (`UiFixesVerificationTest.kt`, `GameSettingsIntegrationTest.kt`), проверено скриншотами.

---

### 10. Скилл для публикации в Firebase App Distribution
- **Дата / время:** 2026-12-17 13:53–13:56 UTC (беседа `2aa56fc9-76cf-4483-a3ef-9553163a842d`)
- **Запрос пользователя:** опубликовать приложение в Firebase и создать для этого скилл.
- **Доработки:** выполнена публикация в Firebase App Distribution и создан воркспейс-скилл `.agents/skills/firebase-app-distribution/SKILL.md`.

---

### 11. Автоматический инкремент `versionCode`
- **Дата / время:** 2026-12-17 14:46–14:47 UTC (беседа `f3e7b195-74f1-4d90-86a5-4a9bb5fea218`)
- **Запрос пользователя:** добавить автоматическое обновление `versionCode`.
- **Доработки:**
  - Создан `version.properties` (`VERSION_CODE`, `VERSION_NAME`).
  - В `app/build.gradle.kts` настроен автоматический инкремент `VERSION_CODE` на `+1` при `assembleRelease`, `bundleRelease` и `appDistributionUploadRelease` (без изменения при debug/тестах; отключается через `-PskipVersionBump=true`).
  - Обновлены `AGENT.md` и `SKILL.md`.

---

### 12. Повторная проблема с таймером блокировки в Gemini
- **Дата / время:** 2026-12-17 14:53–15:01 UTC (беседа `5c420939-c2ef-4601-924b-0b05b69022ee`)
- **Замечание пользователя:** снова не срабатывает блокировка Gemini после 1 минуты использования (мини-игра не появляется); после фикса опубликовать сборку и закоммитить код.
- **Причина:** внутренние окна/диалоги/bottom sheet внутри `com.google.android.googlequicksearchbox` без маркеров `robin`/`bard`/`gemini` в `className`, а также `VolumeDialog` (`com.android.systemui`) сбрасывали `currentForegroundPackage` и отменяли `timerJob`.
- **Доработки:**
  - Вынесен `ForegroundPackageResolver.resolveEffectivePackage`: пока активна сессия Gemini (или сразу после возврата из `LockActivity`), любые окна `googlequicksearchbox` продолжают засчитываться за Gemini; игнорируется `VolumeDialog`; добавлен маркер `assistant.surfaces.voice`.
  - Добавлены тесты `ForegroundPackageResolverTest.kt`.
  - Опубликована сборка в Firebase App Distribution и создан коммит `a330f19`.

---

### 13. Подключение Firebase Analytics и Crashlytics для диагностики на устройстве
- **Дата / время:** 2026-12-17 15:33–16:13 UTC (беседа `334de557-0bff-4ee4-9f2b-47b42d62296c`)
- **Замечание пользователя:** на реальном устройстве после запуска Gemini тайм-аут в 1 минуту всё равно не срабатывает (возможно, из-за автофокуса поля ввода и поднятия клавиатуры); добавить Google Analytics, Crashlytics и полное логирование жизненного цикла таймера, чтобы выявить причину на устройстве, и выложить релизную сборку для теста.
- **Доработки:**
  - Добавлен `app/google-services.json`, подключены Firebase Analytics и Firebase Crashlytics.
  - Создан `AppDiagnostics.kt` для отправки событий, breadcrumbs, custom keys и non-fatal ошибок.
  - В `AppLockApplication`, `AppLockAccessibilityService` и `LockActivity` добавлено подробное логирование всех смен окон (включая `inputmethod`, `bard`, `googlequicksearchbox`), запуска/остановки/достижения лимита таймера (`timed_monitor_started`, `timed_monitor_stopped`, `timed_limit_reached`) и попыток запуска `LockActivity`.
  - Собрана и опубликована тестовая релизная сборка в Firebase App Distribution.

---

### 14. Создание `CHANGELOG.md` и хука авто-напоминания
- **Дата / время:** 2026-12-17 16:42–17:15 UTC (беседа `2e723fdd-8da5-412e-bad5-9010585d4199`)
- **Запрос пользователя:** проанализировать все беседы и создать файл `changelog` со всей историей от изначальной постановки задачи до всех замечаний и доработок, чтобы в случае потери кода можно было воссоздать приложение со всеми требованиями; затем добавить хук на остановку задачи (`Stop`), напоминающий кратко фиксировать в `CHANGELOG.md`, что и почему было сделано.
- **Результат:**
  - Создан `CHANGELOG.md` со сводной спецификацией и полной хронологией.
  - Создан `Stop`-хук в `.agents/hooks.json` и `.agents/hooks/changelog-reminder.py`, который при нормальном завершении хода (`NO_TOOL_CALL`, `continuationActive == false`), если в репозитории есть изменения, но `CHANGELOG.md` не обновлён, возвращает `{"decision": "continue"}` с напоминанием обновить `CHANGELOG.md`.

---

### 15. Глобальный переключатель блокировки (режим родителя / ребёнка)
- **Дата / время:** 2026-12-17 17:21–17:35 UTC (беседа `697ef9dc-b08f-4482-89a1-0f5c04d13ae3`)
- **Запрос пользователя:** добавить возможность включать и выключать блокировку сразу одним переключателем с сохранением всех настроек по приложениям (по умолчанию выключено, и при выключенной блокировке не запрашивать отпечаток/ключ при входе в само приложение).
- **Доработки:**
  - В `AppLockRepository.kt` добавлено поле `lockingEnabled` (по умолчанию `false` в `DataStore`) и метод `setLockingEnabled(enabled: Boolean)`.
  - В `LockSessionManager.kt` добавлен `resetSession()` для сброса разблокированных сессий и таймеров при переключении режима.
  - В `AppLockAccessibilityService.kt` и `ForegroundPackageTracker.kt` отключены запуск экранов блокировки, таймеры и маппинг Gemini при `lockingEnabled == false`, с отменой `timerJob` и вызовом `resetSession()` при переключении.
  - В `MainActivity.kt` добавлена верхняя карточка-переключатель `MasterLockSwitchBanner`, пропущена проверка отпечатка/ключа при `lockingEnabled == false` и добавлен сброс `parentUnlocked` на `ON_STOP`.
  - Добавлены unit-тесты (`LockSessionManagerTest.kt`, `ForegroundPackageTrackerTest.kt`); `testDebugUnitTest` и `assembleDebug` пройдены успешно.
