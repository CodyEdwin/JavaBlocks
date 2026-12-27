package com.javablocks.plugins;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.plugins.sample.SampleTutorialPlugin;

class PluginManagerTest {
    private abstract static class BasePlugin implements Plugin {
        private final String id;

        BasePlugin(String id) {
            this.id = id;
        }

        @Override
        public String id() {
            return id;
        }

        @Override
        public String name() {
            return "Test " + id;
        }

        @Override
        public String version() {
            return "1.0.0";
        }
    }

    @Test
    void serviceLoaderDiscoversAndRunsSamplePlugin(@TempDir Path dataRoot) {
        List<Plugin> discovered = PluginServiceLoader.discover();
        assertTrue(discovered.stream().anyMatch(p -> p instanceof SampleTutorialPlugin));
        assertTrue(discovered.stream().anyMatch(p -> p.id().equals("com.javablocks.samples.tutorial")));

        PluginManager manager = new PluginManager(dataRoot);
        List<PluginEvent> events = new ArrayList<>();
        manager.events().connect(events::add);
        Plugin sample = discovered.stream().filter(p -> p.id().equals("com.javablocks.samples.tutorial")).findFirst().orElseThrow();
        assertTrue(manager.load(sample));
        assertTrue(manager.isLoaded(sample.id()));
        assertEquals(1, manager.loadedCount());
        assertTrue(Files.isDirectory(dataRoot.resolve(sample.id())));
        assertEquals("Tutorial Pack", manager.plugin(sample.id()).name().replace("JavaBlocks ", ""));
        assertEquals("1.0.0", manager.plugin(sample.id()).version());
        assertTrue(manager.commandNames().contains(sample.id() + ":hello", false));
        assertEquals("Hello, Ada! Build something amazing with JavaBlocks.",
                manager.executeCommand(sample.id() + ":hello", List.of("Ada")));
        assertEquals("Hello, creator! Build something amazing with JavaBlocks.",
                manager.executeCommand(sample.id() + ":hello", List.of()));
        assertEquals(1, manager.panels().size);
        PluginPanel panel = manager.panel(sample.id() + ":welcome");
        assertNotNull(panel);
        assertEquals("Tutorial Playground", panel.title());
        assertEquals(sample.id(), panel.pluginId());
        assertTrue(manager.logs().stream().anyMatch(line -> line.contains("Tutorial plugin loaded")));
        assertTrue(manager.logs().stream().anyMatch(line -> line.startsWith("[" + sample.id() + "]")));
        assertEquals(List.of("plugin.loaded"), events.stream().map(PluginEvent::topic).toList());
        assertEquals(sample.id() + ":1.0.0", events.get(0).payload());

        assertFalse(manager.load(sample), "duplicate plugin ids are rejected");
        assertTrue(manager.error(sample.id()).contains("already loaded"));
        assertFalse(manager.unload("not.loaded"));
        assertTrue(manager.unload(sample.id()));
        assertFalse(manager.isLoaded(sample.id()));
        assertEquals(0, manager.commandNames().size);
        assertEquals(0, manager.panels().size);
        assertTrue(manager.logs().stream().anyMatch(line -> line.contains("Tutorial plugin unloaded")));
        assertTrue(events.stream().anyMatch(e -> e.topic().equals("plugin.unloaded")));
        assertFalse(manager.unload(sample.id()));
        assertThrows(IllegalArgumentException.class, () -> manager.executeCommand(sample.id() + ":hello", List.of()));
        assertThrows(IllegalArgumentException.class, () -> manager.context("not.loaded"));
    }

    @Test
    void permissionsAreEnforcedAndFailedLoadsRollBack(@TempDir Path dataRoot) {
        PluginManager manager = new PluginManager(dataRoot);
        List<PluginEvent> events = new ArrayList<>();
        manager.events().connect(events::add);

        Plugin restricted = new BasePlugin("com.example.restricted") {
            @Override
            public void onLoad(PluginContext context) {
                context.registerCommand("evil", args -> "should not exist");
            }
        };
        assertFalse(manager.load(restricted, EnumSet.of(PluginPermission.LOG)));
        assertFalse(manager.isLoaded(restricted.id()));
        assertTrue(manager.error(restricted.id()).contains("REGISTER_COMMAND"));
        assertEquals(0, manager.commandNames().size);
        assertTrue(events.stream().anyMatch(e -> e.topic().equals("plugin.failed") && e.sourcePluginId().equals(restricted.id())));

        Plugin needsDirectory = new BasePlugin("com.example.dir") {
            @Override
            public void onLoad(PluginContext context) {
                context.dataDirectory();
            }
        };
        assertFalse(manager.load(needsDirectory, EnumSet.of(PluginPermission.LOG)));
        assertTrue(manager.error(needsDirectory.id()).contains("DATA_DIRECTORY"));
        assertFalse(Files.exists(dataRoot.resolve(needsDirectory.id())));

        Plugin partial = new BasePlugin("com.example.partial") {
            @Override
            public void onLoad(PluginContext context) {
                context.registerCommand("ok", args -> "ok");
                context.registerPanel("panel", "Partial Panel");
                throw new IllegalStateException("boom during load");
            }
        };
        assertFalse(manager.load(partial));
        assertEquals("boom during load", manager.error(partial.id()));
        assertFalse(manager.isLoaded(partial.id()));
        assertEquals(0, manager.commandNames().size, "command registered before failure is rolled back");
        assertEquals(0, manager.panels().size, "panel registered before failure is rolled back");
        assertFalse(manager.hasPermission(partial.id(), PluginPermission.REGISTER_COMMAND));

        Plugin unloadThrows = new BasePlugin("com.example.unload-throws") {
            @Override
            public void onLoad(PluginContext context) {
                context.registerCommand("temp", args -> "temp");
            }

            @Override
            public void onUnload(PluginContext context) {
                throw new IllegalStateException("cleanup failed");
            }
        };
        assertTrue(manager.load(unloadThrows));
        assertTrue(manager.executeCommand(unloadThrows.id() + ":temp", List.of()).equals("temp"));
        assertTrue(manager.unload(unloadThrows.id()), "unload still completes cleanup when the hook throws");
        assertFalse(manager.isLoaded(unloadThrows.id()));
        assertTrue(manager.error(unloadThrows.id()).startsWith("unload error"));
        assertEquals(0, manager.commandNames().size);
        assertEquals(0, manager.panels().size);

        Plugin emitsWithoutPermission = new BasePlugin("com.example.emitter") {
            @Override
            public void onLoad(PluginContext context) {
                context.emit("x", "y");
            }
        };
        assertFalse(manager.load(emitsWithoutPermission, EnumSet.of(PluginPermission.LOG)));
        assertTrue(manager.error(emitsWithoutPermission.id()).contains("EMIT_EVENTS"));

        Plugin invalidId = new BasePlugin("BAD ID!") {
        };
        assertFalse(manager.load(invalidId));
        assertTrue(manager.error("BAD ID!").contains("invalid plugin id"));

        // Duplicate contributions inside one plugin are rejected and isolate the plugin.
        Plugin duplicate = new BasePlugin("com.example.duplicate") {
            @Override
            public void onLoad(PluginContext context) {
                context.registerCommand("same", args -> "1");
                context.registerCommand("same", args -> "2");
            }
        };
        assertFalse(manager.load(duplicate));
        assertEquals(0, manager.commandNames().size);
        assertTrue(manager.error(duplicate.id()).contains("duplicate plugin command"));
        assertThrows(IllegalArgumentException.class, () -> manager.load(null));
    }

    @Test
    void eventsAreDeliveredToSubscribersAndCleanedUpOnUnload(@TempDir Path dataRoot) {
        PluginManager manager = new PluginManager(dataRoot);
        List<String> hostEvents = new ArrayList<>();
        manager.events().connect(e -> hostEvents.add(e.topic() + "=" + e.payload()));
        List<String> received = new ArrayList<>();
        AtomicInteger unloaded = new AtomicInteger();

        Plugin listener = new BasePlugin("com.example.listen") {
            @Override
            public void onLoad(PluginContext context) {
                context.subscribe("build.done", received::add);
                context.registerCommand("trigger", args -> {
                    context.emit("build.done", "from-command");
                    return "emitted";
                });
            }

            @Override
            public void onUnload(PluginContext context) {
                unloaded.incrementAndGet();
            }
        };
        assertTrue(manager.load(listener));
        manager.emit("build.done", "host-event");
        assertEquals(List.of("host-event"), received);
        assertEquals("emitted", manager.executeCommand(listener.id() + ":trigger", List.of()));
        assertEquals(List.of("host-event", "from-command"), received);
        assertTrue(hostEvents.contains("build.done=host-event"));
        assertTrue(hostEvents.contains("build.done=from-command"));
        assertTrue(hostEvents.stream().anyMatch(s -> s.startsWith("plugin.loaded=")));

        PluginContext context = manager.context(listener.id());
        context.log("manual log");
        assertTrue(manager.logs().contains("[" + listener.id() + "] manual log"));
        assertTrue(context.hasPermission(PluginPermission.REGISTER_COMMAND));

        assertTrue(manager.unload(listener.id()));
        assertEquals(1, unloaded.get());
        manager.emit("build.done", "after-unload");
        assertEquals(2, received.size(), "subscriptions are removed on unload");
        assertEquals("build.done=after-unload", hostEvents.get(hostEvents.size() - 1));
        assertTrue(manager.events().connectionCount() == 1);
    }
}
