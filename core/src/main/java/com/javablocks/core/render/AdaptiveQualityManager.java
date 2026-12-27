package com.javablocks.core.render;

/**
 * Dynamic resolution/quality governor with hysteresis: drops a tier after sustained slow frames,
 * and restores a tier only after a longer run of fast frames and a cooldown period.
 */
public final class AdaptiveQualityManager {
    private final QualityTier minTier;
    private final QualityTier maxTier;
    private final double targetFrameMs;
    private final double slowThresholdMs;
    private final double fastThresholdMs;
    private final int slowFramesBeforeDownshift;
    private final int fastFramesBeforeUpshift;
    private final int cooldownFrames;
    private boolean allowUpshift = true;

    private QualityTier currentTier;
    private int slowFrames;
    private int fastFrames;
    private int framesSinceChange;
    private double smoothedFrameMs;

    public AdaptiveQualityManager(QualityTier startTier, double targetFps) {
        this(startTier, QualityTier.LOW, QualityTier.ULTRA, targetFps, 1.25, 0.65, 45, 300, 120);
    }

    public AdaptiveQualityManager(QualityTier startTier, QualityTier minTier, QualityTier maxTier, double targetFps,
                                  double slowRatio, double fastRatio, int slowFramesBeforeDownshift,
                                  int fastFramesBeforeUpshift, int cooldownFrames) {
        if (minTier.ordinal() > maxTier.ordinal()) throw new IllegalArgumentException("minTier must be <= maxTier");
        if (startTier.ordinal() < minTier.ordinal()) startTier = minTier;
        if (startTier.ordinal() > maxTier.ordinal()) startTier = maxTier;
        if (targetFps <= 0 || slowFramesBeforeDownshift <= 0 || fastFramesBeforeUpshift <= 0 || cooldownFrames < 0) {
            throw new IllegalArgumentException("invalid adaptive quality parameters");
        }
        this.currentTier = startTier;
        this.minTier = minTier;
        this.maxTier = maxTier;
        this.targetFrameMs = 1000.0 / targetFps;
        this.slowThresholdMs = this.targetFrameMs * slowRatio;
        this.fastThresholdMs = this.targetFrameMs * fastRatio;
        this.slowFramesBeforeDownshift = slowFramesBeforeDownshift;
        this.fastFramesBeforeUpshift = fastFramesBeforeUpshift;
        this.cooldownFrames = cooldownFrames;
    }

    /** Feeds one measured frame duration. Returns true when the tier changed. */
    public boolean onFrame(double frameTimeMs) {
        if (!Double.isFinite(frameTimeMs) || frameTimeMs < 0) return false;
        smoothedFrameMs = smoothedFrameMs == 0.0 ? frameTimeMs : smoothedFrameMs * 0.9 + frameTimeMs * 0.1;
        framesSinceChange++;
        if (smoothedFrameMs > slowThresholdMs) {
            slowFrames++;
            fastFrames = 0;
        } else if (smoothedFrameMs < fastThresholdMs) {
            fastFrames++;
            slowFrames = 0;
        } else {
            slowFrames = 0;
            fastFrames = 0;
        }

        if (slowFrames >= slowFramesBeforeDownshift && currentTier.ordinal() > minTier.ordinal()) {
            currentTier = currentTier.lower();
            resetCounters();
            return true;
        }
        if (allowUpshift && fastFrames >= fastFramesBeforeUpshift && framesSinceChange >= cooldownFrames
                && currentTier.ordinal() < maxTier.ordinal()) {
            currentTier = currentTier.higher();
            resetCounters();
            return true;
        }
        return false;
    }

    private void resetCounters() {
        slowFrames = 0;
        fastFrames = 0;
        framesSinceChange = 0;
        smoothedFrameMs = 0.0;
    }

    public QualityTier currentTier() {
        return currentTier;
    }

    public QualitySettings currentSettings() {
        return QualitySettings.forTier(currentTier);
    }

    public double smoothedFrameMs() {
        return smoothedFrameMs;
    }

    public boolean isAllowUpshift() {
        return allowUpshift;
    }

    /** Disable to avoid oscillation on thermal-constrained devices. */
    public void setAllowUpshift(boolean allowUpshift) {
        this.allowUpshift = allowUpshift;
    }

    public int slowFramesBeforeDownshift() {
        return slowFramesBeforeDownshift;
    }

    public int fastFramesBeforeUpshift() {
        return fastFramesBeforeUpshift;
    }
}
