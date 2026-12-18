# ptplay

Кроссплатформенный аудиоплеер для **Android**, **macOS** и **Windows**.

Играет файлы с локального диска, WebDAV, SMB, NFS и DLNA. Рекомендации, топы и жанры берёт из Яндекс Музыки, Apple Music и Spotify **как каталог названий**, затем ищет совпадения в своей библиотеке и на **локальном** индексаторе/торрент-сервере в LAN. Адрес сервера задаётся в настройках. Найденные файлы можно слушать на лету, без ожидания полной загрузки.

Сейчас есть Android-плеер: локальная библиотека, SMB, WebDAV и NFS, чарт Яндекса, поток через свой Jackett и TorrServer, мини-плеер и FFmpeg.

## Языки

- Android UI и логика: **Kotlin**
- Экран: **Jetpack Compose**
- Декодеры: **C / FFmpeg** (NextLib)
- Позже общее ядро можно вынести, оболочки macOS/Windows — Swift или Compose Desktop

Подробнее: [docs/android.md](docs/android.md), звук: [docs/audio.md](docs/audio.md).

## Документы

| Файл | Содержание |
|------|------------|
| [docs/concept.md](docs/concept.md) | Задача, границы, архитектура, источники, рекомендации, торрент-поток |
| [docs/sources.md](docs/sources.md) | Что взято из spatX 0.1.24 и статей Habr / GitHub |
| [docs/roadmap.md](docs/roadmap.md) | Этапы реализации |
| [docs/ui.md](docs/ui.md) | Главное окно и свайпы режимов |
| [docs/android.md](docs/android.md) | Сборка Android |
| [docs/audio.md](docs/audio.md) | Декодеры и лучший звук |

## Быстрый старт Android

```bat
cd android
gradlew.bat assembleDebug
```

## Принцип

Каталог стримингов отвечает на вопрос «что слушать». Звук всегда идёт из файла, на который есть доступ: свой диск, шара или LAN-сервер, указанный владельцем.

## Репозиторий

```text
https://github.com/PTah/ptplay
```
