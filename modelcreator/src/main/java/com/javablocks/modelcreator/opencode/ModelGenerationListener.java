package com.javablocks.modelcreator.opencode;

import java.nio.file.Path;

import com.javablocks.modelcreator.mesh.QualityReport;

/**
 * Live progress callbacks for an AI model generation run. All methods are invoked on the
 * generation/reader thread, so UI callers must marshal updates to their UI thread. Implementations
 * should be fast and non-blocking.
 */
public interface ModelGenerationListener {
    /** Phase id constants passed to {@link #onPhase(String, String, float)}. */
    String PHASE_PREPARING = "preparing";
    String PHASE_DRAFTING = "drafting";
    String PHASE_VALIDATING_DRAFT = "validating-draft";
    String PHASE_REFINING = "refining";
    String PHASE_VALIDATING_REFINE = "validating-refine";
    String PHASE_FINALIZING = "finalizing";
    String PHASE_FAILED = "failed";

    /** Called when generation enters a new phase; {@code progress} is an approximate 0..1 fraction. */
    default void onPhase(String phaseId, String label, float progress) {
    }

    /** Streamed OpenCode event (assistant text delta/replacement, tool activity, step metadata, errors). */
    default void onAiEvent(AiStreamEvent event) {
    }

    /** Human-readable milestone or informational message. */
    default void onInfo(String message) {
    }

    /** Non-fatal warning (for example a failed refine pass that kept the validated draft). */
    default void onWarning(String message) {
    }

    /** Quality analysis for the draft ({@code finalPass=false}) or the final recipe ({@code finalPass=true}). */
    default void onQuality(QualityReport report, boolean finalPass) {
    }

    /** Recipe file was written on disk. */
    default void onRecipeSaved(Path recipeFile) {
    }

    /** Generation finished (success or failure); emitted once by {@code ModelGenerationService}. */
    default void onComplete(ModelGenerationResult result) {
    }

    /** No-op listener. */
    static ModelGenerationListener noop() {
        return NOOP;
    }

    ModelGenerationListener NOOP = new ModelGenerationListener() {
    };
}
