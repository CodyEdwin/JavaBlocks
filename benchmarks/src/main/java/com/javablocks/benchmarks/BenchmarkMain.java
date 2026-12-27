package com.javablocks.benchmarks;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Runs the JavaBlocks benchmark suite and writes a Markdown report. */
public final class BenchmarkMain {
    private BenchmarkMain() {
    }

    public static void main(String[] args) throws IOException {
        String outPath = "build/benchmark-results.md";
        for (int i = 0; i < args.length; i++) {
            if ("--out".equals(args[i]) && i + 1 < args.length) outPath = args[++i];
        }
        BenchmarkSuite suite = new BenchmarkSuite(System.out);
        List<BenchmarkResult> results = suite.runAll();
        String markdown = suite.toMarkdown();
        Path out = Path.of(outPath).toAbsolutePath();
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        Files.writeString(out, markdown, StandardCharsets.UTF_8);
        System.out.println("Benchmarks complete: " + results.size() + " suites, report written to " + out);
    }
}
