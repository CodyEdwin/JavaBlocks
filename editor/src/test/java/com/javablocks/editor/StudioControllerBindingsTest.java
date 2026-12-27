package com.javablocks.editor;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.javablocks.core.input.Gamepad;
import com.javablocks.core.input.InputBinding;
import com.javablocks.core.input.InputMap;

class StudioControllerBindingsTest {
    @Test
    void studioMapBindsXboxButtonsAndKeepsCameraAndZoomBindings() {
        InputMap map = StudioApplication.studioInputMap();
        assertTrue(map.requireAction("EditorPlay").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_A), false));
        assertTrue(map.requireAction("EditorPause").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_Y), false));
        assertTrue(map.requireAction("EditorStop").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_B), false));
        assertTrue(map.requireAction("EditorUndo").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_BACK), false));
        assertTrue(map.requireAction("EditorRedo").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_GUIDE), false));
        assertTrue(map.requireAction("LookRight").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_X, 1f), false));
        assertTrue(map.requireAction("LookLeft").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_X, -1f), false));
        assertTrue(map.requireAction("LookUp").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_Y, -1f), false));
        assertTrue(map.requireAction("LookDown").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_Y, 1f), false));
        assertTrue(map.requireAction("ZoomIn").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_RIGHT_TRIGGER, 1f), false));
        assertTrue(map.requireAction("ZoomOut").getBindings().contains(InputBinding.gamepadAxis(Gamepad.AXIS_LEFT_TRIGGER, 1f), false));
        // Editor-specific actions do not steal existing gameplay bindings.
        assertTrue(map.requireAction("Jump").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_A), false));
        assertTrue(map.requireAction("Pause").getBindings().contains(InputBinding.gamepadButton(Gamepad.BUTTON_START), false));
    }
}
