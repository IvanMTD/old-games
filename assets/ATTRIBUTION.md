# Атрибуция ассетов

Все внешние ассеты Poly Haven в `assets/` — **CC0 1.0**. CC0 не требует
атрибуции, но источник и лицензия фиксируются здесь и в `manifest.json`.

| Что | Файлы | Источник | Лицензия | Изменения |
|---|---|---|---|---|
| Каменная кладка | `textures/stone/*.jpg` | [Castle Brick 02 White](https://polyhaven.com/a/castle_brick_02_white) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Штукатурка | `textures/plaster/*.jpg` | [Plastered Wall 04](https://polyhaven.com/a/plastered_wall_04) | CC0-1.0 | уменьшено до 512², JPG q90; добавлена карта `ao.jpg` |
| Каменные плиты | `textures/floor/*.jpg` | [Cobblestone Floor 08](https://polyhaven.com/a/cobblestone_floor_08) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Доски | `textures/wood/*.jpg` | [Wood Planks](https://polyhaven.com/a/wood_planks) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Металл | `textures/metal/*.jpg` | [Metal Plate](https://polyhaven.com/a/metal_plate) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Окружение (HDRI) | `env/castle_zavelstein_cellar_1k.hdr` | [Castle Zavelstein Cellar](https://polyhaven.com/a/castle_zavelstein_cellar) | CC0-1.0 | без изменений, 1K |
| Напольный канделябр | `models/brass_candelabra.mesh`, `models/brass_candelabra_diffuse.jpg` | [Brass Candleholders](https://polyhaven.com/a/brass_candleholders) | CC0-1.0 | из набора выделен узел `brass_candleholder_02` и материал `brass_candleholders_02` (латунь без встроенных свечей), glTF → `.mesh`, текстура 512² |
| Гном-щитоносец (скелетная анимация) | `models/gnome_guard.glb` | [KayKit Adventurers](https://github.com/KayKit-Game-Assets/KayKit-Character-Pack-Adventures-1.0) — модель `Knight.glb` | CC0-1.0 | модель загружается в рантайме через Assimp; в игре играет роль гнома-щитоносца, встроенная палитра не перекрашивается |

> Внешняя модель — только латунная стойка с тремя рожками. Воск, фитили, пламя и
> точечные источники света рисуются кодом, поэтому свечи можно ставить точно в
> чаши, а каждую зажигать отдельно.

## Логотип и значки интерфейса

`branding/logo.png` — логотип «Old Games», предоставлен оператором проекта и не
относится к CC0-наборам: используется в игре (знамёна, экран загрузки и главное
меню) и в установщике (`installer/branding/logo.png` — та же картинка).
`branding/icons.png` — набор средневековых значков (полотно 10×11), тоже
предоставлен оператором. В игре значки вырезаются из полотна и запекаются в
бронзовые медальоны (`desktop/gl/Branding.java`).

## Процедурное

Пламя, ореол, искры, маска облупившейся штукатурки и фолбэки материалов
рисуются кодом (`desktop/gl/Textures.java`) и не требуют
внешних лицензий. Маска штукатурки — тайловое поле шума: шейдер решает по нему,
где слой уцелел, а где обнажился кирпич. Гномы-щитоносцы в
Понге используют CC0-модель рыцаря KayKit (скелет, клипы `Idle` и `Block_Hit`,
Assimp); если файла нет или платформа не поддерживает скиннинг, включается
прежняя процедурная фигура (`core/game/pong/PongGnome.java`).

## Как получены модели

```powershell
node tools/gltf-to-mesh.mjs brass_candleholders_1k.gltf assets/models/brass_candelabra.mesh 0 brass_candelabra_diffuse.jpg brass_candleholder_02 brass_candleholders_02
```

Последние два аргумента — имя узла и имя материала: в наборе Poly Haven лежат
три разных канделябра одной сцены. Исходный glTF и текстуры скачиваются со
страницы модели; исходная лицензия — там же.

Скелетная модель `gnome_guard.glb` — это `Characters/gltf/Knight.glb` из
публичного репозитория KayKit; она читается Assimp прямо в рантайме и не
проходит офлайн-конвертацию. В наборе 76 клипов, рендерер использует `Idle` и
`Block_Hit`.

## Шрифты

| Файл | Шрифт | Лицензия | Где используется |
|---|---|---|---|
| `fonts/RuslanDisplay-Regular.ttf` | Ruslan Display | SIL OFL 1.1, [`OFL-RuslanDisplay.txt`](fonts/OFL-RuslanDisplay.txt) | заголовки и подписи кнопок |
| `fonts/PTSerif-Regular.ttf` | PT Serif | SIL OFL 1.1, [`OFL-PTSerif.txt`](fonts/OFL-PTSerif.txt) | описания, числа, мелкий текст |

Оба шрифта взяты из [Google Fonts](https://fonts.google.com/) и поддерживают
кириллицу. Атлас шрифта (`desktop/gl/FontAtlas.java`) собирается при старте; если
файла нет, игра берёт системный шрифт и продолжает работать.
