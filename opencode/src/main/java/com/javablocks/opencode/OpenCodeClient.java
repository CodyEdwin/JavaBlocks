package com.javablocks.opencode;

import java.io.IOException;

/** Minimal client abstraction so Studio and tests can swap the local OpenCode CLI for stubs. */
public interface OpenCodeClient {
    boolean isAvailable();

    /** Runs a prompt, continuing the current OpenCode session when one exists. */
    OpenCodeResult ask(String prompt) throws IOException, InterruptedException;

    /** Forgets the current session id so the next prompt starts a fresh session. */
    void resetSession();

    String sessionId();
}
