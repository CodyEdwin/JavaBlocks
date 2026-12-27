package com.javablocks.modelcreator.javablocks;

import java.nio.file.Path;

import com.javablocks.modelcreator.mesh.ModelMesh;

/** Files and statistics produced by a JavaBlocks export bundle. */
public record ExportResult(
        String baseName,
        Path directory,
        Path objFile,
        Path mtlFile,
        Path jbmodelFile,
        Path sceneFile,
        ModelMesh mesh,
        int sceneIncludedParts,
        int sceneSkippedParts
) {
}
