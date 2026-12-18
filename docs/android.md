# Android-оболочка ptplay

Первая платформа. Код: `android/`.

## Язык и стек

| Слой | Язык | Зачем |
|------|------|--------|
| UI | Kotlin + Jetpack Compose | Современный экран, свайпы, Material 3 |
| Сессия и фон | Kotlin + Media3 | Уведомление, наушники, очередь |
| Декодеры | C (FFmpeg внутри NextLib) | Форматы, которых нет у системного MediaCodec |
| Дальше ядро сети | Kotlin, позже общий модуль | SMB / WebDAV / NFS / TorrServer |

macOS и Windows после Android: то же ядро, UI на Compose Desktop или нативный Swift / WinUI. C останется языком декодеров и DSP.

## Главный экран

Четыре режима, свайп влево/вправо:

1. Локальная библиотека
2. Сеть: WebDAV / SMB / NFS
3. Обзор: топы и рекомендации каталогов + пофайловый торрент-поток
4. Настройки

Снизу мини-плеер. Точки сверху показывают текущий режим.

## Сборка

Нужны Android SDK 35, JDK 17+ (подойдёт JBR из Android Studio).

```bat
cd android
gradlew.bat assembleDebug
```

APK: `android/app/build/outputs/apk/debug/app-debug.apk`.

## Обновление

При запуске и по кнопке «Проверить обновление» плеер читает последний релиз `https://github.com/PTah/ptplay/releases/latest`. Тег `vX.Y.Z` сравнивается с установленной версией. В релизе нужны APK и файл `.sha256` с хешем APK. Во время загрузки диалог показывает процент. В релизах хранятся две последние версии, более старые удаляются.

`local.properties` с путём SDK в git не кладётся.
