package com.javablocks.plugins;

/** Capabilities granted to a plugin when the host loads it. Access is denied by default outside the set. */
public enum PluginPermission {
    LOG,
    REGISTER_COMMAND,
    REGISTER_EDITOR_PANEL,
    DATA_DIRECTORY,
    SUBSCRIBE_EVENTS,
    EMIT_EVENTS
}
