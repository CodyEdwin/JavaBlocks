package com.javablocks.client.ios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class IosPlatformAdapterTest {
    @Test
    void gameCenterHapticsAndExportProfile() {
        List<Integer> impacts = new ArrayList<>();
        List<Integer> vibrations = new ArrayList<>();
        IosPlatformAdapter adapter = new IosPlatformAdapter(new IosPlatformAdapter.HapticEngine() {
            @Override
            public void impact(int style) {
                impacts.add(style);
            }

            @Override
            public void vibrate(int milliseconds) {
                vibrations.add(milliseconds);
            }
        });
        assertEquals("guest", adapter.signInToGameCenter());
        adapter.setGameCenterAuth(() -> "G:123456789");
        assertEquals("G:123456789", adapter.signInToGameCenter());
        adapter.setGameCenterAuth(() -> "  ");
        assertEquals("guest", adapter.signInToGameCenter());

        adapter.hapticImpact(1);
        adapter.hapticImpact(2);
        adapter.vibrate(40);
        assertEquals(List.of(1, 2), impacts);
        assertEquals(List.of(40), vibrations);
        assertEquals(2, adapter.impactCount());
        assertEquals(40, adapter.totalVibrationMillis());
        assertThrows(IllegalArgumentException.class, () -> adapter.hapticImpact(3));
        assertThrows(IllegalArgumentException.class, () -> adapter.vibrate(0));

        Map<String, Object> profile = IosPlatformAdapter.exportProfile();
        assertEquals("ios", profile.get("platform"));
        assertEquals("gdx-backend-robovm", profile.get("backend"));
        assertEquals("IPA", profile.get("artifact"));
        assertEquals(false, profile.get("availableInThisEnvironment"));
        assertTrue(profile.get("toolchain").toString().contains("RoboVM"));
    }
}
