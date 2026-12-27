package com.javablocks.core.render;

import com.badlogic.gdx.graphics.Color;

/**
 * Metallic/roughness PBR material. Values map directly to uniforms consumed by the JavaBlocks
 * forward+ shader and are validated before GPU upload.
 */
public final class PbrMaterial {
    public enum AlphaMode { OPAQUE, MASK, BLEND }

    public String name;
    public final Color baseColor = new Color(0.8f, 0.8f, 0.8f, 1f);
    public final Color emissive = new Color(0f, 0f, 0f, 1f);
    public float metallic;
    public float roughness = 0.65f;
    public float reflectance = 0.5f;
    public float emissiveIntensity;
    public float normalStrength = 1f;
    public float occlusionStrength = 1f;
    public float clearcoat;
    public float clearcoatRoughness = 0.03f;
    public float sheen;
    public float transmission;
    public float ior = 1.5f;
    public float alphaCutoff = 0.5f;
    public float uvScale = 1f;
    public int baseColorTexture = -1;
    public int normalTexture = -1;
    public int metallicRoughnessTexture = -1;
    public int emissiveTexture = -1;
    public int occlusionTexture = -1;
    public AlphaMode alphaMode = AlphaMode.OPAQUE;
    public boolean doubleSided;
    public boolean receiveShadows = true;

    public PbrMaterial(String name) {
        this.name = name;
    }

    public PbrMaterial baseColor(float r, float g, float b) {
        baseColor.set(r, g, b, 1f);
        return this;
    }

    public PbrMaterial alpha(float alpha) {
        baseColor.a = alpha;
        return this;
    }

    public PbrMaterial metallic(float value) {
        this.metallic = value;
        return this;
    }

    public PbrMaterial roughness(float value) {
        this.roughness = value;
        return this;
    }

    public PbrMaterial emissive(float r, float g, float b, float intensity) {
        this.emissive.set(r, g, b, 1f);
        this.emissiveIntensity = intensity;
        return this;
    }

    public PbrMaterial clearcoat(float amount, float roughnessValue) {
        this.clearcoat = amount;
        this.clearcoatRoughness = roughnessValue;
        return this;
    }

    public PbrMaterial reflectance(float value) {
        this.reflectance = value;
        return this;
    }

    public PbrMaterial transmission(float value) {
        this.transmission = value;
        return this;
    }

    public PbrMaterial sheen(float value) {
        this.sheen = value;
        return this;
    }

    public PbrMaterial normalStrength(float value) {
        this.normalStrength = value;
        return this;
    }

    public PbrMaterial occlusionStrength(float value) {
        this.occlusionStrength = value;
        return this;
    }

    public PbrMaterial uvScale(float value) {
        this.uvScale = value;
        return this;
    }

    public PbrMaterial alphaMode(AlphaMode mode) {
        this.alphaMode = mode;
        return this;
    }

    public PbrMaterial doubleSided(boolean value) {
        this.doubleSided = value;
        return this;
    }

    /** Dielectric F0 derived from reflectance (0..1 maps to 0..0.16 for IOR 1.5-like response). */
    public float dielectricF0() {
        float r = clamp01(reflectance);
        return 0.16f * r * r;
    }

    public PbrMaterial validate() {
        requireRange("metallic", metallic);
        requireRange("roughness", roughness);
        requireRange("reflectance", reflectance);
        requireRange("clearcoat", clearcoat);
        requireRange("clearcoatRoughness", clearcoatRoughness);
        requireRange("sheen", sheen);
        requireRange("transmission", transmission);
        requireRange("alphaCutoff", alphaCutoff);
        if (emissiveIntensity < 0f || !Float.isFinite(emissiveIntensity)) {
            throw new IllegalArgumentException("emissiveIntensity must be finite and >= 0");
        }
        if (ior <= 1f || !Float.isFinite(ior)) throw new IllegalArgumentException("ior must be > 1");
        if (uvScale <= 0f) throw new IllegalArgumentException("uvScale must be > 0");
        return this;
    }

    private static void requireRange(String label, float value) {
        if (!Float.isFinite(value) || value < 0f || value > 1f) {
            throw new IllegalArgumentException(label + " must be in [0,1], was " + value);
        }
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    public boolean isTransparent() {
        return alphaMode == AlphaMode.BLEND || baseColor.a < 1f;
    }

    public PbrMaterial copy() {
        PbrMaterial copy = new PbrMaterial(name);
        copy.baseColor.set(baseColor);
        copy.emissive.set(emissive);
        copy.metallic = metallic;
        copy.roughness = roughness;
        copy.reflectance = reflectance;
        copy.emissiveIntensity = emissiveIntensity;
        copy.normalStrength = normalStrength;
        copy.occlusionStrength = occlusionStrength;
        copy.clearcoat = clearcoat;
        copy.clearcoatRoughness = clearcoatRoughness;
        copy.sheen = sheen;
        copy.transmission = transmission;
        copy.ior = ior;
        copy.alphaCutoff = alphaCutoff;
        copy.uvScale = uvScale;
        copy.baseColorTexture = baseColorTexture;
        copy.normalTexture = normalTexture;
        copy.metallicRoughnessTexture = metallicRoughnessTexture;
        copy.emissiveTexture = emissiveTexture;
        copy.occlusionTexture = occlusionTexture;
        copy.alphaMode = alphaMode;
        copy.doubleSided = doubleSided;
        copy.receiveShadows = receiveShadows;
        return copy;
    }

    // ---- Curated starter library -------------------------------------------------------------

    public static PbrMaterial gold() {
        return new PbrMaterial("gold").baseColor(1.0f, 0.72f, 0.28f).metallic(1f).roughness(0.18f);
    }

    public static PbrMaterial brushedSteel() {
        return new PbrMaterial("brushed_steel").baseColor(0.62f, 0.65f, 0.70f).metallic(1f).roughness(0.36f);
    }

    public static PbrMaterial polishedPlastic(String name, float r, float g, float b) {
        return new PbrMaterial(name).baseColor(r, g, b).metallic(0f).roughness(0.22f).clearcoat(0.8f, 0.05f);
    }

    public static PbrMaterial neon(String name, float r, float g, float b) {
        return new PbrMaterial(name).baseColor(r * 0.25f, g * 0.25f, b * 0.25f).roughness(0.35f)
                .emissive(r, g, b, 6f);
    }

    public static PbrMaterial glass() {
        return new PbrMaterial("glass").baseColor(0.75f, 0.9f, 1f).alpha(0.28f).roughness(0.05f)
                .transmission(1f).alphaMode(AlphaMode.BLEND).doubleSided(true).reflectance(0.8f);
    }

    public static PbrMaterial rubber(String name, float r, float g, float b) {
        return new PbrMaterial(name).baseColor(r, g, b).metallic(0f).roughness(0.92f);
    }
}
