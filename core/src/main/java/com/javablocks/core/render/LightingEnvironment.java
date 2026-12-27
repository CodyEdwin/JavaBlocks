package com.javablocks.core.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;

/** Scene-level lighting, sky, fog, tone-map and shadow configuration. */
public final class LightingEnvironment {
    public enum ToneMapping { ACES, FILMIC, REINHARD, LINEAR }

    public final Color skyColor = new Color(0.06f, 0.12f, 0.24f, 1f);
    public final Color horizonColor = new Color(0.34f, 0.46f, 0.66f, 1f);
    public final Color groundColor = new Color(0.035f, 0.035f, 0.045f, 1f);
    public final Color ambientColor = new Color(1f, 1f, 1f, 1f);
    public float ambientIntensity = 0.22f;
    public float iblIntensity = 1f;
    public float environmentRotationDegrees;
    public float exposure = 1.05f;
    public ToneMapping toneMapping = ToneMapping.ACES;
    public float sunlightIntensity = 3.2f;
    public boolean fogEnabled = true;
    public final Color fogColor = new Color(0.26f, 0.34f, 0.48f, 1f);
    public float fogDensity = 0.012f;
    public float fogHeightFalloff = 0.15f;
    public float fogSunScatter = 0.35f;
    public float farClip = 250f;
    public final ShadowSettings shadows = new ShadowSettings();
    public final PostProcessSettings postProcess = new PostProcessSettings();

    private final Array<Light> lights = new Array<>(false, 8);
    private Light sun;

    public LightingEnvironment() {
        sun = Light.directional(-0.45f, -0.8f, -0.35f).color(1.0f, 0.93f, 0.82f).intensity(sunlightIntensity);
        sun.shadowBias = 0.0018f;
        lights.add(sun);
    }

    public Light getSun() {
        return sun;
    }

    /** Replaces the primary directional sun while preserving its registered position. */
    public void setSun(Light light) {
        if (light == null || light.type != Light.Type.DIRECTIONAL) {
            throw new IllegalArgumentException("sun must be a DIRECTIONAL light");
        }
        int index = lights.indexOf(sun, true);
        if (index >= 0) lights.set(index, light);
        else lights.add(light);
        sun = light;
        sunlightIntensity = light.intensity;
    }

    public LightingEnvironment add(Light light) {
        light.validate();
        if (light.type == Light.Type.DIRECTIONAL && light != sun) {
            throw new IllegalArgumentException("Only one directional sun is supported in the fast path; use point/spot for local lights");
        }
        lights.add(light);
        return this;
    }

    public boolean remove(Light light) {
        if (light == sun) throw new IllegalArgumentException("The primary sun cannot be removed; replace it with setSun");
        return lights.removeValue(light, true);
    }

    public Array<Light> lights() {
        return lights;
    }

    public int countLights(Light.Type type) {
        int count = 0;
        for (int i = 0; i < lights.size; i++) {
            Light light = lights.get(i);
            if (light.enabled && light.type == type) count++;
        }
        return count;
    }

    /** Packs enabled local lights up to {@code max} into {@code out}; returns the packed count. */
    public int collectLocalLights(int max, Array<Light> out) {
        out.clear();
        for (int i = 0; i < lights.size && out.size < max; i++) {
            Light light = lights.get(i);
            if (light.enabled && (light.type == Light.Type.POINT || light.type == Light.Type.SPOT)) out.add(light);
        }
        return out.size;
    }

    public LightingEnvironment validate() {
        shadows.validate();
        postProcess.validate();
        if (ambientIntensity < 0f || iblIntensity < 0f || exposure <= 0f) {
            throw new IllegalArgumentException("ambient/IBL/exposure values out of range");
        }
        if (fogDensity < 0f || fogHeightFalloff < 0f) throw new IllegalArgumentException("fog values out of range");
        for (int i = 0; i < lights.size; i++) lights.get(i).validate();
        return this;
    }
}
