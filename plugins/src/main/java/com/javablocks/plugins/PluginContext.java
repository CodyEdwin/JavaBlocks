package com.javablocks.plugins;

import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sandboxed host surface passed to plugins. Every operation checks the plugin's granted permissions;
 * registered names are namespaced with the plugin id and data lives in a per-plugin directory.
 */
public interface PluginContext {
    String pluginId();

    boolean hasPermission(PluginPermission permission);

    void log(String message);

    Path dataDirectory();

    void registerCommand(String name, PluginCommand command);

    void registerPanel(String id, String title);

    void subscribe(String topic, Consumer<String> listener);

    void emit(String topic, String payload);
}
