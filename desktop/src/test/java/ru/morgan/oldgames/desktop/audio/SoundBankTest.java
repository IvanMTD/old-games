package ru.morgan.oldgames.desktop.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import ru.morgan.oldgames.core.platform.Audio;

class SoundBankTest {

    @Test
    void everyCueIsAudibleAndBounded() {
        for (Audio.Cue cue : Audio.Cue.values()) {
            short[] pcm = SoundBank.cue(cue);
            assertTrue(pcm.length > 1_000, "Звук " + cue + " слишком короткий");
            int peak = 0;
            for (short sample : pcm) {
                peak = Math.max(peak, Math.abs(sample));
            }
            assertTrue(peak > 5_000, "Звук " + cue + " слишком тихий: " + peak);
            assertTrue(peak <= Short.MAX_VALUE, "Звук " + cue + " клиппит: " + peak);
        }
    }

    @Test
    void cuesDiffer() {
        Set<Integer> lengths = new HashSet<>();
        for (Audio.Cue cue : Audio.Cue.values()) {
            lengths.add(SoundBank.cue(cue).length);
        }
        assertEquals(Audio.Cue.values().length, lengths.size(),
                "Все эффекты должны различаться длительностью");
    }

    @Test
    void cuesStartAndEndQuietly() {
        for (Audio.Cue cue : Audio.Cue.values()) {
            short[] pcm = SoundBank.cue(cue);
            assertEquals(0, pcm[0], "Звук " + cue + " начинается со щелчка");
            assertTrue(Math.abs(pcm[pcm.length - 1]) < 1_000,
                    "Звук " + cue + " обрывается громко");
        }
    }

    @Test
    void musicLoopsAreAudibleAndSeamless() {
        assertMusic(Audio.MusicTrack.MENU, SoundBank.MENU_SECONDS);
        assertMusic(Audio.MusicTrack.BATTLE, SoundBank.BATTLE_SECONDS);
        assertEquals(0, SoundBank.music(Audio.MusicTrack.NONE).length);
    }

    private static void assertMusic(Audio.MusicTrack track, double seconds) {
        short[] pcm = SoundBank.music(track);
        assertEquals((int) Math.round(seconds * SoundBank.SAMPLE_RATE), pcm.length);
        int peak = 0;
        for (short sample : pcm) {
            peak = Math.max(peak, Math.abs(sample));
        }
        assertTrue(peak > 5_000, "Подложка " + track + " слишком тихая: " + peak);
        assertEquals(0, pcm[0], "Петля " + track + " начинается со щелчка");
        assertTrue(Math.abs(pcm[pcm.length - 1]) < 100,
                "Петля " + track + " заканчивается громко");
    }
}
