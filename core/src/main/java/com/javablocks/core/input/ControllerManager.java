package com.javablocks.core.input;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.badlogic.gdx.utils.Array;
import com.javablocks.core.signal.Signal;

/**
 * Polls a {@link GamepadBackend}, detects hot-plug and device changes, selects one active controller
 * (multi-slot aware), feeds its state into the shared {@link InputManager} (axis values + edge
 * detected buttons) and emits connection/active-device signals. Call {@link #poll(InputManager)}
 * once per frame before {@link InputManager#update()}.
 */
public final class ControllerManager implements AutoCloseable {
    public final Signal<GamepadDevice> controllerConnected = new Signal<>();
    public final Signal<GamepadDevice> controllerDisconnected = new Signal<>();
    public final Signal<GamepadDevice> activeControllerChanged = new Signal<>();

    private final GamepadBackend backend;
    private final GamepadState[] states = new GamepadState[GamepadBackend.MAX_SLOTS];
    private final GamepadDevice[] knownDevices = new GamepadDevice[GamepadBackend.MAX_SLOTS];
    private final boolean[] connectedLastPoll = new boolean[GamepadBackend.MAX_SLOTS];
    private final boolean[][] fedButtons = new boolean[GamepadBackend.MAX_SLOTS][Gamepad.BUTTON_COUNT];
    private final Array<GamepadDevice> connectedThisPoll = new Array<>(false, 4);
    private final Array<GamepadDevice> disconnectedThisPoll = new Array<>(false, 4);
    private int activeSlot = -1;
    private boolean inputDirty = true;
    private boolean activeChangedPending;
    private long pollCount;
    private long rumbleRequests;

    public ControllerManager(GamepadBackend backend) {
        this.backend = backend;
        if (backend == null) throw new IllegalArgumentException("backend required");
        for (int i = 0; i < states.length; i++) states[i] = new GamepadState(i);
    }

    /** Polls the backend, updates active controller/InputManager state and emits connect/disconnect signals. */
    public void poll(InputManager input) {
        if (input == null) throw new IllegalArgumentException("input required");
        pollCount++;
        connectedThisPoll.clear();
        disconnectedThisPoll.clear();
        backend.poll(states);
        for (int slot = 0; slot < states.length; slot++) {
            GamepadState state = states[slot];
            if (state.slot() != slot) throw new IllegalStateException("Backend filled state slot " + state.slot() + " at index " + slot);
            boolean connected = state.isConnected();
            GamepadDevice previous = knownDevices[slot];
            GamepadDevice current = connected ? state.device() : null;
            boolean changed = connectedLastPoll[slot] != connected
                    || (connected && (previous == null || !previous.name().equals(current.name()) || !previous.guid().equals(current.guid())));
            if (!changed) continue;
            if (previous != null) {
                disconnectedThisPoll.add(previous);
                clearFedButtons(slot);
            }
            if (connected) {
                knownDevices[slot] = current;
                connectedThisPoll.add(current);
            } else {
                knownDevices[slot] = null;
            }
            connectedLastPoll[slot] = connected;
            if (slot == activeSlot && !connected) {
                switchActiveSlot(resolveActiveSlot(-1), input);
            } else if (slot == activeSlot && connected && previous != null) {
                // Same slot now reports a different controller: reset edge state and notify listeners.
                clearFedButtons(slot);
                inputDirty = true;
                activeChangedPending = true;
            }
        }
        if (activeSlot < 0 || !states[activeSlot].isConnected()) {
            switchActiveSlot(resolveActiveSlot(activeSlot), input);
        }
        if (inputDirty) {
            input.clearGamepad();
            for (int slot = 0; slot < fedButtons.length; slot++) clearFedButtons(slot);
            inputDirty = false;
        }
        if (activeSlot >= 0) feedActiveState(input);
        for (int i = 0; i < disconnectedThisPoll.size; i++) controllerDisconnected.emit(disconnectedThisPoll.get(i));
        for (int i = 0; i < connectedThisPoll.size; i++) controllerConnected.emit(connectedThisPoll.get(i));
        if (activeChangedPending) {
            activeChangedPending = false;
            activeControllerChanged.emit(isConnected() ? activeDevice() : null);
        }
    }

    private int resolveActiveSlot(int preferred) {
        if (preferred >= 0 && preferred < states.length && states[preferred].isConnected()) return preferred;
        for (int slot = 0; slot < states.length; slot++) if (states[slot].isConnected()) return slot;
        return -1;
    }

    private void switchActiveSlot(int newSlot, InputManager input) {
        if (newSlot == activeSlot) return;
        activeSlot = newSlot;
        inputDirty = true;
        activeChangedPending = true;
        if (newSlot >= 0) clearFedButtons(newSlot);
    }

    private void feedActiveState(InputManager input) {
        GamepadState active = states[activeSlot];
        for (int axis = 0; axis < Gamepad.AXIS_COUNT; axis++) input.syncGamepadAxis(axis, active.axis(axis));
        boolean[] previous = fedButtons[activeSlot];
        for (int button = 0; button < Gamepad.BUTTON_COUNT; button++) {
            boolean down = active.button(button);
            if (down != previous[button]) {
                if (down) input.gamepadButtonDown(button);
                else input.gamepadButtonUp(button);
                previous[button] = down;
            }
        }
    }

    private void clearFedButtons(int slot) {
        java.util.Arrays.fill(fedButtons[slot], false);
    }

    /** Switches the active controller; returns false if that slot has no connected device. */
    public boolean selectActiveSlot(int slot) {
        if (slot < 0 || slot >= states.length || !states[slot].isConnected()) return false;
        if (slot != activeSlot) {
            activeSlot = slot;
            clearFedButtons(slot);
            inputDirty = true;
            activeControllerChanged.emit(knownDevices[slot]);
        }
        return true;
    }

    public int activeSlot() {
        return activeSlot;
    }

    public boolean isConnected() {
        return activeSlot >= 0 && states[activeSlot].isConnected();
    }

    public GamepadDevice activeDevice() {
        return activeSlot >= 0 && states[activeSlot].isConnected() ? knownDevices[activeSlot] : null;
    }

    public List<GamepadDevice> connectedDevices() {
        List<GamepadDevice> devices = new ArrayList<>();
        for (int slot = 0; slot < states.length; slot++) {
            if (states[slot].isConnected()) devices.add(states[slot].device());
        }
        return List.copyOf(devices);
    }

    /** Live backend snapshot for a slot; intended for read-only queries. */
    public GamepadState state(int slot) {
        if (slot < 0 || slot >= states.length) throw new IllegalArgumentException("slot out of range: " + slot);
        return states[slot];
    }

    /** Requests vibration on the active controller. Returns true only when the backend delivered it. */
    public boolean rumble(float lowFrequency, float highFrequency, int durationMillis) {
        if (activeSlot < 0) return false;
        if (durationMillis < 0 || durationMillis > 10_000) throw new IllegalArgumentException("durationMillis must be in 0..10000");
        float low = Math.max(0f, Math.min(1f, lowFrequency));
        float high = Math.max(0f, Math.min(1f, highFrequency));
        rumbleRequests++;
        backend.rumble(activeSlot, low, high, durationMillis);
        return backend.supportsRumble();
    }

    public boolean supportsRumble() {
        return backend.supportsRumble();
    }

    /** Installs custom SDL controller mappings into the backend (for example an updated Xbox mapping DB). */
    public boolean updateMappings(String mappings) {
        return backend.updateMappings(mappings);
    }

    public long pollCount() {
        return pollCount;
    }

    public long rumbleRequestCount() {
        return rumbleRequests;
    }

    @Override
    public void close() {
        backend.close();
    }
}
