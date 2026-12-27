package com.javablocks.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.StarterRecipes;

class ModelCliTest {
    @TempDir
    Path tempDir;

    private record Result(int code, String out, String err) {
    }

    private static Result run(String... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        CliProcessor processor = new CliProcessor(new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8), options -> null);
        int code = processor.run(args);
        return new Result(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    @Test
    void jbModelDelegatesStreamingGenerateListBuildAndExport() throws Exception {
        Result help = run("help");
        assertEquals(0, help.code());
        assertTrue(help.out().contains("jb model ai|generate"));
        assertTrue(help.out().contains("streams live AI text"));

        Result schema = run("model", "schema");
        assertEquals(0, schema.code(), schema.err());
        assertTrue(schema.out().contains("AAA QUALITY BAR"));
        assertTrue(schema.out().contains("- lathe:"));

        Path workspace = tempDir.resolve("ws");
        Files.createDirectories(workspace.resolve("models"));
        ModelRecipe recipe = StarterRecipes.starter("Tiny Orb");
        Path target = workspace.resolve("models/tiny-orb.model.json");
        String scriptText = """
                #!/bin/sh
                cat > '__TARGET__' <<'RECIPE_EOF'
                __RECIPE__
                RECIPE_EOF
                echo '{"type":"step_start","sessionID":"ses_tools"}'
                echo '{"type":"text","part":{"id":"p1","text":"Drafting the tiny orb."}}'
                echo '{"type":"tool_use","part":{"id":"t1","tool":"write","state":{"status":"completed","title":"write","input":{"path":"__TARGET__"}}}}'
                echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":12,"output":6}},"cost":0.004}'
                """.replace("__TARGET__", target.toString())
                .replace("__RECIPE__", ModelRecipeJson.writePretty(recipe));
        Path script = tempDir.resolve("tools-opencode.sh");
        Files.writeString(script, scriptText, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));

        Result generated = run("model", "generate", "a tiny gold orb", "--workspace", workspace.toString(),
                "--name", "Tiny Orb", "--bin", script.toString(), "--single-pass", "--export");
        assertEquals(0, generated.code(), generated.err());
        assertTrue(generated.out().contains("[drafting"), generated.out());
        assertTrue(generated.out().contains("[ai] Drafting the tiny orb."), generated.out());
        assertTrue(generated.out().contains("[tool] write [completed] - write - " + target), generated.out());
        assertTrue(generated.out().contains("[step] finished (stop) | tokens in=12 out=6 reasoning=0 | cost=$0.0040"), generated.out());
        assertTrue(generated.out().contains("[model] Quality final: Quality score:"), generated.out());
        assertTrue(generated.out().contains("Created model: Tiny Orb (tiny-orb)"), generated.out());
        assertTrue(generated.out().contains("Exported JavaBlocks bundle"), generated.out());
        assertTrue(Files.isRegularFile(workspace.resolve("exports/tiny-orb/tiny-orb.jbmodel.json")));
        assertTrue(Files.isRegularFile(workspace.resolve("exports/tiny-orb/tiny-orb.jbs")));

        Result listed = run("model", "list", "--workspace", workspace.toString());
        assertEquals(0, listed.code(), listed.err());
        assertTrue(listed.out().contains("tiny-orb"));
        assertTrue(listed.out().contains("Tiny Orb"));

        Result built = run("model", "build", "tiny-orb", "--workspace", workspace.toString());
        assertEquals(0, built.code(), built.err());
        assertTrue(built.out().contains("Quality score:"));
        assertTrue(built.out().contains("Geometry:"));

        Result exported = run("model", "export", "tiny-orb", "--workspace", workspace.toString());
        assertEquals(0, exported.code(), exported.err());
        assertTrue(exported.out().contains("Exported JavaBlocks bundle"));

        Result unknown = run("model", "frobnicate");
        assertEquals(1, unknown.code());
        assertTrue(unknown.err().contains("Unknown command"));
    }
}
