package ru.morgan.oldgames.core.ui;

/** Прямоугольник в dp: левый верхний угол, ширина и высота. */
public record Rect(float x, float y, float width, float height) {

    public boolean contains(float px, float py) {
        return px >= x && px <= x + width && py >= y && py <= y + height;
    }

    public float centerX() {
        return x + width / 2f;
    }

    public float centerY() {
        return y + height / 2f;
    }
}
