package com.javablocks.core.scene;

/**
 * Hook for engine-provided node types. Rendering and gameplay node classes register themselves here;
 * keeping this class separate lets the core foundation compile and test independently.
 */
final class BuiltInNodes {
    private BuiltInNodes() {
    }

    static void registerAll(NodeRegistry registry) {
        // Core foundation only needs the base Node. Higher-level core packages register optional types
        // through NodeRegistry.defaultRegistry() extensions (see JavaBlocksNodes).
    }
}
