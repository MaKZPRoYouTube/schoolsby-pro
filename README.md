# Scholar

[![Проверки main](https://github.com/MaKZPRoYouTube/schoolsby-pro/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/MaKZPRoYouTube/schoolsby-pro/actions/workflows/ci.yml)

**Электронный дневник для Android 8.0 и новее.** Scholar — неофициальный клиент
[schools.by](https://schools.by). Посмотрите расписание, отметьте сделанное домашнее задание
и проверьте, как следующая отметка повлияет на средний балл. Загруженные недели доступны без сети.

**[Скачать Scholar для Android](https://github.com/MaKZPRoYouTube/schoolsby-pro/releases/latest)** · **[Открыть веб-демо](https://makzproyoutube.github.io/schoolsby-pro/)** · [Что изменилось в 1.0.0](docs/releases/v1.0.0.md) · [Конфиденциальность](PRIVACY.md) · [Сообщить об ошибке](https://github.com/MaKZPRoYouTube/schoolsby-pro/issues/new?template=bug_report.yml)

## Первый запуск

1. На странице **Releases** раскройте **Assets** нужной версии и скачайте файл с расширением `.apk`. Версии с пометками `beta` и `rc` предназначены для тестирования.
2. Откройте APK на Android. Для обновления установите его поверх предыдущей версии Scholar без удаления приложения.
3. Введите логин и пароль от schools.by или выберите **«Демо-режим (без входа)»**, чтобы попробовать приложение на вымышленных данных. Аккаунт Google не требуется.

Scholar обращается к сайту школы напрямую. Пароль не сохраняется. Если защищённое хранилище недоступно, на экране входа появится предупреждение: текущий сеанс и дневник останутся только в памяти до перезапуска. В обычном режиме вход в демо заменяет сохранённый дневник учебным примером.

## Что внутри

| Главная | Дневник | Табель | Предметы |
| :---: | :---: | :---: | :---: |
| ![Средний балл и динамика за четверть](https://raw.githubusercontent.com/MaKZPRoYouTube/schoolsby-pro/ui-screenshots/light-1-home.png) | ![Уроки, задания и отметки за день](https://raw.githubusercontent.com/MaKZPRoYouTube/schoolsby-pro/ui-screenshots/dark-2-diary.png) | ![Четвертные и годовые отметки](https://raw.githubusercontent.com/MaKZPRoYouTube/schoolsby-pro/ui-screenshots/light-3-report.png) | ![Прогноз и предметы, требующие внимания](https://raw.githubusercontent.com/MaKZPRoYouTube/schoolsby-pro/ui-screenshots/dark-4-subjects.png) |

*Демо-режим, светлая и тёмная темы. [Все снимки экранов](https://github.com/MaKZPRoYouTube/schoolsby-pro/tree/ui-screenshots).*

- **Учёба.** Расписание по неделям, домашние задания, отметки и пропуски. В прогноз можно добавить пробные отметки. Они видны только вам и не меняют школьный табель.
- **Новости и календарь.** Объявления школы, даты четвертей, каникул и экзаменов в Беларуси.
- **Уведомления.** Фоновая синхронизация и оповещения о новых отметках. Частота проверки настраивается в профиле.
- **Оформление.** Русский, белорусский и английский языки, выбор темы и палитры, повышенный контраст и уменьшение анимации.

Дневник с реальными данными доступен в Android-приложении. В [веб-демо](https://makzproyoutube.github.io/schoolsby-pro/) можно попробовать пять разделов на примере вымышленного ученика. [Как устроен сайт](web/README.md).

## Помощь

Для [отчёта об ошибке](https://github.com/MaKZPRoYouTube/schoolsby-pro/issues/new?template=bug_report.yml) укажите версию Scholar, модель устройства и Android. Для скриншотов используйте демо-режим. Не публикуйте данные школьников, пароль или адрес личной страницы. О проблемах безопасности сообщайте [приватно](SECURITY.md).

## Разработка

Откройте корень проекта в Android Studio. Нужны **JDK 21**, Android SDK Platform **37**, Python 3 для проверки выпуска и Node.js 22+ для тестов сайта. Путь к SDK задайте через `ANDROID_HOME` или `sdk.dir` в `local.properties`. В репозитории есть Gradle Wrapper.

```bash
python3 -B -m unittest discover -s scripts
python3 -B scripts/web_resources.py --check
node --test scripts/web.test.cjs
./gradlew testDebugUnitTest lintDebug lintRelease assembleDebug
```

<details>
<summary>Команды для Windows PowerShell</summary>

```powershell
python -B -m unittest discover -s scripts
python -B scripts/web_resources.py --check
node --test scripts/web.test.cjs
.\gradlew.bat testDebugUnitTest lintDebug lintRelease assembleDebug
```

</details>

Отладочная сборка появится в `app/build/outputs/apk/debug/app-debug.apk`. Пакет `by.schoolbypro.debug` устанавливается отдельно от `by.schoolbypro`. Для обновления установленной версии требуется постоянная подпись Scholar.

| Раздел | Содержание |
| --- | --- |
| [Приложение](app/src/main/java/by/schoolbypro) | Kotlin, Jetpack Compose, Material 3, Coroutines и Flow. Сеть: OkHttp и Jsoup. Данные: Room, защищённые настройки и WorkManager. |
| [Тесты](app/src/test) · [Схемы Room](app/schemas) | Разбор страниц, синхронизация, миграции базы, Compose и уведомления на Robolectric. |
| [Участие в разработке](CONTRIBUTING.md) | Ветки, pull request, выборочные тесты и проверка интерфейса в [GitHub Actions](.github/workflows). |
| [Выпуск APK](docs/RELEASING.md) · [Скрипты](scripts) | Подпись, проверка обновления и подготовка черновика релиза. Без настроенного ключа `assembleRelease` завершится ошибкой. |
| [Документация](docs/README.md) | Проверка перед выпуском, заметки к версиям и аудит интерфейса. |

## Лицензия

Код проекта — [MIT](LICENSE). Шрифт Inter — [SIL Open Font License 1.1](app/src/main/assets/licenses/Inter-OFL.txt). Текст лицензии шрифта включён в APK.
