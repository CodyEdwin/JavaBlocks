package com.javablocks.modelcreator.format;

import java.util.Objects;

/** One placed procedural shape. Rotation is Euler XYZ in degrees; scale may be non-uniform. */
public record Part(
        String name,
        Shape shape,
        Vec3 position,
        Vec3 rotation,
        Vec3 scale,
        String material,
        Boolean smooth
) {
    public Part {
        name = name == null ? "" : name.trim();
        Objects.requireNonNull(shape, "shape");
        position = position == null ? Vec3.ZERO : position;
        rotation = rotation == null ? Vec3.ZERO : rotation;
        scale = scale == null ? Vec3.ONE : scale;
        material = material == null || material.isBlank() ? "default" : material.trim();
        if (scale.x() == 0f || scale.y() == 0f || scale.z() == 0f) {
            throw new IllegalArgumentException("scale components cannot be zero");
        }
    }

    public static Part of(String name, Shape shape, String material) {
        return new Part(name, shape, Vec3.ZERO, Vec3.ZERO, Vec3.ONE, material, null);
    }

    public Part at(float x, float y, float z) {
        return new Part(name, shape, new Vec3(x, y, z), rotation, scale, material, smooth);
    }

    public Part rotated(float rx, float ry, float rz) {
        return new Part(name, shape, position, new Vec3(rx, ry, rz), scale, material, smooth);
    }

    public Part scaled(float x, float y, float z) {
        return new Part(name, shape, position, rotation, new Vec3(x, y, z), material, smooth);
    }

    public Part withMaterial(String value) {
        return new Part(name, shape, position, rotation, scale, value, smooth);
    }

    public Part withSmooth(Boolean value) {
        return new Part(name, shape, position, rotation, scale, material, value);
    }
}
