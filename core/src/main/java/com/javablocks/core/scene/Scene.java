package com.javablocks.core.scene;

import com.javablocks.core.component.Component;
import com.javablocks.core.signal.Signal;

import java.util.*;

/**
 * Scene manages a collection of root nodes and provides services for the entire scene.
 * Scenes can be loaded from files, saved to disk, and transitioned between during gameplay.
 * The scene system supports instancing, allowing the same scene to be loaded multiple
 * times with independent state.
 *
 * The Scene class provides the following core functionality:
 * - Root node management
 * - Scene lifecycle (load, unload, ready)
 * - Node and component iteration
 * - Scene-wide event signals
 * - Scene persistence (save/load)
 * - Instance management
 *
 * Scenes are the primary organizational unit in JavaBlocks. All game content exists
 * within a scene, and multiple scenes can be loaded simultaneously for features like
 * picture-in-picture, split-screen multiplayer, or background audio scenes.
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 */
public class Scene {
    
    // Scene identification
    private final UUID uuid = UUID.randomUUID();
    private String name = "Scene";
    private String path = "";
    
    // Root nodes
    private final List<Node> rootNodes = new ArrayList<>();
    
    // Scene state
    private boolean loaded = false;
    private boolean ready = false;
    private boolean active = false;
    
    // Parent scene (for nested scenes)
    private Scene parent = null;
    private final List<Scene> children = new ArrayList<>();
    
    // Instance tracking
    private final Map<UUID, Node> nodeRegistry = new HashMap<>();
    private final Map<UUID, Component> componentRegistry = new HashMap<>();
    
    // Scene-wide signals
    private final Signal<Scene> onLoad = new Signal<>();
    private final Signal<Scene> onUnload = new Signal<>();
    private final Signal<Scene> onReady = new Signal<>();
    private final Signal<Scene> onUpdate = new Signal<>();
    private final Signal<Float> onPhysicsUpdate = new Signal<>();
    private final Signal<Node> onNodeAdded = new Signal<>();
    private final Signal<Node> onNodeRemoved = new Signal<>();
    
    // Scene configuration
    private boolean paused = false;
    private float timeScale = 1.0f;
    private boolean physicsEnabled = true;
    
    // =========================================================================
    // Construction
    // =========================================================================
    
    /**
     * Creates a new empty scene.
     */
    public Scene() {
        this("Scene");
    }
    
    /**
     * Creates a new scene with the specified name.
     *
     * @param name The name for this scene
     */
    public Scene(String name) {
        this.name = name;
    }
    
    /**
     * Creates a scene from an existing collection of nodes.
     *
     * @param name The name for this scene
     * @param nodes The initial root nodes
     */
    public Scene(String name, Collection<? extends Node> nodes) {
        this.name = name;
        for (Node node : nodes) {
            addRootNode(node);
        }
    }
    
    // =========================================================================
    // Root Node Management
    // =========================================================================
    
    /**
     * Adds a root node to this scene.
     *
     * @param node The node to add
     * @return true if the node was added successfully
     */
    public boolean addRootNode(Node node) {
        if (node == null || rootNodes.contains(node)) {
            return false;
        }
        
        // Remove from previous parent if exists
        if (node.getParent() != null) {
            node.getParent().removeChild(node);
        }
        
        rootNodes.add(node);
        node.setScene(this);
        
        if (loaded) {
            node.onAttach();
        }
        
        onNodeAdded.emit(node);
        return true;
    }
    
    /**
     * Removes a root node from this scene.
     *
     * @param node The node to remove
     * @return true if the node was removed successfully
     */
    public boolean removeRootNode(Node node) {
        if (node == null || !rootNodes.contains(node)) {
            return false;
        }
        
        node.destroy();
        rootNodes.remove(node);
        node.setScene(null);
        
        onNodeRemoved.emit(node);
        return true;
    }
    
    /**
     * Removes all root nodes from this scene.
     */
    public void removeAllRootNodes() {
        List<Node> nodesCopy = new ArrayList<>(rootNodes);
        for (Node node : nodesCopy) {
            removeRootNode(node);
        }
    }
    
    /**
     * Gets an unmodifiable list of all root nodes.
     *
     * @return An unmodifiable list of root nodes
     */
    public List<Node> getRootNodes() {
        return Collections.unmodifiableList(rootNodes);
    }
    
    /**
     * Gets the number of root nodes.
     *
     * @return The number of root nodes
     */
    public int getRootNodeCount() {
        return rootNodes.size();
    }
    
    /**
     * Gets a root node by index.
     *
     * @param index The index of the root node
     * @return The root node at the specified index
     */
    public Node getRootNode(int index) {
        return rootNodes.get(index);
    }
    
    /**
     * Finds a root node by name.
     *
     * @param name The name to search for
     * @return The first root node with the specified name, or null if not found
     */
    public Node findRootNode(String name) {
        for (Node node : rootNodes) {
            if (name.equals(node.getName())) {
                return node;
            }
        }
        return null;
    }
    
    /**
     * Finds a node anywhere in the scene by name.
     *
     * @param name The name to search for
     * @return The first node with the specified name, or null if not found
     */
    public Node findNode(String name) {
        for (Node node : rootNodes) {
            if (name.equals(node.getName())) {
                return node;
            }
            Node descendant = node.findDescendant(name);
            if (descendant != null) {
                return descendant;
            }
        }
        return null;
    }
    
    /**
     * Finds a node by UUID.
     *
     * @param uuid The UUID to search for
     * @return The node with the specified UUID, or null if not found
     */
    public Node findNodeByUuid(UUID uuid) {
        return nodeRegistry.get(uuid);
    }
    
    /**
     * Gets all nodes in the scene.
     *
     * @return A list of all nodes in the scene
     */
    public List<Node> getAllNodes() {
        List<Node> allNodes = new ArrayList<>();
        collectAllNodes(this, allNodes);
        return allNodes;
    }
    
    private void collectAllNodes(Scene scene, List<Node> nodes) {
        for (Node root : scene.rootNodes) {
            nodes.add(root);
            collectDescendants(root, nodes);
        }
        for (Scene child : scene.children) {
            collectAllNodes(child, nodes);
        }
    }
    
    private void collectDescendants(Node node, List<Node> nodes) {
        for (Node child : node) {
            nodes.add(child);
            collectDescendants(child, nodes);
        }
    }
    
    // =========================================================================
    // Lifecycle
    // =========================================================================
    
    /**
     * Loads the scene, attaching all nodes and components.
     */
    public void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        
        // Register all nodes and components
        registerSceneObjects();
        
        // Attach all nodes
        for (Node node : rootNodes) {
            node.onAttach();
        }
        
        // Prepare all nodes
        for (Node node : rootNodes) {
            node.prepare();
        }
        
        // Emit load signal
        onLoad.emit(this);
    }
    
    /**
     * Makes the scene ready, calling ready() on all nodes.
     */
    public void ready() {
        if (ready) {
            return;
        }
        ready = true;
        
        // Ready all nodes
        for (Node node : rootNodes) {
            node.ready();
        }
        
        // Emit ready signal
        onReady.emit(this);
    }
    
    /**
     * Unloads the scene, destroying all nodes.
     */
    public void unload() {
        if (!loaded) {
            return;
        }
        
        // Emit unload signal
        onUnload.emit(this);
        
        // Destroy all nodes
        for (Node node : rootNodes) {
            node.destroy();
        }
        
        // Unregister all nodes and components
        unregisterSceneObjects();
        
        loaded = false;
        ready = false;
    }
    
    /**
     * Updates all nodes in the scene.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void update(float delta) {
        if (paused) {
            return;
        }
        
        float scaledDelta = delta * timeScale;
        
        for (Node node : rootNodes) {
            node.update(scaledDelta);
        }
        
        for (Scene child : children) {
            child.update(scaledDelta);
        }
        
        onUpdate.emit(this);
    }
    
    /**
     * Updates physics for all nodes in the scene.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void physicsUpdate(float delta) {
        if (!physicsEnabled || paused) {
            return;
        }
        
        float scaledDelta = delta * timeScale;
        
        for (Node node : rootNodes) {
            node.physicsUpdate(scaledDelta);
        }
        
        for (Scene child : children) {
            child.physicsUpdate(scaledDelta);
        }
        
        onPhysicsUpdate.emit(scaledDelta);
    }
    
    /**
     * Instantiates all nodes in the scene.
     */
    public void instantiate() {
        for (Node node : rootNodes) {
            node.instantiate();
        }
        
        for (Scene child : children) {
            child.instantiate();
        }
    }
    
    // =========================================================================
    // Node and Component Registration
    // =========================================================================
    
    private void registerSceneObjects() {
        // Clear existing registrations
        nodeRegistry.clear();
        componentRegistry.clear();
        
        // Register all nodes and components
        List<Node> allNodes = getAllNodes();
        for (Node node : allNodes) {
            nodeRegistry.put(node.getUuid(), node);
            for (Component component : node.getComponents()) {
                componentRegistry.put(component.getUuid(), component);
            }
        }
    }
    
    private void unregisterSceneObjects() {
        nodeRegistry.clear();
        componentRegistry.clear();
    }
    
    /**
     * Registers a node in the scene registry.
     *
     * @param node The node to register
     */
    public void registerNode(Node node) {
        if (node != null) {
            nodeRegistry.put(node.getUuid(), node);
        }
    }
    
    /**
     * Unregisters a node from the scene registry.
     *
     * @param node The node to unregister
     */
    public void unregisterNode(Node node) {
        if (node != null) {
            nodeRegistry.remove(node.getUuid());
        }
    }
    
    /**
     * Registers a component in the scene registry.
     *
     * @param component The component to register
     */
    public void registerComponent(Component component) {
        if (component != null) {
            componentRegistry.put(component.getUuid(), component);
        }
    }
    
    /**
     * Unregisters a component from the scene registry.
     *
     * @param component The component to unregister
     */
    public void unregisterComponent(Component component) {
        if (component != null) {
            componentRegistry.remove(component.getUuid());
        }
    }
    
    // =========================================================================
    // Nested Scenes
    // =========================================================================
    
    /**
     * Adds a child scene.
     *
     * @param child The scene to add
     * @return true if the scene was added successfully
     */
    public boolean addChild(Scene child) {
        if (child == null || children.contains(child)) {
            return false;
        }
        
        child.parent = this;
        children.add(child);
        
        if (loaded) {
            child.load();
        }
        
        return true;
    }
    
    /**
     * Removes a child scene.
     *
     * @param child The scene to remove
     * @return true if the scene was removed successfully
     */
    public boolean removeChild(Scene child) {
        if (child == null || !children.contains(child)) {
            return false;
        }
        
        child.unload();
        children.remove(child);
        child.parent = null;
        
        return true;
    }
    
    /**
     * Gets all child scenes.
     *
     * @return An unmodifiable list of child scenes
     */
    public List<Scene> getChildren() {
        return Collections.unmodifiableList(children);
    }
    
    // =========================================================================
    // Signals
    // =========================================================================
    
    public Signal<Scene> onLoad() {
        return onLoad;
    }
    
    public Signal<Scene> onUnload() {
        return onUnload;
    }
    
    public Signal<Scene> onReady() {
        return onReady;
    }
    
    public Signal<Scene> onUpdate() {
        return onUpdate;
    }
    
    public Signal<Float> onPhysicsUpdate() {
        return onPhysicsUpdate;
    }
    
    public Signal<Node> onNodeAdded() {
        return onNodeAdded;
    }
    
    public Signal<Node> onNodeRemoved() {
        return onNodeRemoved;
    }
    
    // =========================================================================
    // Getters and Setters
    // =========================================================================
    
    public UUID getUuid() {
        return uuid;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name != null ? name : "Scene";
    }
    
    public String getPath() {
        return path;
    }
    
    public void setPath(String path) {
        this.path = path != null ? path : "";
    }
    
    public boolean isLoaded() {
        return loaded;
    }
    
    public boolean isReady() {
        return ready;
    }
    
    public boolean isActive() {
        return active;
    }
    
    public void setActive(boolean active) {
        this.active = active;
    }
    
    public boolean isPaused() {
        return paused;
    }
    
    public void setPaused(boolean paused) {
        this.paused = paused;
    }
    
    public float getTimeScale() {
        return timeScale;
    }
    
    public void setTimeScale(float timeScale) {
        this.timeScale = Math.max(0f, timeScale);
    }
    
    public boolean isPhysicsEnabled() {
        return physicsEnabled;
    }
    
    public void setPhysicsEnabled(boolean physicsEnabled) {
        this.physicsEnabled = physicsEnabled;
    }
    
    public Scene getParent() {
        return parent;
    }
    
    // =========================================================================
    // Utility Methods
    // =========================================================================
    
    /**
     * Creates a deep copy of this scene.
     *
     * @return A new scene that is a copy of this one
     */
    public Scene copy() {
        Scene copy = new Scene(name);
        copy.path = path;
        
        for (Node node : rootNodes) {
            copy.addRootNode(node.copy());
        }
        
        return copy;
    }
    
    /**
     * Gets the number of nodes in the scene.
     *
     * @return The total number of nodes
     */
    public int getNodeCount() {
        return nodeRegistry.size();
    }
    
    /**
     * Gets the number of components in the scene.
     *
     * @return The total number of components
     */
    public int getComponentCount() {
        return componentRegistry.size();
    }
    
    // =========================================================================
    // Object Methods
    // =========================================================================
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Scene scene = (Scene) obj;
        return uuid.equals(scene.uuid);
    }
    
    @Override
    public int hashCode() {
        return uuid.hashCode();
    }
    
    @Override
    public String toString() {
        return "Scene{" +
            "name='" + name + '\'' +
            ", uuid=" + uuid +
            ", rootNodeCount=" + rootNodes.size() +
            ", nodeCount=" + nodeRegistry.size() +
            ", loaded=" + loaded +
            ", ready=" + ready +
            '}';
    }
}
