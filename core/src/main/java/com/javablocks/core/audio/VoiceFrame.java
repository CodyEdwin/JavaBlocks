package com.javablocks.core.audio;

/** Per-frame voice metrics emitted by {@link VoiceProcessor}. */
public record VoiceFrame(float rmsBefore, float rmsAfter, float appliedGain, boolean speaking) {
    public static final VoiceFrame SILENT = new VoiceFrame(0f, 0f, 0f, false);
}
