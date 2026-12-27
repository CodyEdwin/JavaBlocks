package com.javablocks.modelcreator.javablocks;

/** Euler XYZ degrees (X then Y then Z, matching the mesh builder) to JavaBlocks XYZW quaternion. */
final class Quaternions {
    private Quaternions() {
    }

    static float[] fromEulerDegreesXYZ(float rxDeg, float ryDeg, float rzDeg) {
        double rx = Math.toRadians(rxDeg) * 0.5;
        double ry = Math.toRadians(ryDeg) * 0.5;
        double rz = Math.toRadians(rzDeg) * 0.5;
        double[] qx = {Math.sin(rx), 0, 0, Math.cos(rx)};
        double[] qy = {0, Math.sin(ry), 0, Math.cos(ry)};
        double[] qz = {0, 0, Math.sin(rz), Math.cos(rz)};
        double[] q = multiply(multiply(qz, qy), qx);
        double len = Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
        if (len < 1e-12) return new float[]{0f, 0f, 0f, 1f};
        return new float[]{(float) (q[0] / len), (float) (q[1] / len), (float) (q[2] / len), (float) (q[3] / len)};
    }

    private static double[] multiply(double[] a, double[] b) {
        double ax = a[0], ay = a[1], az = a[2], aw = a[3];
        double bx = b[0], by = b[1], bz = b[2], bw = b[3];
        return new double[]{
                aw * bx + ax * bw + ay * bz - az * by,
                aw * by - ax * bz + ay * bw + az * bx,
                aw * bz + ax * by - ay * bx + az * bw,
                aw * bw - ax * bx - ay * by - az * bz
        };
    }
}
