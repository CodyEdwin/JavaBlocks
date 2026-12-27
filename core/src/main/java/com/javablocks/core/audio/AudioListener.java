package com.javablocks.core.audio;

import com.javablocks.core.math.Vec3;

/** 3D listener pose and velocity used for panning, attenuation and Doppler shift. */
public final class AudioListener {
    public final Vec3 position = new Vec3();
    public final Vec3 forward = new Vec3(0f, 0f, -1f);
    public final Vec3 up = new Vec3(0f, 1f, 0f);
    public final Vec3 velocity = new Vec3();

    public Vec3 right(Vec3 out) {
        return Vec3.cross(forward, up, out).normalize();
    }

    public String bus() {
        return AudioMixer.VOICE;
    }
}
