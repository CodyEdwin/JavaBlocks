package com.javablocks.core.render;

/** Cascaded shadow map configuration shared by all directional lights in an environment. */
public final class ShadowSettings {
    public boolean enabled = true;
    public int cascades = 4;
    public int mapResolution = 2048;
    public float maxDistance = 90f;
    public float splitLambda = 0.72f;
    public float bias = 0.0015f;
    public float normalBias = 0.02f;
    public float softness = 1f;
    public int pcfTaps = 9;
    public boolean contactShadows = true;
    public float fadeStart = 0.85f;

    public ShadowSettings validate() {
        if (cascades < 1 || cascades > 6) throw new IllegalArgumentException("cascades must be 1..6");
        if (mapResolution < 128 || mapResolution > 16384 || Integer.bitCount(mapResolution) != 1) {
            throw new IllegalArgumentException("mapResolution must be a power of two in 128..16384");
        }
        if (maxDistance <= 0f) throw new IllegalArgumentException("maxDistance must be > 0");
        if (splitLambda < 0f || splitLambda > 1f) throw new IllegalArgumentException("splitLambda must be in [0,1]");
        if (bias < 0f || normalBias < 0f || softness < 0f) throw new IllegalArgumentException("bias/softness must be >= 0");
        if (pcfTaps != 1 && pcfTaps != 4 && pcfTaps != 9 && pcfTaps != 16) {
            throw new IllegalArgumentException("pcfTaps must be 1, 4, 9 or 16");
        }
        return this;
    }

    /**
     * Practical split scheme blending logarithmic and uniform splits across the camera range.
     *
     * @param near camera near plane
     * @param far camera far plane
     * @param out receives split distances; must have at least {@link #cascades} slots
     */
    public void computeSplits(float near, float far, float[] out) {
        validate();
        float usableFar = Math.min(far, maxDistance);
        for (int i = 0; i < cascades; i++) {
            float p = (i + 1f) / cascades;
            float logSplit = near * (float) Math.pow(usableFar / near, p);
            float uniformSplit = near + (usableFar - near) * p;
            out[i] = splitLambda * logSplit + (1f - splitLambda) * uniformSplit;
        }
    }

    public ShadowSettings copy() {
        ShadowSettings s = new ShadowSettings();
        s.enabled = enabled;
        s.cascades = cascades;
        s.mapResolution = mapResolution;
        s.maxDistance = maxDistance;
        s.splitLambda = splitLambda;
        s.bias = bias;
        s.normalBias = normalBias;
        s.softness = softness;
        s.pcfTaps = pcfTaps;
        s.contactShadows = contactShadows;
        s.fadeStart = fadeStart;
        return s;
    }
}
