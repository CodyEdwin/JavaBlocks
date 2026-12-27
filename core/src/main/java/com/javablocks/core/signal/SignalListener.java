package com.javablocks.core.signal;

/** Functional listener for a strongly typed JavaBlocks signal. */
@FunctionalInterface
public interface SignalListener<T> {
    void onSignal(T value);
}
