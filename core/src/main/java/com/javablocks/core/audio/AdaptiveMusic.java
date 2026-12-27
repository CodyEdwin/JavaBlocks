package com.javablocks.core.audio;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Vertical/layered adaptive music mixer. Layers are continuously blended between named game states
 * with a configurable crossfade; the audio backend simply applies {@link #getLayerGain(int)}.
 */
public final class AdaptiveMusic {
    private final Array<String> layerNames = new Array<>(true, 4);
    private final ObjectMap<String, float[]> states = new ObjectMap<>();
    private final float[] current;
    private final float[] startWeights;
    private final float[] targetWeights;
    private String currentState;
    private String targetState;
    private float fadeDuration;
    private float fadeElapsed;
    private boolean transitioning;

    public AdaptiveMusic(int layerCount) {
        if (layerCount < 1) throw new IllegalArgumentException("layerCount must be >= 1");
        current = new float[layerCount];
        startWeights = new float[layerCount];
        targetWeights = new float[layerCount];
    }

    public AdaptiveMusic addLayer(String name) {
        if (layerNames.size >= current.length) throw new IllegalStateException("all declared layers are already named");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("layer name required");
        if (layerNames.contains(name, false)) throw new IllegalArgumentException("duplicate layer: " + name);
        layerNames.add(name);
        return this;
    }

    public AdaptiveMusic defineState(String stateName, float... weights) {
        if (stateName == null || stateName.isBlank()) throw new IllegalArgumentException("state name required");
        if (weights.length != current.length) {
            throw new IllegalArgumentException("state " + stateName + " expects " + current.length + " weights");
        }
        for (float w : weights) {
            if (!Float.isFinite(w) || w < 0f || w > 1f) throw new IllegalArgumentException("weights must be in [0,1]");
        }
        states.put(stateName, weights.clone());
        return this;
    }

    /** Selects the initial state immediately. */
    public AdaptiveMusic setInitialState(String stateName) {
        float[] weights = requireState(stateName);
        System.arraycopy(weights, 0, current, 0, current.length);
        currentState = stateName;
        targetState = stateName;
        transitioning = false;
        fadeElapsed = 0f;
        fadeDuration = 0f;
        return this;
    }

    /** Crossfades to another state. Duration 0 switches immediately. */
    public void setState(String stateName, float fadeSeconds) {
        float[] weights = requireState(stateName);
        if (!Float.isFinite(fadeSeconds) || fadeSeconds < 0f) throw new IllegalArgumentException("fadeSeconds must be >= 0");
        targetState = stateName;
        if (fadeSeconds == 0f || currentState == null) {
            System.arraycopy(weights, 0, current, 0, current.length);
            currentState = stateName;
            transitioning = false;
            fadeElapsed = 0f;
            fadeDuration = 0f;
            return;
        }
        System.arraycopy(current, 0, startWeights, 0, current.length);
        System.arraycopy(weights, 0, targetWeights, 0, current.length);
        fadeDuration = fadeSeconds;
        fadeElapsed = 0f;
        transitioning = true;
    }

    /** Advances an active crossfade. Returns true while the state is still changing. */
    public boolean update(float deltaSeconds) {
        if (!transitioning) return false;
        if (deltaSeconds > 0f) fadeElapsed += deltaSeconds;
        float t = fadeDuration <= 0f ? 1f : Math.min(1f, fadeElapsed / fadeDuration);
        // Smoothstep easing feels musical and avoids abrupt layer entrances.
        float eased = t * t * (3f - 2f * t);
        for (int i = 0; i < current.length; i++) {
            current[i] = startWeights[i] + (targetWeights[i] - startWeights[i]) * eased;
        }
        if (t >= 1f) {
            currentState = targetState;
            transitioning = false;
            fadeElapsed = 0f;
            fadeDuration = 0f;
            return false;
        }
        return true;
    }

    public String currentState() {
        return currentState;
    }

    public String targetState() {
        return targetState;
    }

    public boolean isTransitioning() {
        return transitioning;
    }

    public int layerCount() {
        return current.length;
    }

    public String getLayerName(int index) {
        return layerNames.get(index);
    }

    public float getLayerGain(int index) {
        return current[index];
    }

    public float getLayerGain(String layerName) {
        int index = layerNames.indexOf(layerName, false);
        if (index < 0) throw new IllegalArgumentException("unknown layer: " + layerName);
        return current[index];
    }

    public float crossfadeProgress() {
        if (!transitioning) return 1f;
        return fadeDuration <= 0f ? 1f : Math.min(1f, fadeElapsed / fadeDuration);
    }

    private float[] requireState(String name) {
        float[] weights = states.get(name);
        if (weights == null) throw new IllegalArgumentException("unknown music state: " + name);
        return weights;
    }
}
