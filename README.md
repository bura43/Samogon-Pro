# Самогон PRO

Офлайн-приложение для Android на русском языке. В нём 50 калькуляторов, журнал партий, книга рецептов, учёт расходов, каталог оборудования и резервные копии.

Ищите готовые настойки и наливки в разделе **Дневник → Рецепты → Подборка**. Встроенные карточки включают ингредиенты, способ приготовления и ссылки на источники. Рецепт можно скопировать в личную книгу.

## Установка

[Скачать подписанный APK в GitHub Releases](https://github.com/bura43/Samogon-Pro/releases/latest). Рядом с APK опубликованы контрольная сумма SHA-256 и лицензии зависимостей.

На телефоне с Android 8.0 или новее откройте установочный APK из результатов сборки. Android может попросить разрешить установку для выбранного файлового менеджера. Debug и release используют разные идентификаторы и могут быть установлены одновременно. Перед переносом данных экспортируйте резервную копию из одной версии и восстановите её в другой.

Сообщить об ошибке можно в разделе [Issues](https://github.com/bura43/Samogon-Pro/issues). Укажите модель устройства, версию Android, версию приложения и шаги для воспроизведения. Перед отправкой удалите личные данные со скриншотов и из журналов.

## Сборка

Понадобятся JDK 17, Android SDK Platform 35 и Android SDK Build-Tools 34.0.0. Задайте `ANDROID_HOME` и `JAVA_HOME` или откройте проект в Android Studio и задайте путь SDK при синхронизации. Для первой сборки нужны Google Maven, Maven Central и сервер дистрибутивов Gradle.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:connectedDebugAndroidTest
```

Результат первой команды — `app/build/outputs/apk/debug/app-debug.apk`. Для второй команды нужен запущенный эмулятор или тестовое устройство. Сборка тестового APK без устройства выполняется задачей `:app:assembleDebugAndroidTest`.

## Подпись и обновление

В Windows можно создать отдельный локальный ключ и собрать release, выполнив `.\scripts\Build-Release.ps1 -InitializeLocalKey`. При повторной сборке используйте `.\scripts\Build-Release.ps1`. Хранилище PKCS#12 и пароль, зашифрованный Windows DPAPI для текущей учётной записи, лежат в `%LOCALAPPDATA%\SamogonProSigning`. Публичный сертификат встроен в APK.

Для своего хранилища задайте переменные `SAMOGON_SIGNING_STORE`, `SAMOGON_SIGNING_STORE_PASSWORD`, `SAMOGON_SIGNING_KEY_ALIAS`, `SAMOGON_SIGNING_KEY_PASSWORD` через менеджер секретов и выполните `./gradlew :app:assembleRelease`. APK лежит в `app/build/outputs/apk/release/app-release.apk`. Сохраните резервную копию ключа и его пароль в доверенном хранилище. Пароль DPAPI привязан к учётной записи Windows и требует отдельного переноса на другой компьютер.

Для выпуска обновления сохраните идентификатор приложения и тот же ключ, увеличьте `versionCode` и обновите `versionName` в `app/build.gradle.kts`. Обновите список изменений и при изменении схемы Room добавьте миграцию с тестом. Затем соберите и установите APK поверх предыдущей версии на тестовом устройстве. [Документация Android по подписи](https://developer.android.com/studio/publish/app-signing).

## Структура

- `app/src/main/java/ru/samogonpro/app/domain` — модели и формулы.
- `app/src/main/java/ru/samogonpro/app/data` — Room, DataStore, уведомления и файловые форматы.
- `app/src/main/java/ru/samogonpro/app/ui` — Material 3, ViewModel и экраны.
- `app/src/test` — JVM-тесты. `app/src/androidTest` — сценарии Compose и Room.
- `app/schemas` — версия схемы базы Room.

Требования и исследование в [TECHNICAL_SPEC.md](TECHNICAL_SPEC.md). Устройство приложения в [ARCHITECTURE.md](ARCHITECTURE.md). Источники расчётов в [FORMULAS.md](FORMULAS.md). Выполненные проверки в [TEST_REPORT.md](TEST_REPORT.md).

## Хранение

Данные хранятся на устройстве. В настройках можно экспортировать JSON-копию журнала, CSV или PDF. JSON включает фотографии, уменьшенные при добавлении. Поддерживается до четырёх фото в карточке и до 24 МБ на файл копии. Для чтения и записи используется системный выбор файлов. Восстановление полной копии заменяет записи журнала после проверки формата и контрольной суммы. Импорт рецептов добавляет записи.

У каждой партии есть одно событие календаря. Android может доставить локальное напоминание позже выбранного времени.
