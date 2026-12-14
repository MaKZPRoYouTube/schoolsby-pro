# Changelog

Все заметные изменения проекта фиксируются в этом файле.
Формат основан на [Keep a Changelog](https://keepachangelog.com/ru/1.1.0/),
версии следуют [Semantic Versioning](https://semver.org/lang/ru/).

## [Unreleased]

### Added

- CI-workflow (`.github/workflows/ci.yml`): unit-тесты, lint и debug-сборка на PR и в `main`.
- Workflow ручного релиза (`.github/workflows/release.yml`): подписанный APK и `mapping.txt`
  в GitHub Releases.
- Документация: `docs/RELEASING.md`, `PRIVACY.md`, `SECURITY.md`, `CONTRIBUTING.md`.

### Changed

- Release-подпись вынесена в `keystore.properties` / переменные окружения и больше не
  использует debug-ключ. Сборка без ключа завершается ошибкой.
- Debug-сборка использует стандартную подпись AGP и снова работает из чистого checkout.
- Gradle обновлён до 8.9 (поддерживаемая связка с AGP 8.6), зафиксирован JDK 21.
- Lint включён как гейт сборки (`abortOnError`), отчёты сохраняются в CI.
- `versionCode` 18, `versionName` 1.0.0-beta17.

### Removed

- Автоматический daily-workflow с коммитами в `main` и публикацией debug-подписанного APK.
- Посторонние файлы из репозитория: `RedragonRGBSync/` (82 МБ), `public/`, `metadata.json`.

## [1.0.0-beta16] — 2026-12-13

Текущая опубликованная beta-сборка. Точка отсчёта для контролируемых релизов.
