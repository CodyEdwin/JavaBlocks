package com.javablocks.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * GL-free command palette model: registers commands (title, category, shortcut hint, icon, action)
 * and ranks them against a fuzzy multi-token query. {@link UiCommandPaletteOverlay} renders it and
 * routes keyboard input.
 */
public final class UiCommandPalette {
    /** One executable palette entry. {@code action} may be {@code null} for display-only entries. */
    public record Command(String id, String title, String category, String shortcut, String icon, Runnable action) {
        public Command {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("id required");
            if (title == null || title.isBlank()) throw new IllegalArgumentException("title required");
            category = category == null ? "" : category;
            shortcut = shortcut == null ? "" : shortcut;
            icon = icon == null ? "" : icon;
        }

        public void run() {
            if (action != null) action.run();
        }
    }

    private final List<Command> commands = new ArrayList<>();
    private final List<Command> filtered = new ArrayList<>();
    private String query = "";
    private int selectedIndex;
    private boolean open;

    public UiCommandPalette add(Command command) {
        if (command == null) throw new IllegalArgumentException("command required");
        for (Command existing : commands) {
            if (existing.id().equals(command.id())) {
                throw new IllegalArgumentException("duplicate command id: " + command.id());
            }
        }
        commands.add(command);
        refresh();
        return this;
    }

    public UiCommandPalette add(String id, String title, String category, String shortcut, String icon, Runnable action) {
        return add(new Command(id, title, category, shortcut, icon, action));
    }

    public List<Command> commands() {
        return Collections.unmodifiableList(commands);
    }

    public boolean remove(String id) {
        boolean removed = commands.removeIf(command -> command.id().equals(id));
        if (removed) refresh();
        return removed;
    }

    /** Opens the palette with an empty query and the first command selected. */
    public void open() {
        open = true;
        query = "";
        refresh();
    }

    public void close() {
        open = false;
    }

    public boolean isOpen() {
        return open;
    }

    public String query() {
        return query;
    }

    public void setQuery(String query) {
        String normalized = query == null ? "" : query;
        if (normalized.equals(this.query)) return;
        this.query = normalized;
        refresh();
    }

    /** Commands matching the query, best match first; registration order is preserved.
     *  Ties keep registration order (stable sort). */
    public List<Command> filtered() {
        return Collections.unmodifiableList(filtered);
    }

    public int selectedIndex() {
        return selectedIndex;
    }

    public Command selected() {
        return filtered.isEmpty() ? null : filtered.get(Math.max(0, Math.min(selectedIndex, filtered.size() - 1)));
    }

    public void setSelectedIndex(int index) {
        if (filtered.isEmpty()) {
            selectedIndex = 0;
            return;
        }
        selectedIndex = Math.floorMod(index, filtered.size());
    }

    /** Moves the highlighted row by {@code delta}, wrapping at both ends. */
    public void moveSelection(int delta) {
        if (filtered.isEmpty()) {
            selectedIndex = 0;
            return;
        }
        selectedIndex = Math.floorMod(selectedIndex + delta, filtered.size());
    }

    /** Runs the selected command (closing the palette first) and returns it, or null when empty. */
    public Command executeSelected() {
        Command command = selected();
        if (command == null) return null;
        close();
        command.run();
        return command;
    }

    /** Runs the command with the given id if present, closing the palette; returns whether it ran. */
    public boolean execute(String id) {
        for (Command command : commands) {
            if (command.id().equals(id)) {
                close();
                command.run();
                return true;
            }
        }
        return false;
    }

    private void refresh() {
        String trimmed = query.trim();
        if (trimmed.isEmpty()) {
            filtered.clear();
            filtered.addAll(commands);
            selectedIndex = 0;
            return;
        }
        record Scored(Command command, int score, int order) {
        }
        List<Scored> scored = new ArrayList<>();
        for (int i = 0; i < commands.size(); i++) {
            int score = score(commands.get(i), trimmed);
            if (score >= 0) scored.add(new Scored(commands.get(i), score, i));
        }
        scored.sort((a, b) -> {
            int byScore = Integer.compare(b.score, a.score);
            return byScore != 0 ? byScore : Integer.compare(a.order, b.order);
        });
        filtered.clear();
        for (Scored s : scored) filtered.add(s.command);
        selectedIndex = 0;
    }

    /**
     * Ranks a command against the query. Every whitespace-separated token must match either the
     * title (substring or in-order subsequence), category, id or shortcut. Higher is better; -1
     * means no match.
     */
    public static int score(Command command, String query) {
        if (command == null) return -1;
        String normalized = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return 0;
        String title = command.title().toLowerCase(Locale.ROOT);
        String category = command.category().toLowerCase(Locale.ROOT);
        String id = command.id().toLowerCase(Locale.ROOT);
        String shortcut = command.shortcut().toLowerCase(Locale.ROOT);
        int total = 0;
        for (String token : normalized.split("\\s+")) {
            if (token.isEmpty()) continue;
            int titleScore = match(title, token);
            int categoryScore = match(category, token);
            int shortcutScore = match(shortcut, token);
            int idScore = match(id, token);
            // Title matches always outrank category/shortcut/id-only matches.
            int best = -1;
            if (titleScore >= 0) best = Math.max(best, titleScore + 30);
            if (categoryScore >= 0) best = Math.max(best, Math.min(categoryScore, 60) + 8);
            if (shortcutScore >= 0) best = Math.max(best, Math.min(shortcutScore, 60) + 6);
            if (idScore >= 0) best = Math.max(best, Math.min(idScore, 50));
            if (best < 0) return -1;
            total += best;
        }
        return total;
    }

    private static int match(String text, String token) {
        if (text.isEmpty()) return -1;
        if (text.equals(token)) return 120;
        if (text.startsWith(token)) return 100 - Math.min(20, text.length() - token.length());
        int index = text.indexOf(token);
        if (index >= 0) return 80 - Math.min(20, index);
        // In-order subsequence across word starts or inside the title.
        int pos = 0;
        int gaps = 0;
        int last = -1;
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            while (pos < text.length() && text.charAt(pos) != c) pos++;
            if (pos >= text.length()) return -1;
            if (last >= 0 && pos != last + 1) gaps++;
            last = pos;
            pos++;
        }
        return 50 - Math.min(20, gaps * 2);
    }
}
