package com.javablocks.modelcreator.opencode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.JsonWriter;
import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.RecipeSchema;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;

class OpenCodeIntegrationTest {
    @TempDir
    Path tempDir;

    @Test
    void buildCommandArgsSessionContinuationAndOptions() {
        OpenCodeOptions options = OpenCodeOptions.defaults(tempDir)
                .executable("opencode")
                .model("opencode-go/glm-5.3")
                .agent("build")
                .title("model-creator-test")
                .timeoutSeconds(45);
        OpenCodeCliClient client = new OpenCodeCliClient(options);
        List<String> first = client.buildCommand("hello");
        assertEquals(List.of("opencode", "run", "--format", "json", "--thinking", "--model", "opencode-go/glm-5.3",
                "--agent", "build", "--title", "model-creator-test", "--auto", "hello"), first);

        OpenCodeResult parsed = client.parseOutput("""
                {"type":"step_start","sessionID":"ses_abc","part":{"type":"step-start"}}
                {"type":"text","part":{"id":"p1","text":"Hel"}}
                {"type":"text","part":{"id":"p1","text":"Hello"}}
                {"type":"text","part":{"id":"p2","text":" world"}}
                {"type":"step_finish","cost":0.0125,"part":{"cost":0.0005}}
                """, 0, 12);
        assertTrue(parsed.success());
        assertEquals("Hello world", parsed.text());
        assertEquals("ses_abc", parsed.sessionId());
        assertEquals("ses_abc", client.sessionId());
        assertEquals(0.0125, parsed.costUsd(), 1e-9);
        assertTrue(client.buildCommand("again").contains("--session"));
        assertTrue(client.buildCommand("again").contains("ses_abc"));
        client.resetSession();
        assertFalse(client.buildCommand("again").contains("--session"));

        OpenCodeOptions noAuto = OpenCodeOptions.defaults(tempDir).autoApprove(false).model("  ").agent(null).title("");
        assertEquals(List.of("opencode", "run", "--format", "json", "--thinking", "prompt"),
                new OpenCodeCliClient(noAuto).buildCommand("prompt"));
        assertThrows(IllegalArgumentException.class, () -> OpenCodeOptions.defaults(tempDir).timeoutSeconds(0));
        assertThrows(IllegalArgumentException.class, () -> OpenCodeOptions.defaults(tempDir).executable(" "));
        assertThrows(IllegalArgumentException.class, () -> client.ask(" "));
    }

    @Test
    void parseOutputHandlesPlainOutputErrorsAndNonZeroExit() {
        OpenCodeCliClient client = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir));
        OpenCodeResult plain = client.parseOutput("just plain text\n", 0, 5);
        assertTrue(plain.success());
        assertEquals("just plain text", plain.text());
        OpenCodeResult plainFail = client.parseOutput("boom", 3, 5);
        assertFalse(plainFail.success());
        assertEquals("boom", plainFail.error());
        OpenCodeResult errorEvent = client.parseOutput("""
                {"type":"step_start","sessionID":"ses_e"}
                {"type":"error","error":{"data":{"message":"rate limited"}}}
                """, 0, 5);
        assertFalse(errorEvent.success());
        assertEquals("rate limited", errorEvent.error());
        OpenCodeResult nonZero = client.parseOutput("""
                {"type":"text","part":{"id":"p","text":"partial"}}
                """, 2, 5);
        assertFalse(nonZero.success());
        assertTrue(nonZero.error().contains("exited with code 2"));
        OpenCodeResult garbageLines = client.parseOutput("""
                log line before
                {"type":"text","part":{"id":"p","text":"ok"}}
                not json {"broken
                """, 0, 5);
        assertTrue(garbageLines.success());
        assertEquals("ok", garbageLines.text());
    }

    @Test
    void missingBinaryTimeoutAndFailureAreStructured() throws Exception {
        OpenCodeCliClient missing = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(tempDir.resolve("does-not-exist").toString()));
        assertFalse(missing.isAvailable());
        OpenCodeResult missingResult = missing.ask("hello");
        assertFalse(missingResult.success());
        assertTrue(missingResult.error().contains("Unable to start OpenCode"));
        assertEquals(-1, missingResult.exitCode());

        Path sleeper = writeScript("sleeper.sh", "#!/bin/sh\nsleep 5\n");
        OpenCodeCliClient slow = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(sleeper.toString()).timeoutSeconds(1));
        OpenCodeResult timeout = slow.ask("hello");
        assertFalse(timeout.success());
        assertTrue(timeout.error().contains("timed out"));

        Path failing = writeScript("failing.sh", "#!/bin/sh\necho '{\"type\":\"error\",\"error\":{\"message\":\"not logged in\"}}'\nexit 1\n");
        OpenCodeCliClient failureClient = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(failing.toString()));
        OpenCodeResult failure = failureClient.ask("hello");
        assertFalse(failure.success());
        assertTrue(failure.error().contains("not logged in") || failure.error().contains("exited with code 1"));
    }

    @Test
    void promptsEmbedSchemaAaaMandateExistingRecipeAndReport() {
        String existing = ModelRecipeJson.writeCompact(StarterRecipes.starter("Existing"));
        String draft = RecipePrompts.draftPrompt("a crystal sword", existing, "/tmp/ws/models/sword.model.json");
        assertTrue(draft.contains("AAA QUALITY MANDATE"));
        assertTrue(draft.contains("/tmp/ws/models/sword.model.json"));
        assertTrue(draft.contains("a crystal sword"));
        assertTrue(draft.contains(existing));
        assertTrue(draft.contains("- extrude:"));
        assertTrue(draft.contains("modelcreator-recipe"));
        String refine = RecipePrompts.refinePrompt("a crystal sword", existing, "Quality score: 42/100\n- add more parts", "/tmp/ws/models/sword.model.json");
        assertTrue(refine.contains("AAA art director"));
        assertTrue(refine.contains("Quality score: 42/100"));
        assertTrue(refine.contains("- add more parts"));
        assertTrue(refine.contains(existing));
        assertTrue(refine.contains("/tmp/ws/models/sword.model.json"));
        assertTrue(RecipeSchema.documentation().contains("AAA QUALITY BAR"));
    }

    @Test
    void recipeExtractorFindsFencedProseAndWrappedRecipes() {
        ModelRecipe recipe = StarterRecipes.starter("Extracted");
        String json = ModelRecipeJson.writePretty(recipe);
        assertEquals(json, RecipeExtractor.extractRecipeJson("Here is your model:\n```json\n" + json + "\n```\nEnjoy!"));
        assertEquals(json, RecipeExtractor.extractRecipeJson("prefix {\"note\":\"a } brace in string\"} then " + json + " suffix"));
        assertNull(RecipeExtractor.extractRecipeJson("no json here"));
        assertNull(RecipeExtractor.extractRecipeJson("{\"not\":\"recipe\"}"));
        String wrapped = "{\"message\":\"done\",\"recipe\":" + ModelRecipeJson.writeCompact(recipe) + "}";
        String unwrapped = RecipeExtractor.extractRecipeJson(wrapped);
        assertNotNull(unwrapped);
        assertEquals("Extracted", ModelRecipeJson.parse(unwrapped).name());
        assertNull(RecipeExtractor.extractRecipeJson("{\"unterminated\": "));
    }

    @Test
    void generatorRunsDraftAndRefinePassesThroughFakeCli() throws Exception {
        ModelRecipe draft = new ModelRecipe("Orbital Beacon", "draft", Map.of(), List.of(
                Part.of("core", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f)));
        ModelRecipe refined = StarterRecipes.showcase("Orbital Beacon");
        Path recipeFile = tempDir.resolve("models/orbital-beacon.model.json");
        Path argsLog = tempDir.resolve("args.log");
        Path marker = tempDir.resolve("called.marker");
        String scriptText = """
                #!/bin/sh
                printf '%s\\n' "$@" >> '__ARGS__'
                if [ ! -f '__MARKER__' ]; then
                  touch '__MARKER__'
                  cat > '__RECIPE__' <<'RECIPE_EOF'
                __DRAFT__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_fake_1"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Draft written."}}'
                  echo '{"type":"step_finish","cost":0.01}'
                else
                  cat > '__RECIPE__' <<'RECIPE_EOF'
                __REFINED__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_fake_1"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Refined written."}}'
                  echo '{"type":"step_finish","cost":0.02}'
                fi
                """.replace("__ARGS__", argsLog.toString())
                .replace("__MARKER__", marker.toString())
                .replace("__RECIPE__", recipeFile.toString())
                .replace("__DRAFT__", ModelRecipeJson.writePretty(draft))
                .replace("__REFINED__", ModelRecipeJson.writePretty(refined));
        Path script = writeScript("fake-opencode.sh", scriptText);
        OpenCodeOptions options = OpenCodeOptions.defaults(tempDir).executable(script.toString())
                .model("opencode-go/glm-5.3").agent("build").title("ai-model-test").timeoutSeconds(15);
        OpenCodeCliClient client = new OpenCodeCliClient(options);
        ModelAiGenerator generator = new ModelAiGenerator(client, tempDir);
        ModelGenerationResult result = generator.generate(recipeFile, "a sleek orbital beacon with a glowing core", true);
        assertTrue(result.success(), result.error());
        assertNull(result.error());
        assertTrue(result.refined());
        assertEquals(refined.parts().size(), result.recipe().parts().size());
        assertEquals("ses_fake_1", result.draftResult().sessionId());
        assertNotNull(result.refineResult());
        assertTrue(result.refineResult().success());
        assertTrue(result.finalQuality().score() > result.draftQuality().score());
        assertTrue(result.finalQuality().score() >= 75);
        assertFalse(result.finalQuality().warnings().isEmpty() && result.draftQuality().warnings().isEmpty());
        assertTrue(Files.exists(recipeFile));
        assertEquals(ModelRecipeJson.writeCompact(refined), ModelRecipeJson.writeCompact(ModelRecipeJson.parse(Files.readString(recipeFile))));

        String args = Files.readString(argsLog);
        assertTrue(args.contains("opencode-go/glm-5.3"));
        assertTrue(args.contains("--auto"));
        assertTrue(args.contains("--session"));
        assertTrue(args.contains("ses_fake_1"));
        assertTrue(args.contains("a sleek orbital beacon with a glowing core"));
        assertTrue(args.contains("AAA art director"));
        assertTrue(args.contains("AUTOMATED QUALITY REPORT"));
    }

    @Test
    void generatorSinglePassCanRecoverRecipeFromFencedReplyAndPreservesExistingOnFailure() throws Exception {
        ModelRecipe recipe = StarterRecipes.starter("Reply Model");
        com.badlogic.gdx.utils.JsonValue event = new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.object);
        event.addChild("type", new com.badlogic.gdx.utils.JsonValue("text"));
        com.badlogic.gdx.utils.JsonValue part = new com.badlogic.gdx.utils.JsonValue(com.badlogic.gdx.utils.JsonValue.ValueType.object);
        part.addChild("id", new com.badlogic.gdx.utils.JsonValue("p1"));
        part.addChild("text", new com.badlogic.gdx.utils.JsonValue("Here you go:\n```json\n" + ModelRecipeJson.writePretty(recipe) + "\n```"));
        event.addChild("part", part);
        String eventLine = event.toJson(JsonWriter.OutputType.json);
        Path reply = tempDir.resolve("reply.txt");
        Files.writeString(reply, "{\"type\":\"step_start\",\"sessionID\":\"ses_reply\"}\n" + eventLine + "\n{\"type\":\"step_finish\",\"cost\":0.0}\n");
        Path script = writeScript("reply-opencode.sh", "#!/bin/sh\ncat '" + reply + "'\n");
        OpenCodeCliClient client = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(script.toString()));
        ModelAiGenerator generator = new ModelAiGenerator(client, tempDir);
        Path recipeFile = tempDir.resolve("models/reply-model.model.json");
        ModelGenerationResult result = generator.generate(recipeFile, "make a reply model", false);
        assertTrue(result.success(), result.error());
        assertFalse(result.refined());
        assertNull(result.refineResult());
        assertEquals("ses_reply", result.draftResult().sessionId());
        assertEquals(ModelRecipeJson.writeCompact(recipe), ModelRecipeJson.writeCompact(ModelRecipeJson.parse(Files.readString(recipeFile))));

        // A failing OpenCode run must not overwrite an existing valid recipe file.
        String existing = Files.readString(recipeFile);
        Path failScript = writeScript("fail-opencode.sh", "#!/bin/sh\necho 'no json in this reply'\nexit 0\n");
        ModelAiGenerator failingGenerator = new ModelAiGenerator(
                new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(failScript.toString())), tempDir);
        ModelGenerationResult failing = failingGenerator.generate(recipeFile, "change it", false);
        assertFalse(failing.success());
        assertTrue(failing.error().contains("valid model recipe"));
        assertEquals(existing, Files.readString(recipeFile));

        // Missing binary surfaces the client failure cleanly.
        ModelGenerationResult missing = new ModelAiGenerator(
                new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(tempDir.resolve("missing").toString())), tempDir)
                .generate(recipeFile, "anything", false);
        assertFalse(missing.success());
        assertNotNull(missing.draftResult());
        assertTrue(missing.draftResult().error().contains("Unable to start OpenCode"));
    }

    private Path writeScript(String name, String content) throws IOException {
        Path script = tempDir.resolve(name);
        Files.writeString(script, content, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        return script;
    }
}
