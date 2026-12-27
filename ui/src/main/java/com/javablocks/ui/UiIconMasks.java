package com.javablocks.ui;

import java.util.Arrays;
import java.util.List;

/**
 * Pure-Java rasterizer for the JavaBlocks icon set, evaluated on a 24x24 design grid and sub-sampled
 * for smooth edges. Kept GL-free so icons can be unit tested without a graphics context.
 */
public final class UiIconMasks {
    private static final float GRID = 24f;
    private static final int SUBSAMPLES = 3;

    @FunctionalInterface
    private interface Shape {
        boolean contains(float x, float y);
    }

    private UiIconMasks() {
    }

    public static List<String> names() {
        return List.of("cube", "sphere", "folder", "layers", "play", "pause", "stop", "plus", "trash", "save",
                "undo", "redo", "sparkles", "terminal", "controller", "search", "settings", "eye", "chevronDown",
                "chevronRight", "close", "check", "warning", "info", "refresh", "scene", "code", "camera", "light", "dot",
                "sun", "moon", "loader");
    }

    /** Returns a square alpha mask (0..255, row-major from top-left) for the named icon. */
    public static byte[] rasterize(String name, int size) {
        if (size < 4) throw new IllegalArgumentException("icon size must be >= 4");
        Shape shape = shape(name);
        byte[] alpha = new byte[size * size];
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int hits = 0;
                for (int sy = 0; sy < SUBSAMPLES; sy++) {
                    for (int sx = 0; sx < SUBSAMPLES; sx++) {
                        float gx = ((px + (sx + 0.5f) / SUBSAMPLES) / size) * GRID;
                        float gy = ((py + (sy + 0.5f) / SUBSAMPLES) / size) * GRID;
                        if (shape.contains(gx, gy)) hits++;
                    }
                }
                alpha[py * size + px] = (byte) Math.round(255f * hits / (SUBSAMPLES * SUBSAMPLES));
            }
        }
        return alpha;
    }

    public static int coverage(byte[] alpha, int size) {
        if (alpha == null || alpha.length != size * size) throw new IllegalArgumentException("mask size mismatch");
        int sum = 0;
        for (byte a : alpha) sum += a & 0xff;
        return sum;
    }

    // ---- Shape combinators ---------------------------------------------------------------------

    private static Shape union(Shape... shapes) {
        return (x, y) -> {
            for (Shape s : shapes) if (s.contains(x, y)) return true;
            return false;
        };
    }

    private static Shape cut(Shape base, Shape... cuts) {
        return (x, y) -> {
            if (!base.contains(x, y)) return false;
            for (Shape c : cuts) if (c.contains(x, y)) return false;
            return true;
        };
    }

    private static Shape overlay(Shape base, Shape... extras) {
        Shape result = base;
        for (Shape extra : extras) {
            Shape previous = result;
            result = (x, y) -> previous.contains(x, y) || extra.contains(x, y);
        }
        return result;
    }

    private static Shape rect(float x0, float y0, float x1, float y1) {
        return (x, y) -> x >= x0 && x <= x1 && y >= y0 && y <= y1;
    }

    private static Shape circle(float cx, float cy, float r) {
        float r2 = r * r;
        return (x, y) -> {
            float dx = x - cx, dy = y - cy;
            return dx * dx + dy * dy <= r2;
        };
    }

    private static Shape ring(float cx, float cy, float outer, float thickness) {
        float inner = outer - thickness;
        float o2 = outer * outer, i2 = inner * inner;
        return (x, y) -> {
            float dx = x - cx, dy = y - cy;
            float d = dx * dx + dy * dy;
            return d <= o2 && d >= i2;
        };
    }

    private static Shape arc(float cx, float cy, float radius, float thickness, float startDeg, float endDeg) {
        float inner = radius - thickness, outer = radius + thickness;
        float o2 = outer * outer, i2 = inner * inner;
        return (x, y) -> {
            float dx = x - cx, dy = y - cy;
            float d = dx * dx + dy * dy;
            if (d > o2 || d < i2) return false;
            float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
            if (angle < 0) angle += 360f;
            float s = (startDeg % 360f + 360f) % 360f;
            float e = (endDeg % 360f + 360f) % 360f;
            return s <= e ? angle >= s && angle <= e : angle >= s || angle <= e;
        };
    }

    private static Shape line(float x0, float y0, float x1, float y1, float thickness) {
        float dx = x1 - x0, dy = y1 - y0;
        float len2 = dx * dx + dy * dy;
        float half = thickness * 0.5f;
        float h2 = half * half;
        return (x, y) -> {
            float t = len2 <= 1.0e-6f ? 0f : ((x - x0) * dx + (y - y0) * dy) / len2;
            t = Math.max(0f, Math.min(1f, t));
            float px = x0 + dx * t, py = y0 + dy * t;
            float ex = x - px, ey = y - py;
            return ex * ex + ey * ey <= h2;
        };
    }

    private static Shape ray(float cx, float cy, float r0, float r1, float degrees, float thickness) {
        double a = Math.toRadians(degrees);
        float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
        return line(cx + dx * r0, cy + dy * r0, cx + dx * r1, cy + dy * r1, thickness);
    }

    private static Shape roundRect(float x0, float y0, float x1, float y1, float radius) {
        float cx = (x0 + x1) * 0.5f, cy = (y0 + y1) * 0.5f;
        float hx = (x1 - x0) * 0.5f - radius, hy = (y1 - y0) * 0.5f - radius;
        return (x, y) -> {
            float qx = Math.abs(x - cx) - hx;
            float qy = Math.abs(y - cy) - hy;
            float ax = Math.max(qx, 0f), ay = Math.max(qy, 0f);
            return ax * ax + ay * ay <= radius * radius && x >= x0 && x <= x1 && y >= y0 && y <= y1;
        };
    }

    private static Shape roundRectStroke(float x0, float y0, float x1, float y1, float radius, float thickness) {
        Shape outer = roundRect(x0, y0, x1, y1, radius);
        float t = thickness * 0.55f;
        Shape inner = roundRect(x0 + thickness, y0 + thickness, x1 - thickness, y1 - thickness, Math.max(0.5f, radius - t));
        return cut(outer, inner);
    }

    private static Shape triangle(float ax, float ay, float bx, float by, float cx, float cy) {
        float d1 = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        float sign = d1 >= 0 ? 1f : -1f;
        return (x, y) -> {
            float e1 = ((bx - ax) * (y - ay) - (by - ay) * (x - ax)) * sign;
            float e2 = ((cx - bx) * (y - by) - (cy - by) * (x - bx)) * sign;
            float e3 = ((ax - cx) * (y - cy) - (ay - cy) * (x - cx)) * sign;
            return e1 >= 0 && e2 >= 0 && e3 >= 0;
        };
    }

    private static Shape ellipseRing(float cx, float cy, float rx, float ry, float thickness) {
        float orx = rx + thickness * 0.5f, ory = ry + thickness * 0.5f;
        float irx = Math.max(0.2f, rx - thickness * 0.5f), iry = Math.max(0.2f, ry - thickness * 0.5f);
        return (x, y) -> {
            float dx = x - cx, dy = y - cy;
            boolean outer = (dx * dx) / (orx * orx) + (dy * dy) / (ory * ory) <= 1f;
            boolean inner = (dx * dx) / (irx * irx) + (dy * dy) / (iry * iry) < 1f;
            return outer && !inner;
        };
    }

    private static Shape diamond(float cx, float cy, float rx, float ry) {
        return (x, y) -> Math.abs(x - cx) / rx + Math.abs(y - cy) / ry <= 1f;
    }

    private static Shape star4(float cx, float cy, float r, float thickness) {
        return union(
                diamond(cx, cy, r, thickness),
                diamond(cx, cy, thickness, r));
    }

    private static Shape shape(String name) {
        switch (name) {
            case "cube": {
                float t = 1.7f;
                return union(
                        line(12, 3, 20, 7.5f, t), line(20, 7.5f, 20, 16.5f, t), line(20, 16.5f, 12, 21, t),
                        line(12, 21, 4, 16.5f, t), line(4, 16.5f, 4, 7.5f, t), line(4, 7.5f, 12, 3, t),
                        line(12, 3, 12, 12, t), line(12, 12, 20, 7.5f, t), line(12, 12, 4, 7.5f, t), line(12, 12, 12, 21, t));
            }
            case "sphere":
                return union(ring(12, 12, 8.6f, 1.8f), ellipseRing(12, 12, 3.6f, 8.6f, 1.6f), line(3.6f, 12, 20.4f, 12, 1.5f));
            case "folder": {
                Shape body = roundRect(2.8f, 7.2f, 21.2f, 19.2f, 2.4f);
                Shape tab = roundRect(3.2f, 4.8f, 10.8f, 9.5f, 2f);
                Shape cutout = roundRect(5.2f, 10f, 18.8f, 17.2f, 1.2f);
                return overlay(cut(union(body, tab), cutout), line(6f, 11.5f, 18f, 11.5f, 1.5f));
            }
            case "layers":
                return union(
                        line(12, 3.5f, 21, 8, 1.8f), line(21, 8, 12, 12.5f, 1.8f), line(12, 12.5f, 3, 8, 1.8f), line(3, 8, 12, 3.5f, 1.8f),
                        line(4, 12.4f, 12, 16.5f, 1.8f), line(12, 16.5f, 20, 12.4f, 1.8f),
                        line(4, 16.8f, 12, 21f, 1.8f), line(12, 21f, 20, 16.8f, 1.8f));
            case "play":
                return triangle(7.5f, 4.2f, 20.2f, 12f, 7.5f, 19.8f);
            case "pause":
                return union(roundRect(6f, 4.5f, 10.2f, 19.5f, 1.8f), roundRect(13.8f, 4.5f, 18f, 19.5f, 1.8f));
            case "stop":
                return roundRect(5f, 5f, 19f, 19f, 2.6f);
            case "plus":
                return union(roundRect(10.4f, 4f, 13.6f, 20f, 1.4f), roundRect(4f, 10.4f, 20f, 13.6f, 1.4f));
            case "trash":
                return union(
                        roundRect(5.5f, 6.5f, 18.5f, 20.5f, 2.2f), roundRect(4f, 3.4f, 20f, 5.8f, 1.2f),
                        roundRect(9.2f, 2f, 14.8f, 3.8f, 0.9f),
                        cut(roundRect(8.4f, 9f, 15.6f, 19f, 1.4f), roundRect(10.2f, 10.8f, 13.8f, 17.2f, 0.8f)),
                        line(8.4f, 9f, 8.4f, 19f, 1.4f), line(15.6f, 9f, 15.6f, 19f, 1.4f));
            case "save": {
                Shape outer = union(roundRect(3.2f, 3.2f, 20.8f, 20.8f, 2.2f), triangle(16.4f, 3.2f, 20.8f, 7.6f, 20.8f, 3.2f));
                Shape body = cut(outer, roundRect(6.5f, 13f, 17.5f, 18.6f, 1f), roundRect(7.4f, 5f, 15.6f, 9.2f, 0.8f));
                body = overlay(body, roundRectStroke(6.2f, 12.8f, 17.8f, 19f, 1.4f, 1.5f), roundRectStroke(7.2f, 4.8f, 15.8f, 9.6f, 1f, 1.5f));
                return body;
            }
            case "undo":
                return union(arc(12.5f, 13.5f, 6.6f, 1.8f, 185f, 390f), line(12.5f, 8.6f, 12.5f, 5.6f, 1.8f),
                        triangle(3.8f, 8.6f, 9f, 4.6f, 9f, 12.6f));
            case "redo":
                return union(arc(11.5f, 13.5f, 6.6f, 1.8f, 150f, 355f), line(11.5f, 8.6f, 11.5f, 5.6f, 1.8f),
                        triangle(20.2f, 8.6f, 15f, 4.6f, 15f, 12.6f));
            case "sparkles":
                return union(star4(11f, 12f, 8.2f, 2.1f), star4(19f, 5f, 3.4f, 1.1f), star4(19.2f, 18.2f, 3f, 1f));
            case "terminal":
                return union(roundRectStroke(2.6f, 4f, 21.4f, 20f, 2.8f, 1.8f),
                        line(6.5f, 8.2f, 10.2f, 12f, 1.8f), line(10.2f, 12f, 6.5f, 15.8f, 1.8f), line(12.5f, 16f, 17.5f, 16f, 1.8f));
            case "controller": {
                Shape body = roundRect(2.6f, 7f, 21.4f, 17.6f, 4.6f);
                Shape gripCut = union(circle(5.3f, 21.5f, 4.4f), circle(18.7f, 21.5f, 4.4f));
                Shape shape = cut(body, gripCut);
                shape = overlay(shape,
                        roundRect(6.2f, 10.8f, 8f, 14.8f, 0.6f), roundRect(5.1f, 12f, 9.1f, 13.8f, 0.6f),
                        circle(16.4f, 11.6f, 1.15f), circle(18.4f, 13.6f, 1.15f), circle(14.4f, 13.6f, 1.15f), circle(16.4f, 15.6f, 1.15f),
                        roundRect(10.3f, 11.4f, 12.3f, 13.4f, 0.8f));
                return shape;
            }
            case "search":
                return union(ring(10.4f, 10.4f, 6.6f, 1.9f), line(15.4f, 15.4f, 20.6f, 20.6f, 2.2f));
            case "settings":
                return union(ring(12, 12, 4.2f, 1.8f), ring(12, 12, 8.8f, 1.7f),
                        line(12, 2.2f, 12, 4.2f, 2.2f), line(12, 19.8f, 12, 21.8f, 2.2f),
                        line(2.2f, 12, 4.2f, 12, 2.2f), line(19.8f, 12, 21.8f, 12, 2.2f),
                        line(5.1f, 5.1f, 6.5f, 6.5f, 2.2f), line(17.5f, 17.5f, 18.9f, 18.9f, 2.2f),
                        line(18.9f, 5.1f, 17.5f, 6.5f, 2.2f), line(6.5f, 17.5f, 5.1f, 18.9f, 2.2f));
            case "eye":
                return union(ellipseRing(12, 12, 9.2f, 5.4f, 1.8f), circle(12, 12, 2.6f));
            case "chevronDown":
                return union(line(5.5f, 8.8f, 12f, 15.4f, 2.2f), line(12f, 15.4f, 18.5f, 8.8f, 2.2f));
            case "chevronRight":
                return union(line(8.8f, 5.5f, 15.4f, 12f, 2.2f), line(15.4f, 12f, 8.8f, 18.5f, 2.2f));
            case "close":
                return union(line(5.2f, 5.2f, 18.8f, 18.8f, 2.2f), line(18.8f, 5.2f, 5.2f, 18.8f, 2.2f));
            case "check":
                return union(line(4.6f, 12.6f, 9.8f, 17.6f, 2.4f), line(9.8f, 17.6f, 19.6f, 6.6f, 2.4f));
            case "warning":
                return union(roundRectStroke(3.2f, 17.8f, 20.8f, 20.8f, 1.2f, 1.5f),
                        line(6.2f, 18.2f, 12f, 5.4f, 2f), line(12f, 5.4f, 17.8f, 18.2f, 2f),
                        line(12f, 9.2f, 12f, 13.8f, 2.1f), circle(12f, 16.6f, 1.25f));
            case "info":
                return union(ring(12, 12, 8.8f, 1.8f), circle(12, 7.6f, 1.35f), roundRect(10.9f, 10.2f, 13.1f, 17.4f, 0.9f));
            case "refresh":
                return union(arc(12, 12, 7.2f, 1.8f, 35f, 320f), triangle(18.8f, 4.6f, 20.6f, 10.8f, 14.6f, 8.6f));
            case "scene":
                return union(roundRectStroke(3.2f, 4.2f, 14.6f, 15.6f, 2.2f, 1.8f), roundRectStroke(9.4f, 8.4f, 20.8f, 19.8f, 2.2f, 1.8f));
            case "code":
                return union(line(8.4f, 7f, 3.4f, 12f, 2.1f), line(3.4f, 12f, 8.4f, 17f, 2.1f),
                        line(15.6f, 7f, 20.6f, 12f, 2.1f), line(20.6f, 12f, 15.6f, 17f, 2.1f),
                        line(13.6f, 5.2f, 10.4f, 18.8f, 1.8f));
            case "camera":
                return union(roundRectStroke(2.8f, 7f, 21.2f, 19.4f, 2.8f, 1.8f), roundRect(8f, 4.6f, 16f, 7.2f, 1.4f),
                        ring(12, 13.2f, 3.9f, 1.8f), circle(17.6f, 9.8f, 1.05f));
            case "light": {
                Shape bulb = cut(circle(12, 9.6f, 5.2f), roundRect(8.2f, 11.5f, 15.8f, 16f, 1f));
                return union(ring(12, 9.6f, 5.2f, 1.8f), roundRect(9.2f, 15.2f, 14.8f, 17.2f, 0.9f),
                        roundRect(10f, 18.6f, 14f, 20.2f, 0.8f), line(12, 1.8f, 12, 3.2f, 1.5f),
                        line(3f, 9.6f, 4.4f, 9.6f, 1.5f), line(19.6f, 9.6f, 21f, 9.6f, 1.5f));
            }
            case "dot":
                return circle(12, 12, 4.2f);
            case "sun": {
                Shape sun = ring(12, 12, 4.4f, 2.0f);
                for (int i = 0; i < 8; i++) {
                    Shape ray = ray(12, 12, 7.0f, 9.4f, i * 45f, 1.9f);
                    Shape previous = sun;
                    sun = (x, y) -> previous.contains(x, y) || ray.contains(x, y);
                }
                return sun;
            }
            case "moon":
                return cut(circle(11.6f, 12, 8.6f), circle(16.2f, 8.2f, 7.3f));
            case "loader":
                return arc(12, 12, 7.4f, 1.9f, 40f, 312f);
            default:
                throw new IllegalArgumentException("Unknown icon: " + name);
        }
    }

    /** Returns an ASCII preview useful in tests/debug output ('#' for opaque, '.' for transparent). */
    public static String preview(String name, int size) {
        byte[] alpha = rasterize(name, size);
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) sb.append((alpha[y * size + x] & 0xff) >= 128 ? '#' : '.');
            if (y < size - 1) sb.append('\n');
        }
        return sb.toString();
    }
}
