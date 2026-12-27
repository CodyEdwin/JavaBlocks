package com.javablocks.modelcreator.opencode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javablocks.modelcreator.format.ModelRecipe;
import com.javablocks.modelcreator.format.ModelRecipeJson;
import com.javablocks.modelcreator.format.Part;
import com.javablocks.modelcreator.format.Shape;
import com.javablocks.modelcreator.format.StarterRecipes;
import com.javablocks.modelcreator.mesh.QualityReport;
import com.javablocks.modelcreator.workspace.ModelGenerationService;
import com.javablocks.modelcreator.workspace.ModelWorkspace;

class OpenCodeStreamingTest {
    @TempDir
    Path tempDir;

    @Test
    void streamParserEmitsTextDeltasReplacementsToolsStepsRetriesErrorsAndRawLines() {
        OpenCodeCliClient.OpenCodeStreamParser parser = new OpenCodeCliClient.OpenCodeStreamParser();
        String raw = """
                non json boot log
                {"type":"step_start","sessionID":"ses_stream","part":{"type":"step-start"}}
                {"type":"text","part":{"id":"p1","text":"Hel"}}
                {"type":"text","part":{"id":"p1","text":"Hello"}}
                {"type":"text","part":{"id":"p1","text":"Hello"}}
                {"type":"text","part":{"id":"p1","text":"Hi"}}
                {"type":"text","part":{"id":"p2","text":" world"}}
                {"type":"reasoning","part":{"id":"r1","text":"Thinking"}}
                {"type":"reasoning","part":{"id":"r1","text":"Thinking harder"}}
                {"type":"tool_use","part":{"id":"t1","tool":"read","state":{"status":"completed","title":"read","input":{"path":"/tmp/probe.txt"},"output":"file body"}}}
                {"type":"step_finish","part":{"reason":"tool-calls","tokens":{"input":100,"output":20,"reasoning":30}},"cost":0.01}
                {"type":"retry","error":{"message":"WebSocket closed with code 1006"}}
                {"type":"error","error":{"data":{"message":"rate limited"}}}
                """;
        List<AiStreamEvent> events = new ArrayList<>();
        for (String line : raw.split("\n")) {
            events.addAll(parser.acceptLine(line));
        }
        assertEquals(List.of(
                AiStreamEvent.Type.RAW,
                AiStreamEvent.Type.STEP_START,
                AiStreamEvent.Type.TEXT,
                AiStreamEvent.Type.TEXT_DELTA,
                AiStreamEvent.Type.TEXT,
                AiStreamEvent.Type.TEXT,
                AiStreamEvent.Type.REASONING,
                AiStreamEvent.Type.REASONING_DELTA,
                AiStreamEvent.Type.TOOL,
                AiStreamEvent.Type.STEP_FINISH,
                AiStreamEvent.Type.RETRY,
                AiStreamEvent.Type.ERROR), events.stream().map(AiStreamEvent::type).toList());

        // Raw boot log preserved, session id attached from step_start onward.
        assertEquals("non json boot log", events.get(0).detail());
        assertEquals("ses_stream", events.get(1).sessionId());

        // Text part p1: new part, appended delta, duplicate ignored, replacement snapshot.
        AiStreamEvent firstText = events.get(2);
        assertEquals("p1", firstText.partId());
        assertEquals("Hel", firstText.text());
        assertEquals("Hel", firstText.delta());
        assertFalse(firstText.isAppend());
        AiStreamEvent delta = events.get(3);
        assertEquals("p1", delta.partId());
        assertEquals("Hello", delta.text());
        assertEquals("lo", delta.delta());
        assertTrue(delta.isAppend());
        AiStreamEvent replacement = events.get(4);
        assertEquals("p1", replacement.partId());
        assertEquals("Hi", replacement.text());
        assertEquals("Hi", replacement.delta());
        assertFalse(replacement.isAppend());
        assertEquals("p2", events.get(5).partId());
        assertEquals(" world", events.get(5).text());

        // Reasoning streams separately from assistant text.
        assertEquals("Thinking", events.get(6).text());
        assertEquals(" harder", events.get(7).delta());
        assertTrue(events.get(7).isAppend());

        // Tool call summary.
        AiStreamEvent tool = events.get(8);
        assertEquals("read", tool.toolName());
        assertEquals("completed", tool.status());
        assertTrue(tool.detail().contains("read - /tmp/probe.txt"), tool.detail());

        // Step metadata: tokens, reason and accumulated cost.
        AiStreamEvent step = events.get(9);
        assertEquals("tool-calls", step.status());
        assertEquals(100, step.inputTokens());
        assertEquals(20, step.outputTokens());
        assertEquals(30, step.reasoningTokens());
        assertEquals(0.01, step.costUsd(), 1e-9);

        assertEquals("WebSocket closed with code 1006", events.get(10).detail());
        assertEquals("rate limited", events.get(11).detail());
        assertTrue(parser.hasErrorEvent());

        OpenCodeResult result = parser.result(0, 123, raw);
        assertFalse(result.success());
        assertEquals("rate limited", result.error());
        assertEquals("ses_stream", result.sessionId());
        assertEquals("Hi world", result.text(), "reasoning is excluded and replacements win");
        assertEquals(0.01, result.costUsd(), 1e-9);
    }

    @Test
    void streamingAskDeliversEventsAsTheyArriveBeforeProcessExit() throws Exception {
        Path script = writeScript("stream-opencode.sh", """
                #!/bin/sh
                echo '{"type":"step_start","sessionID":"ses_live"}'
                echo '{"type":"text","part":{"id":"p1","text":"Part one. "}}'
                sleep 0.35
                echo '{"type":"text","part":{"id":"p1","text":"Part one. Part two."}}'
                echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":10,"output":5}},"cost":0.002}'
                echo '{"type":"text","part":{"id":"p1","text":"Part one. Part two."}}'
                """);
        OpenCodeCliClient client = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(script.toString()));
        List<AiStreamEvent> events = Collections.synchronizedList(new ArrayList<>());
        List<Long> times = Collections.synchronizedList(new ArrayList<>());
        long start = System.nanoTime();
        OpenCodeResult result = client.ask("stream please", event -> {
            events.add(event);
            times.add(System.nanoTime());
        });
        long totalMs = (System.nanoTime() - start) / 1_000_000L;
        assertTrue(result.success(), result.error());
        assertEquals("Part one. Part two.", result.text());
        assertEquals("ses_live", result.sessionId());
        assertEquals("ses_live", client.sessionId());
        assertEquals(0.002, result.costUsd(), 1e-9);
        assertEquals(List.of(AiStreamEvent.Type.STEP_START, AiStreamEvent.Type.TEXT,
                AiStreamEvent.Type.TEXT_DELTA, AiStreamEvent.Type.STEP_FINISH),
                events.stream().map(AiStreamEvent::type).toList());
        assertEquals("Part two.", events.get(2).delta());
        long firstTextNs = times.get(1);
        long deltaNs = times.get(2);
        assertTrue((deltaNs - firstTextNs) / 1_000_000L >= 150,
                "delta event should arrive while the process is still running");
        assertTrue(totalMs >= 250, "fake CLI sleeps between streamed chunks");
        assertEquals("stop", events.get(3).status());
        assertEquals(10, events.get(3).inputTokens());
    }

    @Test
    void timeoutEmitsStreamErrorEvent() throws Exception {
        Path script = writeScript("slow-stream.sh", "#!/bin/sh\necho '{\"type\":\"step_start\",\"sessionID\":\"ses_slow\"}'\nsleep 5\n");
        OpenCodeCliClient client = new OpenCodeCliClient(
                OpenCodeOptions.defaults(tempDir).executable(script.toString()).timeoutSeconds(1));
        List<AiStreamEvent> events = Collections.synchronizedList(new ArrayList<>());
        OpenCodeResult result = client.ask("timeout me", events::add);
        assertFalse(result.success());
        assertTrue(result.error().contains("timed out"));
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.ERROR && e.detail().contains("timed out")),
                "timeout should be reported to stream listeners");
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.STEP_START));
    }

    @Test
    void heartbeatEmitsWhileQuietProcessIsStillWorking() throws Exception {
        Path script = writeScript("quiet-stream.sh",
                "#!/bin/sh\necho '{\"type\":\"step_start\",\"sessionID\":\"ses_quiet\"}'\nsleep 1.2\n");
        OpenCodeCliClient client = new OpenCodeCliClient(
                OpenCodeOptions.defaults(tempDir).executable(script.toString()).timeoutSeconds(20))
                .heartbeatIntervalMillis(200);
        List<AiStreamEvent> events = Collections.synchronizedList(new ArrayList<>());
        OpenCodeResult result = client.ask("long quiet run", events::add);
        assertTrue(result.success(), result.error());
        List<AiStreamEvent> beats = events.stream().filter(e -> e.type() == AiStreamEvent.Type.HEARTBEAT).toList();
        assertTrue(beats.size() >= 2, "expected several heartbeats during a quiet run, got " + events);
        AiStreamEvent beat = beats.get(0);
        assertEquals("ses_quiet", beat.sessionId());
        assertTrue(beat.detail().contains("Still waiting for OpenCode"), beat.detail());
        assertTrue(beat.detail().contains("elapsed"), beat.detail());
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.STEP_START));
    }

    @Test
    void cancelTerminatesRunningProcessAndReturnsCancelledResult() throws Exception {
        Path script = writeScript("cancel-stream.sh",
                "#!/bin/sh\necho '{\"type\":\"step_start\",\"sessionID\":\"ses_cancel\"}'\nexec sleep 30\n");
        OpenCodeCliClient client = new OpenCodeCliClient(
                OpenCodeOptions.defaults(tempDir).executable(script.toString()).timeoutSeconds(30))
                .heartbeatIntervalMillis(5000);
        List<AiStreamEvent> events = Collections.synchronizedList(new ArrayList<>());
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.atomic.AtomicReference<OpenCodeResult> resultRef = new java.util.concurrent.atomic.AtomicReference<>();
        Thread worker = new Thread(() -> {
            try {
                resultRef.set(client.ask("cancel me", event -> {
                    events.add(event);
                    if (event.type() == AiStreamEvent.Type.STEP_START) started.countDown();
                }));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, "cancel-test-worker");
        long start = System.nanoTime();
        worker.start();
        assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS), "fake CLI should emit step_start");
        client.cancel();
        worker.join(5000);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertFalse(worker.isAlive(), "ask should return promptly after cancel");
        assertTrue(elapsedMs < 5000, "cancel should not wait for the 30s sleep; took " + elapsedMs + "ms");
        OpenCodeResult result = resultRef.get();
        assertNotNull(result);
        assertFalse(result.success());
        assertTrue(result.error().toLowerCase().contains("cancelled"), result.error());
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.STEP_START));
    }

    @Test
    void generatorAndServiceEmitPhasesQualityAndStreamedAiEventsThenCompleteOnce() throws Exception {
        ModelRecipe draft = new ModelRecipe("Orbital Beacon", "draft", Map.of(), List.of(
                Part.of("core", new Shape.Box(1f, 1f, 1f), "gold").at(0f, 0.5f, 0f)));
        ModelRecipe refined = StarterRecipes.showcase("Orbital Beacon");
        Path marker = tempDir.resolve("called.marker");
        String scriptText = """
                #!/bin/sh
                printf '%s\\n' "$@" >> '__ARGS__'
                PROMPT=""
                for arg in "$@"; do PROMPT="$arg"; done
                TARGET=$(printf '%s' "$PROMPT" | grep -oE '/[^ ]+\\.model\\.json' | head -1)
                if [ ! -f '__MARKER__' ]; then
                  touch '__MARKER__'
                  cat > "$TARGET" <<'RECIPE_EOF'
                __DRAFT__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_live_1"}'
                  echo '{"type":"text","part":{"id":"p1","text":"Drafting "}}'
                  echo '{"type":"text","part":{"id":"p1","text":"Drafting the orbital beacon."}}'
                  echo '{"type":"sample-unknown","ignored":true}'
                  echo '{"type":"tool_use","part":{"id":"t1","tool":"write","state":{"status":"completed","title":"write","input":{"path":"/tmp/model.json"}}}}'
                  echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":111,"output":22,"reasoning":9}},"cost":0.01}'
                else
                  cat > "$TARGET" <<'RECIPE_EOF'
                __REFINED__
                RECIPE_EOF
                  echo '{"type":"step_start","sessionID":"ses_live_1"}'
                  echo '{"type":"text","part":{"id":"p2","text":"Refined the model with more greebles."}}'
                  echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":222,"output":33,"reasoning":7}},"cost":0.02}'
                fi
                """.replace("__ARGS__", tempDir.resolve("args.log").toString())
                .replace("__MARKER__", marker.toString())
                .replace("__DRAFT__", ModelRecipeJson.writePretty(draft))
                .replace("__REFINED__", ModelRecipeJson.writePretty(refined));
        Path script = writeScript("streaming-generator.sh", scriptText);
        OpenCodeOptions options = OpenCodeOptions.defaults(tempDir).executable(script.toString()).timeoutSeconds(20);
        OpenCodeCliClient client = new OpenCodeCliClient(options);
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        ModelGenerationService service = new ModelGenerationService(workspace, client, true);

        List<String> phases = new ArrayList<>();
        List<Float> progress = new ArrayList<>();
        List<AiStreamEvent> aiEvents = Collections.synchronizedList(new ArrayList<>());
        List<String> infos = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<QualityReport> qualities = new ArrayList<>();
        List<Boolean> qualityFinalFlags = new ArrayList<>();
        List<Path> savedRecipes = new ArrayList<>();
        List<ModelGenerationResult> completed = new ArrayList<>();
        ModelGenerationListener listener = new ModelGenerationListener() {
            @Override
            public void onPhase(String phaseId, String label, float value) {
                phases.add(phaseId);
                progress.add(value);
            }

            @Override
            public void onAiEvent(AiStreamEvent event) {
                aiEvents.add(event);
            }

            @Override
            public void onInfo(String message) {
                infos.add(message);
            }

            @Override
            public void onWarning(String message) {
                warnings.add(message);
            }

            @Override
            public void onQuality(QualityReport report, boolean finalPass) {
                qualities.add(report);
                qualityFinalFlags.add(finalPass);
            }

            @Override
            public void onRecipeSaved(Path file) {
                savedRecipes.add(file);
            }

            @Override
            public void onComplete(ModelGenerationResult result) {
                completed.add(result);
            }
        };

        ModelGenerationResult result = service.generate("a sleek orbital beacon with a glowing core", null, true, listener);
        assertTrue(result.success(), result.error());
        assertTrue(result.refined());
        assertEquals(List.of("preparing", "drafting", "validating-draft", "refining", "validating-refine", "finalizing"), phases);
        assertEquals(6, progress.size());
        for (int i = 1; i < progress.size(); i++) assertTrue(progress.get(i) > progress.get(i - 1),
                "phase progress should advance monotonically: " + progress);
        assertEquals(0.92f, progress.get(progress.size() - 1), 1e-6f);

        // Streamed events from both passes are forwarded in order, including text deltas, tool and step metadata.
        assertEquals(List.of(AiStreamEvent.Type.STEP_START, AiStreamEvent.Type.TEXT, AiStreamEvent.Type.TEXT_DELTA,
                AiStreamEvent.Type.TOOL, AiStreamEvent.Type.STEP_FINISH, AiStreamEvent.Type.STEP_START,
                AiStreamEvent.Type.TEXT, AiStreamEvent.Type.STEP_FINISH),
                aiEvents.stream().map(AiStreamEvent::type).toList());
        assertEquals("Drafting the orbital beacon.", aiEvents.get(2).text());
        assertEquals("the orbital beacon.", aiEvents.get(2).delta());
        assertEquals("write", aiEvents.get(3).toolName());
        assertEquals(111, aiEvents.get(4).inputTokens());
        assertEquals(0.01, aiEvents.get(4).costUsd(), 1e-9);
        assertEquals("Refined the model with more greebles.", aiEvents.get(6).text());
        assertEquals(0.02, aiEvents.get(7).costUsd(), 1e-9, "each pass reports its own OpenCode run cost");
        assertEquals(0.03, result.draftResult().costUsd() + result.refineResult().costUsd(), 1e-9,
                "total cost is the sum of both passes");

        // Quality report: draft (non-final) then refined final report.
        assertEquals(2, qualities.size());
        assertEquals(List.of(false, true), qualityFinalFlags);
        assertTrue(qualities.get(1).score() > qualities.get(0).score());

        // Recipe saved twice; auto-name relocated the temporary file to orbital-beacon.model.json.
        assertEquals(2, savedRecipes.size());
        assertEquals(workspace.recipePath("orbital-beacon"), result.recipeFile());
        assertTrue(Files.isRegularFile(result.recipeFile()));
        assertTrue(infos.stream().anyMatch(s -> s.contains("Pass 1/2") && s.contains("OpenCode")));
        assertTrue(infos.stream().anyMatch(s -> s.contains("Pass 2/2")));
        assertTrue(infos.stream().anyMatch(s -> s.contains("Draft recipe saved")));
        assertTrue(infos.stream().anyMatch(s -> s.contains("Refine AI response complete")));
        assertTrue(warnings.isEmpty(), "unexpected warnings: " + warnings);

        // onComplete fires exactly once with the final auto-renamed result.
        assertEquals(1, completed.size());
        assertEquals(result.recipeFile(), completed.get(0).recipeFile());
        assertEquals(result.refined(), completed.get(0).refined());
        assertEquals(result.finalQuality().score(), completed.get(0).finalQuality().score());
    }

    @Test
    void singlePassEmitsFinalQualityOnlyAndFailureCompletesWithStructuredError() throws Exception {
        ModelRecipe recipe = StarterRecipes.starter("Pass Model");
        Path recipeFile = tempDir.resolve("models/pass-model.model.json");
        String scriptText = """
                #!/bin/sh
                cat > '__RECIPE__' <<'RECIPE_EOF'
                __RECIPE_JSON__
                RECIPE_EOF
                echo '{"type":"step_start","sessionID":"ses_single"}'
                echo '{"type":"text","part":{"id":"p1","text":"Single pass done."}}'
                echo '{"type":"step_finish","part":{"reason":"stop","tokens":{"input":5,"output":6}},"cost":0.001}'
                """.replace("__RECIPE__", recipeFile.toString())
                .replace("__RECIPE_JSON__", ModelRecipeJson.writePretty(recipe));
        Path script = writeScript("single-opencode.sh", scriptText);
        Path logScript = writeScript("fail-stream.sh", """
                #!/bin/sh
                echo '{"type":"step_start","sessionID":"ses_fail"}'
                echo '{"type":"text","part":{"id":"p1","text":"Partial thought before failure."}}'
                echo '{"type":"error","error":{"data":{"message":"provider unavailable"}}}'
                exit 3
                """);
        ModelWorkspace workspace = new ModelWorkspace(tempDir);
        List<String> phases = new ArrayList<>();
        List<Boolean> qualityFlags = new ArrayList<>();
        List<ModelGenerationResult> completed = new ArrayList<>();
        List<AiStreamEvent> events = new ArrayList<>();
        ModelGenerationListener listener = new ModelGenerationListener() {
            @Override
            public void onPhase(String phaseId, String label, float progress) {
                phases.add(phaseId);
            }

            @Override
            public void onQuality(QualityReport report, boolean finalPass) {
                qualityFlags.add(finalPass);
            }

            @Override
            public void onAiEvent(AiStreamEvent event) {
                events.add(event);
            }

            @Override
            public void onComplete(ModelGenerationResult result) {
                completed.add(result);
            }
        };
        ModelGenerationService okService = new ModelGenerationService(workspace,
                new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(script.toString())), false);
        ModelGenerationResult ok = okService.generate("make a pass model", "Pass Model", false, listener);
        assertTrue(ok.success(), ok.error());
        assertFalse(ok.refined());
        assertEquals(List.of("preparing", "drafting", "validating-draft", "finalizing"), phases);
        assertEquals(List.of(true), qualityFlags, "single-pass draft is the final quality");
        assertEquals(1, completed.size());
        assertEquals(workspace.recipePath("pass-model"), completed.get(0).recipeFile());
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.TEXT_DELTA || e.text().contains("Single pass")));

        phases.clear();
        qualityFlags.clear();
        completed.clear();
        events.clear();
        ModelGenerationService failService = new ModelGenerationService(workspace,
                new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(logScript.toString())), false);
        ModelGenerationResult failed = failService.generate("make a broken model", "Failed Model", false, listener);
        assertFalse(failed.success());
        assertTrue(failed.error().contains("provider unavailable"));
        assertTrue(phases.contains("failed"), "failure phase emitted: " + phases);
        assertEquals(1, completed.size());
        assertFalse(completed.get(0).success());
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.ERROR && e.detail().contains("provider unavailable")));
        assertTrue(events.stream().anyMatch(e -> e.type() == AiStreamEvent.Type.TEXT && e.text().contains("Partial thought")));
        assertNotNull(failed.draftResult());
    }

    private Path writeScript(String name, String content) throws Exception {
        Path script = tempDir.resolve(name);
        Files.writeString(script, content, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
        return script;
    }
}
