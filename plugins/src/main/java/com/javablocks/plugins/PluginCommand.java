package com.javablocks.plugins;

import java.util.List;

/** Command callable in the Studio console or {@code jb plugin run <plugin>:<command>}. */
@FunctionalInterface
public interface PluginCommand {
    String execute(List<String> arguments);
}
