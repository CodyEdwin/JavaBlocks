package com.javablocks.core.input;

/** Raw input event emitted by {@link InputManager} for UI remapping and debugging. */
public record InputEvent(InputDevice device, int code, float value, boolean pressed) {
}
