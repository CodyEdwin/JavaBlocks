package com.javablocks.core.scene;

import com.javablocks.core.component.Component;
import com.javablocks.core.signal.Signal;
import com.javablocks.core.signal.SignalHandler;

import java.util.*;

/**
 * Node is the fundamental building block for all scene objects in JavaBlocks.
 * Nodes form a hierarchical tree structure where each node can have a parent
 * and multiple children. This hierarchy drives transform propagation and
 * lifecycle management throughout the engine.
 *
 * Nodes do not contain game logic directly. Instead, they serve as containers
 * for Components, which encapsulate specific functionality. This separation
 * allows for flexible composition of game objects from reusable parts.
 *
 * The Node class provides the following core functionality:
 * - Parent-child hierarchy management with automatic transform propagation
 * - Component attachment and lifecycle management
 * - Transform calculations (position, rotation, scale)
 * - Signal emission for lifecycle and custom events
 * - Name and metadata for editor and debugging purposes
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 */
public class Node implements Comparable<Node>, Iterable<Node> {
    
    // Node identification and metadata
    private final UUID uuid = UUID.randomUUID();
    private String name = "Node";
    private String description = "";
    private boolean visible = true;
    private boolean enabled = true;
    private int index = 0;
    
    // Hierarchy
    private Node parent = null;
    private final List<Node> children = new ArrayList<>();
    
    // Components
    private final Map<Class<? extends Component>, Component> componentMap = new HashMap<>();
    private final List<Component> components = new ArrayList<>();
    
    // Transform (local space)
    private float localPositionX = 0.0f;
    private float localPositionY = 0.0f;
    private float localPositionZ = 0.0f;
    private float localRotationX = 0.0f;
    private float localRotationY = 0.0f;
    private float localRotationZ = 0.0f;
    private float localRotationW = 1.0f;
    private float localScaleX = 1.0f;
    private float localScaleY = 1.0f;
    private float localScaleZ = 1.0f;
    
    // World transform (cached, recalculated when needed)
    private float worldPositionX = 0.0f;
    private float worldPositionY = 0.0f;
    private float worldPositionZ = 0.0f;
    private float worldRotationX = 0.0f;
    private float worldRotationY = 0.0f;
    private float worldRotationZ = 0.0f;
    private float worldRotationW = 1.0f;
    private float worldScaleX = 1.0f;
    private float worldScaleY = 1.0f;
    private float worldScaleZ = 1.0f;
    private boolean worldTransformDirty = true;
    
    // Lifecycle
    private boolean instantiated = false;
    private boolean attached = false;
    private boolean prepared = false;
    private boolean ready = false;
    private boolean started = false;
    
    // Signals
    private final Signal<Node> onChildAdded = new Signal<>();
    private final Signal<Node> onChildRemoved = new Signal<>();
    private final Signal<Component> onComponentAdded = new Signal<>();
    private final Signal<Component> onComponentRemoved = new Signal<>();
    private final Signal<Node> onDestroy = new Signal<>();
    
    // Scene reference
    private Scene scene = null;
    
    /**
     * Creates a new node with the default name "Node".
     */
    public Node() {
        this("Node");
    }
    
    /**
     * Creates a new node with the specified name.
     *
     * @param name The name for this node
     */
    public Node(String name) {
        this.name = name;
    }
    
    // =========================================================================
    // Hierarchy Management
    // =========================================================================
    
    /**
     * Adds a child node to this node.
     *
     * @param child The child node to add
     * @return true if the child was added successfully
     */
    public boolean addChild(Node child) {
        if (child == null || children.contains(child)) {
            return false;
        }
        
        // Remove from previous parent if exists
        if (child.parent != null) {
            child.parent.removeChild(child);
        }
        
        children.add(child);
        child.parent = this;
        child.setAttached(true);
        child.onChildAdded.emit(this);
        this.onChildAdded.emit(child);
        
        markWorldTransformDirty();
        return true;
    }
    
    /**
     * Removes a child node from this node.
     *
     * @param child The child node to remove
     * @return true if the child was removed successfully
     */
    public boolean removeChild(Node child) {
        if (child == null || !children.contains(child)) {
            return false;
        }
        
        children.remove(child);
        child.parent = null;
        child.setAttached(false);
        child.onChildRemoved.emit(this);
        this.onChildRemoved.emit(child);
        
        markWorldTransformDirty();
        return true;
    }
    
    /**
     * Removes all children from this node.
     */
    public void removeAllChildren() {
        List<Node> childrenCopy = new ArrayList<>(children);
        for (Node child : childrenCopy) {
            removeChild(child);
        }
    }
    
    /**
     * Gets the parent node.
     *
     * @return The parent node, or null if this is a root node
     */
    public Node getParent() {
        return parent;
    }
    
    /**
     * Gets an unmodifiable list of all children.
     *
     * @return An unmodifiable list of child nodes
     */
    public List<Node> getChildren() {
        return Collections.unmodifiableList(children);
    }
    
    /**
     * Gets the number of children.
     *
     * @return The number of direct children
     */
    public int getChildCount() {
        return children.size();
    }
    
    /**
     * Gets a child by index.
     *
     * @param index The index of the child
     * @return The child node at the specified index
     * @throws IndexOutOfBoundsException if index is out of bounds
     */
    public Node getChild(int index) {
        return children.get(index);
    }
    
    /**
     * Finds a child node by name.
     *
     * @param name The name to search for
     * @return The first child with the specified name, or null if not found
     */
    public Node findChild(String name) {
        for (Node child : children) {
            if (name.equals(child.name)) {
                return child;
            }
        }
        return null;
    }
    
    /**
     * Finds a descendant node by name.
     * This searches recursively through all descendants.
     *
     * @param name The name to search for
     * @return The first descendant with the specified name, or null if not found
     */
    public Node findDescendant(String name) {
        for (Node child : children) {
            if (name.equals(child.name)) {
                return child;
            }
            Node descendant = child.findDescendant(name);
            if (descendant != null) {
                return descendant;
            }
        }
        return null;
    }
    
    /**
     * Gets all descendants of this node recursively.
     *
     * @return A list of all descendants
     */
    public List<Node> getDescendants() {
        List<Node> descendants = new ArrayList<>();
        collectDescendants(this, descendants);
        return descendants;
    }
    
    private void collectDescendants(Node node, List<Node> descendants) {
        for (Node child : node.children) {
            descendants.add(child);
            collectDescendants(child, descendants);
        }
    }
    
    // =========================================================================
    // Component Management
    // =========================================================================
    
    /**
     * Adds a component to this node.
     *
     * @param component The component to add
     * @return true if the component was added successfully
     */
    public boolean addComponent(Component component) {
        if (component == null || component.getNode() != null) {
            return false;
        }
        
        Class<? extends Component> clazz = component.getClass();
        if (componentMap.containsKey(clazz)) {
            return false;
        }
        
        components.add(component);
        component.setNode(this);
        componentMap.put(clazz, component);
        
        if (attached) {
            component.onAttach();
            if (enabled) {
                component.onEnable();
            }
        }
        
        onComponentAdded.emit(component);
        return true;
    }
    
    /**
     * Removes a component from this node.
     *
     * @param component The component to remove
     * @return true if the component was removed successfully
     */
    public boolean removeComponent(Component component) {
        if (component == null || !components.contains(component)) {
            return false;
        }
        
        component.onDisable();
        component.onDetach();
        
        components.remove(component);
        componentMap.remove(component.getClass());
        component.setNode(null);
        
        onComponentRemoved.emit(component);
        return true;
    }
    
    /**
     * Removes a component by class type.
     *
     * @param clazz The class of the component to remove
     * @return The removed component, or null if not found
     */
    public Component removeComponent(Class<? extends Component> clazz) {
        Component component = getComponent(clazz);
        if (component != null) {
            removeComponent(component);
        }
        return component;
    }
    
    /**
     * Gets a component of the specified type.
     *
     * @param clazz The class of the component to get
     * @return The component of the specified type, or null if not found
     */
    @SuppressWarnings("unchecked")
    public <T extends Component> T getComponent(Class<T> clazz) {
        return (T) componentMap.get(clazz);
    }
    
    /**
     * Gets a component of the specified type, or creates it if it doesn't exist.
     *
     * @param clazz The class of the component to get or create
     * @return The existing or newly created component
     */
    @SuppressWarnings("unchecked")
    public <T extends Component> T getOrCreateComponent(Class<T> clazz) {
        T component = (T) componentMap.get(clazz);
        if (component == null) {
            try {
                component = clazz.getDeclaredConstructor().newInstance();
                addComponent(component);
            } catch (Exception e) {
                throw new RuntimeException("Failed to create component: " + clazz.getName(), e);
            }
        }
        return component;
    }
    
    /**
     * Checks if this node has a component of the specified type.
     *
     * @param clazz The class to check for
     * @return true if this node has a component of the specified type
     */
    public boolean hasComponent(Class<? extends Component> clazz) {
        return componentMap.containsKey(clazz);
    }
    
    /**
     * Gets an unmodifiable list of all components.
     *
     * @return An unmodifiable list of all components
     */
    public List<Component> getComponents() {
        return Collections.unmodifiableList(components);
    }
    
    // =========================================================================
    // Transform Management
    // =========================================================================
    
    /**
     * Marks the world transform as dirty, requiring recalculation.
     */
    public void markWorldTransformDirty() {
        worldTransformDirty = true;
        for (Node child : children) {
            child.markWorldTransformDirty();
        }
    }
    
    /**
     * Recalculates the world transform from parent.
     */
    public void updateWorldTransform() {
        if (!worldTransformDirty) {
            return;
        }
        
        if (parent == null) {
            // Root node - world transform equals local transform
            worldPositionX = localPositionX;
            worldPositionY = localPositionY;
            worldPositionZ = localPositionZ;
            worldRotationX = localRotationX;
            worldRotationY = localRotationY;
            worldRotationZ = localRotationZ;
            worldRotationW = localRotationW;
            worldScaleX = localScaleX;
            worldScaleY = localScaleY;
            worldScaleZ = localScaleZ;
        } else {
            // Combine with parent transform
            // Position: parentPosition + parentRotation * (localPosition * parentScale)
            float parentScaleX = parent.worldScaleX;
            float parentScaleY = parent.worldScaleY;
            float parentScaleZ = parent.worldScaleZ;
            
            worldPositionX = parent.worldPositionX + 
                parent.worldRotationX * (localPositionX * parentScaleX) +
                parent.worldRotationY * (localPositionZ * parentScaleY) +
                parent.worldRotationZ * (localPositionX * parentScaleZ);
            worldPositionY = parent.worldPositionY +
                parent.worldRotationX * (localPositionY * parentScaleX) +
                parent.worldRotationY * (localPositionY * parentScaleY) +
                parent.worldRotationZ * (localPositionY * parentScaleZ);
            worldPositionZ = parent.worldPositionZ +
                parent.worldRotationX * (localPositionZ * parentScaleX) +
                parent.worldRotationY * (localPositionY * parentScaleY) +
                parent.worldRotationZ * (localPositionZ * parentScaleZ);
            
            // Rotation: combine quaternions
            worldRotationW = parent.worldRotationW * localRotationW -
                parent.worldRotationX * localRotationX -
                parent.worldRotationY * localRotationY -
                parent.worldRotationZ * localRotationZ;
            worldRotationX = parent.worldRotationW * localRotationX +
                parent.worldRotationX * localRotationW +
                parent.worldRotationY * localRotationZ -
                parent.worldRotationZ * localRotationY;
            worldRotationY = parent.worldRotationW * localRotationY -
                parent.worldRotationX * localRotationZ +
                parent.worldRotationY * localRotationW +
                parent.worldRotationZ * localRotationX;
            worldRotationZ = parent.worldRotationW * localRotationZ +
                parent.worldRotationX * localRotationY -
                parent.worldRotationY * localRotationX +
                parent.worldRotationZ * localRotationW;
            
            // Scale: multiply by parent scale
            worldScaleX = localScaleX * parentScaleX;
            worldScaleY = localScaleY * parentScaleY;
            worldScaleZ = localScaleZ * parentScaleZ;
        }
        
        worldTransformDirty = false;
    }
    
    // =========================================================================
    // Local Transform Getters and Setters
    // =========================================================================
    
    public float getLocalPositionX() {
        return localPositionX;
    }
    
    public void setLocalPositionX(float localPositionX) {
        this.localPositionX = localPositionX;
        markWorldTransformDirty();
    }
    
    public float getLocalPositionY() {
        return localPositionY;
    }
    
    public void setLocalPositionY(float localPositionY) {
        this.localPositionY = localPositionY;
        markWorldTransformDirty();
    }
    
    public float getLocalPositionZ() {
        return localPositionZ;
    }
    
    public void setLocalPositionZ(float localPositionZ) {
        this.localPositionZ = localPositionZ;
        markWorldTransformDirty();
    }
    
    public void setLocalPosition(float x, float y, float z) {
        this.localPositionX = x;
        this.localPositionY = y;
        this.localPositionZ = z;
        markWorldTransformDirty();
    }
    
    public void setLocalPosition(float[] position) {
        if (position != null && position.length >= 3) {
            this.localPositionX = position[0];
            this.localPositionY = position[1];
            this.localPositionZ = position[2];
            markWorldTransformDirty();
        }
    }
    
    public float getLocalRotationX() {
        return localRotationX;
    }
    
    public void setLocalRotationX(float localRotationX) {
        this.localRotationX = localRotationX;
        markWorldTransformDirty();
    }
    
    public float getLocalRotationY() {
        return localRotationY;
    }
    
    public void setLocalRotationY(float localRotationY) {
        this.localRotationY = localRotationY;
        markWorldTransformDirty();
    }
    
    public float getLocalRotationZ() {
        return localRotationZ;
    }
    
    public void setLocalRotationZ(float localRotationZ) {
        this.localRotationZ = localRotationZ;
        markWorldTransformDirty();
    }
    
    public float getLocalRotationW() {
        return localRotationW;
    }
    
    public void setLocalRotationW(float localRotationW) {
        this.localRotationW = localRotationW;
        markWorldTransformDirty();
    }
    
    public void setLocalRotation(float x, float y, float z, float w) {
        this.localRotationX = x;
        this.localRotationY = y;
        this.localRotationZ = z;
        this.localRotationW = w;
        markWorldTransformDirty();
    }
    
    public float getLocalScaleX() {
        return localScaleX;
    }
    
    public void setLocalScaleX(float localScaleX) {
        this.localScaleX = localScaleX;
        markWorldTransformDirty();
    }
    
    public float getLocalScaleY() {
        return localScaleY;
    }
    
    public void setLocalScaleY(float localScaleY) {
        this.localScaleY = localScaleY;
        markWorldTransformDirty();
    }
    
    public float getLocalScaleZ() {
        return localScaleZ;
    }
    
    public void setLocalScaleZ(float localScaleZ) {
        this.localScaleZ = localScaleZ;
        markWorldTransformDirty();
    }
    
    public void setLocalScale(float x, float y, float z) {
        this.localScaleX = x;
        this.localScaleY = y;
        this.localScaleZ = z;
        markWorldTransformDirty();
    }
    
    public void setLocalScale(float scale) {
        this.localScaleX = scale;
        this.localScaleY = scale;
        this.localScaleZ = scale;
        markWorldTransformDirty();
    }
    
    // =========================================================================
    // World Transform Getters (Calculated)
    // =========================================================================
    
    public float getWorldPositionX() {
        updateWorldTransform();
        return worldPositionX;
    }
    
    public float getWorldPositionY() {
        updateWorldTransform();
        return worldPositionY;
    }
    
    public float getWorldPositionZ() {
        updateWorldTransform();
        return worldPositionZ;
    }
    
    public float getWorldRotationX() {
        updateWorldTransform();
        return worldRotationX;
    }
    
    public float getWorldRotationY() {
        updateWorldTransform();
        return worldRotationY;
    }
    
    public float getWorldRotationZ() {
        updateWorldTransform();
        return worldRotationZ;
    }
    
    public float getWorldRotationW() {
        updateWorldTransform();
        return worldRotationW;
    }
    
    public float getWorldScaleX() {
        updateWorldTransform();
        return worldScaleX;
    }
    
    public float getWorldScaleY() {
        updateWorldTransform();
        return worldScaleY;
    }
    
    public float getWorldScaleZ() {
        updateWorldTransform();
        return worldScaleZ;
    }
    
    // =========================================================================
    // Lifecycle Management
    // =========================================================================
    
    /**
     * Called when the node is instantiated.
     */
    public void instantiate() {
        if (instantiated) {
            return;
        }
        instantiated = true;
        
        for (Component component : components) {
            component.instantiate();
        }
    }
    
    /**
     * Called when the node is attached to a scene.
     */
    public void onAttach() {
        if (attached) {
            return;
        }
        attached = true;
        setScene(parent != null ? parent.scene : null);
        
        for (Component component : components) {
            component.onAttach();
        }
        
        for (Node child : children) {
            child.onAttach();
        }
    }
    
    /**
     * Called when the node is prepared for use.
     */
    public void prepare() {
        if (prepared) {
            return;
        }
        prepared = true;
        
        for (Component component : components) {
            component.prepare();
        }
        
        for (Node child : children) {
            child.prepare();
        }
    }
    
    /**
     * Called when the node is ready to begin operation.
     */
    public void ready() {
        if (ready) {
            return;
        }
        ready = true;
        
        for (Component component : components) {
            component.ready();
        }
        
        for (Node child : children) {
            child.ready();
        }
    }
    
    /**
     * Called each frame to update the node.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void update(float delta) {
        if (!enabled) {
            return;
        }
        
        for (Component component : components) {
            if (component.isEnabled()) {
                component.update(delta);
            }
        }
        
        for (Node child : children) {
            child.update(delta);
        }
    }
    
    /**
     * Called each frame for physics updates.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void physicsUpdate(float delta) {
        if (!enabled) {
            return;
        }
        
        for (Component component : components) {
            if (component.isEnabled()) {
                component.physicsUpdate(delta);
            }
        }
        
        for (Node child : children) {
            child.physicsUpdate(delta);
        }
    }
    
    /**
     * Called when the node is enabled.
     */
    public void onEnable() {
        for (Component component : components) {
            component.onEnable();
        }
        
        for (Node child : children) {
            child.onEnable();
        }
    }
    
    /**
     * Called when the node is disabled.
     */
    public void onDisable() {
        for (Component component : components) {
            component.onDisable();
        }
        
        for (Node child : children) {
            child.onDisable();
        }
    }
    
    /**
     * Called when the node is destroyed.
     */
    public void destroy() {
        if (!attached) {
            return;
        }
        
        for (Node child : children) {
            child.destroy();
        }
        
        for (Component component : components) {
            component.onDisable();
            component.onDetach();
        }
        
        onDestroy.emit(this);
        attached = false;
    }
    
    // =========================================================================
    // Signal Connections
    // =========================================================================
    
    public Signal<Node> onChildAdded() {
        return onChildAdded;
    }
    
    public Signal<Node> onChildRemoved() {
        return onChildRemoved;
    }
    
    public Signal<Component> onComponentAdded() {
        return onComponentAdded;
    }
    
    public Signal<Component> onComponentRemoved() {
        return onComponentRemoved;
    }
    
    public Signal<Node> onDestroy() {
        return onDestroy;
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
        this.name = name != null ? name : "Node";
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description != null ? description : "";
    }
    
    public boolean isVisible() {
        return visible;
    }
    
    public void setVisible(boolean visible) {
        this.visible = visible;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    public void setEnabled(boolean enabled) {
        if (this.enabled == enabled) {
            return;
        }
        this.enabled = enabled;
        if (enabled) {
            onEnable();
        } else {
            onDisable();
        }
    }
    
    public int getIndex() {
        return index;
    }
    
    public void setIndex(int index) {
        this.index = index;
    }
    
    public boolean isAttached() {
        return attached;
    }
    
    private void setAttached(boolean attached) {
        this.attached = attached;
    }
    
    public boolean isInstantiated() {
        return instantiated;
    }
    
    public boolean isPrepared() {
        return prepared;
    }
    
    public boolean isReady() {
        return ready;
    }
    
    public boolean isStarted() {
        return started;
    }
    
    public void setStarted(boolean started) {
        this.started = started;
    }
    
    public Scene getScene() {
        return scene;
    }
    
    void setScene(Scene scene) {
        this.scene = scene;
        for (Node child : children) {
            child.setScene(scene);
        }
    }
    
    // =========================================================================
    // Utility Methods
    // =========================================================================
    
    /**
     * Creates a deep copy of this node.
     *
     * @return A new node that is a copy of this one
     */
    public Node copy() {
        Node copy = new Node(name);
        copy.description = description;
        copy.visible = visible;
        copy.enabled = enabled;
        copy.localPositionX = localPositionX;
        copy.localPositionY = localPositionY;
        copy.localPositionZ = localPositionZ;
        copy.localRotationX = localRotationX;
        copy.localRotationY = localRotationY;
        copy.localRotationZ = localRotationZ;
        copy.localRotationW = localRotationW;
        copy.localScaleX = localScaleX;
        copy.localScaleY = localScaleY;
        copy.localScaleZ = localScaleZ;
        
        // Copy children
        for (Node child : children) {
            Node childCopy = child.copy();
            copy.addChild(childCopy);
        }
        
        // Copy components
        for (Component component : components) {
            Component componentCopy = component.copy();
            copy.addComponent(componentCopy);
        }
        
        return copy;
    }
    
    /**
     * Duplicates this node and adds it as a sibling.
     *
     * @return The duplicated node
     */
    public Node duplicate() {
        Node duplicate = copy();
        if (parent != null) {
            parent.addChild(duplicate);
        }
        return duplicate;
    }
    
    /**
     * Reparents this node under a new parent.
     *
     * @param newParent The new parent node
     * @return true if the reparenting was successful
     */
    public boolean reparent(Node newParent) {
        if (parent != null) {
            parent.removeChild(this);
        }
        return newParent.addChild(this);
    }
    
    /**
     * Gets the path from the root to this node.
     *
     * @return A list of nodes from root to this node
     */
    public List<Node> getPathFromRoot() {
        List<Node> path = new ArrayList<>();
        Node current = this;
        while (current != null) {
            path.add(0, current);
            current = current.parent;
        }
        return path;
    }
    
    /**
     * Gets the depth of this node in the hierarchy.
     *
     * @return The depth (0 for root nodes)
     */
    public int getDepth() {
        int depth = 0;
        Node current = parent;
        while (current != null) {
            depth++;
            current = current.parent;
        }
        return depth;
    }
    
    // =========================================================================
    // Iterable Implementation
    // =========================================================================
    
    @Override
    public Iterator<Node> iterator() {
        return children.iterator();
    }
    
    // =========================================================================
    // Comparable Implementation
    // =========================================================================
    
    @Override
    public int compareTo(Node other) {
        return Integer.compare(this.index, other.index);
    }
    
    // =========================================================================
    // Object Methods
    // =========================================================================
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Node node = (Node) obj;
        return uuid.equals(node.uuid);
    }
    
    @Override
    public int hashCode() {
        return uuid.hashCode();
    }
    
    @Override
    public String toString() {
        return "Node{" +
            "name='" + name + '\'' +
            ", uuid=" + uuid +
            ", childCount=" + children.size() +
            ", componentCount=" + components.size() +
            '}';
    }
}
