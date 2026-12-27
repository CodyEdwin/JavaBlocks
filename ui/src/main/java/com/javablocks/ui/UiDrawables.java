package com.javablocks.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;

/**
 * Procedural drawable factory. Every panel, button, field, pill and icon used by the JavaBlocks
 * design system is generated at runtime from {@link UiRoundedMask} and {@link UiIconMasks}, so the
 * UI has no external image assets or atlas dependencies. Textures are registered in the supplied
 * {@link Skin} so {@link Skin#dispose()} releases them automatically.
 */
public final class UiDrawables {
    /** Size (px) of generated icon textures. */
    public static final int ICON_TEXTURE_SIZE = 20;
    /** Default display size (px) of generated icons. */
    public static final float ICON_DISPLAY_SIZE = 18f;

    private UiDrawables() {
    }

    /** Adds (or returns) the shared 1x1 white texture drawable named {@code "white"}. */
    public static TextureRegionDrawable white(Skin skin) {
        Drawable existing = skin.optional("ui-white", Drawable.class);
        if (existing instanceof TextureRegionDrawable trd) return trd;
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        skin.add("tex/ui-white", texture, Texture.class);
        TextureRegionDrawable drawable = new TextureRegionDrawable(new TextureRegion(texture));
        drawable.setMinWidth(1f);
        drawable.setMinHeight(1f);
        skin.add("ui-white", drawable, Drawable.class);
        return drawable;
    }

    /** Generates a stretchable rounded rectangle with an optional 1px-class border. */
    public static NinePatchDrawable rounded(Skin skin, String name, Color fill, Color border, float radius, int borderWidth) {
        return rounded(skin, name, fill, border, radius, borderWidth, 0f, 0f);
    }

    /**
     * Generates a stretchable rounded rectangle registered as {@code name}. The nine-patch
     * preserves the corner radius while stretching the flat edges, and exposes {@code padX}/{@code padY}
     * as widget padding so buttons and text fields size themselves with comfortable breathing room.
     */
    public static NinePatchDrawable rounded(Skin skin, String name, Color fill, Color border, float radius,
            int borderWidth, float padX, float padY) {
        int r = Math.max(0, Math.round(radius));
        int bw = Math.max(0, borderWidth);
        int corner = r + 1;
        int size = corner * 2 + 2;
        Pixmap pixmap = roundedPixmap(size, r, bw, fill, border);
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        skin.add("tex/" + name, texture, Texture.class);
        NinePatchDrawable drawable = new NinePatchDrawable(new NinePatch(texture, corner, corner, corner, corner));
        drawable.setLeftWidth(padX);
        drawable.setRightWidth(padX);
        drawable.setTopHeight(padY);
        drawable.setBottomHeight(padY);
        drawable.setMinWidth(Math.max(1f, r * 2f));
        drawable.setMinHeight(Math.max(1f, r * 2f));
        if (skin.optional(name, Drawable.class) == null) skin.add(name, drawable, Drawable.class);
        return drawable;
    }

    /**
     * Renders a rounded rectangle pixmap (GL-free, directly testable). The border is drawn between
     * the outer rounded edge and an inset fill mask so corners stay smooth at every radius.
     */
    public static Pixmap roundedPixmap(int size, int radius, int borderWidth, Color fill, Color border) {
        if (size < 4) throw new IllegalArgumentException("size must be >= 4");
        int r = Math.max(0, Math.min(size / 2, radius));
        int bw = Math.max(0, Math.min(size / 2, borderWidth));
        byte[] outer = UiRoundedMask.rasterize(size, r);
        byte[] inner = bw > 0 ? UiRoundedMask.rasterize(size - 2 * bw, Math.max(0, r - bw)) : null;
        Color fillColor = fill == null ? new Color(0f, 0f, 0f, 0f) : fill;
        Color borderColor = border == null ? fillColor : border;
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float outerA = (outer[y * size + x] & 0xff) / 255f;
                float innerA = 0f;
                if (inner != null) {
                    int ix = x - bw, iy = y - bw;
                    int innerSize = size - 2 * bw;
                    if (ix >= 0 && iy >= 0 && ix < innerSize && iy < innerSize) {
                        innerA = (inner[iy * innerSize + ix] & 0xff) / 255f;
                    }
                }
                float fa = fillColor.a * innerA;
                float ba = borderColor.a * outerA;
                float a = fa + ba * (1f - fa);
                if (a <= 0.0001f) {
                    pixmap.drawPixel(x, y, 0);
                    continue;
                }
                float rr = (fillColor.r * fa + borderColor.r * ba * (1f - fa)) / a;
                float gg = (fillColor.g * fa + borderColor.g * ba * (1f - fa)) / a;
                float bb = (fillColor.b * fa + borderColor.b * ba * (1f - fa)) / a;
                pixmap.drawPixel(x, y, Color.rgba8888(rr, gg, bb, a));
            }
        }
        return pixmap;
    }

    /** Generates a white icon mask drawable named {@code "icon-" + iconName} (tint via {@code Image.setColor}). */
    public static TextureRegionDrawable icon(Skin skin, String iconName) {
        String key = "icon-" + iconName;
        Drawable existing = skin.optional(key, Drawable.class);
        if (existing instanceof TextureRegionDrawable trd) return trd;
        byte[] alpha = UiIconMasks.rasterize(iconName, ICON_TEXTURE_SIZE);
        Pixmap pixmap = new Pixmap(ICON_TEXTURE_SIZE, ICON_TEXTURE_SIZE, Pixmap.Format.RGBA8888);
        for (int y = 0; y < ICON_TEXTURE_SIZE; y++) {
            for (int x = 0; x < ICON_TEXTURE_SIZE; x++) {
                int a = alpha[y * ICON_TEXTURE_SIZE + x] & 0xff;
                pixmap.drawPixel(x, y, Color.rgba8888(1f, 1f, 1f, a / 255f));
            }
        }
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        skin.add("tex/" + key, texture, Texture.class);
        TextureRegionDrawable drawable = new TextureRegionDrawable(new TextureRegion(texture));
        drawable.setMinWidth(ICON_DISPLAY_SIZE);
        drawable.setMinHeight(ICON_DISPLAY_SIZE);
        skin.add(key, drawable, Drawable.class);
        return drawable;
    }

    /** Returns a tinted copy of a drawable (icons, scroll knobs, separators). */
    public static Drawable tint(Drawable drawable, Color color) {
        if (drawable instanceof NinePatchDrawable ninePatch) return ninePatch.tint(color);
        if (drawable instanceof TextureRegionDrawable region) return region.tint(color);
        return drawable;
    }

    /** Builds a fixed pixel-size drawable from a rounded pixmap (for scrollbars and knobs). */
    public static NinePatchDrawable sizedRounded(Skin skin, String name, Color fill, Color border, float radius,
            int borderWidth, float minWidth, float minHeight) {
        NinePatchDrawable drawable = rounded(skin, name, fill, border, radius, borderWidth);
        drawable.setMinWidth(minWidth);
        drawable.setMinHeight(minHeight);
        return drawable;
    }

    /**
     * Generates a fixed-size 18px checkbox drawable: rounded outline fill optionally overlaid with a
     * centred check glyph. Registered under {@code name} and sized at 16px for checkboxes.
     */
    public static TextureRegionDrawable checkbox(Skin skin, String name, Color fill, Color border, Color checkColor) {
        final int size = 18;
        byte[] bg = UiRoundedMask.rasterize(size, 4);
        byte[] check = UiIconMasks.rasterize("check", 12);
        Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float bgA = (bg[y * size + x] & 0xff) / 255f * fill.a;
                float chA = 0f;
                int cx = x - 3, cy = y - 3;
                if (checkColor != null && cx >= 0 && cy >= 0 && cx < 12 && cy < 12) {
                    chA = (check[cy * 12 + cx] & 0xff) / 255f * checkColor.a;
                }
                float a = chA + bgA * (1f - chA);
                if (a <= 0.0001f) {
                    pixmap.drawPixel(x, y, 0);
                    continue;
                }
                Color top = checkColor != null ? checkColor : Color.WHITE;
                float rr = (top.r * chA + fill.r * bgA * (1f - chA)) / a;
                float gg = (top.g * chA + fill.g * bgA * (1f - chA)) / a;
                float bb = (top.b * chA + fill.b * bgA * (1f - chA)) / a;
                pixmap.drawPixel(x, y, Color.rgba8888(rr, gg, bb, a));
            }
        }
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        skin.add("tex/" + name, texture, Texture.class);
        TextureRegionDrawable drawable = new TextureRegionDrawable(new TextureRegion(texture));
        drawable.setMinWidth(16f);
        drawable.setMinHeight(16f);
        if (skin.optional(name, Drawable.class) == null) skin.add(name, drawable, Drawable.class);
        return drawable;
    }

    /** Builds a circular icon-like dot drawable (used for status indicators) named {@code name}. */
    public static TextureRegionDrawable circle(Skin skin, String name, Color color, int pixelSize, float displaySize) {
        byte[] mask = UiRoundedMask.rasterize(pixelSize, pixelSize / 2);
        Pixmap pixmap = new Pixmap(pixelSize, pixelSize, Pixmap.Format.RGBA8888);
        for (int y = 0; y < pixelSize; y++) {
            for (int x = 0; x < pixelSize; x++) {
                float a = ((mask[y * pixelSize + x] & 0xff) / 255f) * color.a;
                pixmap.drawPixel(x, y, Color.rgba8888(1f, 1f, 1f, a));
            }
        }
        Texture texture = new Texture(pixmap);
        pixmap.dispose();
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        skin.add("tex/" + name, texture, Texture.class);
        TextureRegionDrawable drawable = new TextureRegionDrawable(new TextureRegion(texture));
        drawable.setMinWidth(displaySize);
        drawable.setMinHeight(displaySize);
        if (skin.optional(name, Drawable.class) == null) skin.add(name, drawable, Drawable.class);
        return drawable;
    }
}
