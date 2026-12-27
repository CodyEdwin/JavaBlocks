package com.javablocks.modelcreator.workspace;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.StarterRecipes;

/** Creates a ready-to-use workspace with OpenCode MCP configuration, skill, AGENTS.md and starter model. */
public final class ModelWorkspaceScaffolder {
    public static final List<String> DEFAULT_MCP_COMMAND = List.of("modelcreator", "mcp");

    public ScaffoldResult scaffold(Path directory, String projectName, List<String> mcpCommand, boolean overwrite) throws IOException {
        if (directory == null) throw new IllegalArgumentException("directory required");
        Path root = directory.toAbsolutePath().normalize();
        Path models = root.resolve("models");
        Path exports = root.resolve("exports");
        Path skillDir = root.resolve(".opencode/skills/model-creator");
        Files.createDirectories(models);
        Files.createDirectories(exports);
        Files.createDirectories(skillDir);

        List<String> command = mcpCommand == null || mcpCommand.isEmpty() ? DEFAULT_MCP_COMMAND : mcpCommand;
        Map<Path, String> files = new LinkedHashMap<>();
        files.put(root.resolve("opencode.json"), opencodeJson(command));
        files.put(root.resolve("AGENTS.md"), WorkspaceDocuments.agentsMarkdown(projectName));
        files.put(skillDir.resolve("SKILL.md"), WorkspaceDocuments.skillMarkdown());
        files.put(root.resolve("README.md"), WorkspaceDocuments.readmeMarkdown(projectName, command));

        ModelWorkspace workspace = new ModelWorkspace(root);
        Path starter = workspace.recipePath("starter");
        String starterName = projectName == null || projectName.isBlank() ? "Starter Beacon" : projectName.trim() + " Starter";
        files.put(starter, com.javablocks.modelcreator.format.ModelRecipeJson.writePretty(StarterRecipes.starter(starterName)));

        List<Path> created = new ArrayList<>();
        List<Path> skipped = new ArrayList<>();
        for (Map.Entry<Path, String> entry : files.entrySet()) {
            Path file = entry.getKey();
            if (Files.exists(file) && !overwrite) {
                skipped.add(file);
                continue;
            }
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue(), StandardCharsets.UTF_8);
            created.add(file);
        }
        return new ScaffoldResult(root, starter, created, skipped);
    }

    public static String opencodeJson(List<String> mcpCommand) {
        List<String> command = mcpCommand == null || mcpCommand.isEmpty() ? DEFAULT_MCP_COMMAND : mcpCommand;
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("$schema", new JsonValue("https://opencode.ai/config.json"));
        JsonValue instructions = new JsonValue(JsonValue.ValueType.array);
        instructions.addChild(new JsonValue("AGENTS.md"));
        root.addChild("instructions", instructions);
        JsonValue mcp = new JsonValue(JsonValue.ValueType.object);
        JsonValue servers = new JsonValue(JsonValue.ValueType.object);
        JsonValue modelcreator = new JsonValue(JsonValue.ValueType.object);
        modelcreator.addChild("type", new JsonValue("local"));
        JsonValue cmd = new JsonValue(JsonValue.ValueType.array);
        for (String part : command) cmd.addChild(new JsonValue(part));
        modelcreator.addChild("command", cmd);
        modelcreator.addChild("protocol", new JsonValue("legacy"));
        servers.addChild("modelcreator", modelcreator);
        mcp.addChild("servers", servers);
        root.addChild("mcp", mcp);
        return root.prettyPrint(JsonWriter.OutputType.json, 100).replace("\t", "  ");
    }
}
