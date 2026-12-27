package com.javablocks.core.render;

/** Screen-space post-processing stack configuration. */
public final class PostProcessSettings {
    public boolean enabled = true;
    public boolean bloom = true;
    public float bloomThreshold = 1.0f;
    public float bloomKnee = 0.6f;
    public float bloomIntensity = 0.65f;
    public int bloomIterations = 3;
    public boolean ssao = true;
    public float ssaoRadius = 0.75f;
    public float ssaoIntensity = 1.2f;
    public float ssaoBias = 0.03f;
    public int ssaoSamples = 16;
    public boolean fxaa = true;
    public float fxaaSubpixel = 0.35f;
    public float fxaaEdgeThreshold = 0.12f;
    public boolean depthOfField;
    public float focusDistance = 10f;
    public float aperture = 0.04f;
    public float dofBlur = 1.5f;
    public boolean motionBlur;
    public float motionBlurStrength = 0.35f;
    public boolean screenSpaceReflections;
    public float ssrIntensity = 0.6f;
    public boolean filmGrain;
    public float filmGrainStrength = 0.025f;
    public float vignette = 0.28f;
    public float chromaticAberration = 0.0f;
    public float saturation = 1.05f;
    public float contrast = 1.04f;
    public float whitePoint = 6.0f;

    public PostProcessSettings validate() {
        if (bloomThreshold < 0f || bloomKnee < 0f || bloomKnee > 1f) {
            throw new IllegalArgumentException("bloom threshold/knee out of range");
        }
        if (bloomIntensity < 0f || bloomIterations < 0 || bloomIterations > 8) {
            throw new IllegalArgumentException("bloom intensity/iterations out of range");
        }
        if (ssaoRadius <= 0f || ssaoIntensity < 0f || ssaoSamples < 4 || ssaoSamples > 64) {
            throw new IllegalArgumentException("SSAO parameters out of range");
        }
        if (fxaaSubpixel < 0f || fxaaEdgeThreshold <= 0f) throw new IllegalArgumentException("FXAA parameters out of range");
        if (vignette < 0f || vignette > 1f) throw new IllegalArgumentException("vignette must be in [0,1]");
        if (whitePoint <= 0f || saturation < 0f || contrast <= 0f) throw new IllegalArgumentException("tone-map values out of range");
        return this;
    }

    public int enabledEffectCount() {
        int count = 0;
        if (bloom) count++;
        if (ssao) count++;
        if (fxaa) count++;
        if (depthOfField) count++;
        if (motionBlur) count++;
        if (screenSpaceReflections) count++;
        if (filmGrain) count++;
        if (vignette > 0f) count++;
        if (chromaticAberration > 0f) count++;
        return count;
    }
}
