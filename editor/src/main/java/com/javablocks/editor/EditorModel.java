package com.javablocks.editor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.javablocks.assets.AssetPipeline;
import com.javablocks.assets.AssetRegistry;
import com.javablocks.assets.HotReloadService;
import com.javablocks.core.debug.Profiler;
import com.javablocks.core.math.Transform3D;
import com.javablocks.core.node.Node;
import com.javablocks.core.node.SceneTree;
import com.javablocks.core.scene.NodeRegistry;
import com.javablocks.core.scene.SceneSerializer;
import com.javablocks.core.script.JbScript;
import com.javablocks.core.script.SceneScriptHost;
import com.javablocks.plugins.Plugin;
import com.javablocks.plugins.PluginManager;
import com.javablocks.plugins.PluginServiceLoader;

/**
 * Headless JavaBlocks Studio model: scene hierarchy editing with full undo/redo, inspector edits,
 * console scripting, save/load, isolated play sessions, profiler integration and plugin/hot-reload
 * hooks. The Scene2D Studio application binds directly to this class; tests exercise it headlessly.
 */
public final class EditorModel {
    public enum Mode { EDIT, PLAY, PAUSED }

    public record SceneStats(int nodes, int meshNodes, int scriptNodes, long entities) {
    }

    private final NodeRegistry registry;
    private final UndoRedoStack history = new UndoRedoStack();
    private final EditorConsole console = new EditorConsole();
    private final SceneTree editTree = new SceneTree();
    private final AssetRegistry assetRegistry = new AssetRegistry();
    private final AssetPipeline assets = new AssetPipeline(assetRegistry);
    private final HotReloadService hotReload = new HotReloadService(assets);
    private final PluginManager plugins;
    private final Profiler profiler = new Profiler();

    private Node sceneRoot;
    private Node selected;
    private String sceneName = "Untitled";
    private Path sceneFile;
    private Mode mode = Mode.EDIT;
    private PlaySession playSession;
    private int revision;

    public EditorModel() {
        this(NodeRegistry.defaultRegistry());
    }

    public EditorModel(NodeRegistry registry) {
        this(registry, null, null);
    }

    public EditorModel(NodeRegistry registry, Path pluginDataRoot, String initialSceneName) {
        this.registry = Objects.requireNonNull(registry, "registry");
        Path dataRoot = pluginDataRoot != null ? pluginDataRoot
                : Path.of(System.getProperty("java.io.tmpdir"), "javablocks-studio-" + UUID.randomUUID());
        this.plugins = new PluginManager(dataRoot);
        hotReload.events().connect(event -> {
            if (event.success()) {
                console.info("Hot reloaded " + event.path() + " -> v" + event.newVersion()
                        + (event.dependents().isEmpty() ? "" : " (dependents: " + event.dependents().size() + ")"));
            } else {
                console.error("Hot reload failed for " + event.path() + ": " + event.error());
            }
        });
        newScene(initialSceneName == null || initialSceneName.isBlank() ? "Scene" : initialSceneName);
    }

    // ---- Accessors -----------------------------------------------------------------------------

    public NodeRegistry registry() {
        return registry;
    }

    public UndoRedoStack history() {
        return history;
    }

    public EditorConsole console() {
        return console;
    }

    public AssetRegistry assetRegistry() {
        return assetRegistry;
    }

    public AssetPipeline assets() {
        return assets;
    }

    public HotReloadService hotReload() {
        return hotReload;
    }

    public PluginManager plugins() {
        return plugins;
    }

    public Profiler profiler() {
        return profiler;
    }

    public SceneTree editTree() {
        return editTree;
    }

    public Node getSceneRoot() {
        return sceneRoot;
    }

    public String getSceneName() {
        return sceneName;
    }

    public Path getSceneFile() {
        return sceneFile;
    }

    public Node getSelectedNode() {
        return selected;
    }

    public Mode mode() {
        return mode;
    }

    public boolean isPlaying() {
        return mode != Mode.EDIT;
    }

    public int revision() {
        return revision;
    }

    public PlaySession playSession() {
        return playSession;
    }

    // ---- Scene lifecycle -----------------------------------------------------------------------

    public Node newScene(String name) {
        if (mode != Mode.EDIT) stopPlay();
        Node root = new Node(name == null || name.isBlank() ? "Scene" : name.trim());
        editTree.setCurrentScene(root);
        sceneRoot = root;
        sceneName = root.getName();
        sceneFile = null;
        selected = null;
        history.clear();
        revision++;
        profiler.reset();
        console.info("New scene '" + sceneName + "'");
        return root;
    }

    public void saveScene(Path file) throws IOException {
        requireEditMode();
        if (file == null) throw new IllegalArgumentException("file required");
        SceneSerializer.save(file, sceneRoot, registry);
        sceneFile = file.toAbsolutePath();
        sceneName = sceneRoot.getName();
        console.info("Saved scene to " + sceneFile);
    }

    public void loadScene(Path file) throws IOException {
        if (file == null) throw new IllegalArgumentException("file required");
        if (mode != Mode.EDIT) stopPlay();
        Node loaded = SceneSerializer.load(file, registry);
        editTree.setCurrentScene(loaded);
        sceneRoot = loaded;
        sceneName = loaded.getName();
        sceneFile = file.toAbsolutePath();
        selected = null;
        history.clear();
        revision++;
        console.info("Loaded scene from " + sceneFile);
    }

    public String toJson() {
        return SceneSerializer.toJson(sceneRoot, registry);
    }

    public void loadJson(String json, String name, Path file) {
        Objects.requireNonNull(json, "json");
        if (mode != Mode.EDIT) stopPlay();
        Node loaded = SceneSerializer.fromJson(json, registry);
        editTree.setCurrentScene(loaded);
        sceneRoot = loaded;
        sceneName = name == null || name.isBlank() ? loaded.getName() : name;
        sceneFile = file;
        selected = null;
        history.clear();
        revision++;
    }

    // ---- Hierarchy editing ---------------------------------------------------------------------

    public void select(Node node) {
        if (node == null) {
            selected = null;
            return;
        }
        if (node != sceneRoot && !isInsideScene(node)) throw new IllegalArgumentException("Node is not part of the edited scene");
        selected = node;
    }

    public Node addNode(Node node) {
        return addNode(sceneRoot, node);
    }

    public Node addNode(Node parent, Node node) {
        requireEditMode();
        if (parent == null || node == null) throw new IllegalArgumentException("parent and node required");
        if (!isInsideScene(parent)) throw new IllegalArgumentException("Parent is not part of the edited scene");
        if (node == sceneRoot || node.getParent() != null) throw new IllegalArgumentException("Node is already attached");
        validateNewName(parent, node.getName(), null);
        int index = parent.getChildCount();
        history.execute(new AddNodeCommand(parent, node, index));
        selected = node;
        revision++;
        console.info("Added '" + node.getName() + "' under '" + parent.getName() + "'");
        return node;
    }

    public Node addMeshNode(String name, String mesh, String material, float x, float y, float z) {
        Node node = new Node(name).setPosition(x, y, z);
        node.setProperty("mesh", mesh);
        node.setProperty("material", material);
        return addNode(node);
    }

    public boolean removeNode(Node node) {
        requireEditMode();
        if (node == null || node == sceneRoot) throw new IllegalArgumentException("Scene root cannot be removed");
        if (!isInsideScene(node) || node.getParent() == null) throw new IllegalArgumentException("Node is not part of the edited scene");
        Node parent = node.getParent();
        history.execute(new RemoveNodeCommand(parent, node));
        if (selected == node || (selected != null && isDescendant(selected, node))) selected = parent;
        revision++;
        console.info("Deleted '" + node.getName() + "'");
        return true;
    }

    public boolean removeSelected() {
        if (selected == null || selected == sceneRoot) return false;
        return removeNode(selected);
    }

    public boolean moveNode(Node node, int newIndex) {
        requireEditMode();
        if (node == null || node == sceneRoot || node.getParent() == null) return false;
        Node parent = node.getParent();
        int oldIndex = parent.getChildren().indexOf(node, true);
        if (newIndex < 0 || newIndex >= parent.getChildCount() || newIndex == oldIndex) return false;
        history.execute(new LambdaCommand("Reorder " + node.getName(),
                () -> parent.insertChild(newIndex, node),
                () -> parent.insertChild(oldIndex, node)));
        revision++;
        return true;
    }

    // ---- Inspector edits -----------------------------------------------------------------------

    public void rename(Node node, String newName) {
        requireEditable(node);
        if (newName == null || newName.isBlank()) throw new IllegalArgumentException("Name must not be blank");
        String trimmed = newName.trim();
        if (trimmed.equals(node.getName())) return;
        validateNewName(node.getParent(), trimmed, node);
        String oldName = node.getName();
        history.execute(new LambdaCommand("Rename " + oldName + " to " + trimmed,
                () -> node.setName(trimmed),
                () -> node.setName(oldName)));
        if (node == sceneRoot) sceneName = trimmed;
        revision++;
        console.info("Renamed '" + oldName + "' to '" + trimmed + "'");
    }

    public void setPosition(Node node, float x, float y, float z) {
        requireEditable(node);
        Transform3D before = node.getTransform().cpy();
        Transform3D after = before.cpy();
        after.position.set(x, y, z);
        applyTransform(node, before, after, "Move " + node.getName());
    }

    public void setRotationEuler(Node node, float pitch, float yaw, float roll) {
        requireEditable(node);
        Transform3D before = node.getTransform().cpy();
        Transform3D after = before.cpy();
        after.rotation.setEulerAngles(pitch, yaw, roll);
        applyTransform(node, before, after, "Rotate " + node.getName());
    }

    public void setScale(Node node, float x, float y, float z) {
        requireEditable(node);
        if (x == 0f || y == 0f || z == 0f) throw new IllegalArgumentException("Scale components must be non-zero");
        Transform3D before = node.getTransform().cpy();
        Transform3D after = before.cpy();
        after.scale.set(x, y, z);
        applyTransform(node, before, after, "Scale " + node.getName());
    }

    private void applyTransform(Node node, Transform3D before, Transform3D after, String description) {
        if (before.equals(after)) return;
        history.execute(new LambdaCommand(description,
                () -> node.getTransform().set(after),
                () -> node.getTransform().set(before)));
        revision++;
    }

    public void setVisible(Node node, boolean visible) {
        requireEditable(node);
        boolean old = node.isVisible();
        if (old == visible) return;
        history.execute(new LambdaCommand((visible ? "Show " : "Hide ") + node.getName(),
                () -> node.setVisible(visible), () -> node.setVisible(old)));
        revision++;
    }

    public void setProcessMode(Node node, Node.ProcessMode processMode) {
        requireEditable(node);
        if (processMode == null) throw new IllegalArgumentException("processMode required");
        Node.ProcessMode old = node.getProcessMode();
        if (old == processMode) return;
        history.execute(new LambdaCommand("Set process mode " + node.getName(),
                () -> node.setProcessMode(processMode), () -> node.setProcessMode(old)));
        revision++;
    }

    public void setProperty(Node node, String key, Object value) {
        requireEditable(node);
        if (key == null || key.isBlank()) throw new IllegalArgumentException("property key required");
        if (value == null) {
            removeProperty(node, key);
            return;
        }
        Object old = node.getProperty(key, null);
        if (Objects.equals(old, value)) return;
        history.execute(new LambdaCommand("Set " + node.getName() + "." + key,
                () -> node.setProperty(key, value),
                () -> {
                    if (old == null) node.removeProperty(key);
                    else node.setProperty(key, old);
                }));
        revision++;
    }

    public void removeProperty(Node node, String key) {
        requireEditable(node);
        Object old = node.getProperty(key, null);
        if (old == null) return;
        history.execute(new LambdaCommand("Remove " + node.getName() + "." + key,
                () -> node.removeProperty(key), () -> node.setProperty(key, old)));
        revision++;
    }

    // ---- Undo / redo ---------------------------------------------------------------------------

    public boolean undo() {
        if (mode != Mode.EDIT) return false;
        if (!history.canUndo()) return false;
        String description = history.undoDescription();
        history.undo();
        afterHistoryChange();
        console.info("Undo: " + description);
        return true;
    }

    public boolean redo() {
        if (mode != Mode.EDIT) return false;
        if (!history.canRedo()) return false;
        String description = history.redoDescription();
        history.redo();
        afterHistoryChange();
        console.info("Redo: " + description);
        return true;
    }

    private void afterHistoryChange() {
        revision++;
        if (selected != null && !isInsideScene(selected)) selected = sceneRoot;
        if (sceneRoot != null && sceneRoot.getName() != null) sceneName = sceneRoot.getName();
    }

    // ---- Play mode -----------------------------------------------------------------------------

    public boolean play() {
        if (mode != Mode.EDIT) return false;
        String json = SceneSerializer.toJson(sceneRoot, registry);
        Node clone = SceneSerializer.fromJson(json, registry);
        SceneTree playTree = new SceneTree();
        playTree.setCurrentScene(clone);
        playSession = new PlaySession(playTree, console, profiler);
        mode = Mode.PLAY;
        playSession.start();
        console.info("Play mode started (isolated scene copy)");
        return true;
    }

    public boolean togglePause() {
        if (mode == Mode.PLAY) {
            mode = Mode.PAUSED;
            console.info("Play mode paused");
            return true;
        }
        if (mode == Mode.PAUSED) {
            mode = Mode.PLAY;
            console.info("Play mode resumed");
            return true;
        }
        return false;
    }

    public boolean stopPlay() {
        if (mode == Mode.EDIT) return false;
        if (playSession != null) playSession.stop();
        playSession = null;
        mode = Mode.EDIT;
        console.info("Stopped play mode");
        return true;
    }

    public int stepPlay(float delta) {
        if (mode != Mode.PLAY || playSession == null) return playSession == null ? 0 : playSession.frames();
        playSession.step(delta);
        return playSession.frames();
    }

    // ---- Console -------------------------------------------------------------------------------

    public void executeConsole(String commandLine) {
        if (commandLine == null || commandLine.isBlank()) return;
        String line = commandLine.trim();
        console.command("> " + line);
        String[] parts = line.split("\\s+");
        switch (parts[0].toLowerCase()) {
            case "help" -> console.info("Commands: spawn <name> [mesh] [material] | delete <node> | rename <node> <new> | select <node> | play | pause | stop | save <file> | load <file> | stats | clear | help");
            case "spawn" -> {
                if (parts.length < 2) {
                    console.warn("Usage: spawn <name> [mesh] [material]");
                    return;
                }
                if (mode != Mode.EDIT) {
                    console.warn("Cannot spawn while playing; stop play mode first");
                    return;
                }
                try {
                    Node node = new Node(parts[1]);
                    node.setProperty("mesh", parts.length > 2 ? parts[2] : "cube");
                    node.setProperty("material", parts.length > 3 ? parts[3] : "cobalt_plastic");
                    addNode(node);
                } catch (RuntimeException e) {
                    console.error("spawn failed: " + e.getMessage());
                }
            }
            case "delete" -> {
                if (parts.length < 2) {
                    console.warn("Usage: delete <node>");
                    return;
                }
                Node node = findNodeByName(parts[1]);
                if (node == null) console.error("Node not found: " + parts[1]);
                else if (node == sceneRoot) console.warn("Cannot delete the scene root");
                else {
                    try {
                        removeNode(node);
                    } catch (RuntimeException e) {
                        console.error("delete failed: " + e.getMessage());
                    }
                }
            }
            case "rename" -> {
                if (parts.length != 3) {
                    console.warn("Usage: rename <node> <newName>");
                    return;
                }
                Node node = findNodeByName(parts[1]);
                if (node == null) console.error("Node not found: " + parts[1]);
                else {
                    try {
                        rename(node, parts[2]);
                    } catch (RuntimeException e) {
                        console.error("rename failed: " + e.getMessage());
                    }
                }
            }
            case "select" -> {
                if (parts.length != 2) {
                    console.warn("Usage: select <node>");
                    return;
                }
                Node node = findNodeByName(parts[1]);
                if (node == null) console.error("Node not found: " + parts[1]);
                else {
                    select(node);
                    console.info("Selected '" + node.getName() + "'");
                }
            }
            case "play" -> {
                if (!play()) console.warn("Already playing");
            }
            case "pause" -> {
                if (!togglePause()) console.warn("Not playing");
            }
            case "stop" -> {
                if (!stopPlay()) console.warn("Not playing");
            }
            case "save" -> {
                if (parts.length != 2) {
                    console.warn("Usage: save <file>");
                    return;
                }
                try {
                    saveScene(Path.of(parts[1]));
                } catch (IOException | RuntimeException e) {
                    console.error("save failed: " + e.getMessage());
                }
            }
            case "load" -> {
                if (parts.length != 2) {
                    console.warn("Usage: load <file>");
                    return;
                }
                try {
                    loadScene(Path.of(parts[1]));
                } catch (IOException | RuntimeException e) {
                    console.error("load failed: " + e.getMessage());
                }
            }
            case "stats" -> {
                SceneStats stats = stats();
                console.info("Scene stats: nodes=" + stats.nodes() + " meshes=" + stats.meshNodes()
                        + " scripts=" + stats.scriptNodes() + " ecsEntities=" + stats.entities());
            }
            case "clear" -> console.clear();
            default -> console.warn("Unknown command: " + parts[0] + " (type 'help')");
        }
    }

    public SceneStats stats() {
        int[] counts = new int[3];
        countNodes(sceneRoot, counts);
        return new SceneStats(counts[0], counts[1], counts[2], editTree.world().entityCount());
    }

    private static void countNodes(Node node, int[] counts) {
        if (node == null) return;
        counts[0]++;
        if (node.getProperty("mesh", null) instanceof String s && !s.isBlank()) counts[1]++;
        if (node.getProperty("script", null) instanceof String s && !s.isBlank()) counts[2]++;
        for (int i = 0; i < node.getChildCount(); i++) countNodes(node.getChild(i), counts);
    }

    // ---- Plugins -------------------------------------------------------------------------------

    /** Loads every ServiceLoader-discovered plugin, logging successes/failures to the console. */
    public int loadDiscoveredPlugins() {
        int loaded = 0;
        for (Plugin plugin : PluginServiceLoader.discover()) {
            if (plugins.load(plugin)) {
                loaded++;
                console.info("Plugin loaded: " + plugin.name() + " v" + plugin.version());
            } else {
                console.error("Plugin failed: " + plugin.id() + " - " + plugins.error(plugin.id()));
            }
        }
        return loaded;
    }

    public List<String> commandNames() {
        return List.of(plugins.commandNames().toArray(String.class));
    }

    // ---- Helpers -------------------------------------------------------------------------------

    public Node findNodeByName(String name) {
        return findByName(sceneRoot, name);
    }

    private static Node findByName(Node node, String name) {
        if (node == null) return null;
        if (node.getName().equals(name)) return node;
        for (int i = 0; i < node.getChildCount(); i++) {
            Node found = findByName(node.getChild(i), name);
            if (found != null) return found;
        }
        return null;
    }

    public boolean isInsideScene(Node node) {
        if (node == null || sceneRoot == null) return false;
        if (node == sceneRoot) return true;
        Node cursor = node;
        while (cursor != null) {
            if (cursor == sceneRoot) return true;
            cursor = cursor.getParent();
        }
        return false;
    }

    private static boolean isDescendant(Node candidate, Node ancestor) {
        for (Node cursor = candidate; cursor != null; cursor = cursor.getParent()) {
            if (cursor == ancestor) return true;
        }
        return false;
    }

    private void requireEditMode() {
        if (mode != Mode.EDIT) throw new IllegalStateException("Cannot edit the scene in " + mode + " mode");
    }

    private void requireEditable(Node node) {
        requireEditMode();
        if (node == null) throw new IllegalArgumentException("node required");
        if (!isInsideScene(node)) throw new IllegalArgumentException("Node is not part of the edited scene");
    }

    private static void validateNewName(Node parent, String name, Node self) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Node name must not be blank");
        if (parent == null) return;
        for (int i = 0; i < parent.getChildCount(); i++) {
            Node sibling = parent.getChild(i);
            if (sibling != self && sibling.getName().equals(name)) {
                throw new IllegalArgumentException("A sibling named '" + name + "' already exists");
            }
        }
    }

    /** Convenience for scripts/tests: run a JB Script against the edit tree. */
    public List<Object> runEditScript(String source) {
        JbScript script = new JbScript(new SceneScriptHost(editTree));
        script.execute(source);
        revision++;
        for (Object line : script.output()) console.info("[script] " + line);
        return script.output();
    }
}
