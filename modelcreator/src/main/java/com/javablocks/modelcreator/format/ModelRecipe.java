package com.javablocks.modelcreator.format;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Declarative AI-friendly model recipe. {@link RecipeValidator} checks semantic validity. */
public record ModelRecipe(
        String name,
        String description,
        Map<String, MaterialSpec> materials,
        List<Part> parts
) {
    public static final String FORMAT = "modelcreator-recipe";
    public static final int VERSION = 1;

    public ModelRecipe {
        name = name == null ? "" : name.trim();
        description = description == null ? "" : description.trim();
        materials = Collections.unmodifiableMap(new LinkedHashMap<>(materials == null ? Map.of() : materials));
        parts = List.copyOf(Objects.requireNonNull(parts, "parts"));
    }

    public static ModelRecipe of(String name, String description, MaterialSpec material, Part... parts) {
        Map<String, MaterialSpec> map = new LinkedHashMap<>();
        if (material != null) map.put("custom", material);
        return new ModelRecipe(name, description, map, List.of(parts));
    }
}
