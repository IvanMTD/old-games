package ru.morgan.oldgames.core.game;

/** Строки HUD, которые заполняет игра; рисует их ядро. */
public final class HudModel {

    private String left = "";
    private String center = "";
    private String right = "";

    public void set(String left, String center, String right) {
        this.left = left == null ? "" : left;
        this.center = center == null ? "" : center;
        this.right = right == null ? "" : right;
    }

    public String left() {
        return left;
    }

    public String center() {
        return center;
    }

    public String right() {
        return right;
    }
}
