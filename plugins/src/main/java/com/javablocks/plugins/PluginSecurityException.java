package com.javablocks.plugins;

/** Thrown when a plugin attempts an operation without the matching {@link PluginPermission}. */
public class PluginSecurityException extends RuntimeException {
    public PluginSecurityException(String pluginId, PluginPermission permission) {
        super("Plugin '" + pluginId + "' lacks permission " + permission);
    }
}
