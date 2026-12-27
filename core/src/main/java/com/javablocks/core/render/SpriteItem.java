package com.javablocks.core.render;

import com.badlogic.gdx.graphics.Color;

/** One 2D sprite candidate for the batched overlay renderer. */
public final class SpriteItem {
    int textureId;
    int regionId;
    float x, y, width, height;
    int layer;
    float z;
    final Color tint = new Color(1f, 1f, 1f, 1f);

    SpriteItem() {
    }

    public int textureId() {
        return textureId;
    }

    public int regionId() {
        return regionId;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    public float width() {
        return width;
    }

    public float height() {
        return height;
    }

    public int layer() {
        return layer;
    }

    public float z() {
        return z;
    }

    public Color tint() {
        return tint;
    }
}
