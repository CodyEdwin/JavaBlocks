package com.javablocks.assets;

/** Input asset record before it is versioned in the {@link AssetRegistry}. */
public record ImportedAsset(String type, String importerId, java.util.Map<String, Object> metadata, Object payload) {
    public ImportedAsset {
        if (type == null || type.isBlank()) throw new IllegalArgumentException("type required");
        if (importerId == null || importerId.isBlank()) throw new IllegalArgumentException("importerId required");
        metadata = metadata == null ? java.util.Map.of() : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(metadata));
    }
}
