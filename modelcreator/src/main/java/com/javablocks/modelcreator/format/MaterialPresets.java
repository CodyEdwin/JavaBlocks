package com.javablocks.modelcreator.format;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Built-in PBR materials matching the JavaBlocks {@code MaterialLibrary.withDefaults()} presets. */
public final class MaterialPresets {
    private static final Map<String, MaterialSpec> PRESETS = new LinkedHashMap<>();

    static {
        PRESETS.put("default", MaterialSpec.DEFAULT);
        PRESETS.put("gold", new MaterialSpec(new Rgb(1.0f, 0.72f, 0.28f), 1f, 0.18f, Rgb.BLACK, 0f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("brushed_steel", new MaterialSpec(new Rgb(0.62f, 0.65f, 0.70f), 1f, 0.36f, Rgb.BLACK, 0f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("glass", new MaterialSpec(new Rgb(0.75f, 0.9f, 1.0f), 0f, 0.05f, Rgb.BLACK, 0f, 0.28f, 0.8f, 0f, 1f));
        PRESETS.put("neon_cyan", new MaterialSpec(new Rgb(0.05f * 0.25f, 0.9f * 0.25f, 1.0f * 0.25f), 0f, 0.35f,
                new Rgb(0.05f, 0.9f, 1.0f), 6f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("neon_magenta", new MaterialSpec(new Rgb(1.0f * 0.25f, 0.08f * 0.25f, 0.65f * 0.25f), 0f, 0.35f,
                new Rgb(1.0f, 0.08f, 0.65f), 6f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("neon_gold", new MaterialSpec(new Rgb(1.0f * 0.25f, 0.72f * 0.25f, 0.22f * 0.25f), 0f, 0.35f,
                new Rgb(1.0f, 0.72f, 0.22f), 6f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("cobalt_plastic", new MaterialSpec(new Rgb(0.04f, 0.3f, 0.95f), 0f, 0.22f, Rgb.BLACK, 0f, 1f, 0.5f, 0.8f, 0f));
        PRESETS.put("rubber_dark", new MaterialSpec(new Rgb(0.035f, 0.04f, 0.05f), 0f, 0.92f, Rgb.BLACK, 0f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("concrete", new MaterialSpec(new Rgb(0.34f, 0.35f, 0.38f), 0f, 0.92f, Rgb.BLACK, 0f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("plaza", new MaterialSpec(new Rgb(0.085f, 0.10f, 0.15f), 0.25f, 0.34f, Rgb.BLACK, 0f, 1f, 0.65f, 0.4f, 0f));
        PRESETS.put("patina", new MaterialSpec(new Rgb(0.20f, 0.42f, 0.46f), 0.85f, 0.42f, Rgb.BLACK, 0f, 1f, 0.5f, 0f, 0f));
        PRESETS.put("ruby", new MaterialSpec(new Rgb(0.9f, 0.08f, 0.12f), 0f, 0.12f, Rgb.BLACK, 0f, 1f, 0.9f, 1f, 0f));
    }

    private MaterialPresets() {
    }

    public static List<String> names() {
        return List.copyOf(PRESETS.keySet());
    }

    public static Optional<MaterialSpec> find(String name) {
        return Optional.ofNullable(name == null ? null : PRESETS.get(name));
    }

    public static boolean contains(String name) {
        return name != null && PRESETS.containsKey(name);
    }

    /** Resolves a part material against recipe-local definitions first, then built-in presets. */
    public static MaterialSpec resolve(String name, Map<String, MaterialSpec> custom) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("material name required");
        if (custom != null) {
            MaterialSpec local = custom.get(name);
            if (local != null) return local;
        }
        MaterialSpec preset = PRESETS.get(name);
        if (preset != null) return preset;
        throw new IllegalArgumentException("Unknown material '" + name + "'. Use a preset " + PRESETS.keySet()
                + " or define it under materials.");
    }

    public static boolean isKnown(String name, Map<String, MaterialSpec> custom) {
        return (custom != null && custom.containsKey(name)) || PRESETS.containsKey(name);
    }
}
