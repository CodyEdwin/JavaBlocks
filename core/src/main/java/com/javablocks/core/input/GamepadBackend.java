package com.javablocks.core.input;

/**
 * Platform controller polling backend. Implementations fill up to {@link #MAX_SLOTS} reusable
 * {@link GamepadState} snapshots on every {@link #poll(GamepadState[])} call.
 */
public interface GamepadBackend extends AutoCloseable {
    int MAX_SLOTS = 4;

    /** Fills {@code states[slot]} for every slot, clearing disconnected slots. Must not retain the array. */
    void poll(GamepadState[] states);

    /** Requests vibration; backends without haptics (such as plain GLFW) leave this as a no-op. */
    default void rumble(int slot, float lowFrequency, float highFrequency, int durationMillis) {
    }

    default boolean supportsRumble() {
        return false;
    }

    /** Installs optional SDL controller mappings (gamecontrollerdb.txt format). Returns true when accepted. */
    default boolean updateMappings(String mappings) {
        return false;
    }

    @Override
    default void close() {
    }
}
