package com.javablocks.plugins.sample;

import java.util.List;

import com.javablocks.plugins.Plugin;
import com.javablocks.plugins.PluginContext;

/** Example plugin loaded via ServiceLoader; registers a greeting command and a welcome panel. */
public final class SampleTutorialPlugin implements Plugin {
    @Override
    public String id() {
        return "com.javablocks.samples.tutorial";
    }

    @Override
    public String name() {
        return "JavaBlocks Tutorial Pack";
    }

    @Override
    public String version() {
        return "1.0.0";
    }

    @Override
    public void onLoad(PluginContext context) {
        context.log("Tutorial plugin loaded from " + context.dataDirectory().getFileName());
        context.registerCommand("hello", args -> {
            String who = args == null || args.isEmpty() ? "creator" : String.join(" ", args);
            return "Hello, " + who + "! Build something amazing with JavaBlocks.";
        });
        context.registerPanel("welcome", "Tutorial Playground");
    }

    @Override
    public void onUnload(PluginContext context) {
        context.log("Tutorial plugin unloaded");
    }
}
