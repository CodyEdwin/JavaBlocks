package com.javablocks.plugins;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.signal.Signal;

/**
 * Loads plugins, grants scoped permissions, enforces id-namespaced contributions, rolls back partial
 * registrations on failure and removes everything a plugin registered when unloaded.
 */
public final class PluginManager {
    public static final Set<PluginPermission> DEFAULT_PERMISSIONS = EnumSet.allOf(PluginPermission.class);

    private static final class LoadedPlugin {
        final Plugin plugin;
        final EnumSet<PluginPermission> permissions;
        final ObjectMap<String, List<Consumer<String>>> subscriptions = new ObjectMap<>();

        LoadedPlugin(Plugin plugin, EnumSet<PluginPermission> permissions) {
            this.plugin = plugin;
            this.permissions = permissions;
        }
    }

    private final ObjectMap<String, LoadedPlugin> loaded = new ObjectMap<>();
    private final ObjectMap<String, PluginCommand> commands = new ObjectMap<>();
    private final ObjectMap<String, PluginPanel> panels = new ObjectMap<>();
    private final ObjectMap<String, String> errors = new ObjectMap<>();
    private final ObjectMap<String, Array<Consumer<String>>> topicSubscribers = new ObjectMap<>();
    private final List<String> logs = new ArrayList<>();
    private final Signal<PluginEvent> events = new Signal<>();
    private final Path dataRoot;

    public PluginManager(Path dataRoot) {
        if (dataRoot == null) throw new IllegalArgumentException("dataRoot required");
        this.dataRoot = dataRoot;
    }

    public boolean load(Plugin plugin) {
        return load(plugin, DEFAULT_PERMISSIONS);
    }

    public boolean load(Plugin plugin, Set<PluginPermission> permissions) {
        if (plugin == null) throw new IllegalArgumentException("plugin required");
        String id = plugin.id();
        if (id == null || !id.matches("[a-z0-9_.-]{3,64}")) {
            errors.put(String.valueOf(id), "invalid plugin id (use 3-64 lowercase letters, digits, '.', '_' or '-')");
            return false;
        }
        if (loaded.containsKey(id)) {
            errors.put(id, "plugin already loaded");
            return false;
        }
        EnumSet<PluginPermission> granted = permissions == null || permissions.isEmpty()
                ? EnumSet.noneOf(PluginPermission.class) : EnumSet.copyOf(permissions);
        LoadedPlugin state = new LoadedPlugin(plugin, granted);
        loaded.put(id, state);
        errors.remove(id);
        PluginContext context = new GuardedContext(state);
        try {
            plugin.onLoad(context);
            emitEvent("plugin.loaded", id + ":" + plugin.version(), id);
            return true;
        } catch (Exception | LinkageError e) {
            rollback(id, context, e);
            return false;
        }
    }

    private void rollback(String id, PluginContext context, Throwable error) {
        try {
            Plugin plugin = loaded.get(id).plugin;
            try {
                plugin.onUnload(context);
            } catch (Exception ignored) {
            }
        } finally {
            unregisterContributions(id);
            loaded.remove(id);
            errors.put(id, error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            logInternal("Failed to load plugin " + id + ": " + errors.get(id));
            emitEvent("plugin.failed", errors.get(id), id);
        }
    }

    public boolean unload(String pluginId) {
        LoadedPlugin state = loaded.get(pluginId);
        if (state == null) return false;
        PluginContext context = new GuardedContext(state);
        try {
            state.plugin.onUnload(context);
        } catch (Exception e) {
            errors.put(pluginId, "unload error: " + e.getMessage());
            logInternal("Plugin " + pluginId + " threw during unload: " + e.getMessage());
        } finally {
            unregisterContributions(pluginId);
            loaded.remove(pluginId);
            emitEvent("plugin.unloaded", pluginId, pluginId);
        }
        return true;
    }

    private void unregisterContributions(String pluginId) {
        String prefix = pluginId + ":";
        Array<String> removeCommands = new Array<>();
        for (String key : commands.keys()) if (key.startsWith(prefix)) removeCommands.add(key);
        for (String key : removeCommands) commands.remove(key);
        Array<String> removePanels = new Array<>();
        for (String key : panels.keys()) if (key.startsWith(prefix)) removePanels.add(key);
        for (String key : removePanels) panels.remove(key);
        LoadedPlugin state = loaded.get(pluginId);
        if (state != null) {
            for (ObjectMap.Entry<String, List<Consumer<String>>> entry : state.subscriptions.entries()) {
                Array<Consumer<String>> subscribers = topicSubscribers.get(entry.key);
                if (subscribers != null) {
                    for (Consumer<String> listener : entry.value) subscribers.removeValue(listener, true);
                    if (subscribers.size == 0) topicSubscribers.remove(entry.key);
                }
            }
            state.subscriptions.clear();
        }
    }

    public boolean unloadAll() {
        boolean any = false;
        Array<String> ids = new Array<>(false, loaded.size);
        for (String id : loaded.keys()) ids.add(id);
        for (int i = 0; i < ids.size; i++) any |= unload(ids.get(i));
        return any;
    }

    public boolean isLoaded(String pluginId) {
        return loaded.containsKey(pluginId);
    }

    public int loadedCount() {
        return loaded.size;
    }

    public Array<String> loadedPluginIds() {
        Array<String> ids = new Array<>(false, loaded.size);
        for (String id : loaded.keys()) ids.add(id);
        return ids;
    }

    public String error(String pluginId) {
        return errors.get(pluginId);
    }

    public ObjectMap<String, String> errors() {
        return errors;
    }

    public Plugin plugin(String pluginId) {
        LoadedPlugin state = loaded.get(pluginId);
        return state == null ? null : state.plugin;
    }

    public boolean hasPermission(String pluginId, PluginPermission permission) {
        LoadedPlugin state = loaded.get(pluginId);
        return state != null && state.permissions.contains(permission);
    }

    public String executeCommand(String qualifiedName, List<String> args) {
        PluginCommand command = commands.get(qualifiedName);
        if (command == null) throw new IllegalArgumentException("Unknown plugin command: " + qualifiedName);
        String result = command.execute(args == null ? List.of() : List.copyOf(args));
        return result == null ? "" : result;
    }

    public Array<String> commandNames() {
        Array<String> names = new Array<>(false, commands.size);
        for (String key : commands.keys()) names.add(key);
        return names;
    }

    public PluginContext context(String pluginId) {
        LoadedPlugin state = loaded.get(pluginId);
        if (state == null) throw new IllegalArgumentException("plugin not loaded: " + pluginId);
        return new GuardedContext(state);
    }

    public Array<PluginPanel> panels() {
        Array<PluginPanel> result = new Array<>(false, panels.size);
        for (PluginPanel panel : panels.values()) result.add(panel);
        return result;
    }

    public PluginPanel panel(String qualifiedId) {
        return panels.get(qualifiedId);
    }

    public List<String> logs() {
        return List.copyOf(logs);
    }

    public Signal<PluginEvent> events() {
        return events;
    }

    /** Emits a host event to all subscribed plugins and external listeners. */
    public void emit(String topic, String payload) {
        emitEvent(topic, payload, "host");
    }

    private void emitEvent(String topic, String payload, String sourcePluginId) {
        PluginEvent event = new PluginEvent(topic, payload, sourcePluginId);
        Array<Consumer<String>> subscribers = topicSubscribers.get(topic);
        if (subscribers != null) {
            for (Consumer<String> listener : new Array<>(subscribers)) listener.accept(payload);
        }
        events.emit(event);
    }

    private void logInternal(String message) {
        logs.add(message);
        if (logs.size() > 500) logs.remove(0);
    }

    private final class GuardedContext implements PluginContext {
        private final LoadedPlugin state;

        GuardedContext(LoadedPlugin state) {
            this.state = state;
        }

        private void require(PluginPermission permission) {
            if (!state.permissions.contains(permission)) throw new PluginSecurityException(state.plugin.id(), permission);
        }

        @Override
        public String pluginId() {
            return state.plugin.id();
        }

        @Override
        public boolean hasPermission(PluginPermission permission) {
            return state.permissions.contains(permission);
        }

        @Override
        public void log(String message) {
            require(PluginPermission.LOG);
            logInternal("[" + state.plugin.id() + "] " + message);
        }

        @Override
        public Path dataDirectory() {
            require(PluginPermission.DATA_DIRECTORY);
            Path directory = dataRoot.resolve(state.plugin.id()).normalize();
            if (!directory.startsWith(dataRoot.normalize())) {
                throw new PluginSecurityException(state.plugin.id(), PluginPermission.DATA_DIRECTORY);
            }
            try {
                Files.createDirectories(directory);
            } catch (IOException e) {
                throw new IllegalStateException("Cannot create plugin data directory", e);
            }
            return directory;
        }

        @Override
        public void registerCommand(String name, PluginCommand command) {
            require(PluginPermission.REGISTER_COMMAND);
            if (name == null || name.isBlank() || command == null) throw new IllegalArgumentException("command name and handler required");
            String qualified = state.plugin.id() + ":" + name;
            if (commands.containsKey(qualified)) throw new IllegalArgumentException("duplicate plugin command: " + qualified);
            commands.put(qualified, command);
        }

        @Override
        public void registerPanel(String id, String title) {
            require(PluginPermission.REGISTER_EDITOR_PANEL);
            if (id == null || id.isBlank() || title == null || title.isBlank()) throw new IllegalArgumentException("panel id and title required");
            String qualified = state.plugin.id() + ":" + id;
            if (panels.containsKey(qualified)) throw new IllegalArgumentException("duplicate plugin panel: " + qualified);
            panels.put(qualified, new PluginPanel(qualified, title, state.plugin.id()));
        }

        @Override
        public void subscribe(String topic, Consumer<String> listener) {
            require(PluginPermission.SUBSCRIBE_EVENTS);
            if (topic == null || topic.isBlank() || listener == null) throw new IllegalArgumentException("topic and listener required");
            Array<Consumer<String>> subscribers = topicSubscribers.get(topic);
            if (subscribers == null) {
                subscribers = new Array<>(true, 4);
                topicSubscribers.put(topic, subscribers);
            }
            subscribers.add(listener);
            List<Consumer<String>> own = state.subscriptions.get(topic);
            if (own == null) {
                own = new ArrayList<>();
                state.subscriptions.put(topic, own);
            }
            own.add(listener);
        }

        @Override
        public void emit(String topic, String payload) {
            require(PluginPermission.EMIT_EVENTS);
            if (topic == null || topic.isBlank()) throw new IllegalArgumentException("topic required");
            emitEvent(topic, payload == null ? "" : payload, state.plugin.id());
        }
    }
}
