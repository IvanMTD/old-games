# 06. Ассеты: источники, лицензии, конвейер

## 1. Правила

- Приоритет — **CC0**: можно использовать без обязательств, в том числе в
  коммерческой сборке.
- **CC-BY** допустим при обязательной атрибуции на экране «Лицензии» и в
  `assets/ATTRIBUTION.md`.
- **Не используем:** NC (non-commercial), ND (no-derivatives), «только для личных
  проектов», лицензии без явного разрешения на распространение.
- Лицензию проверяем **на странице загрузки** в момент скачивания — она может
  отличаться от общего описания сайта.
- Рядом с каждым паком храним исходный `LICENSE`/`readme` из архива.

## 2. Источники

### 2.1. 3D-модели

| Источник | Лицензия | Что взять |
|---|---|---|
| [Kenney — Castle Kit](https://kenney.nl/assets/castle-kit) | CC0 | стены, башни, ворота, реквизит зала |
| [Kenney — ассеты](https://kenney.nl/assets) | CC0 | мебель, сундуки, оружие, UI-рамки |
| [Quaternius](https://quaternius.com/) | CC0 | low-poly средневековые деревни, замки, персонажи |
| [KayKit — Medieval](https://kaylousberg.itch.io/) | CC0 | модульные подземелья, здания, пропсы |
| [KayKit на GitHub](https://github.com/KayKit-Game-Assets) | CC0 | те же паки в исходном виде |
| [Poly Haven — Models](https://polyhaven.com/models) | CC0 | реквизит, статуи, светильники |
| [OpenGameArt](https://opengameart.org/) | CC0 / CC-BY | отдельные модели; фильтровать по лицензии |

### 2.2. Текстуры и материалы

| Источник | Лицензия | Что взять |
|---|---|---|
| [Poly Haven — Textures](https://polyhaven.com/textures) | CC0 | камень, дерево, ткань, металл (PBR) |
| [ambientCG](https://ambientcg.com/) | CC0 | PBR-текстуры камня/досок/штукатурки |
| [Kenney — Prototype/Textures](https://kenney.nl/assets) | CC0 | простые тайлы и UI |

### 2.3. Музыка

| Источник | Лицензия | Что взять |
|---|---|---|
| [Incompetech (Kevin MacLeod)](https://incompetech.com/music/royalty-free/) | CC-BY 4.0 | средневековые/эпические темы, обязательна атрибуция |
| [OpenGameArt — Music](https://opengameart.org/) | CC0 / CC-BY | раздел Music: фоновые темы, фанфары |
| [Pixabay Music](https://pixabay.com/music/) | Pixabay Content License | фон; проверить условия на странице трека |
| [Kenney — Music Jingles](https://kenney.nl/assets) | CC0 | короткие джинглы победы/поражения |

### 2.4. Звуковые эффекты

| Источник | Лицензия | Что взять |
|---|---|---|
| [Kenney — Impact Sounds](https://kenney.nl/assets/impact-sounds) | CC0 | удары, отскоки, разрушения |
| [Kenney — RPG Audio](https://kenney.nl/assets/rpg-audio) | CC0 | шаги, двери, монеты, интерфейс |
| [FreeSound](https://freesound.org/) | CC0 / CC-BY | мечи, огонь, толпа, подъёмные механизмы |
| [OpenGameArt — SFX](https://opengameart.org/) | CC0 / CC-BY | раздел Sound: специализированные эффекты |
| [Pixabay Sound Effects](https://pixabay.com/sound-effects/) | Pixabay Content License | альтернатива; проверить трек |

### 2.5. UI, иконки, шрифты

| Источник | Лицензия | Что взять |
|---|---|---|
| [Game-icons.net](https://game-icons.net/) | CC-BY 3.0 | иконки мечей, щитов, паузы, звука |
| [Kenney — Fantasy UI Pack](https://kenney.nl/assets) | CC0 | рамки, панели, кнопки |
| [Google Fonts](https://fonts.google.com/) | OFL | **Ruslan Display** (уставной, кириллица), **PT Serif** (кириллица) |
| [Poly Haven — HDRIs](https://polyhaven.com/hdris) | CC0 | окружение для кузницы/зала (опционально) |

### 2.6. Уже подключено (CC0)

| Ассет | Файлы | Источник |
|---|---|---|
| Каменная кладка (PBR) | `assets/textures/stone/{albedo,normal,roughness,height}.jpg` | [Castle Brick 02 White](https://polyhaven.com/a/castle_brick_02_white) |
| Штукатурка (PBR + AO) | `assets/textures/plaster/{albedo,normal,roughness,height,ao}.jpg` | [Plastered Wall 04](https://polyhaven.com/a/plastered_wall_04) |
| Каменный пол (PBR) | `assets/textures/floor/*.jpg` | [Cobblestone Floor 08](https://polyhaven.com/a/cobblestone_floor_08) |
| Доски (PBR) | `assets/textures/wood/*.jpg` | [Wood Planks](https://polyhaven.com/a/wood_planks) |
| Металл (PBR) | `assets/textures/metal/*.jpg` | [Metal Plate](https://polyhaven.com/a/metal_plate) |
| Окружение / ambient | `assets/env/castle_zavelstein_cellar_1k.hdr` | [Castle Zavelstein Cellar](https://polyhaven.com/a/castle_zavelstein_cellar) |
| Напольный канделябр | `assets/models/brass_candelabra.mesh` + `brass_candelabra_diffuse.jpg` | [Brass Candleholders](https://polyhaven.com/a/brass_candleholders) |
| Гном-щитоносец (риг и клипы) | `assets/models/gnome_guard.glb` | [KayKit Adventurers](https://github.com/KayKit-Game-Assets/KayKit-Character-Pack-Adventures-1.0) |

Гномы-щитоносцы в Понге используют CC0-модель рыцаря KayKit: скелет, веса
вершин и клипы `Blocking`/`Block_Hit` читаются Assimp прямо в рантайме, а
`Guard_Shuffle` (боковой шаффл) собирается из `Blocking` в
`SkinnedModelData`. Встроенная палитра 1024² — без переворота по V: сталь,
кожа, волосы и красный пояс читаются как в исходной модели. Если файла
нет или платформа не поддерживает скиннинг, включается прежняя процедурная
фигура (`core/game/pong/PongGnome.java`). Пути к `assets/` ищутся от рабочего
каталога и от каталога классов, поэтому запуск из IDE или дистрибутива не
подменяет модель заглушкой. У канделябра из набора Poly Haven
взята только латунная стойка: восковые свечи, пламя и по одному точечному
источнику на свечу рисуются кодом, чтобы чаши и свет совпадали.

Атрибуция и лицензии — в [`assets/ATTRIBUTION.md`](../assets/ATTRIBUTION.md),
перечень для кода — в [`assets/manifest.json`](../assets/manifest.json).
Статичные glTF-модели конвертируются в компактный `.mesh` скриптом
[`tools/gltf-to-mesh.mjs`](../tools/gltf-to-mesh.mjs) (позиция, нормаль, UV и
одна diffuse-текстура). Риги и клипы не конвертируются: их читает
`lwjgl-assimp` в рантайме.

Период трипланарных UV для этих PBR-наборов не подбирается на глаз: он
считается от физического размера детали по конвенции
[09-world-scale.md](09-world-scale.md) — кирпич 0,30 × 0,15 м, камень пола
0,26 м, доска 0,23 м. Ткань, пламя, свечение и маска облупившейся штукатурки —
процедурные (Java2D в `desktop/gl/Textures.java`), в `assets/textures` их нет.
Шрифтовой атлас не рисуется процедурно: он собирается при старте из двух
OFL-файлов в `assets/fonts` (`desktop/gl/FontAtlas.java`). Логотип на знамёнах и
значки интерфейса — файлы `assets/branding` (см. 2.8).
Кирпич под штукатуркой берётся из того же набора `stone`: сколы совпадают по
размеру с кладкой стен, а не живут в своей шкале.


### 2.7. Собственные модели

| Ассет | Файлы | Исходник |
|---|---|---|
| Треллис-гном — игрок (анимированный) | `assets/models/player_trellis_animated.glb` | `D:\BLENDER\dwarf_warrior\trellis-bfcd5000` (Blender 5.3.1) |
| Треллис-берсерк — враг (анимированный) | `assets/models/berserker_trellis_animated.glb` | `D:\BLENDER\berserker_gnome\trellis-b8130515` (Blender 5.3.1) |
| Гном-воин по референсу (анимированный) | `assets/models/dwarf_warrior_animated.glb` | `D:\BLENDER\dwarf_warrior\exports\dwarf_warrior_animated_lod0.glb` (Blender 5.3.1) |
| Гном-воин по референсу (блокаут) | `assets/models/dwarf_warrior.mesh` + `dwarf_warrior_palette.png`; исходник `dwarf_warrior.glb` | `D:\BLENDER\dwarf_warrior` (Blender 5.3.1) |

Это оригинальные модели проекта, а не сторонний CC0-ассет, поэтому в
`assets/manifest.json` (он проверяет только CC0-поставку) их нет — записи
здесь. Блокаут собран по референс-листу пользователя: 45 деталей, ~10,9k
треугольников после применения Bevel, рост 1,50 м, T-поза, без скелета и
анимации; палитра упакована в один атлас 256×128.

Треллис-гном — image-to-3D меш оператора (`trellis-bfcd5000.obj` +
текстура 1024²). Вершины тоже были разбиты по UV-швам (8 640 при 5 467
уникальных позициях, 5 736 граничных рёбер), поэтому меш сварен по позиции
(8 640 → 5 467, UV-петли сохранены). Рост приведён к конвенции 1,50 м, кости
посажены по суставам меша. Атлас апскейлен с 1024² до 2048² (Lanczos + unsharp),
в GLB один diffuse-PNG; 10 945 треугольников, 4,66 МБ. Нормали сглажены
(smooth shading).

Скелет и анимацию игрока оператор переделал сам — исходник
`player_trellis_anim_fix.blend` в `work` того же проекта. В игру уходит
34-костный риг: позвоночник, шея, плечи/руки и ноги, плюс по 10 костей пальцев
на кисть (голова движется с шеей, стопа — с голенью). Пять клипов на 30 fps:

| Клип | Кадры | Длительность | Что делает |
|---|---|---|---|
| `combat posture` | 1–60 | 1,97 с, цикл | боевая стойка, дыхание и покачивание |
| `beating` | 1–40 | 1,33 с, один раз | отбивание: рука и корпус идут навстречу мячу |
| `move up` | 1–20 | 0,63 с | шаг вверх по экрану (W) |
| `move down` | 1–20 | 0,63 с | шаг вниз по экрану (S) |
| `super strike` | 1–40 | 1,33 с, один раз | замах и выпад супер-удара: замах на 5-м кадре, выпад на 10-м |

Формат, риг и клипы проверяет `PlayerTrellisAnimatedModelTest`; до/после —
[docs/screenshots/anim-fix](screenshots/anim-fix/README.md). Сдвиг ключей
супер-удара — [docs/screenshots/super-strike-keys](screenshots/super-strike-keys/README.md).

Треллис-берсерк — image-to-3D меш оператора (`trellis-b8130515.obj` +
текстура 1024²). В OBJ уже был UV-атлас, но вершины были разбиты по швам
(16 549 вершин, 520 оболочек, 10 096 граничных рёбер), поэтому авто-скиннинг
не находил решения; меш сварен по позиции (16 549 → 10 994, UV-петли
сохранены). Рост приведён к конвенции 1,50 м.

Исходник пришёл с полной внутренней оболочкой: 9 561 из 22 034 треугольников
(43 %) не видно ни с одного внешнего направления — это вторая стенка под
внешней поверхностью. Автовеса дают ей собственные веса, и при сгибании локтя
она выходит наружу чёрными лохмотьями у обшлага и в подмышке.
`clean_interior.py` оставляет только грани, в которые попадает луч, пущенный
снаружи по 256 направлениям сферы, и закрывает 36 швов, где оболочка крепилась
к внешней поверхности: 22 034 → 12 686 треугольников, 6 591 вершина. Скелет и
анимация у него те же, что у игрока: исправленный 34-костный риг перенесён на
меш берсерка (`build_berserker_fix.py`), авто-веса, пять клипов
`combat posture`, `beating`, `move up`, `move down`, `super strike` скопированы
с рига игрока; веса нормализованы (сумма < 1), иначе GLB не проходил
`validate()` Blender. Атлас апскейлен с 1024² до 2048² (Lanczos + unsharp), в
GLB один diffuse-PNG; 12 686 треугольников, 4,14 МБ (было 4,53 МБ). Нормали
сглажены. Формат, клипы и совпадение скелета с игроком проверяет
`TrellisBerserkerAnimatedModelTest`; чистка внутренних полигонов —
[docs/screenshots/berserker-clean](screenshots/berserker-clean/README.md).

Прежняя переработка весов щитовой руки (`rig_cleanup.py`, жёсткие веса
бицепса и локтя) заменена скелетом оператора: суставы стоят по его разметке,
а деформацию задаёт его же анимация. Исторические до/после той итерации —
[docs/screenshots/arms-fix](screenshots/arms-fix/README.md).

Анимированная версия — тот же гном с ригом на 22 узла и клипами
`Blocking`, `Guard_Shuffle` и `Block_Hit`. Из экспорта Blender в поставку
уходит компактный GLB: albedo-атлас уменьшен до 2048², а normal и ORM
убраны, потому что шейдер скиннинга (`GlRenderer`) читает одну
diffuse-текстуру. 23 481 вершина, 19 992 треугольника, встроенная
текстура — один PNG. Компактную копию собирает
`tools/export_game_glb.py` в проекте Blender (та же модель и те же клипы,
4,48 МБ против 38,2 МБ полного экспорта). Формат и клипы проверяет
`DwarfWarriorAnimatedModelTest`.

Стойка и щит треллис-моделей: новый щит из `D:\BLENDER\shield`
(`trellis-4426ab0b.obj`, image-to-3D оператора) лежит в тех же GLB второй частью
меша. Его вершины жёстко привязаны к кости кисти щитовой руки `forearm.L.001`
(вес 1,0, одна кость), поэтому щит не деформируется, а повторяет движение кисти
в каждом клипе. Размер — 1,00 × 0,64 × 0,27 м, 6 175 вершин и 8 152
треугольника, атлас 1024² лежит в GLB как JPEG 192 КБ; GLB — 5,22 МБ у игрока
и 4,70 МБ у берсерка. Щит надет на кисть: его центр на ладони, пальцы проходят
в лямку на обратной стороне. Мяч летит на высоте кисти — 1,53 мировой единицы
над столешницей (0,96 м над полом, `PongArena.BALL_CENTER_Y`): гном стоит на
полу, поэтому мяч и дуга опущены вместе с ним на 1,67 единицы.
Поза `combat posture` ставит щит на линию удара, а
корпус отодвинут от неё на 2,03 мировой единицы, чтобы нос (львиная морда)
касался мяча, а не проходил сквозь него. Материал щита называется `shield`, и
`SkinnedModelData` не включает его в нормировку роста и центра: в rest-позе
(T-поза) щит торчит вбок и иначе сдвинул бы всю модель. Зона удара по-прежнему
задаётся уровнем, а щит одного размера: на первых уровнях зона шире видимого
щита. До/после —
[docs/screenshots/shield-model](screenshots/shield-model/README.md).

В игре `PongGnome` треллис-модели стоят каждая на своей стороне:
`player_trellis_animated.glb` — на стороне игрока (`side < 0`),
`berserker_trellis_animated.glb` — на стороне противника (`side > 0`).
Клипы выбирает `PongScene`: `combat posture` — стойка, `move up`/`move down` —
шаг по знаку хода ракетки, `beating` — отбивание, `super strike` — супер-удар.
Дальше — общий фолбэк `dwarf_warrior_animated.glb`: если файл есть, рисуется
скелетная анимация с кросс-фейдом стойка↔шаг↔удар. Если файла нет — статичная
T-поза `dwarf_warrior.mesh`, затем прежняя скелетная модель `gnome_guard` и,
наконец, процедурная фигура из примитивов. У фолбэков щит, искры и выпад
по-прежнему рисуются кодом: своего щита в их GLB нет.

### 2.8. Брендинг и шрифты

| Ассет | Файлы | Источник | Лицензия |
|---|---|---|---|
| Логотип «Old Games» | `assets/branding/logo.png` | предоставлен оператором | проектный ассет |
| Набор средневековых значков | `assets/branding/icons.png` (полотно 10×11) | предоставлен оператором | проектный ассет |
| Уставной шрифт | `assets/fonts/RuslanDisplay-Regular.ttf` | [Google Fonts](https://fonts.google.com/specimen/Ruslan+Display) | OFL 1.1 |
| Книжный шрифт | `assets/fonts/PTSerif-Regular.ttf` | [Google Fonts](https://fonts.google.com/specimen/PT+Serif) | OFL 1.1 |

Логотип рисуется на экране загрузки и в главном меню; значки вырезаются из
полотна и запекаются в бронзовые медальоны при старте
(`desktop/gl/Branding.java`). Если файлов нет, игра продолжает работать: меню
показывает текстовый заголовок, кнопки — без значков.

## 3. Рекомендуемый стартовый набор

- **Зал/меню:** Castle Kit (стены, арки, светильники) + Poly Haven (камень, дерево).
- **Столы и доски игр:** простые модели-примитивы с текстурами дерева/камня; не
  тащить тяжёлые модели под каждую игру.
- **Персонажи/враги:** low-poly из Quaternius/KayKit (скелеты, гоблины, рыцари).
- **Музыка:** 1 тема меню + по 1 теме на игру (можно переиспользовать 3–4 трека).
- **SFX:** 15–25 общих звуков (удар, отскок, монета, победа, поражение, клик UI).
- **Шрифты:** Ruslan Display (заголовки и кнопки) + PT Serif (текст), OFL,
  кириллица; SDF-атласы — следующий шаг.

## 4. Конвейер

```text
скачать → распаковать → проверить LICENSE → привести к glTF/GLB (Blender)
        → оптимизировать (meshopt, LOD) → сжать текстуры (ASTC/ETC2 для мобильных)
        → положить в assets/ + запись в manifest.json → атрибуция
```

- Модели: glTF 2.0 (`.glb`), масштаб в метрах, Y-up.
- Сейчас статичные модели конвертируются в компактный `.mesh`
  (`tools/gltf-to-mesh.mjs`). Риги и скелетные анимации читает модуль
  **LWJGL Assimp** (`lwjgl-assimp`) прямо в рантайме: glTF/GLB/FBX вместе с
  иерархией костей, весами вершин и клипами. Скиннинг выполняется в вершинном
  шейдере по матрицам костей (до 48 костей на модель).
- Текстуры: базовая — PNG/WebP; для мобильных — ASTC/ETC2 (или KTX2).
  Период UV задаётся от размера детали в метрах (`WorldScale`), а не числом
  «на глаз»; см. [09-world-scale.md](09-world-scale.md).
- Звук: OGG Vorbis для музыки, WAV/OGG для коротких эффектов.
- Атласы: UI и частицы — в атласах, чтобы уменьшить число draw calls.
- Никаких «тяжёлых» исходников (`.blend`, `.psd`) в поставке — только результат и
  лицензия.

## 5. Манифест

`assets/manifest.json` — единый источник правды об ассетах:

```json
{
  "assets": [
    {
      "id": "castle.wall.stone",
      "type": "model",
      "path": "models/castle/wall_stone.glb",
      "source": "https://kenney.nl/assets/castle-kit",
      "author": "Kenney",
      "license": "CC0-1.0",
      "attribution": null
    },
    {
      "id": "music.menu.tavern",
      "type": "music",
      "path": "audio/music/tavern.ogg",
      "source": "https://incompetech.com/music/royalty-free/",
      "author": "Kevin MacLeod",
      "license": "CC-BY-4.0",
      "attribution": "«Tavern» — Kevin MacLeod (incompetech.com), CC BY 4.0"
    }
  ]
}
```

- `id` — стабильный, используется кодом (`AssetId.of("music.menu.tavern")`).
- `attribution` обязателен для CC-BY; для CC0 — `null`.
- Валидация манифеста — тест: у каждого ассета есть файл, лицензия и источник.

## 6. Атрибуция

- Экран «О программе → Лицензии»: список ассетов, авторов, лицензий и ссылок.
- `assets/ATTRIBUTION.md` — тот же список для репозитория.
- Для CC-BY указываем: название, автора, источник, лицензию, факт изменений
  (если модель/текстура переработана).
- Если в сборке есть CC-BY, экран «Лицензии» обязателен.

## 7. Ограничения

- **Mixamo/Adobe** и подобные сервисы — по умолчанию не используем: условия
  переиспользования анимаций в играх требуют отдельной проверки.
- **AI-ассеты** с неясным происхождением — не используем.
- Музыка с Content-ID (крупные лейблы) — не используем даже при «free download».
- Крупные паки не кладём в git целиком: только необходимые файлы + лицензия.

