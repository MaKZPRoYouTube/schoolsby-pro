# Scholar

Нативный Android-клиент электронного дневника [schools.by](https://schools.by): расписание,
отметки, прогноз четвертных оценок и календарь учебного года Республики Беларусь.

Приложение работает напрямую с сайтом школы и хранит данные локально. Аккаунт Google не
требуется. Не чаще раза в сутки приложение проверяет обновления через GitHub Releases.

[Скачать APK](https://github.com/MaKZPRoYouTube/schoolsby-pro/releases) · [Веб-версия](web/README.md) · [Разработчикам](CONTRIBUTING.md)

## Возможности

- вход через школьный поддомен schools.by с поддержкой капчи;
- дневник по неделям, домашние задания, отметки;
- табель и прогноз четвертных отметок;
- новости школы;
- календарь четвертей, каникул и экзаменов РБ;
- офлайн-кэш (Room) и фоновая синхронизация (WorkManager);
- уведомления о новых отметках;
- три языка интерфейса: русский, беларуская, English;
- светлая/тёмная тема и несколько цветовых палитр;
- демо-режим без учётной записи.

## Стек

- Kotlin 2.3, Jetpack Compose (Material 3), Coroutines/Flow
- Room + KSP, WorkManager
- OkHttp + Jsoup для разбора HTML schools.by
- EncryptedSharedPreferences для сессии
- minSdk 26 (Android 8.0), targetSdk 36, compileSdk 37
- Gradle 9.5, AGP 9.1, JDK 21

## Сборка

Требования: JDK 21 и Android SDK с платформой 37. Путь к SDK задаётся через
`ANDROID_HOME`/`ANDROID_SDK_ROOT` или `local.properties` (`sdk.dir=...`).

```bash
# debug-сборка (подписывается автоматическим debug-ключом AGP)
./gradlew assembleDebug

# unit-тесты
python3 -B -m unittest discover -s scripts
./gradlew testDebugUnitTest

# lint
./gradlew lintDebug lintRelease
```

Debug-APK появится в `app/build/outputs/apk/debug/`.
Пакет `by.schoolbypro.debug` устанавливается отдельно от `by.schoolbypro`.
В PowerShell из корня репозитория:

```powershell
python -B -m unittest discover -s scripts
.\gradlew.bat testDebugUnitTest lintDebug lintRelease assembleDebug
```

### Release-сборка

Release-APK должен быть подписан постоянным ключом, иначе обновления не установятся поверх
предыдущей версии. Ключ и пароли не хранятся в репозитории.

```bash
cp keystore.properties.example keystore.properties
# укажите существующий ключ Scholar и заполните параметры подписи
./gradlew assembleRelease
```

Без настроенной подписи задача `assembleRelease` завершится ошибкой — это сделано намеренно.
Подробная инструкция: [docs/RELEASING.md](docs/RELEASING.md).

## CI и релизы

- `.github/workflows/ci.yml` — тесты, lint для Debug и Release и debug-сборка на каждый PR и push в `main`.
- `.github/workflows/release.yml` — ручная сборка подписанного APK с файлом соответствий R8 и SHA-256
  (*Actions → Release APK → Run workflow*). По умолчанию создаётся черновик GitHub Release.
  Workflow проверяет сертификат Scholar, версии, минимальный Android, архитектуры и выравнивание APK.
  После проверки на устройстве можно опубликовать тот же черновик. Режим `artifacts` сохраняет файлы
  в Actions на 7 дней без создания тега или релиза. В публичном репозитории эти файлы доступны читателям.
  Новые версии `alpha`, `beta` и `rc` публикуются как предварительные. Встроенная проверка использует GitHub `releases/latest`, куда предварительные выпуски не попадают.

Изменения в `main` вносятся через pull request.

## Структура

```
app/src/main/java/by/schoolbypro/
  data/        сеть, парсеры, Room, репозиторий, защищённое хранилище
  domain/      календарь учебного года и доменные модели
  forecast/    расчёт прогноза отметок
  ui/          Compose-экраны, компоненты, темы, ViewModel
  util/        вспомогательные функции
  worker/      фоновая синхронизация и уведомления
app/src/test/  unit-тесты и обезличенные HTML-фикстуры
app/schemas/   схемы базы данных Room
docs/          процесс выпуска, заметки к версиям и аудит интерфейса
scripts/       подготовка Android SDK, проверка обновлений APK и автоматизация скриншотов
web/           статическая веб-версия
```

## Документация

- [docs/RELEASING.md](docs/RELEASING.md) — ключи, секреты CI, чек-лист релиза
- [docs/APPLE_DESIGN_AUDIT.md](docs/APPLE_DESIGN_AUDIT.md) — соответствие Apple HIG / iOS 27 Liquid Glass, зимнее обновление, матрица устройств
- [PRIVACY.md](PRIVACY.md) — какие данные обрабатывает приложение
- [CHANGELOG.md](CHANGELOG.md) — история версий
- [SECURITY.md](SECURITY.md) — как сообщить об уязвимости

## Лицензия

MIT — см. [LICENSE](LICENSE).
Шрифт Inter распространяется по [SIL Open Font License 1.1](app/src/main/assets/licenses/Inter-OFL.txt). Текст лицензии входит в APK.
