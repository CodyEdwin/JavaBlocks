package com.javablocks.benchmarks;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.OutputStream;
import java.io.PrintStream;
import java.util.List;

import org.junit.jupiter.api.Test;

class BenchmarkSuiteTest {
    @Test
    void allBenchmarksCompleteAndVerifyCorrectness() {
        BenchmarkSuite suite = new BenchmarkSuite(new PrintStream(OutputStream.nullOutputStream()));
        List<BenchmarkResult> results = suite.runAll();
        assertEquals(9, results.size());
        for (BenchmarkResult result : results) {
            assertTrue(result.verified(), result.name());
            assertTrue(result.operations() > 0, result.name());
            assertTrue(result.durationNanos() > 0, result.name());
            assertTrue(result.operationsPerSecond() > 0, result.name());
        }
        String markdown = suite.toMarkdown();
        assertTrue(markdown.contains("| Core ECS |"));
        assertTrue(markdown.contains("Delta replication ticks"));
        assertTrue(markdown.contains("H2 marketplace purchases"));
        assertTrue(markdown.contains("Editor undo/redo"));
        assertEquals(1, results.stream().filter(r -> r.area().equals("AI")).count());
    }
}
