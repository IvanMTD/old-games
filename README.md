# Old Games

Кросс-платформенный 3D-сборник классических аркад в средневековом стиле:
**Понг, Теннис, Змейка, Тетрис, Арканоид, Space Invaders, Танчики** — по 10 уровней в каждой игре.
Пороги очков и множители уровней — в [docs/07-levels.md](docs/07-levels.md).

**Текущий этап — M1 «Каркас сборника и Понг».** В репозитории уже есть игровой код:
Gradle-проект (`core` + `desktop`), фиксированный шаг симуляции, экраны, H2-хранилище
с чекпойнтами, правила уровней, рекорды и играбельный Понг с десятью конфигурациями.
Мобильные платформы отложены по ADR-001 (вариант C — сначала десктоп).

## Быстрый старт

```powershell
# запуск игры (Windows/macOS/Linux, нужен JDK 17)
.\gradlew.bat :desktop:run
# или на Unix: ./gradlew :desktop:run
```

Управление в Понге: `W/S`, `↑/↓` или мышь по вертикали; `Пробел` у щита —
супер-удар; `Esc` — пауза. Остальные игры показываются в списке как «Скоро».

### Запуск из IntelliJ IDEA

`core` и `desktop` — это два Gradle-модуля, поэтому у каждого свой каталог `src`
(`core/src`, `desktop/src`). Так и должно быть: это не дубликат, и назначать source
roots вручную не нужно — их, как и библиотеки, IDEA берёт из Gradle.

1. `File → Open` → папка `old-games` (в ней лежит `build.gradle.kts`), дождаться
   синхронизации: в панели `Gradle` появятся модули `core` и `desktop`.
   Если IDEA спросит про Gradle — `Import Gradle project` / `Load Gradle Project`.
2. Запустить одним из способов:
   - в панели `Gradle`: `desktop → Tasks → application → run`;
   - открыть `desktop/src/main/java/ru/morgan/oldgames/desktop/DesktopLauncher.java`
     и нажать ▶ на `public static void main`.
3. Если создаёте конфигурацию `Application` вручную — `Main class`:
   `ru.morgan.oldgames.desktop.DesktopLauncher`, `Use classpath of module` — модуль
   `desktop` (в Gradle-импорте его имя начинается с `old-games.desktop`).
4. Нужен JDK 17+ (`File → Project Structure → Project SDK`): сборка компилируется
   тулчейном 17 из `build.gradle.kts`.

#### Если IDEA открыла проект как Maven или «пустой»: всё красное, `-source 8`

Признаки: в `Project Structure` один модуль `old-games`, `core/src` и `desktop/src`
добавлены как source roots вручную, не находятся `org.lwjgl`, `org.joml`,
`com.h2database`, а сообщения сборки ругаются на `-source 8`, `var` или `record`.
Причина не в коде: в каталоге осталась `.idea` от прежней Maven-заготовки, а
Gradle-проект так и не был подключён. В репозитории есть только Gradle-сборка
(`build.gradle.kts`, `settings.gradle.kts`), `pom.xml` в ней нет.

Лечение — один раз, с закрытой IDEA:

1. `File → Close Project`.
2. В корне репозитория удалить остатки старого проекта (они в `.gitignore`):
   ```powershell
   Remove-Item -Recurse -Force .idea, old-games.iml, target, out -ErrorAction SilentlyContinue
   ```
3. `File → Open` → папка `old-games`. IDEA сама импортирует Gradle: назначит
   source roots, подтянет зависимости и предложит запуск `DesktopLauncher`.

Если закрывать IDEA не хочется, в открытом проекте: панель `Gradle` → `+`
(`Link Gradle Project`) → выбрать `build.gradle.kts` → `OK`, затем удалить старый
модуль в `Project Structure → Modules`.

```powershell
# все тесты (ядро + H2)
.\gradlew.bat test

# скриншоты экранов для приёмки (окно скрыто, БД in-memory)
.\gradlew.bat :desktop:run --args="--screenshot docs/screenshots/m1"
```

### Установщик для Windows

`setup.exe` для передачи другу собирается одной командой (нужны JDK 17+ и
[Inno Setup 6](https://jrsoftware.org/isinfo.php)):

```powershell
powershell -File .\installer\build-installer.ps1
# build\installer\setup\OldGamesSetup-0.1.0-alpha.exe (~58 МБ)
```

Внутри — игра, ассеты и встроенная Java: на компьютере друга JDK не нужен.
Мастер показывает описание и статус АЛЬФА, даёт выбрать папку, показывает
прогресс и создаёт ярлык на рабочем столе. Подробности и проверка —
[installer/README.md](installer/README.md).

## Скриншоты

Реальные кадры текущей сборки 1600×900 (`main`, коммит `ac5191b`), сняты режимом
`--screenshot` без ручной дорисовки.

| Меню | Выбор игры | Понг |
|---|---|---|
| ![Главное меню](docs/screenshots/m1/01-main-menu.jpg) | ![Выбор игры](docs/screenshots/m1/02-game-select.jpg) | ![Понг](docs/screenshots/m1/05-pong.jpg) |

Ещё: [рекорды](docs/screenshots/m1/03-records.jpg), [настройки](docs/screenshots/m1/04-settings.jpg),
[пауза](docs/screenshots/m1/06-pause.jpg), [результат уровня](docs/screenshots/m1/07-result.jpg).
Как сняты и что в кадре — [docs/screenshots/m1/README.md](docs/screenshots/m1/README.md).
Жизни и финал Понга — [до/после](docs/screenshots/pong-lives/README.md).
Мяч летит по дуге, тень на столе показывает его положение, удар о невидимую
стенку отмечается голубой волной, а пропущенный мяч улетает за экран —
[до/после](docs/screenshots/ball-shadow/README.md).
Огненный мяч — главный источник света зала: разгоревшийся шар один отбрасывает
тени канделябров, колонн, стола, трона и гномов, и они ходят по полу и стенам
вслед за мячом. Свечи лишь чуть горят и теней не дают —
[до/после](docs/screenshots/pong-ball-light/README.md).
Тени колонн, трона и знамён от мяча — [до/после](docs/screenshots/pong-column-shadows/README.md).
Швы кубической карты теней убраны — [до/после](docs/screenshots/pong-shadow-seams/README.md).
Дворф-маг на троне (очищенный от внутреннего мусора меш): сидячий idle, ярко-голубые
горящие глаза с искрами прямо в лице, в начале каждого розыгрыша звучит синтетический
голос, вспыхивает уменьшенная огненная надпись «Сражайтесь!» / «Fight!» над столом,
и маг играет боевой клип `fight`, а забитый гол указывает рукой в сторону забившего —
огненное очко с ладони летит в HUD и прибавляет счёт в момент долёта —
[до/после](docs/screenshots/mage-eyes/README.md),
[до/после](docs/screenshots/mage-throne/README.md), новые анимации —
[до/после](docs/screenshots/mage-anims/README.md). Маг вырос на 0,3 м до 1,8 м
и сидит на троне с пятками на пьедестале, плащ уходит в трон —
[до/после](docs/screenshots/mage-scale/README.md). В начале каждого розыгрыша
маг вскидывает руку, из ладони вырывается пламя и созданный мяч влетает в центр
арены, а голова мага с запаздыванием следит за мячом — [до/после](docs/screenshots/mage-spawn-ball/README.md).

## Интерфейс в средневековом стиле

Логотип «Old Games» вместо текстового заголовка, уставной Ruslan Display и книжный
PT Serif, кнопки-«таблички» одного размера с единым кеглем подписи и значки из
набора оператора в бронзовых медальонах. До/после всех экранов —
[docs/screenshots/ui-medieval](docs/screenshots/ui-medieval/README.md).

## PBR, канделябры, скелетная анимация и огненный мяч

| Зал: канделябры и HDRI | Понг: гном-воин на скелетной анимации |
|---|---|
| ![Зал с канделябрами](docs/screenshots/m1/05a-countdown.jpg) | ![Понг: гном-воин на скелетной анимации](docs/screenshots/m1/05h-super-strike.jpg) |

Текстуры берутся из CC0-наборов Poly Haven (albedo/normal/roughness/height,
offset-parallax), окружение — CC0 HDRI. Мир собран в единой шкале: 1 мировая
единица = 0,30 м, гном 1,50 м, кирпич 0,30 × 0,15 м, доска 0,23 м — см.
[docs/09-world-scale.md](docs/09-world-scale.md). Стены и стволы колонн
оштукатурены, но местами штукатурка обсыпалась и обнажила кирпич: процедурная
маска решает, где лежит слой, а кирпич под ним — та же кладка `stone`
(PBR + AO штукатурки). До/после —
[docs/screenshots/plaster-brick](docs/screenshots/plaster-brick/README.md).
Напольный канделябр — CC0-модель
латунной стойки с тремя рожками; воск, пламя и отдельный источник света на
каждую свечу рисуются кодом. Гномы-щитоносцы в Понге — собственные
треллис-модели игрока и берсерка (`assets/models/*_trellis_animated.glb`) на
общем риге из 34 костей (включая пальцы) с клипами `combat posture`,
`beating`, `move up`/`move down` и `super strike`. Assimp (`lwjgl-assimp`) читает
GLB в рантайме, поза считается по костям, встроенный атлас 2048² не
перекрашивается, а ассеты находятся и при запуске не из корня репозитория.
Новый щит — часть тех же GLB: его вершины жёстко привязаны к кости кисти,
поэтому он повторяет движение руки и не меняет форму.
Если моделей нет, остаются CC0-рыцарь KayKit (`Idle`/`Block_Hit`), гном-воин по
референсу с ригом на 22 узла (`Blocking`/`Guard_Shuffle`/`Block_Hit`) и, наконец,
процедурная фигура из примитивов. До/после —
[docs/screenshots/anim-fix](docs/screenshots/anim-fix/README.md); исторические
итерации — [dwarf-warrior](docs/screenshots/dwarf-warrior/README.md),
[dwarf-animation](docs/screenshots/dwarf-animation/README.md),
[dwarf-pose](docs/screenshots/dwarf-pose/README.md),
[knight-textures](docs/screenshots/knight-textures/README.md) и
[gnome-reference](docs/screenshots/gnome-reference/README.md).
До/после и
ограничения скелетной модели — [docs/screenshots/assimp](docs/screenshots/assimp/README.md),
[docs/screenshots/knight-textures](docs/screenshots/knight-textures/README.md),
[docs/screenshots/merged](docs/screenshots/merged/README.md),
[docs/screenshots/candelabra](docs/screenshots/candelabra/README.md) и
[docs/screenshots/gnome-reference](docs/screenshots/gnome-reference/README.md),
[docs/screenshots/parallax-camera](docs/screenshots/parallax-camera/README.md),
[docs/screenshots/parallax-strength](docs/screenshots/parallax-strength/README.md),
[docs/screenshots/parallax-depth](docs/screenshots/parallax-depth/README.md);
лицензии — [assets/ATTRIBUTION.md](assets/ATTRIBUTION.md).
Логотип Old Games на крайних знамёнах зала — [до/после](docs/screenshots/banner-logo/README.md);
логотип лежит на полотнище, а не билбордом, — [до/после](docs/screenshots/banner-arrows-fix/README.md).

## Что уже есть

| Слой | Состояние M1 |
|---|---|
| Ядро (`core`) | чистый Java 17 + JOML: фикс-шаг 1/60, стек экранов, retained-UI, Game SPI, `LevelRules`, `SeedMixer`, `RunService` |
| Хранилище (`desktop/data`) | H2 2.3 файловый режим, миграции из `db/migration`, транзакция чекпойнта, upsert рекордов, настройки |
| Десктоп-бэкенд | LWJGL 3.3 + GLFW + OpenGL 3.3 core, PBR-материалы (normal/roughness/height, отключаемый в настройках параллакс), HDRI-окружение, карта теней, CC0-модель канделябра и отдельный свет на каждую свечу, скелетная анимация через Assimp (GLB, клипы `Blocking`/`Guard_Shuffle`/`Block_Hit`), атлас шрифта с кириллицей, ввод клавиатуры/мыши |
| Понг | 10 уровней (скорость мяча, высота ракетки, ИИ), CCD-отскок, матч до 10 голов, очки за победу/перевес/время, следящая камера, порог, экран результата, продолжение, рекорды, 3 жизни на прохождение и финальная таблица после 10 уровней |
| Экраны | Boot, меню, выбор игры, карточка игры, продолжение, рекорды, настройки, игра + HUD, пауза, результат, итоги, лицензии |
| Звук | OpenAL (LWJGL 3): процедурные эффекты и музыка, шины общей громкости/музыки/эффектов; внешние звуковые паки — M2 |

## Структура

```text
core/        # игровое ядро, интерфейсы, Понг, правила, сохранения, тесты
desktop/     # LWJGL-рендерер, GLFW-ввод, H2-хранилище, точка входа
db/          # SQL-миграции (общие для H2 и SQLite)
docs/        # проектные документы M0 и спецификация Понга M1
```

`core` и `desktop` — отдельные Gradle-модули (см. `settings.gradle.kts`), поэтому у
каждого свой `src`: `core/src/main/java` и `desktop/src/main/java`. В IDEA это два
модуля; source roots и зависимости задаёт Gradle, вручную их не настраивают.

## Документы

| Документ | О чём |
|---|---|
| [docs/01-architecture.md](docs/01-architecture.md) | Слои, модули, игровой цикл, рендеринг, ввод, платформенные бэкенды, сборка, тестирование, риски |
| [docs/02-database.md](docs/02-database.md) | Модель данных, H2 в файловом режиме, транзакции, запросы, миграции, расположение файла |
| [docs/03-screens.md](docs/03-screens.md) | Карта экранов, состав каждого экрана, адаптивность ПК/смартфон, управление |
| [docs/04-save-load.md](docs/04-save-load.md) | Когда и что сохраняется, продолжение незаконченной игры, атомарность, сбои |
| [docs/05-game-order.md](docs/05-game-order.md) | Порядок добавления игр от простого к сложному, уровни, параллельная разработка |
| [docs/06-assets.md](docs/06-assets.md) | Бесплатные 3D-модели, текстуры, музыка и звуки, лицензии и источники |
| [docs/07-levels.md](docs/07-levels.md) | Пороги очков, множители уровней, правила зачёта и баланс |
| [docs/08-m1-implementation.md](docs/08-m1-implementation.md) | Что реализовано в M1, отклонения от проекта, кодировки, проверки |
| [docs/games/PONG.md](docs/games/PONG.md) | Управление, параметры 10 уровней, цена гола, замеры времени и ограничения M1 |
| [docs/games/PONG-READINESS.md](docs/games/PONG-READINESS.md) | Анализ готовности Понга: матрица требований, проверки, что осталось до релиза |
| [docs/09-world-scale.md](docs/09-world-scale.md) | Масштаб мира и пропорции: гном 1,5 м, кирпич, доски, свечи, знамёна, период текстур |
| [docs/10-pbr-retexture.md](docs/10-pbr-retexture.md) | PBR-ретекстуринг треллис-моделей: что дают референсы, замеры атласа 2048², лицо, варианты и оценка |
| [installer/README.md](installer/README.md) | Сборка `setup.exe`: встроенная Java, мастер, ярлык, проверка установки |
| [db/migration/V1__init.sql](db/migration/V1__init.sql) | DDL начальной схемы H2 (проверен на H2 2.3.232) |

## Платформы и стек

| Платформа | Графика/ввод | БД |
|---|---|---|
| Windows, macOS, Linux | LWJGL 3 (GLFW + OpenGL 3.3), клавиатура/мышь | H2 embedded, файловый режим |
| Android | Java + `android.opengl` (GLES 3.0) + EGL, тач | SQLite (H2 на Android не гарантирован) |
| iOS | нативный слой Swift + Metal/GLES, тач | SQLite |

Ключевое ограничение: **LWJGL 3 и H2 — это JVM/десктопные технологии.** На iOS JVM
отсутствует, на Android H2 официально не поддерживается. Поэтому общее игровое ядро
пишется на чистой Java, а мобильные платформы получают собственный тонкий бэкенд.
Подробности и варианты решения — в [архитектуре](docs/01-architecture.md#3-платформы-и-главный-риск).

## Порядок игр (кратко)

1. **Понг** — вертикальный срез всей базы: меню → игра → сохранение → рекорды. **Готов.**
2. **Теннис** — переиспользование Понга: сетка, подача, теннисный счёт.
3. **Змейка** — сетка, рост, еда, самопересечение.
4. **Тетрис** — матрица, вращение фигур, линии, 7-bag.
5. **Арканоид** — много коллайдеров, паттерны кирпичей, бонусы.
6. **Space Invaders** — волны врагов, снаряды, паттерны движения.
7. **Танчики** — лабиринт, ИИ, разрушаемое окружение, защита базы.

Обоснование порядка, состав 10 уровней и схема параллельной разработки —
в [docs/05-game-order.md](docs/05-game-order.md).

## Открытые вопросы

1. **Платформенная стратегия (ADR-001).** Выбрать:
   **A** — свои бэкенды и нативный iOS-слой (H2 на десктопе, SQLite на мобильных);
   **B** — libGDX (десктопный бэкенд — LWJGL 3, один Java-код на 5 платформ);
   **C** — сначала десктоп, мобильные позже. Рекомендация: **C** на M0–M2, цель — **A**.
2. **H2 на мобильных.** H2 не работает на iOS и не гарантирован на Android; на
   мобильных предлагается SQLite за тем же `SaveRepository`. Нужно подтверждение.
3. **«Полностью 3D».** Принято: механика классическая 2D, но сцена, модели, свет и
   камера — трёхмерные (2.5D-доска в средневековом зале).
4. **10 уровней для Понга/Тенниса** — это 10 настроек сложности ИИ и скорости мяча,
   а не 10 разных арен.
5. **Пороги очков и множители** — числа заказчика сохранены; правила зачёта и
   баланс ([07](docs/07-levels.md)) нужно подтвердить на плейтесте, особенно
   скачок ×100 на 7-м уровне.
6. **Ассеты и звук.** M1 уже использует CC0-текстуры, HDRI и модели из
   `assets/` (см. [06-assets.md](docs/06-assets.md) и
   [attribution](assets/ATTRIBUTION.md)); glTF конвертируется офлайн в `.mesh`.
   SDF-атлас, SDF-шрифт и звуковые паки — следующий этап.
