package ru.morgan.oldgames.desktop;

import static org.lwjgl.openal.AL10.AL_BUFFER;
import static org.lwjgl.openal.AL10.AL_FORMAT_MONO16;
import static org.lwjgl.openal.AL10.AL_GAIN;
import static org.lwjgl.openal.AL10.AL_LOOPING;
import static org.lwjgl.openal.AL10.AL_NONE;
import static org.lwjgl.openal.AL10.AL_NO_ERROR;
import static org.lwjgl.openal.AL10.AL_PITCH;
import static org.lwjgl.openal.AL10.AL_PLAYING;
import static org.lwjgl.openal.AL10.AL_POSITION;
import static org.lwjgl.openal.AL10.AL_RENDERER;
import static org.lwjgl.openal.AL10.AL_SOURCE_RELATIVE;
import static org.lwjgl.openal.AL10.AL_SOURCE_STATE;
import static org.lwjgl.openal.AL10.alBufferData;
import static org.lwjgl.openal.AL10.alDeleteBuffers;
import static org.lwjgl.openal.AL10.alDeleteSources;
import static org.lwjgl.openal.AL10.alDistanceModel;
import static org.lwjgl.openal.AL10.alGenBuffers;
import static org.lwjgl.openal.AL10.alGenSources;
import static org.lwjgl.openal.AL10.alGetError;
import static org.lwjgl.openal.AL10.alGetSourcei;
import static org.lwjgl.openal.AL10.alGetString;
import static org.lwjgl.openal.AL10.alListenerf;
import static org.lwjgl.openal.AL10.alSource3f;
import static org.lwjgl.openal.AL10.alSourcePlay;
import static org.lwjgl.openal.AL10.alSourceStop;
import static org.lwjgl.openal.AL10.alSourcef;
import static org.lwjgl.openal.AL10.alSourcei;
import static org.lwjgl.openal.ALC10.alcCloseDevice;
import static org.lwjgl.openal.ALC10.alcCreateContext;
import static org.lwjgl.openal.ALC10.alcDestroyContext;
import static org.lwjgl.openal.ALC10.alcMakeContextCurrent;
import static org.lwjgl.openal.ALC10.alcOpenDevice;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.ALC;
import org.lwjgl.openal.ALCCapabilities;

import ru.morgan.oldgames.core.platform.Audio;
import ru.morgan.oldgames.desktop.audio.SoundBank;

/**
 * OpenAL-бэкенд десктопа. Эффекты и музыка синтезируются {@link SoundBank},
 * поэтому внешние ассеты не нужны. Инициализация ленивая: если звукового
 * устройства нет, бэкенд один раз пишет предупреждение и молчит, не мешая игре.
 */
public final class OpenAlAudio implements Audio {

    private static final Logger LOG = Logger.getLogger(OpenAlAudio.class.getName());

    /** Пул источников: короткие эффекты не должны обрывать друг друга. */
    private static final int SOURCE_COUNT = 12;
    private static final float MUSIC_GAIN = 0.7f;

    private final Object lock = new Object();
    private final Map<Cue, Integer> cueBuffers = new EnumMap<>(Cue.class);
    private final Map<MusicTrack, Integer> musicBuffers = new EnumMap<>(MusicTrack.class);
    private final int[] sources = new int[SOURCE_COUNT];

    private long device;
    private long context;
    private boolean ready;
    private boolean failed;
    private boolean closed;

    private int musicSource;
    private int freeSearchStart;
    private MusicTrack currentMusic = MusicTrack.NONE;

    private float master = 0.8f;
    private float music = 0.6f;
    private float sfx = 0.8f;

    @Override
    public void play(Cue cue) {
        if (cue == null) {
            return;
        }
        synchronized (lock) {
            if (!open()) {
                return;
            }
            Integer buffer = cueBuffers.get(cue);
            if (buffer == null) {
                return;
            }
            int source = nextSource();
            if (source == 0) {
                return;
            }
            alSourceStop(source);
            alSourcei(source, AL_BUFFER, buffer);
            alSourcef(source, AL_GAIN, sfx);
            alSourcef(source, AL_PITCH, ThreadLocalRandom.current().nextFloat(0.95f, 1.05f));
            alSourcePlay(source);
            int error = alGetError();
            if (error != AL_NO_ERROR) {
                LOG.log(Level.FINE, "OpenAL: ошибка воспроизведения {0}: 0x{1}",
                        new Object[] {cue, Integer.toHexString(error)});
            }
        }
    }

    @Override
    public void setMusic(MusicTrack track) {
        synchronized (lock) {
            MusicTrack target = track == null ? MusicTrack.NONE : track;
            if (target == currentMusic && target != MusicTrack.NONE
                    && isMusicPlaying()) {
                return;
            }
            currentMusic = target;
            if (!open()) {
                return;
            }
            if (target == MusicTrack.NONE) {
                alSourceStop(musicSource);
                return;
            }
            Integer buffer = musicBuffers.get(target);
            if (buffer == null) {
                short[] pcm = SoundBank.music(target);
                if (pcm.length == 0) {
                    return;
                }
                buffer = upload(pcm);
                musicBuffers.put(target, buffer);
            }
            alSourceStop(musicSource);
            alSourcei(musicSource, AL_BUFFER, buffer);
            alSourcei(musicSource, AL_LOOPING, 1);
            alSourcef(musicSource, AL_GAIN, music * MUSIC_GAIN);
            alSourcePlay(musicSource);
        }
    }

    @Override
    public void setVolumes(float master, float music, float sfx) {
        synchronized (lock) {
            this.master = clamp(master);
            this.music = clamp(music);
            this.sfx = clamp(sfx);
            if (!open()) {
                return;
            }
            alListenerf(AL_GAIN, this.master);
            for (int source : sources) {
                if (source != 0) {
                    alSourcef(source, AL_GAIN, this.sfx);
                }
            }
            if (musicSource != 0) {
                alSourcef(musicSource, AL_GAIN, this.music * MUSIC_GAIN);
            }
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (closed) {
                return;
            }
            closed = true;
            if (!ready) {
                return;
            }
            try {
                for (int i = 0; i < sources.length; i++) {
                    if (sources[i] != 0) {
                        alSourceStop(sources[i]);
                        alDeleteSources(sources[i]);
                        sources[i] = 0;
                    }
                }
                if (musicSource != 0) {
                    alSourceStop(musicSource);
                    alDeleteSources(musicSource);
                    musicSource = 0;
                }
                for (int buffer : cueBuffers.values()) {
                    alDeleteBuffers(buffer);
                }
                for (int buffer : musicBuffers.values()) {
                    alDeleteBuffers(buffer);
                }
                cueBuffers.clear();
                musicBuffers.clear();
                alcMakeContextCurrent(0L);
                if (context != 0L) {
                    alcDestroyContext(context);
                }
                if (device != 0L) {
                    alcCloseDevice(device);
                }
                AL.setCurrentThread(null);
            } catch (RuntimeException | LinkageError ex) {
                LOG.log(Level.FINE, "OpenAL: ошибка при закрытии", ex);
            } finally {
                ready = false;
            }
        }
    }

    /**
     * Открывает устройство и контекст при первом обращении. Любая ошибка
     * переводит бэкенд в «тихий» режим: игра не должна зависеть от звука.
     */
    private boolean open() {
        if (ready) {
            return true;
        }
        if (failed || closed) {
            return false;
        }
        try {
            device = alcOpenDevice((ByteBuffer) null);
            if (device == 0L) {
                throw new IllegalStateException("не найдено звуковое устройство");
            }
            ALCCapabilities alcCapabilities = ALC.createCapabilities(device);
            context = alcCreateContext(device, (IntBuffer) null);
            if (context == 0L) {
                throw new IllegalStateException("не создан OpenAL-контекст");
            }
            if (!alcMakeContextCurrent(context)) {
                throw new IllegalStateException("не активирован OpenAL-контекст");
            }
            AL.createCapabilities(alcCapabilities);
            alDistanceModel(AL_NONE);
            alListenerf(AL_GAIN, master);
            for (Cue cue : Cue.values()) {
                int buffer = upload(SoundBank.cue(cue));
                if (buffer != 0) {
                    cueBuffers.put(cue, buffer);
                }
            }
            musicSource = alGenSources();
            alSourcei(musicSource, AL_SOURCE_RELATIVE, 1);
            alSource3f(musicSource, AL_POSITION, 0f, 0f, 0f);
            alSourcef(musicSource, AL_GAIN, music * MUSIC_GAIN);
            ready = true;
            LOG.info(() -> "OpenAL: звук включён (" + alGetString(AL_RENDERER) + ")");
            return true;
        } catch (RuntimeException | LinkageError ex) {
            failed = true;
            LOG.log(Level.WARNING, "Звук недоступен, игра продолжится без него", ex);
            releasePartial();
            return false;
        }
    }

    private int nextSource() {
        for (int i = 0; i < SOURCE_COUNT; i++) {
            int index = (i + freeSearchStart) % SOURCE_COUNT;
            int source = sources[index];
            if (source == 0) {
                source = alGenSources();
                if (source == 0) {
                    return 0;
                }
                sources[index] = source;
                alSourcei(source, AL_SOURCE_RELATIVE, 1);
                alSource3f(source, AL_POSITION, 0f, 0f, 0f);
                alSourcef(source, AL_GAIN, sfx);
                freeSearchStart = (index + 1) % SOURCE_COUNT;
                return source;
            }
            if (alGetSourcei(source, AL_SOURCE_STATE) != AL_PLAYING) {
                freeSearchStart = (index + 1) % SOURCE_COUNT;
                return source;
            }
        }
        int source = sources[freeSearchStart];
        freeSearchStart = (freeSearchStart + 1) % SOURCE_COUNT;
        return source;
    }

    private int upload(short[] samples) {
        ShortBuffer pcm = BufferUtils.createShortBuffer(samples.length);
        pcm.put(samples).flip();
        int buffer = alGenBuffers();
        if (buffer == 0) {
            return 0;
        }
        alBufferData(buffer, AL_FORMAT_MONO16, pcm, SoundBank.SAMPLE_RATE);
        return buffer;
    }

    private boolean isMusicPlaying() {
        return musicSource != 0
                && alGetSourcei(musicSource, AL_SOURCE_STATE) == AL_PLAYING;
    }

    /** Освобождает то, что успели создать до ошибки инициализации. */
    private void releasePartial() {
        try {
            if (musicSource != 0) {
                alDeleteSources(musicSource);
                musicSource = 0;
            }
            for (int source : sources) {
                if (source != 0) {
                    alDeleteSources(source);
                }
            }
            for (int buffer : cueBuffers.values()) {
                alDeleteBuffers(buffer);
            }
            for (int buffer : musicBuffers.values()) {
                alDeleteBuffers(buffer);
            }
            cueBuffers.clear();
            musicBuffers.clear();
            alcMakeContextCurrent(0L);
            if (context != 0L) {
                alcDestroyContext(context);
                context = 0L;
            }
            if (device != 0L) {
                alcCloseDevice(device);
                device = 0L;
            }
        } catch (RuntimeException | LinkageError ex) {
            LOG.log(Level.FINE, "OpenAL: не удалось освободить частичную инициализацию", ex);
        }
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
