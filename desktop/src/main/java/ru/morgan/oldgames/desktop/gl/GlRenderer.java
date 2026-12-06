package ru.morgan.oldgames.desktop.gl;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import ru.morgan.oldgames.core.render.Camera;
import ru.morgan.oldgames.core.render.Lighting;
import ru.morgan.oldgames.core.render.Renderer;
import ru.morgan.oldgames.core.render.TextAlign;
import ru.morgan.oldgames.core.render.UiRenderer;
import ru.morgan.oldgames.desktop.DesktopWindow;

/**
 * OpenGL 3.3 core рендерер: процедурные меши с простым освещением и туманом,
 * плюс батчированный 2D-слой UI с растровым атласом шрифта.
 */
public final class GlRenderer implements Renderer, UiRenderer {

    private static final int MAX_UI_VERTICES = 65_536;

    private static final String VERTEX_3D = """
            #version 330 core
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNormal;

            uniform mat4 uProj;
            uniform mat4 uView;
            uniform mat4 uModel;
            uniform vec3 uColor;
            uniform float uEmissive;
            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uAmbient;
            uniform vec3 uCameraPos;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform vec3 uPointPos[4];
            uniform vec3 uPointColor[4];
            uniform float uPointRadius[4];

            out vec3 vColor;

            void main() {
                vec4 world = uModel * vec4(aPos, 1.0);
                vec3 normal = normalize(mat3(uModel) * aNormal);
                vec3 light = uAmbient + uSunColor * max(dot(normal, normalize(-uSunDir)), 0.0);
                for (int i = 0; i < 4; i++) {
                    vec3 delta = uPointPos[i] - world.xyz;
                    float distance = length(delta);
                    float attenuation = clamp(1.0 - distance / max(uPointRadius[i], 0.001), 0.0, 1.0);
                    attenuation *= attenuation;
                    light += uPointColor[i] * attenuation
                            * max(dot(normal, normalize(delta + vec3(0.0001))), 0.0);
                }
                vec3 color = uColor * (light + uEmissive);
                float cameraDistance = length(uCameraPos - world.xyz);
                float fog = 1.0 - exp(-uFogDensity * uFogDensity * cameraDistance * cameraDistance);
                vColor = mix(color, uFogColor, clamp(fog, 0.0, 1.0));
                gl_Position = uProj * uView * world;
            }
            """;

    private static final String FRAGMENT_3D = """
            #version 330 core
            in vec3 vColor;
            out vec4 outColor;
            void main() {
                outColor = vec4(vColor, 1.0);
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

    private final DesktopWindow window;
    private final FontAtlas font;
    private final int program3d;
    private final int programUi;
    private final Map<String, Integer> uniforms3d = new HashMap<>();
    private final Map<String, Integer> uniformsUi = new HashMap<>();

    private final Mesh cube;
    private final Mesh sphere;
    private final Mesh cylinder;

    private final int uiVao;
    private final int uiVbo;
    private final FloatBuffer uiBuffer = BufferUtils.createFloatBuffer(MAX_UI_VERTICES * 8);
    private final FloatBuffer matrixBuffer = BufferUtils.createFloatBuffer(16);

    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f viewMatrix = new Matrix4f();
    private final Matrix4f model = new Matrix4f();
    private final Matrix4f uiProjection = new Matrix4f();
    private final Vector3f cameraPosition = new Vector3f();

    private Lighting lighting = new Lighting();
    private int width = 1;
    private int height = 1;
    private float uiScale = 1f;
    private float dpScale = 1f;
    private int uiVertexCount;
    private boolean in3dPass;
    private boolean uiPassActive;

    public GlRenderer(DesktopWindow window) {
        this.window = window;
        this.font = new FontAtlas();
        this.program3d = compile(VERTEX_3D, FRAGMENT_3D);
        this.programUi = compile(VERTEX_UI, FRAGMENT_UI);
        cacheUniforms(program3d, uniforms3d, "uProj", "uView", "uModel", "uColor", "uEmissive",
                "uSunDir", "uSunColor", "uAmbient", "uCameraPos", "uFogColor", "uFogDensity",
                "uPointPos", "uPointColor", "uPointRadius");
        cacheUniforms(programUi, uniformsUi, "uProj", "uTexture");
        this.cube = new Mesh(Meshes.cube());
        this.sphere = new Mesh(Meshes.sphere(16, 24));
        this.cylinder = new Mesh(Meshes.cylinder(24));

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
        GL11.glViewport(0, 0, width, height);
        GL11.glClearColor(0.035f, 0.030f, 0.034f, 1f);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        uiBuffer.clear();
        uiVertexCount = 0;
        in3dPass = false;
        uiPassActive = false;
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
        camera.view(viewMatrix);
        camera.projection(width / (float) height, projection);
    }

    @Override
    public void setLighting(Lighting lighting) {
        this.lighting = lighting;
    }

    @Override
    public void drawBox(float cx, float cy, float cz, float halfX, float halfY, float halfZ,
                        float red, float green, float blue, float emissive) {
        model.identity().translate(cx, cy, cz).scale(halfX, halfY, halfZ);
        draw(cube, red, green, blue, emissive);
    }

    @Override
    public void drawSphere(float cx, float cy, float cz, float radius,
                           float red, float green, float blue, float emissive) {
        model.identity().translate(cx, cy, cz).scale(radius, radius, radius);
        draw(sphere, red, green, blue, emissive);
    }

    @Override
    public void drawCylinder(float cx, float cy, float cz, float radius, float height,
                             float red, float green, float blue, float emissive) {
        model.identity().translate(cx, cy, cz).scale(radius, height, radius);
        draw(cylinder, red, green, blue, emissive);
    }

    private void draw(Mesh mesh, float red, float green, float blue, float emissive) {
        begin3dPass();
        matrixBuffer.clear();
        model.get(matrixBuffer);
        GL20.glUniformMatrix4fv(uniforms3d.get("uModel"), false, matrixBuffer);
        GL20.glUniform3f(uniforms3d.get("uColor"), red, green, blue);
        GL20.glUniform1f(uniforms3d.get("uEmissive"), emissive);
        mesh.bind();
        GL11.glDrawElements(GL11.GL_TRIANGLES, mesh.indexCount, GL11.GL_UNSIGNED_INT, 0L);
    }

    private void begin3dPass() {
        if (in3dPass) {
            return;
        }
        if (uiPassActive) {
            flushUi();
        }
        GL20.glUseProgram(program3d);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        matrixBuffer.clear();
        projection.get(matrixBuffer);
        GL20.glUniformMatrix4fv(uniforms3d.get("uProj"), false, matrixBuffer);
        matrixBuffer.clear();
        viewMatrix.get(matrixBuffer);
        GL20.glUniformMatrix4fv(uniforms3d.get("uView"), false, matrixBuffer);

        GL20.glUniform3f(uniforms3d.get("uSunDir"),
                lighting.sunDirection().x, lighting.sunDirection().y, lighting.sunDirection().z);
        GL20.glUniform3f(uniforms3d.get("uSunColor"),
                lighting.sunColor().x, lighting.sunColor().y, lighting.sunColor().z);
        GL20.glUniform3f(uniforms3d.get("uAmbient"),
                lighting.ambient().x, lighting.ambient().y, lighting.ambient().z);
        GL20.glUniform3f(uniforms3d.get("uCameraPos"),
                cameraPosition.x, cameraPosition.y, cameraPosition.z);
        GL20.glUniform3f(uniforms3d.get("uFogColor"),
                lighting.fogColor().x, lighting.fogColor().y, lighting.fogColor().z);
        GL20.glUniform1f(uniforms3d.get("uFogDensity"), lighting.fogDensity());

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
        in3dPass = true;
        uiPassActive = false;
    }

    private void ensureUiPass() {
        if (uiPassActive) {
            return;
        }
        GL20.glUseProgram(programUi);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, font.textureId());
        GL20.glUniform1i(uniformsUi.get("uTexture"), 0);
        GL30.glBindVertexArray(uiVao);
        in3dPass = false;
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
        matrixBuffer.clear();
        uiProjection.get(matrixBuffer);
        GL20.glUniformMatrix4fv(uniformsUi.get("uProj"), false, matrixBuffer);
        uiBuffer.flip();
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
        flushUi();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
    }

    public void dispose() {
        cube.dispose();
        sphere.dispose();
        cylinder.dispose();
        GL30.glDeleteVertexArrays(uiVao);
        GL15.glDeleteBuffers(uiVbo);
        GL20.glDeleteProgram(program3d);
        GL20.glDeleteProgram(programUi);
        font.dispose();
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

    private static void cacheUniforms(int program, Map<String, Integer> target, String... names) {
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
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, data.indices(), GL15.GL_STATIC_DRAW);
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
