package com.javablocks.modelcreator.format;

import java.util.Objects;

/**
 * Resolved PBR material values. Numeric ranges mirror JavaBlocks {@code PbrMaterial}:
 * metallic/roughness/reflectance/clearcoat/opacity/transmission are in [0,1], colors in [0,1],
 * emissiveIntensity is finite and >= 0.
 */
public record MaterialSpec(
        Rgb baseColor,
        float metallic,
        float roughness,
        Rgb emissive,
        float emissiveIntensity,
        float opacity,
        float reflectance,
        float clearcoat,
        float transmission
) {
    public static final MaterialSpec DEFAULT = new MaterialSpec(
            new Rgb(0.7f, 0.7f, 0.72f), 0f, 0.7f, Rgb.BLACK, 0f, 1f, 0.5f, 0f, 0f);

    public MaterialSpec {
        Objects.requireNonNull(baseColor, "baseColor");
        Objects.requireNonNull(emissive, "emissive");
        requireUnit("metallic", metallic);
        requireUnit("roughness", roughness);
        requireUnit("opacity", opacity);
        requireUnit("reflectance", reflectance);
        requireUnit("clearcoat", clearcoat);
        requireUnit("transmission", transmission);
        if (!Float.isFinite(emissiveIntensity) || emissiveIntensity < 0f) {
            throw new IllegalArgumentException("emissiveIntensity must be finite and >= 0");
        }
    }

    private static void requireUnit(String name, float value) {
        if (!Float.isFinite(value) || value < 0f || value > 1f) {
            throw new IllegalArgumentException(name + " must be in [0,1]");
        }
    }

    public boolean isTransparent() {
        return opacity < 1f || transmission > 0f;
    }

    public MaterialSpec withBaseColor(Rgb value) {
        return new MaterialSpec(Objects.requireNonNull(value), metallic, roughness, emissive, emissiveIntensity, opacity,
                reflectance, clearcoat, transmission);
    }

    public MaterialSpec withMetallic(float value) {
        return new MaterialSpec(baseColor, value, roughness, emissive, emissiveIntensity, opacity, reflectance, clearcoat,
                transmission);
    }

    public MaterialSpec withRoughness(float value) {
        return new MaterialSpec(baseColor, metallic, value, emissive, emissiveIntensity, opacity, reflectance, clearcoat,
                transmission);
    }

    public MaterialSpec withEmissive(Rgb value, float intensity) {
        return new MaterialSpec(baseColor, metallic, roughness, Objects.requireNonNull(value), intensity, opacity,
                reflectance, clearcoat, transmission);
    }

    public MaterialSpec withOpacity(float value) {
        return new MaterialSpec(baseColor, metallic, roughness, emissive, emissiveIntensity, value, reflectance, clearcoat,
                transmission);
    }

    public MaterialSpec withReflectance(float value) {
        return new MaterialSpec(baseColor, metallic, roughness, emissive, emissiveIntensity, opacity, value, clearcoat,
                transmission);
    }

    public MaterialSpec withClearcoat(float value) {
        return new MaterialSpec(baseColor, metallic, roughness, emissive, emissiveIntensity, opacity, reflectance, value,
                transmission);
    }

    public MaterialSpec withTransmission(float value) {
        return new MaterialSpec(baseColor, metallic, roughness, emissive, emissiveIntensity, opacity, reflectance, clearcoat,
                value);
    }
}
