package com.javablocks.core.input;

/**
 * Platform-independent gamepad codes using the SDL/Xbox layout. Platform adapters translate device
 * events (LibGDX gdx-controllers mappings, Android MotionEvent, iOS GameController) to these codes.
 */
public final class Gamepad {
    public static final int AXIS_LEFT_X = 0;
    public static final int AXIS_LEFT_Y = 1;
    public static final int AXIS_RIGHT_X = 2;
    public static final int AXIS_RIGHT_Y = 3;
    public static final int AXIS_LEFT_TRIGGER = 4;
    public static final int AXIS_RIGHT_TRIGGER = 5;
    public static final int AXIS_COUNT = 16;

    public static final int BUTTON_A = 0;
    public static final int BUTTON_B = 1;
    public static final int BUTTON_X = 2;
    public static final int BUTTON_Y = 3;
    public static final int BUTTON_BACK = 4;
    public static final int BUTTON_START = 5;
    public static final int BUTTON_L1 = 6;
    public static final int BUTTON_R1 = 7;
    public static final int BUTTON_L2 = 8;
    public static final int BUTTON_R2 = 9;
    public static final int BUTTON_DPAD_UP = 10;
    public static final int BUTTON_DPAD_DOWN = 11;
    public static final int BUTTON_DPAD_LEFT = 12;
    public static final int BUTTON_DPAD_RIGHT = 13;
    public static final int BUTTON_GUIDE = 14;
    public static final int BUTTON_LEFT_STICK = 15;
    public static final int BUTTON_RIGHT_STICK = 16;
    public static final int BUTTON_COUNT = 17;

    private Gamepad() {
    }
}
