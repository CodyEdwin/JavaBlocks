package com.javablocks.tools;

import com.javablocks.opencode.OpenCodeCliClient;

/** Main entry point for the {@code jb} JavaBlocks command line tool. */
public final class JavaBlocksCli {
    private JavaBlocksCli() {
    }

    public static void main(String[] args) {
        int exitCode = new CliProcessor(System.out, System.err, OpenCodeCliClient::new).run(args);
        if (exitCode != 0) System.exit(exitCode);
    }
}
