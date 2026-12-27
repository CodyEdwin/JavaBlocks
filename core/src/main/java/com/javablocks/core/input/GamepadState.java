package com.javablocks.core.input;

import java.util.Arrays;

/**
 * Reusable snapshot of one gamepad slot, filled by a {@link GamepadBackend} each poll. Button and
 * axis codes use the JavaBlocks {@link Gamepad} layout (Xbox / SDL standard gamepad mapping).
 */
public final class GamepadState {
    private final int slot;
    private boolean connected;
    private String name = "";
    private String guid = "";
    private final float[] axes = new float[Gamepad.AXIS_COUNT];
    private final boolean[] buttons = new boolean[Gamepad.BUTTON_COUNT];

    public GamepadState(int slot) {
        if (slot < 0 || slot >= GamepadBackend.MAX_SLOTS) throw new IllegalArgumentException("slot out of range: " + slot);
        this.slot = slot;
    }

    public int slot() {
        return slot;
    }

    public void clear() {
        connected = false;
        name = "";
        guid = "";
        Arrays.fill(axes, 0f);
        Arrays.fill(buttons, false);
    }

    public void setConnected(String deviceName, String deviceGuid) {
        this.connected = true;
        this.name = deviceName == null ? "" : deviceName.trim();
        this.guid = deviceGuid == null ? "" : deviceGuid.trim();
    }

    public void setButton(int code, boolean pressed) {
        if (code < 0 || code >= buttons.length) throw new IllegalArgumentException("button code out of range: " + code);
        buttons[code] = pressed;
    }

    public void setAxis(int code, float value) {
        if (code < 0 || code >= axes.length) throw new IllegalArgumentException("axis code out of range: " + code);
        if (!Float.isFinite(value)) throw new IllegalArgumentException("axis value must be finite");
        axes[code] = Math.max(-1f, Math.min(1f, value));
    }

    public boolean isConnected() {
        return connected;
    }

    public String name() {
        return name;
    }

    public String guid() {
        return guid;
    }

    public boolean button(int code) {
        return code >= 0 && code < buttons.length && buttons[code];
    }

    public float axis(int code) {
        return code >= 0 && code < axes.length ? axes[code] : 0f;
    }

    public GamepadDevice device() {
        return new GamepadDevice(slot, name, guid);
    }
}
