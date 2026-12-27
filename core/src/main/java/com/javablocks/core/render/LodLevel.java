package com.javablocks.core.render;

/** One mesh level of detail, valid up to {@code maxDistance} from the camera. */
public record LodLevel(String meshId, float maxDistance) {
    public LodLevel {
        if (meshId == null || meshId.isBlank()) throw new IllegalArgumentException("meshId required");
        if (!(maxDistance > 0f) || !Float.isFinite(maxDistance)) throw new IllegalArgumentException("maxDistance must be > 0");
    }
}
