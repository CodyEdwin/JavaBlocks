package com.javablocks.modelcreator.javablocks;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.mesh.MeshBuilder;
import com.javablocks.modelcreator.mesh.ModelMesh;

/** Writes a complete JavaBlocks export bundle: OBJ, MTL, .jbmodel.json and .jbs preview scene. */
public final class JavaBlocksExporter {
    private final MeshBuilder meshBuilder;

    public JavaBlocksExporter() {
        this(new MeshBuilder());
    }

    public JavaBlocksExporter(MeshBuilder meshBuilder) {
        this.meshBuilder = meshBuilder;
    }

    public ExportResult export(ModelRecipe recipe, Path outputDirectory, String baseName) throws IOException {
        ModelMesh mesh = meshBuilder.build(recipe);
        return write(recipe, mesh, outputDirectory, baseName);
    }

    public ExportResult write(ModelRecipe recipe, ModelMesh mesh, Path outputDirectory, String baseName) throws IOException {
        if (outputDirectory == null) throw new IllegalArgumentException("outputDirectory required");
        String base = validateBaseName(baseName);
        Path dir = outputDirectory.toAbsolutePath().normalize();
        Files.createDirectories(dir);
        Path obj = dir.resolve(base + ".obj");
        Path mtl = dir.resolve(base + ".mtl");
        Path jbmodel = dir.resolve(base + ".jbmodel.json");
        Path scene = dir.resolve(base + ".jbs");
        Files.writeString(obj, ObjExporter.obj(recipe, mesh, base), StandardCharsets.UTF_8);
        Files.writeString(mtl, ObjExporter.mtl(recipe, mesh), StandardCharsets.UTF_8);
        Files.writeString(jbmodel, JbModelExporter.export(recipe, mesh, base), StandardCharsets.UTF_8);
        JbSceneExporter.SceneExport sceneExport = JbSceneExporter.export(recipe, base);
        Files.writeString(scene, sceneExport.json(), StandardCharsets.UTF_8);
        return new ExportResult(base, dir, obj, mtl, jbmodel, scene, mesh,
                sceneExport.includedParts(), sceneExport.skippedParts());
    }

    public static String validateBaseName(String baseName) {
        if (baseName == null || baseName.isBlank()) throw new IllegalArgumentException("baseName required");
        String trimmed = baseName.trim();
        if (!trimmed.matches("[a-z0-9][a-z0-9_-]{0,63}")) {
            throw new IllegalArgumentException("baseName must be lowercase letters, digits, '_' or '-' (max 64 chars): " + baseName);
        }
        return trimmed;
    }
}
