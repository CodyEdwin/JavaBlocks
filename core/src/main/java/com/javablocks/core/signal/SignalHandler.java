package com.javablocks.core.signal;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * SignalHandler is the base interface for objects that can receive signal emissions.
 * This interface defines the contract for handlers that respond to signals emitted
 * by components and other game objects.
 *
 * Implementations of this interface can be connected to signals to receive
 * notifications when those signals are emitted. The handler's invoke method
 * is called with the signal data when the signal is emitted.
 *
 * Common implementations include:
 * - MethodSignalHandler: Wraps an object method for signal handling
 * - ConsumerSignalHandler: Wraps a Consumer lambda for signal handling
 * - RunnableSignalHandler: Wraps a Runnable for parameterless signals
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 *
 * @param <T> The type of data this handler accepts
 */
public interface SignalHandler<T> {
    
    /**
     * Gets the unique identifier for this handler.
     *
     * @return The handler's UUID
     */
    UUID getId();
    
    /**
     * Invokes this handler with the given data.
     *
     * @param data The signal data
     */
    void invoke(T data);
    
    /**
     * Checks if this handler is still connected.
     *
     * @return true if the handler is connected
     */
    boolean isConnected();
    
    /**
     * Sets whether this handler is connected.
     *
     * @param connected The new connected state
     */
    void setConnected(boolean connected);
    
    /**
     * Checks if this handler should auto-disconnect after first emission.
     *
     * @return true if auto-disconnect is enabled
     */
    boolean isAutoDisconnect();
    
    /**
     * Sets whether this handler should auto-disconnect after first emission.
     *
     * @param autoDisconnect The new auto-disconnect state
     */
    void setAutoDisconnect(boolean autoDisconnect);
    
    /**
     * Gets the priority of this handler.
     * Higher priority handlers are called first during emission.
     *
     * @return The handler priority
     */
    int getPriority();
    
    /**
     * Sets the priority of this handler.
     *
     * @param priority The new priority
     */
    void setPriority(int priority);
    
    /**
     * Gets the object that owns this handler, if any.
     *
     * @return The owner object, or null if no owner
     */
    Object getOwner();
}
