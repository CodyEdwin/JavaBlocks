package com.javablocks.modelcreator.mesh;

import java.util.Arrays;

/** Growable float buffer of interleaved position(3), normal(3), uv(2) vertices. */
final class FloatBuf {
    static final int FLOATS_PER_VERTEX = 8;
    private float[] data;
    private int size;

    FloatBuf() {
        this(256 * FLOATS_PER_VERTEX);
    }

    FloatBuf(int initialFloats) {
        this.data = new float[Math.max(FLOATS_PER_VERTEX, initialFloats)];
    }

    void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len > 1.0e-8f && Float.isFinite(len)) {
            nx /= len;
            ny /= len;
            nz /= len;
        } else {
            nx = 0f;
            ny = 1f;
            nz = 0f;
        }
        ensure(FLOATS_PER_VERTEX);
        data[size++] = x;
        data[size++] = y;
        data[size++] = z;
        data[size++] = nx;
        data[size++] = ny;
        data[size++] = nz;
        data[size++] = u;
        data[size++] = v;
    }

    void append(float[] values) {
        ensure(values.length);
        System.arraycopy(values, 0, data, size, values.length);
        size += values.length;
    }

    int vertexCount() {
        return size / FLOATS_PER_VERTEX;
    }

    float[] toArray() {
        return Arrays.copyOf(data, size);
    }

    private void ensure(int extra) {
        if (size + extra <= data.length) return;
        int next = Math.max(data.length * 2, size + extra);
        data = Arrays.copyOf(data, next);
    }
}
