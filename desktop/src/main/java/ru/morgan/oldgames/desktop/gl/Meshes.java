package ru.morgan.oldgames.desktop.gl;

/** Процедурные меши M1: куб, сфера, цилиндр (позиция + нормаль). */
final class Meshes {

    record Data(float[] vertices, int[] indices) {
    }

    private Meshes() {
    }

    static Data cube() {
        float[] vertices = {
                1f, -1f, -1f, 1f, 0f, 0f,
                1f, 1f, -1f, 1f, 0f, 0f,
                1f, 1f, 1f, 1f, 0f, 0f,
                1f, -1f, 1f, 1f, 0f, 0f,

                -1f, -1f, 1f, -1f, 0f, 0f,
                -1f, 1f, 1f, -1f, 0f, 0f,
                -1f, 1f, -1f, -1f, 0f, 0f,
                -1f, -1f, -1f, -1f, 0f, 0f,

                -1f, 1f, -1f, 0f, 1f, 0f,
                -1f, 1f, 1f, 0f, 1f, 0f,
                1f, 1f, 1f, 0f, 1f, 0f,
                1f, 1f, -1f, 0f, 1f, 0f,

                -1f, -1f, 1f, 0f, -1f, 0f,
                -1f, -1f, -1f, 0f, -1f, 0f,
                1f, -1f, -1f, 0f, -1f, 0f,
                1f, -1f, 1f, 0f, -1f, 0f,

                -1f, -1f, 1f, 0f, 0f, 1f,
                1f, -1f, 1f, 0f, 0f, 1f,
                1f, 1f, 1f, 0f, 0f, 1f,
                -1f, 1f, 1f, 0f, 0f, 1f,

                1f, -1f, -1f, 0f, 0f, -1f,
                -1f, -1f, -1f, 0f, 0f, -1f,
                -1f, 1f, -1f, 0f, 0f, -1f,
                1f, 1f, -1f, 0f, 0f, -1f
        };
        int[] indices = new int[36];
        for (int face = 0; face < 6; face++) {
            int base = face * 4;
            int index = face * 6;
            indices[index] = base;
            indices[index + 1] = base + 1;
            indices[index + 2] = base + 2;
            indices[index + 3] = base;
            indices[index + 4] = base + 2;
            indices[index + 5] = base + 3;
        }
        return new Data(vertices, indices);
    }

    static Data sphere(int stacks, int slices) {
        float[] vertices = new float[(stacks + 1) * (slices + 1) * 6];
        int[] indices = new int[stacks * slices * 6];
        int vertexIndex = 0;
        for (int stack = 0; stack <= stacks; stack++) {
            double theta = Math.PI * stack / stacks;
            float sinTheta = (float) Math.sin(theta);
            float cosTheta = (float) Math.cos(theta);
            for (int slice = 0; slice <= slices; slice++) {
                double phi = 2d * Math.PI * slice / slices;
                float x = sinTheta * (float) Math.cos(phi);
                float y = cosTheta;
                float z = sinTheta * (float) Math.sin(phi);
                vertices[vertexIndex++] = x;
                vertices[vertexIndex++] = y;
                vertices[vertexIndex++] = z;
                vertices[vertexIndex++] = x;
                vertices[vertexIndex++] = y;
                vertices[vertexIndex++] = z;
            }
        }
        int index = 0;
        for (int stack = 0; stack < stacks; stack++) {
            for (int slice = 0; slice < slices; slice++) {
                int first = stack * (slices + 1) + slice;
                int second = first + slices + 1;
                indices[index++] = first;
                indices[index++] = second;
                indices[index++] = first + 1;
                indices[index++] = first + 1;
                indices[index++] = second;
                indices[index++] = second + 1;
            }
        }
        return new Data(vertices, indices);
    }

    static Data cylinder(int segments) {
        int ringVertices = (segments + 1) * 2;
        int topCenter = ringVertices;
        int bottomCenter = ringVertices + 1;
        float[] vertices = new float[(ringVertices + 2) * 6];
        int index = 0;
        for (int segment = 0; segment <= segments; segment++) {
            double angle = 2d * Math.PI * segment / segments;
            float nx = (float) Math.cos(angle);
            float nz = (float) Math.sin(angle);
            // Нижнее кольцо.
            vertices[index++] = nx;
            vertices[index++] = -0.5f;
            vertices[index++] = nz;
            vertices[index++] = nx;
            vertices[index++] = 0f;
            vertices[index++] = nz;
            // Верхнее кольцо.
            vertices[index++] = nx;
            vertices[index++] = 0.5f;
            vertices[index++] = nz;
            vertices[index++] = nx;
            vertices[index++] = 0f;
            vertices[index++] = nz;
        }
        vertices[index++] = 0f;
        vertices[index++] = 0.5f;
        vertices[index++] = 0f;
        vertices[index++] = 0f;
        vertices[index++] = 1f;
        vertices[index++] = 0f;
        vertices[index++] = 0f;
        vertices[index++] = -0.5f;
        vertices[index++] = 0f;
        vertices[index++] = 0f;
        vertices[index++] = -1f;
        vertices[index++] = 0f;

        int[] indices = new int[segments * 12 + segments * 6];
        int cursor = 0;
        for (int segment = 0; segment < segments; segment++) {
            int bottom0 = segment * 2;
            int top0 = bottom0 + 1;
            int bottom1 = bottom0 + 2;
            int top1 = top0 + 2;
            indices[cursor++] = bottom0;
            indices[cursor++] = top0;
            indices[cursor++] = bottom1;
            indices[cursor++] = bottom1;
            indices[cursor++] = top0;
            indices[cursor++] = top1;
        }
        for (int segment = 0; segment < segments; segment++) {
            int top0 = segment * 2 + 1;
            int top1 = top0 + 2;
            indices[cursor++] = topCenter;
            indices[cursor++] = top0;
            indices[cursor++] = top1;
        }
        for (int segment = 0; segment < segments; segment++) {
            int bottom0 = segment * 2;
            int bottom1 = bottom0 + 2;
            indices[cursor++] = bottomCenter;
            indices[cursor++] = bottom1;
            indices[cursor++] = bottom0;
        }
        return new Data(vertices, indices);
    }
}
