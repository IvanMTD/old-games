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
| Напольный канделябр | `models/brass_candelabra.mesh`, `models/brass_candelabra_diffuse.jpg` | [Brass Candleholders](https://polyhaven.com/a/brass_candleholders) | CC0-1.0 | из набора выделен узел `brass_candleholder_02` и материал `brass_candleholders_02` (латунь без встроенных свечей), glTF → `.mesh`, текстура 512² |

> Внешняя модель — только латунная стойка с тремя рожками. Воск, фитили, пламя и
> точечные источники света рисуются кодом, поэтому свечи можно ставить точно в
> чаши, а каждую зажигать отдельно.

## Процедурное

Пламя, ореол, искры, шрифтовой атлас и фолбэки материалов рисуются кодом
(`desktop/gl/Textures.java`) и не требуют внешних лицензий. Гномы-щитоносцы в
Понге тоже процедурные: фигура, доспехи и круглый щит собраны из примитивов
ядра (`core/game/pong/PongGnome.java`), внешняя модель гнома из поставки
удалена.

## Как получены модели

```powershell
node tools/gltf-to-mesh.mjs brass_candleholders_1k.gltf assets/models/brass_candelabra.mesh 0 brass_candelabra_diffuse.jpg brass_candleholder_02 brass_candleholders_02
```

Последние два аргумента — имя узла и имя материала: в наборе Poly Haven лежат
три разных канделябра одной сцены. Исходный glTF и текстуры скачиваются со
страницы модели; исходная лицензия — там же.
