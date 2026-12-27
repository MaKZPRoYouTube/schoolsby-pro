# Участие в разработке

## Ветки и коммиты

- `main` — стабильная ветка, только через pull request.
- Рабочие изменения — в отдельной ветке (`feature/...`, `fix/...`).
- Коммиты — в формате Conventional Commits: `fix: ...`, `feat: ...`, `chore: ...`.

В `main` изменения попадают только через pull request. Автоматизация может
коммитить результаты в рабочие ветки `claude/**`, но не публикует их напрямую
в `main`.

## Перед PR

Записи экрана и скриншоты для ручной проверки храните локально в `captures/`.
Для публичного отчёта используйте демо-режим и убедитесь, что в кадре нет
данных школьников, логинов, уведомлений и адресов личных страниц.
Не добавляйте исходные видео в Git. Для проверки интерфейса доступен workflow `UI screenshots`.

```bash
python3 -B -m unittest discover -s scripts
./gradlew testDebugUnitTest lintDebug lintRelease assembleDebug
```

Для тестов проверки APK достаточно стандартной библиотеки Python 3. `testDebugUnitTest` включает тесты Compose и уведомлений на Robolectric (Android 8 и 15). При первом запуске нужен доступ к Maven Central для загрузки библиотек Android. Эмулятор и учётная запись школы не требуются. Для выборочной проверки входа, навигации, языков и уведомлений выполните:

```bash
./gradlew testDebugUnitTest --tests '*ScholarUiTest' --tests '*MainActivityTest' \
  --tests '*ScholarLocaleTest' --tests '*NotificationLanguageTest' \
  --tests '*NotificationHelperTest' --tests '*NotificationNavigationTest'
```

Для проверки смены аккаунта и учебного года, работы без сети и сохранения данных при обновлении Room:

```bash
./gradlew testDebugUnitTest --tests '*RepositorySyncTest' --tests '*AppDatabaseMigrationTest' \
  --tests '*SessionStorageFallbackTest' --tests '*CookieJarWebSyncTest' \
  --tests '*SecurityValidationTest' --tests '*ErrorMappingTest' \
  --tests '*DiaryContainerParserTest' --tests '*DiaryWeekParserTest' \
  --tests '*TermMarksParserTest' --tests '*ReportCardMergeTest' --tests '*NewsParserTest'
```

`RepositorySyncTest` проверяет, какая неделя открыта на экране и какие уроки записаны в базу. Даты в ответе сайта должны относиться к запрошенной календарной неделе. Например, на неделе с 31 августа занятия могут начаться во вторник, 1 сентября. Если в ответ попали дни соседней недели, сохранённые уроки должны остаться на месте.

Для проверки синхронизации тесты задерживают ответы вымышленной школы до повторного входа и воспроизводят ошибки записи в базе Room в памяти. Они также проверяют, что после повторного входа фоновая задача прошлого сеанса не показывает отметки и не устанавливает шестичасовую паузу. `CookieJarWebSyncTest` имитирует прерванный вход с локальным ответом OkHttp.

При добавлении таблицы с данными ученика включите её в `AppDatabase.replaceAccountData` и проверьте как успешную смену аккаунта, так и откат при сбое демо-входа. Используйте репозиторий `SchoolByApplication`: если защищённые настройки недоступны, он работает с отдельной базой в памяти. `SessionStorageFallbackTest` сверяет содержимое дисковой базы до и после временного входа на Android 8 и 15.

Экспорт схем Room в репозитории начинается с версии 5. Для проверки перехода 4 → 5 тест создаёт временную базу по `app/src/test/resources/fixtures/diary_v4.sql` с вымышленными данными. Это модель старой схемы. Установку поверх предыдущего APK нужно проверять отдельно.

Результаты: `app/build/reports/tests/testDebugUnitTest/index.html`. Перед публикацией отдельно проверьте подписанный APK на устройстве по [чек-листу релиза](docs/RELEASING.md).

PR должен:

- собираться из чистого checkout;
- не добавлять новых lint-ошибок;
- содержать тесты для исправленной логики;
- не включать ключи, пароли, `keystore.properties`, `local.properties` и build-артефакты.

## Стиль

- Kotlin official style, 4 пробела.
- Пользовательские строки — только в `strings.xml` (ru/be/en), без хардкода в коде.
- Новые зависимости — с обоснованием в описании PR.
