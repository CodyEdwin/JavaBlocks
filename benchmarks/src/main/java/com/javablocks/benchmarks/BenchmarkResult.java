package com.javablocks.benchmarks;

/** Result of one deterministic throughput benchmark. */
public record BenchmarkResult(String name, String area, long operations, String unit, long durationNanos, boolean verified) {
    public double operationsPerSecond() {
        return durationNanos <= 0 ? 0.0 : operations * 1_000_000_000.0 / durationNanos;
    }

    public double nanosecondsPerOperation() {
        return operations <= 0 ? 0.0 : (double) durationNanos / operations;
    }

    public double milliseconds() {
        return durationNanos / 1_000_000.0;
    }
}
