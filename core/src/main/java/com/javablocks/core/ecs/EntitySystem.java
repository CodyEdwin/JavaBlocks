package com.javablocks.core.ecs;

/** Batch logic operating on a {@link World}. Lower priority values run first. */
public interface EntitySystem {
    void update(World world, float delta);

    default int priority() {
        return 0;
    }
}
