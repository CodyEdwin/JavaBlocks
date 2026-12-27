package com.javablocks.assets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.javablocks.core.resource.ResourcePath;

/**
 * Import pipeline: maps file extensions to {@link AssetImporter}s and registers imported resources
 * (with content, checksum, metadata and dependencies) in the {@link AssetRegistry}.
 */
public final class AssetPipeline {
    private final AssetRegistry registry;
    private final Map<String, AssetImporter> importersByExtension = new LinkedHashMap<>();

    public AssetPipeline(AssetRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry required");
        this.registry = registry;
        register(new ObjImporter());
        register(new TextureMetadataImporter());
    }

    public AssetRegistry registry() {
        return registry;
    }

    public AssetPipeline register(AssetImporter importer) {
        if (importer == null) throw new IllegalArgumentException("importer required");
        for (String extension : importer.extensions()) {
            importersByExtension.put(extension.toLowerCase(Locale.ROOT), importer);
        }
        return this;
    }

    public AssetImporter importerFor(String extension) {
        return importersByExtension.get(extension.toLowerCase(Locale.ROOT));
    }

    public AssetRecord importBytes(String rawPath, byte[] bytes) {
        return importBytes(rawPath, bytes, List.of());
    }

    public AssetRecord importBytes(String rawPath, byte[] bytes, List<ResourcePath> dependencies) {
        ResourcePath path = ResourcePath.of(rawPath);
        AssetImporter importer = importersByExtension.get(path.extension());
        if (importer == null) throw new AssetImportException("No importer registered for extension '." + path.extension() + "'");
        ImportedAsset imported = importer.importAsset(path.toString(), bytes);
        Map<String, Object> metadata = new LinkedHashMap<>(imported.metadata());
        metadata.put("importer", imported.importerId());
        metadata.put("bytes", bytes == null ? 0 : bytes.length);
        return registry.put(path, imported.type(), metadata, bytes, dependencies == null ? List.of() : dependencies);
    }

    /** Imports a file found under {@code projectRoot}, mapping it to {@code res://relative/path}. */
    public AssetRecord importFile(Path projectRoot, Path file) throws IOException {
        Path normalizedRoot = projectRoot.toAbsolutePath().normalize();
        Path normalizedFile = file.toAbsolutePath().normalize();
        if (!normalizedFile.startsWith(normalizedRoot)) throw new IOException("File is outside project root: " + file);
        String relative = normalizedRoot.relativize(normalizedFile).toString().replace('\\', '/');
        return importBytes(ResourcePath.SCHEME + relative, Files.readAllBytes(normalizedFile));
    }
}
