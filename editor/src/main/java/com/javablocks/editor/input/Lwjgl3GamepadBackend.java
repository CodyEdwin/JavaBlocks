package com.javablocks.editor.input;

import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_AXIS_LEFT_X;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X;
import static org.lwjgl.glfw.GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y;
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

import java.nio.ByteBuffer;
import java.util.Arrays;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryUtil;

import com.javablocks.core.input.Gamepad;
import com.javablocks.core.input.GamepadBackend;
import com.javablocks.core.input.GamepadState;

/**
 * LWJGL3/GLFW controller backend. GLFW's standard gamepad layout matches the Xbox One / Xbox Series
 * controller (Xbox Wireless Controller, Xbox Elite) on Windows, macOS and Linux; GLFW ships built-in
 * mappings for those devices, and additional SDL mappings can be loaded with
 * {@link #updateMappings(String)}. Only devices GLFW identifies as gamepads are exposed.
 *
 * <p>Trigger axes are normalized from GLFW's [-1, 1] range to [0, 1], and L2/R2 button states are
 * synthesized when the corresponding trigger passes 0.5. GLFW 3.3 has no vibration API, so
 * {@link #supportsRumble()} is false and rumble requests are a no-op extension hook.</p>
 */
public final class Lwjgl3GamepadBackend implements GamepadBackend {
    // GLFW_GAMEPAD_BUTTON_LAST is 14 in GLFW 3.3; compile-time constant keeps mapping tests native-free.
    private static final int GLFW_LAST_GAMEPAD_BUTTON = 14;
    private static final int[] BUTTON_MAP = new int[GLFW_LAST_GAMEPAD_BUTTON + 1];
    private static final float TRIGGER_BUTTON_THRESHOLD = 0.5f;

    static {
        Arrays.fill(BUTTON_MAP, -1);
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_A] = Gamepad.BUTTON_A;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_B] = Gamepad.BUTTON_B;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_X] = Gamepad.BUTTON_X;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_Y] = Gamepad.BUTTON_Y;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_BACK] = Gamepad.BUTTON_BACK;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_GUIDE] = Gamepad.BUTTON_GUIDE;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_START] = Gamepad.BUTTON_START;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_LEFT_THUMB] = Gamepad.BUTTON_LEFT_STICK;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_RIGHT_THUMB] = Gamepad.BUTTON_RIGHT_STICK;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_LEFT_BUMPER] = Gamepad.BUTTON_L1;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER] = Gamepad.BUTTON_R1;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_DPAD_UP] = Gamepad.BUTTON_DPAD_UP;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_DPAD_RIGHT] = Gamepad.BUTTON_DPAD_RIGHT;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_DPAD_DOWN] = Gamepad.BUTTON_DPAD_DOWN;
        BUTTON_MAP[GLFW_GAMEPAD_BUTTON_DPAD_LEFT] = Gamepad.BUTTON_DPAD_LEFT;
    }

    private GLFWGamepadState glfwState;
    private boolean initialized;

    /** Maps a GLFW gamepad button index to a JavaBlocks {@link Gamepad} button code, or -1 if unused. */
    public static int mapButton(int glfwButton) {
        if (glfwButton < 0 || glfwButton >= BUTTON_MAP.length) return -1;
        return BUTTON_MAP[glfwButton];
    }

    /** Converts a GLFW trigger axis value (-1 released .. +1 fully pressed) to 0..1, clamped. */
    public static float normalizeTrigger(float glfwValue) {
        if (!Float.isFinite(glfwValue)) return 0f;
        float normalized = (glfwValue + 1f) * 0.5f;
        return Math.max(0f, Math.min(1f, normalized));
    }

    private boolean ensureInitialized() {
        if (initialized) return true;
        if (!GLFW.glfwInit()) return false;
        glfwState = GLFWGamepadState.malloc();
        initialized = true;
        return true;
    }

    @Override
    public void poll(GamepadState[] states) {
        if (states == null) throw new IllegalArgumentException("states required");
        boolean ready = ensureInitialized();
        for (int slot = 0; slot < states.length; slot++) states[slot].clear();
        if (!ready) return;
        int slots = Math.min(states.length, MAX_SLOTS);
        for (int slot = 0; slot < slots; slot++) {
            if (!GLFW.glfwJoystickPresent(slot) || !GLFW.glfwJoystickIsGamepad(slot)) continue;
            if (!GLFW.glfwGetGamepadState(slot, glfwState)) continue;
            String name = GLFW.glfwGetJoystickName(slot);
            String guid = GLFW.glfwGetJoystickGUID(slot);
            GamepadState state = states[slot];
            state.setConnected(name == null || name.isBlank() ? "Xbox Controller" : name, guid == null ? "" : guid);
            for (int glfwButton = 0; glfwButton < BUTTON_MAP.length; glfwButton++) {
                int mapped = BUTTON_MAP[glfwButton];
                if (mapped >= 0) state.setButton(mapped, glfwState.buttons(glfwButton) == GLFW.GLFW_PRESS);
            }
            state.setAxis(Gamepad.AXIS_LEFT_X, glfwState.axes(GLFW_GAMEPAD_AXIS_LEFT_X));
            state.setAxis(Gamepad.AXIS_LEFT_Y, glfwState.axes(GLFW_GAMEPAD_AXIS_LEFT_Y));
            state.setAxis(Gamepad.AXIS_RIGHT_X, glfwState.axes(GLFW_GAMEPAD_AXIS_RIGHT_X));
            state.setAxis(Gamepad.AXIS_RIGHT_Y, glfwState.axes(GLFW_GAMEPAD_AXIS_RIGHT_Y));
            float leftTrigger = normalizeTrigger(glfwState.axes(GLFW_GAMEPAD_AXIS_LEFT_TRIGGER));
            float rightTrigger = normalizeTrigger(glfwState.axes(GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER));
            state.setAxis(Gamepad.AXIS_LEFT_TRIGGER, leftTrigger);
            state.setAxis(Gamepad.AXIS_RIGHT_TRIGGER, rightTrigger);
            if (leftTrigger >= TRIGGER_BUTTON_THRESHOLD) state.setButton(Gamepad.BUTTON_L2, true);
            if (rightTrigger >= TRIGGER_BUTTON_THRESHOLD) state.setButton(Gamepad.BUTTON_R2, true);
        }
    }

    @Override
    public boolean supportsRumble() {
        return false;
    }

    @Override
    public boolean updateMappings(String mappings) {
        if (mappings == null || mappings.isBlank()) return false;
        if (!ensureInitialized()) return false;
        ByteBuffer utf8 = MemoryUtil.memUTF8(mappings);
        try {
            return GLFW.glfwUpdateGamepadMappings(utf8);
        } finally {
            MemoryUtil.memFree(utf8);
        }
    }

    @Override
    public void close() {
        if (glfwState != null) {
            glfwState.free();
            glfwState = null;
        }
        initialized = false;
    }
}
