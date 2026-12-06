package ru.morgan.oldgames.core.render;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Перспективная камера. Камера фиксированная (2.5D): игры не управляют ею
 * свободно, для меню допускается медленное движение.
 */
public final class Camera {

    private final Vector3f position = new Vector3f(0f, 12f, 14f);
    private final Vector3f target = new Vector3f(0f, 0f, 0f);
    private final Vector3f up = new Vector3f(0f, 1f, 0f);
    private float fovDegrees = 52f;
    private float near = 0.1f;
    private float far = 250f;

    public Camera set(float px, float py, float pz, float tx, float ty, float tz) {
        position.set(px, py, pz);
        target.set(tx, ty, tz);
        return this;
    }

    public Vector3f position() {
        return position;
    }

    public Vector3f target() {
        return target;
    }

    public Camera fov(float degrees) {
        this.fovDegrees = degrees;
        return this;
    }

    public Camera clip(float nearPlane, float farPlane) {
        this.near = nearPlane;
        this.far = farPlane;
        return this;
    }

    public Matrix4f view(Matrix4f destination) {
        return destination.identity().lookAt(position, target, up);
    }

    public Matrix4f projection(float aspect, Matrix4f destination) {
        return destination.identity().perspective(
                (float) Math.toRadians(fovDegrees), aspect, near, far);
    }
}
