# RedragonRGBSync

**Программа синхронизации RGB-подсветки Redragon Ryze (K633) и Redragon Bomber с Windows 11 и игровыми приложениями.**

> [!NOTE]
> Позволяет использовать бюджетную периферию Redragon с любыми приложениями, поддерживающими синхронизацию подсветки, включая игры, мультимедиа и системные настройки Windows 11.

---

## ✨ Возможности

### 🎨 Встроенные эффекты подсветки (15 режимов)

| Эффект | Описание |
|--------|----------|
| **Static** | Статичный цвет / градиент |
| **Breathing** | Плавное пульсирование между цветами |
| **Color Cycle** | Плавная смена цвета по спектру |
| **Rainbow Wave** | Радужная волна по клавиатуре |
| **Reactive** | Подсветка при нажатии клавиш |
| **Ripple** | Круговая волна от нажатой клавиши |
| **Starlight** | Случайное мерцание клавиш |
| **Fire** | Реалистичная симуляция огня |
| **Rain** | Цифровой дождь (эффект Матрицы) |
| **Gradient Wave** | Волна с настраиваемым градиентом |
| **Snake** | Змейка с радужным хвостом |
| **Marquee** | Бегущие огни (как на вывеске) |
| **Audio Visualize** | Визуализация системного звука |
| **Screen Ambient** | Захват цветов экрана (Ambilight) |
| **Custom Animation** | Пользовательские анимации |

### 🌐 Интеграция с RGB-экосистемами

| Платформа | Поддержка | Описание |
|-----------|-----------|----------|
| **Razer Chroma SDK** | ✅ | Синхронизация с играми через Chroma REST API (200+ игр) |
| **OpenRGB** | ✅ | Универсальный контроллер RGB — поддержка всех программ, работающих с OpenRGB |
| **Windows Dynamic Lighting** | ✅ | Встроенная в Windows 11 система управления подсветкой |
| **Corsair iCUE** | ✅ | Интеграция через iCUE SDK (если установлен iCUE) |
| **SteelSeries GameSense** | ✅ | Интеграция через GameSense HTTP API |

### 🎮 Совместимые приложения (через мосты)

Через **Razer Chroma SDK** поддерживаются 200+ игр, включая:
- Overwatch 2, Apex Legends, Fortnite
- Cyberpunk 2077, The Witcher 3
- Minecraft, Terraria
- CS2, Valorant
- и многие другие

Через **OpenRGB** поддерживаются:
- SignalRGB
- Artemis
- Aurora (Project Aurora)
- JackNet RGB Sync
- RGB.NET-based приложения
- Любые приложения с поддержкой OpenRGB SDK

---

## 📋 Системные требования

- **ОС**: Windows 11 (сборка 22621+) рекомендуется; Windows 10 поддерживается (без Dynamic Lighting)
- **Runtime**: [.NET 8.0 Runtime](https://dotnet.microsoft.com/download/dotnet/8.0)
- **Устройства**: Redragon Ryze (K633RGB) клавиатура, Redragon Bomber мышь
- **Права**: Запуск от имени администратора (для USB HID доступа)

---

## 🚀 Установка

### Сборка из исходного кода

```bash
# Клонировать репозиторий
git clone https://github.com/your-repo/RedragonRGBSync.git
cd RedragonRGBSync

# Собрать проект
dotnet build src/RedragonRGBSync/RedragonRGBSync.csproj -c Release

# Запустить
dotnet run --project src/RedragonRGBSync/RedragonRGBSync.csproj
```

### Запуск

```bash
# Обычный запуск (свернётся в трей)
RedragonRGBSync.exe

# С консолью для отладки
RedragonRGBSync.exe --console

# Сброс настроек
RedragonRGBSync.exe --reset
```

---

## ⚙️ Настройка

### Первый запуск

1. Запустите `RedragonRGBSync.exe` от имени администратора
2. Иконка появится в системном трее (область уведомлений)
3. Правый клик по иконке → выберите эффект подсветки
4. Для настройки параметров: Правый клик → **Настройки...**

### Файл настроек

Настройки хранятся в `%APPDATA%\RedragonRGBSync\settings.json`:

```json
{
  "SyncMode": "InternalEffect",
  "ActiveEffect": "RainbowWave",
  "Brightness": 200,
  "EffectFps": 60,
  "AutoStart": false,
  "MinimizeToTray": true,
  "EnableOpenRGB": true,
  "EnableChroma": true,
  "EnableDynamicLighting": true,
  "EnableIcue": true,
  "EnableGameSense": true,
  "OpenRGBHost": "127.0.0.1",
  "OpenRGBPort": 6742
}
```

### Режимы синхронизации

| Режим | Описание |
|-------|----------|
| **InternalEffect** | Используются встроенные эффекты программы |
| **BridgeSync** | Цвета приходят от внешнего приложения (Chroma, OpenRGB и т.д.) |
| **Hybrid** | Мост предоставляет ambient-цвет, эффекты работают поверх |

---

## 🔌 Настройка мостов (Bridges)

### Razer Chroma SDK

1. Установите [Razer Synapse 3](https://www.razer.com/synapse-3) или [Razer Chroma RGB](https://www.razer.com/chroma)
2. Включите Chroma Connect в настройках Synapse
3. RedragonRGBSync автоматически обнаружит Chroma SDK
4. Игры с поддержкой Chroma будут управлять подсветкой вашего Redragon

### OpenRGB

1. Установите [OpenRGB](https://openrgb.org/)
2. Запустите OpenRGB и включите SDK сервер: **SDK Server → Start Server**
3. По умолчанию порт: `6742` (можно изменить в настройках)
4. RedragonRGBSync подключится автоматически
5. Любые приложения, поддерживающие OpenRGB, смогут управлять подсветкой

### Windows 11 Dynamic Lighting

1. Откройте **Настройки → Персонализация → Динамическое освещение**
2. Включите динамическое освещение
3. RedragonRGBSync автоматически считает настройки из реестра
4. Выбранный в Windows эффект и цвет будут применены к устройствам Redragon

### Corsair iCUE

1. Установите [Corsair iCUE](https://www.corsair.com/icue)
2. RedragonRGBSync автоматически найдёт iCUE SDK DLL
3. Поддерживается iCUE 4.x и 5.x

### SteelSeries GameSense

1. Установите [SteelSeries GG](https://steelseries.com/gg)
2. Убедитесь, что SteelSeries Engine запущен
3. RedragonRGBSync прочитает порт из `coreProps.json` автоматически

---

## 🏗️ Архитектура

```
RedragonRGBSync/
├── Core/                    # Базовые типы: RGBColor, KeyboardLayout, enum'ы
├── Devices/                 # USB HID протокол и драйверы устройств
│   ├── RedragonHidProtocol  # Низкоуровневый HID протокол Redragon
│   ├── RedragonRyzeKeyboard # Драйвер клавиатуры (87 LED)
│   ├── RedragonBomberMouse  # Драйвер мыши (3 зоны LED)
│   └── DeviceManager        # Управление подключением устройств
├── Effects/                 # Движок эффектов подсветки
│   ├── EffectEngine         # Главный цикл обновления (60 FPS)
│   ├── BaseEffect           # Базовый класс эффектов
│   └── [15 эффектов]        # Все встроенные эффекты
├── Bridges/                 # Мосты к RGB-экосистемам
│   ├── BridgeManager        # Координация мостов по приоритету
│   ├── ChromaEmulationBridge # Razer Chroma REST API
│   ├── OpenRGBBridge        # OpenRGB SDK клиент
│   ├── DynamicLightingBridge # Windows 11 реестр
│   ├── IcueBridge           # Corsair iCUE P/Invoke
│   └── GameSenseBridge      # SteelSeries HTTP API
├── Config/                  # Настройки приложения (JSON)
├── UI/                      # Системный трей и окно настроек
│   ├── TrayApplication      # NotifyIcon с контекстным меню
│   └── SettingsForm         # Окно настроек (вкладки)
├── SyncController           # Главный оркестратор
└── Program.cs               # Точка входа
```

### Поток данных

```
Приложения/Игры
     │
     ▼
┌──────────────────────┐
│   Bridge Manager     │  ◄── Chroma / OpenRGB / Dynamic Lighting / iCUE / GameSense
│   (приоритизация)    │
└──────────┬───────────┘
           │  или
┌──────────┴───────────┐
│   Effect Engine      │  ◄── Встроенные эффекты (Rainbow, Fire, Audio и т.д.)
│   (60 FPS loop)      │
└──────────┬───────────┘
           │
           ▼
┌──────────────────────┐
│   Sync Controller    │  ◄── Применяет яркость, режим синхронизации
│   (оркестрация)      │
└──────────┬───────────┘
           │
     ┌─────┴─────┐
     ▼           ▼
┌─────────┐ ┌─────────┐
│Keyboard │ │  Mouse  │
│ 87 LED  │ │ 3 zones │
│USB HID  │ │USB HID  │
└─────────┘ └─────────┘
```

---

## 🔧 Поддерживаемые устройства

| Устройство | VID | PID | Тип | LED |
|-----------|-----|-----|-----|-----|
| Redragon Ryze K633RGB | 0x258A | 0x0090 | Клавиатура TKL | 87 |
| Redragon Bomber | 0x258A | 0x0036 | Мышь | 3 зоны |

> [!TIP]
> Если VID/PID ваших устройств отличаются, их можно изменить в настройках (вкладка «Устройства») или в файле `settings.json`.

---

## 🐛 Устранение неполадок

### Устройства не обнаруживаются

1. Запустите программу **от имени администратора**
2. Проверьте, что устройства подключены через USB (не через хаб)
3. Откройте **Диспетчер устройств** → найдите устройства с VID `258A`
4. Если VID/PID отличаются — укажите правильные в настройках

### Chroma SDK не подключается

1. Убедитесь, что Razer Synapse 3 запущен
2. В Synapse: **Настройки → Chroma Connect → Включить**
3. Перезапустите RedragonRGBSync

### OpenRGB не подключается

1. В OpenRGB: **SDK Server → Start Server** (порт 6742)
2. Проверьте, что файрвол не блокирует порт
3. Укажите правильный хост/порт в настройках

### Высокая загрузка CPU

1. Уменьшите FPS эффектов (Настройки → Общие → FPS)
2. Отключите неиспользуемые мосты
3. Отключите эффект Screen Ambient (захват экрана ресурсоёмкий)

---

## 📝 Зависимости

| Пакет | Версия | Назначение |
|-------|--------|-----------|
| [HidSharp](https://www.zer7.com/software/hidsharp) | 2.1.0 | USB HID коммуникация |
| [OpenRGB.NET](https://github.com/diogotr7/OpenRGB.NET) | 3.1.1 | Клиент OpenRGB SDK |
| [NAudio](https://github.com/naudio/NAudio) | 2.2.1 | Захват системного аудио |

---

## 📄 Лицензия

MIT License

Copyright (c) 2024 RedragonRGBSync

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.
