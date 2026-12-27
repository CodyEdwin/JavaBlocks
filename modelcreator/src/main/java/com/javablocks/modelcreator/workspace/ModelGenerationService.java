package com.javablocks.modelcreator.workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.javablocks.modelcreator.opencode.ModelAiGenerator;
import com.javablocks.modelcreator.opencode.ModelGenerationListener;
import com.javablocks.modelcreator.opencode.ModelGenerationResult;
import com.javablocks.modelcreator.opencode.OpenCodeClient;

/**
 * High-level "prompt -> AI -> model" flow: chooses the target recipe path, runs the OpenCode draft
 * and AAA refine passes, and stores the result under a stable slug derived from the generated name.
 */
public final class ModelGenerationService {
    private final ModelWorkspace workspace;
    private final OpenCodeClient client;
    private final boolean refineByDefault;

    public ModelGenerationService(ModelWorkspace workspace, OpenCodeClient client, boolean refineByDefault) {
        if (workspace == null) throw new IllegalArgumentException("workspace required");
        if (client == null) throw new IllegalArgumentException("client required");
        this.workspace = workspace;
        this.client = client;
        this.refineByDefault = refineByDefault;
    }

    public ModelGenerationResult generate(String prompt, String nameHint) {
        return generate(prompt, nameHint, refineByDefault);
    }

    public ModelGenerationResult generate(String prompt, String nameHint, boolean refine) {
        return generate(prompt, nameHint, refine, ModelGenerationListener.noop());
    }

    /**
     * Runs the full generation flow with live callbacks on {@code listener}. The listener's
     * {@code onComplete} is invoked exactly once for normal completion (success or structured
     * failure) after any auto-rename has determined the final recipe file.
     */
    public ModelGenerationResult generate(String prompt, String nameHint, boolean refine, ModelGenerationListener listener) {
        if (prompt == null || prompt.isBlank()) throw new IllegalArgumentException("prompt required");
        ModelGenerationListener sink = listener == null ? ModelGenerationListener.noop() : listener;
        boolean autoName = nameHint == null || nameHint.isBlank();
        String initialSlug = autoName ? ModelWorkspace.suggestSlugFromPrompt(prompt) : ModelWorkspace.slugify(nameHint);
        Path target = workspace.recipePath(initialSlug);
        sink.onInfo("Model name hint: " + (autoName ? "(auto from recipe name)" : nameHint.trim())
                + " | initial slug: " + initialSlug);
        ModelAiGenerator generator = new ModelAiGenerator(client, workspace.root());
        ModelGenerationResult result = generator.generate(target, prompt, refine, sink);
        ModelGenerationResult finalResult = result;
        if (result.success() && autoName) {
            String actualSlug = ModelWorkspace.slugify(result.recipe().name());
            if (!actualSlug.equals(initialSlug)) {
                String finalSlug = uniqueSlug(actualSlug, initialSlug);
                if (!finalSlug.equals(initialSlug)) {
                    try {
                        Path actualFile = workspace.saveRecipe(finalSlug, result.recipe());
                        if (!actualFile.equals(target)) Files.deleteIfExists(target);
                        sink.onInfo("Auto-named model saved as '" + finalSlug + "' (" + actualFile + ")");
                        finalResult = new ModelGenerationResult(true, result.recipe(), actualFile, result.draftQuality(),
                                result.finalQuality(), result.draftResult(), result.refineResult(), result.refined(), null,
                                result.notice());
                    } catch (IOException e) {
                        sink.onWarning("Could not rename generated model to '" + finalSlug + "': " + e.getMessage());
                    }
                }
            }
        }
        if (!finalResult.success()) sink.onPhase(ModelGenerationListener.PHASE_FAILED,
                "Generation failed: " + finalResult.error(), 1f);
        sink.onComplete(finalResult);
        return finalResult;
    }

    private String uniqueSlug(String desired, String avoid) {
        if (desired.equals(avoid) || !Files.exists(workspace.recipePath(desired))) return desired;
        for (int i = 2; i < 1000; i++) {
            String suffix = "-" + i;
            String base = desired.length() + suffix.length() > 64 ? desired.substring(0, 64 - suffix.length()) : desired;
            base = base.replaceAll("-+$", "");
            String candidate = base + suffix;
            if (!candidate.equals(avoid) && !Files.exists(workspace.recipePath(candidate))) return candidate;
        }
        return desired;
    }
}
