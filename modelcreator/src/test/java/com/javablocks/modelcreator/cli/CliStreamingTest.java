package com.javablocks.modelcreator.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;

class CliStreamingTest {
    @TempDir
    Path tempDir;

    private record Result(int code, String out, String err) {
    }

    private static Result run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        CliProcessor processor = new CliProcessor(new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
        int code = processor.run(args);
        return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void generateAliasStreamsAiTextToolCallsStepsAndQualityToLog() throws Exception {
        Path workspace = tempDir.resolve("stream-ws");
        Files.createDirectories(workspace.resolve("models"));
        ModelRecipe draft = new ModelRecipe("Hero Bot", "draft", java.util.Map.of(), java.util.List.of(
                Part.of("block", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f)));
        ModelRecipe refined = StarterRecipes.starter("Hero Bot");
        Path target = workspace.resolve("models/hero-bot.model.json");
        Path marker = tempDir.resolve("cli-marker");
        String scriptText = """
                #!/bin/sh
                if [ ! -f '__MARKER__' ]; then
                  touch '__MARKER__'
                  cat > '__TARGET__' <<'RECIPE_EOF'
                __DRAFT__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_cli_stream"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Drafting "}}'
                  echo '{"type":"text","part":{"id":"p1","text":"Drafting the hero robot."}}'
                  echo '{"type":"tool_use","part":{"id":"t1","tool":"write","state":{"status":"completed","title":"write","input":{"path":"__TARGET__"}}}}'
                  echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":10,"output":5}},"cost":0.01}'
                else
                  cat > '__TARGET__' <<'RECIPE_EOF'
                __REFINED__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_cli_stream"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Refined the model with extra trim."}}'
                  echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":20,"output":8,"reasoning":3}},"cost":0.02}'
                fi
                """.replace("__MARKER__", marker.toString())
                .replace("__TARGET__", target.toString())
                .replace("__DRAFT__", ModelRecipeJson.writePretty(draft))
                .replace("__REFINED__", ModelRecipeJson.writePretty(refined));
        Path script = writeScript("cli-stream-opencode.sh", scriptText);

        Result result = run("generate", "build a detailed hero robot", "--workspace", workspace.toString(),
                "--name", "Hero Bot", "--bin", script.toString(), "--timeout", "20", "--export");
        assertEquals(0, result.code(), result.err());
        String out = result.out();
        assertTrue(out.contains("[preparing"), out);
        assertTrue(out.contains("[drafting"), out);
        assertTrue(out.contains("[ai] step started (session ses_cli_stream)"), out);
        assertTrue(out.contains("[ai] Drafting the hero robot."), "streamed text deltas join into one line: " + out);
        assertTrue(out.contains("[tool] write [completed] - write - " + target), out);
        assertTrue(out.contains("[step] finished (stop) | tokens in=10 out=5 reasoning=0 | cost=$0.0100"), out);
        assertTrue(out.contains("[refining"), out);
        assertTrue(out.contains("[ai] Refined the model with extra trim."), out);
        assertTrue(out.contains("[step] finished (stop) | tokens in=20 out=8 reasoning=3 | cost=$0.0200"), out);
        assertTrue(out.contains("[model] Quality draft: Quality score:"), out);
        assertTrue(out.contains("[model] Quality final: Quality score:"), out);
        assertTrue(out.contains("[model] Recipe saved:"), out);
        assertTrue(out.contains("Created model: Hero Bot (hero-bot)"), out);
        assertTrue(out.contains("Final quality:"), out);
        assertTrue(out.contains("Exported JavaBlocks bundle"), out);
        assertTrue(Files.isRegularFile(target));
        assertTrue(Files.isRegularFile(workspace.resolve("exports/hero-bot/hero-bot.jbmodel.json")));
        assertTrue(result.err().isEmpty(), "non-JSON mode should keep errors empty: " + result.err());
    }

    @Test
    void jsonModeKeepsStdoutMachineReadableWhileStreamingLogGoesToStderr() throws Exception {
        Path workspace = tempDir.resolve("json-ws");
        Files.createDirectories(workspace.resolve("models"));
        ModelRecipe recipe = StarterRecipes.starter("Solo Stream");
        Path target = workspace.resolve("models/solo-stream.model.json");
        String scriptText = """
                #!/bin/sh
                cat > '__TARGET__' <<'RECIPE_EOF'
                __RECIPE__
                RECIPE_EOF
                echo '{"type":"step_start","sessionID":"ses_json"}'
                echo '{"type":"text","part":{"id":"p1","text":"Solo streaming answer."}}'
                echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":7,"output":4}},"cost":0.005}'
                """.replace("__TARGET__", target.toString())
                .replace("__RECIPE__", ModelRecipeJson.writePretty(recipe));
        Path script = writeScript("json-stream-opencode.sh", scriptText);
        Result result = run("ai", "a solo stream model", "--workspace", workspace.toString(),
                "--name", "Solo Stream", "--bin", script.toString(), "--single-pass", "--json", "--export");
        assertEquals(0, result.code(), result.err());
        JsonValue json = new JsonReader().parse(result.out());
        assertTrue(json.getBoolean("success"));
        assertEquals("solo-stream", json.getString("slug"));
        assertTrue(json.has("export"));
        assertTrue(result.err().contains("[drafting"), result.err());
        assertTrue(result.err().contains("[ai] Solo streaming answer."), result.err());
        assertTrue(result.err().contains("[step] finished (stop) | tokens in=7 out=4 reasoning=0 | cost=$0.0050"), result.err());
        assertFalse(result.out().contains("[drafting"), "stdout must stay pure JSON");
    }

    private Path writeScript(String name, String content) throws Exception {
        Path script = tempDir.resolve(name);
        Files.writeString(script, content, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        return script;
    }
}
