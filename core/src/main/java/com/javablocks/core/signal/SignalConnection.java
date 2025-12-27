package com.javablocks.core.signal;

import java.util.UUID;

/**
 * SignalConnection represents a connection between a signal and a handler.
 * This object can be used to manage the connection, including disconnecting
 * the handler and querying the connection state.
 *
 * SignalConnection objects are created when handlers are connected to signals
 * and should be retained if you need to disconnect the handler later.
 *
 * Features include:
 * - Safe disconnection without needing access to the original signal
 * - Auto-disconnect after first emission
 * - Connection state tracking
 * - Owner tracking for garbage collection
 *
 * @author JavaBlocks Team
 * @version 1.0.0
 */
public class SignalConnection {
    
    private final Signal<?> signal;
    private final SignalHandler<?> handler;
    private final UUID handlerId;
    private boolean disconnected = false;
    private boolean autoDisconnect = false;
    
    /**
     * Creates a new SignalConnection.
     *
     * @param signal The signal this connection is to
     * @param handler The handler this connection is for
     */
    SignalConnection(Signal<?> signal, SignalHandler<?> handler) {
        this.signal = signal;
        this.handler = handler;
        this.handlerId = handler.getId();
    }
    
    /**
     * Disconnects the handler from the signal.
     * After calling this method, the handler will no longer receive signal emissions.
     */
    public void disconnect() {
        if (disconnected) {
            return;
        }
        signal.disconnect(handlerId);
        disconnected = true;
    }
    
    /**
     * Checks if this connection is still active.
     *
     * @return true if the connection is active
     */
    public boolean isConnected() {
        return !disconnected && handler.isConnected();
    }
    
    /**
     * Sets whether this connection should auto-disconnect after first emission.
     *
     * @param autoDisconnect true to auto-disconnect after first emission
     */
    public void setAutoDisconnect(boolean autoDisconnect) {
        this.autoDisconnect = autoDisconnect;
        handler.setAutoDisconnect(autoDisconnect);
    }
    
    /**
     * Checks if this connection will auto-disconnect after first emission.
     *
     * @return true if auto-disconnect is enabled
     */
    public boolean isAutoDisconnect() {
        return autoDisconnect;
    }
    
    /**
     * Gets the handler ID for this connection.
     *
     * @return The handler ID
     */
    public UUID getHandlerId() {
        return handlerId;
    }
    
    /**
     * Gets the signal this connection is to.
     *
     * @return The signal
     */
    public Signal<?> getSignal() {
        return signal;
    }
    
    /**
     * Gets the handler for this connection.
     *
     * @return The handler
     */
    public SignalHandler<?> getHandler() {
        return handler;
    }
    
    /**
     * Gets the owner of the handler, if any.
     *
     * @return The owner object, or null if no owner
     */
    public Object getOwner() {
        return handler.getOwner();
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        SignalConnection that = (SignalConnection) obj;
        return handlerId.equals(that.handlerId);
    }
    
    @Override
    public int hashCode() {
        return handlerId.hashCode();
    }
    
    @Override
    public String toString() {
        return "SignalConnection{" +
            "handlerId=" + handlerId +
            ", disconnected=" + disconnected +
            ", autoDisconnect=" + autoDisconnect +
            ", isConnected=" + isConnected() +
            '}';
    }
}
