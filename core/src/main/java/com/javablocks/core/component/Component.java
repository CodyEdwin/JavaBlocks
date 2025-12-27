package com.javablocks.core.component;

import com.javablocks.core.scene.Node;
import com.javablocks.core.scene.Scene;
import com.javablocks.core.signal.Signal;

import java.util.UUID;

/**
 * Component is the base class for all functionality that can be attached to a Node.
 * Components encapsulate specific pieces of behavior or data, such as rendering,
 * physics, audio, or gameplay logic. This component-based architecture enables
 * flexible composition of game objects from reusable parts.
 *
 * Each component type defines a specific capability. For example, a RenderComponent
 * handles visual representation, a PhysicsComponent handles collision simulation,
 * and a ControllerComponent handles player input and AI behavior. By combining
 * different components, you can create diverse game objects without writing
 * specialized classes for each type.
 *
 * The Component class provides the following core functionality:
 * - Lifecycle management (attach, enable, disable, detach)
 * - Per-frame update processing
 * - Event signal emission and handling
 * - Reference to the host node
 * - Property serialization support
 *
 * Components communicate through several mechanisms. The signal system allows
 * components to emit events that other components can listen for, enabling loose
 * coupling between different game systems. Components can also access their host
 * node to interact with the scene graph or other components attached to the same node.
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 */
public abstract class Component implements Cloneable {
    
    // Component identification
    private UUID uuid = UUID.randomUUID();
    private String name = "Component";
    private String description = "";
    private boolean enabled = true;
    private boolean isInstance = false;
    
    // Owner node
    private Node node = null;
    
    // Execution order (lower values execute first)
    private int executionOrder = 0;
    
    // Lifecycle state
    private boolean instantiated = false;
    private boolean attached = false;
    private boolean prepared = false;
    private boolean ready = false;
    
    // Signals for common events
    private final Signal<Component> onEnabled = new Signal<>();
    private final Signal<Component> onDisabled = new Signal<>();
    private Signal<Component> onDestroyed = new Signal<>();
    
    // =========================================================================
    // Lifecycle Methods
    // =========================================================================
    
    /**
     * Called when the component is instantiated.
     * This happens when a component is created, either by code or during deserialization.
     */
    public void instantiate() {
        if (instantiated) {
            return;
        }
        instantiated = true;
        onInstantiate();
    }
    
    /**
     * Called during instantiation. Override to provide custom initialization logic.
     */
    protected void onInstantiate() {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component is attached to a node.
     * This happens after addComponent() is called.
     */
    public void onAttach() {
        if (attached) {
            return;
        }
        attached = true;
        onAttached();
    }
    
    /**
     * Called during attachment. Override to provide custom attach logic.
     *
     * @deprecated Use onAttach() instead
     */
    protected void onAttached() {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component is prepared for use.
     * This happens after all components have been attached to their nodes.
     */
    public void prepare() {
        if (prepared) {
            return;
        }
        prepared = true;
        onPrepare();
    }
    
    /**
     * Called during preparation. Override to provide custom prepare logic.
     */
    protected void onPrepare() {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component is ready to begin operation.
     * This happens after all prepare() calls are complete.
     */
    public void ready() {
        if (ready) {
            return;
        }
        ready = true;
        onReady();
    }
    
    /**
     * Called when ready. Override to provide custom ready logic.
     */
    protected void onReady() {
        // Default implementation does nothing
    }
    
    /**
     * Called each frame to update the component.
     * Override to provide per-frame processing logic.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void update(float delta) {
        if (!enabled) {
            return;
        }
        onUpdate(delta);
    }
    
    /**
     * Called during update. Override to provide custom update logic.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    protected void onUpdate(float delta) {
        // Default implementation does nothing
    }
    
    /**
     * Called each frame for physics updates.
     * Override to provide physics-specific processing logic.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void physicsUpdate(float delta) {
        if (!enabled) {
            return;
        }
        onPhysicsUpdate(delta);
    }
    
    /**
     * Called during physics update. Override to provide custom physics logic.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    protected void onPhysicsUpdate(float delta) {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component is enabled.
     * This happens when setEnabled(true) is called or when the owner node is enabled.
     */
    public void onEnable() {
        enabled = true;
        onEnabled.emit(this);
        onEnableCalled();
    }
    
    /**
     * Called when enabled. Override to provide custom enable logic.
     */
    protected void onEnableCalled() {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component is disabled.
     * This happens when setEnabled(false) is called or when the owner node is disabled.
     */
    public void onDisable() {
        enabled = false;
        onDisabled.emit(this);
        onDisableCalled();
    }
    
    /**
     * Called when disabled. Override to provide custom disable logic.
     */
    protected void onDisableCalled() {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component is detached from a node.
     * This happens during removeComponent() or when the owner node is destroyed.
     */
    public void onDetach() {
        onDetached();
        attached = false;
    }
    
    /**
     * Called during detachment. Override to provide custom detach logic.
     *
     * @deprecated Use onDetach() instead
     */
    protected void onDetached() {
        // Default implementation does nothing
    }
    
    /**
     * Called when the component or its owner node is being destroyed.
     * Override to provide cleanup logic.
     */
    public void onDestroy() {
        onDestroyed.emit(this);
        onDestroyCalled();
    }
    
    /**
     * Called during destruction. Override to provide custom destroy logic.
     */
    protected void onDestroyCalled() {
        // Default implementation does nothing
    }
    
    // =========================================================================
    // Signal Methods
    // =========================================================================
    
    /**
     * Gets the signal emitted when this component is enabled.
     *
     * @return The onEnabled signal
     */
    public Signal<Component> onEnabled() {
        return onEnabled;
    }
    
    /**
     * Gets the signal emitted when this component is disabled.
     *
     * @return The onDisabled signal
     */
    public Signal<Component> onDisabled() {
        return onDisabled;
    }
    
    /**
     * Gets the signal emitted when this component is destroyed.
     *
     * @return The onDestroy signal
     */
    public Signal<Component> onDestroyed() {
        return onDestroyed;
    }
    
    // =========================================================================
    // Node Reference
    // =========================================================================
    
    /**
     * Gets the node that owns this component.
     *
     * @return The owner node, or null if not attached
     */
    public Node getNode() {
        return node;
    }
    
    /**
     * Sets the node that owns this component.
     * This is called automatically by Node.addComponent().
     *
     * @param node The owner node
     */
    public void setNode(Node node) {
        this.node = node;
    }
    
    /**
     * Gets the scene that contains this component's node.
     *
     * @return The containing scene, or null if not attached
     */
    public Scene getScene() {
        return node != null ? node.getScene() : null;
    }
    
    // =========================================================================
    // Getters and Setters
    // =========================================================================
    
    /**
     * Gets the unique identifier for this component.
     *
     * @return The component's UUID
     */
    public UUID getUuid() {
        return uuid;
    }
    
    /**
     * Gets the name of this component.
     *
     * @return The component name
     */
    public String getName() {
        return name;
    }
    
    /**
     * Sets the name of this component.
     *
     * @param name The new name
     */
    public void setName(String name) {
        this.name = name != null ? name : "Component";
    }
    
    /**
     * Gets the description of this component.
     *
     * @return The component description
     */
    public String getDescription() {
        return description;
    }
    
    /**
     * Sets the description of this component.
     *
     * @param description The new description
     */
    public void setDescription(String description) {
        this.description = description != null ? description : "";
    }
    
    /**
     * Checks if this component is enabled.
     *
     * @return true if enabled
     */
    public boolean isEnabled() {
        return enabled;
    }
    
    /**
     * Sets whether this component is enabled.
     *
     * @param enabled The new enabled state
     */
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
    
    /**
     * Gets the execution order for this component.
     * Components with lower execution order values are updated first.
     *
     * @return The execution order
     */
    public int getExecutionOrder() {
        return executionOrder;
    }
    
    /**
     * Sets the execution order for this component.
     * Components with lower execution order values are updated first.
     *
     * @param executionOrder The new execution order
     */
    public void setExecutionOrder(int executionOrder) {
        this.executionOrder = executionOrder;
    }
    
    /**
     * Checks if this component is an instance (runtime-created) vs a template.
     *
     * @return true if this is an instance
     */
    public boolean isInstance() {
        return isInstance;
    }
    
    /**
     * Sets whether this component is an instance.
     *
     * @param isInstance Whether this is an instance
     */
    public void setInstance(boolean isInstance) {
        this.isInstance = isInstance;
    }
    
    /**
     * Checks if this component has been instantiated.
     *
     * @return true if instantiated
     */
    public boolean isInstantiated() {
        return instantiated;
    }
    
    /**
     * Checks if this component has been attached to a node.
     *
     * @return true if attached
     */
    public boolean isAttached() {
        return attached;
    }
    
    /**
     * Checks if this component has been prepared.
     *
     * @return true if prepared
     */
    public boolean isPrepared() {
        return prepared;
    }
    
    /**
     * Checks if this component is ready.
     *
     * @return true if ready
     */
    public boolean isReady() {
        return ready;
    }
    
    // =========================================================================
    // Utility Methods
    // =========================================================================
    
    /**
     * Creates a copy of this component.
     *
     * @return A new component that is a copy of this one
     */
    public Component copy() {
        try {
            Component copy = (Component) clone();
        copy.uuid = UUID.randomUUID();
            copy.node = null;
            copy.instantiated = false;
            copy.attached = false;
            copy.prepared = false;
            copy.ready = false;
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new RuntimeException("Failed to copy component", e);
        }
    }
    
    /**
     * Gets the class name of this component.
     *
     * @return The simple class name
     */
    public String getClassName() {
        return getClass().getSimpleName();
    }
    
    /**
     * Gets the full class name of this component.
     *
     * @return The fully qualified class name
     */
    public String getFullClassName() {
        return getClass().getName();
    }
    
    // =========================================================================
    // Object Methods
    // =========================================================================
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Component component = (Component) obj;
        return uuid.equals(component.uuid);
    }
    
    @Override
    public int hashCode() {
        return uuid.hashCode();
    }
    
    @Override
    public String toString() {
        return "Component{" +
            "name='" + name + '\'' +
            ", className='" + getClassName() + '\'' +
            ", uuid=" + uuid +
            ", enabled=" + enabled +
            '}';
    }
}
