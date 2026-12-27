package com.javablocks.core.render;

import com.badlogic.gdx.utils.Array;

/** Ordered set of mesh LOD levels and distance-based selector. */
public final class LodGroup {
    private final String name;
    private final Array<LodLevel> levels = new Array<>(true, 4);

    public LodGroup(String name, LodLevel... levels) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("name required");
        if (levels == null || levels.length == 0) throw new IllegalArgumentException("at least one LOD level is required");
        this.name = name;
        for (LodLevel level : levels) this.levels.add(level);
        this.levels.sort((a, b) -> Float.compare(a.maxDistance(), b.maxDistance()));
    }

    public String name() {
        return name;
    }

    public Array<LodLevel> levels() {
        return new Array<>(levels);
    }

    public int levelCount() {
        return levels.size;
    }

    /** Returns the index of the first level whose distance bound covers {@code distance * bias}. */
    public int selectIndex(float distance, float bias) {
        float effective = Math.max(0f, distance) * Math.max(0.01f, bias);
        for (int i = 0; i < levels.size; i++) {
            if (effective <= levels.get(i).maxDistance()) return i;
        }
        return levels.size - 1;
    }

    public LodLevel select(float distance, float bias) {
        return levels.get(selectIndex(distance, bias));
    }
}
