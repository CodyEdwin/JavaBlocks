package com.javablocks.core.render;

/** Coarse hardware description used to pick an initial quality tier without native GPU queries. */
public record HardwareProfile(String rendererName, boolean mobile, int cpuCores, int maxTextureSize, int gpuMemoryHintMb) {

    public QualityTier recommendTier() {
        if (mobile) {
            return cpuCores >= 8 && maxTextureSize >= 4096 && gpuMemoryHintMb >= 4096
                    ? QualityTier.MEDIUM : QualityTier.LOW;
        }
        if (cpuCores >= 8 && maxTextureSize >= 8192 && gpuMemoryHintMb >= 6144) return QualityTier.ULTRA;
        if (cpuCores >= 6 && maxTextureSize >= 4096 && gpuMemoryHintMb >= 2048) return QualityTier.HIGH;
        if (cpuCores >= 4 && maxTextureSize >= 4096) return QualityTier.MEDIUM;
        return QualityTier.LOW;
    }
}
