package com.javablocks.assets;

import com.javablocks.core.procgen.PerlinNoise;

/** Pure-Java procedural texture generator useful for placeholders, terrain splats and editor previews. */
public final class ProceduralTexture {
    public enum Pattern { CHECKER, GRID, BRICKS, NOISE, RADIAL, MARBLE }

    public record GeneratedTexture(String name, int width, int height, int[] argb) {
        public GeneratedTexture {
            argb = argb.clone();
        }

        @Override
        public int[] argb() {
            return argb.clone();
        }

        public byte[] toPng() {
            return PngEncoder.encode(width, height, argb);
        }
    }

    private ProceduralTexture() {
    }

    public static GeneratedTexture generate(String name, int width, int height, Pattern pattern, int colorA, int colorB, long seed) {
        if (width < 1 || height < 1 || width > 4096 || height > 4096) throw new IllegalArgumentException("texture dimensions must be in 1..4096");
        if (pattern == null) throw new IllegalArgumentException("pattern required");
        PerlinNoise noise = new PerlinNoise(seed);
        int[] pixels = new int[width * height];
        int rowHeight = Math.max(1, height / 8);
        int brickWidth = Math.max(2, width / 4);
        int gridStep = Math.max(2, Math.min(width, height) / 8);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                float t;
                switch (pattern) {
                    case CHECKER -> t = (((x * 8) / width) + ((y * 8) / height)) % 2 == 0 ? 0f : 1f;
                    case GRID -> t = (x % gridStep < 1 || y % gridStep < 1) ? 1f : 0f;
                    case BRICKS -> {
                        int row = y / rowHeight;
                        int offset = (row & 1) == 0 ? 0 : brickWidth / 2;
                        boolean mortar = y % rowHeight < Math.max(1, rowHeight / 12)
                                || Math.floorMod(x + offset, brickWidth) < Math.max(1, brickWidth / 16);
                        t = mortar ? 1f : 0f;
                    }
                    case NOISE -> {
                        float fx = (float) x / Math.max(1, width) * 8f + (float) y / Math.max(1, height) * 3f;
                        float fy = (float) y / Math.max(1, height) * 8f - (float) x / Math.max(1, width) * 2f;
                        t = clamp01(0.5f + 0.5f * noise.fbm2D(fx, fy, 5, 2f, 0.5f));
                    }
                    case RADIAL -> {
                        float dx = (x + 0.5f) / width - 0.5f;
                        float dy = (y + 0.5f) / height - 0.5f;
                        t = clamp01((float) Math.sqrt(dx * dx + dy * dy) * 2f);
                    }
                    case MARBLE -> {
                        float fx = (float) x / Math.max(1, width) * 6f;
                        float fy = (float) y / Math.max(1, height) * 6f;
                        float n = noise.fbm2D(fx, fy, 4, 2f, 0.5f);
                        t = clamp01(0.5f + 0.5f * (float) Math.sin((fx + fy) * 2.5f + n * 5f));
                    }
                    default -> t = 0f;
                }
                pixels[y * width + x] = lerpColor(colorA, colorB, t);
            }
        }
        return new GeneratedTexture(name, width, height, pixels);
    }

    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 0xff, ag = (a >> 8) & 0xff, ab = a & 0xff, aa = (a >>> 24) & 0xff;
        int br = (b >> 16) & 0xff, bg = (b >> 8) & 0xff, bb = b & 0xff, ba = (b >>> 24) & 0xff;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        int alpha = Math.round(aa + (ba - aa) * t);
        return (alpha << 24) | (r << 16) | (g << 8) | bl;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
