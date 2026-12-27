package com.javablocks.core.render;

/**
 * Concrete render settings for a quality tier. Viewport scaling keeps the 3D scene resolution
 * independent from UI resolution, similar to Godot's viewport scaling.
 */
public record QualitySettings(
        QualityTier tier,
        float renderScale,
        boolean msaa,
        int shadowMapSize,
        int shadowCascades,
        boolean ssao,
        boolean bloom,
        int bloomIterations,
        boolean fxaa,
        boolean contactShadows,
        boolean screenSpaceReflections,
        boolean depthOfField,
        int maxDynamicLights,
        float drawDistance,
        float lodBias,
        int anisotropicFiltering,
        int textureMaxSize) {

    public static QualitySettings forTier(QualityTier tier) {
        return switch (tier) {
            case LOW -> new QualitySettings(tier, 0.75f, false, 1024, 1, false, false, 0, true, false, false, false,
                    2, 90f, 1.5f, 1, 1024);
            case MEDIUM -> new QualitySettings(tier, 0.9f, false, 2048, 2, false, true, 2, true, false, false, false,
                    4, 140f, 1.15f, 4, 2048);
            case HIGH -> new QualitySettings(tier, 1.0f, true, 2048, 4, true, true, 3, true, true, false, true,
                    8, 220f, 0.85f, 8, 4096);
            case ULTRA -> new QualitySettings(tier, 1.0f, true, 4096, 4, true, true, 4, true, true, true, true,
                    16, 320f, 0.7f, 16, 8192);
        };
    }

    /** Applies the tier to an environment; the renderer can then rebuild its framebuffers if needed. */
    public void applyTo(LightingEnvironment environment) {
        environment.shadows.enabled = shadowMapSize > 0;
        environment.shadows.mapResolution = shadowMapSize;
        environment.shadows.cascades = shadowCascades;
        environment.shadows.contactShadows = contactShadows;
        environment.shadows.maxDistance = Math.min(environment.shadows.maxDistance, drawDistance);
        environment.postProcess.bloom = bloom;
        environment.postProcess.bloomIterations = bloomIterations;
        environment.postProcess.ssao = ssao;
        environment.postProcess.fxaa = fxaa;
        environment.postProcess.screenSpaceReflections = screenSpaceReflections;
        environment.postProcess.depthOfField = depthOfField;
        environment.farClip = drawDistance;
    }
}
