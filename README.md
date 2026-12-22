# Flycast Duo

[Android ARM64 · Releases](https://github.com/Krystovirus/Flycast-Duo/releases) · [Android build](https://github.com/Krystovirus/Flycast-Duo/actions/workflows/android.yml) · [Русская инструкция](#русская-инструкция)

Unofficial dual-screen integration of [Flycast](https://github.com/flyinghead/flycast) and [libEVMU](https://github.com/gyrovorbis/libevmu). Dreamcast stays on the main display. The second display can show a live VMU LCD or run VMU software on an emulated LC8670 after the Dreamcast game closes. Built for Android 8 or later on ARM64. Primary device for development and testing is the Retroid Pocket Duo running Android 16 (API 36). See [Verification](#verification) for the hardware and emulator tests actually run.

Install the signed APK from **Releases**. The app ID is `io.github.krystovirus.flycastduo`. Official Flycast and its private data stay separate. Use a separate data folder for Duo. Keep an external backup of important cards. Games and proprietary firmware are not included.

## Language

All three settings start in system mode and are saved independently.

| What changes | Where to choose |
| --- | --- |
| Flycast menus | **Settings → General → UI Language** |
| Lower display controls | **Panel → Second screen language** |
| Built-in VMU instructions | **Cards → VMU guide language** |

Choose **System**, **Русский** or **English** for the lower display and guides. System mode uses Russian for any Russian locale and English otherwise. Flycast menus keep their other supported languages. The Dreamcast BIOS language is a separate setting. Android dialogs follow the system. The language controls do not translate imported PDFs or images.

## Try it without a game

1. Enable the second display in Android and open Flycast Duo on the main display. Finish first-run setup and return to the game list.
2. On the lower screen choose **Cards → Button test → Play GAME**. Export your current working copy first if needed. The test creates a local card and runs an original LC8670 program. Press A and look for the change in the pixel columns.
3. Try the touchscreen or D-pad, A, B, Start (Mode) and Select (Sleep). Tap the LCD to expand it or bring the controls back. Choose **Finish** to stop and save flash. Mode and Sleep behavior depends on the program and firmware.
4. Without a presentation display, tap the **VMU** button on the right of the main screen. Long press hides the button for this session. **Panel → Toggle second display** switches display routing.

## Dreamcast and standalone VMU

| Tab | What it does |
| --- | --- |
| VMU | Shows pixels sent by the game to an attached VMU, 48 × 32. Select A1 through D2, one at a time, and cycle four palettes. A blank or waiting screen is normal when the game sends no LCD data. |
| Cards | Imports 128 KiB cards and standalone GAME VMS files. Plays compatible software with built-in BIOS emulation. Optional boot with a supported 64 KiB VMU BIOS dump (US 1.05 or JP 1.04). |
| Panel | Pause, save or load states, cycle slots, fast forward, take screenshots, open the Flycast menu for disc changes, view battery details and RetroAchievements when available. Online and hardcore restrictions still apply. |
| Touch | Maps touch to Flycast mouse coordinates for a configured mouse or light gun. The pad does not mirror video. |
| Guide | Opens your PDF or image, zooms while pressed and stores notes and page per game. Keep the selected file accessible. |
| Online | Stage a two-player GGPO match by direct IPv4 or an experimental room code. Shows latency during play and provides quick messages. |

Long press the LCD for integer pixels, fit or stretch and independent orientation settings for the controller and standalone VMU. Under **Panel** you can show the second screen only while playing.

**Cards** reads the disc ID and title, falling back to the filename. The last entry remains available in the library. **All VMU guides** opens the offline index. Entries distinguish game-specific steps, separate downloads and utilities, games without a standalone program and titles missing from the index. The index is curated, not exhaustive. A DATA file alone is never taken as evidence that the game has no VMU program.

### Video and Vulkan drivers

On a compatible Adreno device select **Settings → Video → Vulkan → Install Turnip from ZIP**. Choose a trusted Android ARM64 driver ZIP or .adpkg.zip and accept the Vulkan reset. The menu shows the loaded package separately from the installed package. To revert select **Use Default Driver** and reset Vulkan. This changes only Flycast Duo. The driver runs native code in the app. Package checks do not establish trust, device compatibility or a speed increase.

The installer expects a root meta.json with name and libraryName, an optional numeric minApi, and the named self-contained arm64 .so in the root. Other files are ignored. One package is stored at a time. If a replacement fails validation the previous package is retained.

### Two-player matches

1. Both players need the same Duo version, game revision, region, BIOS and stick setting. Set these before launching a game. Choose **Online** on the lower display while in the library. Match cards are temporary. Use normal offline play for permanent saves and VMU transfers.
2. On a LAN select **P1 · IP** and **P2 · IP** respectively. Each player enters the other player's IPv4 address. The default UDP port is 19713.
3. For an experimental relay room use **Host · code** and **Join · code** with the same relay and the six-character key. The relay sees both addresses. Only share the key with your partner. Once ready, both players launch the same game.
4. End the match from the main screen. This uses Flycast GGPO and an independent implementation of the [Dojo relay](https://github.com/blueminder/flycast-dojo) room protocol. The automated test uses two real GGPO peers and a loopback relay fixture. Public server interoperability, cross-client play and physical Android-to-Android play are unverified. Fightcade, public lobby matchmaking and replay recording are outside this build.

To bring progress back, use a Dreamcast game that transfers a **GAME** file to its VMU. Save inside the game and close it back to the library in this same Duo session. Select the original slot, then **Cards → Copy Flycast A1 → Play GAME → Finish → Return progress**. Restart the Dreamcast game normally, without restoring an old state. Follow the game's own instructions for retrieving the mini-game data.

A working copy is saved separately. Only the original idle slot can receive changes. Duo checks the complete original card before replacing it and rejects writes outside the GAME blocks. For changes to other files, a card conflict or an unavailable path, use **Export BIN** instead. **Export backup** saves the pre-return copy from the last write. Cards opened from the system picker are export-only. DATA saves alone cannot run as mini-games. Single standard GAME layouts are supported. Compatibility with individual titles, including Chao Adventure, needs real-device testing.

## Русская инструкция

1. Установи APK из [Releases](https://github.com/Krystovirus/Flycast-Duo/releases). Обычный Flycast можно оставить. Для Duo выбери отдельную папку данных. Привязка ES-DE автоматически не меняется.
2. Включи нижний экран в Android и запусти Duo на верхнем. В игре Dreamcast выбери слот **VMU A1**. Если видишь «Ожидание», проверь, подключена ли карта в настройках контроллера и отправляет ли игра картинку. При одном экране панель открывается кнопкой **VMU** справа.
3. Для проверки без игры вернись к списку игр и нажми **Карты → Тест кнопок → Запустить GAME**. Тест заменяет рабочую копию после подтверждения. Сначала сделай **Экспорт BIN**, если она нужна. Нажми A и посмотри, как изменятся полосы на LCD.
4. Для своей мини-игры можно открыть образ **BIN / VMU** размером 128 КиБ или файл **GAME VMS**. Обычное сохранение DATA запустить нельзя. Для стандартного запуска GAME отдельный BIOS не нужен. Режим **Запуск с BIOS** рассчитан на совместимый дамп прошивки VMU размером 64 КиБ.
5. Чтобы вернуть прогресс, перенеси мини-игру на VMU средствами игры Dreamcast в Duo. Сохранись и выйди в список игр без закрытия приложения. Выбери **Карты → Из Flycast A1 → Запустить GAME**. После игры нажми **Завершить → Вернуть прогресс** и подтверди действие. Загрузи игру обычным способом, без старого быстрого сохранения.
6. Если карта изменилась, занята или мини-игра записала данные за пределами GAME, используй **Экспорт BIN**. Для сохранения предыдущей версии вне приложения нажми **Копия до возврата**. Перед экспериментами сохрани независимую копию ценной карты.

### Выбор языка

По умолчанию все три настройки следуют языку системы. Для второго экрана и подсказок любой русский язык системы включает русский текст. Для остальных языков на нижнем экране используется английский. Каждый выбор сохраняется отдельно.

| Что меняется | Где выбрать |
| --- | --- |
| Меню Flycast | **Настройки → Общие → Язык интерфейса** |
| Кнопки и вкладки нижнего экрана | **Панель → Язык второго экрана** |
| Встроенные инструкции к мини-играм | **Карты → Язык инструкций VMU** |

Можно оставить кнопки на английском и читать подсказки на русском. Для автоматического выбора нажми **Система** на нижнем экране или **Как в системе** в меню Flycast. Язык Dreamcast в настройках BIOS выбирается отдельно. Диалоги Android следуют языку системы. Файлы PDF и картинки, открытые во вкладке «Гид», остаются в оригинале.

### Подсказки на нижнем экране

Во вкладке **Карты** нажми название игры. После выхода в библиотеку последняя подсказка остаётся на месте. Для переименованных образов есть **Все инструкции VMU**. Если для игры нет данных, это указано отдельно. Удерживай изображение LCD для выбора масштаба и ориентации. Поворот картинки от Dreamcast и автономной VMU настраивается раздельно.

**Sonic Adventure на Dreamcast**

1. В Station Square зайди в отель и выбери левый лифт в холле. В Chao Garden подожди, пока вылупится Чао.
2. Подними Чао кнопкой **Y** и поднеси к большой машине в форме VMU. Запрыгни на красную кнопку, остановись и поставь Чао кнопкой **Y**.
3. Выбери **A1** и нажми **A**. Нужно 128 свободных блоков и карта без другой мини-игры. Дождись записи и вернись в список игр Flycast, оставив приложение открытым.
4. На нижнем экране выбери **VMU → A1**, затем **Карты → Из Flycast A1 → Запустить GAME**. Если использовал другой слот, выбери его. После игры нажми **Завершить → Вернуть прогресс**. Запусти Sonic Adventure без загрузки старого состояния и запрыгни на красную кнопку с пустыми руками.

[Руководство Sonic Adventure, с. 9](https://www.digitpress.com/library/manuals/dreamcast/sonic_adventure.pdf#page=9) · [Chao Island](https://chao-island.com/wiki/Chao_Adventure)

**Сеть** открывается до запуска игры. В одной сети выберите разные роли **P1 · IP** и **P2 · IP**, каждый вводит IPv4 второго игрока. Для экспериментальной игры через ретранслятор выберите **Создать комнату** и **Ввести код**. После соединения оба запускают одинаковую версию игры. Нужны одинаковые Duo, BIOS, регион и настройка стика. Карты матча временные. Передача на постоянную VMU доступна в обычной игре.

**Настройки → Видео → Vulkan → Установить Turnip из ZIP**. Выбери доверенный архив с Android-драйвером для Adreno и подтверди перезапуск Vulkan. Строка «Пакет» показывает установленный архив, «Загружен» показывает загруженный драйвер. Для возврата выбери системный драйвер и снова перезапусти Vulkan. ZIP должен содержать в корне meta.json и указанную там самостоятельную библиотеку ARM64. Проверка формата не гарантирует безопасность драйвера или прирост FPS.

## Verification

[Android build #4](https://github.com/Krystovirus/Flycast-Duo/actions/runs/51119541381) · [Android 16 display test](https://github.com/Krystovirus/Flycast-Duo/actions/runs/51121326284) · [Earlier GGPO, driver and VMU tests](https://github.com/Krystovirus/Flycast-Duo/actions/runs/51053584111)

The ARM64 APK from build 4 passed on an Android 16 (API 36) x86-64 emulator with the Android native bridge and a temporary test signature. The test created a 1280 × 960 virtual second display, simulated a Russian locale, checked the automatic language and both combinations of English and Russian for the controls and guide, then restored system defaults. It also checked the VMU picture orientation, game-specific hints, network staging controls, the LC8670 button test, fallback after disconnect and restarting on the main display.

The build checks 724 Russian messages against the 705 entries in the upstream template, checks format arguments and 14 Android strings, then verifies that the APK includes the translation. A physical Retroid Pocket Duo, retail games, touch accuracy and GPU driver performance still need on-device verification.

To repeat on a new build, open **Actions → Android VMU screen test → Run workflow** on main. Enter the numeric run ID from the successful Android build while its artifacts are available. The test job checks the checksum before installing the APK on a disposable Android emulator. It never uses the release key.

## Build and update

This repository contains the overlay and build scripts. The release asset ending in `-source.tar.gz` includes the integrated upstream tree and recursive dependencies. GitHub's automatic source archives include the overlay only. To build from a clean clone on Linux with JDK 17, Android SDK 36.1, Build Tools 36.0.0, NDK 29.0.14206865 and CMake 3.22.1, use the workflow or run the commands below.

```sh
bash fetch.sh evmu
bash fetch.sh fly
python3 integrate.py
python3 tests/languages.py
bash build.sh
python3 verify.py out/Flycast-Duo-unsigned.apk
```

- **Actions → Flycast Duo Android → Run workflow** tests pinned commits by default. Keep **check_only** on for the LC8670, card and patch checks. Enable **master** to test a descendant of the pinned Flycast revision in a fresh checkout. Clear **check_only** to build a candidate APK. This does not promote or publish an update.
- When updating the pins in `flycast.txt`, `evmu.txt` or `version.txt`, review the diff and run the complete workflow on a `build/` branch. Changes to required source anchors stop integration. Test mini-game boot, LCD, touch and card round trips before release.
- The release signer stays offline from CI. Verify the artifact digest, then the APK checksum and app ID. Use a higher version code and the same release certificate to update in place. The PowerShell helper is for the original Windows signing profile only. Independent builders should use their own key and application ID.
- **Panel → Duo releases** opens the releases page for manual updates. The app never installs updates silently.

Release certificate SHA-256

```text
8ba4ae91f4eb70a2e32470a677540cb88a2cf672ee3050ad8ab604b8deeba669
```

## Credits and licensing

Display options were inspired by [ItsRetroPup’s dual-screen build](https://github.com/ItsRetroPup/flycast/releases/tag/v2.7-dualscreen.1). Network controls use the GGPO support in Flycast and reference the [Flycast Dojo](https://github.com/blueminder/flycast-dojo) relay protocol. Custom drivers use the existing Flycast integration of [libadrenotools](https://github.com/bylaws/libadrenotools).

Flycast and its contributors provide Dreamcast emulation. [libEVMU](https://github.com/gyrovorbis/libevmu) and libGimbal provide standalone VMU emulation. The Duo integration is GPL-2.0-or-later. See [LICENSE](LICENSE), [LICENSE.libevmu](LICENSE.libevmu) and the original notices in the full source archive. This project is independent of the upstream teams and hardware vendors.
