package com.javablocks.core.audio;

/**
 * Platform microphone capture hook. Android can back this with AudioRecord, desktop with javax.sound,
 * and tests with a synthetic frame source; voice moderation/transport layers consume {@link VoiceFrame}s.
 */
public interface VoiceCapture {
    void start();

    void stop();

    boolean isCapturing();

    /** Copies up to {@code buffer.length} mono 16-bit samples; returns the count (0 when none ready). */
    int poll(short[] buffer);
}
