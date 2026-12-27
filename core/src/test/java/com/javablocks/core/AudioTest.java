package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.javablocks.core.audio.AdaptiveMusic;
import com.javablocks.core.audio.AudioListener;
import com.javablocks.core.audio.AudioMixer;
import com.javablocks.core.audio.AudioStreamPlayer3D;
import com.javablocks.core.audio.SpatialAudioCalculator;
import com.javablocks.core.audio.SpatialAudioCalculator.RolloffModel;
import com.javablocks.core.audio.SpatialAudioResult;
import com.javablocks.core.audio.VoiceFrame;
import com.javablocks.core.audio.VoiceProcessor;
import com.javablocks.core.math.Vec3;

class AudioTest {
    private static final float EPS = 1.0e-4f;

    @Test
    void mixerMultipliesBusGainsAndSupportsMuteAndCustomBuses() {
        AudioMixer mixer = new AudioMixer();
        assertEquals(0.8f, mixer.effectiveGain(AudioMixer.MUSIC), EPS);
        assertEquals(0.9f, mixer.effectiveGain(AudioMixer.SFX), EPS);
        mixer.setGain(AudioMixer.MASTER, 0.5f);
        assertEquals(0.4f, mixer.effectiveGain(AudioMixer.MUSIC), EPS);
        assertEquals(0.45f, mixer.effectiveGain(AudioMixer.SFX), EPS);

        mixer.createBus("Ambient", AudioMixer.MUSIC, 0.5f);
        assertEquals(0.2f, mixer.effectiveGain("Ambient"), EPS);
        mixer.setMuted(AudioMixer.MUSIC, true);
        assertEquals(0f, mixer.effectiveGain("Ambient"), EPS);
        mixer.setMuted(AudioMixer.MUSIC, false);
        assertEquals(0.2f, mixer.effectiveGain("Ambient"), EPS);

        mixer.createBus("Group", AudioMixer.MASTER, 1f);
        mixer.createBus("Child", "Group", 1f);
        assertThrows(IllegalStateException.class, () -> mixer.removeBus("Group"));
        assertThrows(IllegalArgumentException.class, () -> mixer.removeBus(AudioMixer.MASTER));
        assertTrue(mixer.removeBus("Child"));
        assertTrue(mixer.removeBus("Group"));
        assertFalse(mixer.removeBus("Group"));
        assertThrows(IllegalArgumentException.class, () -> mixer.createBus("Bad", "Missing", 1f));
        assertThrows(IllegalArgumentException.class, () -> mixer.setGain("SFX", -1f));
        assertTrue(mixer.busNames().contains("Voice", false));
    }

    @Test
    void adaptiveMusicCrossfadesLayersWithSmoothstep() {
        AdaptiveMusic music = new AdaptiveMusic(3)
                .addLayer("drums").addLayer("bass").addLayer("lead")
                .defineState("explore", 0.6f, 0.2f, 0f)
                .defineState("combat", 1f, 0.8f, 0.7f)
                .setInitialState("explore");
        assertEquals("explore", music.currentState());
        assertFalse(music.isTransitioning());
        assertEquals(0.6f, music.getLayerGain("drums"), EPS);
        assertEquals(0f, music.getLayerGain("lead"), EPS);

        music.setState("combat", 2f);
        assertTrue(music.isTransitioning());
        assertEquals("combat", music.targetState());
        assertTrue(music.update(1f));
        assertEquals(0.8f, music.getLayerGain("drums"), EPS);
        assertEquals(0.5f, music.getLayerGain("bass"), EPS);
        assertEquals(0.35f, music.getLayerGain("lead"), EPS);
        assertEquals(0.5f, music.crossfadeProgress(), EPS);
        assertFalse(music.update(1f));
        assertEquals("combat", music.currentState());
        assertEquals("combat", music.targetState());
        assertEquals(1f, music.getLayerGain("drums"), EPS);
        assertEquals(0.8f, music.getLayerGain("bass"), EPS);
        assertEquals(0.7f, music.getLayerGain("lead"), EPS);

        music.setState("explore", 0f);
        assertFalse(music.isTransitioning());
        assertEquals("explore", music.currentState());
        assertEquals(0f, music.getLayerGain(2), EPS);
        assertThrows(IllegalArgumentException.class, () -> music.setState("unknown", 1f));
        assertThrows(IllegalArgumentException.class, () -> music.defineState("bad", 1f));
        assertThrows(IllegalArgumentException.class, () -> new AdaptiveMusic(0));
        assertEquals(3, music.layerCount());
    }

    @Test
    void spatialAudioAttenuationPanDopplerAndAudibility() {
        AudioListener listener = new AudioListener();
        Vec3 right = listener.right(new Vec3());
        assertEquals(1f, right.x, EPS);
        SpatialAudioCalculator calculator = new SpatialAudioCalculator();
        SpatialAudioResult out = new SpatialAudioResult();

        AudioStreamPlayer3D source = new AudioStreamPlayer3D("engine").at(5f, 0f, 0f);
        source.minDistance = 1f;
        source.maxDistance = 20f;
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        assertEquals(5f, out.distance, EPS);
        assertEquals(15f / 19f, out.gain, EPS);
        assertEquals(1f, out.pan, EPS);
        assertTrue(out.audible);
        assertEquals(1f, out.pitch, EPS);

        source.position.set(-10f, 0f, 0f);
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        assertEquals(-1f, out.pan, EPS);
        assertEquals(10f / 19f, out.gain, EPS);

        source.position.set(0f, 0f, -10f);
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        assertEquals(0f, out.pan, EPS);
        float linear = out.gain;
        calculator.evaluate(source, listener, RolloffModel.INVERSE, out);
        float inverse = out.gain;
        calculator.evaluate(source, listener, RolloffModel.LOGARITHMIC, out);
        float logarithmic = out.gain;
        assertTrue(inverse < logarithmic && logarithmic < linear, "rolloff curves should differ predictably");

        source.position.set(0f, 0f, -25f);
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        assertEquals(0f, out.gain, EPS);
        assertFalse(out.audible);
        source.position.set(0f, 0f, -10f);
        source.playing = false;
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        assertFalse(out.audible);

        // Doppler: approaching sources rise in pitch, receding sources fall.
        source.playing = true;
        source.position.set(0f, 0f, -10f);
        source.velocity.set(0f, 0f, 10f);
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        float approaching = out.pitch;
        assertTrue(approaching > 1f, "approaching pitch=" + approaching);
        source.velocity.set(0f, 0f, -10f);
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        float receding = out.pitch;
        assertTrue(receding < 1f, "receding pitch=" + receding);
        assertEquals(343f / 333f, approaching, 1.0e-3f);
        assertEquals(343f / 353f, receding, 1.0e-3f);

        // Listener turning 90 degrees right makes a source straight ahead appear on the left.
        listener.forward.set(1f, 0f, 0f);
        source.velocity.set(0f, 0f, 0f);
        source.position.set(0f, 0f, -10f);
        calculator.evaluate(source, listener, RolloffModel.LINEAR, out);
        assertEquals(-1f, out.pan, EPS);
    }

    @Test
    void voiceProcessorGatesNoiseBoostsSpeechAndLimitsPeaks() {
        VoiceProcessor processor = new VoiceProcessor();
        short[] quiet = new short[160];
        short[] output = new short[160];
        VoiceFrame silent = processor.processFrame(quiet, quiet.length, output);
        assertFalse(silent.speaking());
        assertEquals(0f, silent.rmsAfter(), EPS);
        for (short sample : output) assertEquals(0, sample);

        // Low-level background noise below the gate (RMS ~ 0.003).
        short[] noise = new short[160];
        for (int i = 0; i < noise.length; i++) noise[i] = (short) (i % 2 == 0 ? 100 : -100);
        VoiceFrame gated = processor.processFrame(noise, noise.length, output);
        assertFalse(gated.speaking());
        assertTrue(gated.rmsBefore() > 0f && gated.rmsBefore() < processor.noiseGateRms);
        assertEquals(0f, gated.rmsAfter(), EPS);

        // Speech-level sine (amplitude 5000 -> RMS ~ 0.108) is boosted toward the target.
        short[] speech = new short[160];
        for (int i = 0; i < speech.length; i++) speech[i] = (short) (Math.sin(i * 0.2) * 5000);
        VoiceFrame boosted = processor.processFrame(speech, speech.length, output);
        assertTrue(boosted.speaking());
        assertTrue(boosted.appliedGain() > 1f);
        assertTrue(boosted.rmsAfter() > boosted.rmsBefore());
        assertTrue(boosted.rmsAfter() > 0.08f);

        // Very loud signal is limited and never clips the 16-bit range.
        short[] loud = new short[160];
        for (int i = 0; i < loud.length; i++) loud[i] = (short) (Math.sin(i * 0.3) * 30000);
        VoiceFrame limited = processor.processFrame(loud, loud.length, output);
        assertTrue(limited.speaking());
        assertTrue(limited.appliedGain() >= processor.minGain);
        for (short sample : output) assertTrue(sample > Short.MIN_VALUE && sample < Short.MAX_VALUE);
        assertThrows(IllegalArgumentException.class, () -> processor.processFrame(quiet, 0, output));
    }
}
