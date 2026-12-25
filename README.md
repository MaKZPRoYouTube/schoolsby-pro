# Scholar

Нативный Android-клиент электронного дневника [schools.by](https://schools.by): расписание,
отметки, прогноз четвертных оценок и календарь учебного года Республики Беларусь.

Приложение работает напрямую с сайтом школы и хранит данные локально. Аккаунт Google не
требуется, аналитики и сторонних SDK нет.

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
./gradlew testDebugUnitTest

# lint
./gradlew lintDebug
```

Debug-APK появится в `app/build/outputs/apk/debug/`.

### Release-сборка

Release-APK должен быть подписан постоянным ключом, иначе обновления не установятся поверх
предыдущей версии. Ключ и пароли не хранятся в репозитории.

```bash
cp keystore.properties.example keystore.properties
# при первом релизе создайте ключ (см. docs/RELEASING.md) и заполните пароли
./gradlew assembleRelease
```

Без настроенной подписи задача `assembleRelease` завершится ошибкой — это сделано намеренно.
Подробная инструкция: [docs/RELEASING.md](docs/RELEASING.md).

## CI и релизы

- `.github/workflows/ci.yml` — тесты, lint и debug-сборка на каждый PR и push в `main`.
- `.github/workflows/release.yml` — ручная сборка подписанного APK и публикация GitHub Release
  с `mapping.txt` (запускается через *Actions → Release APK → Run workflow*).

Автоматические коммиты в `main` и публикация APK без ревью отключены.

## Структура

```
app/src/main/java/by/schoolbypro/
  data/        сеть, парсеры, Room, репозиторий, защищённое хранилище
  domain/      календарь учебного года и доменные модели
  forecast/    расчёт прогноза отметок
  ui/          Compose-экраны, компоненты, темы, ViewModel
  worker/      фоновая синхронизация и уведомления
app/src/test/  unit-тесты и обезличенные HTML-фикстуры
```

## Документация

- [docs/RELEASING.md](docs/RELEASING.md) — ключи, секреты CI, чек-лист релиза
- [docs/APPLE_DESIGN_AUDIT.md](docs/APPLE_DESIGN_AUDIT.md) — соответствие Apple HIG / iOS 27 Liquid Glass, зимнее обновление, матрица устройств
- [PRIVACY.md](PRIVACY.md) — какие данные обрабатывает приложение
- [CHANGELOG.md](CHANGELOG.md) — история версий
- [SECURITY.md](SECURITY.md) — как сообщить об уязвимости

## Лицензия

MIT — см. [LICENSE](LICENSE).
