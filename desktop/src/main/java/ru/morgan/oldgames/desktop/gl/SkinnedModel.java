package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * GPU-часть скелетной модели: VAO/VBO/EBO с весами костей и albedo-текстурой.
 * Матрицы костей считает {@link SkinnedModelData}, сюда они приходят по кадру.
 */
final class SkinnedModel implements AutoCloseable {

    private static final int VERTEX_STRIDE = 16 * 4;

    private final SkinnedModelData data;
    private final List<GpuMesh> meshes;
    private final Set<Integer> textures;
    private final float[] boneMatrices;
    private final FloatBuffer boneBuffer;

    private SkinnedModel(SkinnedModelData data, List<GpuMesh> meshes,
                         Set<Integer> textures) {
        this.data = data;
        this.meshes = List.copyOf(meshes);
        this.textures = Set.copyOf(textures);
        this.boneMatrices = new float[data.boneCount() * 16];
        this.boneBuffer = BufferUtils.createFloatBuffer(data.boneCount() * 16);
    }

    static SkinnedModel load(SkinnedModelData data, int whiteTexture) {
        Map<String, Integer> uploaded = new HashMap<>();
        List<GpuMesh> meshes = new ArrayList<>(data.meshes().size());
        Set<Integer> textures = new HashSet<>();
        try {
            for (SkinnedModelData.MeshData mesh : data.meshes()) {
                int texture = whiteTexture;
                SkinnedModelData.TextureData definition = mesh.texture();
                if (definition != null) {
                    Integer cached = uploaded.get(definition.id());
                    if (cached == null) {
                        cached = uploadTexture(definition);
                        if (cached != null && cached != 0) {
                            uploaded.put(definition.id(), cached);
                        }
                    }
                    if (cached != null && cached != 0) {
                        texture = cached;
                        textures.add(texture);
                    }
                }
                meshes.add(new GpuMesh(mesh, texture));
            }
        } catch (RuntimeException ex) {
            for (GpuMesh mesh : meshes) {
                mesh.close();
            }
            for (int texture : textures) {
                GL11.glDeleteTextures(texture);
            }
            throw ex;
        }
        return new SkinnedModel(data, meshes, textures);
    }

    private static Integer uploadTexture(SkinnedModelData.TextureData texture) {
        BufferedImage image = null;
        try {
            if (texture.encoded() != null) {
                try (InputStream in = new ByteArrayInputStream(texture.encoded())) {
                    image = ImageIO.read(in);
                }
            } else if (texture.pixels() != null) {
                image = new BufferedImage(texture.width(), texture.height(),
                        BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, texture.width(), texture.height(),
                        texture.pixels(), 0, texture.width());
            } else if (texture.path() != null && Files.isRegularFile(texture.path())) {
                try (InputStream in = Files.newInputStream(texture.path())) {
                    image = ImageIO.read(in);
                }
            }
        } catch (IOException ex) {
            return null;
        }
        if (image == null) {
            return null;
        }
        // У glTF начало UV — верхний левый угол, и Assimp отдаёт их как есть;
        // строки не переворачиваем, иначе модель выбирает из палитры нижнюю
        // белую половину и выглядит неокрашенной.
        return Textures.upload(image, false, true, false);
    }

    SkinnedModelData data() {
        return data;
    }

    int meshCount() {
        return meshes.size();
    }

    void bind(int index) {
        GpuMesh mesh = meshes.get(index);
        GL30.glBindVertexArray(mesh.vao);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, mesh.texture);
    }

    int indexCount(int index) {
        return meshes.get(index).indexCount;
    }

    /** Считает матрицы костей клипа (или первого клипа) на указанный момент. */
    FloatBuffer pose(String clip, double timeSeconds) {
        return pose(clip, timeSeconds, null, 0d, 0f);
    }

    /**
     * Поза с кросс-фейдом: {@code blend=0} — {@code clip}, {@code blend=1} —
     * {@code blendClip} (перекрывающий клип, может быть {@code null}).
     */
    FloatBuffer pose(String clip, double timeSeconds,
                     String blendClip, double blendTime, float blend) {
        return pose(clip, timeSeconds, blendClip, blendTime, blend,
                null, 0f, 0f);
    }

    /**
     * Поза с перекрытием и дополнительным поворотом кости {@code turnBone}
     * (например, следящая за мячом голова мага).
     */
    FloatBuffer pose(String clip, double timeSeconds,
                     String blendClip, double blendTime, float blend,
                     String turnBone, float turnYaw, float turnPitch) {
        SkinnedModelData.Clip animation = data.clip(clip);
        if (animation == null) {
            animation = data.firstClip();
        }
        SkinnedModelData.Clip overlay = data.clip(blendClip);
        data.evaluateBlend(animation, timeSeconds, overlay, blendTime,
                Math.max(0f, Math.min(1f, blend)), turnBone, turnYaw, turnPitch,
                boneMatrices);
        boneBuffer.clear();
        boneBuffer.put(boneMatrices);
        boneBuffer.flip();
        return boneBuffer;
    }

    @Override
    public void close() {
        for (GpuMesh mesh : meshes) {
            mesh.close();
        }
        for (int texture : textures) {
            GL11.glDeleteTextures(texture);
        }
    }

    private static final class GpuMesh {

        private final int vao;
        private final int vbo;
        private final int ebo;
        private final int indexCount;
        private final int texture;

        private GpuMesh(SkinnedModelData.MeshData data, int texture) {
            this.indexCount = data.indices().length;
            this.texture = texture;
            this.vao = GL30.glGenVertexArrays();
            GL30.glBindVertexArray(vao);

            ByteBuffer buffer = BufferUtils.createByteBuffer(
                    data.vertices().length / 8 * VERTEX_STRIDE);
            for (int vertex = 0; vertex < data.vertices().length / 8; vertex++) {
                int offset = vertex * 8;
                buffer.putFloat(data.vertices()[offset]);
                buffer.putFloat(data.vertices()[offset + 1]);
                buffer.putFloat(data.vertices()[offset + 2]);
                buffer.putFloat(data.vertices()[offset + 3]);
                buffer.putFloat(data.vertices()[offset + 4]);
                buffer.putFloat(data.vertices()[offset + 5]);
                buffer.putFloat(data.vertices()[offset + 6]);
                buffer.putFloat(data.vertices()[offset + 7]);
                int boneOffset = vertex * 4;
                buffer.putInt(data.boneIds()[boneOffset]);
                buffer.putInt(data.boneIds()[boneOffset + 1]);
                buffer.putInt(data.boneIds()[boneOffset + 2]);
                buffer.putInt(data.boneIds()[boneOffset + 3]);
                buffer.putFloat(data.weights()[boneOffset]);
                buffer.putFloat(data.weights()[boneOffset + 1]);
                buffer.putFloat(data.weights()[boneOffset + 2]);
                buffer.putFloat(data.weights()[boneOffset + 3]);
            }
            buffer.flip();

            this.vbo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_STATIC_DRAW);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false,
                    VERTEX_STRIDE, 0L);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(1, 3, GL11.GL_FLOAT, false,
                    VERTEX_STRIDE, 3L * 4L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false,
                    VERTEX_STRIDE, 6L * 4L);
            GL20.glEnableVertexAttribArray(2);
            GL30.glVertexAttribIPointer(3, 4, GL11.GL_INT, VERTEX_STRIDE, 8L * 4L);
            GL20.glEnableVertexAttribArray(3);
            GL20.glVertexAttribPointer(4, 4, GL11.GL_FLOAT, false,
                    VERTEX_STRIDE, 12L * 4L);
            GL20.glEnableVertexAttribArray(4);

            IntBuffer indices = BufferUtils.createIntBuffer(data.indices().length);
            indices.put(data.indices()).flip();
            this.ebo = GL15.glGenBuffers();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ebo);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices,
                    GL15.GL_STATIC_DRAW);
            GL30.glBindVertexArray(0);
        }

        private void close() {
            GL30.glDeleteVertexArrays(vao);
            GL15.glDeleteBuffers(vbo);
            GL15.glDeleteBuffers(ebo);
        }
    }
}
