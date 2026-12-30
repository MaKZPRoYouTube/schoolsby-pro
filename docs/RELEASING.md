# Release-процесс

## 1. Ключ подписи

Для обновления Scholar используйте тот же ключ, которым подписан предыдущий APK. Android сравнивает
сертификаты. Новый ключ с тем же именем не позволит установить обновление поверх прежней версии.

Ориентиры для [официального beta34](https://github.com/MaKZPRoYouTube/schoolsby-pro/releases/tag/v1.0.0-beta34) (`versionCode = 35`):

- SHA-256 сертификата Scholar, общий для обновлений: `b0d69f65facaca43e71cac8275bf139fb33a5dcf254b0f8e0f31ec7003920b5a`.
- SHA-256 файла `Scholar-v1.0.0-beta34.apk`: `1c633c5100c1422c8f3e275352919dcb779322157383cbe79637c998e60fec8d`. У нового APK будет своя контрольная сумма.

Если ключ доступен только в GitHub Actions, перейдите к разделу 4. Для локальной подписи создайте
`keystore.properties` в корне репозитория (файл в `.gitignore`):

```properties
storeFile=keystore/scholar-release.jks
storePassword=<пароль>
keyAlias=scholar
keyPassword=<пароль>
```

**Сделайте резервную копию** `keystore/scholar-release.jks` и паролей в защищённом месте
(менеджер паролей, зашифрованный архив). Не коммитьте их в git.

Проверить отпечаток:

```bash
keytool -list -v -keystore keystore/scholar-release.jks -alias scholar
```

## 2. Локальная сборка

```bash
python3 -B -m unittest discover -s scripts
./gradlew testDebugUnitTest lintDebug lintRelease
./gradlew assembleRelease
```

Готовый файл: `app/build/outputs/apk/release/app-release.apk`.
`mapping.txt` для расшифровки стектрейсов: `app/build/outputs/mapping/release/mapping.txt`.

Для проверки обновления положите APK предыдущего выпуска в `dist/` и добавьте в `PATH` каталог
Android SDK Build Tools 35 или новее с `apksigner`, `aapt2` и `zipalign`. Пример для перехода с beta34 на RC1:

```bash
export PATH="$ANDROID_HOME/build-tools/36.0.0:$PATH"  # укажите установленную версию
python3 -B scripts/verify_update.py dist/Scholar-v1.0.0-beta34.apk \
  app/build/outputs/apk/release/app-release.apk v1.0.0-rc1 --previous-tag v1.0.0-beta34
```

Скрипт проверяет подписи обоих APK по отпечатку сертификата Scholar, пакет `by.schoolbypro`,
отсутствие отладочного режима, соответствие версий тегам и рост `versionCode` и `versionName`.
Версии сравниваются в том же порядке, что и в приложении: `alpha` → `beta` → `rc` → стабильная.
Повышение `minSdk` или потеря поддерживаемой архитектуры (ABI) останавливает выпуск.
Для нового APK `zipalign -c -P 16 4` проверяет выравнивание несжатых библиотек в архиве.
Скрипт работает без сети и без доступа к ключу. Перенос данных и запуск на устройствах со страницами
памяти 16 КБ нужно проверить отдельно.

## 3. Секреты GitHub Actions

Для workflow `Release APK` добавьте в *Settings → Secrets and variables → Actions*:

| Секрет | Значение |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 keystore/scholar-release.jks` |
| `RELEASE_STORE_PASSWORD` | пароль хранилища |
| `RELEASE_KEY_ALIAS` | `scholar` |
| `RELEASE_KEY_PASSWORD` | пароль ключа |

Пример подготовки base64:

```bash
base64 -w0 keystore/scholar-release.jks > keystore.b64
# содержимое keystore.b64 вставьте в секрет ANDROID_KEYSTORE_BASE64
```

## 4. Выпуск версии

1. Поднимите `versionCode` (обязательно) и `versionName` в `app/build.gradle.kts`.
2. Обновите `CHANGELOG.md`.
3. Прогоните проверки из раздела 2. Без локального ключа можно подготовить Debug, проверить R8, итоговый
   `mapping.txt`, ресурсы и профиль ART командой
   `./gradlew testDebugUnitTest lintDebug lintRelease assembleDebug :app:mergeReleaseComposeMapping :app:optimizeReleaseResources :app:compileReleaseArtProfile`.
4. Проверьте подписанный APK по разделу 2, если доступен постоянный ключ. В `Release APK` перед
   публикацией выполняется та же проверка с последним опубликованным APK, включая предварительные
   выпуски. Если его не удалось получить, публикация остановится.
5. После слияния PR запустите *Actions → Release APK → Run workflow* на `main`. Укажите новый тег `v` + `versionName`, например `v1.0.0-rc1`. Существующие теги повторно использовать нельзя. Выберите `mode`:
   - `draft` (по умолчанию) — сохраняет файлы в черновике GitHub Release. Этот режим подходит для закрытой проверки с последующей публикацией проверенной сборки.
   - `artifacts` — сохраняет архив `Scholar-<тег>-signed` в Actions на 7 дней без создания тега или релиза. В публичном репозитории артефакты могут скачивать пользователи GitHub с доступом на чтение.
   - `publish` — сразу публикует выпуск. Используйте только после согласования публикации.
6. Откройте черновик в *Releases* или распакуйте архив из *Actions*. Проверьте APK, `mapping-<тег>.txt` и файл `.apk.sha256`. В папке с APK выполните `sha256sum -c Scholar-<тег>.apk.sha256`, подставив тег вместо `<тег>`.
7. Установите подписанный APK поверх предыдущей версии на тестовом устройстве. Проверьте сохранность данных, интерфейс и уведомления по [чек-листу RC1](releases/v1.0.0-rc1.md).
8. Для режима `draft` сверьте заметки и убедитесь, что после сборки не вышла другая версия. После проверки опубликуйте этот же черновик через *Publish release*. Повторная сборка не требуется. Для `-alphaN`, `-betaN`, `-rcN` сохраните отметку *Pre-release*. Для стабильной версии используйте следующий `versionCode` и тег без суффикса.
9. После публикации стабильного выпуска запустите *Actions → Scholar website → Run workflow* на `main`. Проверьте [сайт](https://makzproyoutube.github.io/schoolsby-pro/) и обе ссылки на APK. До выхода стабильного APK сайт открывает страницу последнего публичного выпуска.

## 5. Прямая публикация APK (без Google Play)

Основной канал распространения — APK на странице GitHub Releases.

1. Соберите релиз локально (см. раздел 2).
2. Скопируйте APK и `mapping.txt` в `dist/` (папка в `.gitignore`):

   ```bash
   mkdir -p dist
   tag=v1.0.0-rc1  # замените на тег выпуска
   cp app/build/outputs/apk/release/app-release.apk "dist/Scholar-$tag.apk"
   cp app/build/outputs/mapping/release/mapping.txt "dist/mapping-$tag.txt"
   ```

3. Посчитайте контрольную сумму:

   ```bash
   (cd dist && sha256sum "Scholar-$tag.apk" > "Scholar-$tag.apk.sha256")
   ```

4. Создайте заметки `docs/releases/v<version>.md` и приложите APK, `mapping.txt` и
   контрольную сумму к релизу вручную либо через workflow.
5. Сохраните имя `Scholar-<тег>.apk`: при следующем выпуске workflow использует этот файл для проверки совместимости.

## 6. Чек-лист перед публикацией

- [ ] `versionCode` больше предыдущего
- [ ] unit-тесты и lint зелёные
- [ ] `verify_update.py` подтвердил совпадение сертификатов и совместимость параметров APK
- [ ] установка поверх прошлой версии проходит успешно
- [ ] `mapping.txt` сохранён вместе с релизом
- [ ] проверены ru / be / en и светлая/тёмная тема
- [ ] ключ и пароли по-прежнему доступны в защищённом хранилище
