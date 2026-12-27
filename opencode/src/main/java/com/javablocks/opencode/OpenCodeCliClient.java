package com.javablocks.opencode;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

/**
 * Invokes the locally installed, user-authenticated OpenCode CLI:
 * {@code opencode run --format json [--session ID] [--model ...] [--agent ...] [--auto] "<prompt>"}.
 * JSON event lines are parsed for assistant text, session id, token/cost metadata and errors.
 */
public final class OpenCodeCliClient implements OpenCodeClient {
    private final OpenCodeOptions options;
    private String sessionId;
    private Boolean available;

    public OpenCodeCliClient(OpenCodeOptions options) {
        if (options == null) throw new IllegalArgumentException("options required");
        this.options = options;
    }

    public OpenCodeOptions options() {
        return options;
    }

    @Override
    public String sessionId() {
        return sessionId;
    }

    @Override
    public void resetSession() {
        sessionId = null;
    }

    @Override
    public boolean isAvailable() {
        if (available == null) available = resolveExecutable(options.executable()) != null;
        return available;
    }

    /** Locates an executable on PATH or returns the path itself when it exists and is executable. */
    public static Path resolveExecutable(String executable) {
        if (executable == null || executable.isBlank()) return null;
        Path direct = Path.of(executable);
        if (direct.isAbsolute() || executable.contains("/") || executable.contains("\\")) {
            return Files.isExecutable(direct) && Files.isRegularFile(direct) ? direct : null;
        }
        String pathEnv = System.getenv("PATH");
        if (pathEnv == null) return null;
        for (String dir : pathEnv.split(File.pathSeparator)) {
            if (dir.isBlank()) continue;
            Path candidate = Path.of(dir, executable);
            if (Files.isExecutable(candidate) && Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    public List<String> buildCommand(String prompt) {
        List<String> command = new ArrayList<>();
        command.add(options.executable());
        command.add("run");
        command.add("--format");
        command.add("json");
        if (sessionId != null && !sessionId.isBlank()) {
            command.add("--session");
            command.add(sessionId);
        }
        if (options.model() != null) {
            command.add("--model");
            command.add(options.model());
        }
        if (options.agent() != null) {
            command.add("--agent");
            command.add(options.agent());
        }
        if (options.autoApprove()) command.add("--auto");
        command.add(prompt == null ? "" : prompt);
        return command;
    }

    @Override
    public OpenCodeResult ask(String prompt) throws IOException, InterruptedException {
        if (prompt == null || prompt.isBlank()) throw new IllegalArgumentException("prompt required");
        long start = System.nanoTime();
        ProcessBuilder builder = new ProcessBuilder(buildCommand(prompt));
        builder.directory(options.workingDirectory().toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return OpenCodeResult.failure("Unable to start OpenCode ('" + options.executable() + "'): " + e.getMessage(), "", -1,
                    (System.nanoTime() - start) / 1_000_000L);
        }
        StringBuilder raw = new StringBuilder();
        Thread reader = new Thread(() -> {
            try (BufferedReader buffered = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = buffered.readLine()) != null) {
                    synchronized (raw) {
                        raw.append(line).append('\n');
                    }
                }
            } catch (IOException ignored) {
            }
        }, "javablocks-opencode-output");
        reader.setDaemon(true);
        reader.start();
        boolean finished = process.waitFor(options.timeoutSeconds(), TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            reader.join(1000);
            return OpenCodeResult.failure("OpenCode timed out after " + options.timeoutSeconds() + "s", snapshot(raw), -1,
                    (System.nanoTime() - start) / 1_000_000L);
        }
        reader.join(2000);
        int exitCode = process.exitValue();
        long durationMs = (System.nanoTime() - start) / 1_000_000L;
        return parseOutput(snapshot(raw), exitCode, durationMs);
    }

    private static String snapshot(StringBuilder builder) {
        synchronized (builder) {
            return builder.toString();
        }
    }

    /** Parses JSONL events (or plain output) produced by {@code opencode run --format json}. */
    public OpenCodeResult parseOutput(String rawOutput, int exitCode, long durationMs) {
        Map<String, String> textParts = new LinkedHashMap<>();
        String parsedSession = null;
        String error = null;
        double cost = 0.0;
        boolean sawJson = false;
        for (String rawLine : rawOutput.split("\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || !line.startsWith("{")) continue;
            try {
                JsonValue event = new JsonReader().parse(line);
                if (event == null || !event.isObject()) continue;
                sawJson = true;
                String sid = optString(event, "sessionID");
                if (sid == null && event.has("part")) sid = optString(event.get("part"), "sessionID");
                if (sid != null && !sid.isBlank()) parsedSession = sid;
                String type = optString(event, "type");
                if ("text".equals(type) && event.has("part")) {
                    JsonValue part = event.get("part");
                    String partId = optString(part, "id");
                    String text = optString(part, "text");
                    if (partId == null) partId = "part" + textParts.size();
                    if (text != null) textParts.put(partId, text);
                } else if ("error".equals(type)) {
                    JsonValue err = event.get("error");
                    String message = err != null && err.isObject() ? optString(err, "message") : null;
                    if (message == null && err != null && err.has("data") && err.get("data").isObject()) {
                        message = optString(err.get("data"), "message");
                    }
                    if (message == null && err != null && err.has("name")) message = err.getString("name");
                    error = message == null ? line : message;
                }
                if ("step_finish".equals(type) && event.has("cost") && event.get("cost").isNumber()) {
                    cost += event.get("cost").asDouble();
                }
            } catch (RuntimeException ignored) {
                // Non-JSON log lines are tolerated and preserved in rawOutput.
            }
        }
        if (parsedSession != null) sessionId = parsedSession;
        String text = String.join("", textParts.values());
        if (!sawJson) {
            // Plain output fallback (custom wrappers or older CLIs): use stdout as the assistant reply.
            text = rawOutput.trim();
            if (exitCode == 0) return new OpenCodeResult(true, text, rawOutput, sessionId, null, durationMs, cost, exitCode);
            return new OpenCodeResult(false, "", rawOutput, sessionId, text.isEmpty() ? "OpenCode exited with code " + exitCode : text,
                    durationMs, cost, exitCode);
        }
        if (exitCode != 0 || (error != null && text.isEmpty())) {
            return new OpenCodeResult(false, text, rawOutput, sessionId,
                    error == null ? "OpenCode exited with code " + exitCode : error, durationMs, cost, exitCode);
        }
        if (error != null) {
            return new OpenCodeResult(false, text, rawOutput, sessionId, error, durationMs, cost, exitCode);
        }
        return new OpenCodeResult(true, text, rawOutput, sessionId, null, durationMs, cost, exitCode);
    }

    private static String optString(JsonValue object, String key) {
        if (object == null || !object.has(key)) return null;
        JsonValue value = object.get(key);
        return value.isString() ? value.asString() : null;
    }
}
