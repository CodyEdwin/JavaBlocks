package com.javablocks.core.signal;

import com.badlogic.gdx.utils.Array;

/**
 * Godot-inspired strongly typed signal. Listeners are invoked in connection order.
 * Disconnecting during emission is safe; connections created during emission fire on the next emit.
 */
public final class Signal<T> {
    private final Array<Connection<T>> connections = new Array<>(true, 4);
    private int emitDepth;

    public Connection<T> connect(SignalListener<T> listener) {
        if (listener == null) throw new IllegalArgumentException("listener must not be null");
        Connection<T> connection = new Connection<>(this, listener);
        connections.add(connection);
        return connection;
    }

    public boolean disconnect(SignalListener<T> listener) {
        boolean removed = false;
        for (int i = 0; i < connections.size; i++) {
            Connection<T> c = connections.get(i);
            if (c.listener() == listener) {
                c.deactivate();
                if (emitDepth == 0) connections.removeIndex(i--);
                removed = true;
            }
        }
        return removed;
    }

    void disconnect(Connection<T> connection) {
        connection.deactivate();
        if (emitDepth == 0) {
            connections.removeValue(connection, true);
        }
    }

    /** Emits to all listeners connected at the beginning of this call. */
    public int emit(T value) {
        emitDepth++;
        int delivered = 0;
        try {
            int count = connections.size;
            for (int i = 0; i < count; i++) {
                Connection<T> c = connections.get(i);
                if (c.isActive()) {
                    c.listener().onSignal(value);
                    delivered++;
                }
            }
        } finally {
            emitDepth--;
            if (emitDepth == 0) compact();
        }
        return delivered;
    }

    private void compact() {
        for (int i = connections.size - 1; i >= 0; i--) {
            if (!connections.get(i).isActive()) connections.removeIndex(i);
        }
    }

    public int connectionCount() {
        int count = 0;
        for (int i = 0; i < connections.size; i++) if (connections.get(i).isActive()) count++;
        return count;
    }

    public boolean hasConnections() {
        return connectionCount() > 0;
    }

    public void clear() {
        for (int i = 0; i < connections.size; i++) connections.get(i).deactivate();
        if (emitDepth == 0) connections.clear();
    }
}
