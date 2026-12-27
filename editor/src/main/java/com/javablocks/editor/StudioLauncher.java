package com.javablocks.editor;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;

/** Desktop entry point for JavaBlocks Studio (LWJGL3). */
public final class StudioLauncher {
    private StudioLauncher() {
    }

    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        configureStudioWindow(config);
        new Lwjgl3Application(new StudioApplication(), config);
    }

    /**
     * Applies the standard Studio window configuration: title, vsync/60 FPS target, no audio,
     * OpenGL 3 core, and a size/position clamped to the current monitor so the window (including
     * its title bar) always fits on screen.
     */
    public static void configureStudioWindow(Lwjgl3ApplicationConfiguration config) {
        StudioWindow.Bounds bounds = StudioWindow.computeBounds();
        config.setTitle("JavaBlocks Studio");
        config.setWindowedMode(bounds.width(), bounds.height());
        if (bounds.x() >= 0 && bounds.y() >= 0) config.setWindowPosition(bounds.x(), bounds.y());
        // Keep enough width for the full toolbar; never exceed the fitted window on tiny screens.
        config.setWindowSizeLimits(Math.min(1248, bounds.width()), Math.min(600, bounds.height()), -1, -1);
        config.setResizable(true);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.disableAudio(true);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
    }
}
