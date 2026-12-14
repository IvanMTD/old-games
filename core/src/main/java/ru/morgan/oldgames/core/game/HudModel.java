package ru.morgan.oldgames.core.game;

/**
 * Строки HUD и короткие экранные эффекты, которые заполняет игра, а рисует
 * ядро. Помимо счёта здесь живут огненный анонс начала розыгрыша
 * («Сражайтесь!» / «Fight!») и приз зрителю-магу: очко появляется на ладони и
 * летит в HUD. Времена заданы здесь, чтобы игра и рисующий их экран не
 * разошлись в тайминге.
 */
public final class HudModel {

    /** Сколько секунд на экране держится огненная надпись начала розыгрыша. */
    public static final float ANNOUNCEMENT_SECONDS = 1.5f;
    /** Огненный шар на ладони разгорается до этого момента. */
    public static final float AWARD_SPAWN_SECONDS = 0.30f;
    /** В этот момент очко долетает до HUD: тогда же игра прибавляет счёт. */
    public static final float AWARD_ARRIVAL_SECONDS = 1.25f;
    /**
     * Полная длительность сцены вручения очка: совпадает с клипом мага
     * {@code point on left}/{@code point on right} — 59 интервалов по 30 fps.
     */
    public static final float AWARD_TOTAL_SECONDS = 59f / 30f;

    private String left = "";
    private String center = "";
    private String right = "";

    private float announcementAge = -1f;

    private boolean awardActive;
    /** -1 — очко игроку (слева), +1 — сопернику (справа). */
    private int awardSide;
    private int awardPoints;
    private float awardAge;
    /** Экранная точка ладони мага (доли окна: 0 — левый/верхний край). */
    private float awardAnchorX = 0.5f;
    private float awardAnchorY = 0.5f;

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

    /** Начать огненный анонс заново (в начале каждого розыгрыша). */
    public void announce() {
        announcementAge = 0f;
    }

    /** Возраст анонса в секундах; отрицательный — анонса нет. */
    public float announcementAge() {
        return announcementAge;
    }

    public void setAnnouncementAge(float age) {
        announcementAge = age;
    }

    public void clearAnnouncement() {
        announcementAge = -1f;
    }

    /** Запустить сцену вручения очка: side -1 игроку (слева), +1 сопернику. */
    public void beginAward(int side, int points) {
        awardActive = true;
        awardSide = side < 0 ? -1 : 1;
        awardPoints = Math.max(1, points);
        awardAge = 0f;
    }

    public void setAwardAge(float age) {
        awardAge = age;
    }

    public void setAwardAnchor(float x, float y) {
        awardAnchorX = x;
        awardAnchorY = y;
    }

    public void endAward() {
        awardActive = false;
    }

    public boolean awardActive() {
        return awardActive;
    }

    public int awardSide() {
        return awardSide;
    }

    public int awardPoints() {
        return awardPoints;
    }

    public float awardAge() {
        return awardAge;
    }

    public float awardAnchorX() {
        return awardAnchorX;
    }

    public float awardAnchorY() {
        return awardAnchorY;
    }
}
