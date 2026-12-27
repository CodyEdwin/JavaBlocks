package com.javablocks.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * GL-free toast queue with severity levels, priority default durations and bounded concurrency.
 * {@link UiToastHost} renders the active toasts; callers advance time with {@link #tick(float)}.
 */
public final class UiToastQueue {
    /** Toast severity with default auto-dismiss durations in seconds. */
    public enum Level {
        INFO(3.5f, "Info", "info"),
        SUCCESS(3.0f, "Success", "check"),
        WARNING(4.5f, "Warning", "warning"),
        ERROR(6.0f, "Error", "warning");

        private final float defaultDuration;
        private final String defaultTitle;
        private final String icon;

        Level(float defaultDuration, String defaultTitle, String icon) {
            this.defaultDuration = defaultDuration;
            this.defaultTitle = defaultTitle;
            this.icon = icon;
        }

        public float defaultDuration() {
            return defaultDuration;
        }

        public String defaultTitle() {
            return defaultTitle;
        }

        public String icon() {
            return icon;
        }
    }

    /** A single live toast. */
    public static final class Toast {
        private final long id;
        private final Level level;
        private final String title;
        private final String message;
        private final float duration;
        private float remaining;
        private float elapsed;

        private Toast(long id, Level level, String title, String message, float duration) {
            this.id = id;
            this.level = level;
            this.title = title;
            this.message = message;
            this.duration = duration;
            this.remaining = duration;
        }

        public long id() {
            return id;
        }

        public Level level() {
            return level;
        }

        public String title() {
            return title;
        }

        public String message() {
            return message;
        }

        public float duration() {
            return duration;
        }

        public float remaining() {
            return remaining;
        }

        public float elapsed() {
            return elapsed;
        }

        /** 0 at creation, 1 at expiry. */
        public float progress() {
            return duration <= 0f ? 1f : Math.max(0f, Math.min(1f, elapsed / duration));
        }
    }

    private final Deque<Toast> active = new ArrayDeque<>();
    private final int maxVisible;
    private long nextId;

    public UiToastQueue() {
        this(3);
    }

    public UiToastQueue(int maxVisible) {
        if (maxVisible < 1) throw new IllegalArgumentException("maxVisible must be >= 1");
        this.maxVisible = maxVisible;
    }

    public int maxVisible() {
        return maxVisible;
    }

    public Toast show(Level level, String message) {
        return show(level, null, message, -1f);
    }

    public Toast show(Level level, String title, String message) {
        return show(level, title, message, -1f);
    }

    /** Enqueues a toast; when full the oldest visible toast is dropped to make room. */
    public Toast show(Level level, String title, String message, float durationSeconds) {
        if (level == null) throw new IllegalArgumentException("level required");
        float duration = durationSeconds > 0f ? durationSeconds : level.defaultDuration();
        String resolvedTitle = title == null || title.isBlank() ? level.defaultTitle() : title.trim();
        String resolvedMessage = message == null ? "" : message;
        while (active.size() >= maxVisible) active.pollFirst();
        Toast toast = new Toast(++nextId, level, resolvedTitle, resolvedMessage, duration);
        active.addLast(toast);
        return toast;
    }

    /** Advances all active toasts, removing expired ones. Negative deltas are ignored. */
    public void tick(float delta) {
        if (delta <= 0f || active.isEmpty()) return;
        active.removeIf(toast -> {
            toast.elapsed += delta;
            toast.remaining -= delta;
            return toast.remaining <= 0f;
        });
    }

    /** Active toasts, oldest first. */
    public List<Toast> active() {
        return List.copyOf(new ArrayList<>(active));
    }

    /** Oldest active toast, or null. */
    public Toast current() {
        return active.peekFirst();
    }

    public Toast find(long id) {
        for (Toast toast : active) {
            if (toast.id == id) return toast;
        }
        return null;
    }

    public boolean dismiss(long id) {
        return active.removeIf(toast -> toast.id == id);
    }

    public boolean dismiss(Toast toast) {
        return toast != null && active.remove(toast);
    }

    public boolean dismissCurrent() {
        Toast current = active.pollFirst();
        return current != null;
    }

    public void clear() {
        active.clear();
    }

    public int size() {
        return active.size();
    }

    public boolean isEmpty() {
        return active.isEmpty();
    }
}
