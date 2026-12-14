package ru.morgan.oldgames.core.platform;

/**
 * Звук. В M1 контракт заморожен, но реализация платформы — заглушка:
 * фактическое аудио подключается вместе с паками ассетов (M2).
 */
public interface Audio extends AutoCloseable {

    /** Короткие игровые и интерфейсные эффекты. */
    enum Cue {
        UI_CLICK,
        PADDLE_HIT,
        WALL_HIT,
        GOAL,
        WIN,
        LOSE,
        /** Синтетический голос начала розыгрыша: «Сражайтесь!». */
        FIGHT_RU,
        /** Синтетический голос начала розыгрыша: «Fight!». */
        FIGHT_EN
    }

    /** Фоновые треки. */
    enum MusicTrack {
        NONE,
        MENU,
        BATTLE
    }

    void play(Cue cue);

    void setMusic(MusicTrack track);

    void setVolumes(float master, float music, float sfx);

    @Override
    void close();
}
