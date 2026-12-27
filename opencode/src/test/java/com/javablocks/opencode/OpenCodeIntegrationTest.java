package com.javablocks.opencode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpenCodeIntegrationTest {
    private static Path script(Path dir, String name, String body) throws Exception {
        Path file = dir.resolve(name);
        Files.writeString(file, "#!/bin/sh\n" + body, StandardCharsets.UTF_8);
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rwxr-xr-x"));
        return file;
    }

    @Test
    void cliClientParsesJsonEventsExtractsTextAndContinuesSession(@TempDir Path tempDir) throws Exception {
        Path argsFile = tempDir.resolve("args.txt");
        Path executable = script(tempDir, "fake-opencode",
                "printf '%s\\n' \"$@\" > \"" + argsFile + "\"\n"
                        + "printf '%s\\n' '{\"type\":\"step_start\",\"timestamp\":1,\"sessionID\":\"ses_stub123\",\"part\":{\"id\":\"p1\",\"type\":\"step-start\"}}'\n"
                        + "printf '%s\\n' '{\"type\":\"text\",\"timestamp\":2,\"sessionID\":\"ses_stub123\",\"part\":{\"id\":\"prt_1\",\"type\":\"text\",\"text\":\"Stub answer: \"}}'\n"
                        + "printf '%s\\n' '{\"type\":\"text\",\"timestamp\":3,\"sessionID\":\"ses_stub123\",\"part\":{\"id\":\"prt_2\",\"type\":\"text\",\"text\":\"build a tower\"}}'\n"
                        + "printf '%s\\n' '{\"type\":\"step_finish\",\"timestamp\":4,\"sessionID\":\"ses_stub123\",\"cost\":0.0125,\"part\":{\"type\":\"step-finish\",\"reason\":\"stop\"}}'\n");
        OpenCodeOptions options = OpenCodeOptions.defaults(tempDir)
                .executable(executable.toString())
                .model("opencode-go/glm-5")
                .agent("build")
                .autoApprove(true)
                .timeoutSeconds(10);
        OpenCodeCliClient client = new OpenCodeCliClient(options);
        assertTrue(client.isAvailable());
        assertNull(client.sessionId());

        OpenCodeResult first = client.ask("build a tower");
        assertTrue(first.success(), first.error());
        assertEquals("Stub answer: build a tower", first.text());
        assertEquals("ses_stub123", first.sessionId());
        assertEquals("ses_stub123", client.sessionId());
        assertEquals(0, first.exitCode());
        assertEquals(0.0125, first.costUsd(), 1.0e-9);
        assertTrue(first.durationMillis() >= 0);
        assertTrue(first.rawOutput().contains("step_finish"));
        List<String> args = Files.readAllLines(argsFile);
        assertEquals("run", args.get(0));
        assertEquals("--format", args.get(1));
        assertEquals("json", args.get(2));
        assertFalse(args.contains("--session"), "first call starts a fresh OpenCode session");
        assertEquals("--model", args.get(3));
        assertEquals("opencode-go/glm-5", args.get(4));
        assertEquals("--agent", args.get(5));
        assertEquals("build", args.get(6));
        assertEquals("--auto", args.get(7));
        assertEquals("build a tower", args.get(args.size() - 1));

        // Follow-up reuses the session id returned by the first run.
        OpenCodeResult second = client.ask("add a door");
        assertTrue(second.success());
        assertTrue(second.rawOutput().contains("step_finish"));
        args = Files.readAllLines(argsFile);
        assertTrue(args.contains("--session"));
        assertEquals("ses_stub123", args.get(args.indexOf("--session") + 1));
        assertEquals("add a door", args.get(args.size() - 1));
        client.resetSession();
        assertNull(client.sessionId());
        assertFalse(client.buildCommand("next").contains("--session"));

        // autoApprove(false) omits --auto.
        OpenCodeCliClient manual = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(executable.toString()).autoApprove(false));
        manual.ask("manual run");
        assertFalse(Files.readAllLines(argsFile).contains("--auto"));
    }

    @Test
    void cliClientHandlesErrorsPlainOutputTimeoutsAndMissingBinary(@TempDir Path tempDir) throws Exception {
        Path failing = script(tempDir, "failing-opencode",
                "printf '%s\\n' '{\"type\":\"error\",\"sessionID\":\"ses_err\",\"error\":{\"name\":\"ProviderError\",\"data\":{\"message\":\"quota exhausted\"}}}'\nexit 2\n");
        OpenCodeCliClient failingClient = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(failing.toString()));
        OpenCodeResult failed = failingClient.ask("hello");
        assertFalse(failed.success());
        assertEquals("quota exhausted", failed.error());
        assertEquals("ses_err", failed.sessionId());
        assertEquals(2, failed.exitCode());

        Path plain = script(tempDir, "plain-opencode", "echo 'plain reply from wrapper'\n");
        OpenCodeResult plainResult = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(plain.toString())).ask("hi");
        assertTrue(plainResult.success());
        assertEquals("plain reply from wrapper", plainResult.text());
        assertEquals("plain reply from wrapper", plainResult.rawOutput().trim());

        Path slow = script(tempDir, "slow-opencode", "sleep 8\n");
        OpenCodeCliClient slowClient = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(slow.toString()).timeoutSeconds(1));
        long start = System.nanoTime();
        OpenCodeResult timedOut = slowClient.ask("hi");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
        assertFalse(timedOut.success());
        assertTrue(timedOut.error().contains("timed out"), timedOut.error());
        assertTrue(elapsedMs < 5000, "timeout should abort the process promptly, elapsed=" + elapsedMs);

        OpenCodeCliClient missing = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir).executable(tempDir.resolve("does-not-exist").toString()));
        assertFalse(missing.isAvailable());
        OpenCodeResult missingResult = missing.ask("hi");
        assertFalse(missingResult.success());
        assertTrue(missingResult.error().contains("Unable to start OpenCode"), missingResult.error());
        assertNotNull(OpenCodeCliClient.resolveExecutable("sh"));
        assertNull(OpenCodeCliClient.resolveExecutable("definitely-not-a-real-binary-xyz"));
        assertNull(OpenCodeCliClient.resolveExecutable(""));
    }

    @Test
    void parserHandlesUpdatedPartsErrorWithTextAndMalformedLines(@TempDir Path tempDir) {
        OpenCodeCliClient client = new OpenCodeCliClient(OpenCodeOptions.defaults(tempDir));
        String raw = "not json noise\n"
                + "{\"type\":\"step_start\",\"sessionID\":\"ses_1\"}\n"
                + "{\"type\":\"text\",\"part\":{\"id\":\"p1\",\"text\":\"Hel\"}}\n"
                + "{\"type\":\"text\",\"part\":{\"id\":\"p1\",\"text\":\"Hello\"}}\n"
                + "{\"type\":\"step_finish\",\"cost\":0.25}\n"
                + "{broken json\n"
                + "{\"type\":\"step_finish\",\"cost\":0.5}\n";
        OpenCodeResult result = client.parseOutput(raw, 0, 12);
        assertTrue(result.success());
        assertEquals("Hello", result.text(), "same part id replaces streamed partial text");
        assertEquals("ses_1", result.sessionId());
        assertEquals(0.75, result.costUsd(), 1.0e-9);
        assertEquals(12, result.durationMillis());

        OpenCodeResult errorWithText = client.parseOutput(
                "{\"type\":\"text\",\"sessionID\":\"ses_2\",\"part\":{\"id\":\"p1\",\"text\":\"Partial answer\"}}\n"
                        + "{\"type\":\"error\",\"error\":{\"message\":\"rate limited\"}}\n", 0, 5);
        assertFalse(errorWithText.success());
        assertEquals("Partial answer", errorWithText.text());
        assertEquals("rate limited", errorWithText.error());
        assertEquals("ses_2", errorWithText.sessionId());

        OpenCodeResult exitFailure = client.parseOutput("{\"type\":\"step_start\",\"sessionID\":\"ses_3\"}\n", 3, 5);
        assertFalse(exitFailure.success());
        assertTrue(exitFailure.error().contains("exited with code 3"));
        OpenCodeResult plainFailure = client.parseOutput("boom", 1, 5);
        assertFalse(plainFailure.success());
        assertEquals("boom", plainFailure.error());
        assertFalse(OpenCodeResult.failure(null, null, -1, 1).success());
    }

    @Test
    void optionsPromptBuilderAndWorkspaceScaffold(@TempDir Path tempDir) throws Exception {
        OpenCodeOptions defaults = OpenCodeOptions.defaults(tempDir);
        assertEquals("opencode", defaults.executable());
        assertTrue(defaults.workingDirectory().isAbsolute());
        assertTrue(defaults.autoApprove());
        assertEquals(180, defaults.timeoutSeconds());
        defaults.executable("opencode-go").model(" ").agent("").autoApprove(false).timeoutSeconds(30);
        assertEquals("opencode-go", defaults.executable());
        assertNull(defaults.model());
        assertNull(defaults.agent());
        assertFalse(defaults.autoApprove());
        assertEquals(30, defaults.timeoutSeconds());
        assertThrows(IllegalArgumentException.class, () -> defaults.executable(""));
        assertThrows(IllegalArgumentException.class, () -> defaults.timeoutSeconds(0));
        assertThrows(IllegalArgumentException.class, () -> defaults.workingDirectory(null));

        String prompt = OpenCodePromptBuilder.gameBuildPrompt("Castle Game", "{\"name\":\"Castle\"}", "Add a golden bridge");
        assertTrue(prompt.contains("Castle Game"));
        assertTrue(prompt.contains("\"name\":\"Castle\""));
        assertTrue(prompt.contains("Add a golden bridge"));
        assertTrue(prompt.contains("host(\"spawn_mesh\""));
        assertTrue(prompt.contains("JB Script"));
        assertFalse(prompt.contains("Untitled") && prompt.contains("Project: Untitled"));
        String longScene = "x".repeat(10_000);
        String truncated = OpenCodePromptBuilder.gameBuildPrompt(null, longScene, "Fix");
        assertTrue(truncated.contains("truncated"));
        assertTrue(truncated.contains("Project: Untitled"));
        assertTrue(OpenCodePromptBuilder.explainErrorPrompt("NullPointerException", "Fix the jump").contains("NullPointerException"));

        // Existing files are preserved unless overwrite is requested.
        Files.writeString(tempDir.resolve("AGENTS.md"), "my custom instructions");
        List<Path> written = OpenCodeWorkspace.scaffold(tempDir, false);
        assertEquals(3, written.size());
        assertEquals("my custom instructions", Files.readString(tempDir.resolve("AGENTS.md")));
        assertEquals(OpenCodeWorkspace.CONFIG, Files.readString(tempDir.resolve("opencode.json")));
        assertTrue(Files.readString(tempDir.resolve("opencode.json")).contains("\"$schema\": \"https://opencode.ai/config.json\""));
        assertTrue(Files.readString(tempDir.resolve("opencode.json")).contains("\"instructions\": [\"AGENTS.md\"]"));
        Path skill = tempDir.resolve(".opencode/skills/javablocks/SKILL.md");
        String skillText = Files.readString(skill);
        assertTrue(skillText.startsWith("---\nname: javablocks\ndescription:"));
        assertTrue(skillText.contains("SceneScriptHost"));
        assertTrue(skillText.contains("host(\"spawn_mesh\""));

        OpenCodeWorkspace.scaffold(tempDir, true);
        assertEquals(OpenCodeWorkspace.AGENTS, Files.readString(tempDir.resolve("AGENTS.md")));
        assertThrows(IllegalArgumentException.class, () -> OpenCodeWorkspace.scaffold(null, true));
    }
}
