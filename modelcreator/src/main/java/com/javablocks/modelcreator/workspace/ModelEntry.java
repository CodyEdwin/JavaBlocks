package com.javablocks.modelcreator.workspace;

import java.nio.file.Path;

/** Summary of a recipe file discovered in a workspace {@code models/} directory. */
public record ModelEntry(String slug, Path file, String name, String description, int partCount, boolean valid, String error) {
}
