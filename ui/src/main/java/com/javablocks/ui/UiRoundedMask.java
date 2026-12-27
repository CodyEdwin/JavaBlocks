package com.javablocks.ui;

/**
 * Pure-Java anti-aliased rounded-rectangle alpha mask used to build stretchable NinePatch
 * backgrounds for panels, buttons, fields, pills and scrollbars without external image assets.
 */
public final class UiRoundedMask {
    private static final int SUBSAMPLES = 3;

    private UiRoundedMask() {
    }

    /**
     * Returns a size x size alpha mask (0..255, row-major) for a fully rounded rectangle.
     * {@code radius} is clamped to half the size.
     */
    public static byte[] rasterize(int size, int radius) {
        if (size < 4) throw new IllegalArgumentException("mask size must be >= 4");
        float r = Math.max(0f, Math.min(size * 0.5f, radius));
        byte[] alpha = new byte[size * size];
        float half = size * 0.5f;
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int hits = 0;
                for (int sy = 0; sy < SUBSAMPLES; sy++) {
                    for (int sx = 0; sx < SUBSAMPLES; sx++) {
                        float x = px + (sx + 0.5f) / SUBSAMPLES - half;
                        float y = py + (sy + 0.5f) / SUBSAMPLES - half;
                        float qx = Math.abs(x) - (half - r);
                        float qy = Math.abs(y) - (half - r);
                        float ax = Math.max(qx, 0f), ay = Math.max(qy, 0f);
                        float outside = (float) Math.sqrt(ax * ax + ay * ay) + Math.min(Math.max(qx, qy), 0f) - r;
                        if (outside <= 0f) hits++;
                    }
                }
                alpha[py * size + px] = (byte) Math.round(255f * hits / (SUBSAMPLES * SUBSAMPLES));
            }
        }
        return alpha;
    }

    /**
     * Returns a size x size alpha mask for a rounded rectangular outline of {@code borderWidth}.
     * The interior is transparent, used for focus rings and outlined buttons.
     */
    public static byte[] rasterizeOutline(int size, int radius, int borderWidth) {
        if (borderWidth < 1) throw new IllegalArgumentException("borderWidth must be >= 1");
        byte[] outer = rasterize(size, radius);
        byte[] inner = rasterize(size - borderWidth * 2, Math.max(0, radius - borderWidth));
        byte[] result = new byte[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int a = outer[y * size + x] & 0xff;
                if (a == 0) continue;
                int ix = x - borderWidth, iy = y - borderWidth;
                int b = (ix >= 0 && iy >= 0 && ix < size - borderWidth * 2 && iy < size - borderWidth * 2)
                        ? inner[iy * (size - borderWidth * 2) + ix] & 0xff : 0;
                result[y * size + x] = (byte) Math.max(0, a - b);
            }
        }
        return result;
    }
}
