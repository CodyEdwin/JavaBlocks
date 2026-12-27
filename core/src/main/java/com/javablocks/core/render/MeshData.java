package com.javablocks.core.render;

import com.badlogic.gdx.utils.FloatArray;

/** CPU-side procedurally generated mesh data (position, normal, uv interleaved). */
public final class MeshData {
    public static final int FLOATS_PER_VERTEX = 8;
    public final float[] vertices;
    public final int vertexCount;

    private MeshData(float[] vertices) {
        this.vertices = vertices;
        this.vertexCount = vertices.length / FLOATS_PER_VERTEX;
    }

    /** Wraps externally generated interleaved vertices (position, normal, uv). */
    public static MeshData of(float[] vertices) {
        if (vertices == null || vertices.length % FLOATS_PER_VERTEX != 0) {
            throw new IllegalArgumentException("vertices must be interleaved in groups of " + FLOATS_PER_VERTEX);
        }
        return new MeshData(vertices.clone());
    }

    private static void vertex(FloatArray out, float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1.0e-8f) {
            nx /= len;
            ny /= len;
            nz /= len;
        }
        out.add(x, y, z, nx);
        out.add(ny, nz, u, v);
    }

    private static void quad(FloatArray out, float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz) {
        // a,b,c,d in counter-clockwise order when viewed from outside.
        vertex(out, a[0], a[1], a[2], nx, ny, nz, 0f, 0f);
        vertex(out, b[0], b[1], b[2], nx, ny, nz, 1f, 0f);
        vertex(out, c[0], c[1], c[2], nx, ny, nz, 1f, 1f);
        vertex(out, a[0], a[1], a[2], nx, ny, nz, 0f, 0f);
        vertex(out, c[0], c[1], c[2], nx, ny, nz, 1f, 1f);
        vertex(out, d[0], d[1], d[2], nx, ny, nz, 0f, 1f);
    }

    public static MeshData cube() {
        FloatArray out = new FloatArray(36 * FLOATS_PER_VERTEX);
        float h = 0.5f;
        quad(out, v(h, -h, h), v(h, -h, -h), v(h, h, -h), v(h, h, h), 1, 0, 0);
        quad(out, v(-h, -h, -h), v(-h, -h, h), v(-h, h, h), v(-h, h, -h), -1, 0, 0);
        quad(out, v(-h, h, h), v(h, h, h), v(h, h, -h), v(-h, h, -h), 0, 1, 0);
        quad(out, v(-h, -h, -h), v(h, -h, -h), v(h, -h, h), v(-h, -h, h), 0, -1, 0);
        quad(out, v(-h, -h, h), v(h, -h, h), v(h, h, h), v(-h, h, h), 0, 0, 1);
        quad(out, v(h, -h, -h), v(-h, -h, -h), v(-h, h, -h), v(h, h, -h), 0, 0, -1);
        return new MeshData(out.toArray());
    }

    public static MeshData plane() {
        FloatArray out = new FloatArray(6 * FLOATS_PER_VERTEX);
        quad(out, v(-0.5f, 0, 0.5f), v(0.5f, 0, 0.5f), v(0.5f, 0, -0.5f), v(-0.5f, 0, -0.5f), 0, 1, 0);
        return new MeshData(out.toArray());
    }

    public static MeshData sphere(int stacks, int slices, float radius) {
        if (stacks < 2 || slices < 3) throw new IllegalArgumentException("sphere requires stacks >= 2 and slices >= 3");
        FloatArray out = new FloatArray(stacks * slices * 6 * FLOATS_PER_VERTEX);
        for (int i = 0; i < stacks; i++) {
            float lat0 = (float) (-Math.PI / 2 + Math.PI * i / stacks);
            float lat1 = (float) (-Math.PI / 2 + Math.PI * (i + 1) / stacks);
            for (int j = 0; j < slices; j++) {
                float lon0 = (float) (2 * Math.PI * j / slices);
                float lon1 = (float) (2 * Math.PI * (j + 1) / slices);
                float[] p00 = spherePoint(lat0, lon0, radius);
                float[] p10 = spherePoint(lat1, lon0, radius);
                float[] p01 = spherePoint(lat0, lon1, radius);
                float[] p11 = spherePoint(lat1, lon1, radius);
                float u0 = (float) j / slices, u1 = (float) (j + 1) / slices;
                float v0 = (float) i / stacks, v1 = (float) (i + 1) / stacks;
                vertex(out, p00, u0, v0);
                vertex(out, p10, u0, v1);
                vertex(out, p01, u1, v0);
                vertex(out, p01, u1, v0);
                vertex(out, p10, u0, v1);
                vertex(out, p11, u1, v1);
            }
        }
        return new MeshData(out.toArray());
    }

    private static void vertex(FloatArray out, float[] p, float u, float v) {
        vertex(out, p[0], p[1], p[2], p[0], p[1], p[2], u, v);
    }

    private static float[] spherePoint(float lat, float lon, float radius) {
        float y = (float) Math.sin(lat) * radius;
        float horizontal = (float) Math.cos(lat) * radius;
        return new float[]{horizontal * (float) Math.cos(lon), y, horizontal * (float) Math.sin(lon)};
    }

    public static MeshData cylinder(int segments, float radius, float height) {
        if (segments < 3) throw new IllegalArgumentException("segments must be >= 3");
        FloatArray out = new FloatArray(segments * 12 * FLOATS_PER_VERTEX);
        float half = height * 0.5f;
        for (int j = 0; j < segments; j++) {
            float a0 = (float) (2 * Math.PI * j / segments);
            float a1 = (float) (2 * Math.PI * (j + 1) / segments);
            float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
            float nx0 = (float) Math.cos(a0), nz0 = (float) Math.sin(a0);
            float nx1 = (float) Math.cos(a1), nz1 = (float) Math.sin(a1);
            float u0 = (float) j / segments, u1 = (float) (j + 1) / segments;
            // Side quad: bottom(a0), top(a0), top(a1), bottom(a1)
            vertex(out, x0, -half, z0, nx0, 0, nz0, u0, 0);
            vertex(out, x0, half, z0, nx0, 0, nz0, u0, 1);
            vertex(out, x1, half, z1, nx1, 0, nz1, u1, 1);
            vertex(out, x0, -half, z0, nx0, 0, nz0, u0, 0);
            vertex(out, x1, half, z1, nx1, 0, nz1, u1, 1);
            vertex(out, x1, -half, z1, nx1, 0, nz1, u1, 0);
            // Top cap (+Y)
            vertex(out, 0, half, 0, 0, 1, 0, 0.5f, 0.5f);
            vertex(out, x1, half, z1, 0, 1, 0, u1, 0.5f);
            vertex(out, x0, half, z0, 0, 1, 0, u0, 0.5f);
            // Bottom cap (-Y)
            vertex(out, 0, -half, 0, 0, -1, 0, 0.5f, 0.5f);
            vertex(out, x0, -half, z0, 0, -1, 0, u0, 0.5f);
            vertex(out, x1, -half, z1, 0, -1, 0, u1, 0.5f);
        }
        return new MeshData(out.toArray());
    }

    public static MeshData cone(int segments, float radius, float height) {
        if (segments < 3) throw new IllegalArgumentException("segments must be >= 3");
        FloatArray out = new FloatArray(segments * 6 * FLOATS_PER_VERTEX);
        float half = height * 0.5f;
        float slope = radius / height;
        for (int j = 0; j < segments; j++) {
            float a0 = (float) (2 * Math.PI * j / segments);
            float a1 = (float) (2 * Math.PI * (j + 1) / segments);
            float x0 = (float) Math.cos(a0) * radius, z0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius, z1 = (float) Math.sin(a1) * radius;
            float nx0 = (float) Math.cos(a0), nz0 = (float) Math.sin(a0);
            float nx1 = (float) Math.cos(a1), nz1 = (float) Math.sin(a1);
            float u0 = (float) j / segments, u1 = (float) (j + 1) / segments;
            vertex(out, x0, -half, z0, nx0, slope, nz0, u0, 0);
            vertex(out, 0, half, 0, (nx0 + nx1) * 0.5f, slope, (nz0 + nz1) * 0.5f, (u0 + u1) * 0.5f, 1);
            vertex(out, x1, -half, z1, nx1, slope, nz1, u1, 0);
            // Base cap (-Y)
            vertex(out, 0, -half, 0, 0, -1, 0, 0.5f, 0.5f);
            vertex(out, x0, -half, z0, 0, -1, 0, u0, 0.5f);
            vertex(out, x1, -half, z1, 0, -1, 0, u1, 0.5f);
        }
        return new MeshData(out.toArray());
    }

    private static float[] v(float x, float y, float z) {
        return new float[]{x, y, z};
    }
}
