package com.javablocks.assets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.javablocks.core.resource.ResourcePath;

/** Immutable, versioned asset record stored by the {@link AssetRegistry}. */
public final class AssetRecord {
    private final ResourcePath path;
    private final int version;
    private final String type;
    private final Map<String, Object> metadata;
    private final byte[] data;
    private final List<ResourcePath> dependencies;
    private final String checksum;
    private final long timestampMillis;

    public AssetRecord(ResourcePath path, int version, String type, Map<String, Object> metadata,
                       byte[] data, List<ResourcePath> dependencies) {
        if (path == null || type == null || type.isBlank()) throw new IllegalArgumentException("path and type required");
        if (version < 1) throw new IllegalArgumentException("version must be >= 1");
        this.path = path;
        this.version = version;
        this.type = type;
        this.metadata = Collections.unmodifiableMap(new LinkedHashMap<>(metadata == null ? Map.of() : metadata));
        this.data = data == null ? new byte[0] : data.clone();
        this.dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
        this.checksum = sha256(this.data);
        this.timestampMillis = System.currentTimeMillis();
    }

    private AssetRecord(AssetRecord source, int newVersion) {
        this(source.path, newVersion, source.type, source.metadata, source.data, source.dependencies);
    }

    public AssetRecord withVersion(int newVersion) {
        return new AssetRecord(this, newVersion);
    }

    public ResourcePath path() {
        return path;
    }

    public int version() {
        return version;
    }

    public String type() {
        return type;
    }

    public Map<String, Object> metadata() {
        return metadata;
    }

    public byte[] data() {
        return data.clone();
    }

    public int sizeBytes() {
        return data.length;
    }

    public List<ResourcePath> dependencies() {
        return dependencies;
    }

    public String checksum() {
        return checksum;
    }

    public long timestampMillis() {
        return timestampMillis;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    @Override
    public String toString() {
        return "AssetRecord{" + path + " v" + version + " " + type + " (" + data.length + " bytes)}";
    }

    /** Utility for tests/tools that need path lookup from a raw string. */
    public static ResourcePath pathOf(String raw) {
        return ResourcePath.of(raw);
    }

    static String utf8(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
