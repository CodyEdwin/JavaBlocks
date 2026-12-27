package com.javablocks.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.javablocks.opencode.OpenCodeClient;
import com.javablocks.opencode.OpenCodeOptions;
import com.javablocks.opencode.OpenCodeResult;

class CliProcessorTest {
    private record Run(int code, String out, String err) {
    }

    private static final class StubAi implements OpenCodeClient {
        final boolean available;
        final OpenCodeResult result;
        OpenCodeOptions options;
        String prompt;
        boolean reset;

        StubAi(boolean available, OpenCodeResult result) {
            this.available = available;
            this.result = result;
        }

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public OpenCodeResult ask(String prompt) {
            this.prompt = prompt;
            return result;
        }

        @Override
        public void resetSession() {
            reset = true;
        }

        @Override
        public String sessionId() {
            return result.sessionId();
        }
    }

    private static Run run(StubAi stub, String... args) {
        ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        ByteArrayOutputStream errBytes = new ByteArrayOutputStream();
        CliProcessor processor = new CliProcessor(new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                new PrintStream(errBytes, true, StandardCharsets.UTF_8), options -> {
            if (stub != null) stub.options = options;
            return stub;
        });
        int code = processor.run(args);
        return new Run(code, outBytes.toString(StandardCharsets.UTF_8), errBytes.toString(StandardCharsets.UTF_8));
    }

    @Test
    void helpVersionUsageAndUnknownCommands() {
        Run help = run(null, "help");
        assertEquals(0, help.code());
        assertTrue(help.out().contains("jb new"));
        assertTrue(help.out().contains("jb ai"));
        assertTrue(help.out().contains("OpenCode Go subscription"));
        assertEquals(0, run(null, "version").code());
        assertTrue(run(null, "version").out().contains("0.1.0"));
        Run empty = run(null);
        assertEquals(2, empty.code());
        assertTrue(empty.err().contains("Usage"));
        Run unknown = run(null, "frobnicate");
        assertEquals(2, unknown.code());
        assertTrue(unknown.err().contains("Unknown command"));
        Run badOption = run(null, "new", "x", "--bogus");
        assertEquals(2, badOption.code());
        assertTrue(badOption.err().contains("Unknown option"));
    }

    @Test
    void newValidateAndForceFlow(@TempDir Path tempDir) throws Exception {
        Path project = tempDir.resolve("Castle Quest");
        Run created = run(null, "new", project.toString(), "--name", "Castle Quest");
        assertEquals(0, created.code(), created.err());
        assertTrue(created.out().contains("Created JavaBlocks project 'Castle Quest'"));
        assertTrue(created.out().contains("OpenCode AI setup"));
        assertTrue(Files.isRegularFile(project.resolve("project.json")));
        assertTrue(Files.isRegularFile(project.resolve("scenes/main.jbs")));
        assertTrue(Files.isRegularFile(project.resolve("scripts/spin.jbs")));
        assertTrue(Files.isRegularFile(project.resolve("README.md")));
        assertTrue(Files.isRegularFile(project.resolve("opencode.json")));
        assertTrue(Files.isRegularFile(project.resolve("AGENTS.md")));
        assertTrue(Files.isRegularFile(project.resolve(".opencode/skills/javablocks/SKILL.md")));
        assertTrue(Files.isDirectory(project.resolve("assets")));
        assertTrue(Files.isDirectory(project.resolve("mods")));
        JsonValue projectJson = new JsonReader().parse(Files.readString(project.resolve("project.json")));
        assertEquals("Castle Quest", projectJson.getString("name"));
        assertEquals("res://scenes/main.jbs", projectJson.getString("mainScene"));
        assertTrue(projectJson.get("platforms").toString().contains("html"));
        JsonValue opencode = new JsonReader().parse(Files.readString(project.resolve("opencode.json")));
        assertEquals("https://opencode.ai/config.json", opencode.getString("$schema"));

        Run valid = run(null, "validate", project.resolve("scenes/main.jbs").toString());
        assertEquals(0, valid.code(), valid.err());
        assertTrue(valid.out().contains("Valid scene"));
        assertTrue(valid.out().contains("nodes"));
        assertTrue(valid.out().contains("mesh nodes"));

        // Existing non-empty directory requires --force.
        Run again = run(null, "new", project.toString());
        assertEquals(1, again.code());
        assertTrue(again.err().contains("not empty"));
        Files.writeString(project.resolve("AGENTS.md"), "custom");
        Run forced = run(null, "new", project.toString(), "--force", "--name", "Castle Quest 2");
        assertEquals(0, forced.code(), forced.err());
        assertEquals("Castle Quest 2", new JsonReader().parse(Files.readString(project.resolve("project.json"))).getString("name"));
        assertTrue(Files.readString(project.resolve("AGENTS.md")).contains("JavaBlocks project"));
        assertTrue(run(null, "new").code() == 2);
        assertTrue(run(null, "new", tempDir.resolve("x").toString(), "--name").code() == 2);

        Path broken = tempDir.resolve("broken.jbs");
        Files.writeString(broken, "{\"format\":\"wrong\"}");
        Run invalid = run(null, "validate", broken.toString());
        assertEquals(1, invalid.code());
        assertTrue(invalid.err().contains("Invalid scene"));
        Run missing = run(null, "validate", tempDir.resolve("missing.jbs").toString());
        assertEquals(1, missing.code());
        assertTrue(missing.err().contains("not found"));
        assertEquals(2, run(null, "validate").code());
    }

    @Test
    void aiInvokesInjectedClientWithProjectContext(@TempDir Path tempDir) throws Exception {
        Path project = tempDir.resolve("DemoGame");
        assertEquals(0, run(null, "new", project.toString()).code());
        StubAi stub = new StubAi(true, new OpenCodeResult(true, "Added three spinning coins and a jump script.", "{}", "ses_abc", null, 1234, 0.02, 0));
        Run ai = run(stub, "ai", project.toString(), "Add", "a", "spinning", "coin", "row", "--model", "opencode-go/glm-5", "--agent", "build", "--no-auto", "--timeout", "33");
        assertEquals(0, ai.code(), ai.err());
        assertTrue(ai.out().contains("Added three spinning coins and a jump script."));
        assertTrue(ai.out().contains("ses_abc"));
        assertNotNull(stub.options);
        assertEquals(project.toAbsolutePath(), stub.options.workingDirectory());
        assertEquals("opencode-go/glm-5", stub.options.model());
        assertEquals("build", stub.options.agent());
        assertFalse(stub.options.autoApprove());
        assertEquals(33, stub.options.timeoutSeconds());
        assertNotNull(stub.prompt);
        assertTrue(stub.prompt.contains("Add a spinning coin row"));
        assertTrue(stub.prompt.contains("DemoGame"));
        assertTrue(stub.prompt.contains("PlazaFloor"), "prompt includes current main scene JSON context");

        // Failure result and unavailable CLI are reported with a non-zero exit code.
        StubAi failing = new StubAi(true, OpenCodeResult.failure("quota exhausted", "", 1, 50));
        Run failed = run(failing, "ai", project.toString(), "Do something");
        assertEquals(1, failed.code());
        assertTrue(failed.err().contains("quota exhausted"));
        StubAi unavailable = new StubAi(false, OpenCodeResult.failure("x", "", -1, 0));
        Run noCli = run(unavailable, "ai", project.toString(), "Do something");
        assertEquals(1, noCli.code());
        assertTrue(noCli.err().contains("OpenCode CLI not found"));
        assertTrue(run(null, "ai", project.toString()).code() == 2, "prompt is required");
        assertTrue(run(null, "ai", tempDir.resolve("nope").toString(), "hi").code() == 1);

        // Options defaults inside CLI: auto approve unless --no-auto.
        StubAi auto = new StubAi(true, new OpenCodeResult(true, "ok", "", "ses_1", null, 1, 0, 0));
        assertEquals(0, run(auto, "ai", tempDir.toString(), "hello").code());
        assertTrue(auto.options.autoApprove());
        assertTrue(auto.prompt.contains("hello"));
        assertTrue(run(auto, "ai", project.toString(), "hi", "--model").code() == 2);
    }

    @Test
    void exportStagesBundlesWithPlatformManifests(@TempDir Path tempDir) throws Exception {
        Path project = tempDir.resolve("ExportGame");
        assertEquals(0, run(null, "new", project.toString()).code());

        Run android = run(null, "export", "android", project.toString());
        assertEquals(0, android.code(), android.err());
        Path androidRoot = project.resolve("exports/android");
        assertTrue(android.out().contains("Staged android export"));
        assertTrue(android.out().contains("gradle") || android.out().contains("Android SDK"));
        assertTrue(android.out().contains("external SDK required"));
        assertTrue(Files.isRegularFile(androidRoot.resolve("export-manifest.json")));
        assertTrue(Files.isRegularFile(androidRoot.resolve("game/scenes/main.jbs")));
        assertTrue(Files.isRegularFile(androidRoot.resolve("game/scripts/spin.jbs")));
        assertTrue(Files.isRegularFile(androidRoot.resolve("game/project.json")));
        JsonValue manifest = new JsonReader().parse(Files.readString(androidRoot.resolve("export-manifest.json")));
        assertEquals("javablocks-export", manifest.getString("format"));
        assertEquals(1, manifest.getInt("version"));
        assertEquals("ExportGame", manifest.getString("projectName"));
        assertEquals("android", manifest.getString("platform"));
        assertEquals("res://scenes/main.jbs", manifest.getString("mainScene"));
        assertEquals("gdx-backend-android", manifest.get("profile").getString("backend"));
        assertEquals(false, manifest.get("profile").getBoolean("availableInThisEnvironment"));
        assertTrue(manifest.get("files").toString().contains("scenes/main.jbs"));
        assertTrue(manifest.get("files").toString().contains("scripts/spin.jbs"));
        assertTrue(manifest.get("files").toString().contains("project.json"));

        Path customOut = tempDir.resolve("custom-out");
        Run html = run(null, "export", "html", project.toString(), "--out", customOut.toString());
        assertEquals(0, html.code(), html.err());
        JsonValue htmlManifest = new JsonReader().parse(Files.readString(customOut.resolve("html/export-manifest.json")));
        assertEquals("gdx-backend-gwt", htmlManifest.get("profile").getString("backend"));
        assertTrue(Files.isRegularFile(customOut.resolve("html/game/scenes/main.jbs")));

        Run ios = run(null, "export", "ios", project.toString());
        assertEquals(0, ios.code(), ios.err());
        assertEquals("gdx-backend-robovm", new JsonReader().parse(Files.readString(project.resolve("exports/ios/export-manifest.json"))).get("profile").getString("backend"));

        Run desktop = run(null, "export", "desktop", project.toString());
        assertEquals(0, desktop.code(), desktop.err());
        JsonValue desktopManifest = new JsonReader().parse(Files.readString(project.resolve("exports/desktop/export-manifest.json")));
        assertEquals("gdx-backend-lwjgl3", desktopManifest.get("profile").getString("backend"));
        assertEquals(true, desktopManifest.get("profile").getBoolean("availableInThisEnvironment"));

        Run unknown = run(null, "export", "switch", project.toString());
        assertEquals(2, unknown.code());
        assertTrue(unknown.err().contains("Unknown export platform"));
        Run missing = run(null, "export", "android", project.resolve("nope").toString());
        assertEquals(1, missing.code());
        assertEquals(2, run(null, "export", "android").code());
        assertEquals(2, run(null, "export", "android", project.toString(), "--out").code());
    }

    @Test
    void pluginsCommandListsDiscoveredExtensions() {
        Run plugins = run(null, "plugins");
        assertEquals(0, plugins.code());
        assertTrue(plugins.out().contains("com.javablocks.samples.tutorial"));
        assertTrue(plugins.out().contains("JavaBlocks Tutorial Pack"));
        assertTrue(plugins.out().contains("1.0.0"));
    }
}
