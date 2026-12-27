package com.javablocks.core.input;

/** A single physical control bound to an action. Axis bindings use a direction (+1/-1). */
public record InputBinding(InputDevice device, int code, float direction) {
    public InputBinding {
        if (device == null) throw new IllegalArgumentException("device required");
        if (device == InputDevice.GAMEPAD_AXIS || device == InputDevice.VIRTUAL_AXIS) {
            if (direction != 1f && direction != -1f) throw new IllegalArgumentException("axis direction must be +1 or -1");
        } else if (direction != 1f) {
            throw new IllegalArgumentException("button bindings use direction 1");
        }
    }

    public static InputBinding key(int keycode) {
        return new InputBinding(InputDevice.KEYBOARD, keycode, 1f);
    }

    public static InputBinding mouseButton(int button) {
        return new InputBinding(InputDevice.MOUSE_BUTTON, button, 1f);
    }

    public static InputBinding gamepadButton(int buttonCode) {
        return new InputBinding(InputDevice.GAMEPAD_BUTTON, buttonCode, 1f);
    }

    public static InputBinding gamepadAxis(int axisCode, float direction) {
        return new InputBinding(InputDevice.GAMEPAD_AXIS, axisCode, direction);
    }

    public static InputBinding virtualAxis(int axisCode, float direction) {
        return new InputBinding(InputDevice.VIRTUAL_AXIS, axisCode, direction);
    }

    public boolean isAxis() {
        return device == InputDevice.GAMEPAD_AXIS || device == InputDevice.VIRTUAL_AXIS;
    }
}
