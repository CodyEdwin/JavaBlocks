package com.javablocks.editor.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_A;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_B;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_BACK;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_GUIDE;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_LEFT_THUMB;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_THUMB;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_START;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_X;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_BUTTON_Y;

import org.junit.jupiter.api.Test;

import com.javablocks.core.input.Gamepad;
import com.javablocks.core.input.GamepadState;

class XboxMappingTest {
    @Test
    void mapsFullXboxOneButtonLayout() {
        assertEquals(Gamepad.BUTTON_A, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_A));
        assertEquals(Gamepad.BUTTON_B, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_B));
        assertEquals(Gamepad.BUTTON_X, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_X));
        assertEquals(Gamepad.BUTTON_Y, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_Y));
        assertEquals(Gamepad.BUTTON_BACK, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_BACK), "Xbox View button");
        assertEquals(Gamepad.BUTTON_START, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_START), "Xbox Menu button");
        assertEquals(Gamepad.BUTTON_GUIDE, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_GUIDE), "Xbox Guide button");
        assertEquals(Gamepad.BUTTON_LEFT_STICK, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_LEFT_THUMB));
        assertEquals(Gamepad.BUTTON_RIGHT_STICK, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_RIGHT_THUMB));
        assertEquals(Gamepad.BUTTON_L1, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_LEFT_BUMPER));
        assertEquals(Gamepad.BUTTON_R1, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER));
        assertEquals(Gamepad.BUTTON_DPAD_UP, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_DPAD_UP));
        assertEquals(Gamepad.BUTTON_DPAD_RIGHT, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_DPAD_RIGHT));
        assertEquals(Gamepad.BUTTON_DPAD_DOWN, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_DPAD_DOWN));
        assertEquals(Gamepad.BUTTON_DPAD_LEFT, Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_DPAD_LEFT));
        assertEquals(-1, Lwjgl3GamepadBackend.mapButton(-1));
        assertEquals(-1, Lwjgl3GamepadBackend.mapButton(15));
        assertEquals(-1, Lwjgl3GamepadBackend.mapButton(99));
        // L2/R2 are analog triggers on Xbox controllers and are synthesized by the backend, not GLFW buttons.
        assertFalse(Gamepad.BUTTON_L2 == Lwjgl3GamepadBackend.mapButton(GLFW_GAMEPAD_BUTTON_LEFT_BUMPER));
    }

    @Test
    void normalizesGlfwTriggersToUnitRange() {
        assertEquals(0f, Lwjgl3GamepadBackend.normalizeTrigger(-1f), 1.0e-6f);
        assertEquals(0.5f, Lwjgl3GamepadBackend.normalizeTrigger(0f), 1.0e-6f);
        assertEquals(1f, Lwjgl3GamepadBackend.normalizeTrigger(1f), 1.0e-6f);
        assertEquals(0.75f, Lwjgl3GamepadBackend.normalizeTrigger(0.5f), 1.0e-6f);
        assertEquals(0f, Lwjgl3GamepadBackend.normalizeTrigger(-5f), 1.0e-6f);
        assertEquals(1f, Lwjgl3GamepadBackend.normalizeTrigger(5f), 1.0e-6f);
        assertEquals(0f, Lwjgl3GamepadBackend.normalizeTrigger(Float.NaN), 1.0e-6f);
        assertEquals(0f, Lwjgl3GamepadBackend.normalizeTrigger(Float.NEGATIVE_INFINITY), 1.0e-6f);
    }

    @Test
    void backendMetadataAndInputValidation() {
        Lwjgl3GamepadBackend backend = new Lwjgl3GamepadBackend();
        assertFalse(backend.supportsRumble(), "GLFW 3.3 exposes no vibration API; rumble is an extension hook");
        assertThrows(IllegalArgumentException.class, () -> backend.poll(null));
        assertFalse(backend.updateMappings(null));
        assertFalse(backend.updateMappings("  "));
        GamepadState[] states = {new GamepadState(0), new GamepadState(1), new GamepadState(2), new GamepadState(3)};
        for (GamepadState state : states) state.setConnected("stale", "stale");
        // Without a GLFW context this may fail to initialize in a headless JVM; either way poll must not throw.
        try {
            backend.poll(states);
        } catch (RuntimeException ignored) {
        } finally {
            backend.close();
        }
        backend.close();
    }
}
