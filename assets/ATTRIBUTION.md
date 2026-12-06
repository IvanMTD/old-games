# Атрибуция ассетов

Все внешние ассеты в `assets/` — **CC0 1.0** (Poly Haven). CC0 не требует
атрибуции, но источник и лицензия фиксируются здесь и в `manifest.json`.

| Что | Файлы | Источник | Лицензия | Изменения |
|---|---|---|---|---|
| Каменная кладка | `textures/stone/*.jpg` | [Castle Brick 02 White](https://polyhaven.com/a/castle_brick_02_white) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Каменные плиты | `textures/floor/*.jpg` | [Cobblestone Floor 08](https://polyhaven.com/a/cobblestone_floor_08) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Доски | `textures/wood/*.jpg` | [Wood Planks](https://polyhaven.com/a/wood_planks) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Металл | `textures/metal/*.jpg` | [Metal Plate](https://polyhaven.com/a/metal_plate) | CC0-1.0 | уменьшено до 512², JPG q90 |
| Окружение (HDRI) | `env/castle_zavelstein_cellar_1k.hdr` | [Castle Zavelstein Cellar](https://polyhaven.com/a/castle_zavelstein_cellar) | CC0-1.0 | без изменений, 1K |
| Гном | `models/garden_gnome.mesh`, `models/garden_gnome_diffuse.jpg` | [Garden Gnome](https://polyhaven.com/a/garden_gnome) | CC0-1.0 | glTF → `.mesh`, текстура 512² |
| Напольный факел | `models/wooden_candlestick.mesh`, `models/wooden_candlestick_diffuse.jpg` | [Wooden Candlestick](https://polyhaven.com/a/wooden_candlestick) | CC0-1.0 | glTF → `.mesh`, децимация кластеризацией, текстура 512² |

## Процедурное

Пламя, ореол, искры, шрифтовой атлас и фолбэки материалов рисуются кодом
(`desktop/gl/Textures.java`) и не требуют внешних лицензий.

## Как получены модели

```powershell
node tools/gltf-to-mesh.mjs garden_gnome.gltf assets/models/garden_gnome.mesh 0 garden_gnome_diffuse.jpg
node tools/gltf-to-mesh.mjs wooden_candlestick.gltf assets/models/wooden_candlestick.mesh 200 wooden_candlestick_diffuse.jpg
```

Скрипт скачивается вместе с исходным glTF из Poly Haven; исходные лицензии —
на страницах моделей/текстур выше.
