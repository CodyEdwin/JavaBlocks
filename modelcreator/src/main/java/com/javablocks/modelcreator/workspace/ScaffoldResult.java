package com.javablocks.modelcreator.workspace;

import java.nio.file.Path;
import java.util.List;

/** Files created or skipped while scaffolding a ModelCreator workspace. */
public record ScaffoldResult(Path root, Path starterRecipe, List<Path> created, List<Path> skipped) {
    public ScaffoldResult {
        created = List.copyOf(created);
        skipped = List.copyOf(skipped);
    }
}
