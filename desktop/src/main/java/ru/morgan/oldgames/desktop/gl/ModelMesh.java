package ru.morgan.oldgames.desktop.gl;

import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.InputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Меш внешней модели (gnome, канделябр) в формате {@code tools/gltf-to-mesh.mjs}:
 * позиция, нормаль, UV и одна diffuse-текстура. Модель уже нормирована по высоте
 * в 1.0 и стоит на Y=0, поэтому масштабируется одним множителем.
 */
final class ModelMesh implements AutoCloseable {

    private final int vao;
    private final int vbo;
    private final int ebo;
    private final int indexCount;
    private final int texture;

    private ModelMesh(Data data, int texture) {
        this.indexCount = data.indexCount();
        this.texture = texture;
        this.vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        this.vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data.vertices(), GL15.GL_STATIC_DRAW);
        int stride = 8 * 4;
        GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0L);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(1, 3, GL11.GL_FLOAT, false, stride, 3L * 4L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(2, 2, GL11.GL_FLOAT, false, stride, 6L * 4L);
        GL20.glEnableVertexAttribArray(2);
        this.ebo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ebo);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, data.indices(), GL15.GL_STATIC_DRAW);
        GL30.glBindVertexArray(0);
    }

    static ModelMesh load(Path path) throws IOException {
        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(Files.newInputStream(path)))) {
            byte[] magic = new byte[4];
            in.readFully(magic);
            if (!"MESH".equals(new String(magic, java.nio.charset.StandardCharsets.US_ASCII))) {
                throw new IOException("Неизвестный формат модели: " + path);
            }
            int version = readInt(in);
            if (version != 1) {
                throw new IOException("Неподдерживаемая версия модели: " + version);
            }
            int vertexCount = readInt(in);
            int indexCount = readInt(in);
            for (int i = 0; i < 6; i++) {
                readFloat(in);
            }
            ByteBuffer vertices = BufferUtils.createByteBuffer(vertexCount * 8 * 4);
            for (int i = 0; i < vertexCount; i++) {
                for (int component = 0; component < 8; component++) {
                    float value = readFloat(in);
                    // glTF считает V от верхней кромки текстуры, а OpenGL — от
                    // нижней: без переворота лицо гнома натягивалось бородой.
                    if (component == 7) {
                        value = 1f - value;
                    }
                    vertices.putFloat(value);
                }
            }
            vertices.flip();
            ByteBuffer indices = BufferUtils.createByteBuffer(indexCount * 4);
            for (int i = 0; i < indexCount; i++) {
                indices.putInt(readInt(in));
            }
            indices.flip();
            int textureNameLength = readInt(in);
            byte[] textureName = new byte[textureNameLength];
            in.readFully(textureName);
            Path texturePath = path.getParent().resolve(
                    new String(textureName, java.nio.charset.StandardCharsets.UTF_8));
            int texture = loadTexture(texturePath);
            return new ModelMesh(new Data(vertices, indices, indexCount), texture);
        } catch (EOFException ex) {
            throw new IOException("Обрезанный файл модели: " + path, ex);
        }
    }

    private static int readInt(DataInputStream in) throws IOException {
        return Integer.reverseBytes(in.readInt());
    }

    private static float readFloat(DataInputStream in) throws IOException {
        return Float.intBitsToFloat(Integer.reverseBytes(in.readInt()));
    }

    private static int loadTexture(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new IOException("Нет текстуры модели: " + path);
        }
        try (InputStream in = Files.newInputStream(path)) {
            BufferedImage image = javax.imageio.ImageIO.read(in);
            if (image == null) {
                throw new IOException("Не удалось прочитать текстуру: " + path);
            }
            return Textures.upload(image, false, true);
        }
    }

    void bind() {
        GL30.glBindVertexArray(vao);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }

    int indexCount() {
        return indexCount;
    }

    @Override
    public void close() {
        GL30.glDeleteVertexArrays(vao);
        GL15.glDeleteBuffers(vbo);
        GL15.glDeleteBuffers(ebo);
        GL11.glDeleteTextures(texture);
    }

    private record Data(ByteBuffer vertices, ByteBuffer indices, int indexCount) {
    }
}
