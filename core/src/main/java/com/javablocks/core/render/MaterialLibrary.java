package com.javablocks.core.render;

import java.util.Objects;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;

/** Registry of named PBR materials with a fallback material for missing references. */
public final class MaterialLibrary {
    private final ObjectMap<String, PbrMaterial> materials = new ObjectMap<>();
    private PbrMaterial fallback = new PbrMaterial("default").baseColor(0.7f, 0.7f, 0.72f).roughness(0.7f);

    public MaterialLibrary() {
        register(fallback);
    }

    public static MaterialLibrary withDefaults() {
        MaterialLibrary library = new MaterialLibrary();
        library.register(PbrMaterial.gold());
        library.register(PbrMaterial.brushedSteel());
        library.register(PbrMaterial.glass());
        library.register(PbrMaterial.neon("neon_cyan", 0.05f, 0.9f, 1.0f));
        library.register(PbrMaterial.neon("neon_magenta", 1.0f, 0.08f, 0.65f));
        library.register(PbrMaterial.polishedPlastic("cobalt_plastic", 0.04f, 0.3f, 0.95f));
        library.register(PbrMaterial.rubber("rubber_dark", 0.035f, 0.04f, 0.05f));
        library.register(PbrMaterial.rubber("concrete", 0.34f, 0.35f, 0.38f));
        return library;
    }

    public MaterialLibrary register(PbrMaterial material) {
        Objects.requireNonNull(material, "material");
        if (material.name == null || material.name.isBlank()) throw new IllegalArgumentException("material name required");
        material.validate();
        materials.put(material.name, material);
        return this;
    }

    public PbrMaterial get(String name) {
        PbrMaterial material = name == null ? null : materials.get(name);
        return material != null ? material : fallback;
    }

    public PbrMaterial find(String name) {
        return materials.get(name);
    }

    public boolean contains(String name) {
        return materials.containsKey(name);
    }

    public PbrMaterial fallback() {
        return fallback;
    }

    public void setFallback(PbrMaterial fallback) {
        Objects.requireNonNull(fallback, "fallback");
        fallback.validate();
        this.fallback = fallback;
    }

    public Array<String> names() {
        Array<String> result = new Array<>(false, materials.size);
        for (String key : materials.keys()) result.add(key);
        return result;
    }

    public int size() {
        return materials.size;
    }
}
