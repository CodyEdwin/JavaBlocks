package com.javablocks.core.input;

/** Immutable description of a connected gamepad slot/device. */
public record GamepadDevice(int slot, String name, String guid) {
    public GamepadDevice {
        if (slot < 0 || slot >= GamepadBackend.MAX_SLOTS) throw new IllegalArgumentException("slot out of range: " + slot);
        name = name == null || name.isBlank() ? "Gamepad" : name;
        guid = guid == null ? "" : guid;
    }

    public String displayName() {
        return name.length() > 42 ? name.substring(0, 42) + "..." : name;
    }
}
