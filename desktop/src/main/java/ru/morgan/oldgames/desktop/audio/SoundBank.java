package ru.morgan.oldgames.desktop.audio;

import java.io.InputStream;
import java.io.IOException;

import ru.morgan.oldgames.core.platform.Audio;

/**
 * Звуковой банк: PCM 16 бит, моно, 44.1 кГц. Эффекты и музыкальные подложки
 * синтезируются в памяти, поэтому им не нужны внешние ассеты. Два голоса начала
 * розыгрыша («Сражайтесь!» и «Fight!») — заранее синтезированные TTS-фразы,
 * лежащие готовым PCM в ресурсах {@code /audio}; они читаются в память при
 * старте. Когда появятся паки (M2), банк можно заменить загрузкой файлов, не
 * меняя контракт {@link Audio}.
 */
public final class SoundBank {

    public static final int SAMPLE_RATE = 44_100;

    /** Длины петель: четыре аккорда, на границе петли огибающая равна нулю. */
    public static final double MENU_SECONDS = 6.4d;
    public static final double BATTLE_SECONDS = 3.2d;

    private static final double TWO_PI = Math.PI * 2d;

    private SoundBank() {
    }

    /** Короткий звук по игровому событию. */
    public static short[] cue(Audio.Cue cue) {
        return switch (cue) {
            case UI_CLICK -> click();
            case PADDLE_HIT -> hit(330d, 0.09d, 0.45d, 0.35d);
            case WALL_HIT -> hit(196d, 0.07d, 0.35d, 0.30d);
            case GOAL -> arpeggio(new double[] {440d, 554.37d, 659.25d}, 0.09d, 0.34d);
            case WIN -> arpeggio(new double[] {523.25d, 659.25d, 783.99d, 1046.5d},
                    0.12d, 0.38d);
            case LOSE -> arpeggio(new double[] {329.63d, 261.63d, 196d}, 0.17d, 0.38d);
            case FIGHT_RU -> voice("/audio/fight_ru.pcm");
            case FIGHT_EN -> voice("/audio/fight_en.pcm");
        };
    }

    /** Зацикленная музыкальная подложка; {@link Audio.MusicTrack#NONE} даёт пустой массив. */
    public static short[] music(Audio.MusicTrack track) {
        return switch (track) {
            case NONE -> new short[0];
            case MENU -> menuLoop();
            case BATTLE -> battleLoop();
        };
    }

    /** Готовая голосовая фраза: знаковый PCM 16 бит little-endian из ресурса. */
    private static short[] voice(String resource) {
        try (InputStream stream = SoundBank.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("Не найден голосовой ресурс: " + resource);
            }
            byte[] bytes = stream.readAllBytes();
            short[] pcm = new short[bytes.length / 2];
            for (int i = 0; i < pcm.length; i++) {
                int low = bytes[i * 2] & 0xFF;
                int high = bytes[i * 2 + 1];
                pcm[i] = (short) ((high << 8) | low);
            }
            return pcm;
        } catch (IOException ex) {
            throw new IllegalStateException("Не удалось прочитать голос: " + resource, ex);
        }
    }

    private static short[] click() {
        float[] out = buffer(0.05d);
        addTone(out, 0d, 0.05d, 880d, 0.28d, Wave.SQUARE, 4d);
        addNoise(out, 0d, 0.03d, 0.10d);
        return pcm(out);
    }

    private static short[] hit(double frequency, double duration, double gain, double noise) {
        float[] out = buffer(duration);
        addTone(out, 0d, duration, frequency, gain, Wave.TRIANGLE, 5d);
        addNoise(out, 0d, duration, noise);
        return pcm(out);
    }

    private static short[] arpeggio(double[] notes, double noteSeconds, double gain) {
        float[] out = buffer(notes.length * noteSeconds + 0.05d);
        for (int i = 0; i < notes.length; i++) {
            addTone(out, i * noteSeconds, noteSeconds + 0.05d, notes[i], gain,
                    Wave.TRIANGLE, 4d);
        }
        return pcm(out);
    }

    private static short[] menuLoop() {
        float[] out = buffer(MENU_SECONDS);
        double[][] chords = {
                {220d, 261.63d, 329.63d},   // Am
                {174.61d, 220d, 261.63d},   // F
                {130.81d, 164.81d, 196d},   // C
                {196d, 246.94d, 293.66d}    // G
        };
        double chordSeconds = MENU_SECONDS / chords.length;
        for (int i = 0; i < chords.length; i++) {
            addChord(out, i * chordSeconds, chordSeconds, chords[i], 0.12d, 0d);
        }
        return pcm(out);
    }

    private static short[] battleLoop() {
        float[] out = buffer(BATTLE_SECONDS);
        double[][] chords = {
                {146.83d, 174.61d, 220d},   // Dm
                {116.54d, 146.83d, 174.61d}, // Bb
                {130.81d, 174.61d, 220d},   // F
                {130.81d, 164.81d, 196d}    // C
        };
        double chordSeconds = BATTLE_SECONDS / chords.length;
        for (int i = 0; i < chords.length; i++) {
            addChord(out, i * chordSeconds, chordSeconds, chords[i], 0.10d, 4d);
        }
        return pcm(out);
    }

    private static float[] buffer(double seconds) {
        return new float[(int) Math.round(seconds * SAMPLE_RATE)];
    }

    /**
     * Нота с быстрой атакой и экспоненциальным спадом: форма короткого удара.
     * Чем больше {@code decay}, тем короче слышимая часть.
     */
    private static void addTone(float[] out, double startSeconds, double seconds,
                                double frequency, double gain, Wave wave, double decay) {
        int from = (int) Math.round(startSeconds * SAMPLE_RATE);
        int count = (int) Math.round(seconds * SAMPLE_RATE);
        for (int i = 0; i < count && from + i < out.length; i++) {
            double t = i / (double) SAMPLE_RATE;
            double u = i / (double) count;
            double attack = Math.min(1d, u / 0.01d);
            double envelope = attack * Math.exp(-decay * u);
            out[from + i] += (float) (wave.value(TWO_PI * frequency * t) * gain * envelope);
        }
    }

    /** Шумовой щелчок, который делает удар «деревянным»; амплитуда тоже спадает. */
    private static void addNoise(float[] out, double startSeconds, double seconds,
                                 double gain) {
        int from = (int) Math.round(startSeconds * SAMPLE_RATE);
        int count = (int) Math.round(seconds * SAMPLE_RATE);
        int seed = (int) Math.round(startSeconds * 1_000d) * 31 + count;
        java.util.Random random = new java.util.Random(seed);
        for (int i = 0; i < count && from + i < out.length; i++) {
            double u = i / (double) count;
            double attack = Math.min(1d, u / 0.01d);
            double envelope = attack * Math.exp(-8d * u);
            double noise = random.nextDouble() * 2d - 1d;
            out[from + i] += (float) (noise * gain * envelope);
        }
    }

    /**
     * Аккорд-подушка: огибающая «горбом» обнуляется на границах, поэтому петля
     * сшивается без щелчка. {@code pulseHz > 0} добавляет пульсацию.
     */
    private static void addChord(float[] out, double startSeconds, double seconds,
                                 double[] frequencies, double gain, double pulseHz) {
        int from = (int) Math.round(startSeconds * SAMPLE_RATE);
        int count = (int) Math.round(seconds * SAMPLE_RATE);
        for (int i = 0; i < count && from + i < out.length; i++) {
            double t = (startSeconds * SAMPLE_RATE + i) / (double) SAMPLE_RATE;
            double u = i / (double) count;
            double envelope = Math.sin(Math.PI * u);
            if (pulseHz > 0d) {
                envelope *= 0.65d + 0.35d * (0.5d + 0.5d * Math.sin(TWO_PI * pulseHz * t));
            }
            double sample = 0d;
            for (int n = 0; n < frequencies.length; n++) {
                double detune = 1d + n * 0.0007d;
                sample += Math.sin(TWO_PI * frequencies[n] * detune * t);
            }
            out[from + i] += (float) (sample * gain * envelope);
        }
    }

    private static short[] pcm(float[] samples) {
        float peak = 0f;
        for (float sample : samples) {
            peak = Math.max(peak, Math.abs(sample));
        }
        float scale = peak > 0.95f ? 0.95f / peak : 1f;
        short[] pcm = new short[samples.length];
        for (int i = 0; i < samples.length; i++) {
            float value = Math.max(-1f, Math.min(1f, samples[i] * scale));
            pcm[i] = (short) Math.round(value * 32767f);
        }
        return pcm;
    }

    private enum Wave {
        SQUARE {
            @Override
            double value(double phase) {
                return Math.sin(phase) >= 0d ? 1d : -1d;
            }
        },
        TRIANGLE {
            @Override
            double value(double phase) {
                return 2d / Math.PI * Math.asin(Math.sin(phase));
            }
        };

        abstract double value(double phase);
    }
}
