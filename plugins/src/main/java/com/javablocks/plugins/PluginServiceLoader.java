package com.javablocks.plugins;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;

/** Discovers plugins on the classpath via {@link ServiceLoader} ({@code META-INF/services}). */
public final class PluginServiceLoader {
    private PluginServiceLoader() {
    }

    public static List<Plugin> discover() {
        return discover(PluginServiceLoader.class.getClassLoader());
    }

    public static List<Plugin> discover(ClassLoader classLoader) {
        List<Plugin> plugins = new ArrayList<>();
        for (Plugin plugin : ServiceLoader.load(Plugin.class, classLoader)) plugins.add(plugin);
        return List.copyOf(plugins);
    }
}
