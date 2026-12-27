package com.javablocks.plugins;

/** Descriptor for a plugin-contributed editor panel. */
public record PluginPanel(String id, String title, String pluginId) {
}
