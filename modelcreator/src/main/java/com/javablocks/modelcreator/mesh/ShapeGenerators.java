package com.javablocks.modelcreator.mesh;

import java.util.ArrayList;
import java.util.List;

import com.javablocks.modelcreator.format.RecipeValidator;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.Vec2;

/**
 * Procedural triangle-soup generators for every recipe shape. All triangles are emitted with
 * outward-facing counter-clockwise winding and interleaved position/normal/uv vertices.
 */
final class ShapeGenerators {
    private static final double PI = Math.PI;

    private ShapeGenerators() {
    }

    private record V(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        V withNormal(float ax, float ay, float az) {
            float[] n = normalize3(ax, ay, az);
            return new V(x, y, z, n[0], n[1], n[2], u, v);
        }
    }

    static FloatBuf generate(Shape shape, Boolean smoothOverride) {
        FloatBuf out = new FloatBuf();
        switch (shape) {
            case Shape.Box box -> box(out, box);
            case Shape.Plane plane -> plane(out, plane);
            case Shape.Sphere sphere -> sphere(out, sphere, smoothOverride == null || smoothOverride);
            case Shape.Cylinder cylinder -> cylinder(out, cylinder, smoothOverride == null || smoothOverride);
            case Shape.Cone cone -> cylinder(out, 0f, cone.radius(), cone.height(), cone.segments(),
                    smoothOverride == null || smoothOverride);
            case Shape.Torus torus -> torus(out, torus, smoothOverride == null || smoothOverride);
            case Shape.Capsule capsule -> capsule(out, capsule, smoothOverride == null || smoothOverride);
            case Shape.Extrude extrude -> extrude(out, extrude, smoothOverride != null && smoothOverride);
            case Shape.Lathe lathe -> lathe(out, lathe, smoothOverride == null || smoothOverride);
        }
        return out;
    }

    // ---- Box / plane ---------------------------------------------------------------------------

    private static void box(FloatBuf out, Shape.Box box) {
        float hx = box.width() * 0.5f;
        float hy = box.height() * 0.5f;
        float hz = box.depth() * 0.5f;
        quadFlat(out,
                v(hx, -hy, hz, 1, 0, 0, 0, 0), v(hx, -hy, -hz, 1, 0, 0, 1, 0),
                v(hx, hy, -hz, 1, 0, 0, 1, 1), v(hx, hy, hz, 1, 0, 0, 0, 1));
        quadFlat(out,
                v(-hx, -hy, -hz, -1, 0, 0, 0, 0), v(-hx, -hy, hz, -1, 0, 0, 1, 0),
                v(-hx, hy, hz, -1, 0, 0, 1, 1), v(-hx, hy, -hz, -1, 0, 0, 0, 1));
        quadFlat(out,
                v(-hx, hy, hz, 0, 1, 0, 0, 0), v(hx, hy, hz, 0, 1, 0, 1, 0),
                v(hx, hy, -hz, 0, 1, 0, 1, 1), v(-hx, hy, -hz, 0, 1, 0, 0, 1));
        quadFlat(out,
                v(-hx, -hy, -hz, 0, -1, 0, 0, 0), v(hx, -hy, -hz, 0, -1, 0, 1, 0),
                v(hx, -hy, hz, 0, -1, 0, 1, 1), v(-hx, -hy, hz, 0, -1, 0, 0, 1));
        quadFlat(out,
                v(-hx, -hy, hz, 0, 0, 1, 0, 0), v(hx, -hy, hz, 0, 0, 1, 1, 0),
                v(hx, hy, hz, 0, 0, 1, 1, 1), v(-hx, hy, hz, 0, 0, 1, 0, 1));
        quadFlat(out,
                v(hx, -hy, -hz, 0, 0, -1, 0, 0), v(-hx, -hy, -hz, 0, 0, -1, 1, 0),
                v(-hx, hy, -hz, 0, 0, -1, 1, 1), v(hx, hy, -hz, 0, 0, -1, 0, 1));
    }

    private static void plane(FloatBuf out, Shape.Plane plane) {
        float hx = plane.width() * 0.5f;
        float hz = plane.depth() * 0.5f;
        quadFlat(out,
                v(-hx, 0, hz, 0, 1, 0, 0, 0), v(hx, 0, hz, 0, 1, 0, 1, 0),
                v(hx, 0, -hz, 0, 1, 0, 1, 1), v(-hx, 0, -hz, 0, 1, 0, 0, 1));
    }

    // ---- Sphere --------------------------------------------------------------------------------

    private static void sphere(FloatBuf out, Shape.Sphere sphere, boolean smooth) {
        int stacks = sphere.stacks();
        int slices = sphere.slices();
        float r = sphere.radius();
        for (int i = 0; i < stacks; i++) {
            double lat0 = -PI / 2 + PI * i / stacks;
            double lat1 = -PI / 2 + PI * (i + 1) / stacks;
            float v0 = (float) i / stacks;
            float v1 = (float) (i + 1) / stacks;
            for (int j = 0; j < slices; j++) {
                double lon0 = 2 * PI * j / slices;
                double lon1 = 2 * PI * (j + 1) / slices;
                float u0 = (float) j / slices;
                float u1 = (float) (j + 1) / slices;
                V p00 = sphereVertex(lat0, lon0, r, u0, v0);
                V p10 = sphereVertex(lat1, lon0, r, u0, v1);
                V p01 = sphereVertex(lat0, lon1, r, u1, v0);
                V p11 = sphereVertex(lat1, lon1, r, u1, v1);
                triangulate(out, p00, p10, p01, smooth);
                triangulate(out, p01, p10, p11, smooth);
            }
        }
    }

    private static V sphereVertex(double lat, double lon, float r, float u, float v) {
        double cl = Math.cos(lat);
        double x = cl * Math.cos(lon);
        double y = Math.sin(lat);
        double z = cl * Math.sin(lon);
        return v((float) (x * r), (float) (y * r), (float) (z * r), (float) x, (float) y, (float) z, u, v);
    }

    // ---- Cylinder / cone -----------------------------------------------------------------------

    private static void cylinder(FloatBuf out, Shape.Cylinder cylinder, boolean smooth) {
        cylinder(out, cylinder.radiusTop(), cylinder.radiusBottom(), cylinder.height(), cylinder.segments(), smooth);
    }

    private static void cylinder(FloatBuf out, float radiusTop, float radiusBottom, float height, int segments, boolean smooth) {
        float half = height * 0.5f;
        float slopeY = (radiusBottom - radiusTop) / height;
        for (int j = 0; j < segments; j++) {
            double a0 = 2 * PI * j / segments;
            double a1 = 2 * PI * (j + 1) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float[] n0 = normalize3(c0, slopeY, s0);
            float[] n1 = normalize3(c1, slopeY, s1);
            float u0 = (float) j / segments, u1 = (float) (j + 1) / segments;
            V lower0 = v(radiusBottom * c0, -half, radiusBottom * s0, n0[0], n0[1], n0[2], u0, 0);
            V upper0 = v(radiusTop * c0, half, radiusTop * s0, n0[0], n0[1], n0[2], u0, 1);
            V lower1 = v(radiusBottom * c1, -half, radiusBottom * s1, n1[0], n1[1], n1[2], u1, 0);
            V upper1 = v(radiusTop * c1, half, radiusTop * s1, n1[0], n1[1], n1[2], u1, 1);
            triangulate(out, lower0, upper0, upper1, smooth);
            triangulate(out, lower0, upper1, lower1, smooth);
        }
        if (radiusTop > 0f) {
            V center = v(0, half, 0, 0, 1, 0, 0.5f, 0.5f);
            for (int j = 0; j < segments; j++) {
                double a0 = 2 * PI * j / segments;
                double a1 = 2 * PI * (j + 1) / segments;
                V p0 = v(radiusTop * (float) Math.cos(a0), half, radiusTop * (float) Math.sin(a0), 0, 1, 0, 0.5f, 0.5f);
                V p1 = v(radiusTop * (float) Math.cos(a1), half, radiusTop * (float) Math.sin(a1), 0, 1, 0, 0.5f, 0.5f);
                triangulate(out, center, p1, p0, false);
            }
        }
        if (radiusBottom > 0f) {
            V center = v(0, -half, 0, 0, -1, 0, 0.5f, 0.5f);
            for (int j = 0; j < segments; j++) {
                double a0 = 2 * PI * j / segments;
                double a1 = 2 * PI * (j + 1) / segments;
                V p0 = v(radiusBottom * (float) Math.cos(a0), -half, radiusBottom * (float) Math.sin(a0), 0, -1, 0, 0.5f, 0.5f);
                V p1 = v(radiusBottom * (float) Math.cos(a1), -half, radiusBottom * (float) Math.sin(a1), 0, -1, 0, 0.5f, 0.5f);
                triangulate(out, center, p0, p1, false);
            }
        }
    }

    // ---- Torus ---------------------------------------------------------------------------------

    private static void torus(FloatBuf out, Shape.Torus torus, boolean smooth) {
        int major = torus.majorSegments();
        int minor = torus.minorSegments();
        float R = torus.majorRadius();
        float r = torus.minorRadius();
        for (int i = 0; i < major; i++) {
            double u0 = 2 * PI * i / major;
            double u1 = 2 * PI * (i + 1) / major;
            float tu0 = (float) i / major, tu1 = (float) (i + 1) / major;
            for (int j = 0; j < minor; j++) {
                double v0 = 2 * PI * j / minor;
                double v1 = 2 * PI * (j + 1) / minor;
                float tv0 = (float) j / minor, tv1 = (float) (j + 1) / minor;
                V p00 = torusVertex(u0, v0, R, r, tu0, tv0);
                V p10 = torusVertex(u1, v0, R, r, tu1, tv0);
                V p01 = torusVertex(u0, v1, R, r, tu0, tv1);
                V p11 = torusVertex(u1, v1, R, r, tu1, tv1);
                triangulate(out, p00, p01, p10, smooth);
                triangulate(out, p10, p01, p11, smooth);
            }
        }
    }

    private static V torusVertex(double u, double v, float R, float r, float tu, float tv) {
        double cv = Math.cos(v), sv = Math.sin(v);
        double cu = Math.cos(u), su = Math.sin(u);
        float x = (float) ((R + r * cv) * cu);
        float y = (float) (r * sv);
        float z = (float) ((R + r * cv) * su);
        float nx = (float) (cv * cu);
        float ny = (float) sv;
        float nz = (float) (cv * su);
        return v(x, y, z, nx, ny, nz, tu, tv);
    }

    // ---- Capsule -------------------------------------------------------------------------------

    private record Ring(float y, float radius, float normalY, float v) {
    }

    private static void capsule(FloatBuf out, Shape.Capsule capsule, boolean smooth) {
        float r = capsule.radius();
        float half = capsule.height() * 0.5f;
        int hs = Math.max(4, capsule.segments() / 2);
        List<Ring> rings = new ArrayList<>();
        for (int k = 0; k <= hs; k++) {
            double t = -PI / 2 + (PI / 2) * k / hs;
            rings.add(new Ring((float) (-half + r * Math.sin(t)), (float) (r * Math.cos(t)), (float) Math.sin(t), k));
        }
        if (capsule.height() > 1.0e-6f) {
            rings.add(new Ring(half, r, 0f, hs + 1));
        }
        for (int k = 1; k <= hs; k++) {
            double t = (PI / 2) * k / hs;
            rings.add(new Ring((float) (half + r * Math.sin(t)), (float) (r * Math.cos(t)), (float) Math.sin(t), hs + 1 + k));
        }
        int segments = capsule.segments();
        float vDenom = Math.max(1, rings.size() - 1);
        for (int i = 0; i + 1 < rings.size(); i++) {
            Ring lower = rings.get(i);
            Ring upper = rings.get(i + 1);
            if (lower.radius() < 1.0e-9f && upper.radius() < 1.0e-9f) continue;
            float v0 = i / vDenom;
            float v1 = (i + 1) / vDenom;
            for (int j = 0; j < segments; j++) {
                double a0 = 2 * PI * j / segments;
                double a1 = 2 * PI * (j + 1) / segments;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float u0 = (float) j / segments, u1 = (float) (j + 1) / segments;
                float lowerRadN = lower.radius() / r;
                float upperRadN = upper.radius() / r;
                V l0 = v(lower.radius() * c0, lower.y(), lower.radius() * s0, lowerRadN * c0, lower.normalY(), lowerRadN * s0, u0, v0);
                V u0v = v(upper.radius() * c0, upper.y(), upper.radius() * s0, upperRadN * c0, upper.normalY(), upperRadN * s0, u0, v1);
                V l1 = v(lower.radius() * c1, lower.y(), lower.radius() * s1, lowerRadN * c1, lower.normalY(), lowerRadN * s1, u1, v0);
                V u1v = v(upper.radius() * c1, upper.y(), upper.radius() * s1, upperRadN * c1, upper.normalY(), upperRadN * s1, u1, v1);
                triangulate(out, l0, u0v, u1v, smooth);
                triangulate(out, l0, u1v, l1, smooth);
            }
        }
    }

    // ---- Extrude -------------------------------------------------------------------------------

    private static void extrude(FloatBuf out, Shape.Extrude extrude, boolean smoothSides) {
        List<Vec2> poly = RecipeValidator.counterClockwise(extrude.polygon());
        int n = poly.size();
        float half = extrude.depth() * 0.5f;
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (Vec2 p : poly) {
            minX = Math.min(minX, p.x());
            maxX = Math.max(maxX, p.x());
            minY = Math.min(minY, p.y());
            maxY = Math.max(maxY, p.y());
        }
        float spanX = Math.max(maxX - minX, 1.0e-6f);
        float spanY = Math.max(maxY - minY, 1.0e-6f);
        List<int[]> capTriangles = triangulatePolygon(poly);
        for (int[] tri : capTriangles) {
            Vec2 a = poly.get(tri[0]), b = poly.get(tri[1]), c = poly.get(tri[2]);
            V fa = capVertex(a, half, minX, minY, spanX, spanY);
            V fb = capVertex(b, half, minX, minY, spanX, spanY);
            V fc = capVertex(c, half, minX, minY, spanX, spanY);
            triangulate(out, fa, fb, fc, true);
            V ba = capVertex(a, -half, minX, minY, spanX, spanY);
            V bb = capVertex(b, -half, minX, minY, spanX, spanY);
            V bc = capVertex(c, -half, minX, minY, spanX, spanY);
            triangulate(out, ba, bc, bb, true);
        }
        // Per-edge outward normals and optional smooth corner normals.
        float[][] edgeNormals = new float[n][2];
        for (int i = 0; i < n; i++) {
            Vec2 a = poly.get(i), b = poly.get((i + 1) % n);
            float dx = b.x() - a.x(), dy = b.y() - a.y();
            float[] en = normalize3(dy, -dx, 0f);
            edgeNormals[i][0] = en[0];
            edgeNormals[i][1] = en[1];
        }
        float[][] cornerNormals = new float[n][3];
        for (int i = 0; i < n; i++) {
            int prev = (i - 1 + n) % n;
            float nx = edgeNormals[prev][0] + edgeNormals[i][0];
            float ny = edgeNormals[prev][1] + edgeNormals[i][1];
            float[] cn = normalize3(nx, ny, 0f);
            cornerNormals[i][0] = cn[0];
            cornerNormals[i][1] = cn[1];
        }
        float perimeter = 0f;
        for (int i = 0; i < n; i++) {
            Vec2 a = poly.get(i), b = poly.get((i + 1) % n);
            perimeter += (float) Math.hypot(b.x() - a.x(), b.y() - a.y());
        }
        float accum = 0f;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            Vec2 pa = poly.get(i), pb = poly.get(j);
            float edgeLen = (float) Math.hypot(pb.x() - pa.x(), pb.y() - pa.y());
            float u0 = perimeter > 0f ? accum / perimeter : 0f;
            float u1 = perimeter > 0f ? (accum + edgeLen) / perimeter : 1f;
            accum += edgeLen;
            float[] ni = smoothSides ? cornerNormals[i] : new float[]{edgeNormals[i][0], edgeNormals[i][1], 0f};
            float[] nj = smoothSides ? cornerNormals[j] : new float[]{edgeNormals[i][0], edgeNormals[i][1], 0f};
            V frontA = v(pa.x(), pa.y(), half, ni[0], ni[1], 0f, u0, 1f);
            V frontB = v(pb.x(), pb.y(), half, nj[0], nj[1], 0f, u1, 1f);
            V backA = v(pa.x(), pa.y(), -half, ni[0], ni[1], 0f, u0, 0f);
            V backB = v(pb.x(), pb.y(), -half, nj[0], nj[1], 0f, u1, 0f);
            triangulate(out, frontA, backA, backB, !smoothSides);
            triangulate(out, frontA, backB, frontB, !smoothSides);
        }
    }

    private static V capVertex(Vec2 p, float z, float minX, float minY, float spanX, float spanY) {
        return v(p.x(), p.y(), z, 0, 0, Math.signum(z), (p.x() - minX) / spanX, (p.y() - minY) / spanY);
    }

    /** Ear-clipping triangulation of a simple CCW polygon. Returns CCW index triples. */
    static List<int[]> triangulatePolygon(List<Vec2> ccw) {
        int n = ccw.size();
        List<Integer> remaining = new ArrayList<>(n);
        for (int i = 0; i < n; i++) remaining.add(i);
        List<int[]> triangles = new ArrayList<>();
        int guard = n * n + 16;
        while (remaining.size() > 3 && guard-- > 0) {
            boolean clipped = false;
            int m = remaining.size();
            for (int k = 0; k < m; k++) {
                int ia = remaining.get((k - 1 + m) % m);
                int ib = remaining.get(k);
                int ic = remaining.get((k + 1) % m);
                Vec2 a = ccw.get(ia), b = ccw.get(ib), c = ccw.get(ic);
                double cross = cross(a, b, c);
                if (cross <= 1.0e-10) continue;
                boolean contains = false;
                for (int q = 0; q < m; q++) {
                    int iq = remaining.get(q);
                    if (iq == ia || iq == ib || iq == ic) continue;
                    if (pointInTriangle(ccw.get(iq), a, b, c)) {
                        contains = true;
                        break;
                    }
                }
                if (contains) continue;
                triangles.add(new int[]{ia, ib, ic});
                remaining.remove(k);
                clipped = true;
                break;
            }
            if (!clipped) throw new IllegalArgumentException("extrude polygon triangulation failed (self-intersecting or degenerate)");
        }
        if (remaining.size() == 3) {
            int ia = remaining.get(0), ib = remaining.get(1), ic = remaining.get(2);
            if (cross(ccw.get(ia), ccw.get(ib), ccw.get(ic)) > 1.0e-12) {
                triangles.add(new int[]{ia, ib, ic});
            }
        }
        return triangles;
    }

    private static double cross(Vec2 a, Vec2 b, Vec2 c) {
        return ((double) b.x() - a.x()) * ((double) c.y() - a.y()) - ((double) b.y() - a.y()) * ((double) c.x() - a.x());
    }

    private static boolean pointInTriangle(Vec2 p, Vec2 a, Vec2 b, Vec2 c) {
        double d1 = cross(a, b, p);
        double d2 = cross(b, c, p);
        double d3 = cross(c, a, p);
        double eps = 1.0e-10;
        return d1 >= -eps && d2 >= -eps && d3 >= -eps;
    }

    // ---- Lathe ---------------------------------------------------------------------------------

    private static void lathe(FloatBuf out, Shape.Lathe lathe, boolean smooth) {
        List<Vec2> profile = lathe.profile();
        int m = profile.size() - 1;
        int segments = lathe.segments();
        float[] cum = new float[profile.size()];
        for (int i = 1; i < profile.size(); i++) {
            Vec2 a = profile.get(i - 1), b = profile.get(i);
            cum[i] = cum[i - 1] + (float) Math.hypot(b.x() - a.x(), b.y() - a.y());
        }
        float total = cum[cum.length - 1];
        float[][] segNormals = new float[m][2];
        for (int i = 0; i < m; i++) {
            Vec2 a = profile.get(i), b = profile.get(i + 1);
            float dr = b.x() - a.x();
            float dy = b.y() - a.y();
            float len = (float) Math.hypot(dr, dy);
            if (len < 1.0e-9f) {
                segNormals[i] = new float[]{0f, 0f};
            } else {
                segNormals[i] = new float[]{dy / len, -dr / len};
            }
        }
        for (int i = 0; i < m; i++) {
            Vec2 a = profile.get(i), b = profile.get(i + 1);
            float len = (float) Math.hypot(b.x() - a.x(), b.y() - a.y());
            if (len < 1.0e-9f) continue;
            float[] nStart = segNormals[i];
            float[] nEnd = segNormals[i];
            if (smooth) {
                if (i > 0 && dot2(segNormals[i], segNormals[i - 1]) > 0.65f) {
                    nStart = norm2(segNormals[i][0] + segNormals[i - 1][0], segNormals[i][1] + segNormals[i - 1][1]);
                }
                if (i + 1 < m && dot2(segNormals[i], segNormals[i + 1]) > 0.65f) {
                    nEnd = norm2(segNormals[i][0] + segNormals[i + 1][0], segNormals[i][1] + segNormals[i + 1][1]);
                }
            }
            float v0 = total > 0f ? cum[i] / total : 0f;
            float v1 = total > 0f ? cum[i + 1] / total : 1f;
            for (int j = 0; j < segments; j++) {
                double a0 = 2 * PI * j / segments;
                double a1 = 2 * PI * (j + 1) / segments;
                float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
                float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
                float u0 = (float) j / segments, u1 = (float) (j + 1) / segments;
                V l0 = v(a.x() * c0, a.y(), a.x() * s0, nStart[0] * c0, nStart[1], nStart[0] * s0, u0, v0);
                V u0v = v(b.x() * c0, b.y(), b.x() * s0, nEnd[0] * c0, nEnd[1], nEnd[0] * s0, u0, v1);
                V l1 = v(a.x() * c1, a.y(), a.x() * s1, nStart[0] * c1, nStart[1], nStart[0] * s1, u1, v0);
                V u1v = v(b.x() * c1, b.y(), b.x() * s1, nEnd[0] * c1, nEnd[1], nEnd[0] * s1, u1, v1);
                triangulate(out, l0, u0v, u1v, !smooth);
                triangulate(out, l0, u1v, l1, !smooth);
            }
        }
    }

    private static float dot2(float[] a, float[] b) {
        return a[0] * b[0] + a[1] * b[1];
    }

    private static float[] norm2(float x, float y) {
        float len = (float) Math.hypot(x, y);
        if (len < 1.0e-9f) return new float[]{0f, 0f};
        return new float[]{x / len, y / len};
    }

    // ---- Emission helpers ----------------------------------------------------------------------

    private static void quadFlat(FloatBuf out, V a, V b, V c, V d) {
        triangulate(out, a, b, c, true);
        triangulate(out, a, c, d, true);
    }

    private static void triangulate(FloatBuf out, V a, V b, V c, boolean flatNormals) {
        float ux = b.x - a.x, uy = b.y - a.y, uz = b.z - a.z;
        float vx = c.x - a.x, vy = c.y - a.y, vz = c.z - a.z;
        float cx = uy * vz - uz * vy;
        float cy = uz * vx - ux * vz;
        float cz = ux * vy - uy * vx;
        float len2 = cx * cx + cy * cy + cz * cz;
        if (len2 < 1.0e-24f) return;
        if (flatNormals) {
            float[] n = normalize3(cx, cy, cz);
            a = new V(a.x, a.y, a.z, n[0], n[1], n[2], a.u, a.v);
            b = new V(b.x, b.y, b.z, n[0], n[1], n[2], b.u, b.v);
            c = new V(c.x, c.y, c.z, n[0], n[1], n[2], c.u, c.v);
        }
        out.vertex(a.x, a.y, a.z, a.nx, a.ny, a.nz, a.u, a.v);
        out.vertex(b.x, b.y, b.z, b.nx, b.ny, b.nz, b.u, b.v);
        out.vertex(c.x, c.y, c.z, c.nx, c.ny, c.nz, c.u, c.v);
    }

    private static V v(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        float[] n = normalize3(nx, ny, nz);
        return new V(x, y, z, n[0], n[1], n[2], u, v);
    }

    private static float[] normalize3(float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len > 1.0e-9f && Float.isFinite(len)) return new float[]{x / len, y / len, z / len};
        return new float[]{0f, 1f, 0f};
    }
}
