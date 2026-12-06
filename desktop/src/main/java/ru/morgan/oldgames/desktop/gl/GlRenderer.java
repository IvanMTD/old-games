package ru.morgan.oldgames.desktop.gl;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Material;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.Sprite;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;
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

    private static final int MAX_UI_VERTICES = 65_536;
    private static final int MAX_SPRITE_QUADS = 4096;
    private static final int SHADOW_SIZE = 2048;

    private static final String VERTEX_3D = """
            #version 330 core
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;

            uniform mat4 uProj;
            uniform mat4 uView;
            uniform mat4 uModel;
            uniform mat4 uLightVP;

            out vec3 vWorld;
            out vec3 vNormal;
            out vec4 vLightClip;

            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vWorld = world.xyz;
                vNormal = normalize(mat3(uModel) * aNormal);
                vLightClip = uLightVP * world;
                gl_Position = uProj * uView * world;
            }
            """;

    private static final String FRAGMENT_3D = """
            #version 330 core
            in vec3 vWorld;
            in vec3 vNormal;
            in vec4 vLightClip;

            uniform vec3 uColor;
            uniform float uEmissive;
            uniform float uTexScale;
            uniform float uSpecular;
            uniform sampler2D uMaterial;
            uniform sampler2D uShadowMap;
            uniform vec2 uShadowTexel;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uAmbient;
            uniform vec3 uCameraPos;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uPointPos[4];
            uniform vec3 uPointColor[4];
            uniform float uPointRadius[4];

            out vec4 outColor;

            vec3 triplanar(vec3 p, vec3 n, float scale) {
                vec3 weight = abs(n);
                weight /= max(weight.x + weight.y + weight.z, 0.001);
                vec3 x = texture(uMaterial, p.zy * scale).rgb;
                vec3 y = texture(uMaterial, p.xz * scale).rgb;
                vec3 z = texture(uMaterial, p.xy * scale).rgb;
                return x * weight.x + y * weight.y + z * weight.z;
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

            void main() {
                vec3 normal = normalize(vNormal);
                float detail = 1.0;
                if (uTexScale > 0.0) {
                    vec3 tex = triplanar(vWorld, normal, uTexScale);
                    detail = 0.62 + 0.72 * dot(tex, vec3(0.3333));
                }
                vec3 albedo = uColor * detail;

                vec3 light = uAmbient * (0.72 + 0.28 * clamp(normal.y, 0.0, 1.0));
                light += uSunColor * max(dot(normal, normalize(-uSunDir)), 0.0)
                        * shadowAt(normal);

                vec3 viewDir = normalize(uCameraPos - vWorld);
                for (int i = 0; i < 4; i++) {
                    vec3 delta = uPointPos[i] - vWorld;
                    float distance = length(delta);
                    vec3 direction = delta / max(distance, 0.001);
                    float attenuation = clamp(
                            1.0 - distance / max(uPointRadius[i], 0.001), 0.0, 1.0);
                    attenuation *= attenuation;
                    float diffuse = max(dot(normal, direction), 0.0);
                    float specular = pow(max(dot(normal,
                            normalize(direction + viewDir)), 0.0), 28.0)
                            * 0.22 * uSpecular;
                    light += uPointColor[i] * attenuation * (diffuse + specular);
                }

                vec3 color = albedo * light + uColor * uEmissive;
                float cameraDistance = length(uCameraPos - vWorld);
                float fog = 1.0 - exp(-uFogDensity * uFogDensity
                        * cameraDistance * cameraDistance);
                color = mix(color, uFogColor, clamp(fog, 0.0, 1.0));
                color = pow(max(color, vec3(0.0)) * 0.82, vec3(1.0 / 2.2));
                float luminance = dot(color, vec3(0.299, 0.587, 0.114));
                color = mix(vec3(luminance), color, 1.12);
                outColor = vec4(color, 1.0);
            }
            """;

    private static final String VERTEX_DEPTH = """
            #version 330 core
            layout(location = 0) in vec3 aPos;
            uniform mat4 uLightVP;
            uniform mat4 uModel;
            void main() {
                gl_Position = uLightVP * uModel * vec4(aPos, 1.0);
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

    private static final String FRAGMENT_UI = """
            #version 330 core
            in vec2 vUV;
            in vec4 vColor;
            uniform sampler2D uTexture;
            out vec4 outColor;
            void main() {
                float alpha = texture(uTexture, vUV).a;
                outColor = vec4(vColor.rgb, vColor.a * alpha);
            }
            """;

    private enum MeshKind {
        CUBE,
        SPHERE,
        CYLINDER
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
    }

    private final DesktopWindow window;
    private final FontAtlas font;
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
    private final int shadowFbo;
    private final int shadowTexture;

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
    private int commandCount;
    private int spriteCount;

    private final Matrix4f projection = new Matrix4f();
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

    private Lighting lighting = new Lighting();
    private int width = 1;
    private int height = 1;
    private float uiScale = 1f;
    private float dpScale = 1f;
    private int uiVertexCount;
    private boolean uiPassActive;
    private boolean sceneFlushed;

    public GlRenderer(DesktopWindow window) {
        this.window = window;
        this.font = new FontAtlas();
        this.textures = new Textures();
        this.program3d = compile(VERTEX_3D, FRAGMENT_3D);
        this.programDepth = compile(VERTEX_DEPTH, FRAGMENT_DEPTH);
        this.programSprite = compile(VERTEX_SPRITE, FRAGMENT_SPRITE);
        this.programUi = compile(VERTEX_UI, FRAGMENT_UI);
        cacheUniforms(program3d, uniforms3d, "uProj", "uView", "uModel", "uLightVP",
                "uColor", "uEmissive", "uTexScale", "uSpecular", "uMaterial",
                "uShadowMap", "uShadowTexel", "uSunDir", "uSunColor", "uAmbient",
                "uCameraPos", "uFogColor", "uFogDensity", "uPointPos", "uPointColor",
                "uPointRadius");
        cacheUniforms(programDepth, uniformsDepth, "uLightVP", "uModel");
        cacheUniforms(programSprite, uniformsSprite, "uProj", "uView", "uSprite");
        cacheUniforms(programUi, uniformsUi, "uProj", "uTexture");

        this.cube = new Mesh(Meshes.cube());
        this.sphere = new Mesh(Meshes.sphere(18, 28));
        this.cylinder = new Mesh(Meshes.cylinder(28));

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
        uiPassActive = false;
        sceneFlushed = false;
    }

    @Override
    public void setUiScale(float scale) {
        this.uiScale = Math.max(0.8f, Math.min(1.4f, scale));
        updateMetrics();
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
        model.identity().translate(cx, cy, cz).scale(halfX, halfY, halfZ);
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
        model.identity().translate(cx, cy, cz).scale(radius, radius, radius);
        addCommand(MeshKind.SPHERE, red, green, blue, emissive, material, true);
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
    public void drawSprite(float cx, float cy, float cz, float width, float height,
                           Sprite sprite, float red, float green, float blue, float alpha) {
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
        };
    }

    private void flush3d() {
        if (sceneFlushed) {
            return;
        }
        sceneFlushed = true;
        if (commandCount == 0 && spriteCount == 0) {
            return;
        }
        renderShadowMap();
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
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, shadowFbo);
        GL11.glViewport(0, 0, SHADOW_SIZE, SHADOW_SIZE);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LESS);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glPolygonOffset(1.6f, 4f);
        GL20.glUseProgram(programDepth);
        uploadMatrix(uniformsDepth.get("uLightVP"), lightVp);
        int modelLocation = uniformsDepth.get("uModel");
        for (int i = 0; i < commandCount; i++) {
            DrawCommand command = commands.get(i);
            if (!command.castsShadow) {
                continue;
            }
            uploadMatrix(modelLocation, command.model);
            Mesh mesh = mesh(command.kind);
            mesh.bind();
            GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount,
                    GL11.GL_UNSIGNED_INT, 0L);
        }
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glViewport(0, 0, width, height);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
    }

    private void renderOpaque() {
        if (commandCount == 0) {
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
        GL20.glUniform3f(uniforms3d.get("uSunDir"),
                lighting.sunDirection().x, lighting.sunDirection().y,
                lighting.sunDirection().z);
        GL20.glUniform3f(uniforms3d.get("uSunColor"),
                lighting.sunColor().x, lighting.sunColor().y, lighting.sunColor().z);
        GL20.glUniform3f(uniforms3d.get("uAmbient"),
                lighting.ambient().x, lighting.ambient().y, lighting.ambient().z);
        GL20.glUniform3f(uniforms3d.get("uCameraPos"),
                cameraPosition.x, cameraPosition.y, cameraPosition.z);
        GL20.glUniform3f(uniforms3d.get("uFogColor"),
                lighting.fogColor().x, lighting.fogColor().y, lighting.fogColor().z);
        GL20.glUniform1f(uniforms3d.get("uFogDensity"), lighting.fogDensity());
        GL20.glUniform2f(uniforms3d.get("uShadowTexel"),
                1f / SHADOW_SIZE, 1f / SHADOW_SIZE);
        GL20.glUniform1i(uniforms3d.get("uMaterial"), 0);
        GL20.glUniform1i(uniforms3d.get("uShadowMap"), 1);

        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer positions = stack.mallocFloat(12);
            FloatBuffer colors = stack.mallocFloat(12);
            FloatBuffer radii = stack.mallocFloat(4);
            for (int i = 0; i < Lighting.MAX_POINT_LIGHTS; i++) {
                Lighting.PointLight light = lighting.pointLight(i);
                if (light == null) {
                    positions.put(0f).put(0f).put(0f);
                    colors.put(0f).put(0f).put(0f);
                    radii.put(0f);
                } else {
                    positions.put(light.position().x).put(light.position().y)
                            .put(light.position().z);
                    colors.put(light.color().x).put(light.color().y).put(light.color().z);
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
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        for (int i = 0; i < commandCount; i++) {
            DrawCommand command = commands.get(i);
            uploadMatrix(uniforms3d.get("uModel"), command.model);
            GL20.glUniform3f(uniforms3d.get("uColor"),
                    command.red, command.green, command.blue);
            GL20.glUniform1f(uniforms3d.get("uEmissive"), command.emissive);
            GL20.glUniform1f(uniforms3d.get("uTexScale"),
                    textureScale(command.material));
            GL20.glUniform1f(uniforms3d.get("uSpecular"),
                    specular(command.material));
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures.id(command.material));
            Mesh mesh = mesh(command.kind);
            mesh.bind();
            GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount,
                    GL11.GL_UNSIGNED_INT, 0L);
        }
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
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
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
                addBillboard(command);
                vertices += 6;
            }
            if (vertices == 0) {
                continue;
            }
            spriteBuffer.flip();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D,
                    sprite == Sprite.FLAME ? textures.flame() : textures.glow());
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

    private void addSpriteVertex(float x, float y, float z, float u, float v,
                                 SpriteCommand command) {
        spriteBuffer.put(x).put(y).put(z).put(u).put(v)
                .put(command.red).put(command.green).put(command.blue)
                .put(command.alpha);
    }

    private static float textureScale(Material material) {
        return switch (material) {
            case STONE -> 0.22f;
            case STONE_DARK -> 0.26f;
            case FLOOR -> 0.33f;
            case PLASTER -> 0.50f;
            case WOOD -> 0.28f;
            case WOOD_DARK -> 0.32f;
            case METAL -> 0.90f;
            case GOLD -> 0.80f;
            case CLOTH -> 1.10f;
            case NONE -> 0f;
        };
    }

    private static float specular(Material material) {
        return switch (material) {
            case METAL -> 1.0f;
            case GOLD -> 0.9f;
            case STONE, STONE_DARK, FLOOR -> 0.35f;
            default -> 0.08f;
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
        if (text == null || text.isEmpty() || sizeDp <= 0f) {
            return;
        }
        ensureUiPass();
        float scaleDp = sizeDp / FontAtlas.FONT_SIZE;
        float totalWidth = font.textWidth(text, sizeDp);
        float cursor = switch (align) {
            case LEFT -> x;
            case CENTER -> x - totalWidth / 2f;
            case RIGHT -> x - totalWidth;
        };
        for (int i = 0; i < text.length(); i++) {
            FontAtlas.Glyph glyph = font.glyph(text.charAt(i));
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
    public float textWidth(String text, float sizeDp) {
        return font.textWidth(text, sizeDp);
    }

    @Override
    public float lineHeight(float sizeDp) {
        return font.lineHeight(sizeDp);
    }

    @Override
    public float width() {
        return width / dpScale;
    }

    @Override
    public float height() {
        return height / dpScale;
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
        cube.dispose();
        sphere.dispose();
        cylinder.dispose();
        textures.close();
        GL30.glDeleteFramebuffers(shadowFbo);
        GL11.glDeleteTextures(shadowTexture);
        GL30.glDeleteVertexArrays(spriteVao);
        GL15.glDeleteBuffers(spriteVbo);
        GL30.glDeleteVertexArrays(uiVao);
        GL15.glDeleteBuffers(uiVbo);
        GL20.glDeleteProgram(program3d);
        GL20.glDeleteProgram(programDepth);
        GL20.glDeleteProgram(programSprite);
        GL20.glDeleteProgram(programUi);
        font.dispose();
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
