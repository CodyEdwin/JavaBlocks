package com.javablocks.desktop;

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.javablocks.editor.StudioApplication;

/**
 * Unified desktop entry point.
 * <ul>
 *   <li>{@code javablocks-desktop studio} (default) launches JavaBlocks Studio.</li>
 *   <li>{@code javablocks-desktop demo [--frames N] [--screenshot file.png] [--width W] [--height H]}
 *       launches the Neon Plaza PBR showcase.</li>
 * </ul>
 */
public final class JavaBlocksDesktopLauncher {
    private JavaBlocksDesktopLauncher() {
    }

    public static void main(String[] args) {
        if (args != null && args.length > 0 && "demo".equalsIgnoreCase(args[0])) {
            launchDemo(args);
        } else {
            launchStudio();
        }
    }

    private static void launchStudio() {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("JavaBlocks Studio");
        config.setWindowedMode(1440, 900);
        config.setResizable(true);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.disableAudio(true);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
        new Lwjgl3Application(new StudioApplication(), config);
    }

    private static void launchDemo(String[] args) {
        int maxFrames = 0;
        String screenshot = null;
        int width = 1280;
        int height = 720;
        for (int i = 1; i < args.length; i++) {
            switch (args[i]) {
                case "--frames" -> {
                    if (i + 1 < args.length) maxFrames = Integer.parseInt(args[++i]);
                }
                case "--screenshot" -> {
                    if (i + 1 < args.length) screenshot = args[++i];
                }
                case "--width" -> {
                    if (i + 1 < args.length) width = Integer.parseInt(args[++i]);
                }
                case "--height" -> {
                    if (i + 1 < args.length) height = Integer.parseInt(args[++i]);
                }
                default -> System.err.println("Ignoring unknown demo argument: " + args[i]);
            }
        }
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("JavaBlocks - Neon Plaza PBR Demo");
        config.setWindowedMode(width, height);
        config.setResizable(false);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.disableAudio(true);
        config.setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3);
        new Lwjgl3Application(new JavaBlocksDemo(maxFrames, screenshot), config);
    }
}
