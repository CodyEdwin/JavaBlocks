package com.javablocks.modelcreator.javablocks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.mesh.MeshBuilder;
import com.javablocks.modelcreator.mesh.ModelMesh;

class JavaBlocksExporterTest {
    private final MeshBuilder meshes = new MeshBuilder();
    private final JavaBlocksExporter exporter = new JavaBlocksExporter(meshes);

    @Test
    void objAndMtlMatchMeshAndStayInJavaBlocksSubset() {
        ModelRecipe recipe = StarterRecipes.starter("Field Beacon");
        ModelMesh mesh = meshes.build(recipe);
        String base = "field-beacon";
        String obj = ObjExporter.obj(recipe, mesh, base);
        String mtl = ObjExporter.mtl(recipe, mesh);

        assertTrue(obj.contains("mtllib field-beacon.mtl"));
        assertTrue(obj.contains("o field-beacon"));
        for (String material : mesh.materialNames()) {
            assertTrue(obj.contains("usemtl " + material), material);
            assertTrue(mtl.contains("newmtl " + material), material);
        }
        assertTrue(mtl.contains("Pm 0.900000"));
        assertTrue(mtl.contains("Pr "));

        int vertexLines = 0, texLines = 0, normalLines = 0, faceLines = 0;
        int maxIndex = 0;
        for (String line : obj.split("\n")) {
            String[] parts = line.trim().split("\\s+");
            switch (parts[0]) {
                case "v" -> {
                    assertEquals(4, parts.length);
                    parseFinite(parts, 1, 3);
                    vertexLines++;
                }
                case "vt" -> {
                    assertEquals(3, parts.length);
                    texLines++;
                }
                case "vn" -> {
                    assertEquals(4, parts.length);
                    parseFinite(parts, 1, 3);
                    normalLines++;
                }
                case "f" -> {
                    assertEquals(4, parts.length);
                    for (int i = 1; i <= 3; i++) {
                        String[] idx = parts[i].split("/", -1);
                        assertEquals(3, idx.length);
                        assertEquals(idx[0], idx[1]);
                        assertEquals(idx[0], idx[2]);
                        int value = Integer.parseInt(idx[0]);
                        assertTrue(value >= 1);
                        maxIndex = Math.max(maxIndex, value);
                    }
                    faceLines++;
                }
                default -> {
                }
            }
        }
        assertEquals(mesh.vertexCount(), vertexLines);
        assertEquals(mesh.vertexCount(), texLines);
        assertEquals(mesh.vertexCount(), normalLines);
        assertEquals(mesh.triangleCount(), faceLines);
        assertEquals(mesh.vertexCount(), maxIndex);
        // Validate UV/normal values are in valid ranges.
        for (String line : obj.split("\n")) {
            if (line.startsWith("vt ")) {
                String[] p = line.split("\\s+");
                float u = Float.parseFloat(p[1]);
                float v = Float.parseFloat(p[2]);
                assertTrue(u >= 0f && u <= 1f, line);
                assertTrue(v >= 0f && v <= 1f, line);
            } else if (line.startsWith("vn ")) {
                String[] p = line.split("\\s+");
                float x = Float.parseFloat(p[1]), y = Float.parseFloat(p[2]), z = Float.parseFloat(p[3]);
                assertEquals(1f, Math.sqrt(x * x + y * y + z * z), 1e-3f, line);
            }
        }
    }

    @Test
    void jbmodelCarriesPbrMaterialsAndMeshDataCompatibleGroups() {
        ModelRecipe recipe = StarterRecipes.starter("Field Beacon");
        ModelMesh mesh = meshes.build(recipe);
        String json = JbModelExporter.export(recipe, mesh, "field-beacon");
        JsonValue root = new JsonReader().parse(json);
        assertEquals(JbModelExporter.FORMAT, root.getString("format"));
        assertEquals(JbModelExporter.VERSION, root.getInt("version"));
        assertEquals("Field Beacon", root.getString("name"));
        assertEquals("meters", root.getString("units"));
        assertEquals("Y", root.getString("upAxis"));
        assertEquals("field-beacon.obj", root.getString("obj"));
        assertEquals("field-beacon.mtl", root.getString("mtl"));
        assertEquals("field-beacon.jbs", root.getString("scene"));
        assertEquals(mesh.triangleCount(), root.get("stats").getInt("triangles"));
        assertEquals(mesh.vertexCount(), root.get("stats").getInt("vertices"));
        assertEquals(mesh.materialCount(), root.get("stats").getInt("materials"));

        JsonValue crystal = root.get("materials").get("crystal");
        assertNotNull(crystal);
        assertEquals("crystal", crystal.getString("name"));
        assertEquals(0.12f, crystal.getFloat("roughness"), 1e-4f);
        assertEquals(4.5f, crystal.getFloat("emissiveIntensity"), 1e-4f);
        assertTrue(crystal.has("baseColor"));
        assertTrue(crystal.has("transparent"));
        assertFalse(crystal.getBoolean("transparent"));

        JsonValue groups = root.get("mesh").get("groups");
        assertEquals(mesh.materialCount(), groups.size);
        int totalVertices = 0;
        float[] allMin = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] allMax = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (JsonValue group : groups) {
            String material = group.getString("material");
            String meshId = group.getString("meshId");
            assertEquals("field-beacon__" + material, meshId);
            float[] vertices = group.get("vertices").asFloatArray();
            assertEquals(group.getInt("vertexCount") * 8, vertices.length);
            assertEquals(group.getInt("triangleCount") * 24, vertices.length);
            assertNotNull(mesh.group(material));
            assertEquals(mesh.group(material).triangleCount(), group.getInt("triangleCount"));
            totalVertices += vertices.length / 8;
            totalVertices += 0;
            for (int i = 0; i < vertices.length; i += 8) {
                for (int a = 0; a < 3; a++) {
                    allMin[a] = Math.min(allMin[a], vertices[i + a]);
                    allMax[a] = Math.max(allMax[a], vertices[i + a]);
                }
            }
        }
        assertEquals(mesh.vertexCount(), totalVertices);
        // MeshData.of requires a multiple of 8 floats; every group array satisfies that contract.
        for (JsonValue group : groups) assertEquals(0, group.get("vertices").asFloatArray().length % 8);
        assertArrayEqualsApprox(mesh.boundsMin(), allMin, 1e-4f);
        assertArrayEqualsApprox(mesh.boundsMax(), allMax, 1e-4f);
        assertArrayEqualsApprox(mesh.boundsMin(), root.get("bounds").get("min").asFloatArray(), 1e-4f);
        assertArrayEqualsApprox(mesh.boundsMax(), root.get("bounds").get("max").asFloatArray(), 1e-4f);
    }

    @Test
    void jbSceneUsesOnlyBuiltInJavaBlocksPrimitivesAndQuaternionRotations() {
        JbSceneExporter.SceneExport starter = JbSceneExporter.export(StarterRecipes.starter("Field Beacon"), "field-beacon");
        assertEquals(10, starter.includedParts());
        assertEquals(3, starter.skippedParts());
        JsonValue root = new JsonReader().parse(starter.json());
        assertEquals("javablocks-scene", root.getString("format"));
        assertEquals(1, root.getInt("version"));
        assertEquals("Node", root.getString("type"));
        assertEquals("Field Beacon", root.getString("name"));
        assertEquals("INHERIT", root.getString("processMode"));
        assertEquals(4, root.get("rotation").size);
        assertEquals(3, root.get("position").size);
        assertEquals(3, root.get("scale").size);
        assertEquals("field-beacon", root.get("properties").getString("modelCreatorSlug"));
        assertEquals(10, root.get("children").size);
        List<String> allowed = List.of("cube", "sphere", "cylinder", "cone", "plane");
        for (JsonValue child : root.get("children")) {
            assertEquals("Node", child.getString("type"));
            assertTrue(allowed.contains(child.get("properties").getString("mesh")), child.get("properties").getString("mesh"));
            assertNotNull(child.get("properties").getString("material"));
            JsonValue rot = child.get("rotation");
            float len = (float) Math.sqrt(Math.pow(rot.getFloat(0), 2) + Math.pow(rot.getFloat(1), 2)
                    + Math.pow(rot.getFloat(2), 2) + Math.pow(rot.getFloat(3), 2));
            assertEquals(1f, len, 1e-3f);
        }
        // The scene includes the native primitives and omits torus-only parts.
        List<String> meshes = new ArrayList<>();
        for (JsonValue child : root.get("children")) meshes.add(child.get("properties").getString("mesh"));
        assertTrue(meshes.contains("cube"));
        assertTrue(meshes.contains("sphere"));
        assertTrue(meshes.contains("cylinder"));
        assertTrue(meshes.contains("cone"));

        JbSceneExporter.SceneExport showcase = JbSceneExporter.export(StarterRecipes.showcase("Showcase"), "showcase");
        assertEquals(5, showcase.includedParts());
        assertEquals(4, showcase.skippedParts());
        JsonValue sroot = new JsonReader().parse(showcase.json());
        List<String> smeshes = new ArrayList<>();
        for (JsonValue child : sroot.get("children")) smeshes.add(child.get("properties").getString("mesh"));
        assertTrue(smeshes.containsAll(List.of("plane", "cube", "sphere", "cylinder", "cone")));
    }

    @Test
    void quaternionMatchesRotationDirection() {
        float[] q = Quaternions.fromEulerDegreesXYZ(0f, 90f, 0f);
        // Rotate +X by 90 degrees around Y -> -Z: q * (1,0,0) * q^-1
        float x = 1, y = 0, z = 0;
        float qx = q[0], qy = q[1], qz = q[2], qw = q[3];
        // v' = v + 2*cross(q.xyz, cross(q.xyz, v) + qw*v)
        float cx = qy * z - qz * y + qw * x;
        float cy = qz * x - qx * z + qw * y;
        float cz = qx * y - qy * x + qw * z;
        float rx = x + 2 * (qy * cz - qz * cy);
        float ry = y + 2 * (qz * cx - qx * cz);
        float rz = z + 2 * (qx * cy - qy * cx);
        assertEquals(0f, rx, 1e-4f);
        assertEquals(0f, ry, 1e-4f);
        assertEquals(-1f, rz, 1e-4f);
        float[] identity = Quaternions.fromEulerDegreesXYZ(0f, 0f, 0f);
        assertArrayEqualsApprox(new float[]{0, 0, 0, 1}, identity, 1e-6f);
    }

    @Test
    void exportWritesCompleteBundleDeterministically(@TempDir Path tempDir) throws Exception {
        ModelRecipe recipe = StarterRecipes.showcase("Showcase Model");
        ExportResult first = exporter.export(recipe, tempDir.resolve("out"), "showcase-model");
        assertEquals("showcase-model", first.baseName());
        assertEquals(5, first.sceneIncludedParts());
        assertEquals(4, first.sceneSkippedParts());
        for (Path file : List.of(first.objFile(), first.mtlFile(), first.jbmodelFile(), first.sceneFile())) {
            assertTrue(Files.isRegularFile(file));
            assertTrue(Files.size(file) > 50, file.toString());
        }
        assertEquals("showcase-model.obj", first.objFile().getFileName().toString());
        assertEquals("showcase-model.jbmodel.json", first.jbmodelFile().getFileName().toString());
        assertEquals("showcase-model.jbs", first.sceneFile().getFileName().toString());
        String objBefore = Files.readString(first.objFile());
        String modelBefore = Files.readString(first.jbmodelFile());

        ExportResult second = exporter.export(recipe, tempDir.resolve("out2"), "showcase-model");
        assertEquals(objBefore, Files.readString(second.objFile()));
        assertEquals(modelBefore, Files.readString(second.jbmodelFile()));
        assertEquals(Files.readString(first.sceneFile()), Files.readString(second.sceneFile()));

        assertThrows(IllegalArgumentException.class, () -> exporter.export(recipe, tempDir, "Bad Name"));
        assertThrows(IllegalArgumentException.class, () -> exporter.export(recipe, tempDir, "../escape"));
        assertThrows(IllegalArgumentException.class, () -> JavaBlocksExporter.validateBaseName(""));
    }

    @Test
    void largeMeshExportBuildsJsonLinearly(@TempDir Path tempDir) throws Exception {
        com.javablocks.modelcreator.format.ModelRecipe base = StarterRecipes.showcase("Large Showcase");
        List<com.javablocks.modelcreator.format.Part> many = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            for (com.javablocks.modelcreator.format.Part part : base.parts()) {
                many.add(new com.javablocks.modelcreator.format.Part(part.name() + "_" + i, part.shape(), part.position(),
                        part.rotation(), part.scale(), part.material(), part.smooth()));
            }
        }
        ModelRecipe large = new ModelRecipe("Large Showcase", base.description(), base.materials(), many);
        // Regression guard: JsonValue.addChild is O(n) per call, so naive per-float appends become quadratic.
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(10), () -> {
            ExportResult result = exporter.export(large, tempDir, "large-showcase");
            assertTrue(result.mesh().triangleCount() > 10_000);
            assertTrue(Files.size(result.jbmodelFile()) > 1_000_000);
        });
    }

    private static void parseFinite(String[] parts, int from, int count) {
        for (int i = 0; i < count; i++) {
            float value = Float.parseFloat(parts[from + i]);
            assertTrue(Float.isFinite(value));
        }
    }

    private static void assertArrayEqualsApprox(float[] expected, float[] actual, float eps) {
        assertEquals(expected.length, actual.length);
        for (int i = 0; i < expected.length; i++) assertEquals(expected[i], actual[i], eps, "index " + i);
    }
}
