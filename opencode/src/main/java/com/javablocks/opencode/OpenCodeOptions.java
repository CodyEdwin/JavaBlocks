package com.javablocks.opencode;

import java.nio.file.Path;

/**
 * Configuration for invoking the locally installed OpenCode CLI. Inference uses the user's existing
 * OpenCode login/subscription (for example OpenCode Go); JavaBlocks never asks for or stores API keys.
 */
public final class OpenCodeOptions {
    private String executable = "opencode";
    private Path workingDirectory = Path.of("").toAbsolutePath();
    private String model;
    private String agent;
    private boolean autoApprove = true;
    private int timeoutSeconds = 180;

    public static OpenCodeOptions defaults(Path workingDirectory) {
        OpenCodeOptions options = new OpenCodeOptions();
        if (workingDirectory != null) options.workingDirectory = workingDirectory.toAbsolutePath();
        return options;
    }

    public String executable() {
        return executable;
    }

    public OpenCodeOptions executable(String executable) {
        if (executable == null || executable.isBlank()) throw new IllegalArgumentException("executable required");
        this.executable = executable;
        return this;
    }

    public Path workingDirectory() {
        return workingDirectory;
    }

    public OpenCodeOptions workingDirectory(Path workingDirectory) {
        if (workingDirectory == null) throw new IllegalArgumentException("workingDirectory required");
        this.workingDirectory = workingDirectory.toAbsolutePath();
        return this;
    }

    public String model() {
        return model;
    }

    /** Optional OpenCode model reference (provider/model or provider/model#variant); null uses the user's default. */
    public OpenCodeOptions model(String model) {
        this.model = model == null || model.isBlank() ? null : model.trim();
        return this;
    }

    public String agent() {
        return agent;
    }

    public OpenCodeOptions agent(String agent) {
        this.agent = agent == null || agent.isBlank() ? null : agent.trim();
        return this;
    }

    public boolean autoApprove() {
        return autoApprove;
    }

    public OpenCodeOptions autoApprove(boolean autoApprove) {
        this.autoApprove = autoApprove;
        return this;
    }

    public int timeoutSeconds() {
        return timeoutSeconds;
    }

    public OpenCodeOptions timeoutSeconds(int timeoutSeconds) {
        if (timeoutSeconds < 1) throw new IllegalArgumentException("timeoutSeconds must be >= 1");
        this.timeoutSeconds = timeoutSeconds;
        return this;
    }
}
