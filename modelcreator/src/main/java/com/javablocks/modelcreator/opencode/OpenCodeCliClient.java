package com.javablocks.modelcreator.opencode;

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
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;

/**
 * Invokes the locally installed, user-authenticated OpenCode CLI:
 * {@code opencode run --format json [--session ID] [--model ...] [--agent ...] [--title ...] [--auto] "<prompt>"}.
 * JSON event lines are parsed incrementally as they arrive: assistant text parts stream (append or
 * replacement), tool calls are summarised, step metadata (tokens/cost) and retry/error events are
 * reported through {@link AiStreamEvent} listeners, while the final aggregated result preserves the
 * session id, assistant text, cost and error diagnostics.
 */
public final class OpenCodeCliClient implements OpenCodeClient {
    private final OpenCodeOptions options;
    private final AtomicReference<Process> activeProcess = new AtomicReference<>();
    private volatile boolean cancelled;
    private volatile long heartbeatIntervalMillis = 10_000L;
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

    /**
     * How often a heartbeat event is emitted while the OpenCode process produces no output
     * (default 10 seconds). Set to 0 to disable heartbeats.
     */
    public OpenCodeCliClient heartbeatIntervalMillis(long millis) {
        if (millis < 0) throw new IllegalArgumentException("heartbeatIntervalMillis must be >= 0");
        this.heartbeatIntervalMillis = millis;
        return this;
    }

    /** Terminates the running OpenCode child process, if any; the active {@code ask} returns a cancel failure. */
    @Override
    public void cancel() {
        cancelled = true;
        Process process = activeProcess.get();
        if (process != null) process.destroy();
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
        // Ask OpenCode to surface thinking/reasoning blocks so long reasoning runs stream live.
        command.add("--thinking");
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
        if (options.title() != null) {
            command.add("--title");
            command.add(options.title());
        }
        if (options.autoApprove()) command.add("--auto");
        command.add(prompt == null ? "" : prompt);
        return command;
    }

    @Override
    public OpenCodeResult ask(String prompt) throws IOException, InterruptedException {
        return ask(prompt, null);
    }

    /**
     * Runs OpenCode and reports streamed events to {@code listener} as each stdout line arrives.
     * Listener callbacks run on the background reader thread; they must be thread-safe and fast
     * (queue UI work for another thread).
     */
    @Override
    public OpenCodeResult ask(String prompt, Consumer<AiStreamEvent> listener) throws IOException, InterruptedException {
        if (prompt == null || prompt.isBlank()) throw new IllegalArgumentException("prompt required");
        Consumer<AiStreamEvent> sink = listener == null ? event -> { } : listener;
        cancelled = false;
        long start = System.nanoTime();
        AtomicLong lastActivity = new AtomicLong(start);
        Consumer<AiStreamEvent> trackedSink = event -> {
            lastActivity.set(System.nanoTime());
            sink.accept(event);
        };
        ProcessBuilder builder = new ProcessBuilder(buildCommand(prompt));
        builder.directory(options.workingDirectory().toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            String message = "Unable to start OpenCode ('" + options.executable() + "'): " + e.getMessage();
            trackedSink.accept(AiStreamEvent.error(message, sessionId));
            return OpenCodeResult.failure(message, "", -1, (System.nanoTime() - start) / 1_000_000L);
        }
        activeProcess.set(process);
        // The prompt is passed as an argument; close stdin so the CLI never waits for EOF input.
        try {
            process.getOutputStream().close();
        } catch (IOException ignored) {
        }
        StringBuilder raw = new StringBuilder();
        OpenCodeStreamParser parser = new OpenCodeStreamParser();
        Thread reader = new Thread(() -> {
            try (BufferedReader buffered = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = buffered.readLine()) != null) {
                    synchronized (raw) {
                        raw.append(line).append('\n');
                    }
                    List<AiStreamEvent> events = parser.acceptLine(line);
                    for (AiStreamEvent event : events) trackedSink.accept(event);
                }
            } catch (IOException ignored) {
            }
        }, "modelcreator-opencode-output");
        reader.setDaemon(true);
        reader.start();
        boolean finished = false;
        long timeoutAt = start + TimeUnit.SECONDS.toNanos(options.timeoutSeconds());
        long lastHeartbeat = start;
        long heartbeatNanos = heartbeatIntervalMillis * 1_000_000L;
        try {
            while (true) {
                if (cancelled) break;
                if (process.waitFor(250, TimeUnit.MILLISECONDS)) {
                    finished = true;
                    break;
                }
                long now = System.nanoTime();
                if (now >= timeoutAt) break;
                if (heartbeatNanos > 0) {
                    long sinceActivity = now - lastActivity.get();
                    if (sinceActivity >= heartbeatNanos && now - lastHeartbeat >= heartbeatNanos) {
                        long elapsedSeconds = (now - start) / 1_000_000_000L;
                        long quietSeconds = sinceActivity / 1_000_000_000L;
                        String message = "Still waiting for OpenCode... " + elapsedSeconds
                                + "s elapsed (no new output for " + quietSeconds
                                + "s; the model is still working)";
                        trackedSink.accept(AiStreamEvent.heartbeat(message, parser.sessionId()));
                        lastHeartbeat = now;
                    }
                }
            }
        } finally {
            activeProcess.compareAndSet(process, null);
        }
        if (cancelled) {
            process.destroy();
            try {
                if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly();
            } catch (InterruptedException e) {
                process.destroyForcibly();
                Thread.currentThread().interrupt();
            }
            reader.join(1000);
            String message = "Generation cancelled";
            return OpenCodeResult.failure(message, snapshot(raw), -1, (System.nanoTime() - start) / 1_000_000L);
        }
        if (!finished) {
            process.destroyForcibly();
            reader.join(1000);
            String message = "OpenCode timed out after " + options.timeoutSeconds() + "s";
            if (!parser.hasErrorEvent()) trackedSink.accept(AiStreamEvent.error(message, parser.sessionId()));
            return OpenCodeResult.failure(message, snapshot(raw), -1, (System.nanoTime() - start) / 1_000_000L);
        }
        reader.join(2000);
        int exitCode = process.exitValue();
        long durationMs = (System.nanoTime() - start) / 1_000_000L;
        OpenCodeResult result = parser.result(exitCode, durationMs, snapshot(raw));
        if (result.sessionId() != null) sessionId = result.sessionId();
        if (!result.success() && !parser.hasErrorEvent()) {
            trackedSink.accept(AiStreamEvent.error(result.error(), parser.sessionId()));
        }
        return result;
    }

    private static String snapshot(StringBuilder builder) {
        synchronized (builder) {
            return builder.toString();
        }
    }

    /** Parses JSONL events (or plain output) produced by {@code opencode run --format json}. */
    public OpenCodeResult parseOutput(String rawOutput, int exitCode, long durationMs) {
        OpenCodeStreamParser parser = new OpenCodeStreamParser();
        for (String rawLine : rawOutput.split("\n")) parser.acceptLine(rawLine);
        OpenCodeResult result = parser.result(exitCode, durationMs, rawOutput);
        if (result.sessionId() != null) sessionId = result.sessionId();
        return result;
    }

    /**
     * Stateful incremental parser for OpenCode NDJSON output. Feed lines with
     * {@link #acceptLine(String)} and finish with {@link #result(int, long, String)}. Emits
     * {@link AiStreamEvent}s describing assistant/reasoning text deltas, tool activity, step
     * metadata, retries, errors and non-JSON log lines.
     */
    public static final class OpenCodeStreamParser {
        private final Map<String, String> assistantText = new LinkedHashMap<>();
        private final Map<String, String> reasoningText = new LinkedHashMap<>();
        private String parsedSession;
        private String error;
        private double cost;
        private boolean sawJson;
        private boolean errorEventEmitted;

        public synchronized String sessionId() {
            return parsedSession;
        }

        public synchronized boolean hasErrorEvent() {
            return errorEventEmitted;
        }

        public synchronized double costUsd() {
            return cost;
        }

        synchronized List<AiStreamEvent> acceptLine(String rawLine) {
            List<AiStreamEvent> events = new ArrayList<>(2);
            if (rawLine == null) return events;
            String line = rawLine.trim();
            if (line.isEmpty()) return events;
            if (!line.startsWith("{")) {
                events.add(AiStreamEvent.raw(line, parsedSession));
                return events;
            }
            JsonValue event;
            try {
                event = new JsonReader().parse(line);
            } catch (RuntimeException parseError) {
                events.add(AiStreamEvent.raw(line, parsedSession));
                return events;
            }
            if (event == null || !event.isObject()) {
                events.add(AiStreamEvent.raw(line, parsedSession));
                return events;
            }
            sawJson = true;
            String sid = optString(event, "sessionID");
            if (sid == null && event.has("part") && event.get("part").isObject()) sid = optString(event.get("part"), "sessionID");
            if (sid != null && !sid.isBlank()) parsedSession = sid;
            String type = optString(event, "type");
            if (type == null) type = "";
            switch (type) {
                case "step_start" -> events.add(AiStreamEvent.stepStart(parsedSession));
                case "text" -> addTextEvent(event, false, events);
                case "reasoning" -> addTextEvent(event, true, events);
                case "tool_use", "tool_result", "tool" -> addToolEvent(event, events);
                case "step_finish" -> addStepFinishEvent(event, events);
                case "retry" -> {
                    String message = extractMessage(event);
                    if (message == null || message.isBlank()) message = compact(event);
                    events.add(AiStreamEvent.retry(message, parsedSession));
                }
                case "error" -> {
                    String message = extractMessage(event);
                    if (message == null || message.isBlank()) message = compact(event);
                    error = message;
                    errorEventEmitted = true;
                    events.add(AiStreamEvent.error(message, parsedSession));
                }
                default -> {
                    // Unknown event types are ignored (JSONL remains forward compatible).
                }
            }
            return events;
        }

        private void addTextEvent(JsonValue event, boolean reasoning, List<AiStreamEvent> events) {
            if (!event.has("part") || !event.get("part").isObject()) return;
            JsonValue part = event.get("part");
            String partId = optString(part, "id");
            if (partId == null || partId.isBlank()) partId = (reasoning ? "r" : "p") + (reasoning ? reasoningText.size() : assistantText.size());
            String current = optString(part, "text");
            if (current == null) return;
            Map<String, String> parts = reasoning ? reasoningText : assistantText;
            String previous = parts.get(partId);
            if (previous == null) {
                parts.put(partId, current);
                if (!current.isEmpty()) {
                    events.add(AiStreamEvent.text(reasoning ? AiStreamEvent.Type.REASONING : AiStreamEvent.Type.TEXT,
                            partId, current, current, parsedSession));
                }
            } else if (current.equals(previous)) {
                // Duplicate snapshot with no new text.
            } else if (current.startsWith(previous)) {
                parts.put(partId, current);
                String delta = current.substring(previous.length());
                events.add(AiStreamEvent.text(reasoning ? AiStreamEvent.Type.REASONING_DELTA : AiStreamEvent.Type.TEXT_DELTA,
                        partId, current, delta, parsedSession));
            } else {
                // Out-of-order or rewritten part: emit a full replacement snapshot.
                parts.put(partId, current);
                events.add(AiStreamEvent.text(reasoning ? AiStreamEvent.Type.REASONING : AiStreamEvent.Type.TEXT,
                        partId, current, current, parsedSession));
            }
        }

        private void addToolEvent(JsonValue event, List<AiStreamEvent> events) {
            JsonValue part = event.has("part") && event.get("part").isObject() ? event.get("part") : null;
            if (part == null) return;
            String tool = optString(part, "tool");
            if (tool == null) tool = optString(part, "name");
            if (tool == null || tool.isBlank()) tool = "tool";
            JsonValue state = part.has("state") && part.get("state").isObject() ? part.get("state") : null;
            String status = state != null ? optString(state, "status") : null;
            if (status == null) status = optString(part, "status");
            String title = state != null ? optString(state, "title") : null;
            if (title == null || title.isBlank()) title = tool;
            String target = "";
            if (state != null && state.has("input") && state.get("input").isObject()) {
                JsonValue input = state.get("input");
                for (String key : new String[]{"path", "filePath", "file", "command", "pattern", "query", "url", "description"}) {
                    String value = optString(input, key);
                    if (value != null && !value.isBlank()) {
                        target = value;
                        break;
                    }
                }
            }
            String detail = title;
            if (!target.isBlank()) detail += " - " + shorten(target, 160);
            String stateError = state != null ? extractMessage(state) : null;
            if (stateError != null && !stateError.isBlank()) detail += " | " + shorten(stateError, 160);
            String partId = optString(part, "id");
            events.add(AiStreamEvent.tool(partId, tool, status, detail, parsedSession));
        }

        private void addStepFinishEvent(JsonValue event, List<AiStreamEvent> events) {
            JsonValue part = event.has("part") && event.get("part").isObject() ? event.get("part") : null;
            String reason = part != null ? optString(part, "reason") : null;
            int input = 0, output = 0, reasoning = 0;
            if (part != null && part.has("tokens") && part.get("tokens").isObject()) {
                JsonValue tokens = part.get("tokens");
                input = intValue(tokens, "input");
                output = intValue(tokens, "output");
                reasoning = intValue(tokens, "reasoning");
            }
            double eventCost = 0.0;
            if (event.has("cost") && event.get("cost").isNumber()) {
                eventCost = event.get("cost").asDouble();
            } else if (part != null && part.has("cost") && part.get("cost").isNumber()) {
                eventCost = part.get("cost").asDouble();
            }
            cost += eventCost;
            events.add(AiStreamEvent.stepFinish(parsedSession, reason == null ? "" : reason, input, output, reasoning, cost));
        }

        OpenCodeResult result(int exitCode, long durationMs, String rawOutput) {
            String raw = rawOutput == null ? "" : rawOutput;
            String text = String.join("", assistantText.values());
            String parsedSession;
            String error;
            double cost;
            boolean sawJson;
            synchronized (this) {
                parsedSession = this.parsedSession;
                error = this.error;
                cost = this.cost;
                sawJson = this.sawJson;
            }
            if (!sawJson) {
                text = raw.trim();
                if (exitCode == 0) return new OpenCodeResult(true, text, raw, parsedSession, null, durationMs, cost, exitCode);
                return new OpenCodeResult(false, "", raw, parsedSession,
                        text.isEmpty() ? "OpenCode exited with code " + exitCode : text, durationMs, cost, exitCode);
            }
            if (exitCode != 0 || (error != null && text.isEmpty())) {
                return new OpenCodeResult(false, text, raw, parsedSession,
                        error == null ? "OpenCode exited with code " + exitCode : error, durationMs, cost, exitCode);
            }
            if (error != null) return new OpenCodeResult(false, text, raw, parsedSession, error, durationMs, cost, exitCode);
            return new OpenCodeResult(true, text, raw, parsedSession, null, durationMs, cost, exitCode);
        }
    }

    private static String extractMessage(JsonValue object) {
        if (object == null) return null;
        for (String key : new String[]{"error", "message"}) {
            if (!object.has(key)) continue;
            JsonValue value = object.get(key);
            if (value.isString()) return value.asString();
            if (value.isObject()) {
                String nested = optString(value, "message");
                if (nested != null && !nested.isBlank()) return nested;
                if (value.has("data") && value.get("data").isObject()) {
                    nested = optString(value.get("data"), "message");
                    if (nested != null && !nested.isBlank()) return nested;
                }
                nested = optString(value, "name");
                if (nested != null && !nested.isBlank()) return nested;
            }
        }
        if (object.has("state") && object.get("state").isObject()) {
            String nested = extractMessage(object.get("state"));
            if (nested != null && !nested.isBlank()) return nested;
        }
        return null;
    }

    private static String compact(JsonValue event) {
        try {
            return shorten(event.toJson(JsonWriter.OutputType.json).replaceAll("\\s+", " "), 300);
        } catch (RuntimeException e) {
            return shorten(String.valueOf(event), 300);
        }
    }

    private static String shorten(String text, int max) {
        String clean = text == null ? "" : text.replaceAll("\\s+", " ").trim();
        return clean.length() <= max ? clean : clean.substring(0, Math.max(0, max - 3)) + "...";
    }

    private static String optString(JsonValue object, String key) {
        if (object == null || !object.has(key)) return null;
        JsonValue value = object.get(key);
        return value.isString() ? value.asString() : null;
    }

    private static int intValue(JsonValue object, String key) {
        if (object == null || !object.has(key)) return 0;
        JsonValue value = object.get(key);
        return value.isNumber() ? value.asInt() : 0;
    }
}
