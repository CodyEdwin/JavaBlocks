package com.javablocks.core.render;

import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.node.Node;

/** One culled, LOD-selected draw candidate produced by {@link RenderQueue}. */
public final class RenderItem {
    Node node;
    String meshId;
    String materialId;
    int lodIndex;
    PbrMaterial material;
    final Transform3D worldTransform = new Transform3D();
    final AABB worldBounds = new AABB();
    float distanceSquared;
    boolean transparent;
    boolean castShadows;

    RenderItem() {
    }

    public Node node() {
        return node;
    }

    public String meshId() {
        return meshId;
    }

    public String materialId() {
        return materialId;
    }

    public int lodIndex() {
        return lodIndex;
    }

    public PbrMaterial material() {
        return material;
    }

    public Transform3D worldTransform() {
        return worldTransform;
    }

    public AABB worldBounds() {
        return worldBounds;
    }

    public float distanceSquared() {
        return distanceSquared;
    }

    public boolean transparent() {
        return transparent;
    }

    public boolean castShadows() {
        return castShadows;
    }
}
