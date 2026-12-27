package com.javablocks.modelcreator.workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.RecipeValidator;
import com.javablocks.modelcreator.javablocks.ExportResult;
import com.javablocks.modelcreator.javablocks.JavaBlocksExporter;
import com.javablocks.modelcreator.mesh.MeshBuilder;
import com.javablocks.modelcreator.mesh.ModelMesh;
import com.javablocks.modelcreator.mesh.ModelQualityAnalyzer;
import com.javablocks.modelcreator.mesh.QualityReport;

/** A ModelCreator workspace containing {@code models/} recipes and {@code exports/} bundles. */
public final class ModelWorkspace {
    public static final String RECIPE_SUFFIX = ".model.json";
    private static final Set<String> STOP_WORDS = Set.of("a", "an", "the", "of", "with", "for", "and", "to", "in", "on", "that", "this");

    private final Path root;
    private final Path modelsDir;
    private final Path exportsDir;
    private final MeshBuilder meshBuilder = new MeshBuilder();
    private final JavaBlocksExporter exporter = new JavaBlocksExporter(meshBuilder);

    public ModelWorkspace(Path root) {
        if (root == null) throw new IllegalArgumentException("root required");
        this.root = root.toAbsolutePath().normalize();
        this.modelsDir = this.root.resolve("models");
        this.exportsDir = this.root.resolve("exports");
    }

    public Path root() {
        return root;
    }

    public Path modelsDir() {
        return modelsDir;
    }

    public Path exportsDir() {
        return exportsDir;
    }

    public Path recipePath(String slug) {
        return modelsDir.resolve(validateSlug(slug) + RECIPE_SUFFIX);
    }

    public Path exportDir(String slug) {
        return exportsDir.resolve(validateSlug(slug));
    }

    public List<ModelEntry> listModels() throws IOException {
        List<ModelEntry> entries = new ArrayList<>();
        if (!Files.isDirectory(modelsDir)) return entries;
        try (Stream<Path> files = Files.list(modelsDir)) {
            List<Path> recipes = files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(RECIPE_SUFFIX))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
            for (Path file : recipes) {
                String fileName = file.getFileName().toString();
                String slug = fileName.substring(0, fileName.length() - RECIPE_SUFFIX.length());
                try {
                    ModelRecipe recipe = ModelRecipeJson.parse(Files.readString(file, StandardCharsets.UTF_8));
                    RecipeValidator.requireValid(recipe);
                    entries.add(new ModelEntry(slug, file, recipe.name(), recipe.description(), recipe.parts().size(), true, null));
                } catch (RuntimeException e) {
                    entries.add(new ModelEntry(slug, file, slug, "", 0, false, e.getMessage()));
                }
            }
        }
        return entries;
    }

    public ModelRecipe loadRecipe(String slug) throws IOException {
        Path file = recipePath(slug);
        if (!Files.isRegularFile(file)) throw new IOException("Model recipe not found: " + file);
        ModelRecipe recipe = ModelRecipeJson.parse(Files.readString(file, StandardCharsets.UTF_8));
        RecipeValidator.requireValid(recipe);
        return recipe;
    }

    public Path saveRecipe(String slug, ModelRecipe recipe) throws IOException {
        RecipeValidator.requireValid(recipe);
        Path file = recipePath(slug);
        Files.createDirectories(modelsDir);
        Files.writeString(file, ModelRecipeJson.writePretty(recipe), StandardCharsets.UTF_8);
        return file;
    }

    public ModelBuild build(String slug) throws IOException {
        ModelRecipe recipe = loadRecipe(slug);
        ModelMesh mesh = meshBuilder.build(recipe);
        QualityReport quality = ModelQualityAnalyzer.analyze(recipe, mesh);
        return new ModelBuild(validateSlug(slug), recipePath(slug), recipe, mesh, quality);
    }

    public ModelBuild buildRecipe(String slug, ModelRecipe recipe) {
        RecipeValidator.requireValid(recipe);
        ModelMesh mesh = meshBuilder.build(recipe);
        QualityReport quality = ModelQualityAnalyzer.analyze(recipe, mesh);
        return new ModelBuild(validateSlug(slug), recipePath(slug), recipe, mesh, quality);
    }

    public ExportResult export(String slug) throws IOException {
        String validSlug = validateSlug(slug);
        ModelRecipe recipe = loadRecipe(validSlug);
        return exporter.export(recipe, exportDir(validSlug), validSlug);
    }

    public ExportResult exportRecipe(String slug, ModelRecipe recipe) throws IOException {
        String validSlug = validateSlug(slug);
        return exporter.export(recipe, exportDir(validSlug), validSlug);
    }

    public ExportResult exportBuild(ModelBuild build) throws IOException {
        return exporter.write(build.recipe(), build.mesh(), exportDir(build.slug()), build.slug());
    }

    public boolean deleteRecipe(String slug) throws IOException {
        return Files.deleteIfExists(recipePath(slug));
    }

    public static String validateSlug(String slug) {
        if (slug == null || slug.isBlank()) throw new IllegalArgumentException("slug required");
        String trimmed = slug.trim();
        if (!trimmed.matches("[a-z0-9][a-z0-9_-]{0,63}")) {
            throw new IllegalArgumentException("slug must match [a-z0-9][a-z0-9_-]{0,63}: " + slug);
        }
        return trimmed;
    }

    public static String slugify(String text) {
        if (text == null) return "model";
        String slug = text.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+", "")
                .replaceAll("-+$", "")
                .replaceAll("-{2,}", "-");
        if (slug.length() > 64) slug = slug.substring(0, 64).replaceAll("-+$", "");
        return slug.isEmpty() ? "model" : slug;
    }

    /** Derives a stable initial filename slug from a prompt (AI recipe name replaces it after generation). */
    public static String suggestSlugFromPrompt(String prompt) {
        if (prompt == null) return "model";
        List<String> words = new ArrayList<>();
        for (String token : prompt.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (token.isBlank() || STOP_WORDS.contains(token)) continue;
            words.add(token);
            if (words.size() >= 4) break;
        }
        if (words.isEmpty()) return "model";
        String slug = String.join("-", words);
        if (slug.length() > 48) slug = slug.substring(0, 48).replaceAll("-+$", "");
        return slug.isEmpty() ? "model" : slug;
    }
}
