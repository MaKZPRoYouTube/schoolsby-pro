# Release-процесс

## 1. Ключ подписи

Ключ создаётся **один раз** и используется для всех будущих версий. Потеря ключа или пароля
означает, что обновить уже установленное приложение будет невозможно — пользователям придётся
удалять его и ставить заново.

```bash
mkdir -p keystore
keytool -genkeypair -v \
  -keystore keystore/scholar-release.jks \
  -alias scholar \
  -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=Scholar, O=School.by PRO, L=Minsk, C=BY"
```

Затем создайте `keystore.properties` в корне репозитория (файл в `.gitignore`):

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
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

Готовый файл: `app/build/outputs/apk/release/app-release.apk`.
`mapping.txt` для расшифровки стектрейсов: `app/build/outputs/mapping/release/mapping.txt`.

Проверка подписи:

```bash
$ANDROID_HOME/build-tools/<version>/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

Отпечаток должен совпадать с release-ключом и **не** содержать `CN=Android Debug`.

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
3. Прогоните локально `./gradlew testDebugUnitTest lintDebug assembleRelease`.
4. Убедитесь, что release-APK подписан правильным ключом.
5. Запустите *Actions → Release APK → Run workflow* и укажите тег, например `v1.0.0-beta17`.
6. Проверьте опубликованный Release: APK, `mapping.txt`, заметки.
7. Установите APK поверх предыдущей версии на тестовом устройстве — обновление должно пройти
   без удаления приложения.

## 5. Чек-лист перед публикацией

- [ ] `versionCode` больше предыдущего
- [ ] unit-тесты и lint зелёные
- [ ] APK подписан release-ключом (не debug)
- [ ] установка поверх прошлой версии проходит успешно
- [ ] `mapping.txt` сохранён вместе с релизом
- [ ] проверены ru / be / en и светлая/тёмная тема
- [ ] ключ и пароли по-прежнему доступны в защищённом хранилище
