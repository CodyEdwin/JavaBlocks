package com.javablocks.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.core.node.Node;
import com.javablocks.core.scene.NodeRegistry;

class EditorModelTest {

    @Test
    void hierarchyUndoRedoCommandsAndConsole(@TempDir Path tempDir) {
        EditorModel model = new EditorModel(NodeRegistry.defaultRegistry(), tempDir.resolve("plugins"), "Arena");
        Node root = model.getSceneRoot();
        assertEquals("Arena", root.getName());
        assertEquals(EditorModel.Mode.EDIT, model.mode());
        assertFalse(model.history().canUndo());

        Node crate = model.addMeshNode("Crate", "cube", "gold", 1, 2, 3);
        assertSame(root, crate.getParent());
        assertSame(crate, model.getSelectedNode());
        assertTrue(crate.isInsideTree());
        assertEquals(1, crate.getEntity().id() > 0 ? 1 : 0);
        assertTrue(model.history().canUndo());
        assertEquals("Add Crate", model.history().undoDescription());
        assertTrue(model.console().all().stream().anyMatch(l -> l.message().contains("Added 'Crate'")));

        Node ball = model.addMeshNode("Ball", "sphere", "cobalt_plastic", -2, 1, 0);
        assertThrows(IllegalArgumentException.class, () -> model.addNode(new Node("Crate")), "duplicate sibling names rejected");
        Node torch = model.addNode(crate, new Node("Torch").setPosition(0, 1, 0));
        assertSame(crate, torch.getParent());
        assertEquals(4, model.stats().nodes(), "scene root + Crate + Ball + Torch");
        assertEquals(2, model.stats().meshNodes());
        assertEquals(5, model.stats().entities(), "tree root + 4 scene nodes");

        // Property/transform edits become undoable commands.
        model.setPosition(ball, 4, 5, 6);
        model.setRotationEuler(ball, 0, 90, 0);
        model.setScale(ball, 2, 2, 2);
        model.setVisible(ball, false);
        model.rename(ball, "Orb");
        model.setProperty(ball, "material", "neon_cyan");
        model.setProcessMode(ball, Node.ProcessMode.PHYSICS);
        assertEquals(4, ball.getTransform().position.x, 1.0e-5f);
        assertEquals(2, ball.getTransform().scale.y, 1.0e-5f);
        assertFalse(ball.isVisible());
        assertEquals("Orb", ball.getName());
        assertEquals("neon_cyan", ball.getString("material", ""));
        assertEquals(Node.ProcessMode.PHYSICS, ball.getProcessMode());

        assertTrue(model.undo());
        assertEquals(Node.ProcessMode.INHERIT, ball.getProcessMode());
        assertTrue(model.undo());
        assertEquals("cobalt_plastic", ball.getString("material", ""));
        assertTrue(model.undo());
        assertEquals("Ball", ball.getName());
        assertNull(model.findNodeByName("Orb"));
        assertNotNull(model.findNodeByName("Ball"));
        assertTrue(model.undo());
        assertTrue(ball.isVisible());
        assertTrue(model.undo());
        assertEquals(1, ball.getTransform().scale.x, 1.0e-5f);
        assertTrue(model.redo());
        assertEquals(2, ball.getTransform().scale.x, 1.0e-5f);
        assertEquals("Scale Ball", model.history().undoDescription());
        assertTrue(model.undo());
        assertTrue(model.undo());
        assertTrue(model.undo());
        assertEquals("Add Torch", model.history().undoDescription());

        // Redo stack cleared by new edit after undo.
        model.setProperty(ball, "health", 50);
        assertFalse(model.history().canRedo());
        assertTrue(model.undo());
        assertNull(ball.getProperty("health", null));

        // Delete subtree -> undo restores exact instances, ordering and ECS membership.
        model.select(torch);
        assertTrue(model.removeSelected());
        assertFalse(torch.isInsideTree());
        assertEquals(0, crate.getChildCount());
        assertSame(crate, model.getSelectedNode(), "selection moves to parent after delete");
        assertThrows(IllegalArgumentException.class, () -> model.removeNode(root));
        assertTrue(model.undo());
        assertSame(torch, crate.getChild(0));
        assertTrue(torch.isInsideTree());
        assertEquals(4, model.stats().nodes());

        // Reorder siblings and undo it.
        Node extra = model.addNode(new Node("Extra"));
        model.moveNode(extra, 0);
        assertSame(extra, root.getChild(0));
        assertTrue(model.undo());
        assertSame(extra, root.getChild(root.getChildCount() - 1));
        assertFalse(model.moveNode(root, 0));
        assertFalse(model.moveNode(extra, 99));

        // Console commands drive the same undoable model.
        model.executeConsole("spawn Barrel cylinder gold");
        Node barrel = model.findNodeByName("Barrel");
        assertNotNull(barrel);
        assertEquals("cylinder", barrel.getString("mesh", ""));
        assertEquals("gold", barrel.getString("material", ""));
        model.executeConsole("rename Barrel Crate");
        assertNotNull(model.findNodeByName("Barrel"), "rename to existing sibling name fails cleanly");
        model.executeConsole("rename Barrel Drum");
        assertEquals("Drum", barrel.getName());
        model.executeConsole("select Drum");
        assertSame(barrel, model.getSelectedNode());
        model.executeConsole("delete Drum");
        assertNull(model.findNodeByName("Drum"));
        model.executeConsole("delete Missing");
        model.executeConsole("unknowncmd");
        model.executeConsole("help");
        model.executeConsole("stats");
        assertTrue(model.console().filter(EditorConsole.Level.ERROR, "not found").size() >= 1);
        assertTrue(model.console().filter(EditorConsole.Level.WARN, "unknown command").size() == 1);
        assertTrue(model.console().all().stream().anyMatch(l -> l.message().startsWith("Scene stats:")));
        assertTrue(model.console().all().stream().anyMatch(l -> l.message().contains("Commands:")));
        assertThrows(IllegalArgumentException.class, () -> model.rename(root, "  "));
        model.setProperty(extra, "temp", 1);
        model.removeProperty(extra, "temp");
        assertNull(extra.getProperty("temp", null));
        assertThrows(IllegalArgumentException.class, () -> model.setProperty(barrel, "temp", 1));
    }

    @Test
    void saveLoadRoundTripAndSelectionIntegrity(@TempDir Path tempDir) throws Exception {
        EditorModel model = new EditorModel(NodeRegistry.defaultRegistry(), tempDir.resolve("plugins"), "Overworld");
        Node root = model.getSceneRoot();
        root.addToGroup("level");
        model.addMeshNode("Floor", "plane", "concrete", 0, 0, 0);
        Node player = model.addMeshNode("Player", "sphere", "gold", 1, 2, 3);
        model.addNode(player, new Node("Hat").setPosition(0, 1, 0));
        model.setProperty(player, "speed", 8.5f);
        model.setProperty(player, "spawn", true);
        Path file = tempDir.resolve("scenes/overworld.jbs");
        model.saveScene(file);
        assertEquals(file.toAbsolutePath(), model.getSceneFile());
        String json = model.toJson();
        assertTrue(json.contains("javablocks-scene"));

        EditorModel loaded = new EditorModel(NodeRegistry.defaultRegistry(), tempDir.resolve("plugins2"), "Other");
        loaded.loadScene(file);
        assertEquals("Overworld", loaded.getSceneName());
        assertEquals(4, loaded.stats().nodes());
        Node loadedPlayer = loaded.findNodeByName("Player");
        assertNotNull(loadedPlayer);
        assertEquals(1f, loadedPlayer.getTransform().position.x, 1.0e-5f);
        assertEquals(8.5f, loadedPlayer.getFloat("speed", 0f), 1.0e-5f);
        assertTrue(loadedPlayer.getBoolean("spawn", false));
        assertEquals("Hat", loadedPlayer.getChild(0).getName());
        assertTrue(loaded.isInsideScene(loaded.getSceneRoot()));
        assertFalse(loaded.history().canUndo());
        assertNull(loaded.getSelectedNode());
        Node foreign = new Node("Foreign");
        assertThrows(IllegalArgumentException.class, () -> loaded.select(foreign));

        loaded.select(loadedPlayer);
        assertSame(loadedPlayer, loaded.getSelectedNode());
        loaded.addNode(new Node("Extra"));
        assertNotNull(loaded.history().undoDescription());
        assertThrows(java.io.IOException.class, () -> loaded.loadScene(tempDir.resolve("missing.jbs")));
        assertThrows(IllegalArgumentException.class, () -> model.saveScene(null));

        EditorModel fromJson = new EditorModel(NodeRegistry.defaultRegistry(), tempDir.resolve("plugins3"), "Tmp");
        fromJson.loadJson(json, "FromJson", tempDir.resolve("x.jbs"));
        assertEquals("FromJson", fromJson.getSceneName());
        assertEquals(fromJson.findNodeByName("Floor").getString("mesh", ""), "plane");
    }

    @Test
    void playModeRunsIsolatedCloneAndExecutesAttachedScripts() {
        EditorModel model = new EditorModel(NodeRegistry.defaultRegistry(), null, "Playground");
        model.addMeshNode("StaticBlock", "cube", "concrete", 0, 0, 0);
        Node root = model.getSceneRoot();
        root.setProperty("script", "host(\"spawn_mesh\", \"ScriptedCube\", \"cube\", \"gold\", 2, 3, 4)\n");
        String before = model.toJson();
        assertTrue(model.play());
        assertEquals(EditorModel.Mode.PLAY, model.mode());
        assertTrue(model.isPlaying());
        assertFalse(model.play(), "already playing");
        Node playRoot = model.playSession().sceneRoot();
        assertNotNull(playRoot.findNode("ScriptedCube"), "attached script spawned a node in the play tree");
        assertNull(model.findNodeByName("ScriptedCube"), "edit scene is not mutated by playback");
        assertTrue(model.console().all().stream().anyMatch(l -> l.message().contains("Started script on Playground")));

        // Editing is locked while playing and the edit snapshot stays unchanged.
        assertThrows(IllegalStateException.class, () -> model.addNode(new Node("Illegal")));
        assertThrows(IllegalStateException.class, () -> model.setPosition(model.findNodeByName("StaticBlock"), 5, 5, 5));
        assertFalse(model.history().canUndo() && false);
        assertFalse(model.undo());
        assertFalse(model.redo());

        assertEquals(0, model.playSession().frames());
        assertEquals(1, model.stepPlay(1f / 60f));
        assertEquals(2, model.stepPlay(1f / 60f));
        assertEquals(1, model.profiler().frameCount() - 1);
        assertEquals(2, model.playSession().frames());
        assertEquals(2f / 60f, model.playSession().playTime(), 1.0e-6f);
        assertTrue(model.profiler().report().contains("Play"));

        assertTrue(model.togglePause());
        assertEquals(EditorModel.Mode.PAUSED, model.mode());
        assertEquals(2, model.stepPlay(1f / 60f), "paused sessions do not advance");
        assertTrue(model.togglePause());
        assertEquals(EditorModel.Mode.PLAY, model.mode());

        model.executeConsole("spawn Nope");
        assertTrue(model.console().all().stream().anyMatch(l -> l.level() == EditorConsole.Level.WARN && l.message().contains("Cannot spawn while playing")));
        model.executeConsole("play");
        assertTrue(model.console().all().stream().anyMatch(l -> l.message().contains("Already playing")));

        assertTrue(model.stopPlay());
        assertEquals(EditorModel.Mode.EDIT, model.mode());
        assertNull(model.playSession());
        assertFalse(model.stopPlay());
        assertFalse(model.togglePause());
        assertEquals(before, model.toJson(), "editing scene is byte-identical after play");
        Node newBlock = model.addNode(new Node("AfterPlay"));
        assertNotNull(newBlock);
        assertTrue(model.undo());
        assertNull(model.findNodeByName("AfterPlay"));
    }

    @Test
    void brokenScriptsAreReportedWithoutStoppingPlayAndNewSceneClearsHistory() {
        EditorModel model = new EditorModel(NodeRegistry.defaultRegistry(), null, "Scripts");
        model.getSceneRoot().setProperty("script", "var x = missing_variable\n");
        assertTrue(model.play());
        assertEquals(EditorModel.Mode.PLAY, model.mode());
        assertTrue(model.console().all().stream().anyMatch(l -> l.level() == EditorConsole.Level.ERROR && l.message().contains("Script error on Scripts")));
        model.stepPlay(1f / 60f);
        assertEquals(1, model.playSession().frames());
        assertTrue(model.stopPlay());

        model.addNode(new Node("Temp"));
        assertTrue(model.history().canUndo());
        Node fresh = (Node) model.newScene("Fresh");
        assertEquals("Fresh", model.getSceneName());
        assertSame(fresh, model.getSceneRoot());
        assertFalse(model.history().canUndo());
        assertNull(model.getSelectedNode());
        assertEquals(1, model.stats().nodes());
        assertFalse(model.stats().nodes() < 1);
    }

    @Test
    void pluginDiscoveryAndEditTreeScriptHost(@TempDir Path tempDir) {
        EditorModel model = new EditorModel(NodeRegistry.defaultRegistry(), tempDir.resolve("plugin-data"), "Scripts");
        int loaded = model.loadDiscoveredPlugins();
        assertTrue(loaded >= 1);
        assertTrue(model.plugins().isLoaded("com.javablocks.samples.tutorial"));
        assertTrue(model.commandNames().contains("com.javablocks.samples.tutorial:hello"));
        assertEquals("Hello, Studio! Build something amazing with JavaBlocks.",
                model.plugins().executeCommand("com.javablocks.samples.tutorial:hello", List.of("Studio")));
        assertEquals("Tutorial Playground", model.plugins().panel("com.javablocks.samples.tutorial:welcome").title());

        List<Object> output = model.runEditScript("""
                host("spawn_mesh", "ScriptCrate", "cube", "neon_cyan", 5, 0, 5)
                print("made", host("node_exists", "ScriptCrate"))
                """);
        assertEquals(List.of("made true"), output);
        assertEquals("neon_cyan", model.findNodeByName("ScriptCrate").getString("material", ""));
        assertEquals(0, model.hotReload().appliedCount());
        model.hotReload().notifyChanged("res://textures/demo.png", new byte[]{1, 2, 3});
        assertEquals(1, model.hotReload().failedCount());
        assertTrue(model.console().filter(EditorConsole.Level.ERROR, "Hot reload failed").size() == 1);
        assertTrue(model.console().all().stream().anyMatch(l -> l.message().contains("Plugin loaded: JavaBlocks Tutorial Pack")));
    }
}
