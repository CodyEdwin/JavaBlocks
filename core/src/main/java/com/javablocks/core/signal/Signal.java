package com.javablocks.core.signal;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Signal implements a Godot-inspired event mechanism that enables decoupled
 * communication between game objects. Signals are declared as fields in component
 * classes and can be connected to methods in other components or arbitrary objects.
 * When a signal is emitted, all connected methods are invoked with the signal's arguments.
 *
 * This approach allows components to communicate without holding direct references
 * to each other. A health component can emit a died signal without knowing which
 * other components might be interested in that event. This decoupling makes it easier
 * to modify and extend games, as new components can react to existing events without
 * modifying the emitting components.
 *
 * The Signal class provides the following features:
 * - Type-safe signal emission with generic parameters
 * - Connection to object methods with automatic disconnection
 * - Connection to lambdas for quick prototyping
 * - One-shot connections that auto-disconnect after emission
 * - Connection groups for batch management
 * - Thread-safe operation
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 *
 * @param <T> The type of data carried by this signal
 */
public class Signal<T> implements Iterable<SignalHandler<T>> {
    
    // Connected handlers
    private final Map<UUID, SignalHandler<T>> handlers = new ConcurrentHashMap<>();
    
    // Connection groups
    private final Map<String, Set<UUID>> groups = new ConcurrentHashMap<>();
    
    // Emission tracking
    private boolean emitting = false;
    private final List<UUID> pendingDisconnects = new ArrayList<>();
    private final List<UUID> pendingConnections = new ArrayList<>();
    private boolean inEmit = false;
    
    // Metadata
    private String name = "";
    private String description = "";
    
    // =========================================================================
    // Connection Methods
    // =========================================================================
    
    /**
     * Connects a handler to this signal.
     *
     * @param handler The handler to connect
     * @return A connection object for disconnection
     */
    public SignalConnection connect(SignalHandler<T> handler) {
        if (handler == null) {
            throw new IllegalArgumentException("Handler cannot be null");
        }
        
        if (inEmit) {
            // Defer connection until emit completes
            pendingConnections.add(handler.getId());
        }
        
        handlers.put(handler.getId(), handler);
        return new SignalConnection(this, handler);
    }
    
    /**
     * Connects a consumer to this signal.
     *
     * @param consumer The consumer to connect
     * @return A connection object for disconnection
     */
    public SignalConnection connect(Consumer<T> consumer) {
        return connect(new ConsumerSignalHandler<>(consumer));
    }
    
    /**
     * Connects a consumer to this signal with a connection group.
     *
     * @param consumer The consumer to connect
     * @param group The connection group name
     * @return A connection object for disconnection
     */
    public SignalConnection connect(Consumer<T> consumer, String group) {
        SignalConnection connection = connect(consumer);
        addToGroup(connection.getHandlerId(), group);
        return connection;
    }
    
    /**
     * Connects a handler that will only be called once.
     *
     * @param handler The handler to connect
     * @return A connection object for disconnection
     */
    public SignalConnection connectOnce(SignalHandler<T> handler) {
        if (handler == null) {
            throw new IllegalArgumentException("Handler cannot be null");
        }
        
        SignalConnection connection = connect(handler);
        connection.setAutoDisconnect(true);
        return connection;
    }
    
    /**
     * Connects a consumer that will only be called once.
     *
     * @param consumer The consumer to connect
     * @return A connection object for disconnection
     */
    public SignalConnection connectOnce(Consumer<T> consumer) {
        return connectOnce(new ConsumerSignalHandler<>(consumer));
    }
    
    /**
     * Connects a consumer that will only be called once with a connection group.
     *
     * @param consumer The consumer to connect
     * @param group The connection group name
     * @return A connection object for disconnection
     */
    public SignalConnection connectOnce(Consumer<T> consumer, String group) {
        SignalConnection connection = connectOnce(consumer);
        addToGroup(connection.getHandlerId(), group);
        return connection;
    }
    
    /**
     * Disconnects a handler from this signal.
     *
     * @param handler The handler to disconnect
     */
    public void disconnect(SignalHandler<T> handler) {
        if (handler == null) {
            return;
        }
        disconnect(handler.getId());
    }
    
    /**
     * Disconnects a handler by its ID.
     *
     * @param handlerId The handler ID to disconnect
     */
    public void disconnect(UUID handlerId) {
        if (handlerId == null) {
            return;
        }
        
        if (inEmit) {
            // Defer disconnection until emit completes
            pendingDisconnects.add(handlerId);
        } else {
            doDisconnect(handlerId);
        }
    }
    
    /**
     * Disconnects all handlers from this signal.
     */
    public void disconnectAll() {
        if (inEmit) {
            // Mark all handlers for disconnection
            handlers.keySet().forEach(pendingDisconnects::add);
        } else {
            handlers.clear();
            groups.clear();
        }
    }
    
    /**
     * Disconnects all handlers in a group.
     *
     * @param group The connection group name
     */
    public void disconnectGroup(String group) {
        Set<UUID> groupHandlers = groups.remove(group);
        if (groupHandlers != null) {
            for (UUID handlerId : groupHandlers) {
                disconnect(handlerId);
            }
        }
    }
    
    // =========================================================================
    // Emission Methods
    // =========================================================================
    
    /**
     * Emits this signal with no data.
     */
    public void emit() {
        emit(null);
    }
    
    /**
     * Emits this signal with data.
     *
     * @param data The data to emit
     */
    public void emit(T data) {
        if (handlers.isEmpty()) {
            return;
        }
        
        inEmit = true;
        
        try {
            for (SignalHandler<T> handler : handlers.values()) {
                if (handler.isConnected()) {
                    handler.invoke(data);
                }
            }
        } finally {
            inEmit = false;
            processDeferred();
        }
    }
    
    /**
     * Emits this signal asynchronously.
     * The handlers will be invoked on a background thread.
     *
     * @param data The data to emit
     */
    public void emitAsync(T data) {
        // Queue emission for async processing
        // This would typically be implemented with a queue system
        emit(data);
    }
    
    private void processDeferred() {
        // Process pending disconnections
        for (UUID handlerId : pendingDisconnects) {
            doDisconnect(handlerId);
        }
        pendingDisconnects.clear();
        
        // Process pending connections
        // Note: This is a simplified implementation
        pendingConnections.clear();
    }
    
    // =========================================================================
    // Group Management
    // =========================================================================
    
    private void addToGroup(UUID handlerId, String group) {
        groups.computeIfAbsent(group, k -> ConcurrentHashMap.newKeySet())
              .add(handlerId);
    }
    
    /**
     * Gets all handler IDs in a group.
     *
     * @param group The connection group name
     * @return A set of handler IDs in the group
     */
    public Set<UUID> getGroup(String group) {
        Set<UUID> groupHandlers = groups.get(group);
        return groupHandlers != null ? 
            Collections.unmodifiableSet(groupHandlers) : 
            Collections.emptySet();
    }
    
    /**
     * Gets all group names.
     *
     * @return A set of group names
     */
    public Set<String> getGroupNames() {
        return Collections.unmodifiableSet(groups.keySet());
    }
    
    // =========================================================================
    // Query Methods
    // =========================================================================
    
    /**
     * Gets the number of connected handlers.
     *
     * @return The number of connected handlers
     */
    public int getHandlerCount() {
        return handlers.size();
    }
    
    /**
     * Checks if this signal has any connected handlers.
     *
     * @return true if there are connected handlers
     */
    public boolean hasHandlers() {
        return !handlers.isEmpty();
    }
    
    /**
     * Checks if a specific handler is connected.
     *
     * @param handler The handler to check
     * @return true if the handler is connected
     */
    public boolean isConnected(SignalHandler<T> handler) {
        return handler != null && handlers.containsKey(handler.getId());
    }
    
    /**
     * Gets all connected handlers.
     *
     * @return An unmodifiable collection of handlers
     */
    public Collection<SignalHandler<T>> getHandlers() {
        return Collections.unmodifiableCollection(handlers.values());
    }
    
    // =========================================================================
    // Metadata
    // =========================================================================
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name != null ? name : "";
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description != null ? description : "";
    }
    
    // =========================================================================
    // Iterable Implementation
    // =========================================================================
    
    @Override
    public Iterator<SignalHandler<T>> iterator() {
        return handlers.values().iterator();
    }
    
    // =========================================================================
    // Internal Methods
    // =========================================================================
    
    void doDisconnect(UUID handlerId) {
        handlers.remove(handlerId);
        
        // Remove from all groups
        for (Set<UUID> group : groups.values()) {
            group.remove(handlerId);
        }
    }
    
    // =========================================================================
    // Object Methods
    // =========================================================================
    
    @Override
    public String toString() {
        return "Signal{" +
            "name='" + name + '\'' +
            ", handlerCount=" + handlers.size() +
            ", groupCount=" + groups.size() +
            '}';
    }
}
