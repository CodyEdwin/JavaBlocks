package com.javablocks.modelcreator.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;

class CliProcessorTest {
    @TempDir
    Path tempDir;

    private record Result(int code, String out, String err) {
    }

    private static Result run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        CliProcessor processor = new CliProcessor(new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        int code = processor.run(args);
        return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void helpVersionSchemaAndSplitCommand() {
        Result help = run("help");
        assertEquals(0, help.code());
        assertTrue(help.out().contains("COMMANDS"));
        assertTrue(help.out().contains("ai \"<prompt>\""));
        Result empty = run();
        assertEquals(1, empty.code());
        assertTrue(empty.err().contains("USAGE"));
        Result version = run("version");
        assertEquals(0, version.code());
        assertTrue(version.out().contains("modelcreator 0.1.0"));
        Result schema = run("schema");
        assertEquals(0, schema.code());
        assertTrue(schema.out().contains("AAA QUALITY BAR"));
        assertTrue(schema.out().contains("- lathe:"));
        Result schemaJson = run("schema", "--json");
        assertEquals(0, schemaJson.code());
        JsonValue schemaValue = new JsonReader().parse(schemaJson.out());
        assertEquals("ModelCreator Recipe", schemaValue.getString("title"));
        assertEquals(List.of("cmd", "arg with space", "x"), CliProcessor.splitCommand("cmd \"arg with space\" 'x'"));
        assertEquals(List.of("/opt/modelcreator", "mcp"), CliProcessor.splitCommand("/opt/modelcreator mcp"));
    }

    @Test
    void newListBuildExportAndDoctor() throws Exception {
        Path workspace = tempDir.resolve("ws");
        Result created = run("new", workspace.toString(), "--name", "CLI Workspace", "--mcp-command", "/opt/modelcreator mcp");
        assertEquals(0, created.code(), created.err());
        assertTrue(created.out().contains("created opencode.json"));
        assertTrue(Files.isRegularFile(workspace.resolve("models/starter.model.json")));
        assertTrue(Files.readString(workspace.resolve("opencode.json")).contains("/opt/modelcreator"));
        Result kept = run("new", workspace.toString(), "--mcp-command", "/opt/modelcreator mcp");
        assertEquals(0, kept.code());
        assertTrue(kept.out().contains("kept"));

        Result listed = run("list", "--workspace", workspace.toString());
        assertEquals(0, listed.code());
        assertTrue(listed.out().contains("starter"));
        assertTrue(listed.out().contains("CLI Workspace Starter"));
        Result listedJson = run("list", "--workspace", workspace.toString(), "--json");
        assertEquals(0, listedJson.code());
        JsonValue listJson = new JsonReader().parse(listedJson.out());
        assertEquals(1, listJson.get("models").size);
        assertEquals("starter", listJson.get("models").get(0).getString("slug"));

        Path recipeFile = workspace.resolve("models/starter.model.json");
        Result built = run("build", recipeFile.toString(), "--workspace", workspace.toString());
        assertEquals(0, built.code(), built.err());
        assertTrue(built.out().contains("Model: CLI Workspace Starter"));
        assertTrue(built.out().contains("Quality score:"));
        assertTrue(built.out().contains("Geometry:"));

        Result builtByRelativePath = run("build", "models/starter.model.json", "--workspace", workspace.toString());
        assertEquals(0, builtByRelativePath.code(), builtByRelativePath.err());
        assertTrue(builtByRelativePath.out().contains("Model: CLI Workspace Starter"));

        Result builtBySlug = run("build", "starter", "--workspace", workspace.toString(), "--export");
        assertEquals(0, builtBySlug.code(), builtBySlug.err());
        assertTrue(builtBySlug.out().contains("Exported JavaBlocks bundle"));
        for (String file : List.of("cli-workspace-starter.obj", "cli-workspace-starter.mtl", "cli-workspace-starter.jbmodel.json", "cli-workspace-starter.jbs")) {
            assertTrue(Files.isRegularFile(workspace.resolve("exports/cli-workspace-starter/" + file)), file);
        }
        Result exported = run("export", recipeFile.toString(), "--workspace", workspace.toString(), "--name", "renamed-starter");
        assertEquals(0, exported.code(), exported.err());
        assertTrue(Files.isRegularFile(workspace.resolve("exports/renamed-starter/renamed-starter.jbmodel.json")));

        Result doctor = run("doctor", "--workspace", workspace.toString(), "--bin", "/bin/echo");
        assertEquals(0, doctor.code());
        assertTrue(doctor.out().contains("ModelCreator 0.1.0"));
        assertTrue(doctor.out().contains("Workspace: " + workspace.toAbsolutePath().normalize()));
        assertTrue(doctor.out().contains("Models: 1"));
        assertTrue(doctor.out().contains("OpenCode CLI:"));
        assertTrue(doctor.out().contains("API keys: none stored"));
        Result doctorMissing = run("doctor", "--workspace", workspace.toString(), "--bin", "/no/such/opencode");
        assertEquals(0, doctorMissing.code());
        assertTrue(doctorMissing.out().contains("NOT FOUND"));
    }

    @Test
    void aiRunsDraftAndRefinePassAndExports() throws Exception {
        Path workspace = tempDir.resolve("ai-ws");
        Files.createDirectories(workspace.resolve("models"));
        ModelRecipe draft = new ModelRecipe("Hero Bot", "draft", java.util.Map.of(), List.of(
                Part.of("block", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f)));
        ModelRecipe refined = StarterRecipes.starter("Hero Bot");
        Path argsLog = tempDir.resolve("ai-args.log");
        Path marker = tempDir.resolve("ai-called.marker");
        Path target = workspace.resolve("models/hero-bot.model.json");
        String scriptText = """
                #!/bin/sh
                printf '%s\\n' "$@" >> '__ARGS__'
                if [ ! -f '__MARKER__' ]; then
                  touch '__MARKER__'
                  cat > '__TARGET__' <<'RECIPE_EOF'
                __DRAFT__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_cli_1"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Draft summary"}}'
                  echo '{"type":"step_finish","cost":0.01}'
                else
                  cat > '__TARGET__' <<'RECIPE_EOF'
                __REFINED__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_cli_1"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Refined summary"}}'
                  echo '{"type":"step_finish","cost":0.02}'
                fi
                """.replace("__ARGS__", argsLog.toString())
                .replace("__MARKER__", marker.toString())
                .replace("__TARGET__", target.toString())
                .replace("__DRAFT__", ModelRecipeJson.writePretty(draft))
                .replace("__REFINED__", ModelRecipeJson.writePretty(refined));
        Path script = writeScript("ai-opencode.sh", scriptText);

        Result result = run("ai", "build a detailed hero robot with glowing core", "--workspace", workspace.toString(),
                "--name", "Hero Bot", "--bin", script.toString(), "--model", "opencode-go/glm-5.3", "--timeout", "15", "--export");
        assertEquals(0, result.code(), result.err());
        assertTrue(result.out().contains("Created model: Hero Bot (hero-bot)"));
        assertTrue(result.out().contains("draft + AAA critique/refine"));
        assertTrue(result.out().contains("Final quality:"));
        assertTrue(result.out().contains("Exported JavaBlocks bundle"));
        assertTrue(Files.isRegularFile(target));
        assertTrue(Files.isRegularFile(workspace.resolve("exports/hero-bot/hero-bot.obj")));
        assertEquals(refined.parts().size(), ModelRecipeJson.parse(Files.readString(target)).parts().size());
        String args = Files.readString(argsLog);
        assertTrue(args.contains("--model\nopencode-go/glm-5.3") || args.contains("opencode-go/glm-5.3"));
        assertTrue(args.contains("--session"));
        assertTrue(args.contains("ses_cli_1"));
        assertTrue(args.contains("--title"));
        assertTrue(args.contains("--auto"));
        assertTrue(args.contains("AAA art director"));

        // --json output is machine-readable and --single-pass invokes OpenCode once.
        ModelRecipe solo = StarterRecipes.starter("Solo Bot");
        Path soloTarget = workspace.resolve("models/solo-bot.model.json");
        Path soloLog = tempDir.resolve("solo-args.log");
        Path soloScript = writeScript("solo-opencode.sh", """
                #!/bin/sh
                printf '%s\\n' "$@" >> '__LOG__'
                cat > '__TARGET__' <<'RECIPE_EOF'
                __SOLO__
                RECIPE_EOF
                echo '{"type":"step_start","sessionID":"ses_solo"}'
                echo '{"type":"text","part":{"id":"p1","text":"Solo done"}}'
                echo '{"type":"step_finish","cost":0.005}'
                """.replace("__LOG__", soloLog.toString()).replace("__TARGET__", soloTarget.toString())
                .replace("__SOLO__", ModelRecipeJson.writePretty(solo)));
        Result soloResult = run("ai", "a solo bot", "--workspace", workspace.toString(), "--name", "Solo Bot",
                "--bin", soloScript.toString(), "--single-pass", "--json");
        assertEquals(0, soloResult.code(), soloResult.err());
        JsonValue json = new JsonReader().parse(soloResult.out());
        assertTrue(json.getBoolean("success"));
        assertEquals("solo-bot", json.getString("slug"));
        assertEquals("Solo Bot", json.getString("name"));
        assertFalse(json.getBoolean("refined"));
        assertTrue(json.get("finalQuality").getInt("score") > 0);
        assertTrue(Files.isRegularFile(soloTarget));
        assertTrue(soloResult.err().contains("single pass"));
        String soloArgs = Files.readString(soloLog);
        assertFalse(soloArgs.contains("AAA art director"));
        assertEquals(1, soloArgs.split("--format", -1).length - 1);
    }

    @Test
    void errorsReturnNonZeroAndExplainWithoutStackTrace() throws Exception {
        Result unknown = run("frobnicate");
        assertEquals(1, unknown.code());
        assertTrue(unknown.err().contains("Unknown command"));
        Result badOption = run("list", "--nope");
        assertEquals(1, badOption.code());
        assertTrue(badOption.err().contains("Unknown option"));
        Result missingValue = run("ai", "prompt", "--model");
        assertEquals(1, missingValue.code());
        assertTrue(missingValue.err().contains("requires a value"));
        Result noPrompt = run("ai", "--workspace", tempDir.toString());
        assertEquals(1, noPrompt.code());
        assertTrue(noPrompt.err().contains("requires a prompt"));
        Result badTimeout = run("ai", "prompt", "--workspace", tempDir.toString(), "--timeout", "0");
        assertEquals(1, badTimeout.code());
        assertTrue(badTimeout.err().contains("positive integer"));
        Result badBin = run("ai", "a model", "--workspace", tempDir.toString(), "--bin", tempDir.resolve("missing-bin").toString());
        assertEquals(1, badBin.code());
        assertTrue(badBin.err().contains("OpenCode CLI not found"));
        Result missingRecipe = run("build", tempDir.resolve("nope.model.json").toString());
        assertEquals(1, missingRecipe.code());
        assertTrue(missingRecipe.err().contains("Recipe not found"));
        Path badRecipe = tempDir.resolve("bad.model.json");
        Files.writeString(badRecipe, "{\"format\":\"modelcreator-recipe\",\"version\":1,\"name\":\"Bad\",\"parts\":[]}");
        Result invalid = run("build", badRecipe.toString(), "--workspace", tempDir.toString());
        assertEquals(1, invalid.code());
        assertTrue(invalid.err().contains("parts must contain at least one part"));
        Result badName = run("new", tempDir.resolve("x").toString(), "--mcp-command", "\"\"");
        assertEquals(1, badName.code());
        assertTrue(badName.err().contains("--mcp-command"));
    }

    private Path writeScript(String name, String content) throws IOException {
        Path script = tempDir.resolve(name);
        Files.writeString(script, content, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        return script;
    }
}
