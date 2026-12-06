package ru.morgan.oldgames.core.platform;

/** Заглушка звука: интерфейс соблюдён, звука нет. */
public final class SilentAudio implements Audio {

    @Override
    public void play(Cue cue) {
        // M1: звуковые паки появятся вместе с ассетами; заглушка намеренно молчит.
    }

    @Override
    public void setMusic(MusicTrack track) {
        // M1: музыка не подключена.
    }

    @Override
    public void setVolumes(float master, float music, float sfx) {
        // M1: громкость применяется, когда появится аудио-бэкенд.
    }

    @Override
    public void close() {
        // Освобождать нечего.
    }
}
