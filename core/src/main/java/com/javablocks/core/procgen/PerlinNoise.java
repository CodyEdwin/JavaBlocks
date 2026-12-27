package com.javablocks.core.procgen;

import java.util.Random;

/** Seeded classic Perlin noise with fractal Brownian motion helpers. */
public final class PerlinNoise {
    private final int[] perm = new int[512];

    public PerlinNoise(long seed) {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) p[i] = i;
        Random random = new Random(seed);
        for (int i = 255; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int tmp = p[i];
            p[i] = p[j];
            p[j] = tmp;
        }
        for (int i = 0; i < 512; i++) perm[i] = p[i & 255];
    }

    /** Returns smooth noise in [-1, 1]. Equal coordinates produce equal values. */
    public float noise2D(float x, float y) {
        int xi = fastFloor(x);
        int yi = fastFloor(y);
        float xf = x - xi;
        float yf = y - yi;
        int xw = xi & 255;
        int yw = yi & 255;
        float u = fade(xf);
        float v = fade(yf);
        int aa = perm[perm[xw] + yw];
        int ab = perm[perm[xw] + yw + 1];
        int ba = perm[perm[xw + 1] + yw];
        int bb = perm[perm[xw + 1] + yw + 1];
        float x1 = lerp(grad(aa, xf, yf), grad(ba, xf - 1f, yf), u);
        float x2 = lerp(grad(ab, xf, yf - 1f), grad(bb, xf - 1f, yf - 1f), u);
        float value = lerp(x1, x2, v) * 1.41421356f;
        return Math.max(-1f, Math.min(1f, value));
    }

    /** Fractal Brownian motion; result is clamped to [-1, 1]. */
    public float fbm2D(float x, float y, int octaves, float lacunarity, float gain) {
        if (octaves < 1) throw new IllegalArgumentException("octaves must be >= 1");
        if (!(lacunarity > 0f)) throw new IllegalArgumentException("lacunarity must be > 0");
        if (!(gain > 0f)) throw new IllegalArgumentException("gain must be > 0");
        float sum = 0f;
        float amplitude = 1f;
        float frequency = 1f;
        float maxAmplitude = 0f;
        for (int i = 0; i < octaves; i++) {
            sum += noise2D(x * frequency + i * 17.13f, y * frequency - i * 9.71f) * amplitude;
            maxAmplitude += amplitude;
            amplitude *= gain;
            frequency *= lacunarity;
        }
        float value = sum / maxAmplitude;
        return Math.max(-1f, Math.min(1f, value));
    }

    private static int fastFloor(float value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }

    private static float fade(float t) {
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static float lerp(float a, float b, float t) {
        return a + t * (b - a);
    }

    private static float grad(int hash, float x, float y) {
        return switch (hash & 7) {
            case 0 -> x + y;
            case 1 -> -x + y;
            case 2 -> x - y;
            case 3 -> -x - y;
            case 4 -> x;
            case 5 -> -x;
            case 6 -> y;
            default -> -y;
        };
    }
}
