package com.javablocks.modelcreator.cli;

/** Entry point for the {@code modelcreator} command line application. */
public final class CliMain {
    private CliMain() {
    }

    public static void main(String[] args) {
        int code = new CliProcessor(System.out, System.err).run(args);
        if (code != 0) System.exit(code);
    }
}
