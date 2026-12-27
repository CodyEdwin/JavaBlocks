package com.javablocks.assets;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Deterministic shelf atlas packer. Regions are sorted by descending height then width, packed into
 * shelves with uniform padding, and the final atlas dimensions are rounded up to powers of two.
 */
public final class AtlasPacker {
    public record RegionRequest(String name, int width, int height) {
        public RegionRequest {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("region name required");
            if (width <= 0 || height <= 0) throw new IllegalArgumentException("region dimensions must be > 0");
        }
    }

    public record PackedRegion(String name, int x, int y, int width, int height) {
    }

    public record AtlasLayout(int width, int height, int padding, List<PackedRegion> regions) {
        public AtlasLayout {
            regions = List.copyOf(regions);
        }

        public PackedRegion region(String name) {
            for (PackedRegion region : regions) if (region.name().equals(name)) return region;
            return null;
        }
    }

    private AtlasPacker() {
    }

    public static AtlasLayout pack(List<RegionRequest> requests, int maxWidth, int padding) {
        if (maxWidth < 1) throw new IllegalArgumentException("maxWidth must be > 0");
        if (padding < 0) throw new IllegalArgumentException("padding must be >= 0");
        if (requests == null || requests.isEmpty()) return new AtlasLayout(1, 1, padding, List.of());
        Set<String> names = new HashSet<>();
        List<RegionRequest> sorted = new ArrayList<>(requests.size());
        for (RegionRequest request : requests) {
            if (request == null) throw new IllegalArgumentException("region request must not be null");
            if (!names.add(request.name())) throw new IllegalArgumentException("duplicate region: " + request.name());
            if (request.width() + padding * 2 > maxWidth) {
                throw new IllegalArgumentException("region '" + request.name() + "' is wider than maxWidth with padding");
            }
            sorted.add(request);
        }
        sorted.sort(Comparator.comparingInt(RegionRequest::height).reversed()
                .thenComparing(Comparator.comparingInt(RegionRequest::width).reversed())
                .thenComparing(RegionRequest::name));
        int widest = 0;
        for (RegionRequest request : sorted) widest = Math.max(widest, request.width() + padding * 2);
        int atlasWidth = Math.min(maxWidth, nextPowerOfTwo(widest));
        if (atlasWidth < widest) atlasWidth = maxWidth;
        List<PackedRegion> packed = new ArrayList<>(sorted.size());
        int cursorX = padding;
        int shelfY = padding;
        int shelfHeight = 0;
        for (RegionRequest request : sorted) {
            if (cursorX + request.width() + padding > atlasWidth) {
                shelfY += shelfHeight + padding;
                cursorX = padding;
                shelfHeight = 0;
            }
            packed.add(new PackedRegion(request.name(), cursorX, shelfY, request.width(), request.height()));
            cursorX += request.width() + padding;
            shelfHeight = Math.max(shelfHeight, request.height());
        }
        int usedHeight = shelfY + shelfHeight + padding;
        int atlasHeight = nextPowerOfTwo(usedHeight);
        return new AtlasLayout(atlasWidth, atlasHeight, padding, packed);
    }

    private static int nextPowerOfTwo(int value) {
        if (value <= 1) return 1;
        int result = Integer.highestOneBit(value - 1) << 1;
        if (result <= 0) throw new IllegalArgumentException("atlas dimension overflow: " + value);
        return result;
    }
}
