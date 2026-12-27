# Changelog

Все заметные изменения проекта фиксируются в этом файле.
Формат основан на [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/),
версии следуют [Semantic Versioning](https://semver.org/lang/ru/).

## [Unreleased]

### 1.0.0-rc1 (код 36) — кандидат в релиз

- При смене учебного года в дневнике остаются четыре вкладки. Переход на новую четверть происходит после загрузки её недели. Если выбрана другая четверть этого же года, фоновое обновление сохраняет выбор.
- Если сайт вернул страницу техобслуживания, данные другого ученика или прервал загрузку четверти, сохранённые уроки и отметки остаются доступны.
- Без сети можно перелистывать сохранённые недели в обе стороны. Сведения о пропусках и подписи родителей больше не переносятся с предыдущего экрана.
- При повторном обновлении индикатор загрузки остаётся видимым до завершения нового запроса. Если сайт прислал другую неделю или смешал даты двух недель, дневник сохраняет прежние уроки. Проверка действует и при загрузке всей четверти.
- Если ссылка на предыдущую неделю ведёт вперёд или содержит ошибочную дату, обновление останавливается и сохраняет историю четверти. Даты вида «14.09» в заголовках уроков учитываются и без года.
- Дневник берёт уроки, пропуски и подпись из одной видимой недели. Скрытые копии, пустые таблицы без даты и заголовка и страницы с несколькими разными неделями больше не подменяют сохранённое расписание. Исправлено распознавание «Не падпісана».
- В демо-режиме обновление всей четверти сохраняет прежнее расписание при сбое записи.
- Пустая страница, посторонняя таблица или обрыв строки табеля не удаляют сохранённые отметки. После подтверждения нового учебного года в табеле больше не показываются итоги прошлого года.
- Если уроки за четверть ещё не загружены, «Предметы» пересчитывают средний балл сразу после обновления табеля. Повторно выбирать четверть не нужно.
- При переключении четверти график и средний балл обновляются одновременно. Классный час исключён из обоих расчётов.
- В режиме «Системный» Scholar выбирает первый поддерживаемый язык из настроек Android. Если таких языков нет, используется русский. При смене языка сразу обновляются ошибки входа, даты уроков и формат среднего балла.
- Тестовые и фоновые уведомления используют язык Scholar. При переводе названий канал сохраняет уровень важности, звук, вибрацию и блокировку. Название заблокированной группы обновится при следующей регистрации после её включения.
- Если после нажатия на уведомление требуется вход, переход в дневник сохраняется при повороте экрана. После возвращения на главную повторный поворот не открывает дневник заново.
- При повороте экрана сохраняются выбранная неделя, отдельные четверти в дневнике и «Предметах» и пробные отметки в открытом прогнозе. Уведомление об отметках открывает текущую неделю. После выхода из аккаунта выбор сбрасывается.
- Быстрое возвращение с прошлой недели снова открывает текущую. Даты уроков в демо-режиме ограничены выбранной четвертью, а в каникулы дневник открывается на последней учебной неделе.
- При восстановлении формы входа сохраняется логин, поле пароля очищается и возвращается в скрытый режим. Кнопка показа пароля получила подписи для экранного диктора на трёх языках.
- Если в системе отключён канал отметок или его группа, тестовое уведомление больше не отмечается как отправленное.
- Исправлен переход между первой и второй неделями дневника, когда понедельник первой недели приходится на август.
- В дни выпускных экзаменов календарь показывает время до начала летних каникул.
- В демо-режиме больше не планируются периодические задания синхронизации дневника.
- Исправлено сравнение версий при переходе с beta на rc и с rc на стабильную версию. Некорректные теги пропускаются.
- В APK добавлена лицензия шрифта Inter.
- GitHub Actions проверяет сертификат Scholar, пакет, версии, минимальную версию Android, архитектуры и выравнивание APK. После тестов и lint обеих сборок по умолчанию создаётся черновик выпуска с подписанным APK, SHA-256 и файлом соответствий R8. Эти файлы можно получить и без создания релиза. Предварительные выпуски получают отметку Pre-release.
- Записи экрана исключены из текущего дерева Git. Для локальной проверки используется `captures/`.

## [1.0.0-beta34] - 2026-12-25

### Deep video-QA fixes + unified tab headers (beta33 re-check)
- **News screen was unusable**: a consume-all `pointerInput` on the root Box
  ate every Main-pass event, so header buttons (Close/Refresh), news cards and
  pull-to-refresh were dead and the list stuck at its edges. Removed; the only
  way out of News used to be the system Back button.
- **Sheet grabber pinned to chrome**: in the grade-forecast sheet the drag
  handle lived inside the scrollable content column, so it scrolled away,
  vanished and covered data while dragging the sheet. Both sheets (forecast
  and password reset) now use the `dragHandle` slot — the pill stays glued to
  the sheet top and travels with it on drag/dismiss.
- **Unified tab headers**: Home used a shared two-button glass capsule whose
  press effect highlighted the whole pill, while every other tab used a
  standalone round glass button — visibly different controls. Home now uses
  two standalone `LiquidGlassIconButton`s (News + Refresh), identical physics
  and visuals on all tabs.
- **GPA strobe during sync**: live summaries from a week-by-week cache rebuild
  were published instantly, so the headline flashed partial values
  (6.10 → 9.00 → 9.68 → 9.18). Headline GPA/at-risk/trend are now held at the
  last settled values while a quarter loads and released atomically on the
  final snapshot; lists stay live.
- **"Классный час" no longer shows as N/A**: homeroom lessons exist in the
  schedule but are never attested. They are filtered from live/DB summaries,
  at-risk lists and the overall average (`NonGradedSubjects`, with tests), so
  they no longer appear as a permanent unfixable risk. If a homeroom ever
  carries a real numeric mark it is kept.
- **Blank frame between tabs**: the outgoing tab snapped to alpha 0 while the
  incoming one faded in, leaving an empty frame. Outgoing tabs now fade out
  over 120 ms (crossfade).
- **WebView viewport & flash**: in-app browser and captcha WebViews now use
  wide viewport + overview scaling (pages no longer render wider than the
  screen) and a theme-matched opaque background (no black flash on load).
- **Header scrim**: the floating top bar's gradient is more opaque mid-collapse
  so scrolling card text no longer ghosts through the pill row.
- **Theme switch dissolve**: light/dark changes now wash through a short
  background-colored veil instead of cutting abruptly (disabled under Reduce
  Motion).


## [1.0.0-beta33] - 2026-12-25

### Winter Holidays update + web app
- Android winter card gets a garland, a New Year countdown with correct
  ru/be/en plurals, and — during the official РБ winter break (Dec 25 – Jan 10)
  — a "Winter Break!" state with days left (`SeasonalEffects`, new strings in
  all locales, regression tests).
- **Web app (`web/`)**: a static Liquid Glass (iOS 26/27 HIG) client for
  iPhone/iPad/Mac/PC — Home, Diary by weeks with homework checkmarks, Report
  Card, Subjects forecast, Profile with theme/language/motion/contrast
  settings, live winter countdown and snowfall. Demo data only: schools.by has
  no public CORS API, real sign-in stays in the Android app.
- Apple design audit documented in `docs/APPLE_DESIGN_AUDIT.md` (Liquid Glass
  navigation-only, 44pt targets, 17pt body/Dynamic Type, AA contrast,
  Reduce Motion/Transparency, concentric corners, safe areas).

### Audit fixes follow-up (997074b, independently verified)
- Cross-account leak: signing in as a different pupil after logout now always
  wipes the Room cache, even when the asynchronous logout wipe was cancelled by
  the fast re-login (or never ran before process death). The same pupil signing
  in after session expiry still keeps the cache.
- Late network responses can no longer resurrect a session cookie after logout
  or session expiry: cookie intake closes on clear/expire and re-opens only at
  a fresh login or the explicit captcha WebView sync.
- Memory-only session storage (encrypted store unavailable): completed-homework
  and unseen-mark keys now accumulate instead of keeping only the last key.
- Full-quarter diary replacement is atomic: delete + week inserts run in one
  Room transaction, so cancellation cannot leave an empty/half-written cache.
- Home screen: background snapshot computation no longer overwrites newer UI
  state with a stale copy (stuck sync indicator) — results are CAS-published
  and recomputed on contention.
- Release workflow: the dispatched version must match `versionName` in
  `app/build.gradle.kts`, otherwise the release fails before building.

### Ported fixes from GPT Astra snapshot (reviewed, adapted)
- Forecast calculator is fail-closed: non-positive grades expand to empty, garbage
  digits poison the whole token, annual forecast filters to 1..10, impossible
  target/grade inputs return null — plus regression tests.
- Contrast regression test: every accent holds AA on buttons and badges; secondary
  token deepened to `#606064` (was 4.16 on surfaceVariant), light tertiary is now
  deep green `#1C7533` (only feeds unknown-mark badges).
- Checkable circle and switch use `toggleable` (native localized state announcements);
  large titles expose heading semantics; tab bar/rail icons no longer double-announce.
- System "Remove animations" applies live via a settings observer.
- Pull indicator skips the grow effect under reduce motion.
- Skipped from the snapshot: alternate accent/error hexes (kept measured values),
  README stack wording (kept, more accurate), 48 dp segmented control (un-iOS-like).

### Crash + tab-bar + animation fixes (beta28)
- Fixed crash on Diary/Profile tabs: `MarkBadge` rounded `NaN` for non-numeric marks
  (absence "н" parses to an empty list) — the emptiness guard now runs before averaging.
- Restored tap-to-switch on the bottom bar, segmented control and rail: items expose
  only a semantics onClick, so the scrub overlay must also commit tap-ups on release.
- Minimized tab bar: the fading label now collapses its layout height around the
  center, keeping the icon vertically centered.
- Simulator delta line fades in/out instead of blinking.
- "Other marks" on Home expand/collapse as one calm uniform fade (preview badges
  crossfade) instead of a per-row spring cascade.
- Update prompt survives rotation: the throttled recheck no longer wipes it.

### Apple HIG audit fixes (contrast, haptics, keyboard)
- Contrast: calibrated grade-text hues (`getGradeTextColor`) for squircle/ring marks and
  the Subjects forecast outcome pill; trend-delta pill glyphs deepened/lifted (worst case
  was 1.7:1); light error `#DE2F27`, Aqua/Emerald/VeryPeri accents deepened — all small
  text now holds WCAG AA 4.5:1 in both themes.
- Haptics: switch uses ToggleOn/ToggleOff; scrubs use SegmentTick;
  plain CTA buttons no longer tick; re-tapping the active tab/segment stays silent; tab
  bar/segmented/rail scrub overlays commit only after real movement (one tap = one haptic).
- Login keyboard: the Next key now advances focus to the password field.
- News overlay dismisses via X (modal presentation) instead of a back arrow.
- Accessibility: switch state is announced localized (Включено/Выключено), external-link
  chips expose the button role to TalkBack.

### Fixed

- Пустые четвертные и годовые отметки теперь показывают live-прогноз, а не
  маскируют его пустым значением из сохранённого табеля.
- Ошибка временного сохранения cookie больше не помечает снимок как сохранённый:
  следующий ответ сети повторяет запись, а причина видна в журнале.
- Неожиданные ошибки репозитория в ViewModel отображаются через общую локализацию
  ошибок, а обновление профиля сообщает о неудаче вместо молчаливого сброса.
- Общие сигнатуры glass-компонентов больше не ссылаются напрямую на API 33
  `RuntimeShader`, сохраняя безопасную загрузку UI на Android 8–12.
- Градиенты AGSL используют корректный возрастающий интервал `smoothstep`,
  исключая зависимое от GPU поведение рендеринга.
- Уведомления о новых отметках снова работают на Android 8–12: проверка разрешения
  `POST_NOTIFICATIONS` (существует только с API 33) больше не блокирует показ
  уведомлений и тестовое уведомление на старых устройствах. Если уведомления
  отключены в системе, приложение показывает подсказку вместо молчания.
- Поиск контрольных/самостоятельных в домашнем задании, разбор класса из профиля
  и номеров четвертей стали Unicode-корректными: заглавная кириллица
  («КОНТРОЛЬНАЯ», «2 ЧВЭРЦЬ») распознаётся одинаково на устройстве и в unit-тестах.
- Решение капчи больше не засчитывается по одному URL `/pupil/`: любая страница
  обязана пройти JS-проверку маркеров, иначе незакрытый оверлей капчи вызывал ложное
  «решено» и цикл повторных входов. Страница капчи всегда загружается свежей, без кэша.
- Первые отметки четверти теперь присылают уведомление и попадают в «новые», даже если
  в кэше ещё не было ни одной оценки (раньше первая волна отметок терялась молча).
- HTTP-ошибки 404/500 со страницей входа больше не маскируются под «сессия истекла».
- Проверка недели на принадлежность четверти больше не ломает синхронизацию при
  неизвестном формате id недели.
- Отмена корутины больше не превращается в ложную ошибку сети: `CancellationException`
  пробрасывается из сетевого слоя и проверки обновлений.
- LIKE-запросы к БД экранируют `_`/`%` в id, список четвертей читается в
  детерминированном порядке, а обновление с очень старых схем БД пересоздаёт кэш
  вместо падения при старте.
- После входа адрес школы проверяется до использования: некорректный поддомен даёт
  понятную ошибку входа, а не «неверный ввод» на следующих экранах.
- Выход из аккаунта больше не инициализирует потоки состояния ради их очистки.
- Убраны последние `!!` в UI-коде; сравнение хостов, схем и служебных строк переведено
  на `Locale.ROOT` (корректно при турецкой и других локалях устройства).
- Версия приложения читается без deprecated `getPackageInfo`.
- Ссылки со встроенными логином/паролем отклоняются; AIA-загрузчик TLS блокирует
  дополнительные зарезервированные диапазоны (TEST-NET-1/2/3, 2001:db8::/32).
- Лента отметок предмета получила стабильные ключи элементов (бейджи больше не
  перепутываются при изменении списка).
- Средние баллы форматируются по локали устройства («9,50» в RU/BY вместо
  навязанной точки), а не всегда через `Locale.US`.
- Введённый логин, открытые шторки/диалоги и диалог обновления переживают поворот
  экрана (`rememberSaveable`); пароль осознанно остаётся только в `remember`.
- Кликабельные карточки, строки настроек, переключатели недель и бейджи симулятора
  получили семантические роли для TalkBack; выбор акцента — радиокнопка с состоянием.
- Удалён неиспользуемый `TelegramPillChip`.
- Стеклянные панели больше не теряют рефракцию после смены темы/акцента: заливка
  бэкдропов идёт через `rememberFilledLayerBackdrop`, чей цвет читается свежим в
  draw-фазе, а координаты записанного слоя не сбрасываются (8 мест: нижняя панель,
  новости, свитч, сегменты, слайдер, rail, шапки диалогов).
- Pull-to-refresh показывает детерминированную дугу процесса при натяжении, а не
  сразу спиннер.
- Заголовки секций на главной получили тач-зону 48.dp; CTA-кнопки — лёгкий
  тактильный тик, как у табов и свитчей.
- Добавлены пропущенные многоточия в бейджах/превью/подписях; increase-contrast
  заливки переведены на токен `DarkSurfaceVariant`; убраны избыточные проверки и
  no-op модификаторы.

### Changed

- Ручной релиз проверяет формат версии до выполнения shell-команд; bootstrap SDK
  устанавливает платформу `android-37`, а скриншоты из fork PR не публикуются в ветку.
- Целевая SDK повысена до API 36 для Android 16, при сохранении minSdk 26
  и безопасной деградации стеклянных эффектов на старых версиях.
- Сборка и скриншоты выполняются без токена записи; jobs публикации отделены от
  выполнения кода, а релиз разрешён только из доверенной ветки `main`.
- Bootstrap SDK повторно проверяет весь набор платформ и инструментов после
  прерванной установки; screenshot workflow завершается ошибкой при пропущенной вкладке.
- Удалена неиспользуемая устаревшая ZIP-копия проекта.
- Время последней синхронизации форматируется через `java.time` вместо
  `SimpleDateFormat`; лимит отметок для аттестации в UI берётся из константы
  `MIN_MARKS_FOR_ATTESTATION`, а не захардкожен.
- Раздел «Стек» в README приведён к фактическим версиям (Gradle 9.5, AGP 9.1,
  Kotlin 2.3, compileSdk 37).

### Added

- Регрессионные тесты: уведомления о первых отметках четверти, заглавная кириллица
  в детекторе контрольных, неизвестные форматы id недель, экранирование LIKE,
  отклонение ссылок с userinfo, импорт cookies из WebView капчи в OkHttp-jar.
- Совместимый хелпер чтения версии приложения (`util/PackageInfoCompat`).

## [1.0.0-beta27] — 2026-12-16

Доработка Liquid Glass по документации Apple iOS 26 (WWDC25 219/356) и iOS 27 (WWDC26):
единая оптика для телефона и планшета, адаптация всех стеклянных элементов под слайдер
прозрачности и настройки доступности, устранение дублирующих слоёв и доводка тач-целей.

### Changed

- **Единая оптика iOS 27 (`GlassKit` + `io.github.kyant0:backdrop`)**: общий модификатор
  `Modifier.liquidGlassBackdrop(...)` (3-уровневый пайплайн `drawBackdrop` (`vibrancy()` +
  `blur()` + `lens()` на API 31+) → `Haze` → калиброванная подложка) применён ко всем
  элементам Liquid Glass: нижнему таб-бару, планшетному рейлу навигации
  (`LiquidGlassNavigationRail`), плавающему топ-бару с мягким Scroll Edge Scrim
  (`LiquidGlassTopBar`) и парящей капсуле заголовка (`LiquidGlassTopTitlePill`), кнопкам
  `LiquidGlassIconButton`, группам действий `LiquidGlassActionGroup`, индикатору
  pull-to-refresh (`LiquidGlassPullIndicator`), переключателю недель Дневника, бегунку
  `AppleSegmentedControl`, перетаскиваемому бегунку `AppleGlassSlider` и невыбранным
  чипам `TelegramPillChip`.
- **Слой-захват фонов (`LayerBackdrop`)**: `AmbientBackdrop` экспортирует
  `LocalAmbientBackdrop`, каждый экран комбинирует его со скроллируемым списком через
  `rememberCombinedScreenBackdrop`, а диалоги (`CaptchaDialog`, `InAppBrowserDialog`) и
  оверлей новостей (`NewsScreen`) изолированы со своими локальными `LayerBackdrop`.
- **Стеклянная кромка и чистая линза iOS 27**: откалиброваны нелинейные кривые
  `resolveLensSurfaceAlpha`, `resolveLensBlurRadius` и `resolveLensRefractionScale` —
  при минимальной прозрачности (`glassClarity = 0`) отключается размытие и снимается
  молочная дымка, оставляя чистую преломляющую оптическую линзу. У `liquidGlassRim` усилено
  разграничение кромок и сужен внутренний блик к самому краю.
- **Переключатели и кнопки в стиле iOS 27**: `AppleSwitch` превращается в преломляющую
  каплю Liquid Glass над треком при нажатии и переключении; все сегментные контролы
  (тема, стиль отметок, язык, интервал синхронизации, четверти, сортировка) получили
  полностью капсульную форму, удержание и ведение пальцем с увеличительной линзой и
  выбором при отпускании; `LiquidGlassBottomBar` и `LiquidGlassNavigationRail`
  поддерживают удержание и перетаскивание по вкладкам с переключением вкладки строго
  после отпускания пальца; `LiquidGlassIconButton`, `LiquidGlassActionGroup`,
  `ApplePrimaryCapsuleButton`, `AppleTintedCapsuleButton`, `TelegramPillChip`,
  `AppleChecklistButton`, `AppleGroupedRow`, кнопки смены недель в Дневнике,
  кнопки симулятора оценок и палитры акцентов Pantone получили мгновенный (0 мс) отклик
  при удержании пальца: набухание с чистой преломляющей линзой, радиальный блик под пальцем
  и пружинные анимации (включая плавную анимацию заголовка топ-бара и сдвиг стрелок).

### Fixed

- Доступные области касания ≥ 48.dp в `GlassActionSlot` (группа действий в шапке),
  `TelegramPillChip`, `AppleGlassSlider` и кнопках переключения недель в `DiaryScreen`.
- Восстановлена сборка и unit-тесты после рефакторинга `beta26`: удалён устаревший
  `PrivacyPolicySheet.kt`, обновлён вызов `syncDiary(force = true)` в `DiarySyncWorker`,
  добавлены `resolveSingleMarkText` в `NotificationHelper`, `FakeSessionStorage` и вызов
  `dedupeDaysByDate` в тестах.

## [1.0.0-beta26] — 2026-12-16

Сверка с WWDC25 «Get to know the new design system» (сессия 356) и её
принципами структуры и непрерывности.

### Changed

- Топ-бар без жёсткого разделителя: границу между контентом и панелью даёт
  только scroll-edge блюр, как рекомендует Apple («scroll edge effects
  replace hard dividers with subtle blur»).
- Планшетный рейл использует ту же линзу (Backdrop), что телефонный
  таб-бар: одна анатомия и материалы на всех формах.
- Диалог капчи «материализуется» при появлении (масштаб+прозрачность
  пружиной), в духе materialize-анимации стекла у Apple.
- Бегунок сегментных переключателей при переключении тянется до ~1,45×
  ширины сегмента и оседает пружиной — morph, как в клипах Apple.
- Бегунок слайдера — широкая стеклянная капсула (как у Apple), тянется
  при перетаскивании.
- На Главной остался один индикатор синхронизации (тонкая полоса под
  шапкой): спиннеры из карточек, пилюли среднего балла и кнопки обновления
  убраны — тексты состояний загрузки сохранены.
- Индикатор «потяни-обнови» — стеклянный диск с ободком и тенью, масштаб и
  прозрачность от дистанции жеста, вместо стоковой Material-плашки.

### Added

- Поддержка старых планшентов Huawei (EMUI/HarmonyOS): `minSdk` снижен
  с 33 до 26 (Android 8.0). Раньше APK не устанавливался на устройства с
  API 26–32. Стеклянные эффекты деградируют по уровням: 33+ — линза,
  31+ — блюр фона, ниже — полупрозрачная вуаль; приложение не требует
  Google Play Services и ставится напрямую.

- Проверка новой версии при запуске: не чаще раза в сутки приложение
  анонимно спрашивает GitHub Releases; если вышла версия новее, показывает
  стеклянный диалог с кнопками «Обновить» (страница релиза) и «Позже»
  (запоминает отложенную версию). При любой сетевой ошибке — молча.
  Отражено в `PRIVACY.md`.

### Fixed

- «Бесконечная загрузка» на Главной: у синхронизации теперь таймаут 90 с и
  гарантированный сброс состояния загрузки; задержки догрузки недель
  снижены (1200→400 мс), страница перестаёт «висеть» на полминуты.
- Центр переключателя недель в Дневнике: когда там дата, а не кнопка —
  это просто текст без подложки-пилюли; кнопка «К текущей неделе» —
  тонированное стекло с ободком.
- Средний балл в момент загрузки показывает «—» вместо 0.00.

### Fixed

- Скрипт `scripts/bootstrap-android-sdk.sh` ставит SDK в постоянный
  каталог `$HOME/.android-sdk`, переживающий остановки Codespace
  (каталог /tmp стирается при перезапуске машины).


## [1.0.0-beta25] — 2026-12-16

Контроль и анимации доведены до Liquid Glass после полного обзора на
реальном устройстве: стеклянный слайдер, кнопки с бликом, ни одной стоковой
Material-кнопки, плавное появление графика.

### Added

- **Стеклянный слайдер** для «Прозрачности стекла»: тонкая дорожка и круглый
  полупрозрачный бегунок с бликом, ободком и тенью, который «разбухает»
  под пальцем при перетаскивании — как в iOS. Тап по дорожке перемещает
  значение; доступна озвучка TalkBack.
- Кроссфейд графика среднего балла при догрузке недель: линия мягко
  растворяется в новую форму вместо мгновенной перерисовки.

### Changed

- Основная кнопка получила блик тонированного стекла (светлая волна сверху и
  лёгкая тень снизу) вместо плоской заливки.
- Круглые кнопки в шапках — сильнее зенитный блик, ободок и тень.
- Бегунок сегментных переключателей — выраженный градиент стекла; дорожка в
  светлой теме — фирменная приглушённая, чтобы бегунок читался на белых
  карточках.
- Шторка прогноза — сплошной контейнер уровня `surfaceContainerHigh` вместо
  полупрозрачной поверхности, со стеклянной кромкой по верхнему краю.
- Кнопки тулбара Главной (новости + обновление) сгруппированы на одной
  стеклянной поверхности с разделителем, как toolbar-группы в iOS.
- Таб-бар «материализуется» при появлении (масштаб+прозрачность+подъём
  пружиной AppleSprings.Transition).

### Fixed

- Убраны последние стоковые Material-кнопки: кнопка проверки в баннере,
  «Отмена» в диалоге выхода и «Закрыть» в восстановлении пароля — теперь
  стеклянные капсулы; «Отметить всё прочитанным» и «Забыли пароль» — текстовые
  кнопки без Material-хрома; глаз пароля — без стандартного кружка.
- Reduced Motion теперь соблюдается везде: индикатор загрузки под шапкой и
  пилюли загрузки на Главной, Табеле и входе больше не анимируются при
  системном ограничении анимаций.
- Внутренние дубли пружин заменены общими пресетами AppleSprings (включая
  IntOffset-вариант для слайдов) — поведение единообразно.

## [1.0.0-beta24] — 2026-12-16

Liquid Glass по документации Apple: настоящая линза на плавающем таб-баре,
стекло только в навигационном слое, режимы доступности стекла. Плюс крупный
пакет исправлений надёжности после аудита и проверки на реальном аккаунте.

### Added

- **Настоящее преломление (линза) в плавающем таб-баре.** Контент экрана
  записывается в графический слой, и капсула пропускает его через шейдер
  Apple-стиля: прямые линии под стеклом изгибаются у краёв, со свечением при
  касании и лёгкой хроматической дисперсией. Размытие уменьшено в разы —
  стекло держится оптикой края, а не «молоком», как у Apple. На слабых
  устройствах и в режиме энергосбережения — автоматический откат к блюру.
- **Сворачивание таб-бара при прокрутке** (как `tabBarMinimizeBehavior` в iOS):
  при чтении вниз капсула превращается в компактную круглую панель только с
  иконками, при прокрутке вверх — раскрывается обратно.
- **Настройки стекла** (Профиль → Оформление): слайдер прозрачности
  «от совсем прозрачного до плотного тонированного», переключатели
  «Уменьшить прозрачность» и «Высокий контраст» — аналоги доступности Apple.
- Настоящий кроссфейд экранов при переключении вкладок (уходящий экран мягко
  растворяется под входящим вместо мгновенного среза).

### Changed

- **Иерархия слоёв по HIG Apple:** стеклянные карточки контента заменены на
  сплошной стандартный материал. Стекло осталось только в навигации и
  контролах (таб-бар, шапки, сегменты, переключатель недели, шторки) —
  контент больше не «плавает», интерфейс стал спокойнее и читаемее.
- Фоновый градиент-сетка приглушена вдвое: теперь сквозь стекло просвечивает
  именно контент, а не декорация.
- Тулчейн обновлён до последних версий: Gradle 9.5, AGP 9.1, Kotlin 2.3.10,
  Compose BOM 2026.11.01, compileSdk 37 (targetSdk не менялся).

### Fixed

- Капча больше не всплывает сама при холодном старте в новостях и аналитике:
  все фоновые синхронизации показывают кэш и пассивный баннер; ошибки
  новостей теперь видны на экране, а не теряются молча.
- Исправлен протокол детектирования решения капчи: раньше JS-путь никогда
  не срабатывал из-за несовпадения формата ответа; «решено» теперь требует
  позитивных признаков авторизованной страницы.
- Полная перезагрузка четверти больше не уничтожает кэш при обрыве сети:
  вся четверть сначала загружается в память, и только потом заменяет кэш.
- После перезапуска дневник больше не показывает «следующую неделю»,
  предзагруженную в фоне, как текущую.
- Новые отметки не сообщаются дважды при фоновой догрузке недель.
- Фоновый воркер после капчи/истечения сессии ставит сеть на паузу на 6 часов
  вместо запросов по расписанию.
- Куки не отправляются на чужие поддомены портала; одноимённые куки с разными
  путями не теряются; после логина проверяется, что редирект не ушёл с
  schools.by на чужой домен.
- Отключён HTTP-кэш для HTML портала: устаревший дневник из кэша больше не
  может воскреснуть (офлайн-кэш теперь только Room).
- Уведомления о новых отметках теперь привлекают внимание при каждом новом
  пакете, а не только при первом.
- Смена аккаунта чище: экраны главного меню пересоздаются при каждом входе и
  не держат данные предыдущего аккаунта; асинхронная очистка при выходе не
  может стереть данные после быстрого повторного входа.
- После входа на главной больше не показываются ложные «уроков нет» и
  «отметок ещё нет» на время загрузки — отображаются состояния загрузки.
- Сброс системного языка корректно возвращает локаль по умолчанию; дефолтный
  интервал фоновой синхронизации приведён к одному значению (30 минут).

## [1.0.0-beta23] — 2026-12-15

Полировка Liquid Glass и мелкие исправления после beta22.

### Fixed

- Индикатор «потяни-обнови» больше не прячется под строкой состояния: он
  опущен под системный отступ и оформлен стеклянным диском с акцентной дугой.
- Переключатель недели в дневнике получил ту же стеклянную грань и мягкую
  тень, что и остальные карточки.
- Средний балл рядом с графиком и последняя точка графика могли расходиться:
  заголовок считал среднее средних по предметам, график — среднее по всем
  отметкам. Теперь график использует ту же формулу, цифры совпадают.
- Капча не будет всплывать сама при запуске и открытии вкладок: фоновые
  синхронизации показывают кэш и пассивный баннер с кнопкой проверки, а
  пройденная проверка сохраняется между запусками приложения.

### Changed

- Вертикальная навигационная панель (планшеты, широкие окна) переведена с
  AGSL-шейдера на общий слой размытия: теперь она прозрачнее, следует за
  прокруткой и совпадает по материалу с плавающим таб-баром.

## [1.0.0-beta21] — 2026-12-14

Патч-релиз: исправлен ложный баннер ошибки после успешной синхронизации.

### Fixed

- После успешного обновления данных на главной (и в других вкладках) мог
  появляться баннер «Что-то пошло не так»: маппинг ошибок вызывался даже при
  отсутствии ошибки. Теперь он вызывается только для реальных сбоев.
- Проверено на эмуляторе Android 15: все вкладки, тёмная тема, три языка,
  тестовое уведомление, холодный старт и перезапуск процесса — без падений.

## [1.0.0-beta20] — 2026-12-14

Первый релиз с настоящей release-подписью и полным обновлением дизайна.
Заменяет незарелиженные ботовские сборки beta17–beta19.

### Added

- CI-workflow (`.github/workflows/ci.yml`): unit-тесты, lint и debug-сборка на PR и в `main`.
- Workflow ручного релиза (`.github/workflows/release.yml`): подписанный APK и `mapping.txt`
  в GitHub Releases.
- Документация: `docs/RELEASING.md`, `PRIVACY.md`, `SECURITY.md`, `CONTRIBUTING.md`.
- Шрифт Inter Variable (кириллица, начертания 400–700) вместо двух латинских шрифтов.
- Собственный набор из 41 иконки `AppIcons` (геометрия Lucide, стиль SF Symbols).
- Полные светлая и тёмная цветовые схемы, монохромная адаптивная иконка, light/dark splash.
- Pull-to-refresh на главной, в дневнике и новостях, тактильный отклик на переключателях.
- Экспорт схемы Room и миграция 4→5, плюральные формы строк, `localeConfig` и режим
  «Системный язык».
- Юнит-тесты разбора номеров четвертей и маппинга ошибок в UI-категории.

### Changed

- Release-подпись вынесена в `keystore.properties` / переменные окружения и больше не
  использует debug-ключ. Сборка без ключа завершается ошибкой.
- Debug-сборка использует стандартную подпись AGP и снова работает из чистого checkout.
- Gradle обновлён до 8.9 (поддерживаемая связка с AGP 8.6), зафиксирован JDK 21.
- Lint включён как гейт сборки (`abortOnError`), отчёты сохраняются в CI.
- `versionCode` 21, `versionName` 1.0.0-beta20.
- Сессия и cookies хранятся только в `EncryptedSharedPreferences`; при недоступности
  хранилища приложение работает fail-closed и требует повторного входа.
- Уведомления переиспользуют один ID, группируются через InboxStyle и очищаются при выходе.
- Сетевой слой: системные CA в release, кэш и таймауты OkHttp, внешние ссылки
  (не schools.by) открываются в браузере.
- Числа четвертей вместо русских подписей во внутренней модели; поддержка reduce motion
  во всех анимациях; изображения новостей переведены в WebP.

### Removed

- Автоматический daily-workflow с коммитами в `main` и публикацией debug-подписанного APK.
- Посторонние файлы из репозитория: `RedragonRGBSync/` (82 МБ), `public/`, `metadata.json`.
- `material-icons-extended` и неиспользуемые строковые ресурсы.

### Fixed

- Устранены все non-null assertions (`!!`) в основном коде.
- Починены холодный старт с дисковым I/O вне главного потока, обработка истечения сессии,
  отмена фоновой синхронизации при выходе и повторные сетевые запросы при переходах.
- Устранены предупреждения lint `ObsoleteSdkInt` (minSdk 33) и `ModifierParameter`.

### Security

- В release отключено доверие пользовательским CA; добавлен явный корневой сертификат
  GlobalSign для школ с устаревшим системным хранилищем.
- `allowBackup=false` и правила data extraction исключают выгрузку сессии.

## [1.0.0-beta16] — 2026-12-13

Текущая опубликованная beta-сборка. Точка отсчёта для контролируемых релизов.
