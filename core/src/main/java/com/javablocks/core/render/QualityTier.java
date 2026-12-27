package com.javablocks.core.render;

/** Hardware-independent graphics quality tiers, ordered from lowest to highest. */
public enum QualityTier {
    LOW,
    MEDIUM,
    HIGH,
    ULTRA;

    public QualityTier lower() {
        return this == LOW ? LOW : values()[ordinal() - 1];
    }

    public QualityTier higher() {
        return this == ULTRA ? ULTRA : values()[ordinal() + 1];
    }

    public boolean atLeast(QualityTier other) {
        return ordinal() >= other.ordinal();
    }
}
