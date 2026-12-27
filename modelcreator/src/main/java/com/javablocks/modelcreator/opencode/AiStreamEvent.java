package com.javablocks.modelcreator.opencode;

/**
 * One real-time event decoded from the OpenCode CLI {@code --format json} NDJSON stream.
 * Assistant text parts are streamed incrementally when the CLI updates a part: a new/replaced part
 * emits {@link Type#TEXT} with the full snapshot, while an appended update emits
 * {@link Type#TEXT_DELTA} with the newly added {@code delta} and the full {@code text} snapshot.
 * Tool calls, step metadata (tokens/cost), retries, errors and non-JSON log lines are surfaced too
 * so a UI or CLI can keep the user updated with everything the AI is doing during a long run.
 */
public record AiStreamEvent(
        Type type,
        String partId,
        String text,
        String delta,
        String toolName,
        String detail,
        String status,
        int inputTokens,
        int outputTokens,
        int reasoningTokens,
        double costUsd,
        String sessionId
) {
    public enum Type {
        STEP_START,
        TEXT,
        TEXT_DELTA,
        REASONING,
        REASONING_DELTA,
        TOOL,
        STEP_FINISH,
        RETRY,
        ERROR,
        RAW,
        /** Periodic "still working" tick emitted while OpenCode produces no output. */
        HEARTBEAT
    }

    public AiStreamEvent {
        type = type == null ? Type.RAW : type;
        partId = partId == null ? "" : partId;
        text = text == null ? "" : text;
        delta = delta == null ? "" : delta;
        toolName = toolName == null ? "" : toolName;
        detail = detail == null ? "" : detail;
        status = status == null ? "" : status;
        sessionId = sessionId == null ? "" : sessionId;
    }

    public static AiStreamEvent stepStart(String sessionId) {
        return new AiStreamEvent(Type.STEP_START, "", "", "", "", "", "", 0, 0, 0, 0.0, sessionId);
    }

    public static AiStreamEvent text(Type type, String partId, String fullText, String delta, String sessionId) {
        return new AiStreamEvent(type, partId, fullText, delta, "", "", "", 0, 0, 0, 0.0, sessionId);
    }

    public static AiStreamEvent tool(String partId, String toolName, String status, String detail, String sessionId) {
        return new AiStreamEvent(Type.TOOL, partId, "", "", toolName, detail, status, 0, 0, 0, 0.0, sessionId);
    }

    public static AiStreamEvent stepFinish(String sessionId, String reason, int inputTokens, int outputTokens,
            int reasoningTokens, double costUsd) {
        return new AiStreamEvent(Type.STEP_FINISH, "", "", "", "", "", reason, inputTokens, outputTokens,
                reasoningTokens, costUsd, sessionId);
    }

    public static AiStreamEvent retry(String detail, String sessionId) {
        return new AiStreamEvent(Type.RETRY, "", "", "", "", detail, "", 0, 0, 0, 0.0, sessionId);
    }

    public static AiStreamEvent error(String detail, String sessionId) {
        return new AiStreamEvent(Type.ERROR, "", "", "", "", detail, "", 0, 0, 0, 0.0, sessionId);
    }

    public static AiStreamEvent raw(String line, String sessionId) {
        return new AiStreamEvent(Type.RAW, "", "", "", "", line, "", 0, 0, 0, 0.0, sessionId);
    }

    /** Periodic liveness tick while OpenCode is still working but has not emitted new output. */
    public static AiStreamEvent heartbeat(String detail, String sessionId) {
        return new AiStreamEvent(Type.HEARTBEAT, "", "", "", "", detail, "", 0, 0, 0, 0.0, sessionId);
    }

    /** True when this event represents assistant or reasoning text (new, appended or replaced). */
    public boolean isTextEvent() {
        return type == Type.TEXT || type == Type.TEXT_DELTA || type == Type.REASONING || type == Type.REASONING_DELTA;
    }

    /** True when the text event appends to the previously displayed text for its part. */
    public boolean isAppend() {
        return type == Type.TEXT_DELTA || type == Type.REASONING_DELTA;
    }
}
