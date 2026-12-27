package com.javablocks.client.ios;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure-Java iOS platform adapter for RoboVM-style integrations: Game Center sign-in hook, haptic
 * feedback bridge and export metadata. Building an IPA requires macOS, Xcode and RoboVM.
 */
public final class IosPlatformAdapter {
    public static final String PLATFORM = "ios";

    @FunctionalInterface
    public interface GameCenterAuth {
        String authenticatePlayer();
    }

    public interface HapticEngine {
        void impact(int style);

        void vibrate(int milliseconds);
    }

    private final HapticEngine haptics;
    private GameCenterAuth gameCenterAuth;
    private int impactCount;
    private int vibrationMillis;

    public IosPlatformAdapter(HapticEngine haptics) {
        if (haptics == null) throw new IllegalArgumentException("haptics required");
        this.haptics = haptics;
    }

    public void setGameCenterAuth(GameCenterAuth gameCenterAuth) {
        this.gameCenterAuth = gameCenterAuth;
    }

    public String signInToGameCenter() {
        if (gameCenterAuth == null) return "guest";
        String player = gameCenterAuth.authenticatePlayer();
        return player == null || player.isBlank() ? "guest" : player;
    }

    /** Triggers a haptic impact; style is 0 light, 1 medium, 2 heavy. */
    public void hapticImpact(int style) {
        if (style < 0 || style > 2) throw new IllegalArgumentException("style must be 0..2");
        impactCount++;
        haptics.impact(style);
    }

    public void vibrate(int milliseconds) {
        if (milliseconds < 1 || milliseconds > 5000) throw new IllegalArgumentException("vibration duration out of range");
        vibrationMillis += milliseconds;
        haptics.vibrate(milliseconds);
    }

    public int impactCount() {
        return impactCount;
    }

    public int totalVibrationMillis() {
        return vibrationMillis;
    }

    public static Map<String, Object> exportProfile() {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("platform", PLATFORM);
        profile.put("backend", "gdx-backend-robovm");
        profile.put("artifact", "IPA");
        profile.put("toolchain", "RoboVM + Xcode on macOS");
        profile.put("availableInThisEnvironment", false);
        profile.put("frameworks", java.util.List.of("GameCenter", "CoreHaptics", "UIKit"));
        profile.put("notes", "Add the ios/ RoboVM launcher module with IOSApplication; share core/editor game code.");
        return profile;
    }
}
