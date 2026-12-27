package com.javablocks.plugins;

/** A JavaBlocks extension, discovered through {@link java.util.ServiceLoader} or loaded explicitly. */
public interface Plugin {
    String id();

    String name();

    String version();

    default void onLoad(PluginContext context) throws Exception {
    }

    default void onUnload(PluginContext context) throws Exception {
    }
}
