package com.javablocks.core.input;

import com.badlogic.gdx.utils.IntSet;
import com.badlogic.gdx.utils.ObjectMap;
import com.javablocks.core.signal.Signal;

/**
 * Godot Input-singleton-inspired facade unifying keyboard, mouse, touch gestures, virtual joystick and
 * gamepad state with action maps, edge detection and toggle actions. Call {@link #update()} once per
 * frame after platform input events have been delivered.
 */
public final class InputManager {
    public static final int VIRTUAL_AXIS_X = 9001;
    public static final int VIRTUAL_AXIS_Y = 9002;

    private static final InputManager INSTANCE = new InputManager(InputMap.defaultMap());

    private final InputMap map;
    private final IntSet keysDown = new IntSet();
    private final IntSet mouseButtonsDown = new IntSet();
    private final IntSet gamepadButtonsDown = new IntSet();
    private final ObjectMap<Integer, Float> axes = new ObjectMap<>();
    private final ObjectMap<String, Boolean> currentPressed = new ObjectMap<>();
    private final ObjectMap<String, Boolean> previousPressed = new ObjectMap<>();
    private final ObjectMap<String, Boolean> rawPrevious = new ObjectMap<>();
    private final ObjectMap<String, Boolean> toggledState = new ObjectMap<>();

    public final Signal<InputEvent> rawEvent = new Signal<>();
    private InputDevice activeDevice = InputDevice.KEYBOARD;
    private float joystickX;
    private float joystickY;

    public InputManager(InputMap map) {
        if (map == null) throw new IllegalArgumentException("map required");
        this.map = map;
    }

    public static InputManager get() {
        return INSTANCE;
    }

    public InputMap map() {
        return map;
    }

    public InputDevice activeDevice() {
        return activeDevice;
    }

    public float virtualJoystickX() {
        return joystickX;
    }

    public float virtualJoystickY() {
        return joystickY;
    }

    public void keyDown(int keycode) {
        activeDevice = InputDevice.KEYBOARD;
        keysDown.add(keycode);
        rawEvent.emit(new InputEvent(InputDevice.KEYBOARD, keycode, 1f, true));
    }

    public void keyUp(int keycode) {
        keysDown.remove(keycode);
        rawEvent.emit(new InputEvent(InputDevice.KEYBOARD, keycode, 0f, false));
    }

    public void mouseButtonDown(int button) {
        activeDevice = InputDevice.MOUSE_BUTTON;
        mouseButtonsDown.add(button);
        rawEvent.emit(new InputEvent(InputDevice.MOUSE_BUTTON, button, 1f, true));
    }

    public void mouseButtonUp(int button) {
        mouseButtonsDown.remove(button);
        rawEvent.emit(new InputEvent(InputDevice.MOUSE_BUTTON, button, 0f, false));
    }

    public void gamepadButtonDown(int buttonCode) {
        activeDevice = InputDevice.GAMEPAD_BUTTON;
        gamepadButtonsDown.add(buttonCode);
        rawEvent.emit(new InputEvent(InputDevice.GAMEPAD_BUTTON, buttonCode, 1f, true));
    }

    public void gamepadButtonUp(int buttonCode) {
        gamepadButtonsDown.remove(buttonCode);
        rawEvent.emit(new InputEvent(InputDevice.GAMEPAD_BUTTON, buttonCode, 0f, false));
    }

    public void gamepadAxis(int axisCode, float value) {
        activeDevice = InputDevice.GAMEPAD_AXIS;
        float clamped = Math.max(-1f, Math.min(1f, value));
        axes.put(axisCode, clamped);
        rawEvent.emit(new InputEvent(InputDevice.GAMEPAD_AXIS, axisCode, clamped, Math.abs(clamped) > 0.01f));
    }

    /**
     * Polling-friendly axis update used by {@link ControllerManager}: stores the value every frame but
     * only emits a raw event when the quantized value actually changed.
     */
    public void syncGamepadAxis(int axisCode, float value) {
        float clamped = Math.max(-1f, Math.min(1f, value));
        Float previous = axes.get(axisCode);
        if (previous == null || Math.abs(previous - clamped) > 1.0e-4f) {
            activeDevice = InputDevice.GAMEPAD_AXIS;
            axes.put(axisCode, clamped);
            rawEvent.emit(new InputEvent(InputDevice.GAMEPAD_AXIS, axisCode, clamped, Math.abs(clamped) > 0.01f));
        }
    }

    /** Clears all gamepad buttons and axes, for example when a controller disconnects. */
    public void clearGamepad() {
        gamepadButtonsDown.clear();
        axes.clear();
    }

    /**
     * Supplies virtual thumbstick axes (from touch or an on-screen joystick). Radial deadzone scales
     * magnitude smoothly to 0..1, which lets directional actions read analog strength.
     */
    public void virtualJoystick(float x, float y, float deadzone) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) throw new IllegalArgumentException("joystick values must be finite");
        float magnitude = (float) Math.sqrt(x * x + y * y);
        float normalizedX = 0f, normalizedY = 0f;
        if (magnitude > deadzone && magnitude > 1.0e-6f) {
            float scaled = Math.min(1f, (magnitude - deadzone) / Math.max(1.0e-6f, 1f - deadzone));
            normalizedX = x / magnitude * scaled;
            normalizedY = y / magnitude * scaled;
        }
        joystickX = normalizedX;
        joystickY = normalizedY;
        axes.put(VIRTUAL_AXIS_X, normalizedX);
        axes.put(VIRTUAL_AXIS_Y, normalizedY);
        if (magnitude > 0f) {
            activeDevice = InputDevice.TOUCH;
            rawEvent.emit(new InputEvent(InputDevice.VIRTUAL_AXIS, VIRTUAL_AXIS_X, normalizedX, normalizedX != 0f || normalizedY != 0f));
        }
    }

    /** Latches this frame's action states and computes just-pressed/just-released edges. */
    public void update() {
        previousPressed.clear();
        for (ObjectMap.Entry<String, Boolean> e : currentPressed.entries()) previousPressed.put(e.key, e.value);
        currentPressed.clear();
        var actions = map.actions();
        for (int i = 0; i < actions.size; i++) {
            InputAction action = actions.get(i);
            String name = action.getName();
            boolean raw = rawStrength(action) > 0f;
            boolean pressed;
            if (action.isToggle()) {
                boolean wasRaw = Boolean.TRUE.equals(rawPrevious.get(name));
                boolean state = Boolean.TRUE.equals(toggledState.get(name));
                if (raw && !wasRaw) state = !state;
                rawPrevious.put(name, raw);
                toggledState.put(name, state);
                pressed = state;
            } else {
                pressed = raw;
            }
            currentPressed.put(name, pressed);
        }
    }

    public boolean isActionPressed(String action) {
        return Boolean.TRUE.equals(currentPressed.get(action));
    }

    public boolean isActionJustPressed(String action) {
        return isActionPressed(action) && !Boolean.TRUE.equals(previousPressed.get(action));
    }

    public boolean isActionJustReleased(String action) {
        return !isActionPressed(action) && Boolean.TRUE.equals(previousPressed.get(action));
    }

    /** Returns 0..1 action strength; analog axes are deadzoned, buttons/toggles return 0 or 1. */
    public float getActionStrength(String action) {
        if (!map.hasAction(action)) return 0f;
        InputAction inputAction = map.requireAction(action);
        if (inputAction.isToggle()) return Boolean.TRUE.equals(toggledState.get(action)) ? 1f : 0f;
        return rawStrength(inputAction);
    }

    private float rawStrength(InputAction action) {
        float best = 0f;
        var bindings = action.getBindings();
        for (int i = 0; i < bindings.size; i++) {
            InputBinding binding = bindings.get(i);
            float value = switch (binding.device()) {
                case KEYBOARD -> keysDown.contains(binding.code()) ? 1f : 0f;
                case MOUSE_BUTTON -> mouseButtonsDown.contains(binding.code()) ? 1f : 0f;
                case GAMEPAD_BUTTON -> gamepadButtonsDown.contains(binding.code()) ? 1f : 0f;
                case GAMEPAD_AXIS, VIRTUAL_AXIS -> {
                    Float axis = axes.get(binding.code());
                    if (axis == null) yield 0f;
                    float magnitude = axis * binding.direction();
                    if (binding.device() == InputDevice.VIRTUAL_AXIS) {
                        // Virtual joystick input is already radially deadzoned and scaled to 0..1.
                        yield Math.max(0f, Math.min(1f, magnitude));
                    }
                    if (magnitude <= action.getDeadzone()) yield 0f;
                    yield Math.min(1f, (magnitude - action.getDeadzone()) / (1f - action.getDeadzone()));
                }
                case TOUCH -> 0f;
            };
            if (value > best) best = value;
        }
        return best;
    }

    /** Clears latched/raw state. Primarily used when changing scenes or in tests. */
    public void reset() {
        keysDown.clear();
        mouseButtonsDown.clear();
        gamepadButtonsDown.clear();
        axes.clear();
        currentPressed.clear();
        previousPressed.clear();
        rawPrevious.clear();
        toggledState.clear();
        joystickX = 0f;
        joystickY = 0f;
    }
}
