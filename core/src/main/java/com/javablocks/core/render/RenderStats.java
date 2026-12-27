package com.javablocks.core.render;

/** Immutable per-frame render statistics exposed to the profiler, Studio HUD and benchmarks. */
public record RenderStats(
        int renderedMeshes,
        int submittedMeshes,
        int culledMeshes,
        int shadowCasters,
        int drawCalls,
        int triangles,
        int transparentMeshes,
        boolean hdrFramebuffer,
        boolean shadowPass,
        boolean bloomPass,
        QualityTier quality) {
}
