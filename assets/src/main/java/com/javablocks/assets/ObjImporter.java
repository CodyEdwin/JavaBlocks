package com.javablocks.assets;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Wavefront OBJ importer supporting positions, normals, UVs, negative indices, polygon fan
 * triangulation, objects/groups and {@code usemtl}. Emits triangle vertices interleaved as
 * position(3), normal(3), uv(2).
 */
public final class ObjImporter implements AssetImporter {
    private record VertexKey(int p, int t, int n) {
    }

    @Override
    public String id() {
        return "javablocks.obj";
    }

    @Override
    public Set<String> extensions() {
        return Set.of("obj");
    }

    @Override
    public ImportedAsset importAsset(String resourcePath, byte[] bytes) {
        if (bytes == null) throw new AssetImportException("OBJ data is null");
        String text = new String(bytes, StandardCharsets.UTF_8);
        List<float[]> positions = new ArrayList<>();
        List<float[]> texCoords = new ArrayList<>();
        List<float[]> normals = new ArrayList<>();
        Map<VertexKey, Integer> uniqueKeys = new LinkedHashMap<>();
        List<float[]> uniqueVertices = new ArrayList<>();
        List<Integer> triangleIndices = new ArrayList<>();
        Set<String> materials = new LinkedHashSet<>();
        String currentObject = "";
        int lineNo = 0;
        for (String rawLine : text.split("\n")) {
            lineNo++;
            String line = rawLine.strip();
            if (line.isEmpty() || line.startsWith("#")) continue;
            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash).strip();
            if (line.isEmpty()) continue;
            String[] parts = line.split("\\s+");
            try {
                switch (parts[0]) {
                    case "v" -> positions.add(new float[]{f(parts, 1), f(parts, 2), f(parts, 3)});
                    case "vt" -> texCoords.add(new float[]{f(parts, 1), parts.length > 2 ? f(parts, 2) : 0f});
                    case "vn" -> normals.add(new float[]{f(parts, 1), f(parts, 2), f(parts, 3)});
                    case "o", "g" -> currentObject = parts.length > 1 ? parts[1] : "";
                    case "usemtl" -> {
                        if (parts.length < 2) throw new AssetImportException("usemtl requires a material name");
                        materials.add(parts[1]);
                    }
                    case "f" -> {
                        if (parts.length < 4) throw new AssetImportException("face needs at least 3 vertices");
                        int[] poly = new int[parts.length - 1];
                        for (int i = 1; i < parts.length; i++) {
                            poly[i - 1] = vertexIndex(parts[i], positions, texCoords, normals, uniqueKeys, uniqueVertices);
                        }
                        for (int i = 1; i + 1 < poly.length; i++) {
                            triangleIndices.add(poly[0]);
                            triangleIndices.add(poly[i]);
                            triangleIndices.add(poly[i + 1]);
                        }
                    }
                    default -> {
                        // mtllib, s, l and unknown directives are ignored during geometry import.
                    }
                }
            } catch (AssetImportException e) {
                throw new AssetImportException("OBJ line " + lineNo + ": " + e.getMessage(), e);
            } catch (RuntimeException e) {
                throw new AssetImportException("OBJ line " + lineNo + ": " + e.getMessage(), e);
            }
        }
        if (positions.isEmpty()) throw new AssetImportException("OBJ has no vertices");
        if (triangleIndices.isEmpty()) throw new AssetImportException("OBJ has no faces");
        float[] vertices = new float[triangleIndices.size() * 8];
        float[] min = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY};
        float[] max = {Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        int out = 0;
        for (int i = 0; i < triangleIndices.size(); i++) {
            float[] v = uniqueVertices.get(triangleIndices.get(i));
            System.arraycopy(v, 0, vertices, out, 8);
            for (int axis = 0; axis < 3; axis++) {
                min[axis] = Math.min(min[axis], v[axis]);
                max[axis] = Math.max(max[axis], v[axis]);
            }
            out += 8;
        }
        ImportedMesh mesh = new ImportedMesh(vertices, triangleIndices.size(), triangleIndices.size() / 3,
                materials.isEmpty() ? new String[]{"default"} : materials.toArray(String[]::new), min, max);
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("vertexCount", mesh.vertexCount());
        metadata.put("triangleCount", mesh.triangleCount());
        metadata.put("materialCount", mesh.materialNames().length);
        metadata.put("sourceObject", currentObject);
        return new ImportedAsset("mesh", id(), metadata, mesh);
    }

    private static int vertexIndex(String token, List<float[]> positions, List<float[]> texCoords, List<float[]> normals,
                                   Map<VertexKey, Integer> uniqueKeys, List<float[]> uniqueVertices) {
        String[] fields = token.split("/", -1);
        int p = parseIndex(fields[0], positions.size(), "position");
        int t = fields.length > 1 && !fields[1].isEmpty() ? parseIndex(fields[1], texCoords.size(), "texture") : -1;
        int n = fields.length > 2 && !fields[2].isEmpty() ? parseIndex(fields[2], normals.size(), "normal") : -1;
        VertexKey key = new VertexKey(p, t, n);
        Integer existing = uniqueKeys.get(key);
        if (existing != null) return existing;
        float[] pos = positions.get(p);
        float[] uv = t >= 0 ? texCoords.get(t) : new float[]{0f, 0f};
        float[] norm = n >= 0 ? normals.get(n) : new float[]{0f, 1f, 0f};
        float len = (float) Math.sqrt(norm[0] * norm[0] + norm[1] * norm[1] + norm[2] * norm[2]);
        float nx = len > 1.0e-8f ? norm[0] / len : 0f;
        float ny = len > 1.0e-8f ? norm[1] / len : 1f;
        float nz = len > 1.0e-8f ? norm[2] / len : 0f;
        int index = uniqueVertices.size();
        uniqueVertices.add(new float[]{pos[0], pos[1], pos[2], nx, ny, nz, uv[0], uv[1]});
        uniqueKeys.put(key, index);
        return index;
    }

    private static float f(String[] parts, int index) {
        if (index >= parts.length) throw new AssetImportException("missing numeric component");
        float value = Float.parseFloat(parts[index]);
        if (!Float.isFinite(value)) throw new AssetImportException("non-finite vertex data");
        return value;
    }

    private static int parseIndex(String token, int count, String kind) {
        if (count <= 0) throw new AssetImportException("no " + kind + " data to index");
        int raw = Integer.parseInt(token);
        if (raw == 0) throw new AssetImportException("OBJ indices are 1-based; 0 is invalid");
        int index = raw > 0 ? raw - 1 : count + raw;
        if (index < 0 || index >= count) throw new AssetImportException(kind + " index out of range: " + raw);
        return index;
    }
}
