package com.javablocks.modelcreator.mesh;

/** Triangles belonging to one material, stored as interleaved position/normal/uv vertices. */
public final class MeshGroup {
    private final String material;
    private final float[] vertices;

    MeshGroup(String material, float[] vertices) {
        if (material == null || material.isBlank()) throw new IllegalArgumentException("material required");
        if (vertices == null || vertices.length % (FloatBuf.FLOATS_PER_VERTEX * 3) != 0) {
            throw new IllegalArgumentException("vertices must be whole triangles of 8 floats per vertex");
        }
        this.material = material;
        this.vertices = vertices.clone();
    }

    public String material() {
        return material;
    }

    /** Interleaved position(3), normal(3), uv(2) triangle vertices. */
    public float[] vertices() {
        return vertices.clone();
    }

    /** Direct view for trusted internal consumers (renderer/exporter). Callers must not mutate. */
    public float[] verticesUnsafe() {
        return vertices;
    }

    public int vertexCount() {
        return vertices.length / FloatBuf.FLOATS_PER_VERTEX;
    }

    public int triangleCount() {
        return vertexCount() / 3;
    }
}
