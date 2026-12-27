package com.javablocks.assets;

import java.util.List;

import com.javablocks.core.resource.ResourcePath;
import com.javablocks.core.signal.Signal;

/**
 * Event-driven hot reload endpoint. IDEs, file watchers or the CLI call {@link #notifyChanged} when
 * an asset file changes; the pipeline re-imports bytes, bumps the version, computes dependents and
 * notifies listeners. Failed imports keep the previous version and emit a failure event.
 */
public final class HotReloadService {
    public record ReloadEvent(ResourcePath path, int previousVersion, int newVersion, List<ResourcePath> dependents,
                              boolean success, String error) {
        public boolean changed() {
            return success && newVersion > previousVersion;
        }
    }

    private final AssetPipeline pipeline;
    private final Signal<ReloadEvent> events = new Signal<>();
    private int applied;
    private int failed;

    public HotReloadService(AssetPipeline pipeline) {
        if (pipeline == null) throw new IllegalArgumentException("pipeline required");
        this.pipeline = pipeline;
    }

    public Signal<ReloadEvent> events() {
        return events;
    }

    public int appliedCount() {
        return applied;
    }

    public int failedCount() {
        return failed;
    }

    /** Re-imports changed bytes while preserving the asset's declared dependency list. */
    public ReloadEvent notifyChanged(String rawPath, byte[] newBytes) {
        ResourcePath path = ResourcePath.of(rawPath);
        AssetRecord previous = pipeline.registry().find(path);
        int previousVersion = previous == null ? 0 : previous.version();
        List<ResourcePath> dependencies = previous == null ? List.of() : previous.dependencies();
        try {
            AssetRecord updated = pipeline.importBytes(path.toString(), newBytes, dependencies);
            applied++;
            ReloadEvent event = new ReloadEvent(path, previousVersion, updated.version(),
                    pipeline.registry().allDependentsOf(path), true, "");
            events.emit(event);
            return event;
        } catch (RuntimeException e) {
            failed++;
            ReloadEvent event = new ReloadEvent(path, previousVersion, previousVersion, List.of(), false,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            events.emit(event);
            return event;
        }
    }
}
