package com.javablocks.core.audio;

import com.javablocks.core.math.Vec3;

/** Godot AudioStreamPlayer3D-inspired positional sound source. */
public final class AudioStreamPlayer3D {
    public String streamId = "";
    public String bus = AudioMixer.SFX;
    public final Vec3 position = new Vec3();
    public final Vec3 velocity = new Vec3();
    public float baseGain = 1f;
    public float minDistance = 1f;
    public float maxDistance = 40f;
    public float rolloff = 1f;
    public float dopplerFactor = 1f;
    public boolean loop;
    public boolean autoplay;
    public boolean playing = true;

    public AudioStreamPlayer3D(String streamId) {
        this.streamId = streamId;
    }

    public AudioStreamPlayer3D at(float x, float y, float z) {
        position.set(x, y, z);
        return this;
    }
}
