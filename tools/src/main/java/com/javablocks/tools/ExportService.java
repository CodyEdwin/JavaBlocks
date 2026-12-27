package com.javablocks.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.client.android.AndroidPlatformAdapter;
import com.javablocks.client.html.HtmlPlatformAdapter;
import com.javablocks.client.ios.IosPlatformAdapter;

/**
 * Stages a cross-platform export bundle for a JavaBlocks project: copies scenes/scripts/mods and
 * writes an export manifest with adaptive platform settings. Native packaging (APK/IPA/HTML/JAR)
 * is performed by external SDK toolchains documented in each platform profile.
 */
public final class ExportService {
    private ExportService() {
    }

    public static Map<String, Object> profile(String platform) {
        return switch (platform.toLowerCase(java.util.Locale.ROOT)) {
            case "android" -> AndroidPlatformAdapter.exportProfile();
            case "ios" -> IosPlatformAdapter.exportProfile();
            case "html" -> HtmlPlatformAdapter.exportProfile();
            case "desktop" -> desktopProfile();
            default -> throw new IllegalArgumentException("Unknown export platform: " + platform + " (expected desktop, android, ios or html)");
        };
    }

    private static Map<String, Object> desktopProfile() {
        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("platform", "desktop");
        profile.put("backend", "gdx-backend-lwjgl3");
        profile.put("artifact", "runnable JAR / installDist distribution");
        profile.put("toolchain", "JDK 21 (available in this environment)");
        profile.put("availableInThisEnvironment", true);
        profile.put("notes", "Run ./gradlew :client-desktop:installDist and launch build/install/javablocks-desktop/bin/javablocks-desktop demo or studio.");
        return profile;
    }

    public static Path export(Path projectDirectory, String platform, Path outputDirectory) throws IOException {
        Path projectRoot = projectDirectory.toAbsolutePath().normalize();
        String projectFile = "project.json";
        if (!Files.isRegularFile(projectRoot.resolve(projectFile))) throw new IOException("Not a JavaBlocks project (missing project.json): " + projectRoot);
        String normalizedPlatform = platform == null ? "" : platform.toLowerCase(java.util.Locale.ROOT);
        Map<String, Object> profile = profile(normalizedPlatform);
        JsonValue project = new JsonReader().parse(Files.readString(projectRoot.resolve(projectFile), StandardCharsets.UTF_8));
        if (project == null || !project.isObject()) throw new IOException("project.json is malformed");
        String projectName = project.getString("name", projectRoot.getFileName().toString());
        String mainScene = project.getString("mainScene", "res://scenes/main.jbs");
        Path mainSceneFile = projectRoot.resolve(mainScene.replaceFirst("^res://", ""));
        if (!Files.isRegularFile(mainSceneFile)) throw new IOException("Main scene not found: " + mainScene);

        Path exportRoot = (outputDirectory != null ? outputDirectory.toAbsolutePath().normalize() : projectRoot.resolve("exports"))
                .resolve(normalizedPlatform);
        Path gameDir = exportRoot.resolve("game");
        Files.createDirectories(gameDir);
        List<String> copied = new ArrayList<>();
        for (String folder : List.of("scenes", "scripts", "mods")) {
            Path source = projectRoot.resolve(folder);
            if (!Files.isDirectory(source)) continue;
            try (Stream<Path> walk = Files.walk(source)) {
                for (Path path : walk.filter(Files::isRegularFile).toList()) {
                    Path relative = projectRoot.relativize(path);
                    Path target = gameDir.resolve(relative.toString());
                    Files.createDirectories(target.getParent());
                    Files.copy(path, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                    copied.add(relative.toString().replace('\\', '/'));
                }
            }
        }
        Files.copy(projectRoot.resolve(projectFile), gameDir.resolve(projectFile), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        copied.add(projectFile);

        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("format", "javablocks-export");
        manifest.put("version", 1);
        manifest.put("projectName", projectName);
        manifest.put("platform", normalizedPlatform);
        manifest.put("mainScene", mainScene);
        manifest.put("createdAtEpochMillis", System.currentTimeMillis());
        manifest.put("profile", profile);
        manifest.put("files", copied);
        Files.writeString(exportRoot.resolve("export-manifest.json"), toJson(manifest).toJson(JsonWriter.OutputType.json), StandardCharsets.UTF_8);
        return exportRoot;
    }

    private static JsonValue toJson(Object value) {
        if (value == null) return new JsonValue(JsonValue.ValueType.nullValue);
        if (value instanceof String s) return new JsonValue(s);
        if (value instanceof Boolean b) return new JsonValue(b);
        if (value instanceof Number n) return n instanceof Float || n instanceof Double ? new JsonValue(n.doubleValue()) : new JsonValue(n.longValue());
        if (value instanceof Map<?, ?> map) {
            JsonValue object = new JsonValue(JsonValue.ValueType.object);
            for (Map.Entry<?, ?> entry : map.entrySet()) object.addChild(String.valueOf(entry.getKey()), toJson(entry.getValue()));
            return object;
        }
        if (value instanceof Iterable<?> iterable) {
            JsonValue array = new JsonValue(JsonValue.ValueType.array);
            for (Object item : iterable) array.addChild(toJson(item));
            return array;
        }
        return new JsonValue(String.valueOf(value));
    }
}
