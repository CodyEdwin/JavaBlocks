package com.javablocks.core.audio;

import com.javablocks.core.math.Vec3;

/**
 * Pure-Java spatial audio math: distance attenuation (linear, inverse, logarithmic), constant-power
 * stereo panning from listener orientation and Doppler pitch shift from relative radial velocity.
 */
public final class SpatialAudioCalculator {
    public enum RolloffModel { LINEAR, INVERSE, LOGARITHMIC }

    public static final float SPEED_OF_SOUND = 343f;

    private final Vec3 direction = new Vec3();
    private final Vec3 right = new Vec3();
    private final Vec3 relativeVelocity = new Vec3();

    public SpatialAudioResult evaluate(AudioStreamPlayer3D source, AudioListener listener,
                                       RolloffModel model, SpatialAudioResult out) {
        if (source == null || listener == null || model == null) throw new IllegalArgumentException("source, listener and model are required");
        float min = Math.max(0.0001f, source.minDistance);
        float max = Math.max(min + 0.0001f, source.maxDistance);
        direction.set(source.position.x - listener.position.x, source.position.y - listener.position.y,
                source.position.z - listener.position.z);
        float distance = direction.length();
        out.distance = distance;
        if (distance > 1.0e-6f) direction.mul(1f / distance);
        else direction.set(0f, 0f, 0f);

        float attenuation;
        if (distance <= min) {
            attenuation = 1f;
        } else if (distance >= max) {
            attenuation = 0f;
        } else {
            float window = 1f - (float) Math.pow(distance / max, 4);
            window *= window;
            float normalized = switch (model) {
                case LINEAR -> (max - distance) / (max - min);
                case INVERSE -> (min / (min + source.rolloff * (distance - min))) * window;
                case LOGARITHMIC -> (1f / (1f + source.rolloff * (float) (Math.log(distance / min) / Math.log(10.0)))) * window;
            };
            attenuation = Math.max(0f, Math.min(1f, normalized));
        }
        out.gain = Math.max(0f, source.baseGain) * attenuation;
        listener.right(right);
        out.pan = Math.max(-1f, Math.min(1f, direction.dot(right)));

        relativeVelocity.set(source.velocity.x - listener.velocity.x, source.velocity.y - listener.velocity.y,
                source.velocity.z - listener.velocity.z);
        // Positive radial velocity means the source recedes, lowering pitch.
        float radialAway = relativeVelocity.dot(direction);
        float doppler = SPEED_OF_SOUND / (SPEED_OF_SOUND + source.dopplerFactor * radialAway);
        out.pitch = Math.max(0.5f, Math.min(2f, doppler));
        out.audible = source.playing && out.gain > 0.0001f;
        return out;
    }
}
