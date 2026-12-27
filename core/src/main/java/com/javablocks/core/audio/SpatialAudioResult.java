package com.javablocks.core.audio;

/** Output of {@link SpatialAudioCalculator}. Reused by callers to avoid per-frame allocation. */
public final class SpatialAudioResult {
    public float gain;
    public float pan;
    public float pitch = 1f;
    public float distance;
    public boolean audible;
}
