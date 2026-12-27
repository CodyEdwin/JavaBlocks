package com.javablocks.core.ai;

import java.util.Arrays;

/** 2D navigation grid used by A* pathfinding and AI steering. Coordinates are cell indices. */
public final class NavigationGrid {
    private final int width;
    private final int height;
    private final boolean[] blocked;

    public NavigationGrid(int width, int height) {
        if (width < 1 || height < 1) throw new IllegalArgumentException("grid dimensions must be >= 1");
        this.width = width;
        this.height = height;
        this.blocked = new boolean[width * height];
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean inBounds(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height;
    }

    public boolean isBlocked(int x, int y) {
        return !inBounds(x, y) || blocked[y * width + x];
    }

    public void setBlocked(int x, int y, boolean value) {
        if (!inBounds(x, y)) throw new IllegalArgumentException("cell out of bounds: " + x + "," + y);
        blocked[y * width + x] = value;
    }

    public void setBlockedRect(int x, int y, int rectWidth, int rectHeight) {
        for (int yy = y; yy < y + rectHeight; yy++) {
            for (int xx = x; xx < x + rectWidth; xx++) {
                if (inBounds(xx, yy)) blocked[yy * width + xx] = true;
            }
        }
    }

    public void clear() {
        Arrays.fill(blocked, false);
    }
}
