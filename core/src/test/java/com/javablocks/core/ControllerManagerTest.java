package com.javablocks.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Input;
import com.javablocks.core.input.ControllerManager;
import com.javablocks.core.input.Gamepad;
import com.javablocks.core.input.GamepadBackend;
import com.javablocks.core.input.GamepadDevice;
import com.javablocks.core.input.GamepadState;
import com.javablocks.core.input.InputBinding;
import com.javablocks.core.input.InputDevice;
import com.javablocks.core.input.InputEvent;
import com.javablocks.core.input.InputManager;
import com.javablocks.core.input.InputMap;

class ControllerManagerTest {
    private static final class FakeBackend implements GamepadBackend {
        final boolean[] connected = new boolean[MAX_SLOTS];
        final String[] names = new String[MAX_SLOTS];
        final String[] guids = new String[MAX_SLOTS];
        final float[][] axes = new float[MAX_SLOTS][Gamepad.AXIS_COUNT];
        final boolean[][] buttons = new boolean[MAX_SLOTS][Gamepad.BUTTON_COUNT];
        boolean supportsRumble;
        String mappings = "";
        int rumbleCalls;
        int lastSlot = -1;
        float lastLow = -1f;
        float lastHigh = -1f;
        int lastDuration = -1;

        void connect(int slot, String name, String guid) {
            connected[slot] = true;
            names[slot] = name;
            guids[slot] = guid;
        }

        void disconnect(int slot) {
            connected[slot] = false;
            names[slot] = null;
            guids[slot] = null;
            java.util.Arrays.fill(axes[slot], 0f);
            java.util.Arrays.fill(buttons[slot], false);
        }

        void setButton(int slot, int code, boolean down) {
            buttons[slot][code] = down;
        }

        void setAxis(int slot, int code, float value) {
            axes[slot][code] = value;
        }

        @Override
        public void poll(GamepadState[] states) {
            for (int slot = 0; slot < states.length; slot++) {
                states[slot].clear();
                if (!connected[slot]) continue;
                states[slot].setConnected(names[slot], guids[slot]);
                for (int axis = 0; axis < Gamepad.AXIS_COUNT; axis++) states[slot].setAxis(axis, axes[slot][axis]);
                for (int button = 0; button < Gamepad.BUTTON_COUNT; button++) states[slot].setButton(button, buttons[slot][button]);
            }
        }

        @Override
        public void rumble(int slot, float lowFrequency, float highFrequency, int durationMillis) {
            rumbleCalls++;
            lastSlot = slot;
            lastLow = lowFrequency;
            lastHigh = highFrequency;
            lastDuration = durationMillis;
        }

        @Override
        public boolean supportsRumble() {
            return supportsRumble;
        }

        @Override
        public boolean updateMappings(String mappings) {
            this.mappings = mappings;
            return true;
        }
    }

    @Test
    void connectsFeedsEdgesAxesAndTriggersThroughInputManager() {
        FakeBackend backend = new FakeBackend();
        ControllerManager manager = new ControllerManager(backend);
        InputManager input = new InputManager(InputMap.defaultMap());
        List<String> events = new ArrayList<>();
        manager.controllerConnected.connect(device -> events.add("+" + device.slot() + ":" + device.name()));
        manager.controllerDisconnected.connect(device -> events.add("-" + device.slot() + ":" + device.name()));
        manager.activeControllerChanged.connect(device -> events.add("active:" + (device == null ? "none" : device.slot())));

        manager.poll(input);
        input.update();
        assertFalse(manager.isConnected());
        assertNull(manager.activeDevice());
        assertEquals(-1, manager.activeSlot());
        assertTrue(manager.connectedDevices().isEmpty());
        assertTrue(events.isEmpty());

        backend.connect(0, "Xbox One Controller", "030000005e0400008e02000000000000");
        backend.setAxis(0, Gamepad.AXIS_LEFT_X, 0.5f);
        backend.setButton(0, Gamepad.BUTTON_A, true);
        manager.poll(input);
        input.update();
        assertTrue(manager.isConnected());
        assertEquals(0, manager.activeSlot());
        assertNotNull(manager.activeDevice());
        assertEquals("Xbox One Controller", manager.activeDevice().name());
        assertEquals(1, manager.connectedDevices().size());
        assertEquals(List.of("+0:Xbox One Controller", "active:0"), events);
        assertTrue(input.isActionPressed("Jump"));
        assertTrue(input.isActionJustPressed("Jump"));
        assertEquals(0.375f, input.getActionStrength("MoveRight"), 1.0e-5f);
        assertEquals(0, input.getActionStrength("MoveLeft"), 1.0e-5f);
        assertEquals(InputDevice.GAMEPAD_BUTTON, input.activeDevice());

        // Held buttons do not re-fire edges; axes keep feeding action strength.
        List<InputEvent> raw = new ArrayList<>();
        input.rawEvent.connect(raw::add);
        manager.poll(input);
        input.update();
        assertTrue(input.isActionPressed("Jump"));
        assertFalse(input.isActionJustPressed("Jump"));
        assertTrue(raw.stream().noneMatch(e -> e.device() == InputDevice.GAMEPAD_BUTTON), "held button does not emit a new edge event");
        assertEquals(0.375f, input.getActionStrength("MoveRight"), 1.0e-5f);

        // Release, right trigger zoom, and stick direction actions.
        backend.setButton(0, Gamepad.BUTTON_A, false);
        backend.setAxis(0, Gamepad.AXIS_LEFT_X, -0.6f);
        backend.setAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 1f);
        backend.setButton(0, Gamepad.BUTTON_R2, true);
        manager.poll(input);
        input.update();
        assertFalse(input.isActionPressed("Jump"));
        assertTrue(input.isActionJustReleased("Jump"));
        assertTrue(input.isActionPressed("MoveLeft"));
        assertEquals(0.5f, input.getActionStrength("MoveLeft"), 1.0e-5f);
        assertFalse(input.isActionPressed("MoveRight"));
        assertTrue(input.isActionPressed("ZoomIn"));
        assertEquals(1f, input.getActionStrength("ZoomIn"), 1.0e-5f);
        assertTrue(input.isActionPressed("Sprint"), "synthesized R2 button still drives the Sprint action");
        assertFalse(input.isActionPressed("ZoomOut"));

        // Analog trigger deadzone: just over half press gives partial strength.
        backend.setAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 0.6f);
        manager.poll(input);
        input.update();
        assertEquals(0.5f, input.getActionStrength("ZoomIn"), 1.0e-5f);
        backend.setAxis(0, Gamepad.AXIS_RIGHT_TRIGGER, 0.1f);
        manager.poll(input);
        input.update();
        assertFalse(input.isActionPressed("ZoomIn"));
        assertEquals(0f, input.getActionStrength("ZoomIn"));
        assertEquals(6, manager.pollCount());
    }

    @Test
    void hotPlugReplacementDisconnectAndSelectActiveSlot() {
        FakeBackend backend = new FakeBackend();
        ControllerManager manager = new ControllerManager(backend);
        InputManager input = new InputManager(InputMap.defaultMap());
        List<String> events = new ArrayList<>();
        manager.controllerConnected.connect(d -> events.add("+" + d.slot() + ":" + d.name()));
        manager.controllerDisconnected.connect(d -> events.add("-" + d.slot() + ":" + d.name()));
        manager.activeControllerChanged.connect(d -> events.add("active:" + (d == null ? "none" : d.slot())));

        backend.connect(0, "Xbox One Controller", "guid-0");
        backend.connect(1, "Xbox Wireless Controller", "guid-1");
        backend.setButton(0, Gamepad.BUTTON_A, true);
        backend.setButton(1, Gamepad.BUTTON_B, true);
        manager.poll(input);
        input.update();
        assertEquals(0, manager.activeSlot());
        assertEquals(2, manager.connectedDevices().size());
        assertTrue(input.isActionPressed("Jump"));
        assertFalse(input.isActionPressed("Interact"));
        assertEquals(List.of("+0:Xbox One Controller", "+1:Xbox Wireless Controller", "active:0"), events);

        // Non-active controller input is not fed while slot 0 stays active.
        backend.setButton(1, Gamepad.BUTTON_X, true);
        manager.poll(input);
        input.update();
        assertFalse(input.isActionPressed("Interact"));
        assertEquals(0, manager.activeSlot());

        // Manual selection switches the active device and feeds its pressed buttons immediately.
        assertTrue(manager.selectActiveSlot(1));
        assertEquals(1, manager.activeSlot());
        manager.poll(input);
        input.update();
        assertFalse(input.isActionPressed("Jump"));
        assertTrue(input.isActionPressed("Interact"));
        assertTrue(events.contains("active:1"));
        assertFalse(manager.selectActiveSlot(3));
        assertFalse(manager.selectActiveSlot(2), "empty slot cannot become active");
        assertTrue(manager.selectActiveSlot(1), "selecting current slot is a no-op success");

        // Replacing the active controller in the same slot emits disconnect + connect and updates the name.
        backend.connect(1, "Xbox Elite Wireless Controller", "guid-elite");
        manager.poll(input);
        input.update();
        assertTrue(events.contains("-1:Xbox Wireless Controller"));
        assertTrue(events.contains("+1:Xbox Elite Wireless Controller"));
        assertEquals("Xbox Elite Wireless Controller", manager.activeDevice().name());
        assertEquals(1, manager.activeSlot());

        // Disconnecting the active controller falls back to the remaining slot and clears stale state.
        backend.setButton(1, Gamepad.BUTTON_A, true);
        manager.poll(input);
        input.update();
        assertTrue(input.isActionPressed("Jump"));
        backend.setButton(0, Gamepad.BUTTON_A, false);
        backend.disconnect(1);
        backend.setAxis(0, Gamepad.AXIS_RIGHT_Y, 1f);
        manager.poll(input);
        input.update();
        assertEquals(0, manager.activeSlot());
        assertTrue(events.contains("-1:Xbox Elite Wireless Controller"));
        assertFalse(input.isActionPressed("Jump"), "stale button from the disconnected pad must be cleared");
        assertEquals(1f, input.getActionStrength("LookDown"), 1.0e-5f);
        assertEquals(1, manager.connectedDevices().size());

        // Disconnecting the last controller empties gamepad state and signals active:none.
        backend.disconnect(0);
        manager.poll(input);
        input.update();
        assertFalse(manager.isConnected());
        assertNull(manager.activeDevice());
        assertEquals(-1, manager.activeSlot());
        assertTrue(events.contains("active:none"));
        assertFalse(input.isActionPressed("LookDown"));
        assertEquals(0f, input.getActionStrength("LookDown"));
        assertEquals(events.stream().filter(e -> e.equals("-0:Xbox One Controller")).count(), 1);
    }

    @Test
    void rumbleDispatchMappingsAndValidation() {
        FakeBackend backend = new FakeBackend();
        ControllerManager manager = new ControllerManager(backend);
        InputManager input = new InputManager(InputMap.defaultMap());
        assertFalse(manager.rumble(1f, 1f, 100), "no controller connected");
        assertEquals(0, backend.rumbleCalls);
        assertFalse(manager.supportsRumble());

        backend.connect(0, "Xbox One Controller", "guid");
        manager.poll(input);
        assertFalse(manager.rumble(0.5f, 0.5f, 120), "backend reports no vibration support");
        assertEquals(1, backend.rumbleCalls, "request still reaches the backend as an extension hook");
        assertEquals(0, backend.lastSlot);
        assertFalse(manager.supportsRumble());

        backend.supportsRumble = true;
        assertTrue(manager.supportsRumble());
        assertTrue(manager.rumble(-2f, 3f, 250));
        assertEquals(2, backend.rumbleCalls);
        assertEquals(0f, backend.lastLow, 1.0e-6f);
        assertEquals(1f, backend.lastHigh, 1.0e-6f);
        assertEquals(250, backend.lastDuration);
        assertEquals(2, manager.rumbleRequestCount());
        assertThrows(IllegalArgumentException.class, () -> manager.rumble(0.5f, 0.5f, -1));
        assertThrows(IllegalArgumentException.class, () -> manager.rumble(0.5f, 0.5f, 10_001));

        assertTrue(manager.updateMappings("030000005e0400008e02000000000000,Xbox One Controller,a:b0,b:b1,platform:Linux,"));
        assertEquals("030000005e0400008e02000000000000,Xbox One Controller,a:b0,b:b1,platform:Linux,", backend.mappings);
        manager.close();

        assertThrows(IllegalArgumentException.class, () -> new ControllerManager(null));
        assertThrows(IllegalArgumentException.class, () -> manager.poll(null));
    }

    @Test
    void stateDeviceAndBindingValidation() {
        GamepadState state = new GamepadState(2);
        assertEquals(2, state.slot());
        assertFalse(state.isConnected());
        state.setConnected(" ", null);
        assertTrue(state.isConnected());
        assertEquals("", state.name());
        assertEquals("", state.guid());
        state.setAxis(Gamepad.AXIS_LEFT_X, 5f);
        assertEquals(1f, state.axis(Gamepad.AXIS_LEFT_X));
        state.setAxis(Gamepad.AXIS_LEFT_X, -5f);
        assertEquals(-1f, state.axis(Gamepad.AXIS_LEFT_X));
        assertEquals(0f, state.axis(999));
        assertFalse(state.button(999));
        state.setButton(Gamepad.BUTTON_GUIDE, true);
        assertTrue(state.button(Gamepad.BUTTON_GUIDE));
        state.setButton(Gamepad.BUTTON_LEFT_STICK, true);
        state.setButton(Gamepad.BUTTON_RIGHT_STICK, true);
        state.clear();
        assertFalse(state.isConnected());
        assertFalse(state.button(Gamepad.BUTTON_GUIDE));
        assertEquals(0f, state.axis(Gamepad.AXIS_LEFT_X));

        assertThrows(IllegalArgumentException.class, () -> new GamepadState(-1));
        assertThrows(IllegalArgumentException.class, () -> new GamepadState(GamepadBackend.MAX_SLOTS));
        assertThrows(IllegalArgumentException.class, () -> state.setButton(Gamepad.BUTTON_COUNT, true));
        assertThrows(IllegalArgumentException.class, () -> state.setAxis(Gamepad.AXIS_COUNT, 0f));
        assertThrows(IllegalArgumentException.class, () -> state.setAxis(0, Float.NaN));

        GamepadDevice blank = new GamepadDevice(0, "  ", "g");
        assertEquals("Gamepad", blank.name());
        assertEquals("Gamepad", blank.displayName());
        String longName = "X".repeat(60);
        GamepadDevice longDevice = new GamepadDevice(3, longName, null);
        assertEquals(45, longDevice.displayName().length());
        assertTrue(longDevice.displayName().endsWith("..."));
        assertEquals("", longDevice.guid());
        assertThrows(IllegalArgumentException.class, () -> new GamepadDevice(4, "x", "g"));
        assertEquals(Gamepad.BUTTON_COUNT, 17);
        assertEquals(Gamepad.AXIS_COUNT, 16);
    }

    @Test
    void defaultMapBindsZoomActionsAndKeepsExistingXboxBindings() {
        InputMap map = InputMap.defaultMap();
        assertTrue(map.requireAction("ZoomIn").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f), false));
        assertTrue(map.requireAction("ZoomIn").getBindings().contains(InputBinding.key(Input.Keys.EQUALS), false));
        assertTrue(map.requireAction("ZoomOut").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_TRIGGER, 1f), false));
        assertTrue(map.requireAction("ZoomOut").getBindings().contains(InputBinding.key(Input.Keys.MINUS), false));
        assertTrue(map.requireAction("Jump").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_A), false));
        assertTrue(map.requireAction("Interact").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_X), false));
        assertTrue(map.requireAction("Pause").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_START), false));
        assertTrue(map.requireAction("Sprint").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_R2), false));
        assertTrue(map.requireAction("Fire").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f), false));
        assertTrue(map.requireAction("MoveForward").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_Y, -1f), false));
    }
}
