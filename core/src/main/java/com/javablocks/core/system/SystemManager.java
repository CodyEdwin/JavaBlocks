package com.javablocks.core.system;

import com.javablocks.core.scene.Scene;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SystemManager manages all engine systems, providing centralized control over
 * subsystem lifecycle and update ordering. Systems are registered with the manager
 * and receive callbacks for initialization, scene changes, and per-frame updates.
 *
 * The SystemManager ensures that systems are updated in the correct order based
 * on their priority values. Lower priority values are updated first, allowing
 * foundational systems like input handling to execute before dependent systems
 * like AI or physics.
 *
 * Features include:
 * - System registration and unregistration
 * - Priority-based update ordering
 * - Scene change callbacks
 * - Thread-safe operation
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 */
public class SystemManager {
    
    // Singleton instance
    private static SystemManager instance;
    
    // Registered systems
    private final Map<Class<? extends System>, System> systems = new ConcurrentHashMap<>();
    private final List<System> updateOrder = new ArrayList<>();
    private final Map<String, System> systemsByName = new ConcurrentHashMap<>();
    
    // Current scene
    private Scene currentScene = null;
    
    // State
    private boolean initialized = false;
    
    /**
     * Gets the singleton instance.
     *
     * @return The SystemManager instance
     */
    public static synchronized SystemManager getInstance() {
        if (instance == null) {
            instance = new SystemManager();
        }
        return instance;
    }
    
    /**
     * Creates a new SystemManager.
     */
    private SystemManager() {
    }
    
    // =========================================================================
    // System Registration
    // =========================================================================
    
    /**
     * Registers a system with the manager.
     *
     * @param system The system to register
     * @return true if the system was registered successfully
     */
    public boolean registerSystem(System system) {
        if (system == null) {
            return false;
        }
        
        Class<? extends System> clazz = system.getClass();
        if (systems.containsKey(clazz)) {
            return false;
        }
        
        systems.put(clazz, system);
        systemsByName.put(system.getName(), system);
        updateOrder.add(system);
        sortSystems();
        
        return true;
    }
    
    /**
     * Unregisters a system from the manager.
     *
     * @param system The system to unregister
     * @return true if the system was unregistered successfully
     */
    public boolean unregisterSystem(System system) {
        if (system == null) {
            return false;
        }
        
        Class<? extends System> clazz = system.getClass();
        if (!systems.containsKey(clazz)) {
            return false;
        }
        
        systems.remove(clazz);
        systemsByName.remove(system.getName());
        updateOrder.remove(system);
        
        return true;
    }
    
    /**
     * Unregisters a system by class.
     *
     * @param clazz The class of the system to unregister
     * @return The unregistered system, or null if not found
     */
    public System unregisterSystem(Class<? extends System> clazz) {
        System system = systems.remove(clazz);
        if (system != null) {
            systemsByName.remove(system.getName());
            updateOrder.remove(system);
        }
        return system;
    }
    
    /**
     * Gets a system by class.
     *
     * @param clazz The class of the system to get
     * @return The system, or null if not found
     */
    @SuppressWarnings("unchecked")
    public <T extends System> T getSystem(Class<T> clazz) {
        return (T) systems.get(clazz);
    }
    
    /**
     * Gets a system by name.
     *
     * @param name The name of the system to get
     * @return The system, or null if not found
     */
    public System getSystem(String name) {
        return systemsByName.get(name);
    }
    
    /**
     * Gets all registered systems.
     *
     * @return An unmodifiable collection of all systems
     */
    public Collection<System> getSystems() {
        return Collections.unmodifiableCollection(systems.values());
    }
    
    // =========================================================================
    // Initialization
    // =========================================================================
    
    /**
     * Initializes all registered systems.
     */
    public void initialize() {
        if (initialized) {
            return;
        }
        
        for (System system : systems.values()) {
            system.initialize();
        }
        
        initialized = true;
    }
    
    /**
     * Shuts down all registered systems.
     */
    public void shutdown() {
        if (!initialized) {
            return;
        }
        
        for (System system : systems.values()) {
            system.shutdown();
        }
        
        systems.clear();
        systemsByName.clear();
        updateOrder.clear();
        
        initialized = false;
    }
    
    // =========================================================================
    // Update
    // =========================================================================
    
    /**
     * Updates all systems.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void update(float delta) {
        if (!initialized) {
            initialize();
        }
        
        for (System system : updateOrder) {
            system.update(delta);
        }
    }
    
    /**
     * Updates physics for all systems.
     *
     * @param delta The time elapsed since the last frame, in seconds
     */
    public void physicsUpdate(float delta) {
        for (System system : updateOrder) {
            system.physicsUpdate(delta);
        }
    }
    
    // =========================================================================
    // Scene Management
    // =========================================================================
    
    /**
     * Sets the current scene.
     *
     * @param scene The new scene, or null to clear
     */
    public void setScene(Scene scene) {
        if (currentScene == scene) {
            return;
        }
        
        // Detach from old scene
        if (currentScene != null) {
            for (System system : systems.values()) {
                system.onSceneDetached();
            }
        }
        
        currentScene = scene;
        
        // Attach to new scene
        if (currentScene != null) {
            for (System system : systems.values()) {
                system.onSceneAttached(currentScene);
            }
        }
    }
    
    /**
     * Gets the current scene.
     *
     * @return The current scene, or null if no scene is set
     */
    public Scene getScene() {
        return currentScene;
    }
    
    /**
     * Notifies systems that a scene was loaded.
     *
     * @param scene The loaded scene
     */
    public void notifySceneLoaded(Scene scene) {
        for (System system : systems.values()) {
            system.onSceneLoaded(scene);
        }
    }
    
    /**
     * Notifies systems that a scene was unloaded.
     *
     * @param scene The unloaded scene
     */
    public void notifySceneUnloaded(Scene scene) {
        for (System system : systems.values()) {
            system.onSceneUnloaded(scene);
        }
    }
    
    // =========================================================================
    // Utility Methods
    // =========================================================================
    
    private void sortSystems() {
        updateOrder.sort(Comparator.comparingInt(System::getPriority));
    }
    
    /**
     * Checks if the manager is initialized.
     *
     * @return true if initialized
     */
    public boolean isInitialized() {
        return initialized;
    }
    
    /**
     * Gets the number of registered systems.
     *
     * @return The number of systems
     */
    public int getSystemCount() {
        return systems.size();
    }
    
    // =========================================================================
    // Object Methods
    // =========================================================================
    
    @Override
    public String toString() {
        return "SystemManager{" +
            "systemCount=" + systems.size() +
            ", initialized=" + initialized +
            ", hasScene=" + (currentScene != null) +
            '}';
    }
}
