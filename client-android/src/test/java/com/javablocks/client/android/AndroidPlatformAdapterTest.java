package com.javablocks.client.android;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.javablocks.core.input.InputManager;
import com.javablocks.core.input.InputMap;

class AndroidPlatformAdapterTest {
    @Test
    void touchControlsDriveMovementAndLookThroughInputManager() {
        InputManager input = new InputManager(InputMap.defaultMap());
        AndroidPlatformAdapter.TouchControls touch = new AndroidPlatformAdapter().createTouchControls(input, 1280, 720);
        assertEquals(115.2f, touch.joystickRadius(), 0.01f);

        assertTrue(touch.touchDown(0, 150f, 550f));
        assertTrue(touch.joystickActive());
        assertFalse(touch.lookActive());
        input.update();
        assertFalse(input.isActionPressed("MoveRight"));

        touch.touchDragged(0, 150f + 100f, 550f);
        input.update();
        assertTrue(input.isActionPressed("MoveRight"));
        assertTrue(input.getActionStrength("MoveRight") > 0.6f);
        assertEquals((100f / 115.2f - 0.15f) / 0.85f, input.virtualJoystickX(), 0.01f);

        touch.touchDragged(0, 150f, 550f - 100f);
        input.update();
        assertEquals(0f, input.getActionStrength("MoveRight"), 1.0e-5f);
        assertTrue(input.isActionPressed("MoveForward"));
        assertTrue(input.getActionStrength("MoveForward") > 0.6f);

        // Dragging beyond the radius clamps to full strength.
        touch.touchDragged(0, 150f + 400f, 550f - 400f);
        input.update();
        assertEquals(0.7071f, input.virtualJoystickX(), 0.01f);
        assertEquals(0.7071f, input.virtualJoystickY(), 0.01f);

        touch.touchUp(0);
        assertFalse(touch.joystickActive());
        input.update();
        assertFalse(input.isActionPressed("MoveRight"));
        assertFalse(input.isActionPressed("MoveForward"));

        assertFalse(touch.touchDown(1, 1000f, 300f));
        assertTrue(touch.lookActive());
        touch.touchDragged(1, 1040f, 280f);
        touch.touchDragged(1, 1050f, 290f);
        assertEquals(50f, touch.consumeLookDeltaX(), 1.0e-4f);
        assertEquals(-10f, touch.consumeLookDeltaY(), 1.0e-4f);
        assertEquals(0f, touch.consumeLookDeltaX(), 1.0e-4f);
        touch.touchUp(1);
        assertFalse(touch.lookActive());
    }

    @Test
    void exportProfileDescribesBackendAndToolchain() {
        Map<String, Object> profile = AndroidPlatformAdapter.exportProfile();
        assertEquals("android", profile.get("platform"));
        assertEquals("gdx-backend-android", profile.get("backend"));
        assertEquals("APK/AAB", profile.get("artifact"));
        assertEquals(false, profile.get("availableInThisEnvironment"));
        assertEquals(24, profile.get("minSdk"));
        assertTrue(profile.get("toolchain").toString().contains("Android SDK"));
    }
}
