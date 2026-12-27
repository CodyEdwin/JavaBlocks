package com.javablocks.core.render;

import com.badlogic.gdx.graphics.Color;
import com.javablocks.core.math.Vec3;

/** Analytic light source supporting directional, point and spot lights. */
public final class Light {
    public enum Type { DIRECTIONAL, POINT, SPOT }

    public final Type type;
    public final Color color = new Color(1f, 1f, 1f, 1f);
    public float intensity = 1f;
    public final Vec3 position = new Vec3();
    public final Vec3 direction = new Vec3(0f, -1f, 0f);
    public float range = 20f;
    public float innerConeDegrees = 20f;
    public float outerConeDegrees = 35f;
    public float sourceRadius = 0f;
    public boolean castShadows = true;
    public float shadowBias = 0.0015f;
    public float shadowSoftness = 1f;
    public float volumetricScattering = 0f;
    public boolean enabled = true;

    public Light(Type type) {
        this.type = type;
        direction.normalize();
    }

    public static Light directional(float x, float y, float z) {
        Light light = new Light(Type.DIRECTIONAL);
        light.direction.set(x, y, z).normalize();
        return light;
    }

    public static Light point(float x, float y, float z, float range) {
        Light light = new Light(Type.POINT);
        light.position.set(x, y, z);
        light.range = range;
        light.castShadows = false;
        return light;
    }

    public static Light spot(float x, float y, float z, float dirX, float dirY, float dirZ) {
        Light light = new Light(Type.SPOT);
        light.position.set(x, y, z);
        light.direction.set(dirX, dirY, dirZ).normalize();
        return light;
    }

    public Light color(float r, float g, float b) {
        color.set(r, g, b, 1f);
        return this;
    }

    public Light intensity(float value) {
        intensity = value;
        return this;
    }

    public Light range(float value) {
        range = value;
        return this;
    }

    public Light spotCone(float innerDegrees, float outerDegrees) {
        innerConeDegrees = innerDegrees;
        outerConeDegrees = outerDegrees;
        return this;
    }

    public Light castShadows(boolean value) {
        castShadows = value;
        return this;
    }

    public Light shadowBias(float value) {
        shadowBias = value;
        return this;
    }

    public Light volatileLight(float scattering) {
        volumetricScattering = scattering;
        return this;
    }

    public Light validate() {
        if (!Float.isFinite(intensity) || intensity < 0f) throw new IllegalArgumentException("intensity must be >= 0");
        if (!Float.isFinite(range) || range <= 0f) throw new IllegalArgumentException("range must be > 0");
        if (type != Type.DIRECTIONAL && direction.lengthSquared() < 1.0e-8f) {
            throw new IllegalArgumentException("point/spot light direction must be non-zero");
        }
        if (type == Type.SPOT) {
            if (innerConeDegrees < 0f || outerConeDegrees <= innerConeDegrees || outerConeDegrees > 180f) {
                throw new IllegalArgumentException("spot cone requires 0 <= inner < outer <= 180");
            }
        }
        if (sourceRadius < 0f || shadowBias < 0f || shadowSoftness < 0f) {
            throw new IllegalArgumentException("light radii/bias must be non-negative");
        }
        return this;
    }

    /** Smooth distance attenuation used by the forward shader preview and tests. */
    public float attenuationAt(Vec3 worldPosition) {
        if (type == Type.DIRECTIONAL) return 1f;
        float dx = worldPosition.x - position.x;
        float dy = worldPosition.y - position.y;
        float dz = worldPosition.z - position.z;
        float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance >= range) return 0f;
        float normalized = distance / range;
        float window = Math.max(0f, 1f - normalized * normalized * normalized * normalized);
        return (window * window) / (distance * distance + 1f);
    }
}
