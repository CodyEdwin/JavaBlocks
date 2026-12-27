package com.javablocks.plugins;

/** Event emitted on the host plugin bus. */
public record PluginEvent(String topic, String payload, String sourcePluginId) {
}
