package com.javablocks.core.render;

import java.util.Comparator;

import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.utils.Array;
import com.javablocks.core.math.AABB;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.math.Vec3;
import com.javablocks.core.node.Node;

/**
 * Allocation-stable scene collector: traverses the node tree, fuses node properties with ECS-backed
 * transforms, applies frustum culling and LOD selection, and sorts draw candidates.
 * Opaque geometry is grouped by material/mesh for state-change reduction; transparent geometry is
 * sorted back-to-front for correct blending.
 */
public final class RenderQueue {
    private static final Comparator<RenderItem> SORT_ORDER = (a, b) -> {
        if (a.transparent != b.transparent) return a.transparent ? 1 : -1;
        if (!a.transparent) {
            int materialOrder = a.materialId.compareTo(b.materialId);
            if (materialOrder != 0) return materialOrder;
            int meshOrder = a.meshId.compareTo(b.meshId);
            if (meshOrder != 0) return meshOrder;
            return Float.compare(a.distanceSquared, b.distanceSquared);
        }
        return Float.compare(b.distanceSquared, a.distanceSquared);
    };

    private final Array<RenderItem> pool = new Array<>(false, 128);
    private final Array<RenderItem> active = new Array<>(false, 128);
    private final Frustum computedFrustum = new Frustum();
    private final Transform3D scratchTransform = new Transform3D();
    private final AABB scratchBounds = new AABB();
    private final Vec3 scratchCorner = new Vec3();
    private final int[] lodSelections = new int[8];

    private int itemCount;
    private MaterialLibrary materials;
    private LodGroupRegistry lodGroups;
    private Frustum frustum;
    private Camera camera;
    private boolean cull;
    private float lodBias = 1f;

    private int traversedNodes;
    private int renderables;
    private int culled;
    private int opaque;
    private int transparent;

    public RenderQueue collect(Camera camera, Node sceneRoot, MaterialLibrary materials,
                               LodGroupRegistry lodGroups, Frustum frustum, boolean cull) {
        if (camera == null) throw new IllegalArgumentException("camera required");
        if (sceneRoot == null) throw new IllegalArgumentException("sceneRoot required");
        if (materials == null) throw new IllegalArgumentException("materials required");
        this.camera = camera;
        this.materials = materials;
        this.lodGroups = lodGroups;
        this.cull = cull;
        this.frustum = frustum != null ? frustum : computedFrustum.set(camera.combined);
        itemCount = 0;
        traversedNodes = 0;
        renderables = 0;
        culled = 0;
        for (int i = 0; i < lodSelections.length; i++) lodSelections[i] = 0;
        active.clear();
        traverse(sceneRoot);
        active.sort(SORT_ORDER);
        opaque = 0;
        transparent = 0;
        for (int i = 0; i < active.size; i++) {
            if (active.get(i).transparent) transparent++;
            else opaque++;
        }
        return this;
    }

    public RenderQueue lodBias(float bias) {
        this.lodBias = Math.max(0.05f, bias);
        return this;
    }

    private void traverse(Node node) {
        traversedNodes++;
        if (!node.isVisible()) return;
        Object meshProperty = node.getProperty("mesh", null);
        if (meshProperty instanceof String baseMesh && !baseMesh.isBlank()) {
            renderables++;
            node.getGlobalTransform(scratchTransform);
            computeWorldBounds(scratchTransform, scratchBounds);
            float dx = scratchBounds.min.x + (scratchBounds.max.x - scratchBounds.min.x) * 0.5f - camera.position.x;
            float dy = scratchBounds.min.y + (scratchBounds.max.y - scratchBounds.min.y) * 0.5f - camera.position.y;
            float dz = scratchBounds.min.z + (scratchBounds.max.z - scratchBounds.min.z) * 0.5f - camera.position.z;
            float distanceSq = dx * dx + dy * dy + dz * dz;
            boolean visible = !cull || frustum.intersects(scratchBounds);
            if (!visible) {
                culled++;
            } else {
                RenderItem item = item(itemCount++);
                item.node = node;
                item.meshId = baseMesh;
                item.materialId = node.getString("material", "default");
                item.material = materials.get(item.materialId);
                item.worldTransform.set(scratchTransform);
                item.worldBounds.set(scratchBounds);
                item.distanceSquared = distanceSq;
                item.castShadows = node.getBoolean("castShadows", true);
                LodGroup group = lodGroups == null ? null : lodGroups.get(baseMesh);
                if (group != null) {
                    float distance = (float) Math.sqrt(distanceSq);
                    int lod = group.selectIndex(distance, lodBias);
                    item.lodIndex = lod;
                    item.meshId = group.levels().get(lod).meshId();
                    if (lod < lodSelections.length) lodSelections[lod]++;
                } else {
                    item.lodIndex = 0;
                }
                item.transparent = node.getBoolean("transparent", false) || item.material.isTransparent();
                active.add(item);
            }
        }
        Array<Node> children = node.getChildren();
        for (int i = 0; i < children.size; i++) traverse(children.get(i));
    }

    private RenderItem item(int index) {
        if (index < pool.size) return pool.get(index);
        RenderItem item = new RenderItem();
        pool.add(item);
        return item;
    }

    private void computeWorldBounds(Transform3D transform, AABB out) {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? 0.5f : -0.5f;
            float y = (i & 2) == 0 ? 0.5f : -0.5f;
            float z = (i & 4) == 0 ? 0.5f : -0.5f;
            scratchCorner.set(x, y, z);
            transform.transformPoint(scratchCorner, scratchCorner);
            minX = Math.min(minX, scratchCorner.x);
            minY = Math.min(minY, scratchCorner.y);
            minZ = Math.min(minZ, scratchCorner.z);
            maxX = Math.max(maxX, scratchCorner.x);
            maxY = Math.max(maxY, scratchCorner.y);
            maxZ = Math.max(maxZ, scratchCorner.z);
        }
        out.set(minX, minY, minZ, maxX, maxY, maxZ);
    }

    public int size() {
        return active.size;
    }

    public RenderItem get(int index) {
        return active.get(index);
    }

    public int traversedNodes() {
        return traversedNodes;
    }

    public int renderableCount() {
        return renderables;
    }

    public int submittedCount() {
        return active.size;
    }

    public int culledCount() {
        return culled;
    }

    public int opaqueCount() {
        return opaque;
    }

    public int transparentCount() {
        return transparent;
    }

    public int lodSelections(int lodIndex) {
        return lodIndex >= 0 && lodIndex < lodSelections.length ? lodSelections[lodIndex] : 0;
    }
}
