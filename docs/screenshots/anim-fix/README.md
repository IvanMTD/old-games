# Исправленный скелет и анимация оператора — в игре

Оператор прислал `D:\BLENDER\dwarf_warrior\trellis-bfcd5000\work\player_trellis_anim_fix.blend`
с новым скелетом и анимацией. В игру ушли его риг и пять клипов, а берсерк
собран на том же скелете и тех же клипах.

Кадры сняты встроенным режимом приёмки
`.\gradlew.bat :desktop:run --args="--screenshot docs/screenshots/anim-fix/<before|after>"`
(окно скрыто, БД in-memory). Сцена, камера и момент совпадают в обеих съёмках:
`05-pong.png` — уровень 4 после удара щитом; `05c-camera-player.png` — камера у
щита игрока; `05d-camera-ai.png` — камера у щита противника;
`05h-super-strike.png` — супер-удар игрока.

## Что изменилось

- **Скелет игрока.** Было: 20 костей, кисть — часть предплечья, голова и стопа
  на отдельных костях. Стало: **34 кости** — позвоночник, шея, плечи, руки и ноги
  плюс по 10 костей пальцев на кисть (голова идёт с шеей, стопа — с голенью).
  Кости посажены по суставам меша.
- **Клипы игрока.** Было: `Blocking` (стойка), `Guard_Shuffle` (собранный кодом
  шаффл), `Block_Hit` (отдача). Стало пять клипов оператора на 30 fps:
  `combat posture` (боевая стойка, цикл), `beating` (отбивание, один раз),
  `move up` (шаг вверх, клавиша W), `move down` (шаг вниз, клавиша S),
  `super strike` (супер-удар).
- **Берсерк.** Второй гном теперь играет тот же скелет и те же пять клипов:
  риг игрока перенесён на его меш (`build_berserker_fix.py`), авто-веса,
  клипы скопированы с рига игрока. Синтезированный `Guard_Shuffle` больше не
  нужен: шаг у обеих моделей берётся из клипов оператора.
- **Код.** `PongScene` выбирает клип по состоянию: стойка — `combat posture`,
  ход ракетки — `move up`/`move down` (противнику зеркально, потому что он
  развёрнут на 180°), удар по щиту — `beating`, супер-удар — `super strike`.
  У отбивания и супер-удара свои таймеры, поэтому клип доигрывается целиком, а
  `bash` остаётся физикой щита.

## Сравнение крупным планом

На каждом изображении слева — до, справа — после; кадр, камера и освещение
одни и те же.

![Стойка игрока: до и после](compare-player.png)

![Берсерк: до и после](compare-berserker.png)

![Супер-удар: до и после](compare-super.png)

## Полные кадры

| Сцена | До | После |
|---|---|---|
| Понг, удар щитом | ![](before/05-pong.png) | ![](after/05-pong.png) |
| Контакт щита | ![](before/05b-pong-bash.png) | ![](after/05b-pong-bash.png) |
| Камера у игрока | ![](before/05c-camera-player.png) | ![](after/05c-camera-player.png) |
| Камера у противника | ![](before/05d-camera-ai.png) | ![](after/05d-camera-ai.png) |
| Супер-удар | ![](before/05h-super-strike.png) | ![](after/05h-super-strike.png) |

Ревизии: baseline — `main` @ `27080b7` (старые GLB и трёхклиповая схема);
после — коммит `feat(pong,model): скелет и анимация оператора в игре` в `main`.

## Модели

- **Игрок** `assets/models/player_trellis_animated.glb` (4,66 МБ): 5 467 вершин,
  10 945 треугольников, один diffuse-атлас 2048², 34 кости, 5 клипов. Исходник
  оператора — `player_trellis_anim_fix.blend`; игровой GLB собирает
  `work/scripts/export_player_fix.py`.
- **Берсерк** `assets/models/berserker_trellis_animated.glb` (4,53 МБ): 10 994
  вершины после сварки по UV-швам, 22 034 треугольника, атлас 2048², тот же
  34-костный скелет и те же 5 клипов. Собирает
  `D:\BLENDER\berserker_gnome\trellis-b8130515\work\scripts\build_berserker_fix.py`.
- Формат, клипы, рост 1,50 м и совпадение скелета берсерка со скелетом игрока
  проверяют `PlayerTrellisAnimatedModelTest` и
  `TrellisBerserkerAnimatedModelTest`.

## Ограничения

- В клипах шага ступня местами уходит в пол до 3,3 см: клипы оператора не
  компенсируют пол, а игра ставит модель по rest-мешу. На игровой камере это
  почти не видно; лечится подъёмом корпуса на 1–3 см, но это уже правка
  анимации оператора.
- `move up`/`move down` — по одному шагу на направление. При долгом движении
  клип повторяется, поэтому одна и та же нога шагает чаще; отдельного
  чередующегося цикла в ассете нет.
- Кисти с пальцевыми костями, но щит по-прежнему рисуется кодом: пальцы не
  хватают щит, ладонь лишь подходит к его плоскости. На стойке берсерка кисть
  слегка пересекается с бородой — это стойка оператора, модель не менялась.
- LOD нет, атлас один (diffuse); PBR-карт шейдер игры не читает.
- Прежние модели остаются фолбэком: `dwarf_warrior_animated` (клипы
  `Blocking`/`Guard_Shuffle`/`Block_Hit`), `dwarf_warrior.mesh`, `gnome_guard`,
  процедурная фигура.

## Файлы

- Поставка: `assets/models/player_trellis_animated.glb`,
  `assets/models/berserker_trellis_animated.glb`.
- Blender-проект игрока: `D:\BLENDER\dwarf_warrior\trellis-bfcd5000\work`
  (`player_trellis_anim_fix.blend`, `scripts/export_player_fix.py`).
- Blender-проект берсерка: `D:\BLENDER\berserker_gnome\trellis-b8130515\work`
  (`berserker_trellis_anim_fix.blend`, `scripts/build_berserker_fix.py`).
- Код: `core/.../pong/PongScene.java` (выбор клипов), `PongGnome.java`
  (имена клипов и моделей).
