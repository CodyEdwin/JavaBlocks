package com.javablocks.modelcreator.mesh;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.javablocks.modelcreator.format.MaterialSpec;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.RecipeException;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.format.Vec2;
import com.javablocks.modelcreator.format.Vec3;

class MeshBuilderTest {
    private final MeshBuilder builder = new MeshBuilder();

    @Test
    void boxAndPlaneHaveExactTopologyBoundsAndNormals() {
        ModelRecipe boxRecipe = recipe(List.of(Part.of("box", new Shape.Box(2f, 4f, 6f), "gold")));
        ModelMesh box = builder.build(boxRecipe);
        assertEquals(36, box.vertexCount());
        assertEquals(12, box.triangleCount());
        assertArrayEquals(new float[]{-1f, -2f, -3f}, box.boundsMin(), 1e-6f);
        assertArrayEquals(new float[]{1f, 2f, 3f}, box.boundsMax(), 1e-6f);
        assertMeshSane(box);

        ModelMesh plane = builder.build(recipe(List.of(Part.of("floor", new Shape.Plane(4f, 6f), "concrete"))));
        assertEquals(2, plane.triangleCount());
        assertArrayEquals(new float[]{-2f, 0f, -3f}, plane.boundsMin(), 1e-6f);
        assertArrayEquals(new float[]{2f, 0f, 3f}, plane.boundsMax(), 1e-6f);
        assertMeshSane(plane);
        float[] v = plane.groups().get(0).verticesUnsafe();
        for (int i = 0; i < v.length; i += 8) {
            assertEquals(0f, v[i + 3], 1e-6f);
            assertEquals(1f, v[i + 4], 1e-6f);
            assertEquals(0f, v[i + 5], 1e-6f);
        }
    }

    @Test
    void sphereCylinderConeTorusCapsuleGenerateSaneGeometry() {
        ModelRecipe recipe = recipe(List.of(
                Part.of("sphere", new Shape.Sphere(1f, 12, 16), "gold"),
                Part.of("cylinder", new Shape.Cylinder(0.4f, 0.6f, 2f, 24), "brushed_steel"),
                Part.of("cone", new Shape.Cone(1f, 2f, 24), "ruby"),
                Part.of("torus", new Shape.Torus(1f, 0.25f, 32, 12), "neon_cyan"),
                Part.of("capsule", new Shape.Capsule(0.5f, 1f, 16), "glass")));
        ModelMesh mesh = builder.build(recipe);
        assertMeshSane(mesh);
        assertEquals(5, mesh.groups().size());
        assertEquals(5, mesh.materialCount());
        for (MeshGroup group : mesh.groups()) {
            assertTrue(group.triangleCount() > 0, group.material());
            assertEquals(group.vertexCount(), group.triangleCount() * 3);
        }
        // Whole scene bounds cover all shapes centered at origin.
        assertTrue(mesh.boundsMin()[0] <= -1.24f);
        assertTrue(mesh.boundsMax()[0] >= 1.24f);
        assertTrue(mesh.boundsMin()[1] <= -1.0f);
        assertTrue(mesh.boundsMax()[1] >= 1.0f);

        ModelMesh sphere = builder.build(recipe(List.of(Part.of("s", new Shape.Sphere(1f, 12, 16), "gold"))));
        assertArrayEquals(new float[]{-1f, -1f, -1f}, sphere.boundsMin(), 0.01f);
        assertArrayEquals(new float[]{1f, 1f, 1f}, sphere.boundsMax(), 0.01f);
        assertEquals(2 * 16 * (12 - 1), sphere.triangleCount());

        ModelMesh cylinder = builder.build(recipe(List.of(Part.of("c", new Shape.Cylinder(0.5f, 0.5f, 2f, 24), "gold"))));
        assertArrayEquals(new float[]{-0.5f, -1f, -0.5f}, cylinder.boundsMin(), 1e-5f);
        assertArrayEquals(new float[]{0.5f, 1f, 0.5f}, cylinder.boundsMax(), 1e-5f);
        assertEquals(24 * 4, cylinder.triangleCount());

        ModelMesh torus = builder.build(recipe(List.of(Part.of("t", new Shape.Torus(1f, 0.25f, 32, 12), "gold"))));
        assertArrayEquals(new float[]{-1.25f, -0.25f, -1.25f}, torus.boundsMin(), 1e-5f);
        assertArrayEquals(new float[]{1.25f, 0.25f, 1.25f}, torus.boundsMax(), 1e-5f);

        ModelMesh capsule = builder.build(recipe(List.of(Part.of("cap", new Shape.Capsule(0.5f, 1f, 16), "gold"))));
        assertArrayEquals(new float[]{-0.5f, -1f, -0.5f}, capsule.boundsMin(), 1e-5f);
        assertArrayEquals(new float[]{0.5f, 1f, 0.5f}, capsule.boundsMax(), 1e-5f);
        assertMeshSane(capsule);

        // Flat-shaded variants must also keep consistent outward normals.
        List<Part> faceted = List.of(
                Part.of("s", new Shape.Sphere(1f, 6, 8), "gold").withSmooth(false),
                Part.of("t", new Shape.Torus(1f, 0.2f, 12, 6), "gold").withSmooth(false),
                Part.of("cap", new Shape.Capsule(0.4f, 0.5f, 10), "gold").withSmooth(false),
                Part.of("c", new Shape.Cone(0.5f, 1f, 10), "gold").withSmooth(false));
        assertMeshSane(builder.build(recipe(faceted)));
    }

    @Test
    void extrudeHandlesConvexAndConcavePolygonsWithConsistentCapsAndSides() {
        List<Vec2> lShape = List.of(new Vec2(0, 0), new Vec2(2, 0), new Vec2(2, 1), new Vec2(1, 1), new Vec2(1, 2), new Vec2(0, 2));
        ModelMesh mesh = builder.build(recipe(List.of(Part.of("l", new Shape.Extrude(lShape, 0.4f), "patina"))));
        assertMeshSane(mesh);
        assertEquals(4 * lShape.size() - 4, mesh.triangleCount());
        assertArrayEquals(new float[]{0f, 0f, -0.2f}, mesh.boundsMin(), 1e-6f);
        assertArrayEquals(new float[]{2f, 2f, 0.2f}, mesh.boundsMax(), 1e-6f);
        // Front cap (+Z) triangles must cover exactly the polygon area (3.0) once.
        double frontArea = capArea(mesh, 0.2f);
        assertEquals(3.0, frontArea, 1e-5);

        // Clockwise input must produce identical outward geometry.
        List<Vec2> clockwise = List.of(new Vec2(0, 0), new Vec2(0, 2), new Vec2(1, 2), new Vec2(1, 1), new Vec2(2, 1), new Vec2(2, 0));
        ModelMesh reversed = builder.build(recipe(List.of(Part.of("l", new Shape.Extrude(clockwise, 0.4f), "patina"))));
        assertMeshSane(reversed);
        assertEquals(mesh.triangleCount(), reversed.triangleCount());
        assertArrayEquals(mesh.boundsMin(), reversed.boundsMin(), 1e-6f);
        assertArrayEquals(mesh.boundsMax(), reversed.boundsMax(), 1e-6f);

        // Triangle-only polygon.
        ModelMesh triangle = builder.build(recipe(List.of(Part.of("tri", new Shape.Extrude(
                List.of(new Vec2(-0.5f, 0f), new Vec2(0.5f, 0f), new Vec2(0f, 0.8f)), 0.2f), "gold"))));
        assertMeshSane(triangle);
        assertEquals(8, triangle.triangleCount());
    }

    @Test
    void latheRevolvesProfilesWithClosedCapsAndSaneNormals() {
        Shape.Lathe barrel = new Shape.Lathe(List.of(
                new Vec2(0f, 0f), new Vec2(0.6f, 0f), new Vec2(0.7f, 0.4f), new Vec2(0.55f, 1.2f),
                new Vec2(0.3f, 1.5f), new Vec2(0f, 1.5f)), 24);
        ModelMesh mesh = builder.build(recipe(List.of(Part.of("barrel", barrel, "ruby"))));
        assertMeshSane(mesh);
        assertTrue(mesh.triangleCount() >= 24 * 4);
        assertTrue(mesh.triangleCount() <= 2 * 24 * 5);
        assertEquals(-0.7f, mesh.boundsMin()[0], 0.002f);
        assertEquals(0.7f, mesh.boundsMax()[0], 0.002f);
        assertEquals(0f, mesh.boundsMin()[1], 1e-6f);
        assertEquals(1.5f, mesh.boundsMax()[1], 1e-6f);
        Shape.Lathe flatBarrel = new Shape.Lathe(List.of(
                new Vec2(0f, 0f), new Vec2(0.6f, 0f), new Vec2(0.7f, 0.4f), new Vec2(0.55f, 1.2f),
                new Vec2(0.3f, 1.5f), new Vec2(0f, 1.5f)), 24);
        assertMeshSane(builder.build(recipe(List.of(Part.of("flat", flatBarrel, "ruby").withSmooth(false)))));

        // Cone-like lathe with sharp corners should stay sane as well.
        Shape.Lathe vase = new Shape.Lathe(List.of(new Vec2(0, 0), new Vec2(0.4f, 0), new Vec2(0.5f, 0.8f),
                new Vec2(0.25f, 1.1f), new Vec2(0.3f, 1.3f), new Vec2(0.24f, 1.3f), new Vec2(0.18f, 1.1f)), 20);
        assertMeshSane(builder.build(recipe(List.of(Part.of("vase", vase, "gold")))));
    }

    @Test
    void transformsGroupByMaterialAndPreserveOutwardWindingIncludingMirrors() {
        Map<String, MaterialSpec> mats = new LinkedHashMap<>();
        mats.put("custom", MaterialSpec.DEFAULT.withBaseColor(new com.javablocks.modelcreator.format.Rgb(0.1f, 0.9f, 0.2f)));
        ModelRecipe recipe = new ModelRecipe("Transformed", "", mats, List.of(
                new Part("left", new Shape.Box(1f, 1f, 1f), new Vec3(10f, 0f, 0f), new Vec3(0f, 90f, 0f), new Vec3(2f, 1f, 1f), "gold", false),
                new Part("right", new Shape.Box(1f, 1f, 1f), new Vec3(-2f, 0f, 0f), new Vec3(0f, 0f, 0f), new Vec3(-1f, 1f, 1f), "custom", false),
                new Part("right2", new Shape.Sphere(0.5f, 10, 12), new Vec3(-2f, 2f, 0f), new Vec3(0f, 0f, 0f), new Vec3(-1f, 1f, 1f), "custom", null)));
        ModelMesh mesh = builder.build(recipe);
        assertMeshSane(mesh);
        assertEquals(List.of("gold", "custom"), mesh.materialNames());
        MeshGroup custom = mesh.group("custom");
        assertNotNull(custom);
        assertEquals(12 + 2 * 12 * (10 - 1), custom.triangleCount());
        // Left box: rotated 90 deg around Y then translated to x=10.
        MeshGroup gold = mesh.group("gold");
        float[] bounds = groupBounds(gold);
        assertEquals(9.5f, bounds[0], 1e-5f);
        assertEquals(10.5f, bounds[3], 1e-5f);
        assertEquals(-0.5f, bounds[1], 1e-5f);
        assertEquals(0.5f, bounds[4], 1e-5f);
        assertEquals(-1f, bounds[2], 1e-5f);
        assertEquals(1f, bounds[5], 1e-5f);

        // Rotation ordering: 90 deg X turns +Y into +Z, then 90 deg Y turns +Z into +X.
        ModelMesh rot = builder.build(recipe(List.of(new Part("r", new Shape.Box(0.2f, 2f, 0.2f), Vec3.ZERO,
                new Vec3(90f, 90f, 0f), Vec3.ONE, "gold", false))));
        assertMeshSane(rot);
        float[] rb = groupBounds(rot.groups().get(0));
        assertTrue(rb[3] > 0.9f && rb[0] < -0.9f, "long axis should point along X");
        assertTrue(rb[4] - rb[1] < 0.3f);
        assertTrue(rb[5] - rb[2] < 0.3f);
    }

    @Test
    void buildIsDeterministicAndStarterShowcaseAreSane() {
        for (ModelRecipe recipe : List.of(StarterRecipes.starter("Beacon"), StarterRecipes.showcase("Showcase"))) {
            ModelMesh first = builder.build(recipe);
            ModelMesh second = builder.build(recipe);
            assertMeshSane(first);
            assertEquals(first.vertexCount(), second.vertexCount());
            assertEquals(first.triangleCount(), second.triangleCount());
            assertEquals(first.materialNames(), second.materialNames());
            assertArrayEquals(MeshBuilder.allVertices(first), MeshBuilder.allVertices(second));
            assertArrayEquals(first.boundsMin(), second.boundsMin());
            assertArrayEquals(first.boundsMax(), second.boundsMax());
            assertEquals(recipe.parts().size(), first.partCount());
            assertTrue(first.boundingRadius() > 0f);
            assertTrue(first.triangleCount() <= 300_000);
        }
        // Showcase exercises all nine shapes.
        ModelMesh showcase = builder.build(StarterRecipes.showcase("Showcase"));
        assertTrue(showcase.groups().size() >= 6);
        assertTrue(showcase.materialNames().containsAll(List.of("glass", "brushed_steel", "patina", "glow", "cobalt_plastic", "emerald", "ruby", "concrete")));
    }

    @Test
    void invalidRecipesAreRejectedByBuilder() {
        ModelRecipe invalid = new ModelRecipe("Bad", "", Map.of(), List.of(Part.of("x", new Shape.Box(1, 1, 1), "missing")));
        assertThrows(RecipeException.class, () -> builder.build(invalid));
    }

    private static ModelRecipe recipe(List<Part> parts) {
        return new ModelRecipe("Test", "", Map.of(), parts);
    }

    private static double capArea(ModelMesh mesh, float z) {
        float[] v = mesh.groups().get(0).verticesUnsafe();
        double area = 0;
        for (int i = 0; i < v.length; i += 24) {
            if (Math.abs(v[i + 2] - z) < 1e-5f && Math.abs(v[i + 10] - z) < 1e-5f && Math.abs(v[i + 18] - z) < 1e-5f) {
                float ax = v[i + 8] - v[i], ay = v[i + 9] - v[i + 1];
                float bx = v[i + 16] - v[i], by = v[i + 17] - v[i + 1];
                area += Math.abs(ax * by - ay * bx) * 0.5;
            }
        }
        return area;
    }

    static void assertMeshSane(ModelMesh mesh) {
        assertTrue(mesh.vertexCount() > 0, "mesh must contain vertices");
        assertEquals(mesh.vertexCount(), mesh.triangleCount() * 3);
        for (MeshGroup group : mesh.groups()) {
            float[] v = group.verticesUnsafe();
            assertEquals(0, v.length % 24);
            for (int i = 0; i < v.length; i += 24) {
                for (int k = 0; k < 24; k++) assertTrue(Float.isFinite(v[i + k]), "non-finite vertex component");
                float ux = v[i + 8] - v[i], uy = v[i + 9] - v[i + 1], uz = v[i + 10] - v[i + 2];
                float vx = v[i + 16] - v[i], vy = v[i + 17] - v[i + 1], vz = v[i + 18] - v[i + 2];
                float gx = uy * vz - uz * vy;
                float gy = uz * vx - ux * vz;
                float gz = ux * vy - uy * vx;
                float geoLen = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
                assertTrue(geoLen > 1e-10f, "degenerate triangle in group " + group.material());
                for (int vtx = 0; vtx < 3; vtx++) {
                    int base = i + vtx * 8;
                    float nx = v[base + 3], ny = v[base + 4], nz = v[base + 5];
                    float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                    assertEquals(1f, len, 1e-4f, "normal must be unit length");
                    float dot = (nx * gx + ny * gy + nz * gz) / geoLen;
                    assertTrue(dot > 0f, "normal must face outward with winding; dot=" + dot + " group=" + group.material());
                    assertTrue(v[base + 6] >= -1e-4f && v[base + 6] <= 1.01f, "u range");
                    assertTrue(v[base + 7] >= -1e-4f && v[base + 7] <= 1.01f, "v range");
                }
            }
        }
    }

    private static float[] groupBounds(MeshGroup group) {
        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        float[] v = group.verticesUnsafe();
        for (int i = 0; i < v.length; i += 8) {
            for (int a = 0; a < 3; a++) {
                min[a] = Math.min(min[a], v[i + a]);
                max[a] = Math.max(max[a], v[i + a]);
            }
        }
        return new float[]{min[0], min[1], min[2], max[0], max[1], max[2]};
    }
}
