package com.javablocks.core.render;

import com.badlogic.gdx.utils.ObjectMap;

/** Maps mesh or prefab ids to LOD chains. */
public final class LodGroupRegistry {
    private final ObjectMap<String, LodGroup> groups = new ObjectMap<>();

    public LodGroupRegistry register(LodGroup group) {
        groups.put(group.name(), group);
        return this;
    }

    public LodGroup get(String meshId) {
        return groups.get(meshId);
    }

    public boolean contains(String meshId) {
        return groups.containsKey(meshId);
    }

    public int size() {
        return groups.size;
    }
}
