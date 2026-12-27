package com.javablocks.core.audio;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * LibGDX-backed playback facade. Call only when a LibGDX Application is running. Bus routing, gains
 * and music crossfades are shared with the platform-independent mixer above.
 */
public final class LibGdxAudioEngine implements Disposable {
    private final AudioMixer mixer;
    private final ObjectMap<String, Sound> sounds = new ObjectMap<>();
    private final ObjectMap<String, String> soundBuses = new ObjectMap<>();
    private final ObjectMap<String, Music> music = new ObjectMap<>();
    private final ObjectMap<String, String> musicBuses = new ObjectMap<>();
    private final ObjectMap<String, Float> musicBaseGain = new ObjectMap<>();

    private Music playingMusic;
    private String playingMusicId;
    private String playingMusicBus;
    private float playingMusicBaseGain = 1f;
    private float musicFade;
    private float musicFadeDuration;
    private float musicFadeElapsed;
    private boolean musicFadingOut;

    public LibGdxAudioEngine(AudioMixer mixer) {
        if (mixer == null) throw new IllegalArgumentException("mixer required");
        this.mixer = mixer;
    }

    public AudioMixer mixer() {
        return mixer;
    }

    public void loadSound(String id, String bus, FileHandle file) {
        requireBus(bus);
        Sound old = sounds.get(id);
        if (old != null) old.dispose();
        sounds.put(id, Gdx.audio.newSound(file));
        soundBuses.put(id, bus);
    }

    public void loadMusic(String id, String bus, FileHandle file) {
        requireBus(bus);
        Music old = music.get(id);
        if (old != null) old.dispose();
        music.put(id, Gdx.audio.newMusic(file));
        musicBuses.put(id, bus);
    }

    public long playSound(String id, float gain, float pitch, float pan) {
        Sound sound = sounds.get(id);
        if (sound == null) throw new IllegalArgumentException("sound not loaded: " + id);
        float volume = Math.max(0f, gain) * mixer.effectiveGain(soundBuses.get(id));
        if (volume <= 0f) return -1L;
        return sound.play(volume, Math.max(0.01f, pitch), Math.max(-1f, Math.min(1f, pan)));
    }

    public void playMusic(String id, float baseGain, boolean loop, float fadeSeconds) {
        Music track = music.get(id);
        if (track == null) throw new IllegalArgumentException("music not loaded: " + id);
        stopMusic(0f);
        playingMusic = track;
        playingMusicId = id;
        playingMusicBus = musicBuses.get(id);
        playingMusicBaseGain = Math.max(0f, baseGain);
        track.setLooping(loop);
        track.setVolume(fadeSeconds > 0f ? 0f : effectiveMusicGain());
        track.play();
        musicFadeDuration = Math.max(0f, fadeSeconds);
        musicFadeElapsed = 0f;
        musicFade = fadeSeconds > 0f ? 0f : 1f;
        musicFadingOut = false;
    }

    public void stopMusic(float fadeSeconds) {
        if (playingMusic == null) return;
        if (fadeSeconds <= 0f) {
            playingMusic.stop();
            playingMusic = null;
            playingMusicId = null;
        } else {
            musicFadeDuration = fadeSeconds;
            musicFadeElapsed = 0f;
            musicFade = 1f;
            musicFadingOut = true;
        }
    }

    /** Advances music fade envelopes and re-applies current bus gains. */
    public void update(float deltaSeconds) {
        if (playingMusic == null) return;
        if (musicFadeDuration > 0f && musicFadeElapsed < musicFadeDuration) {
            musicFadeElapsed = Math.min(musicFadeDuration, musicFadeElapsed + Math.max(0f, deltaSeconds));
            float t = musicFadeElapsed / musicFadeDuration;
            musicFade = musicFadingOut ? 1f - t : t;
        } else if (musicFadeDuration > 0f) {
            musicFade = musicFadingOut ? 0f : 1f;
            musicFadeDuration = 0f;
        }
        if (musicFadingOut && musicFade <= 0.0001f) {
            playingMusic.stop();
            playingMusic = null;
            playingMusicId = null;
            return;
        }
        playingMusic.setVolume(effectiveMusicGain());
    }

    private float effectiveMusicGain() {
        return playingMusicBaseGain * musicFade * mixer.effectiveGain(playingMusicBus);
    }

    public String playingMusicId() {
        return playingMusicId;
    }

    public float currentMusicVolume() {
        return playingMusic == null ? 0f : effectiveMusicGain();
    }

    public boolean isMusicPlaying() {
        return playingMusic != null && playingMusic.isPlaying();
    }

    private void requireBus(String bus) {
        mixer.effectiveGain(bus);
    }

    @Override
    public void dispose() {
        for (Sound sound : sounds.values()) sound.dispose();
        for (Music track : music.values()) track.dispose();
        sounds.clear();
        music.clear();
        playingMusic = null;
    }
}
