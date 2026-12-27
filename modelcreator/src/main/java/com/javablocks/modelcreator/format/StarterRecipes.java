package com.javablocks.modelcreator.format;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Built-in starter and showcase recipes used by scaffolding, docs, examples and tests. */
public final class StarterRecipes {
    private StarterRecipes() {
    }

    /** A compact but layered model that uses boxes, cylinders, torus and emissive accents. */
    public static ModelRecipe starter(String name) {
        String modelName = name == null || name.isBlank() ? "Field Beacon" : name.trim();
        Map<String, MaterialSpec> materials = new LinkedHashMap<>();
        materials.put("crystal", MaterialPresets.find("neon_cyan").orElseThrow()
                .withRoughness(0.12f)
                .withEmissive(new Rgb(0.25f, 0.85f, 1.0f), 4.5f));
        materials.put("dark_metal", new MaterialSpec(new Rgb(0.08f, 0.09f, 0.11f), 0.9f, 0.42f, Rgb.BLACK, 0f, 1f, 0.6f, 0f, 0f));
        List<Part> parts = List.of(
                new Part("BasePlate", new Shape.Box(1.8f, 0.16f, 1.8f), new Vec3(0f, 0.08f, 0f), Vec3.ZERO, Vec3.ONE, "concrete", false),
                new Part("BaseTrim", new Shape.Box(1.52f, 0.12f, 1.52f), new Vec3(0f, 0.22f, 0f), Vec3.ZERO, Vec3.ONE, "dark_metal", false),
                new Part("CornerStudFL", new Shape.Cylinder(0.09f, 0.11f, 0.16f, 16), new Vec3(0.72f, 0.34f, 0.72f), Vec3.ZERO, Vec3.ONE, "gold", null),
                new Part("CornerStudFR", new Shape.Cylinder(0.09f, 0.11f, 0.16f, 16), new Vec3(-0.72f, 0.34f, 0.72f), Vec3.ZERO, Vec3.ONE, "gold", null),
                new Part("CornerStudBL", new Shape.Cylinder(0.09f, 0.11f, 0.16f, 16), new Vec3(0.72f, 0.34f, -0.72f), Vec3.ZERO, Vec3.ONE, "gold", null),
                new Part("CornerStudBR", new Shape.Cylinder(0.09f, 0.11f, 0.16f, 16), new Vec3(-0.72f, 0.34f, -0.72f), Vec3.ZERO, Vec3.ONE, "gold", null),
                new Part("ColumnFoot", new Shape.Cylinder(0.38f, 0.44f, 0.22f, 32), new Vec3(0f, 0.39f, 0f), Vec3.ZERO, Vec3.ONE, "brushed_steel", null),
                new Part("Column", new Shape.Cylinder(0.2f, 0.3f, 1.5f, 32), new Vec3(0f, 1.25f, 0f), Vec3.ZERO, Vec3.ONE, "brushed_steel", null),
                new Part("ColumnCollar", new Shape.Torus(0.28f, 0.07f, 32, 12), new Vec3(0f, 1.72f, 0f), Vec3.ZERO, Vec3.ONE, "gold", null),
                new Part("EnergyRing", new Shape.Torus(0.46f, 0.055f, 40, 14), new Vec3(0f, 2.42f, 0f), new Vec3(90f, 0f, 0f), Vec3.ONE, "crystal", null),
                new Part("EnergyRingInner", new Shape.Torus(0.32f, 0.035f, 32, 10), new Vec3(0f, 2.42f, 0f), new Vec3(90f, 30f, 0f), Vec3.ONE, "neon_gold", null),
                new Part("Core", new Shape.Sphere(0.24f, 20, 32), new Vec3(0f, 2.42f, 0f), Vec3.ZERO, Vec3.ONE, "crystal", null),
                new Part("CapArm", new Shape.Cone(0.34f, 0.3f, 28), new Vec3(0f, 2.82f, 0f), Vec3.ZERO, Vec3.ONE, "patina", null)
        );
        return new ModelRecipe(modelName, "Layered field beacon with steel column, energy rings and emissive crystal core.", materials, parts);
    }

    /** Demonstrates all nine supported shapes with transforms and custom materials. */
    public static ModelRecipe showcase(String name) {
        String modelName = name == null || name.isBlank() ? "Shape Showcase" : name.trim();
        Map<String, MaterialSpec> materials = new LinkedHashMap<>();
        materials.put("glow", MaterialPresets.find("neon_magenta").orElseThrow()
                .withEmissive(new Rgb(1.0f, 0.25f, 0.75f), 3.5f));
        materials.put("emerald", new MaterialSpec(new Rgb(0.05f, 0.55f, 0.32f), 0.15f, 0.18f, Rgb.BLACK, 0f, 1f, 0.7f, 0.6f, 0f));
        List<Part> parts = List.of(
                new Part("Floor", new Shape.Plane(6f, 6f), new Vec3(0f, 0f, 0f), Vec3.ZERO, Vec3.ONE, "concrete", null),
                new Part("Plinth", new Shape.Box(1.4f, 0.3f, 1.4f), new Vec3(-2.2f, 0.15f, 0.4f), new Vec3(0f, 20f, 0f), Vec3.ONE, "gold", false),
                new Part("Orb", new Shape.Sphere(0.65f, 24, 36), new Vec3(-2.2f, 0.95f, 0.4f), Vec3.ZERO, Vec3.ONE, "glass", null),
                new Part("Pillar", new Shape.Cylinder(0.35f, 0.5f, 1.5f, 32), new Vec3(-0.7f, 0.75f, 0.4f), Vec3.ZERO, Vec3.ONE, "brushed_steel", null),
                new Part("Spire", new Shape.Cone(0.45f, 1.3f, 32), new Vec3(0.8f, 1.25f, 0.4f), Vec3.ZERO, Vec3.ONE, "patina", null),
                new Part("Halo", new Shape.Torus(0.55f, 0.12f, 36, 14), new Vec3(2.2f, 0.9f, 0.4f), new Vec3(72f, 0f, 12f), Vec3.ONE, "glow", null),
                new Part("Pod", new Shape.Capsule(0.3f, 0.9f, 24), new Vec3(-1.2f, 0.75f, -1.4f), new Vec3(0f, 0f, 14f), Vec3.ONE, "cobalt_plastic", null),
                new Part("Blade", new Shape.Extrude(List.of(
                        new Vec2(-0.35f, -0.8f), new Vec2(0.35f, -0.8f), new Vec2(0.45f, 0.35f),
                        new Vec2(0f, 1.0f), new Vec2(-0.45f, 0.35f)), 0.16f),
                        new Vec3(0.2f, 0.9f, -1.5f), new Vec3(0f, 25f, -10f), Vec3.ONE, "emerald", false),
                new Part("Vase", new Shape.Lathe(List.of(
                        new Vec2(0f, 0f), new Vec2(0.42f, 0f), new Vec2(0.52f, 0.35f),
                        new Vec2(0.3f, 0.85f), new Vec2(0.18f, 1.0f), new Vec2(0.26f, 1.2f),
                        new Vec2(0.2f, 1.25f)), 32),
                        new Vec3(1.6f, 0.25f, -1.4f), Vec3.ZERO, Vec3.ONE, "ruby", null)
        );
        return new ModelRecipe(modelName, "Reference model demonstrating all nine procedural shapes, transforms and custom PBR materials.", materials, parts);
    }
}
