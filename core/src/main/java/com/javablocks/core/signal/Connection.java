package com.javablocks.core.signal;

/** Cancellable link returned by {@link Signal#connect(SignalListener)}. */
public final class Connection<T> {
    private final Signal<T> signal;
    private final SignalListener<T> listener;
    private boolean active = true;

    Connection(Signal<T> signal, SignalListener<T> listener) {
        this.signal = signal;
        this.listener = listener;
    }

    public boolean isActive() {
        return active;
    }

    public SignalListener<T> listener() {
        return listener;
    }

    void deactivate() {
        active = false;
    }

    public void disconnect() {
        if (active) {
            signal.disconnect(this);
        }
    }
}
