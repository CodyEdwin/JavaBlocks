package com.javablocks.modelcreator.opencode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.RecipeException;
import com.javablocks.modelcreator.format.RecipeValidator;
import com.javablocks.modelcreator.mesh.MeshBuilder;
import com.javablocks.modelcreator.mesh.ModelQualityAnalyzer;
import com.javablocks.modelcreator.mesh.QualityReport;

/**
 * Creates or edits a model recipe through the user's OpenCode Go subscription:
 * draft generation via {@code opencode run}, deterministic validation/build/quality analysis, then
 * a default second AAA critique/refine pass that overwrites the recipe only if valid.
 *
 * <p>An optional {@link ModelGenerationListener} receives phase milestones, streamed
 * {@link AiStreamEvent}s from the OpenCode CLI, quality reports, warnings and recipe-save events so
 * a UI/CLI can show live progress during the whole run. The listener's
 * {@link ModelGenerationListener#onComplete} is emitted by {@code ModelGenerationService}.</p>
 */
public final class ModelAiGenerator {
    private final OpenCodeClient client;
    private final Path workingDirectory;
    private final MeshBuilder meshBuilder = new MeshBuilder();

    public ModelAiGenerator(OpenCodeClient client, Path workingDirectory) {
        if (client == null) throw new IllegalArgumentException("client required");
        if (workingDirectory == null) throw new IllegalArgumentException("workingDirectory required");
        this.client = client;
        this.workingDirectory = workingDirectory.toAbsolutePath().normalize();
    }

    public ModelGenerationResult generate(Path recipeFile, String userRequest, boolean refine) {
        return generate(recipeFile, userRequest, refine, ModelGenerationListener.noop());
    }

    public ModelGenerationResult generate(Path recipeFile, String userRequest, boolean refine, ModelGenerationListener listener) {
        if (recipeFile == null) throw new IllegalArgumentException("recipeFile required");
        if (userRequest == null || userRequest.isBlank()) throw new IllegalArgumentException("userRequest required");
        ModelGenerationListener sink = listener == null ? ModelGenerationListener.noop() : listener;
        Path target = recipeFile.toAbsolutePath().normalize();
        sink.onPhase(ModelGenerationListener.PHASE_PREPARING, "Preparing model workspace...", 0.04f);
        sink.onInfo("Workspace: " + workingDirectory);
        sink.onInfo("Target recipe: " + target);
        try {
            if (target.getParent() != null) Files.createDirectories(target.getParent());
        } catch (IOException e) {
            String message = "Unable to create recipe directory: " + e.getMessage();
            sink.onWarning(message);
            return ModelGenerationResult.failure(message, target, null, null);
        }
        String beforeContent = null;
        String existingRecipeJson = null;
        if (Files.isRegularFile(target)) {
            try {
                beforeContent = Files.readString(target, StandardCharsets.UTF_8);
                existingRecipeJson = ModelRecipeJson.writePretty(ModelRecipeJson.parse(beforeContent));
                sink.onInfo("Existing recipe will be refined: " + target.getFileName());
            } catch (IOException | RuntimeException ignored) {
                // Existing file is unreadable or not a valid recipe; generate fresh.
                existingRecipeJson = null;
            }
        }

        int totalPasses = refine ? 2 : 1;
        String draftLabel = refine ? "AI is designing the model recipe (pass 1/2)..." : "AI is designing the model recipe...";
        sink.onPhase(ModelGenerationListener.PHASE_DRAFTING, draftLabel, 0.12f);
        sink.onInfo("Pass 1/" + totalPasses + ": draft prompt sent to OpenCode. Streaming live events...");
        String draftPrompt = RecipePrompts.draftPrompt(userRequest, existingRecipeJson, target.toString());
        OpenCodeResult draftResult = askSafe(draftPrompt, sink);
        if (draftResult == null) {
            return ModelGenerationResult.failure("OpenCode invocation failed", target, null, null);
        }
        if (!draftResult.success()) {
            sink.onWarning("Draft pass failed: " + draftResult.error());
            return ModelGenerationResult.failure(draftResult.error(), target, draftResult, null);
        }
        sink.onInfo("Draft AI response complete (" + formatSeconds(draftResult.durationMillis()) + ", cost $"
                + formatCost(draftResult.costUsd()) + "). Validating recipe...");
        sink.onPhase(ModelGenerationListener.PHASE_VALIDATING_DRAFT, "Validating draft recipe and compiling mesh...", 0.42f);
        Resolved draft;
        try {
            draft = resolveRecipe(draftResult, target, beforeContent);
        } catch (RecipeException | IOException e) {
            String message = "OpenCode did not return a valid model recipe: " + e.getMessage();
            sink.onWarning(message);
            return ModelGenerationResult.failure(message, target, draftResult, null);
        }
        QualityReport draftQuality = qualityOf(draft.recipe);
        String saved;
        try {
            saved = save(target, draft.recipe);
        } catch (IOException e) {
            String message = "Unable to save recipe to " + target + ": " + e.getMessage();
            sink.onWarning(message);
            return ModelGenerationResult.failure(message, target, draftResult, null);
        }
        sink.onRecipeSaved(target);
        sink.onQuality(draftQuality, !refine);
        sink.onInfo("Draft recipe saved (" + draft.source() + "), " + draft.recipe().parts().size() + " parts. "
                + draftQuality.summary());

        ModelRecipe finalRecipe = draft.recipe;
        QualityReport finalQuality = draftQuality;
        OpenCodeResult refineResult = null;
        boolean refined = false;
        String notice = null;
        if (refine) {
            sink.onPhase(ModelGenerationListener.PHASE_REFINING, "AAA art-director refine pass (pass 2/2)...", 0.52f);
            sink.onInfo("Pass 2/2: critique/refine prompt sent to OpenCode with the draft quality report. Streaming live events...");
            String refinePrompt = RecipePrompts.refinePrompt(userRequest, saved, draftQuality.detailedText(), target.toString());
            refineResult = askSafe(refinePrompt, sink);
            if (refineResult == null) {
                notice = "Refine pass could not be started; kept the validated draft.";
            } else if (!refineResult.success()) {
                notice = "Refine pass failed (" + refineResult.error() + "); kept the validated draft.";
            } else {
                sink.onInfo("Refine AI response complete (" + formatSeconds(refineResult.durationMillis()) + ", cost $"
                        + formatCost(refineResult.costUsd()) + "). Validating recipe...");
                sink.onPhase(ModelGenerationListener.PHASE_VALIDATING_REFINE, "Validating refined recipe and compiling mesh...", 0.82f);
                try {
                    Resolved improved = resolveRecipe(refineResult, target, saved);
                    QualityReport improvedQuality = qualityOf(improved.recipe);
                    save(target, improved.recipe);
                    finalRecipe = improved.recipe;
                    finalQuality = improvedQuality;
                    refined = true;
                    sink.onRecipeSaved(target);
                    sink.onInfo("Refine pass applied (" + improved.source() + "): " + improvedQuality.summary());
                } catch (RecipeException | IOException e) {
                    notice = "Refine pass did not yield a valid recipe (" + e.getMessage() + "); kept the validated draft.";
                }
            }
            if (notice != null) sink.onWarning(notice);
            sink.onQuality(finalQuality, true);
        }
        sink.onPhase(ModelGenerationListener.PHASE_FINALIZING, "Finalizing model recipe...", 0.92f);
        sink.onInfo("Recipe finalized: " + finalRecipe.name() + " (" + finalRecipe.parts().size() + " parts, "
                + finalQuality.triangles() + " triangles, score " + finalQuality.score() + "/100)."
                + (refined ? " Refine pass improved the model." : ""));
        return new ModelGenerationResult(true, finalRecipe, target, draftQuality, finalQuality, draftResult,
                refineResult, refined, null, notice);
    }

    private OpenCodeResult askSafe(String prompt, ModelGenerationListener listener) {
        try {
            return client.ask(prompt, listener::onAiEvent);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return OpenCodeResult.failure("OpenCode invocation interrupted", "", -1, 0L);
        } catch (IOException | RuntimeException e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return OpenCodeResult.failure("OpenCode invocation failed: " + message, "", -1, 0L);
        }
    }

    private static String formatSeconds(long millis) {
        return String.format(java.util.Locale.ROOT, "%.1fs", millis / 1000.0);
    }

    private static String formatCost(double cost) {
        return String.format(java.util.Locale.ROOT, "%.4f", cost);
    }

    private record Resolved(ModelRecipe recipe, String source) {
    }

    private static Resolved resolveRecipe(OpenCodeResult result, Path target, String previousContent) throws IOException {
        String fileError = null;
        if (Files.isRegularFile(target)) {
            String current = Files.readString(target, StandardCharsets.UTF_8);
            if (!Objects.equals(current, previousContent)) {
                try {
                    ModelRecipe recipe = ModelRecipeJson.parse(current);
                    RecipeValidator.requireValid(recipe);
                    return new Resolved(recipe, "file");
                } catch (RuntimeException e) {
                    fileError = e.getMessage();
                }
            }
        }
        String extracted = RecipeExtractor.extractRecipeJson(result.text());
        if (extracted != null) {
            try {
                ModelRecipe recipe = ModelRecipeJson.parse(extracted);
                RecipeValidator.requireValid(recipe);
                return new Resolved(recipe, "response");
            } catch (RuntimeException e) {
                throw new RecipeException("response JSON invalid: " + e.getMessage(), e);
            }
        }
        if (fileError != null) throw new RecipeException("recipe file invalid: " + fileError);
        throw new RecipeException("no updated recipe file at " + target + " and no recipe JSON in the reply");
    }

    private String save(Path target, ModelRecipe recipe) throws IOException {
        String json = ModelRecipeJson.writePretty(recipe);
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(target, json, StandardCharsets.UTF_8);
        return json;
    }

    private QualityReport qualityOf(ModelRecipe recipe) {
        return ModelQualityAnalyzer.analyze(recipe, meshBuilder.build(recipe));
    }
}
