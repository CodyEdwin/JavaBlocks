package com.javablocks.core.system;

import com.javablocks.core.scene.Scene;

/**
 * System provides a base class for engine subsystems that need to be updated
 * and managed globally. Systems operate on scenes and their contents, providing
 * shared functionality like rendering, physics, audio, and input handling.
 *
 * Unlike components which are attached to individual nodes, systems are typically
 * singletons that manage entire subsystems. They receive scene references and
 * can iterate over all nodes and components to perform their functions.
 *
 * The System class provides the following functionality:
 * - Lifecycle management (initialize, shutdown)
 * - Per-frame update processing
 * - Scene attachment and detachment
 * - Priority-based execution ordering
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 */
public abstract class System {
    
    // System identification
    private final String name;
    private final int priority;
    
    // State
    private boolean initialized = false;
    private boolean active = true;
    
    // Scene reference
    private Scene currentScene = null;
    
    /**
     * Creates a new system with the default name and priority.
     */
    public System() {
        this(System.class.getSimpleName(), 0);
    }
    
    /**
     * Creates a new system with the specified name and priority.
     *
     * @param name The system name
     * @param priority The execution priority (lower values execute first)
     */
    public System(String name, int priority) {
        this.name = name;
        this.priority = priority;
    }
    
    /**
     * Initializes this system.
     * Called once when the system is first used.
     */
    public final void initialize() {
        if (initialized) {
            return;
        }
        onInitialize();
        initialized = true;
    }
    
    /**
     * Called during initialization. Override to provide custom initialization logic.
     */
    protected void onInitialize() {
        // Default implementation does nothing
    }
    
    /**
     * Shuts down this system.
     * Called when the system is no longer needed.
     */
    public final void shutdown() {
        if (!initialized) {
            return;
        }
        onShutdown();
        initialized = false;
    }
    
    /**
     * Called during shutdown. Override to provide custom shutdown logic.
     */
    protected void onShutdown() {
        // Default implementation does nothing
    }
    
    /**
     * Updates this system.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public final void update(float delta) {
        if (!active || !initialized) {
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
     * Updates physics for this system.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public final void physicsUpdate(float delta) {
        if (!active || !initialized) {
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
     * Called when a scene is attached to this system.
     *
     * @param scene The newly attached scene
     */
    public void onSceneAttached(Scene scene) {
        currentScene = scene;
    }
    
    /**
     * Called when the current scene is detached from this system.
     */
    public void onSceneDetached() {
        currentScene = null;
    }
    
    /**
     * Called when the scene is loaded.
     *
     * @param scene The loaded scene
     */
    public void onSceneLoaded(Scene scene) {
        // Default implementation does nothing
    }
    
    /**
     * Called when the scene is unloaded.
     *
     * @param scene The unloaded scene
     */
    public void onSceneUnloaded(Scene scene) {
        // Default implementation does nothing
    }
    
    // =========================================================================
    // Getters and Setters
    // =========================================================================
    
    /**
     * Gets the system name.
     *
     * @return The system name
     */
    public String getName() {
        return name;
    }
    
    /**
     * Gets the system priority.
     *
     * @return The execution priority
     */
    public int getPriority() {
        return priority;
    }
    
    /**
     * Checks if this system is initialized.
     *
     * @return true if initialized
     */
    public boolean isInitialized() {
        return initialized;
    }
    
    /**
     * Checks if this system is active.
     *
     * @return true if active
     */
    public boolean isActive() {
        return active;
    }
    
    /**
     * Sets whether this system is active.
     *
     * @param active The new active state
     */
    public void setActive(boolean active) {
        this.active = active;
    }
    
    /**
     * Gets the current scene.
     *
     * @return The current scene, or null if no scene is attached
     */
    public Scene getCurrentScene() {
        return currentScene;
    }
    
    // =========================================================================
    // Object Methods
    // =========================================================================
    
    @Override
    public String toString() {
        return "System{" +
            "name='" + name + '\'' +
            ", priority=" + priority +
            ", initialized=" + initialized +
            ", active=" + active +
            '}';
    }
}
