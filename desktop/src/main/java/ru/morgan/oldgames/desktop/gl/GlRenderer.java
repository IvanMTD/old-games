package ru.morgan.oldgames.desktop.gl;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.logging.Logger;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import ru.morgan.oldgames.core.render.Camera;
import ru.morgan.oldgames.core.render.FontFace;
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiArt;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.core.render.UiSurface;
import ru.morgan.oldgames.core.render.WorldScale;
import ru.morgan.oldgames.desktop.DesktopWindow;

/**
 * OpenGL 3.3 core рендерер: процедурные меши с текстурами, точечным светом,
 * картой теней и туманом, аддитивные спрайты пламени и батчированный 2D-слой UI.
 *
 * <p>3D-примитивы сначала записываются в список, а рисуются перед первым вызовом
 * UI: так можно один раз построить карту теней и отсортировать прозрачные
 * эффекты. Кадр крошечный по числу объектов, поэтому запись команд дешевле
 * повторного обхода сцены.</p>
 */
public final class GlRenderer implements Renderer, UiRenderer {

    private static final Logger LOG = Logger.getLogger(GlRenderer.class.getName());
    private static final int MAX_UI_VERTICES = 65_536;
    private static final int MAX_SPRITE_QUADS = 4096;
    private static final int SHADOW_SIZE = 2048;
    /** Слоты кубических карт: в игре карту строит только огненный мяч, запас — на будущее. */
    private static final int POINT_SHADOW_SLOTS = 5;
    private static final int POINT_SHADOW_FACES = 6;
    /**
     * Грань кубической карты — 256², атлас 2048² раскладывается на 8×8 граней;
     * шесть граней мяча занимают малую часть, остальное — запас слотов.
     */
    private static final int POINT_SHADOW_SIZE = 256;
    private static final int POINT_SHADOW_COLUMNS = SHADOW_SIZE / POINT_SHADOW_SIZE;
    private static final float POINT_SHADOW_NEAR = 0.5f;
    private static final float POINT_SHADOW_FAR = 70f;
    /**
     * Рельеф height-карт в мировых единицах: насколько поверхность выступает
     * над геометрией. Числа взяты из масштаба мира (1 единица = 0,30 м), а не
     * подобраны «чтобы было заметно»: прежняя глубина пола 0,33 единицы
     * (10 см) на косом ракурсе уводила рисунок почти на полтора камня, и пол
     * превращался в кашу.
     *
     * <p>Смещение считается по высоте рельефа, поэтому для штукатурки
     * ({@link #PLASTER_UV_PER_UNIT}) значение задаёт полный размах composite-
     * высоты, а не слой штукатурки отдельно.</p>
     */
    private static final float STONE_RELIEF = 0.055f;
    private static final float FLOOR_RELIEF = 0.12f;
    private static final float PLASTER_RELIEF = 0.10f;
    private static final float WOOD_RELIEF = 0.035f;
    private static final float METAL_RELIEF = 0.02f;
    /** Шаг UV самой штукатурки: у гладкой поверхности нет физической единицы. */
    static final float PLASTER_UV_PER_UNIT = 0.55f;
    /**
     * Шаг UV маски облупившейся штукатурки. Период 11 мировых единиц (3,3 м):
     * сколы крупные и читаемые, а повтор карты на стене не бросается в глаза.
     */
    static final float DAMAGE_UV_PER_UNIT = 0.09f;
    /**
     * Порог маски штукатурки: тайл облупившейся поверхности открывает кирпич
     * примерно на четверть площади, чтобы штукатурка оставалась основным
     * покрытием. Ниже по стене порог плавно растёт — у пола она обсыпается чаще.
     */
    static final float DAMAGE_THRESHOLD = 0.39f;

    private static final String VERTEX_3D = """
            #version 330 core
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;
            layout(location = 2) in vec2 aUv;
            layout(location = 3) in ivec4 aBoneIds;
            layout(location = 4) in vec4 aWeights;

            uniform mat4 uProj;
            uniform mat4 uView;
            uniform mat4 uModel;
            uniform mat4 uLightVP;
            uniform float uSkinned;
            uniform mat4 uBones[48];

            out vec3 vWorld;
            out vec3 vNormal;
            out vec2 vUv;
            out vec4 vLightClip;

            void main() {
                mat4 skin = mat4(1.0);
                if (uSkinned > 0.5) {
                    skin = uBones[int(aBoneIds.x)] * aWeights.x
                         + uBones[int(aBoneIds.y)] * aWeights.y
                         + uBones[int(aBoneIds.z)] * aWeights.z
                         + uBones[int(aBoneIds.w)] * aWeights.w;
                }
                vec4 world = uModel * skin * vec4(aPos, 1.0);
                vWorld = world.xyz;
                mat3 normalMatrix = transpose(inverse(mat3(uModel) * mat3(skin)));
                vNormal = normalize(normalMatrix * aNormal);
                vUv = aUv;
                vLightClip = uLightVP * world;
                gl_Position = uProj * uView * world;
            }
            """;

    private static final String FRAGMENT_3D = """
            #version 330 core
            in vec3 vWorld;
            in vec3 vNormal;
            in vec2 vUv;
            in vec4 vLightClip;

            uniform vec3 uColor;
            uniform float uEmissive;
            uniform float uTexScale;
            uniform float uRoughness;
            uniform float uMetallic;
            uniform float uParallax;
            uniform float uUseUv;
            uniform float uHasNormal;
            uniform float uHasRough;
            uniform float uHasHeight;
            uniform float uHasEnv;
            uniform float uEnvMip;
            uniform float uComposite;
            uniform float uPlasterScale;
            uniform float uDamageScale;
            uniform float uDamageThreshold;
            uniform sampler2D uAlbedo;
            uniform sampler2D uNormalMap;
            uniform sampler2D uRoughMap;
            uniform sampler2D uHeightMap;
            uniform sampler2D uAoMap;
            uniform sampler2D uBrickAlbedo;
            uniform sampler2D uBrickNormalMap;
            uniform sampler2D uBrickRoughMap;
            uniform sampler2D uBrickHeightMap;
            uniform sampler2D uDamageMap;
            uniform sampler2D uEnvMap;
            uniform sampler2D uShadowMap;
            uniform vec2 uShadowTexel;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uAmbient;
            uniform vec3 uCameraPos;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uPointPos[16];
            uniform vec3 uPointColor[16];
            uniform float uPointRadius[16];
            uniform sampler2D uPointShadowMap;
            uniform mat4 uPointShadowFaceVP[6];
            uniform int uPointShadowSlot[16];
            uniform float uPointShadowTexel;

            out vec4 outColor;

            const float PI = 3.14159265;
            /** Атлас точечных теней: 8×8 граней по 256² пикселя. */
            const float POINT_SHADOW_ATLAS = 8.0;

            const int PARALLAX_STEPS = 6;
            const int PARALLAX_REFINE = 3;
            const float PARALLAX_MIN_NORMAL = 0.20;
            /** Полный размах composite-высоты: кирпич 0…1 плюс слой 0,55. */
            const float PLASTER_HEIGHT = 1.55;

            /**
             * Смещение на единицу высоты рельефа: UV уходит в сторону
             * смотрящего, потому что height-карта светлая там, где поверхность
             * выступает к камере. Знак здесь принципиален: с обратным знаком
             * выпуклые камни и кирпичи читаются как впадины, и кажется, будто
             * камера смотрит с противоположной стороны.
             */
            vec2 parallaxDirection(vec2 viewTangent, float viewNormal) {
                return viewTangent
                        * (uParallax / max(abs(viewNormal), PARALLAX_MIN_NORMAL));
            }

            /**
             * Parallax occlusion: луч идёт от вершины рельефа к основанию и
             * останавливается на первом пересечении с height-картой. Один шаг
             * offset-parallax не даёт перекрытия, поэтому на косых ракурсах
             * текстура «плывёт» целым рисунком вместо того, чтобы показывать
             * боковые грани камней.
             */
            vec2 parallaxUv(vec2 uv, vec2 viewTangent, float viewNormal,
                            float uvScale) {
                if (uHasHeight < 0.5 || uParallax <= 0.0) {
                    return uv;
                }
                vec2 shift = parallaxDirection(viewTangent, viewNormal) * uvScale;
                float layer = 1.0;
                float stepSize = 1.0 / float(PARALLAX_STEPS);
                vec2 pos = uv + shift;
                for (int i = 0; i < PARALLAX_STEPS; i++) {
                    if (texture(uHeightMap, pos).r >= layer) {
                        // Между предыдущим слоем (луч ещё над поверхностью) и
                        // текущим (уже под ней) уточняем точку пересечения.
                        float above = layer + stepSize;
                        vec2 abovePos = pos + shift * stepSize;
                        for (int r = 0; r < PARALLAX_REFINE; r++) {
                            float middle = (above + layer) * 0.5;
                            vec2 middlePos = (abovePos + pos) * 0.5;
                            if (texture(uHeightMap, middlePos).r >= middle) {
                                layer = middle;
                                pos = middlePos;
                            } else {
                                above = middle;
                                abovePos = middlePos;
                            }
                        }
                        return pos;
                    }
                    pos -= shift * stepSize;
                    layer -= stepSize;
                }
                return uv;
            }

            float roughnessAt(vec2 uv) {
                return uHasRough > 0.5 ? texture(uRoughMap, uv).r : uRoughness;
            }

            vec3 normalAt(vec2 uv) {
                return texture(uNormalMap, uv).xyz * 2.0 - 1.0;
            }

            /**
             * Маска облупившейся штукатурки: R — поле покрытия, G/B —
             * касательная норма кромки скола (посчитана при генерации карты).
             * У пола порог чуть ниже, поэтому штукатурка обсыпается чаще.
             */
            vec3 damageAt(vec2 damageUv) {
                return texture(uDamageMap, damageUv).rgb;
            }

            float plasterCoverage(float field) {
                float threshold = uDamageThreshold
                        + (1.0 - smoothstep(-1.7, 2.5, vWorld.y)) * 0.025;
                return smoothstep(threshold - 0.012, threshold + 0.012, field);
            }

            struct Composite {
                vec3 albedo;
                float rough;
                vec3 normal;
                float ao;
                float edge;
            };

            /**
             * Один трипланарный слой: кирпич под штукатуркой и её обломы.
             * Слои лежат в разных UV-масштабах (кладка, штукатурка, маска
             * сколов), поэтому смещение задаётся в мировых единицах и лишь
             * затем переводится в UV каждого слоя — иначе кирпич уезжает
             * относительно штукатурки и кромка скола рассыпается.
             */
            Composite compositeSample(vec2 brickUv, vec2 plasterUv, vec2 damageUv,
                                      vec2 viewTangent, float viewNormal,
                                      float brickScale) {
                vec2 shift = parallaxDirection(viewTangent, viewNormal);
                // Штукатурка лежит слоем поверх кладки: 0.55 — её толщина в
                // единицах height-карты, поэтому облом читается как рельеф.
                float cover = plasterCoverage(damageAt(damageUv).r);
                float layer = 0.0;
                vec2 brickPos = brickUv;
                vec2 plasterPos = plasterUv;
                if (uHasHeight > 0.5 && uParallax > 0.0) {
                    vec2 brickShift = shift * brickScale;
                    vec2 plasterShift = shift * uPlasterScale;
                    float stepSize = 1.0 / float(PARALLAX_STEPS);
                    layer = 1.0;
                    brickPos = brickUv + brickShift;
                    plasterPos = plasterUv + plasterShift;
                    bool hit = false;
                    for (int i = 0; i < PARALLAX_STEPS; i++) {
                        float height = mix(
                                texture(uBrickHeightMap, brickPos).r,
                                texture(uHeightMap, plasterPos).r + 0.55,
                                cover) / PLASTER_HEIGHT;
                        if (height >= layer) {
                            hit = true;
                            break;
                        }
                        brickPos -= brickShift * stepSize;
                        plasterPos -= plasterShift * stepSize;
                        layer -= stepSize;
                    }
                    if (hit) {
                        float above = layer + stepSize;
                        vec2 aboveBrick = brickPos + brickShift * stepSize;
                        vec2 abovePlaster = plasterPos + plasterShift * stepSize;
                        for (int r = 0; r < PARALLAX_REFINE; r++) {
                            float middle = (above + layer) * 0.5;
                            vec2 middleBrick = (aboveBrick + brickPos) * 0.5;
                            vec2 middlePlaster = (abovePlaster + plasterPos) * 0.5;
                            float height = mix(
                                    texture(uBrickHeightMap, middleBrick).r,
                                    texture(uHeightMap, middlePlaster).r + 0.55,
                                    cover) / PLASTER_HEIGHT;
                            if (height >= middle) {
                                layer = middle;
                                brickPos = middleBrick;
                                plasterPos = middlePlaster;
                            } else {
                                above = middle;
                                aboveBrick = middleBrick;
                                abovePlaster = middlePlaster;
                            }
                        }
                    } else {
                        layer = 0.0;
                        brickPos = brickUv;
                        plasterPos = plasterUv;
                    }
                }
                // Маску сколов сдвигаем на ту же глубину, что и слои: кромка
                // облома должна открывать кирпич там, где его реально видно.
                vec3 damage = damageAt(damageUv + shift * uDamageScale * layer);
                cover = plasterCoverage(damage.r);

                Composite result;
                result.albedo = mix(texture(uBrickAlbedo, brickPos).rgb,
                        texture(uAlbedo, plasterPos).rgb, cover);
                result.rough = mix(texture(uBrickRoughMap, brickPos).r,
                        texture(uRoughMap, plasterPos).r, cover);
                vec3 brickNormal = texture(uBrickNormalMap, brickPos).xyz * 2.0 - 1.0;
                vec3 plasterNormal = texture(uNormalMap, plasterPos).xyz * 2.0 - 1.0;
                result.normal = mix(brickNormal, plasterNormal, cover);
                result.ao = mix(1.0, texture(uAoMap, plasterPos).r, cover);
                // Кромка скола: тёмная полоса и фаска нормали, иначе облом
                // штукатурки выглядит наклейкой, а не отбитым слоем.
                result.edge = 1.0 - abs(cover * 2.0 - 1.0);
                vec2 bevel = (damage.gb - 0.5) * 2.0;
                float bevelZ = sqrt(max(1.0 - dot(bevel, bevel), 0.0));
                result.normal = normalize(mix(result.normal, vec3(bevel, bevelZ),
                        result.edge * 0.75));
                result.albedo *= 1.0 - 0.38 * result.edge;
                result.rough = clamp(result.rough + 0.25 * result.edge, 0.04, 1.0);
                return result;
            }

            /** Один слой PBR-материала без штукатурки. */
            Composite simpleSample(vec2 uv, vec2 viewTangent, float viewNormal,
                                   float uvScale) {
                vec2 pos = parallaxUv(uv, viewTangent, viewNormal, uvScale);
                Composite result;
                result.albedo = texture(uAlbedo, pos).rgb;
                result.rough = roughnessAt(pos);
                result.normal = normalAt(pos);
                result.ao = 1.0;
                result.edge = 0.0;
                return result;
            }

            /**
             * Трипланарная выборка. Нулевые оси пропускаются: у стен и пола
             * вес одной проекции равен единице, и шагать height-карту трижды
             * незачем — это главный расход параллакса.
             */
            Composite sampleSurface(vec2 uv, vec2 plasterUv, vec2 damageUv,
                                    vec2 viewTangent, float viewNormal,
                                    float uvScale, float weight) {
                if (weight <= 0.002) {
                    return Composite(vec3(0.0), 0.0, vec3(0.0), 0.0, 0.0);
                }
                if (uComposite > 0.5) {
                    return compositeSample(uv, plasterUv, damageUv, viewTangent,
                            viewNormal, uvScale);
                }
                return simpleSample(uv, viewTangent, viewNormal, uvScale);
            }

            float distributionGgx(float noH, float alpha) {
                float a2 = alpha * alpha;
                float d = noH * noH * (a2 - 1.0) + 1.0;
                return a2 / (PI * d * d + 1e-5);
            }

            float geometrySmith(float noV, float noL, float alpha) {
                float k = (alpha + 1.0) * (alpha + 1.0) / 8.0;
                float gv = noV / (noV * (1.0 - k) + k);
                float gl = noL / (noL * (1.0 - k) + k);
                return gv * gl;
            }

            vec3 fresnelSchlick(float cosTheta, vec3 f0) {
                return f0 + (1.0 - f0) * pow(1.0 - cosTheta, 5.0);
            }

            vec3 fresnelRough(float cosTheta, vec3 f0, float rough) {
                return f0 + (max(vec3(1.0 - rough), f0) - f0)
                        * pow(1.0 - cosTheta, 5.0);
            }

            vec3 brdf(vec3 n, vec3 v, vec3 l, vec3 albedo, float rough,
                      float metallic, vec3 f0) {
                vec3 h = normalize(v + l);
                float noL = max(dot(n, l), 0.0);
                float noV = max(dot(n, v), 1e-4);
                float noH = max(dot(n, h), 0.0);
                float voH = max(dot(v, h), 0.0);
                float alpha = max(rough * rough, 0.02);
                vec3 f = fresnelSchlick(voH, f0);
                float d = distributionGgx(noH, alpha);
                float g = geometrySmith(noV, noL, alpha);
                vec3 specular = d * g * f / (4.0 * noV * noL + 1e-4);
                vec3 diffuse = (1.0 - f) * (1.0 - metallic) * albedo / PI;
                return (diffuse + specular) * noL;
            }

            vec2 envUv(vec3 direction) {
                return vec2(atan(direction.z, direction.x) / (2.0 * PI) + 0.5,
                        acos(clamp(direction.y, -1.0, 1.0)) / PI);
            }

            float shadowAt(vec3 normal) {
                vec3 proj = vLightClip.xyz / vLightClip.w;
                proj = proj * 0.5 + 0.5;
                if (proj.z > 1.0 || proj.x < 0.0 || proj.x > 1.0
                        || proj.y < 0.0 || proj.y > 1.0) {
                    return 1.0;
                }
                vec2 uv = proj.xy + normal.xz * 0.0018;
                float bias = 0.0022;
                float sum = 0.0;
                for (int x = -1; x <= 1; x++) {
                    for (int y = -1; y <= 1; y++) {
                        float depth = texture(uShadowMap,
                                uv + vec2(x, y) * uShadowTexel).r;
                        sum += proj.z - bias > depth ? 0.0 : 1.0;
                    }
                }
                return sum / 9.0;
            }

            vec3 aces(vec3 value) {
                return clamp((value * (2.51 * value + 0.03))
                        / (value * (2.43 * value + 0.59) + 0.14), 0.0, 1.0);
            }

            /**
             * Видимость точки в карте теней точечного источника. Карта — куб из
             * шести граней: грань выбирается по главной оси направления от огня,
             * а глубина сравнивается с той же перспективой 90°, что строила грань.
             * Смещение по нормали убирает самозатенение поверхности.
             */
            float pointShadowAt(int slot, vec3 world, vec3 normal, vec3 lightPos) {
                vec3 offset = world + normal * 0.10 - lightPos;
                vec3 axis = abs(offset);
                int face;
                if (axis.x >= axis.y && axis.x >= axis.z) {
                    face = offset.x > 0.0 ? 0 : 1;
                } else if (axis.y >= axis.z) {
                    face = offset.y > 0.0 ? 2 : 3;
                } else {
                    face = offset.z > 0.0 ? 4 : 5;
                }
                // Матрица грани выбирается цепочкой if: индекс массива матриц
                // не обязан быть константным, но так шейдер собирается на всех
                // драйверах GL 3.3 одинаково.
                mat4 faceVp = uPointShadowFaceVP[0];
                if (face == 1) {
                    faceVp = uPointShadowFaceVP[1];
                } else if (face == 2) {
                    faceVp = uPointShadowFaceVP[2];
                } else if (face == 3) {
                    faceVp = uPointShadowFaceVP[3];
                } else if (face == 4) {
                    faceVp = uPointShadowFaceVP[4];
                } else if (face == 5) {
                    faceVp = uPointShadowFaceVP[5];
                }
                vec4 clip = faceVp * vec4(offset, 1.0);
                vec3 proj = clip.xyz / clip.w;
                // Грань уже выбрана по главной оси, поэтому |x|,|y| > 1 здесь —
                // только погрешность у самой кромки. Строгий порог 1.0 оставлял
                // на стыке граней тонкую освещённую полосу.
                if (proj.z > 1.0 || proj.z < -1.0
                        || abs(proj.x) > 1.01 || abs(proj.y) > 1.01) {
                    return 1.0;
                }
                int tile = slot * 6 + face;
                vec2 tileOrigin = vec2(float(tile % 8), float(tile / 8))
                        / POINT_SHADOW_ATLAS;
                float tileStep = 1.0 / POINT_SHADOW_ATLAS;
                // 3×3 выборка держится внутри своей плитки: за кромкой в атласе
                // лежит другая грань куба, и её глубина к этому лучу не
                // относится. Именно эти заграничные отсчёты рисовали золотые
                // линии шва — и квадрат, и лучи из его углов.
                float inset = 1.5 * uPointShadowTexel / tileStep;
                vec2 faceUv = proj.xy * 0.5 + 0.5;
                vec2 uv = tileOrigin + clamp(faceUv, vec2(inset), vec2(1.0 - inset))
                        * tileStep;
                float depth = proj.z * 0.5 + 0.5;
                // Смещение в единицах глубины: у перспективной карты на дальнем
                // конце луча один пиксель глубины — это уже пара метров, поэтому
                // запас мал. Самозатенение снимает сдвиг по нормали выше.
                float bias = 0.0012;
                float lit = 0.0;
                for (int x = -1; x <= 1; x++) {
                    for (int y = -1; y <= 1; y++) {
                        float stored = texture(uPointShadowMap,
                                uv + vec2(x, y) * uPointShadowTexel).r;
                        lit += depth - bias > stored ? 0.0 : 1.0;
                    }
                }
                return lit / 9.0;
            }

            void main() {
                vec3 baseNormal = normalize(vNormal);
                vec3 viewDir = normalize(uCameraPos - vWorld);
                vec3 albedo;
                vec3 normal;
                float rough;
                float ao = 1.0;

                if (uUseUv > 0.5) {
                    albedo = texture(uAlbedo, vUv).rgb * uColor;
                    rough = roughnessAt(vUv);
                    normal = baseNormal;
                } else if (uTexScale > 0.0) {
                    vec3 weight = pow(abs(baseNormal), vec3(4.0));
                    weight /= max(weight.x + weight.y + weight.z, 1e-4);
                    float scale = uTexScale;

                    Composite sx = sampleSurface(
                            vWorld.zy * scale, vWorld.zy * uPlasterScale,
                            vWorld.zy * uDamageScale,
                            vec2(viewDir.z, viewDir.y), viewDir.x, scale,
                            weight.x);
                    Composite sy = sampleSurface(
                            vWorld.xz * scale, vWorld.xz * uPlasterScale,
                            vWorld.xz * uDamageScale,
                            vec2(viewDir.x, viewDir.z), viewDir.y, scale,
                            weight.y);
                    Composite sz = sampleSurface(
                            vWorld.xy * scale, vWorld.xy * uPlasterScale,
                            vWorld.xy * uDamageScale,
                            vec2(viewDir.x, viewDir.y), viewDir.z, scale,
                            weight.z);

                    albedo = (sx.albedo * weight.x + sy.albedo * weight.y
                            + sz.albedo * weight.z) * uColor;
                    rough = sx.rough * weight.x + sy.rough * weight.y
                            + sz.rough * weight.z;
                    ao = sx.ao * weight.x + sy.ao * weight.y + sz.ao * weight.z;

                    vec3 nx = vec3(sx.normal.z * sign(baseNormal.x),
                            sx.normal.y, sx.normal.x);
                    vec3 ny = vec3(sy.normal.x, sy.normal.z * sign(baseNormal.y),
                            sy.normal.y);
                    vec3 nz = vec3(sz.normal.x, sz.normal.y,
                            sz.normal.z * sign(baseNormal.z));
                    vec3 detail = nx * weight.x + ny * weight.y + nz * weight.z;
                    normal = uHasNormal > 0.5
                            ? normalize(mix(baseNormal, detail, 0.85))
                            : baseNormal;
                } else {
                    albedo = uColor;
                    normal = baseNormal;
                    rough = uRoughness;
                }

                rough = clamp(rough, 0.04, 1.0);
                float metallic = clamp(uMetallic, 0.0, 1.0);
                vec3 f0 = mix(vec3(0.04), albedo, metallic);
                float noV = max(dot(normal, viewDir), 1e-4);
                vec3 color = vec3(0.0);

                vec3 sun = normalize(-uSunDir);
                float sunNoL = max(dot(normal, sun), 0.0);
                if (sunNoL > 0.0) {
                    float shadow = shadowAt(normal);
                    color += brdf(normal, viewDir, sun, albedo, rough, metallic, f0)
                            * uSunColor * shadow;
                }

                for (int i = 0; i < 16; i++) {
                    vec3 delta = uPointPos[i] - vWorld;
                    float distance = length(delta);
                    if (distance < 1e-3 || uPointRadius[i] <= 0.0) {
                        continue;
                    }
                    vec3 direction = delta / distance;
                    float attenuation = clamp(
                            1.0 - distance / max(uPointRadius[i], 0.001), 0.0, 1.0);
                    attenuation *= attenuation;
                    if (uPointShadowSlot[i] >= 0) {
                        attenuation *= pointShadowAt(uPointShadowSlot[i],
                                vWorld, normal, uPointPos[i]);
                    }
                    color += brdf(normal, viewDir, direction, albedo, rough,
                            metallic, f0) * uPointColor[i] * attenuation;
                }

                if (uHasEnv > 0.5) {
                    vec3 reflection = reflect(-viewDir, normal);
                    vec3 irradiance = textureLod(uEnvMap, envUv(normal), uEnvMip).rgb;
                    vec3 reflected = textureLod(uEnvMap, envUv(reflection),
                            rough * uEnvMip).rgb;
                    vec3 f = fresnelRough(noV, f0, rough);
                    color += albedo * irradiance * 0.26 * ao;
                    color += reflected * f * (1.0 - rough * 0.6) * 0.9;
                }
                color += uAmbient * albedo * ao;
                color += uColor * uEmissive;

                float cameraDistance = length(uCameraPos - vWorld);
                float fog = 1.0 - exp(-uFogDensity * uFogDensity
                        * cameraDistance * cameraDistance);
                color = mix(color, uFogColor, clamp(fog, 0.0, 1.0));
                color = aces(color * 1.0);
                color = pow(max(color, vec3(0.0)), vec3(1.0 / 2.2));
                outColor = vec4(color, 1.0);
            }
            """;

    private static final String VERTEX_DEPTH = """
            #version 330 core
            layout(location = 0) in vec3 aPos;
            layout(location = 3) in ivec4 aBoneIds;
            layout(location = 4) in vec4 aWeights;
            uniform mat4 uLightVP;
            uniform mat4 uModel;
            uniform float uSkinned;
            uniform mat4 uBones[48];
            void main() {
                mat4 skin = mat4(1.0);
                if (uSkinned > 0.5) {
                    skin = uBones[int(aBoneIds.x)] * aWeights.x
                         + uBones[int(aBoneIds.y)] * aWeights.y
                         + uBones[int(aBoneIds.z)] * aWeights.z
                         + uBones[int(aBoneIds.w)] * aWeights.w;
                }
                gl_Position = uLightVP * uModel * skin * vec4(aPos, 1.0);
            }
            """;

    private static final String FRAGMENT_DEPTH = """
            #version 330 core
            void main() {
            }
            """;

    private static final String VERTEX_SPRITE = """
            #version 330 core
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec2 aUV;
            layout(location = 2) in vec4 aColor;
            uniform mat4 uProj;
            uniform mat4 uView;
            out vec2 vUV;
            out vec4 vColor;
            void main() {
                vUV = aUV;
                vColor = aColor;
                gl_Position = uProj * uView * vec4(aPos, 1.0);
            }
            """;

    private static final String FRAGMENT_SPRITE = """
            #version 330 core
            in vec2 vUV;
            in vec4 vColor;
            uniform sampler2D uSprite;
            out vec4 outColor;
            void main() {
                vec4 texel = texture(uSprite, vUV);
                outColor = vec4(vColor.rgb * texel.rgb, vColor.a * texel.a);
            }
            """;

    private static final String VERTEX_UI = """
            #version 330 core
            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aUV;
            layout(location = 2) in vec4 aColor;
            uniform mat4 uProj;
            out vec2 vUV;
            out vec4 vColor;
            void main() {
                gl_Position = uProj * vec4(aPos, 0.0, 1.0);
                vUV = aUV;
                vColor = aColor;
            }
            """;

    /**
     * Цвет текстуры нужен художественным поверхностям и значкам; фон UI-квадов
     * остаётся белым, поэтому текст и заливки выглядят как раньше, а плитки
     * кнопок и логотип получают свой рисунок.
     */
    private static final String FRAGMENT_UI = """
            #version 330 core
            in vec2 vUV;
            in vec4 vColor;
            uniform sampler2D uTexture;
            out vec4 outColor;
            void main() {
                vec4 texel = texture(uTexture, vUV);
                outColor = vec4(vColor.rgb * texel.rgb, vColor.a * texel.a);
            }
            """;

    private enum MeshKind {
        CUBE,
        SPHERE,
        CYLINDER,
        DISC
    }

    private static final class DrawCommand {
        private MeshKind kind;
        private final Matrix4f model = new Matrix4f();
        private float red;
        private float green;
        private float blue;
        private float emissive;
        private Material material = Material.NONE;
        private boolean castsShadow = true;
    }

    private static final class SpriteCommand {
        private float x;
        private float y;
        private float z;
        private float width;
        private float height;
        private float red;
        private float green;
        private float blue;
        private float alpha;
        private Sprite sprite;
        /** Как ориентирован квад: к камере, в плоскости XY или на столе. */
        private SpritePlane plane = SpritePlane.BILLBOARD;
    }

    /** Ориентация спрайтового квада. */
    private enum SpritePlane {
        /** Билборд разворачивается к камере. */
        BILLBOARD,
        /** Плоскость XY, нормаль по Z: логотип на знамени. */
        FLAT,
        /** Плоскость XZ, нормаль вверх: тень на столе. */
        GROUND
    }

    private static final class ModelCommand {
        private String id;
        private final Matrix4f model = new Matrix4f();
    }

    private static final class AnimatedCommand {
        private String id;
        private String clip;
        private double time;
        private String blendClip;
        private double blendTime;
        private float blend;
        private String turnBone;
        private float turnYaw;
        private float turnPitch;
        private final Matrix4f model = new Matrix4f();
    }

    private final DesktopWindow window;
    private final FontAtlas font;
    private final UiStyle uiStyle;
    private final Branding branding;
    private final Textures textures;
    private final int program3d;
    private final int programDepth;
    private final int programSprite;
    private final int programUi;
    private final Map<String, Integer> uniforms3d = new HashMap<>();
    private final Map<String, Integer> uniformsDepth = new HashMap<>();
    private final Map<String, Integer> uniformsSprite = new HashMap<>();
    private final Map<String, Integer> uniformsUi = new HashMap<>();

    private final Mesh cube;
    private final Mesh sphere;
    private final Mesh cylinder;
    private final Mesh disc;
    private final int shadowFbo;
    private final int shadowTexture;
    private final int pointShadowFbo;
    private final int pointShadowTexture;

    private final int spriteVao;
    private final int spriteVbo;
    private final FloatBuffer spriteBuffer =
            BufferUtils.createFloatBuffer(MAX_SPRITE_QUADS * 6 * 9);

    private final int uiVao;
    private final int uiVbo;
    private final FloatBuffer uiBuffer = BufferUtils.createFloatBuffer(MAX_UI_VERTICES * 8);
    private final FloatBuffer matrixBuffer = BufferUtils.createFloatBuffer(16);

    private final List<DrawCommand> commands = new ArrayList<>();
    private final List<SpriteCommand> sprites = new ArrayList<>();
    private final List<ModelCommand> modelCommands = new ArrayList<>();
    private final List<AnimatedCommand> animatedCommands = new ArrayList<>();
    private final Map<String, ModelMesh> models = new HashMap<>();
    private final Map<String, SkinnedModel> animatedModels = new HashMap<>();
    private int commandCount;
    private int spriteCount;
    private int modelCount;
    private int animatedCount;

    private final Matrix4f projection = new Matrix4f();
    /** Радиальный градиент для 2D-огня: ореолы очка, искры и подсветка надписи. */
    private int glowTexture;
    /** Белый силуэт пламени для языков огня вокруг надписи и очка. */
    private int flameTexture;
    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f model = new Matrix4f();
    private final Matrix4f uiProjection = new Matrix4f();
    private final Matrix4f lightView = new Matrix4f();
    private final Matrix4f lightProjection = new Matrix4f();
    private final Matrix4f lightVp = new Matrix4f();
    private final Vector3f cameraPosition = new Vector3f();
    private final Vector3f cameraTarget = new Vector3f();
    private final Vector3f sunDirection = new Vector3f();
    private final Vector3f shadowCenter = new Vector3f();
    private final Vector3f shadowEye = new Vector3f();
    private final Vector3f shadowUp = new Vector3f();
    private final Vector3f billboardForward = new Vector3f();
    private final Vector3f billboardRight = new Vector3f();
    private final Vector3f billboardUp = new Vector3f();

    /** Кубические карты точечных источников: грани, матрицы граней и плитки атласа. */
    private final Matrix4f pointShadowProjection = new Matrix4f();
    private final Matrix4f[] pointShadowFaceView = new Matrix4f[POINT_SHADOW_FACES];
    private final Matrix4f[] pointShadowFaceVp = new Matrix4f[POINT_SHADOW_FACES];
    private final Matrix4f[] pointShadowVp =
            new Matrix4f[POINT_SHADOW_SLOTS * POINT_SHADOW_FACES];
    private final int[] pointShadowSlotOfLight = new int[Lighting.MAX_POINT_LIGHTS];
    private final Vector3f[] pointShadowOrigins = new Vector3f[POINT_SHADOW_SLOTS];
    private final IntBuffer pointShadowSlotBuffer =
            BufferUtils.createIntBuffer(Lighting.MAX_POINT_LIGHTS);
    private final int[] pointShadowFaceVpLocations = new int[POINT_SHADOW_FACES];
    private int pointShadowSlotCount;

    private Lighting lighting = new Lighting();
    private int width = 1;
    private int height = 1;
    private float uiScale = 1f;
    private float dpScale = 1f;
    private int uiVertexCount;
    private boolean uiPassActive;
    private boolean sceneFlushed;
    private boolean parallaxEnabled = true;

    public GlRenderer(DesktopWindow window) {
        this.window = window;
        this.font = new FontAtlas();
        this.uiStyle = new UiStyle();
        this.branding = new Branding();
        this.textures = new Textures();
        this.program3d = compile(VERTEX_3D, FRAGMENT_3D);
        this.programDepth = compile(VERTEX_DEPTH, FRAGMENT_DEPTH);
        this.programSprite = compile(VERTEX_SPRITE, FRAGMENT_SPRITE);
        this.programUi = compile(VERTEX_UI, FRAGMENT_UI);
        cacheUniforms(program3d, uniforms3d, "uProj", "uView", "uModel", "uLightVP",
                "uColor", "uEmissive", "uTexScale", "uRoughness", "uMetallic",
                "uParallax", "uUseUv", "uHasNormal", "uHasRough", "uHasHeight",
                "uHasEnv", "uEnvMip", "uComposite", "uPlasterScale", "uDamageScale",
                "uDamageThreshold", "uAlbedo", "uNormalMap", "uRoughMap",
                "uHeightMap", "uAoMap", "uBrickAlbedo", "uBrickNormalMap",
                "uBrickRoughMap", "uBrickHeightMap", "uDamageMap",
                "uEnvMap", "uShadowMap", "uShadowTexel", "uSunDir",
                "uSunColor", "uAmbient", "uCameraPos", "uFogColor", "uFogDensity",
                "uPointPos", "uPointColor", "uPointRadius", "uSkinned", "uBones[0]",
                "uPointShadowMap", "uPointShadowFaceVP[0]",
                "uPointShadowSlot[0]", "uPointShadowTexel");
        cacheUniforms(programDepth, uniformsDepth, "uLightVP", "uModel",
                "uSkinned", "uBones[0]");
        for (int face = 0; face < POINT_SHADOW_FACES; face++) {
            pointShadowFaceVpLocations[face] = GL20.glGetUniformLocation(
                    program3d, "uPointShadowFaceVP[" + face + "]");
        }
        cacheUniforms(programSprite, uniformsSprite, "uProj", "uView", "uSprite");
        cacheUniforms(programUi, uniformsUi, "uProj", "uTexture");

        this.cube = new Mesh(Meshes.cube());
        this.sphere = new Mesh(Meshes.sphere(18, 28));
        this.cylinder = new Mesh(Meshes.cylinder(28));
        this.disc = new Mesh(Meshes.disc(32));

        this.shadowTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, shadowTexture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24,
                SHADOW_SIZE, SHADOW_SIZE, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT,
                (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

        this.shadowFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, shadowFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                GL11.GL_TEXTURE_2D, shadowTexture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Не удалось создать карту теней: " + status);
        }

        // Кубические карты точечных источников: шесть граней на источник в
        // одном атласе глубины. Ориентации граней — стандартные для cubemap,
        // поэтому грань выбирается по главной оси, а матрица грани проверяет
        // глубину: точки позади огня в неё не попадают и остаются освещёнными.
        int[][] faceDirections = {
                {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
        };
        int[][] faceUps = {
                {0, -1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}, {0, -1, 0}
        };
        for (int face = 0; face < POINT_SHADOW_FACES; face++) {
            pointShadowFaceView[face] = new Matrix4f().lookAt(0f, 0f, 0f,
                    faceDirections[face][0], faceDirections[face][1],
                    faceDirections[face][2],
                    faceUps[face][0], faceUps[face][1], faceUps[face][2]);
            pointShadowFaceVp[face] = new Matrix4f();
        }
        pointShadowProjection.identity().perspective(
                (float) Math.toRadians(90d), 1f, POINT_SHADOW_NEAR, POINT_SHADOW_FAR);
        for (int face = 0; face < POINT_SHADOW_FACES; face++) {
            pointShadowFaceVp[face].identity().set(pointShadowProjection)
                    .mul(pointShadowFaceView[face]);
        }
        for (int slot = 0; slot < POINT_SHADOW_SLOTS; slot++) {
            pointShadowOrigins[slot] = new Vector3f();
        }
        for (int index = 0; index < POINT_SHADOW_SLOTS * POINT_SHADOW_FACES; index++) {
            pointShadowVp[index] = new Matrix4f();
        }
        java.util.Arrays.fill(pointShadowSlotOfLight, -1);

        this.pointShadowTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, pointShadowTexture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24,
                SHADOW_SIZE, SHADOW_SIZE, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT,
                (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);

        this.pointShadowFbo = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, pointShadowFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT,
                GL11.GL_TEXTURE_2D, pointShadowTexture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        int pointStatus = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        if (pointStatus != GL30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException(
                    "Не удалось создать карты теней огней: " + pointStatus);
        }

        this.spriteVao = GL30.glGenVertexArrays();
        this.spriteVbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(spriteVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, spriteVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER,
                (long) MAX_SPRITE_QUADS * 6L * 9L * 4L, GL15.GL_DYNAMIC_DRAW);
        int spriteStride = 9 * 4;
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, spriteStride, 0L);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, spriteStride, 3L * 4L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, spriteStride, 5L * 4L);
        GL20.glEnableVertexAttribArray(2);
        GL30.glBindVertexArray(0);

        this.uiVao = GL30.glGenVertexArrays();
        this.uiVbo = GL15.glGenBuffers();
        GL30.glBindVertexArray(uiVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, uiVbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) MAX_UI_VERTICES * 8L * 4L,
                GL15.GL_DYNAMIC_DRAW);
        int stride = 8 * 4;
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, stride, 0L);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, stride, 2L * 4L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, stride, 4L * 4L);
        GL20.glEnableVertexAttribArray(2);
        GL30.glBindVertexArray(0);
        this.glowTexture = createGlowTexture();
        this.flameTexture = createFlameTexture();
    }

    /** Мягкий белый радиальный градиент 64×64 для 2D-ореолов огня. */
    private static int createGlowTexture() {
        int size = 64;
        ByteBuffer pixels = BufferUtils.createByteBuffer(size * size * 4);
        for (int y = 0; y < size; y++) {
            double v = (y + 0.5d) / size - 0.5d;
            for (int x = 0; x < size; x++) {
                double u = (x + 0.5d) / size - 0.5d;
                double distance = Math.sqrt(u * u + v * v) * 2d;
                double alpha = Math.exp(-distance * distance * 4.5d);
                alpha *= Math.max(0d, Math.min(1d, (1d - distance) * 8d));
                pixels.put((byte) 255).put((byte) 255).put((byte) 255)
                        .put((byte) Math.round(alpha * 255d));
            }
        }
        pixels.flip();
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, size, size, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        return texture;
    }

    /**
     * Белый силуэт языка пламени (верх — острие, низ — широкое основание).
     * Цвет задаёт вершина при отрисовке, поэтому один силуэт даёт и оранжевое
     * пламя, и жёлтую середину.
     */
    private static int createFlameTexture() {
        int width = 64;
        int height = 96;
        ByteBuffer pixels = BufferUtils.createByteBuffer(width * height * 4);
        for (int y = 0; y < height; y++) {
            double fromBottom = 1d - (y + 0.5d) / height;
            for (int x = 0; x < width; x++) {
                double nx = (x + 0.5d) / width * 2d - 1d;
                double bodyWidth = 0.20d + 0.66d * Math.pow(fromBottom, 0.75d);
                double center = 0.05d * Math.sin(fromBottom * 9d + 1.3d)
                        + 0.03d * Math.sin(fromBottom * 17d + 4.2d);
                double dx = (nx - center) / bodyWidth;
                double body = Math.exp(-dx * dx * 2.4d - fromBottom * 1.1d);
                double tongue = Math.exp(-Math.pow((nx - 0.12d
                        * Math.sin(fromBottom * 7d)) / (bodyWidth * 0.45d), 2d) * 5d)
                        * Math.pow(fromBottom, 1.4d);
                double alpha = Math.max(0d, Math.min(1d, body * 1.15d + tongue * 0.55d));
                pixels.put((byte) 255).put((byte) 255).put((byte) 255)
                        .put((byte) Math.round(alpha * 255d));
            }
        }
        pixels.flip();
        int texture = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER,
                GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER,
                GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T,
                GL12.GL_CLAMP_TO_EDGE);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        return texture;
    }

    /** Обновляет размеры и dp-масштаб до обновления экранов (до beginFrame). */
    public void refreshViewport() {
        width = Math.max(1, window.framebufferWidth());
        height = Math.max(1, window.framebufferHeight());
        updateMetrics();
    }

    @Override
    public void beginFrame() {
        width = Math.max(1, window.framebufferWidth());
        height = Math.max(1, window.framebufferHeight());
        updateMetrics();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glViewport(0, 0, width, height);
        GL11.glClearColor(0.035f, 0.030f, 0.034f, 1f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        uiBuffer.clear();
        uiVertexCount = 0;
        spriteBuffer.clear();
        commandCount = 0;
        spriteCount = 0;
        modelCount = 0;
        animatedCount = 0;
        uiPassActive = false;
        sceneFlushed = false;
    }

    @Override
    public void setUiScale(float scale) {
        this.uiScale = Math.max(0.8f, Math.min(1.4f, scale));
        updateMetrics();
    }

    @Override
    public void setParallaxEnabled(boolean enabled) {
        this.parallaxEnabled = enabled;
    }

    private void updateMetrics() {
        float base = Math.min(width / 1600f, height / 900f);
        dpScale = Math.max(0.4f, base * uiScale);
    }

    @Override
    public void setCamera(Camera camera) {
        cameraPosition.set(camera.position());
        cameraTarget.set(camera.target());
        camera.view(viewMatrix);
        camera.projection(width / (float) height, projection);
    }

    @Override
    public void setLighting(Lighting lighting) {
        this.lighting = lighting;
    }

    @Override
    public void drawBox(float cx, float cy, float cz,
                        float halfX, float halfY, float halfZ,
                        float red, float green, float blue, float emissive) {
        drawBox(cx, cy, cz, halfX, halfY, halfZ, red, green, blue, emissive,
                Material.NONE, true);
    }

    @Override
    public void drawBox(float cx, float cy, float cz,
                        float halfX, float halfY, float halfZ,
                        float red, float green, float blue, float emissive,
                        Material material, boolean castsShadow) {
        drawBox(cx, cy, cz, halfX, halfY, halfZ, red, green, blue, emissive,
                material, castsShadow, 0f);
    }

    @Override
    public void drawBox(float cx, float cy, float cz,
                        float halfX, float halfY, float halfZ,
                        float red, float green, float blue, float emissive,
                        Material material, boolean castsShadow, float rollZ) {
        model.identity().translate(cx, cy, cz).rotateZ(rollZ)
                .scale(halfX, halfY, halfZ);
        addCommand(MeshKind.CUBE, red, green, blue, emissive, material, castsShadow);
    }

    @Override
    public void drawBox(float cx, float cy, float cz,
                        float halfX, float halfY, float halfZ,
                        float red, float green, float blue, float emissive,
                        Material material, boolean castsShadow,
                        float rollZ, float pitchX) {
        // Наклон столешницы: тангаж вокруг X, затем крен вокруг Z — тот же
        // порядок, в каком сцена поворачивает центры её частей.
        model.identity().translate(cx, cy, cz).rotateX(pitchX).rotateZ(rollZ)
                .scale(halfX, halfY, halfZ);
        addCommand(MeshKind.CUBE, red, green, blue, emissive, material, castsShadow);
    }

    @Override
    public void drawSphere(float cx, float cy, float cz, float radius,
                           float red, float green, float blue, float emissive) {
        drawSphere(cx, cy, cz, radius, red, green, blue, emissive, Material.NONE);
    }

    @Override
    public void drawSphere(float cx, float cy, float cz, float radius,
                           float red, float green, float blue, float emissive,
                           Material material) {
        drawSphere(cx, cy, cz, radius, red, green, blue, emissive, material, true);
    }

    @Override
    public void drawSphere(float cx, float cy, float cz, float radius,
                           float red, float green, float blue, float emissive,
                           Material material, boolean castsShadow) {
        model.identity().translate(cx, cy, cz).scale(radius, radius, radius);
        addCommand(MeshKind.SPHERE, red, green, blue, emissive, material, castsShadow);
    }

    @Override
    public void drawCylinder(float cx, float cy, float cz, float radius, float height,
                             float red, float green, float blue, float emissive) {
        drawCylinder(cx, cy, cz, radius, height, red, green, blue, emissive,
                Material.NONE, true);
    }

    @Override
    public void drawCylinder(float cx, float cy, float cz, float radius, float height,
                             float red, float green, float blue, float emissive,
                             Material material, boolean castsShadow) {
        model.identity().translate(cx, cy, cz).scale(radius, height, radius);
        addCommand(MeshKind.CYLINDER, red, green, blue, emissive, material, castsShadow);
    }

    @Override
    public void drawDisc(float cx, float cy, float cz, float radius, float thickness,
                         float red, float green, float blue, float emissive,
                         Material material, boolean castsShadow) {
        drawDisc(cx, cy, cz, radius, thickness, red, green, blue, emissive,
                material, castsShadow, 0f);
    }

    @Override
    public void drawDisc(float cx, float cy, float cz, float radius, float thickness,
                         float red, float green, float blue, float emissive,
                         Material material, boolean castsShadow, float rollZ) {
        model.identity().translate(cx, cy, cz).rotateZ(rollZ)
                .scale(thickness * 0.5f, radius, radius);
        addCommand(MeshKind.DISC, red, green, blue, emissive, material, castsShadow);
    }

    @Override
    public void drawSprite(float cx, float cy, float cz, float width, float height,
                           Sprite sprite, float red, float green, float blue, float alpha) {
        addSprite(cx, cy, cz, width, height, sprite, red, green, blue, alpha,
                SpritePlane.BILLBOARD);
    }

    @Override
    public void drawSpriteFlat(float cx, float cy, float cz, float width, float height,
                               Sprite sprite, float red, float green, float blue,
                               float alpha) {
        addSprite(cx, cy, cz, width, height, sprite, red, green, blue, alpha,
                SpritePlane.FLAT);
    }

    @Override
    public void drawShadow(float cx, float cy, float cz, float width, float depth,
                           float red, float green, float blue, float alpha) {
        addSprite(cx, cy, cz, width, depth, Sprite.SHADOW, red, green, blue, alpha,
                SpritePlane.GROUND);
    }

    private void addSprite(float cx, float cy, float cz, float width, float height,
                           Sprite sprite, float red, float green, float blue,
                           float alpha, SpritePlane plane) {
        if (spriteCount >= MAX_SPRITE_QUADS || alpha <= 0f) {
            return;
        }
        SpriteCommand command = spriteAt(spriteCount++);
        command.x = cx;
        command.y = cy;
        command.z = cz;
        command.width = width;
        command.height = height;
        command.sprite = sprite;
        command.red = red;
        command.green = green;
        command.blue = blue;
        command.alpha = alpha;
        command.plane = plane;
    }

    @Override
    public void drawModel(String id, float x, float y, float z,
                          float yaw, float height) {
        if (model(id) == null) {
            return;
        }
        ModelCommand command = modelCommandAt(modelCount++);
        command.id = id;
        command.model.identity().translate(x, y, z).rotateY(yaw).scale(height);
    }

    @Override
    public boolean hasModel(String id) {
        return model(id) != null;
    }

    private ModelMesh model(String id) {
        if (models.containsKey(id)) {
            return models.get(id);
        }
        ModelMesh mesh = null;
        Path path = Assets.resolve("models", id + ".mesh");
        if (Files.isRegularFile(path)) {
            try {
                mesh = ModelMesh.load(path);
            } catch (IOException ex) {
                mesh = null;
            }
        }
        models.put(id, mesh);
        return mesh;
    }

    @Override
    public void drawAnimatedModel(String id, float x, float y, float z,
                                  float yaw, float height,
                                  String clip, double timeSeconds) {
        drawAnimatedModel(id, x, y, z, yaw, height, clip, timeSeconds,
                null, 0d, 0f);
    }

    @Override
    public void drawAnimatedModel(String id, float x, float y, float z,
                                  float yaw, float height,
                                  String clip, double timeSeconds,
                                  String blendClip, double blendTime,
                                  float blend) {
        queueAnimatedModel(id, x, y, z, yaw, height, clip, timeSeconds,
                blendClip, blendTime, blend, null, 0f, 0f);
    }

    @Override
    public void drawAnimatedModel(String id, float x, float y, float z,
                                  float yaw, float height,
                                  String clip, double timeSeconds,
                                  String turnBone, float turnYaw, float turnPitch) {
        queueAnimatedModel(id, x, y, z, yaw, height, clip, timeSeconds,
                null, 0d, 0f, turnBone, turnYaw, turnPitch);
    }

    private void queueAnimatedModel(String id, float x, float y, float z,
                                    float yaw, float height,
                                    String clip, double timeSeconds,
                                    String blendClip, double blendTime, float blend,
                                    String turnBone, float turnYaw, float turnPitch) {
        SkinnedModel skinned = animatedModel(id);
        if (skinned == null || height <= 0f) {
            return;
        }
        SkinnedModelData data = skinned.data();
        float scale = height / Math.max(1e-4f, data.height());
        AnimatedCommand command = animatedCommandAt(animatedCount++);
        command.id = id;
        command.clip = clip;
        command.time = timeSeconds;
        command.blendClip = blendClip;
        command.blendTime = blendTime;
        command.blend = Math.max(0f, Math.min(1f, blend));
        command.turnBone = turnBone;
        command.turnYaw = turnYaw;
        command.turnPitch = turnPitch;
        // Нормализация как у .mesh: центр по X/Z, пол на Y=0, высота ровно height.
        command.model.identity().translate(x, y, z).rotateY(yaw).scale(scale)
                .translate(-data.centerX(), -data.minY(), -data.centerZ());
    }

    @Override
    public boolean hasAnimatedModel(String id) {
        return animatedModel(id) != null;
    }

    @Override
    public boolean animatedSurfacePoint(String id, float localX, float localY,
                                        float localZ, Vector3f out) {
        SkinnedModel skinned = animatedModels.get(id);
        if (skinned == null) {
            return false;
        }
        for (int i = animatedCount - 1; i >= 0; i--) {
            AnimatedCommand command = animatedCommands.get(i);
            if (!id.equals(command.id)) {
                continue;
            }
            SkinnedModelData data = skinned.data();
            SkinnedModelData.Clip clip = data.clip(command.clip);
            if (clip == null) {
                clip = data.firstClip();
            }
            SkinnedModelData.Clip overlay = data.clip(command.blendClip);
            if (!data.surfacePoint(clip, command.time, overlay, command.blendTime,
                    command.blend, command.turnBone, command.turnYaw,
                    command.turnPitch, localX, localY, localZ, out)) {
                return false;
            }
            command.model.transformPosition(out);
            return true;
        }
        return false;
    }

    private SkinnedModel animatedModel(String id) {
        if (animatedModels.containsKey(id)) {
            return animatedModels.get(id);
        }
        SkinnedModel loaded = null;
        boolean found = false;
        for (String extension : new String[] {".glb", ".gltf", ".fbx"}) {
            Path path = Assets.resolve("models", id + extension);
            if (!Files.isRegularFile(path)) {
                continue;
            }
            found = true;
            try {
                SkinnedModelData data = SkinnedModelData.load(path);
                loaded = SkinnedModel.load(data, textures.white());
            } catch (IOException | RuntimeException | LinkageError ex) {
                LOG.warning(() -> "Не удалось загрузить скелетную модель " + path
                        + ": " + ex.getMessage());
            }
            break;
        }
        if (!found) {
            LOG.warning(() -> "Скелетная модель не найдена: " + id
                    + " (остаётся процедурная фигура)");
        }
        animatedModels.put(id, loaded);
        return loaded;
    }

    private ModelCommand modelCommandAt(int index) {
        while (modelCommands.size() <= index) {
            modelCommands.add(new ModelCommand());
        }
        return modelCommands.get(index);
    }

    private AnimatedCommand animatedCommandAt(int index) {
        while (animatedCommands.size() <= index) {
            animatedCommands.add(new AnimatedCommand());
        }
        return animatedCommands.get(index);
    }

    private void addCommand(MeshKind kind, float red, float green, float blue,
                            float emissive, Material material, boolean castsShadow) {
        if (commandCount >= 8192) {
            return;
        }
        DrawCommand command = commandAt(commandCount++);
        command.kind = kind;
        model.get(command.model);
        command.red = red;
        command.green = green;
        command.blue = blue;
        command.emissive = emissive;
        command.material = material;
        command.castsShadow = castsShadow;
    }

    private DrawCommand commandAt(int index) {
        while (commands.size() <= index) {
            commands.add(new DrawCommand());
        }
        return commands.get(index);
    }

    private SpriteCommand spriteAt(int index) {
        while (sprites.size() <= index) {
            sprites.add(new SpriteCommand());
        }
        return sprites.get(index);
    }

    private Mesh mesh(MeshKind kind) {
        return switch (kind) {
            case CUBE -> cube;
            case SPHERE -> sphere;
            case CYLINDER -> cylinder;
            case DISC -> disc;
        };
    }

    private void flush3d() {
        if (sceneFlushed) {
            return;
        }
        sceneFlushed = true;
        if (commandCount == 0 && spriteCount == 0 && modelCount == 0
                && animatedCount == 0) {
            return;
        }
        // Тени строит только «солнце»: без него проход глубины не нужен.
        if (lighting.sunEnabled()) {
            renderShadowMap();
        }
        renderPointShadowMaps();
        renderOpaque();
        renderSprites();
    }

    private void prepareShadowMatrices() {
        sunDirection.set(lighting.sunDirection()).normalize();
        shadowCenter.set(0f, 2.5f, 0f);
        shadowEye.set(shadowCenter).fma(-60f, sunDirection);
        if (Math.abs(sunDirection.y) > 0.92f) {
            shadowUp.set(0f, 0f, 1f);
        } else {
            shadowUp.set(0f, 1f, 0f);
        }
        lightView.identity().lookAt(shadowEye, shadowCenter, shadowUp);
        lightProjection.identity().ortho(-34f, 34f, -34f, 34f, 1f, 140f);
        lightVp.identity().set(lightProjection).mul(lightView);
    }

    private void renderShadowMap() {
        prepareShadowMatrices();
        beginDepthPass(shadowFbo, 1.6f, 4f);
        GL20.glUseProgram(programDepth);
        drawDepthCasters(lightVp, false);
        endDepthPass();
    }

    /**
     * Карты теней точечных источников: у каждого кубическая карта из шести
     * граней в общем атласе глубины. В игре карту строит только огненный мяч —
     * он главный свет зала, и тени канделябров, колонн, стола и гномов ходят
     * за ним. Слоты раздаются группам в порядке появления, поэтому будущий
     * источник может добавить свою карту.
     */
    private void renderPointShadowMaps() {
        pointShadowSlotCount = 0;
        java.util.Arrays.fill(pointShadowSlotOfLight, -1);
        int[] groupIds = new int[POINT_SHADOW_SLOTS];
        int[] groupSlots = new int[POINT_SHADOW_SLOTS];
        for (int lightIndex = 0; lightIndex < Lighting.MAX_POINT_LIGHTS; lightIndex++) {
            Lighting.PointLight light = lighting.pointLight(lightIndex);
            int group = lighting.pointShadowGroup(lightIndex);
            if (light == null || group < 0) {
                continue;
            }
            Vector3f color = light.color();
            if (color.x + color.y + color.z < 0.01f) {
                continue;
            }
            int slot = -1;
            for (int known = 0; known < pointShadowSlotCount; known++) {
                if (groupIds[known] == group) {
                    slot = groupSlots[known];
                    break;
                }
            }
            if (slot < 0) {
                if (pointShadowSlotCount >= POINT_SHADOW_SLOTS) {
                    continue;
                }
                slot = pointShadowSlotCount++;
                groupIds[slot] = group;
                groupSlots[slot] = slot;
                // Для группы из нескольких свечей карта строится из первой:
                // разброс внутри канделябра меньше шага текселя.
                pointShadowOrigins[slot].set(light.position());
            }
            pointShadowSlotOfLight[lightIndex] = slot;
        }
        if (pointShadowSlotCount == 0) {
            return;
        }
        for (int slot = 0; slot < pointShadowSlotCount; slot++) {
            Vector3f origin = pointShadowOrigins[slot];
            for (int face = 0; face < POINT_SHADOW_FACES; face++) {
                int index = slot * POINT_SHADOW_FACES + face;
                // Камера грани смотрит из начала координат, поэтому мир
                // сдвигается на -origin: свет попадает в ноль.
                pointShadowVp[index].identity().set(pointShadowProjection)
                        .mul(pointShadowFaceView[face])
                        .translate(-origin.x, -origin.y, -origin.z);
            }
        }
        beginDepthPass(pointShadowFbo, 0f, 2f);
        GL20.glUseProgram(programDepth);
        for (int slot = 0; slot < pointShadowSlotCount; slot++) {
            for (int face = 0; face < POINT_SHADOW_FACES; face++) {
                int index = slot * POINT_SHADOW_FACES + face;
                int column = index % POINT_SHADOW_COLUMNS;
                int row = index / POINT_SHADOW_COLUMNS;
                GL11.glViewport(column * POINT_SHADOW_SIZE,
                        row * POINT_SHADOW_SIZE, POINT_SHADOW_SIZE, POINT_SHADOW_SIZE);
                drawDepthCasters(pointShadowVp[index], true);
            }
        }
        endDepthPass();
    }

    /**
     * Общая настройка прохода глубины: буфер, глубина и polygon offset.
     * Для граней куба offset минимален: на 256² наклонный пол даёт большой
     * перекос глубины, и смещение «от себя» стирало бы тени у стен.
     */
    private void beginDepthPass(int framebuffer, float offsetFactor, float offsetUnits) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GL11.glViewport(0, 0, SHADOW_SIZE, SHADOW_SIZE);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LESS);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glPolygonOffset(offsetFactor, offsetUnits);
    }

    private void endDepthPass() {
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glViewport(0, 0, width, height);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
    }

    /**
     * Все теневые объекты сцены в карту глубины. {@code cull} включает отсечение
     * примитивов по пирамиде грани: кубических проходов много, и большинство
     * примитивов видно только с двух-трёх граней из шести.
     */
    private void drawDepthCasters(Matrix4f shadowVp, boolean cull) {
        uploadMatrix(uniformsDepth.get("uLightVP"), shadowVp);
        GL20.glUniform1f(uniformsDepth.get("uSkinned"), 0f);
        int modelLocation = uniformsDepth.get("uModel");
        for (int i = 0; i < commandCount; i++) {
            DrawCommand command = commands.get(i);
            if (!command.castsShadow) {
                continue;
            }
            if (cull && !commandInFrustum(command, shadowVp)) {
                continue;
            }
            uploadMatrix(modelLocation, command.model);
            Mesh mesh = mesh(command.kind);
            mesh.bind();
            GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount,
                    GL11.GL_UNSIGNED_INT, 0L);
        }
        for (int i = 0; i < modelCount; i++) {
            ModelCommand command = modelCommands.get(i);
            ModelMesh mesh = model(command.id);
            if (mesh == null) {
                continue;
            }
            uploadMatrix(modelLocation, command.model);
            mesh.bind();
            GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount(),
                    GL11.GL_UNSIGNED_INT, 0L);
        }
        if (animatedCount > 0) {
            GL20.glUniform1f(uniformsDepth.get("uSkinned"), 1f);
            int bonesLocation = uniformsDepth.get("uBones[0]");
            for (int i = 0; i < animatedCount; i++) {
                AnimatedCommand command = animatedCommands.get(i);
                SkinnedModel skinned = animatedModel(command.id);
                if (skinned == null) {
                    continue;
                }
                uploadMatrix(modelLocation, command.model);
                GL20.glUniformMatrix4fv(bonesLocation, false,
                        skinned.pose(command.clip, command.time,
                                command.blendClip, command.blendTime, command.blend,
                                command.turnBone, command.turnYaw, command.turnPitch));
                for (int meshIndex = 0; meshIndex < skinned.meshCount(); meshIndex++) {
                    skinned.bind(meshIndex);
                    GL11.glDrawElements(GL11.GL_TRIANGLES,
                            skinned.indexCount(meshIndex), GL11.GL_UNSIGNED_INT, 0L);
                }
            }
            GL20.glUniform1f(uniformsDepth.get("uSkinned"), 0f);
        }
    }

    /**
     * Виден ли примитив в пирамиде грани. Центр — из матрицы модели, радиус —
     * по её масштабам (куб меша занимает [-1, 1]); плоскости отсечения берутся
     * из матрицы вида-проекции. Для точечной карты эта матрица уже сдвинута на
     * позицию огня, поэтому центр передаётся в мировых координатах — так же,
     * как вершины умножаются в шейдере.
     */
    private static boolean commandInFrustum(DrawCommand command, Matrix4f vp) {
        return casterInFrustum(command.model, vp);
    }

    static boolean casterInFrustum(Matrix4f model, Matrix4f vp) {
        float cx = model.m30();
        float cy = model.m31();
        float cz = model.m32();
        float radius = radiusOf(model);
        return planeVisible(vp.m00() + vp.m03(), vp.m10() + vp.m13(),
                vp.m20() + vp.m23(), vp.m30() + vp.m33(), cx, cy, cz, radius)
                && planeVisible(vp.m03() - vp.m00(), vp.m13() - vp.m10(),
                vp.m23() - vp.m20(), vp.m33() - vp.m30(), cx, cy, cz, radius)
                && planeVisible(vp.m01() + vp.m03(), vp.m11() + vp.m13(),
                vp.m21() + vp.m23(), vp.m31() + vp.m33(), cx, cy, cz, radius)
                && planeVisible(vp.m03() - vp.m01(), vp.m13() - vp.m11(),
                vp.m23() - vp.m21(), vp.m33() - vp.m31(), cx, cy, cz, radius)
                && planeVisible(vp.m02() + vp.m03(), vp.m12() + vp.m13(),
                vp.m22() + vp.m23(), vp.m32() + vp.m33(), cx, cy, cz, radius)
                && planeVisible(vp.m03() - vp.m02(), vp.m13() - vp.m12(),
                vp.m23() - vp.m22(), vp.m33() - vp.m32(), cx, cy, cz, radius);
    }

    private static float radiusOf(Matrix4f m) {
        return (float) Math.sqrt(
                m.m00() * m.m00() + m.m10() * m.m10() + m.m20() * m.m20()
                        + m.m01() * m.m01() + m.m11() * m.m11() + m.m21() * m.m21()
                        + m.m02() * m.m02() + m.m12() * m.m12() + m.m22() * m.m22());
    }

    private static boolean planeVisible(float a, float b, float c, float d,
                                        float cx, float cy, float cz, float radius) {
        float length = (float) Math.sqrt(a * a + b * b + c * c);
        if (length < 1e-6f) {
            return true;
        }
        return a * cx + b * cy + c * cz + d >= -radius * length;
    }

    /** Матрицы граней и плитки атласа для шейдера: одни на все точечные огни. */
    private void uploadPointShadowUniforms() {
        // По одной матрице на грань через uploadMatrix: JOML пишет матрицу в
        // буфер абсолютными позициями и не двигает position, поэтому flip()
        // обнулил бы остаток и загрузка массива молча пропала бы.
        for (int face = 0; face < POINT_SHADOW_FACES; face++) {
            uploadMatrix(pointShadowFaceVpLocations[face], pointShadowFaceVp[face]);
        }

        pointShadowSlotBuffer.clear();
        pointShadowSlotBuffer.put(pointShadowSlotOfLight);
        pointShadowSlotBuffer.flip();
        GL20.glUniform1iv(uniforms3d.get("uPointShadowSlot[0]"),
                pointShadowSlotBuffer);
    }

    private void renderOpaque() {
        if (commandCount == 0 && modelCount == 0 && animatedCount == 0) {
            return;
        }
        GL20.glUseProgram(program3d);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        uploadMatrix(uniforms3d.get("uProj"), projection);
        uploadMatrix(uniforms3d.get("uView"), viewMatrix);
        uploadMatrix(uniforms3d.get("uLightVP"), lightVp);
        GL20.glUniform1f(uniforms3d.get("uSkinned"), 0f);
        GL20.glUniform3f(uniforms3d.get("uSunDir"),
                lighting.sunDirection().x, lighting.sunDirection().y,
                lighting.sunDirection().z);
        if (lighting.sunEnabled()) {
            GL20.glUniform3f(uniforms3d.get("uSunColor"),
                    lighting.sunColor().x * 1.15f, lighting.sunColor().y * 1.15f,
                    lighting.sunColor().z * 1.15f);
        } else {
            // Зал со свечами гасит «солнце»: заполняющий свет не должен
            // перебивать точечные огни.
            GL20.glUniform3f(uniforms3d.get("uSunColor"), 0f, 0f, 0f);
        }
        GL20.glUniform3f(uniforms3d.get("uAmbient"),
                lighting.ambient().x, lighting.ambient().y, lighting.ambient().z);
        GL20.glUniform3f(uniforms3d.get("uCameraPos"),
                cameraPosition.x, cameraPosition.y, cameraPosition.z);
        GL20.glUniform3f(uniforms3d.get("uFogColor"),
                lighting.fogColor().x, lighting.fogColor().y, lighting.fogColor().z);
        GL20.glUniform1f(uniforms3d.get("uFogDensity"), lighting.fogDensity());
        GL20.glUniform2f(uniforms3d.get("uShadowTexel"),
                1f / SHADOW_SIZE, 1f / SHADOW_SIZE);
        GL20.glUniform1i(uniforms3d.get("uAlbedo"), 0);
        GL20.glUniform1i(uniforms3d.get("uShadowMap"), 1);
        GL20.glUniform1i(uniforms3d.get("uNormalMap"), 2);
        GL20.glUniform1i(uniforms3d.get("uRoughMap"), 3);
        GL20.glUniform1i(uniforms3d.get("uHeightMap"), 4);
        GL20.glUniform1i(uniforms3d.get("uEnvMap"), 5);
        GL20.glUniform1i(uniforms3d.get("uBrickAlbedo"), 6);
        GL20.glUniform1i(uniforms3d.get("uBrickNormalMap"), 7);
        GL20.glUniform1i(uniforms3d.get("uBrickRoughMap"), 8);
        GL20.glUniform1i(uniforms3d.get("uBrickHeightMap"), 9);
        GL20.glUniform1i(uniforms3d.get("uDamageMap"), 10);
        GL20.glUniform1i(uniforms3d.get("uAoMap"), 11);
        GL20.glUniform1f(uniforms3d.get("uPlasterScale"), PLASTER_UV_PER_UNIT);
        GL20.glUniform1f(uniforms3d.get("uDamageScale"), DAMAGE_UV_PER_UNIT);
        GL20.glUniform1f(uniforms3d.get("uDamageThreshold"), DAMAGE_THRESHOLD);
        GL20.glUniform1f(uniforms3d.get("uHasEnv"),
                textures.envMap() != 0 && lighting.environmentEnabled() ? 1f : 0f);
        GL20.glUniform1f(uniforms3d.get("uEnvMip"),
                Math.max(1f, textures.envMipCount() - 1f));

        try (MemoryStack stack = MemoryStack.stackPush()) {
            int lights = Lighting.MAX_POINT_LIGHTS;
            FloatBuffer positions = stack.mallocFloat(lights * 3);
            FloatBuffer colors = stack.mallocFloat(lights * 3);
            FloatBuffer radii = stack.mallocFloat(lights);
            for (int i = 0; i < lights; i++) {
                Lighting.PointLight light = lighting.pointLight(i);
                if (light == null) {
                    positions.put(0f).put(0f).put(0f);
                    colors.put(0f).put(0f).put(0f);
                    radii.put(0f);
                } else {
                    positions.put(light.position().x).put(light.position().y)
                            .put(light.position().z);
                    colors.put(light.color().x * 4.0f).put(light.color().y * 4.0f)
                            .put(light.color().z * 4.0f);
                    radii.put(light.radius());
                }
            }
            positions.flip();
            colors.flip();
            radii.flip();
            GL20.glUniform3fv(uniforms3d.get("uPointPos"), positions);
            GL20.glUniform3fv(uniforms3d.get("uPointColor"), colors);
            GL20.glUniform1fv(uniforms3d.get("uPointRadius"), radii);
        }

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, shadowTexture);
        GL13.glActiveTexture(GL13.GL_TEXTURE5);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures.envMap());
        // Атлас кубических карт теней: один сэмплер на все точечные огни.
        GL20.glUniform1i(uniforms3d.get("uPointShadowMap"), 12);
        GL13.glActiveTexture(GL13.GL_TEXTURE12);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, pointShadowTexture);
        GL20.glUniform1f(uniforms3d.get("uPointShadowTexel"),
                1f / SHADOW_SIZE);
        uploadPointShadowUniforms();
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        for (int i = 0; i < commandCount; i++) {
            DrawCommand command = commands.get(i);
            boolean pbr = textures.hasPbr(command.material);
            float tintScale = pbr
                    ? 1f / Math.max(0.001f, Math.max(command.red,
                            Math.max(command.green, command.blue)))
                    : 1f;
            uploadMatrix(uniforms3d.get("uModel"), command.model);
            GL20.glUniform3f(uniforms3d.get("uColor"),
                    command.red * tintScale, command.green * tintScale,
                    command.blue * tintScale);
            GL20.glUniform1f(uniforms3d.get("uEmissive"), command.emissive);
            GL20.glUniform1f(uniforms3d.get("uUseUv"), 0f);
            GL20.glUniform1f(uniforms3d.get("uTexScale"),
                    textureScale(command.material));
            GL20.glUniform1f(uniforms3d.get("uRoughness"),
                    baseRoughness(command.material));
            GL20.glUniform1f(uniforms3d.get("uMetallic"),
                    metallic(command.material));
            GL20.glUniform1f(uniforms3d.get("uParallax"),
                    parallax(command.material));
            GL20.glUniform1f(uniforms3d.get("uHasNormal"), pbr ? 1f : 0f);
            GL20.glUniform1f(uniforms3d.get("uHasRough"), pbr ? 1f : 0f);
            GL20.glUniform1f(uniforms3d.get("uHasHeight"),
                    pbr && parallax(command.material) > 0f ? 1f : 0f);
            GL20.glUniform1f(uniforms3d.get("uComposite"),
                    command.material == Material.PLASTER ? 1f : 0f);
            bindTexture(GL13.GL_TEXTURE0, textures.id(command.material));
            bindTexture(GL13.GL_TEXTURE2, textures.normal(command.material));
            bindTexture(GL13.GL_TEXTURE3, textures.roughness(command.material));
            bindTexture(GL13.GL_TEXTURE4, textures.height(command.material));
            bindTexture(GL13.GL_TEXTURE6, textures.brickAlbedo());
            bindTexture(GL13.GL_TEXTURE7, textures.brickNormal());
            bindTexture(GL13.GL_TEXTURE8, textures.brickRoughness());
            bindTexture(GL13.GL_TEXTURE9, textures.brickHeight());
            bindTexture(GL13.GL_TEXTURE10, textures.damage());
            bindTexture(GL13.GL_TEXTURE11, textures.ao(command.material));
            Mesh mesh = mesh(command.kind);
            mesh.bind();
            GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount,
                    GL11.GL_UNSIGNED_INT, 0L);
        }

        if (modelCount > 0) {
            GL20.glUniform1f(uniforms3d.get("uUseUv"), 1f);
            GL20.glUniform1f(uniforms3d.get("uTexScale"), 0f);
            GL20.glUniform3f(uniforms3d.get("uColor"), 1f, 1f, 1f);
            GL20.glUniform1f(uniforms3d.get("uEmissive"), 0f);
            GL20.glUniform1f(uniforms3d.get("uRoughness"), 0.62f);
            GL20.glUniform1f(uniforms3d.get("uMetallic"), 0f);
            GL20.glUniform1f(uniforms3d.get("uParallax"), 0f);
            GL20.glUniform1f(uniforms3d.get("uHasNormal"), 0f);
            GL20.glUniform1f(uniforms3d.get("uHasRough"), 0f);
            GL20.glUniform1f(uniforms3d.get("uHasHeight"), 0f);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            for (int i = 0; i < modelCount; i++) {
                ModelCommand command = modelCommands.get(i);
                ModelMesh mesh = model(command.id);
                if (mesh == null) {
                    continue;
                }
                uploadMatrix(uniforms3d.get("uModel"), command.model);
                mesh.bind();
                GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount(),
                        GL11.GL_UNSIGNED_INT, 0L);
            }
        }

        if (animatedCount > 0) {
            GL20.glUniform1f(uniforms3d.get("uSkinned"), 1f);
            GL20.glUniform1f(uniforms3d.get("uUseUv"), 1f);
            GL20.glUniform1f(uniforms3d.get("uTexScale"), 0f);
            // Палитру модели не перекрашиваем: текстура KayKit — набор цветовых
            // зон (сталь, кожа, ткань), и золотой тинт превращал её в один слиток.
            GL20.glUniform3f(uniforms3d.get("uColor"), 1f, 1f, 1f);
            GL20.glUniform1f(uniforms3d.get("uEmissive"), 0f);
            GL20.glUniform1f(uniforms3d.get("uRoughness"), 0.55f);
            GL20.glUniform1f(uniforms3d.get("uMetallic"), 0.15f);
            GL20.glUniform1f(uniforms3d.get("uParallax"), 0f);
            GL20.glUniform1f(uniforms3d.get("uHasNormal"), 0f);
            GL20.glUniform1f(uniforms3d.get("uHasRough"), 0f);
            GL20.glUniform1f(uniforms3d.get("uHasHeight"), 0f);
            int bonesLocation = uniforms3d.get("uBones[0]");
            for (int i = 0; i < animatedCount; i++) {
                AnimatedCommand command = animatedCommands.get(i);
                SkinnedModel skinned = animatedModel(command.id);
                if (skinned == null) {
                    continue;
                }
                uploadMatrix(uniforms3d.get("uModel"), command.model);
                GL20.glUniformMatrix4fv(bonesLocation, false,
                        skinned.pose(command.clip, command.time,
                                command.blendClip, command.blendTime, command.blend,
                                command.turnBone, command.turnYaw, command.turnPitch));
                for (int meshIndex = 0; meshIndex < skinned.meshCount(); meshIndex++) {
                    skinned.bind(meshIndex);
                    GL11.glDrawElements(GL11.GL_TRIANGLES,
                            skinned.indexCount(meshIndex), GL11.GL_UNSIGNED_INT, 0L);
                }
            }
            GL20.glUniform1f(uniforms3d.get("uSkinned"), 0f);
        }
    }

    private static void bindTexture(int unit, int texture) {
        GL13.glActiveTexture(unit);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }

    private void renderSprites() {
        if (spriteCount == 0) {
            return;
        }
        GL20.glUseProgram(programSprite);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDepthMask(false);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        uploadMatrix(uniformsSprite.get("uProj"), projection);
        uploadMatrix(uniformsSprite.get("uView"), viewMatrix);
        GL20.glUniform1i(uniformsSprite.get("uSprite"), 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        computeBillboardBasis();
        for (Sprite sprite : Sprite.values()) {
            spriteBuffer.clear();
            int vertices = 0;
            for (int i = 0; i < spriteCount; i++) {
                SpriteCommand command = sprites.get(i);
                if (command.sprite != sprite) {
                    continue;
                }
                switch (command.plane) {
                    case BILLBOARD -> addBillboard(command);
                    case FLAT -> addFlatQuad(command);
                    case GROUND -> addGroundQuad(command);
                }
                vertices += 6;
            }
            if (vertices == 0) {
                continue;
            }
            int texture = switch (sprite) {
                case FLAME -> textures.flame();
                case GLOW, SHADOW -> textures.glow();
                case WAVE -> textures.wave();
                case BANNER_LOGO -> textures.bannerLogo();
            };
            if (texture == 0) {
                continue;
            }
            spriteBuffer.flip();
            // Пламя и ореол — аддитивно; логотип на знамени, тень на столе и
            // голубая волна — обычное альфа-смешивание: аддитивная волна на
            // тёплом зале выбеливается и не читается голубой.
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, sprite == Sprite.BANNER_LOGO
                    || sprite == Sprite.SHADOW || sprite == Sprite.WAVE
                    ? GL11.GL_ONE_MINUS_SRC_ALPHA : GL11.GL_ONE);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL30.glBindVertexArray(spriteVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, spriteVbo);
            GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, spriteBuffer);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertices);
        }
        GL11.glDepthMask(true);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }

    private void computeBillboardBasis() {
        billboardForward.set(cameraTarget).sub(cameraPosition);
        if (billboardForward.lengthSquared() < 1e-6f) {
            billboardForward.set(0f, 0f, -1f);
        }
        billboardForward.normalize();
        billboardRight.set(billboardForward).cross(0f, 1f, 0f);
        if (billboardRight.lengthSquared() < 1e-6f) {
            billboardRight.set(1f, 0f, 0f);
        }
        billboardRight.normalize();
        billboardUp.set(billboardRight).cross(billboardForward).normalize();
    }

    private void addBillboard(SpriteCommand command) {
        float halfWidth = command.width * 0.5f;
        float halfHeight = command.height * 0.5f;
        float rx = billboardRight.x * halfWidth;
        float ry = billboardRight.y * halfWidth;
        float rz = billboardRight.z * halfWidth;
        float ux = billboardUp.x * halfHeight;
        float uy = billboardUp.y * halfHeight;
        float uz = billboardUp.z * halfHeight;
        float x = command.x;
        float y = command.y;
        float z = command.z;
        addSpriteVertex(x - rx - ux, y - ry - uy, z - rz - uz, 0f, 0f, command);
        addSpriteVertex(x + rx - ux, y + ry - uy, z + rz - uz, 1f, 0f, command);
        addSpriteVertex(x + rx + ux, y + ry + uy, z + rz + uz, 1f, 1f, command);
        addSpriteVertex(x - rx - ux, y - ry - uy, z - rz - uz, 0f, 0f, command);
        addSpriteVertex(x + rx + ux, y + ry + uy, z + rz + uz, 1f, 1f, command);
        addSpriteVertex(x - rx + ux, y - ry + uy, z - rz + uz, 0f, 1f, command);
    }

    private void addFlatQuad(SpriteCommand command) {
        float halfWidth = command.width * 0.5f;
        float halfHeight = command.height * 0.5f;
        float x = command.x;
        float y = command.y;
        float z = command.z;
        // Плоскость XY, нормаль по Z: край с v=0 внизу, как у билборда.
        addSpriteVertex(x - halfWidth, y - halfHeight, z, 0f, 0f, command);
        addSpriteVertex(x + halfWidth, y - halfHeight, z, 1f, 0f, command);
        addSpriteVertex(x + halfWidth, y + halfHeight, z, 1f, 1f, command);
        addSpriteVertex(x - halfWidth, y - halfHeight, z, 0f, 0f, command);
        addSpriteVertex(x + halfWidth, y + halfHeight, z, 1f, 1f, command);
        addSpriteVertex(x - halfWidth, y + halfHeight, z, 0f, 1f, command);
    }

    /** Тень лежит в плоскости стола: XZ, нормаль вверх. */
    private void addGroundQuad(SpriteCommand command) {
        float halfWidth = command.width * 0.5f;
        float halfDepth = command.height * 0.5f;
        float x = command.x;
        float y = command.y;
        float z = command.z;
        addSpriteVertex(x - halfWidth, y, z - halfDepth, 0f, 0f, command);
        addSpriteVertex(x - halfWidth, y, z + halfDepth, 0f, 1f, command);
        addSpriteVertex(x + halfWidth, y, z + halfDepth, 1f, 1f, command);
        addSpriteVertex(x - halfWidth, y, z - halfDepth, 0f, 0f, command);
        addSpriteVertex(x + halfWidth, y, z + halfDepth, 1f, 1f, command);
        addSpriteVertex(x + halfWidth, y, z - halfDepth, 1f, 0f, command);
    }

    private void addSpriteVertex(float x, float y, float z, float u, float v,
                                 SpriteCommand command) {
        spriteBuffer.put(x).put(y).put(z).put(u).put(v)
                .put(command.red).put(command.green).put(command.blue)
                .put(command.alpha);
    }

    /**
     * Шаг трипланарных UV (периодов текстуры на мировую единицу). Считается от
     * таблицы {@link WorldScale}, а не от вкуса: кирпич, камень пола и доска
     * должны совпадать по размеру с гномом 1,5 м. Иначе кладка на дальней стене
     * выглядит крошкой, а гном — великаном.
     */
    static float textureScale(Material material) {
        return switch (material) {
            // У штукатурки UV — это шаг кладки: обнажившийся кирпич обязан
            // совпадать по размеру с кирпичом стен STONE.
            case STONE, STONE_DARK, PLASTER -> WorldScale.textureUvPerUnit(
                    WorldScale.BRICK_LENGTH_METERS, WorldScale.STONE_BRICKS_PER_TILE);
            case FLOOR -> WorldScale.textureUvPerUnit(
                    WorldScale.FLOOR_STONE_METERS, WorldScale.FLOOR_STONES_PER_TILE);
            case WOOD, WOOD_DARK -> WorldScale.textureUvPerUnit(
                    WorldScale.PLANK_WIDTH_METERS, WorldScale.WOOD_PLANKS_PER_TILE);
            case METAL -> 0.90f;
            case GOLD -> 0.80f;
            case CLOTH -> 1.10f;
            case NONE -> 0f;
        };
    }

    private static float baseRoughness(Material material) {
        return switch (material) {
            case METAL, GOLD -> 0.35f;
            case STONE, STONE_DARK, FLOOR, PLASTER -> 0.82f;
            case WOOD, WOOD_DARK -> 0.7f;
            case CLOTH -> 0.9f;
            case NONE -> 0.6f;
        };
    }

    private static float metallic(Material material) {
        return switch (material) {
            // Металл без IBL-префильтра выглядит чёрным, если оставить чистую
            // металличность: даём часть диффузного отклика, как в stylized-PBR.
            case METAL -> 0.72f;
            case GOLD -> 0.55f;
            default -> 0f;
        };
    }

    /**
     * Рельеф материала в мировых единицах; 0 — материал без height-карты.
     * Смещение в UV считает шейдер, умножая рельеф на UV-масштаб слоя.
     */
    private float parallax(Material material) {
        if (!parallaxEnabled) {
            return 0f;
        }
        return switch (material) {
            case STONE, STONE_DARK -> STONE_RELIEF;
            case FLOOR -> FLOOR_RELIEF;
            case PLASTER -> PLASTER_RELIEF;
            case WOOD, WOOD_DARK -> WOOD_RELIEF;
            case METAL, GOLD -> METAL_RELIEF;
            default -> 0f;
        };
    }

    private void ensureUiPass() {
        if (uiPassActive) {
            return;
        }
        flush3d();
        GL20.glUseProgram(programUi);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, font.textureId());
        GL20.glUniform1i(uniformsUi.get("uTexture"), 0);
        GL30.glBindVertexArray(uiVao);
        uiPassActive = true;
    }

    @Override
    public UiRenderer ui() {
        return this;
    }

    @Override
    public void rect(float x, float y, float widthDp, float heightDp, int argb) {
        addQuad(x, y, widthDp, heightDp,
                font.whiteU(), font.whiteV(), font.whiteU(), font.whiteV(), argb);
    }

    @Override
    public void rectOutline(float x, float y, float widthDp, float heightDp,
                            float thickness, int argb) {
        rect(x, y, widthDp, thickness, argb);
        rect(x, y + heightDp - thickness, widthDp, thickness, argb);
        rect(x, y, thickness, heightDp, argb);
        rect(x + widthDp - thickness, y, thickness, heightDp, argb);
    }

    @Override
    public void text(String text, float x, float y, float sizeDp, int argb, TextAlign align) {
        text(text, x, y, sizeDp, argb, align, FontFace.BODY);
    }

    @Override
    public void text(String text, float x, float y, float sizeDp, int argb, TextAlign align,
                     FontFace face) {
        if (text == null || text.isEmpty() || sizeDp <= 0f) {
            return;
        }
        ensureUiPass();
        float scaleDp = sizeDp / FontAtlas.FONT_SIZE;
        float totalWidth = font.textWidth(text, sizeDp, face);
        float cursor = switch (align) {
            case LEFT -> x;
            case CENTER -> x - totalWidth / 2f;
            case RIGHT -> x - totalWidth;
        };
        for (int i = 0; i < text.length(); i++) {
            FontAtlas.Glyph glyph = font.glyph(text.charAt(i), face);
            if (glyph == null) {
                continue;
            }
            float glyphWidth = glyph.width() * scaleDp;
            float glyphHeight = glyph.height() * scaleDp;
            float drawX = cursor - 2f * scaleDp;
            float u0 = glyph.x() / (float) font.atlasWidth();
            float v0 = glyph.y() / (float) font.atlasHeight();
            float u1 = (glyph.x() + glyph.width()) / (float) font.atlasWidth();
            float v1 = (glyph.y() + glyph.height()) / (float) font.atlasHeight();
            addQuad(drawX, y, glyphWidth, glyphHeight, u0, v0, u1, v1, argb);
            cursor += glyph.advance() * scaleDp;
        }
    }

    @Override
    public void fireText(String text, float centerX, float y, float sizeDp,
                         float progress, double timeSeconds) {
        if (text == null || text.isEmpty() || sizeDp <= 0f
                || progress < 0f || progress > 1f) {
            return;
        }
        float fadeIn = smooth01(progress / 0.10f);
        float fadeOut = smooth01((1f - progress) / 0.24f);
        float alpha = Math.min(fadeIn, fadeOut);
        if (alpha <= 0.002f) {
            return;
        }
        float grow = 1f + 0.22f * (1f - smooth01(progress / 0.18f));
        float size = sizeDp * grow;
        float centerY = y + font.lineHeight(sizeDp, FontFace.DISPLAY) * 0.5f;
        float lineHeight = font.lineHeight(size, FontFace.DISPLAY);
        float totalWidth = font.textWidth(text, size, FontFace.DISPLAY);
        float t = (float) timeSeconds;
        float flicker = 0.86f + 0.09f * (float) Math.sin(t * 27d)
                + 0.05f * (float) Math.sin(t * 43d + 1.1d);

        // Тёплый ореол и искры за надписью.
        bindUiTexture(glowTexture);
        for (int i = 0; i < 7; i++) {
            float hx = centerX + (i / 6f - 0.5f) * totalWidth * 1.02f;
            float phase = t * 3.6f + i * 1.53f;
            float hy = centerY + lineHeight * (0.10f
                    + 0.12f * (float) Math.sin(phase * 0.8f + 0.4f));
            glowQuad(hx, hy, lineHeight * (0.72f + 0.14f * (float) Math.sin(phase)),
                    color(alpha * 0.42f * flicker, 255, 84, 8));
            glowQuad(hx, hy + lineHeight * 0.08f,
                    lineHeight * (0.36f + 0.10f * (float) Math.sin(phase + 1f)),
                    color(alpha * 0.34f * flicker, 255, 170, 36));
        }
        for (int i = 0; i < 40; i++) {
            float h1 = hash(i * 1.37f + 0.11f);
            float h2 = hash(i * 2.71f + 0.53f);
            float h3 = hash(i * 4.13f + 0.29f);
            float phase = (t * (0.40f + 0.35f * h1) + h3) % 1f;
            float ex = centerX + (h2 - 0.5f) * totalWidth * 1.04f
                    + (float) Math.sin(t * 2.3f + i) * lineHeight * 0.05f * phase;
            float ey = centerY + lineHeight * 0.30f - phase * lineHeight * 1.50f;
            float er = lineHeight * (0.022f + 0.04f * h1) * (0.7f + 0.6f * (1f - phase));
            float ea = alpha * (float) Math.sin(phase * Math.PI) * 0.95f;
            glowQuad(ex, ey, er, color(ea, 255,
                    Math.round(130 + 100 * h2), Math.round(30 + 70 * h3)));
        }
        // Языки пламени, поднимающиеся из-за букв.
        bindUiTexture(flameTexture);
        int flames = 13;
        for (int i = 0; i < flames; i++) {
            float h1 = hash(i * 3.17f + 0.41f);
            float h2 = hash(i * 5.31f + 1.73f);
            float fx = centerX + ((i + h1) / flames - 0.5f) * totalWidth * 0.98f;
            float ph = t * (2.8f + 2.2f * h2) + i * 1.9f;
            float flick = 0.72f + 0.28f * (float) Math.sin(ph);
            float fh = lineHeight * (0.62f + 0.34f * h1) * flick;
            float fw = fh * 0.42f;
            float baseY = centerY + lineHeight * (0.10f + 0.10f * (h2 - 0.5f));
            addQuad(fx - fw / 2f, baseY - fh, fw, fh, 0f, 0f, 1f, 1f,
                    color(alpha * 0.72f, 255, 88, 6));
            float fh2 = fh * 0.60f;
            float fw2 = fw * 0.52f;
            addQuad(fx - fw2 / 2f, baseY - fh2, fw2, fh2, 0f, 0f, 1f, 1f,
                    color(alpha * 0.62f, 255, 190, 48));
        }
        restoreUiTexture();

        // Тёмный контур (восемь направлений), градиентная заливка и горячая середина.
        float outline = Math.max(2f, size * 0.026f);
        int dark = color(alpha * 0.92f, 46, 10, 2);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                float norm = dx != 0 && dy != 0 ? 0.7071f : 1f;
                fireGlyphs(text, centerX + dx * outline * norm,
                        centerY + dy * outline * norm, size * 1.02f, dark, dark, t, 0f);
            }
        }
        int top = color(alpha, 255, 206, 62);
        int bottom = color(alpha, 234, 58, 4);
        fireGlyphs(text, centerX, centerY, size, top, bottom, t, size * 0.015f);
        int hotTop = color(alpha * 0.85f, 255, 248, 186);
        int hotBottom = color(alpha * 0.72f, 255, 150, 24);
        // Задний (основной) слой лишь на пару пикселей больше переднего
        // горячего: раньше 80 % давало «двойную» надпись.
        float hotSize = Math.max(1f, size - 2.5f);
        fireGlyphs(text, centerX, centerY - size * 0.006f, hotSize,
                hotTop, hotBottom, t, size * 0.009f);
    }

    @Override
    public void fireBurst(float centerX, float centerY, float radiusDp,
                          float progress, double timeSeconds) {
        if (radiusDp <= 0f || progress < 0f || progress > 1f) {
            return;
        }
        float q = progress;
        float fade = (1f - q) * (1f - q);
        float t = (float) timeSeconds;
        bindUiTexture(glowTexture);
        glowQuad(centerX, centerY, radiusDp * (1.7f + 2.2f * q),
                color(0.40f * fade, 255, 96, 10));
        glowQuad(centerX, centerY, radiusDp * (0.95f + 1.3f * q),
                color(0.34f * fade, 255, 178, 46));
        // Искры разлетаются в стороны от цифры счёта и не закрывают её.
        for (int i = 0; i < 10; i++) {
            float angle = i * 0.6283f + 0.35f;
            float distance = radiusDp * (0.35f + 1.35f * q);
            float sx = centerX + (float) Math.cos(angle) * distance * 1.4f;
            float sy = centerY + (float) Math.sin(angle) * distance * 0.8f;
            float sr = radiusDp * (0.11f + 0.07f * (i % 3));
            glowQuad(sx, sy - q * radiusDp * 0.35f, sr,
                    color(0.85f * fade, 255, Math.round(160 + 25 * (i % 4)), 48));
        }
        restoreUiTexture();
    }

    @Override
    public void fireOrb(float centerX, float centerY, float radiusDp, String label,
                        float alpha, double timeSeconds) {
        if (radiusDp <= 0f || alpha <= 0f) {
            return;
        }
        float a = Math.max(0f, Math.min(1f, alpha));
        float t = (float) timeSeconds;
        float pulse = 1f + 0.06f * (float) Math.sin(t * 19d)
                + 0.04f * (float) Math.sin(t * 31d + 0.8d);
        float r = radiusDp * pulse;
        // Языки пламени вокруг шара.
        bindUiTexture(flameTexture);
        for (int i = 0; i < 5; i++) {
            float spread = (i - 2) * 0.42f * r;
            float ph = t * (10f + 1.5f * i) + i * 1.7f;
            float fh = r * (1.65f + 0.30f * (float) Math.sin(ph));
            float fw = r * 0.86f;
            float fx = centerX + spread + (float) Math.sin(ph * 0.7f) * r * 0.12f;
            addQuad(fx - fw / 2f, centerY - r * 0.25f - fh, fw, fh, 0f, 0f, 1f, 1f,
                    color(0.80f * a, 255, 96, 10));
            float fh2 = fh * 0.62f;
            float fw2 = fw * 0.55f;
            addQuad(fx - fw2 / 2f, centerY - r * 0.25f - fh2, fw2, fh2, 0f, 0f, 1f, 1f,
                    color(0.75f * a, 255, 196, 54));
        }
        bindUiTexture(glowTexture);
        glowQuad(centerX, centerY, r * 3.2f, color(0.42f * a, 255, 86, 10));
        glowQuad(centerX, centerY, r * 2.0f, color(0.68f * a, 255, 142, 26));
        glowQuad(centerX, centerY, r * 1.35f, color(0.92f * a, 255, 214, 92));
        glowQuad(centerX, centerY, r * 0.78f, color(0.98f * a, 255, 250, 220));
        restoreUiTexture();
        if (label != null && !label.isEmpty()) {
            float size = r * 1.42f;
            float lineHeight = font.lineHeight(size, FontFace.DISPLAY);
            float ty = centerY - lineHeight * 0.5f;
            float outline = Math.max(1.2f, size * 0.08f);
            int dark = color(0.85f * a, 58, 14, 3);
            for (int dx = -1; dx <= 1; dx += 2) {
                for (int dy = -1; dy <= 1; dy += 2) {
                    text(label, centerX + dx * outline, ty + dy * outline, size,
                            dark, TextAlign.CENTER, FontFace.DISPLAY);
                }
            }
            text(label, centerX, ty, size, color(a, 255, 250, 220),
                    TextAlign.CENTER, FontFace.DISPLAY);
        }
    }

    private void fireGlyphs(String text, float centerX, float centerY, float sizeDp,
                            int topArgb, int bottomArgb, float time, float wobble) {
        if (sizeDp <= 0f) {
            return;
        }
        float scaleDp = sizeDp / FontAtlas.FONT_SIZE;
        float totalWidth = font.textWidth(text, sizeDp, FontFace.DISPLAY);
        float y = centerY - font.lineHeight(sizeDp, FontFace.DISPLAY) * 0.5f;
        float cursor = centerX - totalWidth / 2f;
        for (int i = 0; i < text.length(); i++) {
            FontAtlas.Glyph glyph = font.glyph(text.charAt(i), FontFace.DISPLAY);
            if (glyph == null) {
                continue;
            }
            float glyphWidth = glyph.width() * scaleDp;
            float glyphHeight = glyph.height() * scaleDp;
            float drawX = cursor - 2f * scaleDp;
            float offY = wobble * (float) Math.sin(time * 9.0d + i * 1.7d);
            float u0 = glyph.x() / (float) font.atlasWidth();
            float v0 = glyph.y() / (float) font.atlasHeight();
            float u1 = (glyph.x() + glyph.width()) / (float) font.atlasWidth();
            float v1 = (glyph.y() + glyph.height()) / (float) font.atlasHeight();
            addQuadGradient(drawX, y + offY, glyphWidth, glyphHeight,
                    u0, v0, u1, v1, topArgb, bottomArgb);
            cursor += glyph.advance() * scaleDp;
        }
    }

    private void glowQuad(float centerX, float centerY, float radiusDp, int argb) {
        if (radiusDp <= 0f) {
            return;
        }
        addQuad(centerX - radiusDp, centerY - radiusDp, radiusDp * 2f,
                radiusDp * 2f, 0f, 0f, 1f, 1f, argb);
    }

    private void addQuadGradient(float x, float y, float widthDp, float heightDp,
                                 float u0, float v0, float u1, float v1,
                                 int topArgb, int bottomArgb) {
        if (widthDp <= 0f || heightDp <= 0f) {
            return;
        }
        ensureUiPass();
        if (uiVertexCount + 6 > MAX_UI_VERTICES) {
            flushUi();
        }
        float topA = ((topArgb >>> 24) & 0xFF) / 255f;
        float bottomA = ((bottomArgb >>> 24) & 0xFF) / 255f;
        if (topA <= 0f && bottomA <= 0f) {
            return;
        }
        float topR = ((topArgb >>> 16) & 0xFF) / 255f;
        float topG = ((topArgb >>> 8) & 0xFF) / 255f;
        float topB = (topArgb & 0xFF) / 255f;
        float bottomR = ((bottomArgb >>> 16) & 0xFF) / 255f;
        float bottomG = ((bottomArgb >>> 8) & 0xFF) / 255f;
        float bottomB = (bottomArgb & 0xFF) / 255f;
        float left = x * dpScale;
        float right = (x + widthDp) * dpScale;
        float bottom = height - (y + heightDp) * dpScale;
        float top = height - y * dpScale;
        addVertex(left, bottom, u0, v1, bottomR, bottomG, bottomB, bottomA);
        addVertex(right, bottom, u1, v1, bottomR, bottomG, bottomB, bottomA);
        addVertex(right, top, u1, v0, topR, topG, topB, topA);
        addVertex(left, bottom, u0, v1, bottomR, bottomG, bottomB, bottomA);
        addVertex(right, top, u1, v0, topR, topG, topB, topA);
        addVertex(left, top, u0, v0, topR, topG, topB, topA);
    }

    private static int color(float alpha, int red, int green, int blue) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8)
                | (blue & 0xFF);
    }

    private static float smooth01(float value) {
        float k = Math.max(0f, Math.min(1f, value));
        return k * k * (3f - 2f * k);
    }

    private static float hash(float value) {
        float v = (float) Math.sin(value * 127.1f + 311.7f) * 43758.5453f;
        return v - (float) Math.floor(v);
    }

    @Override
    public float textWidth(String text, float sizeDp) {
        return font.textWidth(text, sizeDp, FontFace.BODY);
    }

    @Override
    public float textWidth(String text, float sizeDp, FontFace face) {
        return font.textWidth(text, sizeDp, face);
    }

    @Override
    public float lineHeight(float sizeDp) {
        return font.lineHeight(sizeDp, FontFace.BODY);
    }

    @Override
    public float lineHeight(float sizeDp, FontFace face) {
        return font.lineHeight(sizeDp, face);
    }

    @Override
    public void surface(UiSurface surface, float x, float y, float widthDp, float heightDp) {
        if (widthDp <= 0f || heightDp <= 0f) {
            return;
        }
        UiStyle.Region region = uiStyle.region(surface);
        if (region == null) {
            return;
        }
        float corner = Math.min(uiStyle.cornerDp(surface), Math.min(widthDp, heightDp) / 2f);
        float fraction = UiStyle.CORNER_FRACTION;
        float spanU = region.u1() - region.u0();
        float spanV = region.v1() - region.v0();
        float[] xs = {x, x + corner, x + widthDp - corner, x + widthDp};
        float[] ys = {y, y + corner, y + heightDp - corner, y + heightDp};
        float[] us = {region.u0(), region.u0() + spanU * fraction,
                region.u1() - spanU * fraction, region.u1()};
        float[] vs = {region.v0(), region.v0() + spanV * fraction,
                region.v1() - spanV * fraction, region.v1()};
        bindUiTexture(uiStyle.textureId());
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                addQuad(xs[column], ys[row], xs[column + 1] - xs[column],
                        ys[row + 1] - ys[row], us[column], vs[row],
                        us[column + 1], vs[row + 1], 0xFFFFFFFF);
            }
        }
        restoreUiTexture();
    }

    @Override
    public void art(UiArt art, float x, float y, float widthDp, float heightDp, int argb) {
        if (art == null || widthDp <= 0f || heightDp <= 0f) {
            return;
        }
        if (art == UiArt.LOGO) {
            if (branding.logoTextureId() == 0) {
                return;
            }
            bindUiTexture(branding.logoTextureId());
            addQuad(x, y, widthDp, heightDp, 0f, 0f, 1f, 1f, argb);
            restoreUiTexture();
            return;
        }
        Branding.Region region = branding.region(art);
        if (region == null || branding.iconTextureId() == 0) {
            return;
        }
        bindUiTexture(branding.iconTextureId());
        addQuad(x, y, widthDp, heightDp, region.u0(), region.v0(),
                region.u1(), region.v1(), argb);
        restoreUiTexture();
    }

    @Override
    public boolean hasArt(UiArt art) {
        if (art == null) {
            return false;
        }
        if (art == UiArt.LOGO) {
            return branding.logoTextureId() != 0;
        }
        return branding.iconTextureId() != 0 && branding.region(art) != null;
    }

    /** Переключает текстуру UI-батча: накопленные вершины рисуются прежней. */
    private void bindUiTexture(int texture) {
        ensureUiPass();
        flushUi();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }

    /** Возвращает атлас шрифта, чтобы следующий текст шёл с ним. */
    private void restoreUiTexture() {
        flushUi();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, font.textureId());
    }

    @Override
    public float width() {
        return width / dpScale;
    }

    @Override
    public float height() {
        return height / dpScale;
    }

    @Override
    public float viewAspect() {
        return width / (float) Math.max(1, height);
    }

    private void addQuad(float x, float y, float widthDp, float heightDp,
                         float u0, float v0, float u1, float v1, int argb) {
        if (widthDp <= 0f || heightDp <= 0f) {
            return;
        }
        ensureUiPass();
        if (uiVertexCount + 6 > MAX_UI_VERTICES) {
            flushUi();
        }
        float alpha = ((argb >>> 24) & 0xFF) / 255f;
        if (alpha <= 0f) {
            return;
        }
        float red = ((argb >>> 16) & 0xFF) / 255f;
        float green = ((argb >>> 8) & 0xFF) / 255f;
        float blue = (argb & 0xFF) / 255f;
        float left = x * dpScale;
        float right = (x + widthDp) * dpScale;
        float bottom = height - (y + heightDp) * dpScale;
        float top = height - y * dpScale;
        addVertex(left, bottom, u0, v1, red, green, blue, alpha);
        addVertex(right, bottom, u1, v1, red, green, blue, alpha);
        addVertex(right, top, u1, v0, red, green, blue, alpha);
        addVertex(left, bottom, u0, v1, red, green, blue, alpha);
        addVertex(right, top, u1, v0, red, green, blue, alpha);
        addVertex(left, top, u0, v0, red, green, blue, alpha);
    }

    private void addVertex(float x, float y, float u, float v,
                           float red, float green, float blue, float alpha) {
        uiBuffer.put(x).put(y).put(u).put(v).put(red).put(green).put(blue).put(alpha);
        uiVertexCount++;
    }

    private void flushUi() {
        if (uiVertexCount == 0) {
            return;
        }
        ensureUiPass();
        uiProjection.setOrtho(0f, width, 0f, height, -1f, 1f);
        uploadMatrix(uniformsUi.get("uProj"), uiProjection);
        uiBuffer.flip();
        GL30.glBindVertexArray(uiVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, uiVbo);
        GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, 0L, uiBuffer);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, uiVertexCount);
        uiBuffer.clear();
        uiVertexCount = 0;
    }

    @Override
    public void pushClip(float x, float y, float widthDp, float heightDp) {
        ensureUiPass();
        flushUi();
        int scissorX = Math.round(x * dpScale);
        int scissorY = Math.round(height - (y + heightDp) * dpScale);
        int scissorWidth = Math.max(0, Math.round(widthDp * dpScale));
        int scissorHeight = Math.max(0, Math.round(heightDp * dpScale));
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(scissorX, scissorY, scissorWidth, scissorHeight);
    }

    @Override
    public void popClip() {
        ensureUiPass();
        flushUi();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    @Override
    public void endFrame() {
        flush3d();
        flushUi();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDepthMask(true);
    }

    public void dispose() {
        for (ModelMesh mesh : models.values()) {
            if (mesh != null) {
                mesh.close();
            }
        }
        for (SkinnedModel model : animatedModels.values()) {
            if (model != null) {
                model.close();
            }
        }
        cube.dispose();
        sphere.dispose();
        cylinder.dispose();
        disc.dispose();
        textures.close();
        GL30.glDeleteFramebuffers(shadowFbo);
        GL11.glDeleteTextures(shadowTexture);
        GL30.glDeleteFramebuffers(pointShadowFbo);
        GL11.glDeleteTextures(pointShadowTexture);
        GL30.glDeleteVertexArrays(spriteVao);
        GL15.glDeleteBuffers(spriteVbo);
        GL30.glDeleteVertexArrays(uiVao);
        GL15.glDeleteBuffers(uiVbo);
        GL20.glDeleteProgram(program3d);
        GL20.glDeleteProgram(programDepth);
        GL20.glDeleteProgram(programSprite);
        GL20.glDeleteProgram(programUi);
        GL11.glDeleteTextures(glowTexture);
        GL11.glDeleteTextures(flameTexture);
        font.dispose();
        uiStyle.close();
        branding.close();
    }

    private void uploadMatrix(int location, Matrix4f matrix) {
        matrixBuffer.clear();
        matrix.get(matrixBuffer);
        GL20.glUniformMatrix4fv(location, false, matrixBuffer);
    }

    private static int compile(String vertexSource, String fragmentSource) {
        int vertex = GL20.glCreateShader(GL20.GL_VERTEX_SHADER);
        GL20.glShaderSource(vertex, vertexSource);
        GL20.glCompileShader(vertex);
        checkShader(vertex, "vertex");
        int fragment = GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER);
        GL20.glShaderSource(fragment, fragmentSource);
        GL20.glCompileShader(fragment);
        checkShader(fragment, "fragment");
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertex);
        GL20.glAttachShader(program, fragment);
        GL20.glLinkProgram(program);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Не удалось слинковать шейдер: "
                    + GL20.glGetProgramInfoLog(program));
        }
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
        return program;
    }

    private static void checkShader(int shader, String kind) {
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            throw new IllegalStateException("Ошибка " + kind + "-шейдера: "
                    + GL20.glGetShaderInfoLog(shader));
        }
    }

    private static void cacheUniforms(int program, Map<String, Integer> target,
                                      String... names) {
        for (String name : names) {
            target.put(name, GL20.glGetUniformLocation(program, name));
        }
    }

    /** VAO/VBO/EBO одного меша. */
    private static final class Mesh implements AutoCloseable {

        private final int vao;
        private final int vbo;
        private final int ebo;
        private final int indexCount;

        private Mesh(Meshes.Data data) {
            indexCount = data.indices().length;
            vao = GL30.glGenVertexArrays();
            GL30.glBindVertexArray(vao);
            vbo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data.vertices(), GL15.GL_STATIC_DRAW);
            int stride = 6 * 4;
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0L);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(1, 3, GL11.GL_FLOAT, false, stride, 3L * 4L);
            GL20.glEnableVertexAttribArray(1);
            ebo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, data.indices(),
                    GL15.GL_STATIC_DRAW);
            GL30.glBindVertexArray(0);
        }

        private void bind() {
            GL30.glBindVertexArray(vao);
        }

        @Override
        public void close() {
            GL30.glDeleteVertexArrays(vao);
            GL15.glDeleteBuffers(vbo);
            GL15.glDeleteBuffers(ebo);
        }

        private void dispose() {
            close();
        }
    }
}
