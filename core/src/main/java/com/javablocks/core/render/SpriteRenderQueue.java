package com.javablocks.core.render;

import java.util.Comparator;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.Array;

/**
 * Reusable 2D sprite queue with orthographic view culling, layer/z ordering and texture-run batching.
 * It powers HUD/menu overlays and the 2D half of JavaBlocks' hybrid 2D/3D render mode.
 */
public final class SpriteRenderQueue {
    private static final Comparator<SpriteItem> SORT_ORDER = (a, b) -> {
        int c = Integer.compare(a.layer, b.layer);
        if (c != 0) return c;
        c = Float.compare(a.z, b.z);
        if (c != 0) return c;
        c = Integer.compare(a.textureId, b.textureId);
        if (c != 0) return c;
        return Integer.compare(a.regionId, b.regionId);
    };

    private final Array<SpriteItem> pool = new Array<>(false, 128);
    private final Array<SpriteItem> active = new Array<>(false, 128);
    private int itemCount;
    private int culled;
    private int drawCalls;

    public SpriteRenderQueue add(int textureId, int regionId, float x, float y, float width, float height,
                                 int layer, float z, Color tint) {
        if (!(width >= 0f) || !(height >= 0f) || !Float.isFinite(x) || !Float.isFinite(y)
                || !Float.isFinite(z) || !Float.isFinite(width) || !Float.isFinite(height)) {
            throw new IllegalArgumentException("invalid sprite geometry");
        }
        SpriteItem item;
        if (itemCount < pool.size) {
            item = pool.get(itemCount);
        } else {
            item = new SpriteItem();
            pool.add(item);
        }
        itemCount++;
        item.textureId = textureId;
        item.regionId = regionId;
        item.x = x;
        item.y = y;
        item.width = width;
        item.height = height;
        item.layer = layer;
        item.z = z;
        item.tint.set(tint == null ? Color.WHITE : tint);
        return this;
    }

    /** Culls, sorts and batches all queued sprites. */
    public SpriteRenderQueue build(float minX, float minY, float maxX, float maxY, boolean cull) {
        active.clear();
        culled = 0;
        drawCalls = 0;
        for (int i = 0; i < itemCount; i++) {
            SpriteItem item = pool.get(i);
            boolean outside = item.x + item.width < minX || item.x > maxX || item.y + item.height < minY || item.y > maxY;
            if (cull && outside) {
                culled++;
            } else {
                active.add(item);
            }
        }
        active.sort(SORT_ORDER);
        int lastTexture = Integer.MIN_VALUE;
        int lastRegion = Integer.MIN_VALUE;
        for (int i = 0; i < active.size; i++) {
            SpriteItem item = active.get(i);
            if (item.textureId != lastTexture || item.regionId != lastRegion) {
                drawCalls++;
                lastTexture = item.textureId;
                lastRegion = item.regionId;
            }
        }
        return this;
    }

    public int queuedCount() {
        return itemCount;
    }

    public int size() {
        return active.size;
    }

    public SpriteItem get(int index) {
        return active.get(index);
    }

    public int culledCount() {
        return culled;
    }

    public int drawCalls() {
        return drawCalls;
    }
}
