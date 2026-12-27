package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;
import com.javablocks.core.input.AccessibilitySettings;
import com.javablocks.core.input.Gamepad;
import com.javablocks.core.input.InputBinding;
import com.javablocks.core.input.InputEvent;
import com.javablocks.core.input.InputManager;
import com.javablocks.core.input.InputMap;
import com.javablocks.core.input.InputRemapper;
import com.javablocks.core.input.RemapResult;

class InputAndAccessibilityTest {

    @Test
    void actionEdgesStrengthAndRawEvents() {
        InputManager input = new InputManager(InputMap.defaultMap());
        List<InputEvent> events = new ArrayList<>();
        input.rawEvent.connect(events::add);
        input.update();
        assertFalse(input.isActionPressed("MoveForward"));
        assertEquals(0f, input.getActionStrength("MoveForward"));

        input.keyDown(Input.Keys.W);
        input.update();
        assertTrue(input.isActionPressed("MoveForward"));
        assertTrue(input.isActionJustPressed("MoveForward"));
        assertEquals(1f, input.getActionStrength("MoveForward"));
        assertFalse(input.isActionJustReleased("MoveForward"));
        assertEquals(1, events.size());
        assertTrue(events.get(0).pressed());
        assertTrue(input.isActionPressed("Jump") == false);

        input.update();
        assertTrue(input.isActionPressed("MoveForward"));
        assertFalse(input.isActionJustPressed("MoveForward"));
        input.keyUp(Input.Keys.W);
        input.update();
        assertFalse(input.isActionPressed("MoveForward"));
        assertTrue(input.isActionJustReleased("MoveForward"));
        assertFalse(input.isActionJustPressed("MoveForward"));
        input.update();
        assertFalse(input.isActionJustReleased("MoveForward"));

        input.mouseButtonDown(Input.Buttons.LEFT);
        input.update();
        assertTrue(input.isActionPressed("Fire"));
        input.mouseButtonUp(Input.Buttons.LEFT);
        input.gamepadButtonDown(Gamepad.BUTTON_A);
        input.update();
        assertTrue(input.isActionPressed("Jump"));
        assertEquals(1f, input.getActionStrength("Jump"));
        input.gamepadButtonUp(Gamepad.BUTTON_A);
        input.update();
        assertFalse(input.isActionPressed("Jump"));
        assertEquals(0f, input.getActionStrength("UnknownAction"));
        assertTrue(InputManager.get() != null);
    }

    @Test
    void analogAxesDeadzoneAndVirtualJoystick() {
        InputManager input = new InputManager(InputMap.defaultMap());
        input.gamepadAxis(Gamepad.AXIS_LEFT_X, 0.1f);
        input.update();
        assertFalse(input.isActionPressed("MoveRight"), "below deadzone (0.2)");
        assertEquals(0f, input.getActionStrength("MoveRight"));

        input.gamepadAxis(Gamepad.AXIS_LEFT_X, 0.6f);
        input.update();
        assertTrue(input.isActionPressed("MoveRight"));
        assertFalse(input.isActionPressed("MoveLeft"));
        assertEquals(0.5f, input.getActionStrength("MoveRight"), 1.0e-5f);
        input.gamepadAxis(Gamepad.AXIS_LEFT_X, 1f);
        input.update();
        assertEquals(1f, input.getActionStrength("MoveRight"), 1.0e-5f);
        input.gamepadAxis(Gamepad.AXIS_LEFT_X, 0f);
        input.update();

        input.virtualJoystick(0f, 1f, 0.2f);
        input.update();
        assertEquals(1f, input.virtualJoystickY(), 1.0e-6f);
        assertEquals(1f, input.getActionStrength("MoveForward"), 1.0e-5f);
        assertEquals(0f, input.getActionStrength("MoveBack"), 1.0e-5f);
        assertEquals(com.javablocks.core.input.InputDevice.TOUCH, input.activeDevice());

        input.virtualJoystick(0.5f, 0f, 0.2f);
        input.update();
        assertEquals(0.375f, input.virtualJoystickX(), 1.0e-5f);
        assertEquals(0.375f, input.getActionStrength("MoveRight"), 1.0e-5f);
        assertEquals(0f, input.getActionStrength("MoveLeft"), 1.0e-5f);

        input.virtualJoystick(0f, 0.15f, 0.2f);
        input.update();
        assertEquals(0f, input.virtualJoystickX(), 1.0e-6f);
        assertEquals(0f, input.virtualJoystickY(), 1.0e-6f);
        assertFalse(input.isActionPressed("MoveForward"));

        input.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f);
        input.update();
        assertTrue(input.isActionPressed("Fire"));
        input.clearGamepad();
        input.virtualJoystick(0f, 0f, 0.2f);
        input.update();
        assertFalse(input.isActionPressed("Fire"));
        assertThrows(IllegalArgumentException.class, () -> input.virtualJoystick(Float.NaN, 0f, 0.2f));
    }

    @Test
    void toggleActionsFlipOnPressEdgeOnly() {
        InputMap map = new InputMap();
        map.action("Sprint").setToggle(true).addBinding(InputBinding.key(Input.Keys.SHIFT_LEFT));
        InputManager input = new InputManager(map);
        input.update();
        input.keyDown(Input.Keys.SHIFT_LEFT);
        input.update();
        assertTrue(input.isActionPressed("Sprint"));
        assertTrue(input.isActionJustPressed("Sprint"));
        input.keyUp(Input.Keys.SHIFT_LEFT);
        input.update();
        assertTrue(input.isActionPressed("Sprint"), "toggle stays active after release");
        input.update();
        assertTrue(input.isActionPressed("Sprint"));
        input.keyDown(Input.Keys.SHIFT_LEFT);
        input.update();
        assertFalse(input.isActionPressed("Sprint"));
        input.keyUp(Input.Keys.SHIFT_LEFT);
        input.update();
        assertFalse(input.isActionPressed("Sprint"));
        assertEquals(0f, input.getActionStrength("Sprint"));
    }

    @Test
    void remapperSwapsOrOverwritesConflicts() {
        InputMap swapMap = new InputMap();
        swapMap.action("Forward").addBinding(InputBinding.key(Input.Keys.W));
        swapMap.action("Back").addBinding(InputBinding.key(Input.Keys.S));
        InputRemapper swap = new InputRemapper(swapMap, InputRemapper.ConflictPolicy.SWAP);
        RemapResult swapped = swap.capture("Forward", InputBinding.key(Input.Keys.S));
        assertTrue(swapped.hadConflict());
        assertEquals("Back", swapped.conflictingAction());
        assertEquals(InputBinding.key(Input.Keys.W), swapped.displacedBinding());
        assertEquals(InputBinding.key(Input.Keys.S), swapMap.requireAction("Forward").getBindings().get(0));
        assertEquals(InputBinding.key(Input.Keys.W), swapMap.requireAction("Back").getBindings().get(0));
        assertEquals(1, swapMap.requireAction("Forward").getBindings().size);

        InputMap overwriteMap = new InputMap();
        overwriteMap.action("Forward").addBinding(InputBinding.key(Input.Keys.W));
        overwriteMap.action("Back").addBinding(InputBinding.key(Input.Keys.S));
        InputRemapper overwrite = new InputRemapper(overwriteMap, InputRemapper.ConflictPolicy.OVERWRITE);
        RemapResult result = overwrite.capture("Back", InputBinding.key(Input.Keys.W));
        assertEquals("Forward", result.conflictingAction());
        assertTrue(overwriteMap.requireAction("Forward").getBindings().isEmpty());
        assertEquals(InputBinding.key(Input.Keys.W), overwriteMap.requireAction("Back").getBindings().get(0));

        // Non-conflicting capture does not disturb other actions.
        RemapResult fresh = overwrite.capture("Forward", InputBinding.key(Input.Keys.UP));
        assertFalse(fresh.hadConflict());
        assertEquals(InputBinding.key(Input.Keys.W), overwriteMap.requireAction("Back").getBindings().get(0));
        assertThrows(IllegalArgumentException.class, () -> overwrite.capture("Missing", InputBinding.key(Input.Keys.A)));
    }

    @Test
    void accessibilityColorTransformsAndSettingsValidation() {
        AccessibilitySettings settings = new AccessibilitySettings();
        float[] color = {1f, 1f, 1f};
        settings.transformColor(color);
        assertEquals(1f, color[0], 1.0e-6f);
        assertEquals(1f, color[1], 1.0e-6f);
        assertEquals(1f, color[2], 1.0e-6f);

        settings.setColorBlindMode(AccessibilitySettings.ColorBlindMode.DEUTERANOPIA);
        color = new float[]{1f, 0f, 0f};
        settings.transformColor(color);
        assertEquals(0.625f, color[0], 1.0e-5f);
        assertEquals(0.7f, color[1], 1.0e-5f);
        assertEquals(0f, color[2], 1.0e-5f);

        settings.setColorBlindMode(AccessibilitySettings.ColorBlindMode.NONE);
        settings.setHighContrast(true);
        color = new float[]{0.1f, 0.9f, 0.5f};
        settings.transformColor(color);
        assertEquals(0.072f, color[0], 1.0e-5f);
        assertEquals(0.928f, color[1], 1.0e-5f);
        assertEquals(0.64f, color[2], 1.0e-5f);

        settings.setHighContrast(false).setColorInversion(true);
        color = new float[]{0f, 1f, 0.25f};
        settings.transformColor(color);
        assertEquals(1f, color[0], 1.0e-5f);
        assertEquals(0f, color[1], 1.0e-5f);
        assertEquals(0.75f, color[2], 1.0e-5f);

        settings.setUiScale(1.5f).setTextScale(1.75f).setReduceMotion(true).setScreenReaderHints(true);
        assertEquals(1.5f, settings.uiScale(), 1.0e-6f);
        assertEquals(1.75f, settings.textScale(), 1.0e-6f);
        assertTrue(settings.reduceMotion());
        assertTrue(settings.screenReaderHints());
        assertThrows(IllegalArgumentException.class, () -> settings.setUiScale(3f));
        assertThrows(IllegalArgumentException.class, () -> settings.setTextScale(0.1f));
        assertThrows(IllegalArgumentException.class, () -> settings.transformColor(new float[2]));
    }
}
