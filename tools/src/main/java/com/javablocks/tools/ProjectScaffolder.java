package com.javablocks.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.javablocks.core.node.Node;
import com.javablocks.core.scene.NodeRegistry;
import com.javablocks.core.scene.SceneSerializer;
import com.javablocks.opencode.OpenCodeWorkspace;

/** Creates a ready-to-open JavaBlocks project with a showcase scene, sample JB Script and OpenCode AI setup. */
public final class ProjectScaffolder {
    public record ScaffoldResult(Path root, String name, Path sceneFile, List<Path> files) {
    }

    private ProjectScaffolder() {
    }

    public static ScaffoldResult create(Path directory, String name, boolean force) throws IOException {
        if (directory == null) throw new IllegalArgumentException("project directory required");
        Path root = directory.toAbsolutePath().normalize();
        String projectName = name == null || name.isBlank() ? defaultName(root) : name.trim();
        if (!projectName.matches("[A-Za-z0-9 _.-]{1,40}")) throw new IllegalArgumentException("Project name must be 1-40 letters, digits, space, '_', '.' or '-'");
        if (Files.exists(root)) {
            try (Stream<Path> entries = Files.list(root)) {
                if (entries.findAny().isPresent() && !force) {
                    throw new IOException("Directory is not empty: " + root + " (use --force to overwrite generated files)");
                }
            }
        }
        Files.createDirectories(root.resolve("scenes"));
        Files.createDirectories(root.resolve("scripts"));
        Files.createDirectories(root.resolve("assets"));
        Files.createDirectories(root.resolve("mods"));
        List<Path> files = new ArrayList<>();

        Path sceneFile = root.resolve("scenes/main.jbs");
        SceneSerializer.save(sceneFile, buildMainScene(), NodeRegistry.defaultRegistry());
        files.add(sceneFile);

        Path scriptFile = root.resolve("scripts/spin.jbs");
        Files.writeString(scriptFile, sampleScript(), StandardCharsets.UTF_8);
        files.add(scriptFile);

        Path projectFile = root.resolve("project.json");
        Files.writeString(projectFile, projectJson(projectName), StandardCharsets.UTF_8);
        files.add(projectFile);

        Path readme = root.resolve("README.md");
        Files.writeString(readme, readme(projectName), StandardCharsets.UTF_8);
        files.add(readme);

        files.addAll(OpenCodeWorkspace.scaffold(root, force));
        return new ScaffoldResult(root, projectName, sceneFile, List.copyOf(files));
    }

    private static String defaultName(Path root) {
        Path fileName = root.getFileName();
        String raw = fileName == null ? "MyGame" : fileName.toString();
        String cleaned = raw.replaceAll("[^A-Za-z0-9 _.-]", " ").trim();
        if (cleaned.isEmpty()) cleaned = "MyGame";
        return cleaned.length() > 40 ? cleaned.substring(0, 40) : cleaned;
    }

    public static Node buildMainScene() {
        Node scene = new Node("Main");
        Node floor = new Node("PlazaFloor").setPosition(0f, 0f, 0f).setScale(18f, 1f, 18f);
        floor.setProperty("mesh", "plane").setProperty("material", "concrete").setProperty("castShadows", false);
        scene.addChild(floor);
        scene.addChild(mesh("GoldOrb", "sphere", "gold", 0f, 1.4f, 0f, 2.0f));
        scene.addChild(mesh("Pedestal", "cylinder", "brushed_steel", 0f, 0.25f, 0f, 3.0f).setScale(3.0f, 0.5f, 3.0f));
        scene.addChild(mesh("CobaltCube", "cube", "cobalt_plastic", -3.2f, 0.8f, -1.2f, 1.6f));
        scene.addChild(mesh("NeonPillar", "cylinder", "neon_cyan", 3.0f, 1.4f, -1.8f, 0.8f).setScale(0.8f, 2.8f, 0.8f));
        scene.addChild(mesh("GlassOrb", "sphere", "glass", 2.8f, 1.0f, 2.2f, 1.8f));
        Node spawn = new Node("Spawn");
        spawn.setProperty("script", "host(\"spawn_mesh\", \"WelcomeCube\", \"cube\", \"neon_magenta\", 0, 0.6, 3)\nprint(\"Welcome to JavaBlocks!\")\n");
        scene.addChild(spawn);
        return scene;
    }

    private static Node mesh(String name, String mesh, String material, float x, float y, float z, float scale) {
        Node node = new Node(name).setPosition(x, y, z).setScale(scale, scale, scale);
        node.setProperty("mesh", mesh).setProperty("material", material);
        return node;
    }

    private static String sampleScript() {
        return """
                # JB Script sample: spawn three glowing markers in a row.
                for i in range(3):
                    host("spawn_mesh", "Marker", "sphere", "neon_cyan", -3 + i * 3, 1, 4)
                    print("Marker spawned", i)
                """;
    }

    private static String projectJson(String name) {
        String escaped = name.replace("\\", "\\\\").replace("\"", "\\\"");
        return """
                {
                  "name": "%s",
                  "version": "0.1.0",
                  "engine": "javablocks",
                  "engineVersion": "0.1.0",
                  "mainScene": "res://scenes/main.jbs",
                  "platforms": ["desktop", "android", "ios", "html"]
                }
                """.formatted(escaped);
    }

    private static String readme(String name) {
        return """
                # %s

                A JavaBlocks game project created with `jb new`.

                ## Layout
                - `project.json` - project metadata and main scene
                - `scenes/main.jbs` - Godot-style node scene (JSON) with PBR mesh nodes and a JB Script trigger
                - `scripts/spin.jbs` - sample JB Script gameplay script
                - `assets/` - models, textures and audio imported by `AssetPipeline`
                - `mods/` - optional plugin/mod jars discovered with ServiceLoader
                - `opencode.json` + `.opencode/skills/javablocks/SKILL.md` - OpenCode AI integration

                ## Open in Studio
                Run the desktop app and use the console or top bar to load `scenes/main.jbs`:

                ```bash
                ./gradlew :client-desktop:run --args="studio"
                ```

                ## Ask the AI copilot (OpenCode Go subscription)
                Sign in once with the OpenCode CLI (`opencode auth login` or your existing OpenCode Go setup), then:

                ```bash
                ./gradlew :tools:run --args="ai . Add a spinning row of gold coins and a jump script"
                ```

                JavaBlocks invokes `opencode run` in this directory using your existing OpenCode login - no API key is stored.

                ## Validate and export

                ```bash
                ./gradlew :tools:run --args="validate scenes/main.jbs"
                ./gradlew :tools:run --args="export android ."
                ```
                Export staging produces `exports/<platform>/export-manifest.json` plus the project bundle and platform toolchain notes;
                APK/IPA/HTML binaries require their external SDKs (Android SDK, macOS/RoboVM, GWT).
                """.formatted(name);
    }
}
