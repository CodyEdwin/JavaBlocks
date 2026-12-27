package com.javablocks.core.audio;

/**
 * Microphone front-end for proximity/voice chat: RMS noise gate, automatic gain control and soft
 * limiting. Platform adapters provide captured PCM frames through {@link VoiceCapture}.
 */
public final class VoiceProcessor {
    public float noiseGateRms = 0.015f;
    public float targetRms = 0.12f;
    public float minGain = 0.5f;
    public float maxGain = 10f;
    public float limiterDrive = 1.1f;

    public VoiceFrame processFrame(short[] input, int length, short[] output) {
        if (input == null || output == null || length <= 0 || length > input.length || length > output.length) {
            throw new IllegalArgumentException("invalid PCM frame buffers");
        }
        double sum = 0.0;
        for (int i = 0; i < length; i++) {
            double v = input[i] / 32768.0;
            sum += v * v;
        }
        float rmsBefore = (float) Math.sqrt(sum / length);
        if (rmsBefore < noiseGateRms) {
            java.util.Arrays.fill(output, 0, length, (short) 0);
            return new VoiceFrame(rmsBefore, 0f, 0f, false);
        }
        float gain = Math.max(minGain, Math.min(maxGain, targetRms / Math.max(rmsBefore, 1.0e-5f)));
        double outSum = 0.0;
        for (int i = 0; i < length; i++) {
            double sample = (input[i] / 32768.0) * gain;
            sample = Math.tanh(sample * limiterDrive) / Math.tanh(limiterDrive);
            sample = Math.max(-0.98, Math.min(0.98, sample));
            short pcm = (short) Math.round(sample * 32767.0);
            output[i] = pcm;
            double normalized = pcm / 32768.0;
            outSum += normalized * normalized;
        }
        float rmsAfter = (float) Math.sqrt(outSum / length);
        return new VoiceFrame(rmsBefore, rmsAfter, gain, true);
    }
}
