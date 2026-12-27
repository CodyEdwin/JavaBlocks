package com.javablocks.opencode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes OpenCode configuration into a JavaBlocks project: {@code opencode.json}, {@code AGENTS.md}
 * and a project skill at {@code .opencode/skills/javablocks/SKILL.md}. The AI then uses the user's
 * existing OpenCode login/subscription with project-specific JavaBlocks knowledge.
 */
public final class OpenCodeWorkspace {
    public static final String CONFIG = """
            {
              "$schema": "https://opencode.ai/config.json",
              "instructions": ["AGENTS.md"]
            }
            """;
    public static final String AGENTS = """
            # JavaBlocks project - AI guide

            This is a JavaBlocks game project. Use the `javablocks` skill for engine APIs and scene format.

            - Scenes use the `.jbs` JSON format (nodes, transforms, groups, properties, children).
            - Prefer editing scenes and JB Script files in small, testable steps.
            - Mesh nodes use properties: mesh = cube | sphere | cylinder | cone | plane, material = gold | brushed_steel | cobalt_plastic | neon_cyan | neon_magenta | glass | concrete, optional script = "<JB Script source>".
            - JB Script is indentation-based with `var`, `func`, `if/elif/else`, `while`, `for i in range(n)`, lists and `print`.
            - Host bridge: host("spawn_mesh", name, mesh, material, x, y, z); host("move", name, x, y, z); host("set_property", name, key, value); host("remove", name).
            - Keep code pure Java 21 (JDK + LibGDX). Run `./gradlew test` after engine changes.

            When asked to build a feature, first inspect `scenes/` and `scripts/`, then make focused edits and summarize them.
            """;
    public static final String SKILL = """
            ---
            name: javablocks
            description: Build and edit JavaBlocks games, scenes (.jbs), and JB Script gameplay code. Use when working in a JavaBlocks project.
            ---

            # JavaBlocks skill

            ## Engine quick reference
            - `core`: `SceneTree`, `Node` (parent/child, groups, lifecycle signals, process modes), ECS `World`/`Entity`/`ComponentType`/`Query`, `SceneSerializer` (`.jbs` JSON).
            - Rendering: `LibGdxSceneRenderer` forward+ PBR pipeline (HDR, shadows, bloom, ACES, FXAA), `PbrMaterial`, `MaterialLibrary.withDefaults()`.
            - Physics: `PhysicsWorld2D` (Box2D), `PhysicsWorld3D` (boxes/spheres, raycasts, buoyancy).
            - Networking: `GameServer`, `GameClient`, `ReplicationServer`, `ReplicationClient` (delta snapshots, prediction, RPC).
            - Scripting: `JbScript` (indentation language), `SceneScriptHost` host functions: spawn, spawn_mesh, move, set_property, get_property, remove, node_exists.
            - Editor: `EditorModel` (undo/redo commands, inspector, console, play sessions).

            ## Scene (.jbs) example
            ```json
            {"type":"Node","name":"Scene","position":[0,0,0],"rotation":[0,0,0,1],"scale":[1,1,1],
             "properties":{},"children":[
               {"type":"Node","name":"Crate","position":[0,1,0],"rotation":[0,0,0,1],"scale":[1,1,1],
                "properties":{"mesh":"cube","material":"gold"},"children":[]}
             ]}
            ```

            ## JB Script example
            ```
            host("spawn_mesh", "Crate", "cube", "gold", 0, 1, 0)
            for i in range(5):
                print("spawned", i)
            ```

            ## Workflow
            1. Read existing files before editing.
            2. Make small focused changes.
            3. Keep generated scripts deterministic and beginner-friendly.
            """;

    private OpenCodeWorkspace() {
    }

    /** Files written by {@link #scaffold}: config, AGENTS.md, and the project skill. */
    public static List<Path> scaffold(Path projectDirectory, boolean overwrite) throws IOException {
        if (projectDirectory == null) throw new IllegalArgumentException("projectDirectory required");
        Path root = projectDirectory.toAbsolutePath().normalize();
        Files.createDirectories(root);
        List<Path> written = new ArrayList<>();
        written.add(writeIfAllowed(root.resolve("opencode.json"), CONFIG, overwrite));
        written.add(writeIfAllowed(root.resolve("AGENTS.md"), AGENTS, overwrite));
        Path skill = root.resolve(".opencode/skills/javablocks/SKILL.md");
        Files.createDirectories(skill.getParent());
        written.add(writeIfAllowed(skill, SKILL, overwrite));
        return List.copyOf(written);
    }

    private static Path writeIfAllowed(Path file, String content, boolean overwrite) throws IOException {
        if (!Files.exists(file) || overwrite) Files.writeString(file, content, StandardCharsets.UTF_8);
        return file;
    }
}
