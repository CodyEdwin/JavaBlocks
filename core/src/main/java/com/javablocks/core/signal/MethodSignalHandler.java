package com.javablocks.core.signal;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * MethodSignalHandler wraps an object method for use as a signal handler.
 * This allows connecting arbitrary object methods to signals using reflection.
 * The handler will invoke the wrapped method when the signal is emitted.
 *
 * This implementation supports:
 * - Methods with zero or one parameter matching the signal type
 * - Automatic parameter type coercion
 * - Priority-based invocation ordering
 * - Owner tracking for connection management
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 *
 * @param <T> The type of data this handler accepts
 */
public class MethodSignalHandler<T> implements SignalHandler<T> {
    
    private final UUID id = UUID.randomUUID();
    private final Object target;
    private final Method method;
    private final AtomicBoolean connected = new AtomicBoolean(true);
    private final AtomicBoolean autoDisconnect = new AtomicBoolean(false);
    private int priority = 0;
    private final Object owner;
    
    /**
     * Creates a new MethodSignalHandler.
     *
     * @param target The object to invoke the method on
     * @param method The method to invoke
     * @param owner The owner object for tracking (can be the same as target)
     */
    public MethodSignalHandler(Object target, Method method, Object owner) {
        this.target = target;
        this.method = method;
        this.owner = owner != null ? owner : target;
        method.setAccessible(true);
    }
    
    /**
     * Creates a new MethodSignalHandler with no separate owner.
     *
     * @param target The object to invoke the method on
     * @param method The method to invoke
     */
    public MethodSignalHandler(Object target, Method method) {
        this(target, method, null);
    }
    
    @Override
    public UUID getId() {
        return id;
    }
    
    @Override
    @SuppressWarnings("unchecked")
    public void invoke(T data) {
        if (!connected.get()) {
            return;
        }
        
        try {
            Class<?>[] paramTypes = method.getParameterTypes();
            if (paramTypes.length == 0) {
                method.invoke(target);
            } else {
                method.invoke(target, data);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke signal handler method: " + method.getName(), e);
        }
        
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
     * Gets the target object.
     *
     * @return The target object
     */
    public Object getTarget() {
        return target;
    }
    
    /**
     * Gets the wrapped method.
     *
     * @return The method
     */
    public Method getMethod() {
        return method;
    }
    
    @Override
    public String toString() {
        return "MethodSignalHandler{" +
            "method=" + method.getName() +
            ", target=" + target.getClass().getSimpleName() +
            ", connected=" + connected.get() +
            ", autoDisconnect=" + autoDisconnect.get() +
            ", priority=" + priority +
            '}';
    }
}
