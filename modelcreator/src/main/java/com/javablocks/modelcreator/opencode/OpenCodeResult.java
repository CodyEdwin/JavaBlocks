package com.javablocks.modelcreator.opencode;

/** Result of one OpenCode agent run, including extracted assistant text and session metadata. */
public record OpenCodeResult(boolean success, String text, String rawOutput, String sessionId, String error,
                             long durationMillis, double costUsd, int exitCode) {
    public static OpenCodeResult failure(String error, String rawOutput, int exitCode, long durationMillis) {
        return new OpenCodeResult(false, "", rawOutput == null ? "" : rawOutput, null,
                error == null ? "OpenCode failed" : error, durationMillis, 0.0, exitCode);
    }
}
