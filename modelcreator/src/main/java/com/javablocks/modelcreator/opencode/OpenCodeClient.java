package com.javablocks.modelcreator.opencode;

import java.io.IOException;
import java.util.function.Consumer;

/** Minimal client abstraction so the desktop app, AI generator and tests can swap the local OpenCode CLI. */
public interface OpenCodeClient {
    boolean isAvailable();

    /** Runs a prompt, continuing the current OpenCode session when one exists. */
    OpenCodeResult ask(String prompt) throws IOException, InterruptedException;

    /**
     * Runs a prompt and reports streamed events (assistant text, tool calls, step metadata, retries,
     * errors) to {@code listener} as soon as they arrive. The default implementation delegates to
     * {@link #ask(String)} without streaming so existing clients remain compatible.
     */
    default OpenCodeResult ask(String prompt, Consumer<AiStreamEvent> listener) throws IOException, InterruptedException {
        return ask(prompt);
    }

    /** Forgets the current session id so the next prompt starts a fresh session. */
    void resetSession();

    String sessionId();

    /**
     * Requests cancellation of an in-flight {@link #ask(String, Consumer)} call. Implementations
     * should terminate any child process so a cancelled generation stops promptly and leaves no
     * orphaned process behind. The default is a no-op for simple clients.
     */
    default void cancel() {
    }
}
