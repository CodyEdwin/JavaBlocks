package com.javablocks.core.render;

import com.badlogic.gdx.math.Matrix4;
import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Vec3;

/**
 * View frustum extracted from a column-major projection*view matrix (OpenGL clip depth -1..1).
 * Used for CPU culling and broadphase before issuing draw calls.
 */
public final class Frustum {
    private final float[] planes = new float[24]; // six planes: a*x + b*y + c*z + d >= 0 inside

    public Frustum set(Matrix4 viewProjection) {
        float[] m = viewProjection.val;
        // Rows of clip matrix C = P * V (column-major storage: row r column c is m[c*4 + r]).
        setPlane(0, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12]);   // left
        setPlane(1, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12]);   // right
        setPlane(2, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13]);   // bottom
        setPlane(3, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13]);   // top
        setPlane(4, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14]);  // near
        setPlane(5, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14]);  // far
        return this;
    }

    private void setPlane(int index, float a, float b, float c, float d) {
        float length = (float) Math.sqrt(a * a + b * b + c * c);
        if (length < 1.0e-12f) length = 1f;
        int o = index * 4;
        planes[o] = a / length;
        planes[o + 1] = b / length;
        planes[o + 2] = c / length;
        planes[o + 3] = d / length;
    }

    /** Conservative AABB test: false only when the box is fully outside one plane. */
    public boolean intersects(AABB box) {
        for (int p = 0; p < 6; p++) {
            int o = p * 4;
            float a = planes[o];
            float b = planes[o + 1];
            float c = planes[o + 2];
            float d = planes[o + 3];
            // Positive vertex: corner furthest along the plane normal.
            float px = a >= 0f ? box.max.x : box.min.x;
            float py = b >= 0f ? box.max.y : box.min.y;
            float pz = c >= 0f ? box.max.z : box.min.z;
            if (a * px + b * py + c * pz + d < 0f) return false;
        }
        return true;
    }

    public boolean intersectsSphere(Vec3 center, float radius) {
        for (int p = 0; p < 6; p++) {
            int o = p * 4;
            float distance = planes[o] * center.x + planes[o + 1] * center.y + planes[o + 2] * center.z + planes[o + 3];
            if (distance < -radius) return false;
        }
        return true;
    }

    public boolean containsPoint(float x, float y, float z) {
        for (int p = 0; p < 6; p++) {
            int o = p * 4;
            if (planes[o] * x + planes[o + 1] * y + planes[o + 2] * z + planes[o + 3] < 0f) return false;
        }
        return true;
    }

    public float[] planes() {
        return planes;
    }
}
