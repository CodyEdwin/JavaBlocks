package com.javablocks.modelcreator.format;

import java.util.List;
import java.util.Objects;

/** Procedural shape definitions supported by the recipe DSL (all dimensions in meters, Y-up). */
public sealed interface Shape {
    String type();

    record Box(float width, float height, float depth) implements Shape {
        public Box {
            requirePositive("width", width);
            requirePositive("height", height);
            requirePositive("depth", depth);
        }

        @Override
        public String type() {
            return "box";
        }
    }

    record Sphere(float radius, int stacks, int slices) implements Shape {
        public Sphere {
            requirePositive("radius", radius);
            requireIntRange("stacks", stacks, 2, 256);
            requireIntRange("slices", slices, 3, 512);
        }

        @Override
        public String type() {
            return "sphere";
        }
    }

    record Cylinder(float radiusTop, float radiusBottom, float height, int segments) implements Shape {
        public Cylinder {
            requireNonNegative("radiusTop", radiusTop);
            requireNonNegative("radiusBottom", radiusBottom);
            if (radiusTop <= 0f && radiusBottom <= 0f) throw new IllegalArgumentException("at least one radius must be > 0");
            requirePositive("height", height);
            requireIntRange("segments", segments, 3, 512);
        }

        @Override
        public String type() {
            return "cylinder";
        }
    }

    record Cone(float radius, float height, int segments) implements Shape {
        public Cone {
            requirePositive("radius", radius);
            requirePositive("height", height);
            requireIntRange("segments", segments, 3, 512);
        }

        @Override
        public String type() {
            return "cone";
        }
    }

    record Torus(float majorRadius, float minorRadius, int majorSegments, int minorSegments) implements Shape {
        public Torus {
            requirePositive("majorRadius", majorRadius);
            requirePositive("minorRadius", minorRadius);
            requireIntRange("majorSegments", majorSegments, 3, 512);
            requireIntRange("minorSegments", minorSegments, 3, 256);
        }

        @Override
        public String type() {
            return "torus";
        }
    }

    record Capsule(float radius, float height, int segments) implements Shape {
        public Capsule {
            requirePositive("radius", radius);
            requireNonNegative("height", height);
            requireIntRange("segments", segments, 3, 512);
        }

        @Override
        public String type() {
            return "capsule";
        }
    }

    record Plane(float width, float depth) implements Shape {
        public Plane {
            requirePositive("width", width);
            requirePositive("depth", depth);
        }

        @Override
        public String type() {
            return "plane";
        }
    }

    record Extrude(List<Vec2> polygon, float depth) implements Shape {
        public Extrude {
            Objects.requireNonNull(polygon, "polygon");
            if (polygon.size() < 3) throw new IllegalArgumentException("extrude polygon needs at least 3 points");
            polygon = List.copyOf(polygon);
            requirePositive("depth", depth);
        }

        @Override
        public String type() {
            return "extrude";
        }
    }

    record Lathe(List<Vec2> profile, int segments) implements Shape {
        public Lathe {
            Objects.requireNonNull(profile, "profile");
            if (profile.size() < 2) throw new IllegalArgumentException("lathe profile needs at least 2 points");
            profile = List.copyOf(profile);
            requireIntRange("segments", segments, 3, 512);
        }

        @Override
        public String type() {
            return "lathe";
        }
    }

    private static void requirePositive(String name, float value) {
        if (!Float.isFinite(value) || value <= 0f) throw new IllegalArgumentException(name + " must be finite and > 0");
    }

    private static void requireNonNegative(String name, float value) {
        if (!Float.isFinite(value) || value < 0f) throw new IllegalArgumentException(name + " must be finite and >= 0");
    }

    private static void requireIntRange(String name, int value, int min, int max) {
        if (value < min || value > max) throw new IllegalArgumentException(name + " must be in [" + min + "," + max + "]");
    }
}
