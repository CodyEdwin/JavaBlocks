package com.javablocks.client.android;

import java.util.LinkedHashMap;
import java.util.Map;

import com.javablocks.core.input.InputManager;
import com.javablocks.core.math.MathUtil;

/**
 * Pure-Java Android platform adapter: adaptive touch controls feeding the shared InputManager and
 * export metadata for the LibGDX Android backend. The actual APK build requires the Android SDK and
 * Gradle Android plugin (not bundled in this pure-JVM repository).
 */
public final class AndroidPlatformAdapter {
    public static final String PLATFORM = "android";

    public AndroidPlatformAdapter() {
    }

    public static Map<String, Object> exportProfile() {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("platform", PLATFORM);
        profile.put("backend", "gdx-backend-android");
        profile.put("artifact", "APK/AAB");
        profile.put("toolchain", "Android SDK + NDK + LibGDX Android backend");
        profile.put("availableInThisEnvironment", false);
        profile.put("minSdk", 24);
        profile.put("orientation", "sensorLandscape");
        profile.put("permissions", java.util.List.of("android.permission.INTERNET", "android.permission.VIBRATE"));
        profile.put("notes", "Add the android/ launcher with AndroidApplication + AndroidApplicationConfiguration; share game logic from core/editor modules.");
        return profile;
    }

    public TouchControls createTouchControls(InputManager input, int screenWidth, int screenHeight) {
        return new TouchControls(input, screenWidth, screenHeight);
    }

    /** Left-side virtual joystick + right-side look drag mapped into the unified input layer. */
    public static final class TouchControls {
        private final InputManager input;
        private final int screenWidth;
        private final int screenHeight;
        private final float joystickRadius;
        private int movePointer = -1;
        private int lookPointer = -1;
        private float originX;
        private float originY;
        private float lastLookX;
        private float lastLookY;
        private float lookDeltaX;
        private float lookDeltaY;

        TouchControls(InputManager input, int screenWidth, int screenHeight) {
            if (input == null) throw new IllegalArgumentException("input required");
            if (screenWidth <= 0 || screenHeight <= 0) throw new IllegalArgumentException("screen size must be positive");
            this.input = input;
            this.screenWidth = screenWidth;
            this.screenHeight = screenHeight;
            this.joystickRadius = Math.max(48f, screenHeight * 0.16f);
        }

        public boolean touchDown(int pointer, float x, float y) {
            if (movePointer < 0 && x < screenWidth * 0.45f && y > screenHeight * 0.2f) {
                movePointer = pointer;
                originX = x;
                originY = y;
                input.virtualJoystick(0f, 0f, 0.15f);
                return true;
            }
            if (lookPointer < 0) {
                lookPointer = pointer;
                lastLookX = x;
                lastLookY = y;
                return false;
            }
            return false;
        }

        public void touchDragged(int pointer, float x, float y) {
            if (pointer == movePointer) {
                float dx = MathUtil.clamp((x - originX) / joystickRadius, -1f, 1f);
                float dy = MathUtil.clamp(-(y - originY) / joystickRadius, -1f, 1f);
                input.virtualJoystick(dx, dy, 0.15f);
            } else if (pointer == lookPointer) {
                lookDeltaX += x - lastLookX;
                lookDeltaY += y - lastLookY;
                lastLookX = x;
                lastLookY = y;
            }
        }

        public void touchUp(int pointer) {
            if (pointer == movePointer) {
                movePointer = -1;
                input.virtualJoystick(0f, 0f, 0.15f);
            } else if (pointer == lookPointer) {
                lookPointer = -1;
            }
        }

        /** Returns accumulated look delta in screen pixels and resets it. */
        public float consumeLookDeltaX() {
            float value = lookDeltaX;
            lookDeltaX = 0f;
            return value;
        }

        public float consumeLookDeltaY() {
            float value = lookDeltaY;
            lookDeltaY = 0f;
            return value;
        }

        public boolean joystickActive() {
            return movePointer >= 0;
        }

        public boolean lookActive() {
            return lookPointer >= 0;
        }

        public float joystickRadius() {
            return joystickRadius;
        }
    }
}
