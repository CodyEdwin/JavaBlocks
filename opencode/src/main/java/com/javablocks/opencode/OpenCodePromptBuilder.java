package com.javablocks.opencode;

/** Builds context-rich prompts for using OpenCode as a JavaBlocks game-building copilot. */
public final class OpenCodePromptBuilder {
    private OpenCodePromptBuilder() {
    }

    public static String gameBuildPrompt(String projectName, String sceneJson, String userRequest) {
        String request = userRequest == null ? "" : userRequest.trim();
        String scene = sceneJson == null ? "{}" : sceneJson;
        if (scene.length() > 6000) scene = scene.substring(0, 6000) + "\n... (truncated)";
        return """
                You are the AI game-building copilot inside JavaBlocks Studio.
                Project: %s
                You may edit files in this project directory, create JB Script gameplay code, and adjust scenes.
                The current edited scene is serialized below as JavaBlocks JSON (Godot-style nodes + properties):
                <scene>
                %s
                </scene>

                JavaBlocks facts:
                - Modules: core (nodes/ECS/PBR rendering/physics/audio/input/networking/JB Script/AI/procgen), editor, assets, plugins, server (REST), marketplace, clients.
                - Scene files are .jbs JSON. Mesh nodes use properties "mesh" (cube/sphere/cylinder/cone/plane or registered mesh id), "material" (gold, brushed_steel, cobalt_plastic, neon_cyan, neon_magenta, glass, concrete, rubber_dark) and optional "script".
                - JB Script is indentation-based: var, func, if/elif/else, while, for i in range(n), lists, print and host("spawn_mesh", name, mesh, material, x, y, z), host("move", name, x, y, z), host("set_property", name, key, value).
                - Prefer small, testable changes and explain what files you changed.

                User request:
                %s
                """.formatted(projectName == null || projectName.isBlank() ? "Untitled" : projectName, scene, request);
    }

    public static String explainErrorPrompt(String error, String userRequest) {
        return """
                You are helping a JavaBlocks creator debug a game error.
                Error:
                %s

                Context/request:
                %s

                Explain the likely cause in beginner-friendly language and propose a concrete fix using JavaBlocks APIs or JB Script.
                """.formatted(error == null ? "(no error text)" : error, userRequest == null ? "" : userRequest.trim());
    }
}
