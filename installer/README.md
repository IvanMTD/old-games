# Установщик Old Games

`OldGamesSetup-<версия>.exe` — один файл для Windows x64: мастер установки,
встроенная Java (JDK другу не нужен), выбор папки, прогресс, завершение и ярлык
на рабочем столе.

![Мастер установки](../docs/screenshots/installer/after/00-welcome.png)

Скриншоты до/после, проверки и ограничения —
[docs/screenshots/installer/README.md](../docs/screenshots/installer/README.md).

## Что делает установщик

1. Приветствие: короткое описание сборника и статус **АЛЬФА 0.1.0 — игра в стадии
   разработки**.
2. Выбор папки установки (по умолчанию `%LOCALAPPDATA%\Programs\Old Games`,
   права администратора не нужны).
3. Копирование игры вместе со встроенной Java и ассетами с прогрессом.
4. Завершение: галочка «Запустить Old Games», кнопка «Завершить».
5. Ярлык **Old Games** на рабочем столе создаётся автоматически, плюс ярлык в
   меню «Пуск» и запись в «Установка и удаление программ».

Игра ставится в выбранную папку, сохранения — в `%APPDATA%\OldGames\data`.
Удаление — через «Установка и удаление программ» или `unins000.exe` в папке игры.

## Сборка

Нужны:

- JDK 17+ в `PATH` (используется `jpackage` и `jlink` из JDK);
- Inno Setup 6+ (`ISCC.exe`). Проще всего:
  ```powershell
  winget install JRSoftware.InnoSetup
  ```

Сборка из корня репозитория:

```powershell
powershell -File .\installer\build-installer.ps1
```

Скрипт сам:

1. собирает `:desktop:installDist` (Gradle);
2. делает `jpackage` app-image с runtime Java в `build/installer/app-image/Old Games`;
3. копирует туда `assets/` (игра ищет их рядом с собой);
4. компилирует `installer/old-games.iss` через `ISCC`.

Результат: `build/installer/setup/OldGamesSetup-0.1.0-alpha.exe` (~44 МБ,
LZMA2).

Версия задаётся параметром:

```powershell
powershell -File .\installer\build-installer.ps1 -Version 0.2.0-beta
```

Пересобрать только `setup.exe`, не пересобирая app-image:

```powershell
powershell -File .\installer\build-installer.ps1 -SkipAppImage
```

Если Inno Setup установлен в нестандартное место, задайте `INNO_SETUP_HOME` или
параметр `-InnoSetupHome`.

## Проверка установщика

Тихая установка в тестовую папку (ярлык на рабочем столе создаётся всегда):

```powershell
$setup = "build\installer\setup\OldGamesSetup-0.1.0-alpha.exe"
$dir = "build\installer\e2e\Old Games"
Start-Process -FilePath $setup -Wait -ArgumentList @(
  "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/DIR=`"$dir`""
)
Test-Path "$dir\Old Games.exe"
Test-Path "$env:USERPROFILE\Desktop\Old Games.lnk"
```

Удаление:

```powershell
Start-Process -FilePath "$dir\unins000.exe" -Wait -ArgumentList @(
  "/VERYSILENT", "/SUPPRESSMSGBOXES", "/NORESTART"
)
```

## Брендинг и ресурсы

- `branding/logo.png` — логотип, который передал оператор; используется в образе
  мастера и иконке.
- `branding/old-games.ico` — многоразмерная иконка (16–256 px), её получают
  `Old Games.exe`, `setup.exe` и ярлыки.
- `branding/wizard-large.bmp`, `wizard-small.bmp` — образы мастера Inno Setup.
- `make-branding.ps1` — перегенерирует `.ico` и образы из `logo.png`.

## Ограничения

- Только Windows x64: app-image собран `jpackage` на Windows; для другой ОС нужна
  своя сборка.
- Установщик не подписан сертификатом, поэтому SmartScreen может показать
  предупреждение «Неизвестный издатель». Для передачи другу это ожидаемо; для
  публичного релиза нужна подпись.
- Это АЛЬФА: в сборнике играбелен Понг, остальные игры появятся позже.
