package com.javablocks.core.debug;

import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Lightweight hierarchical-friendly frame profiler. Named scopes accumulate into sections with no
 * per-frame allocations after warm-up. Call {@link #endFrame(long)} at the end of each rendered frame.
 */
public final class Profiler {
    private static final class Section {
        final String name;
        long pendingNanos;
        long pendingCalls;
        long lastFrameNanos;
        long lastFrameCalls;
        long totalNanos;
        long totalCalls;
        long peakFrameNanos;

        Section(String name) {
            this.name = name;
        }
    }

    private final ObjectMap<String, Section> byName = new ObjectMap<>();
    private final Array<Section> sections = new Array<>(false, 16);
    private long frameCount;
    private long totalFrameNanos;
    private long lastFrameNanos;
    private long peakFrameNanos;
    private long recordedFrameNanos;

    /** Starts a timed scope and returns an opaque timestamp to pass to {@link #stop(String, long)}. */
    public long start(String name) {
        return System.nanoTime();
    }

    public void stop(String name, long startNanos) {
        long elapsed = System.nanoTime() - startNanos;
        if (elapsed > 0) record(name, elapsed);
    }

    public void record(String name, long nanos) {
        if (nanos < 0) throw new IllegalArgumentException("nanos must not be negative");
        Section section = section(name);
        section.pendingNanos += nanos;
        section.pendingCalls++;
    }

    /** Optional explicit frame duration from the caller; pass <= 0 to measure automatically. */
    public void setRecordedFrameNanos(long nanos) {
        this.recordedFrameNanos = nanos;
    }

    /** Closes the current frame, snapshots pending section values and updates averages. */
    public void endFrame(long frameNanos) {
        if (frameNanos < 0) throw new IllegalArgumentException("frameNanos must not be negative");
        lastFrameNanos = frameNanos;
        totalFrameNanos += frameNanos;
        frameCount++;
        if (frameNanos > peakFrameNanos) peakFrameNanos = frameNanos;
        for (int i = 0; i < sections.size; i++) {
            Section s = sections.get(i);
            s.lastFrameNanos = s.pendingNanos;
            s.lastFrameCalls = s.pendingCalls;
            s.totalNanos += s.pendingNanos;
            s.totalCalls += s.pendingCalls;
            if (s.pendingNanos > s.peakFrameNanos) s.peakFrameNanos = s.pendingNanos;
            s.pendingNanos = 0;
            s.pendingCalls = 0;
        }
    }

    /** Convenience overload using the automatically measured duration since the previous endFrame. */
    public void endFrame() {
        if (recordedFrameNanos > 0) {
            endFrame(recordedFrameNanos);
            recordedFrameNanos = 0;
        } else {
            endFrame(1_000_000_000L / 60L);
        }
    }

    private Section section(String name) {
        Section section = byName.get(name);
        if (section == null) {
            section = new Section(name);
            byName.put(name, section);
            sections.add(section);
        }
        return section;
    }

    public int frameCount() {
        return (int) Math.min(Integer.MAX_VALUE, frameCount);
    }

    public double averageFrameMs() {
        return frameCount == 0 ? 0.0 : totalFrameNanos / (double) frameCount / 1_000_000.0;
    }

    public double lastFrameMs() {
        return lastFrameNanos / 1_000_000.0;
    }

    public double peakFrameMs() {
        return peakFrameNanos / 1_000_000.0;
    }

    public double estimatedFps() {
        double avg = averageFrameMs();
        return avg <= 0.0 ? 0.0 : 1000.0 / avg;
    }

    public double averageSectionMs(String name) {
        Section s = byName.get(name);
        if (s == null || frameCount == 0) return 0.0;
        return s.totalNanos / (double) frameCount / 1_000_000.0;
    }

    public double lastSectionMs(String name) {
        Section s = byName.get(name);
        return s == null ? 0.0 : s.lastFrameNanos / 1_000_000.0;
    }

    public double peakSectionMs(String name) {
        Section s = byName.get(name);
        return s == null ? 0.0 : s.peakFrameNanos / 1_000_000.0;
    }

    public long totalSectionCalls(String name) {
        Section s = byName.get(name);
        return s == null ? 0L : s.totalCalls;
    }

    public Array<String> sectionNames() {
        Array<String> names = new Array<>(false, sections.size);
        for (int i = 0; i < sections.size; i++) names.add(sections.get(i).name);
        return names;
    }

    public void reset() {
        sections.clear();
        byName.clear();
        frameCount = 0;
        totalFrameNanos = 0;
        lastFrameNanos = 0;
        peakFrameNanos = 0;
        recordedFrameNanos = 0;
    }

    /** Human-readable profile table suitable for the Studio diagnostics panel or logs. */
    public String report() {
        StringBuilder sb = new StringBuilder(256);
        sb.append(String.format("JavaBlocks Profiler  avg=%.2f ms  last=%.2f ms  fps=%.1f  frames=%d%n",
                averageFrameMs(), lastFrameMs(), estimatedFps(), frameCount));
        sb.append(String.format("%-24s %10s %10s %10s %10s%n", "Section", "Avg(ms)", "Last(ms)", "Peak(ms)", "Calls"));
        for (int i = 0; i < sections.size; i++) {
            Section s = sections.get(i);
            double avgMs = frameCount == 0 ? 0.0 : s.totalNanos / (double) frameCount / 1_000_000.0;
            double avgPct = totalFrameNanos == 0 ? 0.0 : s.totalNanos * 100.0 / totalFrameNanos;
            sb.append(String.format("%-24s %10.3f %10.3f %10.3f %10d  (%4.1f%%)%n",
                    s.name, avgMs, s.lastFrameNanos / 1_000_000.0, s.peakFrameNanos / 1_000_000.0, s.totalCalls, avgPct));
        }
        return sb.toString();
    }
}
