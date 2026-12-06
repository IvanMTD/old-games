package ru.morgan.oldgames.core.progress;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class SeedMixerTest {

    @Test
    void sameSeedAndLevelGiveSameValue() {
        assertEquals(SeedMixer.mix(42L, 3), SeedMixer.mix(42L, 3));
        assertEquals(SeedMixer.mix(-7L, 10), SeedMixer.mix(-7L, 10));
    }

    @Test
    void differentLevelsDiffer() {
        assertNotEquals(SeedMixer.mix(42L, 1), SeedMixer.mix(42L, 2));
        assertNotEquals(SeedMixer.mix(42L, 9), SeedMixer.mix(42L, 10));
    }

    @Test
    void differentRunsDiffer() {
        assertNotEquals(SeedMixer.mix(42L, 1), SeedMixer.mix(43L, 1));
    }
}
