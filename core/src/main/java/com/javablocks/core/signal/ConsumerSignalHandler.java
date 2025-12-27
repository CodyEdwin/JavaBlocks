package com.javablocks.core.signal;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * ConsumerSignalHandler wraps a Consumer lambda for use as a signal handler.
 * This allows connecting lambda expressions and method references to signals
 * without requiring separate handler objects.
 *
 * This implementation supports:
 * - Lambda expressions
 * - Method references
 * - Auto-disconnect after first emission
 * - Priority-based invocation ordering
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 *
 * @param <T> The type of data this handler accepts
 */
public class ConsumerSignalHandler<T> implements SignalHandler<T> {
    
    private final UUID id = UUID.randomUUID();
    private final Consumer<T> consumer;
    private final AtomicBoolean connected = new AtomicBoolean(true);
    private final AtomicBoolean autoDisconnect = new AtomicBoolean(false);
    private int priority = 0;
    private final Object owner;
    
    /**
     * Creates a new ConsumerSignalHandler.
     *
     * @param consumer The consumer to invoke
     * @param owner The owner object for tracking (can be null)
     */
    public ConsumerSignalHandler(Consumer<T> consumer, Object owner) {
        this.consumer = consumer;
        this.owner = owner;
    }
    
    /**
     * Creates a new ConsumerSignalHandler with no owner.
     *
     * @param consumer The consumer to invoke
     */
    public ConsumerSignalHandler(Consumer<T> consumer) {
        this(consumer, null);
    }
    
    @Override
    public UUID getId() {
        return id;
    }
    
    @Override
    public void invoke(T data) {
        if (!connected.get()) {
            return;
        }
        
        consumer.accept(data);
        
        if (autoDisconnect.get()) {
            connected.set(false);
        }
    }
    
    @Override
    public boolean isConnected() {
        return connected.get();
    }
    
    @Override
    public void setConnected(boolean connected) {
        this.connected.set(connected);
    }
    
    @Override
    public boolean isAutoDisconnect() {
        return autoDisconnect.get();
    }
    
    @Override
    public void setAutoDisconnect(boolean autoDisconnect) {
        this.autoDisconnect.set(autoDisconnect);
    }
    
    @Override
    public int getPriority() {
        return priority;
    }
    
    @Override
    public void setPriority(int priority) {
        this.priority = priority;
    }
    
    @Override
    public Object getOwner() {
        return owner;
    }
    
    /**
     * Gets the consumer.
     *
     * @return The consumer
     */
    public Consumer<T> getConsumer() {
        return consumer;
    }
    
    @Override
    public String toString() {
        return "ConsumerSignalHandler{" +
            "connected=" + connected.get() +
            ", autoDisconnect=" + autoDisconnect.get() +
            ", priority=" + priority +
            ", hasOwner=" + (owner != null) +
            '}';
    }
}
