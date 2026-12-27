package com.javablocks.core.input;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Action mapping registry. Bindings are plain data so projects can serialize them and the editor's
 * remapping panel can edit them live.
 */
public final class InputMap {
    private final ObjectMap<String, InputAction> actions = new ObjectMap<>();
    private final Array<InputAction> ordered = new Array<>(true, 16);

    public static InputMap defaultMap() {
        InputMap map = new InputMap();
        map.action("MoveForward").addBinding(InputBinding.key(Input.Keys.W))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_Y, -1f))
                .addBinding(InputBinding.virtualAxis(InputManager.VIRTUAL_AXIS_Y, 1f));
        map.action("MoveBack").addBinding(InputBinding.key(Input.Keys.S))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_Y, 1f))
                .addBinding(InputBinding.virtualAxis(InputManager.VIRTUAL_AXIS_Y, -1f));
        map.action("MoveLeft").addBinding(InputBinding.key(Input.Keys.A))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_X, -1f))
                .addBinding(InputBinding.virtualAxis(InputManager.VIRTUAL_AXIS_X, -1f));
        map.action("MoveRight").addBinding(InputBinding.key(Input.Keys.D))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_X, 1f))
                .addBinding(InputBinding.virtualAxis(InputManager.VIRTUAL_AXIS_X, 1f));
        map.action("LookUp").addBinding(InputBinding.key(Input.Keys.UP))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_Y, -1f));
        map.action("LookDown").addBinding(InputBinding.key(Input.Keys.DOWN))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_Y, 1f));
        map.action("LookLeft").addBinding(InputBinding.key(Input.Keys.LEFT))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_X, -1f));
        map.action("LookRight").addBinding(InputBinding.key(Input.Keys.RIGHT))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_X, 1f));
        map.action("Jump").addBinding(InputBinding.key(Input.Keys.SPACE))
                .addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_A));
        map.action("Sprint").addBinding(InputBinding.key(Input.Keys.SHIFT_LEFT))
                .addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_R2)).setToggle(false);
        map.action("Interact").addBinding(InputBinding.key(Input.Keys.E))
                .addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_X));
        map.action("Fire").addBinding(InputBinding.mouseButton(Input.Buttons.LEFT))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f));
        map.action("Pause").addBinding(InputBinding.key(Input.Keys.ESCAPE))
                .addBinding(InputBinding.gamepadButton(Gamepad.BUTTON_START));
        // Analog triggers are normalized to 0..1 by backends; action deadzone adds a small press threshold.
        map.action("ZoomIn").addBinding(InputBinding.key(Input.Keys.EQUALS))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f));
        map.action("ZoomOut").addBinding(InputBinding.key(Input.Keys.MINUS))
                .addBinding(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_TRIGGER, 1f));
        return map;
    }

    public InputAction action(String name) {
        InputAction action = actions.get(name);
        if (action == null) {
            action = new InputAction(name);
            actions.put(name, action);
            ordered.add(action);
        }
        return action;
    }

    public InputAction getAction(String name) {
        return actions.get(name);
    }

    public InputAction requireAction(String name) {
        InputAction action = actions.get(name);
        if (action == null) throw new IllegalArgumentException("Unknown input action: " + name);
        return action;
    }

    public boolean hasAction(String name) {
        return actions.containsKey(name);
    }

    public boolean removeAction(String name) {
        InputAction action = actions.remove(name);
        if (action == null) return false;
        ordered.removeValue(action, true);
        return true;
    }

    /** Returns the first other action that already binds the same physical control + direction. */
    public InputAction findConflict(InputBinding binding, String excludingAction) {
        for (int i = 0; i < ordered.size; i++) {
            InputAction action = ordered.get(i);
            if (action.getName().equals(excludingAction)) continue;
            if (action.getBindings().contains(binding, false)) return action;
        }
        return null;
    }

    public Array<InputAction> actions() {
        return new Array<>(ordered);
    }

    public int size() {
        return ordered.size;
    }
}
