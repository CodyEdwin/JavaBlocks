package com.javablocks.editor;

import java.util.ArrayList;
import java.util.List;

import com.javablocks.core.signal.Signal;

/** Studio console log buffer with levels, filtering and a change signal for the UI. */
public final class EditorConsole {
    public enum Level { INFO, COMMAND, WARN, ERROR }

    public record ConsoleLine(long sequence, Level level, String message) {
        @Override
        public String toString() {
            return "[" + level + "] " + message;
        }
    }

    private final List<ConsoleLine> lines = new ArrayList<>();
    private final int capacity;
    private final Signal<ConsoleLine> lineAdded = new Signal<>();
    private long sequence;

    public EditorConsole() {
        this(1000);
    }

    public EditorConsole(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be >= 1");
        this.capacity = capacity;
    }

    public void info(String message) {
        add(Level.INFO, message);
    }

    public void command(String message) {
        add(Level.COMMAND, message);
    }

    public void warn(String message) {
        add(Level.WARN, message);
    }

    public void error(String message) {
        add(Level.ERROR, message);
    }

    private synchronized void add(Level level, String message) {
        ConsoleLine line = new ConsoleLine(++sequence, level, message == null ? "" : message);
        lines.add(line);
        if (lines.size() > capacity) lines.remove(0);
        lineAdded.emit(line);
    }

    public synchronized List<ConsoleLine> all() {
        return List.copyOf(lines);
    }

    public synchronized List<ConsoleLine> filter(Level minimumLevel, String substring) {
        List<ConsoleLine> result = new ArrayList<>();
        String needle = substring == null ? "" : substring.toLowerCase();
        for (ConsoleLine line : lines) {
            if (line.level().ordinal() >= minimumLevel.ordinal() && line.message().toLowerCase().contains(needle)) result.add(line);
        }
        return result;
    }

    public synchronized void clear() {
        lines.clear();
        sequence++;
    }

    public synchronized long version() {
        return sequence;
    }

    public synchronized int size() {
        return lines.size();
    }

    public Signal<ConsoleLine> lineAdded() {
        return lineAdded;
    }
}
